package com.kuangru52.embysic

import android.graphics.Bitmap
import android.graphics.drawable.BitmapDrawable
import android.net.Uri
import android.os.Bundle
import androidx.media3.common.*
import androidx.media3.common.util.UnstableApi
import androidx.media3.datasource.DefaultHttpDataSource
import androidx.media3.datasource.cache.CacheDataSource
import androidx.media3.exoplayer.ExoPlayer
import androidx.media3.exoplayer.DefaultLoadControl
import androidx.media3.exoplayer.source.DefaultMediaSourceFactory
import androidx.media3.session.*
import androidx.media3.session.DefaultMediaNotificationProvider
import coil.ImageLoader
import coil.request.ImageRequest
import com.google.common.util.concurrent.ListenableFuture
import com.google.common.util.concurrent.SettableFuture
import kotlinx.coroutines.*
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlin.time.Duration.Companion.seconds
import java.io.File

@UnstableApi
class PlaybackService : MediaSessionService() {
    private var mediaSession: MediaSession? = null
    private lateinit var exoPlayer: ExoPlayer
    private lateinit var wrappedPlayer: Player
    private lateinit var cacheDataSourceFactory: CacheDataSource.Factory
    private var embyApi: EmbyApiService? = null
    private lateinit var neteaseApi: NeteaseApiService
    private val serviceScope = CoroutineScope(SupervisorJob() + Dispatchers.Main)
    
    private val imageLoader by lazy { ImageLoader(this) }
    private var currentArtworkBitmap: Bitmap? = null
    
    private var lastReportedItemId: String? = null
    private var currentItemExtras: Bundle? = null
    private var lastKnownPositionMs: Long = 0
    // Serialize Emby reports so Start/Progress/Stop cannot race each other.
    private val playbackReportMutex = Mutex()
    private var lastStartReportedKey: String? = null
    // 源码直连失败过的那一首，避免错误回调和转码兜底来回循环

    override fun onCreate() {
        super.onCreate()
        
        val cache = CacheManager.getCache(this)
        val httpDataSourceFactory = DefaultHttpDataSource.Factory()
            .setUserAgent("Embysic/${BuildConfig.VERSION_NAME}")
            .setAllowCrossProtocolRedirects(true)
            .setConnectTimeoutMs(15_000)
            .setReadTimeoutMs(30_000)
        cacheDataSourceFactory = CacheDataSource.Factory()
            .setCache(cache)
            .setUpstreamDataSourceFactory(httpDataSourceFactory)
            .setFlags(CacheDataSource.FLAG_IGNORE_CACHE_ON_ERROR)

        embyApi = RetrofitClient.getEmbyApiService(this)
        neteaseApi = RetrofitClient.neteaseApi

        val loadControl = DefaultLoadControl.Builder()
            .setBufferDurationsMs(
                45_000, // Min buffer 45s (increased from 30s)
                90_000, // Max buffer 90s (increased from 60s)
                5_000,  // Buffer for playback 5s (increased from 2.5s)
                10_000  // Buffer for playback after rebuffer 10s (increased from 5s)
            )
            .setBackBuffer(30_000, true) // Add 30s back buffer for quick rewinds
            .build()

        val extractorsFactory = androidx.media3.extractor.DefaultExtractorsFactory()
            .setConstantBitrateSeekingEnabled(true)
            .setConstantBitrateSeekingAlwaysEnabled(true)

        exoPlayer = ExoPlayer.Builder(this)
            .setAudioAttributes(AudioAttributes.DEFAULT, true)
            .setMediaSourceFactory(DefaultMediaSourceFactory(this, extractorsFactory).setDataSourceFactory(cacheDataSourceFactory))
            .setLoadControl(loadControl)
            // 控制中心的快退/快进按钮按 10 秒步进，跟播放页的手势步长保持一致。
            .setSeekBackIncrementMs(10_000L)
            .setSeekForwardIncrementMs(10_000L)
            .build()

        wrappedPlayer = object : ForwardingPlayer(exoPlayer) {
            override fun getAvailableCommands(): Player.Commands = super.getAvailableCommands().buildUpon()
                .add(COMMAND_PLAY_PAUSE)
                .add(COMMAND_SEEK_TO_NEXT)
                .add(COMMAND_SEEK_TO_PREVIOUS)
                .add(COMMAND_SEEK_TO_NEXT_MEDIA_ITEM)
                .add(COMMAND_SEEK_TO_PREVIOUS_MEDIA_ITEM)
                .add(COMMAND_SEEK_IN_CURRENT_MEDIA_ITEM)
                .add(COMMAND_SEEK_BACK)
                .add(COMMAND_SEEK_FORWARD)
                .build()
        }

        exoPlayer.addListener(object : Player.Listener {
            override fun onMediaItemTransition(mediaItem: MediaItem?, reason: Int) {
                val newId = mediaItem?.mediaId
                if (reason == Player.MEDIA_ITEM_TRANSITION_REASON_PLAYLIST_CHANGED && newId == lastReportedItemId) return

                if (lastReportedItemId != null) {
                    reportStop(lastReportedItemId!!, currentItemExtras, lastKnownPositionMs, false)
                }

                if (mediaItem == null) {
                    lastReportedItemId = null
                    currentItemExtras = null
                    lastKnownPositionMs = 0
                    return
                }

                currentArtworkBitmap = null
                preloadArtwork(mediaItem)

                lastReportedItemId = mediaItem.mediaId
                currentItemExtras = mediaItem.mediaMetadata.extras
                lastKnownPositionMs = 0
                reportStart(mediaItem)
            }

            override fun onPlaybackStateChanged(playbackState: Int) {
                if (playbackState == Player.STATE_ENDED) {
                    val item = exoPlayer.currentMediaItem
                    if (item != null) {
                        reportStop(item.mediaId, item.mediaMetadata.extras, exoPlayer.duration, true)
                    }
                }
            }

            override fun onPositionDiscontinuity(oldPosition: Player.PositionInfo, newPosition: Player.PositionInfo, reason: Int) {
                lastKnownPositionMs = newPosition.positionMs
            }

            override fun onIsPlayingChanged(isPlaying: Boolean) {
                // Pushing a snapshot on pause/resume keeps Emby's dashboard state and the stored
                // resume position in sync; the periodic loop only runs while actually playing.
                reportProgressSnapshot(paused = !isPlaying)
            }

            override fun onPlayerError(error: PlaybackException) {
                // 源码直连解不了的容器（APE 等）：同一首改用服务端转码再播一次。
                // 反过来，默认转码模式下服务端转不了码（没装 ffmpeg 之类）就退回源码直连。
                // 从当前进度续播而不是回零——网络中途断掉再兜底时尤其明显。
                val item = exoPlayer.currentMediaItem ?: return
                // 每首歌最多兜底两次（转码↔直连各一次），避免两条链路都坏时来回打转
                val extras = item.mediaMetadata.extras
                val tried = extras?.getInt("fallback_count", 0) ?: 0
                if (tried >= 2) {
                    android.util.Log.w("PlaybackService", "give up after $tried fallbacks: ${error.errorCodeName}")
                    return
                }
                val resumeMs = exoPlayer.currentPosition.coerceAtLeast(0L)
                val wasTranscoding = extras?.getBoolean("is_transcoding", false) == true
                val fallback = if (wasTranscoding) {
                    MediaItemUtils.directFallback(this@PlaybackService, item, resumeMs)
                } else {
                    MediaItemUtils.transcodeFallback(this@PlaybackService, item, resumeMs)
                }
                android.util.Log.w("PlaybackService", "fallback #${tried + 1} transcoding=$wasTranscoding (${error.errorCodeName})")
                if (fallback == null) return
                exoPlayer.setMediaItem(fallback, resumeMs)
                exoPlayer.prepare()
                exoPlayer.play()
            }
        })

        val notificationProvider = DefaultMediaNotificationProvider.Builder(this).build()
        notificationProvider.setSmallIcon(R.drawable.logo)
        setMediaNotificationProvider(notificationProvider)

        mediaSession = MediaSession.Builder(this, wrappedPlayer)
            .setCallback(CustomCallback(applicationContext))
            .setSessionActivity(
                android.app.PendingIntent.getActivity(
                    this,
                    0,
                    android.content.Intent(this, HomeActivity::class.java).apply {
                        putExtra("show_player", true)
                        flags = android.content.Intent.FLAG_ACTIVITY_SINGLE_TOP
                    },
                    android.app.PendingIntent.FLAG_IMMUTABLE or android.app.PendingIntent.FLAG_UPDATE_CURRENT
                )
            )
            .build()
            
        startProgressReporting()
        watchCoverUpdates()
    }

    private fun preloadArtwork(item: MediaItem) {
        val baseId = getBaseMediaId(item.mediaId)
        val cached = CoverResolver.coverFile(this, baseId)

        if (cached.exists()) {
            loadBitmap(Uri.fromFile(cached), baseId)
            return
        }

        val extras = item.mediaMetadata.extras
        val candidates = extras?.getStringArrayList("image_candidates").orEmpty()
        val embyUri = item.mediaMetadata.artworkUri
        val title = item.mediaMetadata.title?.toString()
        val artist = item.mediaMetadata.artist?.toString().orEmpty()
        val album = item.mediaMetadata.albumTitle?.toString().orEmpty()

        // Emby 的地址经常是「专辑条上挂了个 tag，但那个专辑是空壳」→ 直接 404。
        // 所以按候选逐张试，取到就落到本地缓存，取不到再走网易云，最后才退回原地址碰碰运气。
        serviceScope.launch {
            if (CoverResolver.ensureFromCandidates(this@PlaybackService, baseId, candidates)) {
                loadBitmap(Uri.fromFile(CoverResolver.coverFile(this@PlaybackService, baseId)), baseId)
                return@launch
            }
            if (!title.isNullOrEmpty()) {
                val ok = CoverResolver.ensure(this@PlaybackService, baseId, title, artist, album)
                if (ok) {
                    loadBitmap(Uri.fromFile(CoverResolver.coverFile(this@PlaybackService, baseId)), baseId)
                    return@launch
                }
            }
            embyUri?.let { loadBitmap(it, baseId) }
        }
    }

    /**
     * 界面那边（播放页/迷你条/曲库）补到图之后，通知栏和锁屏还停在旧 metadata 上。
     * 这里盯着 CoverResolver 的版本号，当前这首有了本地图就悄悄把 metadata 换掉。
     */
    private fun watchCoverUpdates() {
        serviceScope.launch {
            CoverResolver.version.collect { refreshArtworkIfNeeded() }
        }
    }

    private fun refreshArtworkIfNeeded() {
        val item = exoPlayer.currentMediaItem ?: return
        val baseId = getBaseMediaId(item.mediaId)
        val file = CoverResolver.coverFile(this, baseId)
        if (!file.exists()) return

        val currentUri = item.mediaMetadata.artworkUri
        if (currentUri?.scheme == "file" && currentUri.path == file.absolutePath) return

        // 本地缓存里的图优先于任何远端地址：远端地址可能是 404 的空壳专辑图，
        // 不换掉的话通知栏和锁屏会一直空着。
        loadBitmap(Uri.fromFile(file), baseId)
    }

    private fun loadBitmap(uri: Uri, baseId: String) {
        val request = ImageRequest.Builder(this)
            .data(uri)
            .allowHardware(false)
            .size(512)
            .target(onSuccess = { result ->
                currentArtworkBitmap = (result as BitmapDrawable).bitmap
                updateMetadataWithArtwork(baseId, uri)
            })
            .build()
        imageLoader.enqueue(request)
    }

    private fun updateMetadataWithArtwork(baseId: String, artworkUri: Uri) {
        val currentItem = exoPlayer.currentMediaItem ?: return
        if (getBaseMediaId(currentItem.mediaId) != baseId) return
        val existingUri = currentItem.mediaMetadata.artworkUri
        if (existingUri == artworkUri) return
        
        val metadataBuilder = currentItem.mediaMetadata.buildUpon()
            .setArtworkUri(artworkUri)
        
        currentArtworkBitmap?.let {
            val byteArray = MediaItemUtils.bitmapToByteArray(it)
            metadataBuilder.setArtworkData(byteArray, MediaMetadata.PICTURE_TYPE_FRONT_COVER)
        }

        val newMetadata = metadataBuilder.build()
        val newItem = currentItem.buildUpon()
            .setMediaMetadata(newMetadata)
            .build()

        val currentIndex = exoPlayer.currentMediaItemIndex
        exoPlayer.replaceMediaItem(currentIndex, newItem)
    }

    private fun getBaseMediaId(id: String): String = id.substringBeforeLast("_").takeIf {
        // Legacy media IDs append the clip start position: ItemId_startMs.
        it.isNotEmpty() && id.substringAfterLast("_").toLongOrNull() != null
    } ?: id

    private fun getEmbyItemId(mediaId: String, extras: Bundle?): String =
        extras?.getString("item_id")?.takeIf { it.isNotBlank() } ?: getBaseMediaId(mediaId)

    private fun getAuthHeader(): String? {
        val prefs = getSharedPreferences("embysic_prefs", MODE_PRIVATE)
        val accessToken = prefs.getString("access_token", null)
        // Full identity header: Emby binds a playback session to the DeviceId carried here.
        return if (!accessToken.isNullOrEmpty()) EmbyAuth.header(this) else null
    }

    private fun getUserId(): String? {
        val prefs = getSharedPreferences("embysic_prefs", MODE_PRIVATE)
        return prefs.getString("user_id", null)
    }

    /** Emby shows the real playback method in its dashboard, so report what actually happens. */
    private fun playMethod(extras: Bundle?): String =
        if (extras?.getBoolean("is_transcoding") == true) "Transcode" else "DirectPlay"

    private fun reportStart(mediaItem: MediaItem) {
        // Capture the item/session now. Do not read exoPlayer.currentMediaItem later
        // inside the coroutine: a fast track change could otherwise report the wrong song.
        val extras = mediaItem.mediaMetadata.extras
        val itemId = getEmbyItemId(mediaItem.mediaId, extras)
        val playSessionId = extras?.getString("play_session_id")
        val mediaSourceId = extras?.getString("media_source_id") ?: itemId
        val auth = getAuthHeader() ?: return
        val userId = getUserId() ?: return
        val reportKey = "$itemId|${playSessionId.orEmpty()}|$mediaSourceId"

        serviceScope.launch {
            playbackReportMutex.withLock {
                if (lastStartReportedKey == reportKey) return@withLock
                try {
                    embyApi?.reportPlaybackStart(
                        auth,
                        PlaybackReportInfo(
                            ItemId = itemId,
                            UserId = userId,
                            PlaySessionId = playSessionId,
                            MediaSourceId = mediaSourceId,
                            PlayMethod = playMethod(extras),
                            RepeatMode = PlaybackMode.repeatName()
                        )
                    )
                    lastStartReportedKey = reportKey
                } catch (e: CancellationException) {
                    throw e
                } catch (_: Exception) {
                    // Best effort: playback must continue even if Emby reporting fails.
                }
            }
        }
    }

    private fun reportStop(mediaId: String, extras: Bundle?, positionMs: Long, isEnded: Boolean) {
        serviceScope.launch {
            reportStopRequest(mediaId, extras, positionMs, isEnded)
        }
    }

    private suspend fun reportStopRequest(
        mediaId: String,
        extras: Bundle?,
        positionMs: Long,
        isEnded: Boolean
    ) {
        val itemId = getEmbyItemId(mediaId, extras)
        val playSessionId = extras?.getString("play_session_id")
        val mediaSourceId = extras?.getString("media_source_id") ?: itemId
        val auth = getAuthHeader() ?: return
        val userId = getUserId() ?: return

        playbackReportMutex.withLock {
            try {
                // 与官方客户端一致：不主动调 items/played。Emby 服务端会在进度到 ~90% 或收到
                // 停止上报时自己把条目标成已播放，客户端再手点一次只会让播放次数多记一遍。
                embyApi?.reportPlaybackStop(
                    auth,
                    PlaybackReportInfo(
                        ItemId = itemId,
                        UserId = userId,
                        PlaySessionId = playSessionId,
                        MediaSourceId = mediaSourceId,
                        PositionTicks = positionMs.coerceAtLeast(0L) * 10000,
                        PlayMethod = playMethod(extras),
                        RepeatMode = PlaybackMode.repeatName()
                    )
                )
                val reportKey = "$itemId|${playSessionId.orEmpty()}|$mediaSourceId"
                if (lastStartReportedKey == reportKey) lastStartReportedKey = null
            } catch (e: CancellationException) {
                throw e
            } catch (_: Exception) {
                // Playback reporting is best-effort and must not interrupt audio playback.
            }
        }
    }

    /** Fire an immediate progress report (used on pause / resume, outside the periodic loop). */
    private fun reportProgressSnapshot(paused: Boolean) {
        val item = exoPlayer.currentMediaItem ?: return
        val extras = item.mediaMetadata.extras
        val itemId = getEmbyItemId(item.mediaId, extras)
        val playSessionId = extras?.getString("play_session_id")
        val mediaSourceId = extras?.getString("media_source_id") ?: itemId
        val auth = getAuthHeader() ?: return
        val userId = getUserId() ?: return
        val positionMs = exoPlayer.currentPosition.coerceAtLeast(0L)

        serviceScope.launch {
            playbackReportMutex.withLock {
                try {
                    embyApi?.reportPlaybackProgress(
                        auth,
                        PlaybackProgressInfo(
                            ItemId = itemId,
                            UserId = userId,
                            PlaySessionId = playSessionId,
                            MediaSourceId = mediaSourceId,
                            PositionTicks = positionMs * 10000,
                            IsPaused = paused,
                            PlayMethod = playMethod(extras),
                            RepeatMode = PlaybackMode.repeatName()
                        )
                    )
                    lastKnownPositionMs = positionMs
                } catch (e: CancellationException) {
                    throw e
                } catch (_: Exception) {
                    // Non-fatal.
                }
            }
        }
    }

    private fun startProgressReporting() {
        serviceScope.launch {
            while (isActive) {
                val item = exoPlayer.currentMediaItem
                // 与官方客户端一致：固定 10 秒一拍，播放和暂停都上报，暂停状态用 IsPaused 表达。
                // 只在真正加载过曲目后上报，未开始播放（IDLE）或已播完（ENDED）就跳过。
                val reportable = item != null &&
                    exoPlayer.playbackState != Player.STATE_IDLE &&
                    exoPlayer.playbackState != Player.STATE_ENDED
                if (reportable && item != null) {
                    val extras = item.mediaMetadata.extras
                    val itemId = getEmbyItemId(item.mediaId, extras)
                    val playSessionId = extras?.getString("play_session_id")
                    val mediaSourceId = extras?.getString("media_source_id") ?: itemId
                    val auth = getAuthHeader()
                    val userId = getUserId()
                    val positionMs = exoPlayer.currentPosition

                    if (auth != null && userId != null) {
                        playbackReportMutex.withLock {
                            // Skip a stale progress snapshot if the track changed while waiting.
                            val current = exoPlayer.currentMediaItem
                            val currentExtras = current?.mediaMetadata?.extras
                            val stillSameSession = current != null &&
                                getEmbyItemId(current.mediaId, currentExtras) == itemId &&
                                currentExtras?.getString("play_session_id") == playSessionId

                            if (stillSameSession) {
                                try {
                                    embyApi?.reportPlaybackProgress(
                                        auth,
                                        PlaybackProgressInfo(
                                            ItemId = itemId,
                                            UserId = userId,
                                            PlaySessionId = playSessionId,
                                            MediaSourceId = mediaSourceId,
                                            PositionTicks = positionMs.coerceAtLeast(0L) * 10000,
                                            IsPaused = !exoPlayer.playWhenReady,
                                            PlayMethod = playMethod(currentExtras),
                                            RepeatMode = PlaybackMode.repeatName()
                                        )
                                    )
                                    lastKnownPositionMs = positionMs
                                } catch (e: CancellationException) {
                                    throw e
                                } catch (_: Exception) {
                                    // Progress reports are non-fatal.
                                }
                            }
                        }
                    }
                }
                delay(10.seconds)
            }
        }
    }

    private class CustomCallback(private val appContext: android.content.Context) : MediaSession.Callback {
        override fun onConnect(session: MediaSession, controller: MediaSession.ControllerInfo): MediaSession.ConnectionResult {
            val player = session.player
            val playerCommands = player.availableCommands.buildUpon()
                .add(Player.COMMAND_SEEK_IN_CURRENT_MEDIA_ITEM)
                .add(Player.COMMAND_SEEK_BACK)
                .add(Player.COMMAND_SEEK_FORWARD)
                .build()
            return MediaSession.ConnectionResult.AcceptedResultBuilder(session)
                .setAvailableSessionCommands(MediaSession.ConnectionResult.DEFAULT_SESSION_COMMANDS)
                .setAvailablePlayerCommands(playerCommands)
                .setMediaButtonPreferences(mediaButtons(player))
                .build()
        }

        /** 控制中心/锁屏最多排五个键：上一首 · 快退 10 秒 · 播放暂停 · 快进 10 秒 · 下一首。 */
        private fun mediaButtons(player: Player): List<CommandButton> {
            fun button(command: Int, iconRes: Int, name: String): CommandButton =
                CommandButton.Builder()
                    .setPlayerCommand(command)
                    .setIconResId(iconRes)
                    .setDisplayName(name)
                    .build()

            val buttons = mutableListOf<CommandButton>()
            // 上一首 / 下一首用 *_MEDIA_ITEM 语义：直接切歌，而不是「先回到本曲开头」。
            if (player.isCommandAvailable(Player.COMMAND_SEEK_TO_PREVIOUS_MEDIA_ITEM)) {
                buttons += button(Player.COMMAND_SEEK_TO_PREVIOUS_MEDIA_ITEM, R.drawable.ic_skip_previous_vector, appContext.getString(R.string.cd_previous))
            }
            if (player.isCommandAvailable(Player.COMMAND_SEEK_BACK)) {
                buttons += button(Player.COMMAND_SEEK_BACK, R.drawable.ic_replay_10, appContext.getString(R.string.seek_back_10))
            }
            if (player.isCommandAvailable(Player.COMMAND_SEEK_FORWARD)) {
                buttons += button(Player.COMMAND_SEEK_FORWARD, R.drawable.ic_forward_10, appContext.getString(R.string.seek_forward_10))
            }
            if (player.isCommandAvailable(Player.COMMAND_SEEK_TO_NEXT_MEDIA_ITEM)) {
                buttons += button(Player.COMMAND_SEEK_TO_NEXT_MEDIA_ITEM, R.drawable.ic_skip_next_vector, appContext.getString(R.string.cd_next))
            }
            return buttons
        }

        override fun onAddMediaItems(mediaSession: MediaSession, controller: MediaSession.ControllerInfo, mediaItems: List<MediaItem>): ListenableFuture<List<MediaItem>> {
            val future = SettableFuture.create<List<MediaItem>>()
            future.set(mediaItems)
            return future
        }
    }

    override fun onGetSession(controllerInfo: MediaSession.ControllerInfo): MediaSession? = mediaSession

    override fun onDestroy() {
        val finalItemId = lastReportedItemId
        val finalExtras = currentItemExtras
        val finalPosition = if (::exoPlayer.isInitialized) exoPlayer.currentPosition else lastKnownPositionMs

        // reportStop() on the service scope was immediately cancelled here in the old
        // implementation. Give the final best-effort report its own bounded lifetime.
        if (finalItemId != null) {
            val shutdownScope = CoroutineScope(SupervisorJob() + Dispatchers.Main.immediate)
            shutdownScope.launch {
                try {
                    withTimeoutOrNull(3_000L) {
                        reportStopRequest(finalItemId, finalExtras, finalPosition, false)
                    }
                } finally {
                    shutdownScope.cancel()
                }
            }
        }

        serviceScope.cancel()
        mediaSession?.run {
            player.release()
            release()
            mediaSession = null
        }
        super.onDestroy()
    }
}
