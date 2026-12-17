package com.kuangru52.embysic

import android.content.Context
import android.graphics.Color
import android.os.Handler
import android.os.Looper
import android.view.View
import android.widget.ImageView
import android.widget.SeekBar
import android.widget.TextView
import androidx.appcompat.app.AppCompatActivity
import androidx.core.view.isVisible
import androidx.media3.common.MediaItem
import androidx.media3.common.Player
import androidx.media3.session.MediaController
import androidx.recyclerview.widget.LinearLayoutManager
import androidx.recyclerview.widget.RecyclerView
import coil.load
import androidx.core.content.edit
import androidx.core.net.toUri

import androidx.lifecycle.lifecycleScope
import kotlinx.coroutines.launch
import java.util.Locale

@androidx.media3.common.util.UnstableApi
class TabletPlayerHandler(
    private val activity: AppCompatActivity,
    private val controller: MediaController,
) {
    private var tvTitle: TextView? = null
    private var tvArtist: TextView? = null
    private var ivAlbumArt: ImageView? = null
    private var ivNeedle: ImageView? = null
    private var rlDisc: View? = null
    private var btnPlayPause: ImageView? = null
    private var btnPrev: ImageView? = null
    private var btnNext: ImageView? = null
    private var btnPlayMode: ImageView? = null
    private var btnMore: ImageView? = null
    private var seekBar: SeekBar? = null
    private var tvCurrentTime: TextView? = null
    private var tvTotalTime: TextView? = null
    private var rvLyrics: RecyclerView? = null
    private var tvPlayModeHint: TextView? = null
    private var tvAudioQuality: TextView? = null
    private var pbDownload: android.widget.ProgressBar? = null
    private var volumeDotView: VolumeDotView? = null
    private var bottomTouchArea: View? = null
    private var sbVolumeHint: SeekBar? = null
    private var llVolumeHint: View? = null
    private var heartLayout: HeartLayout? = null

    private var lyricsAdapter: LyricsAdapter? = null
    private val handler = Handler(Looper.getMainLooper())
    private var discRotation = 0f
    
    private val discRotationRunnable = object : Runnable {
        override fun run() {
            if (controller.isPlaying) {
                discRotation = (discRotation + 0.5f) % 360f
                rlDisc?.rotation = discRotation
                handler.postDelayed(this, 30)
            }
        }
    }

    private val updateProgressAction = object : Runnable {
        override fun run() {
            val player = controller
            updateUIProgress(player)
            handler.postDelayed(this, 500)
        }
    }

    fun init() {
        val root = activity.findViewById<View>(R.id.main_root) ?: return
        
        tvTitle = root.findViewById(R.id.tvTitle)
        tvArtist = root.findViewById(R.id.tvArtist)
        ivAlbumArt = root.findViewById(R.id.ivAlbumArt)
        ivNeedle = root.findViewById(R.id.ivNeedle)
        rlDisc = root.findViewById(R.id.rlDisc)
        btnPlayPause = root.findViewById(R.id.btnPlayPause)
        btnPrev = root.findViewById(R.id.btnPrev)
        btnNext = root.findViewById(R.id.btnNext)
        btnPlayMode = root.findViewById(R.id.btnPlayMode)
        btnMore = root.findViewById(R.id.btnMore)
        seekBar = root.findViewById(R.id.seekBar)
        tvCurrentTime = root.findViewById(R.id.tvCurrentTime)
        tvTotalTime = root.findViewById(R.id.tvTotalTime)
        rvLyrics = root.findViewById(R.id.rvLyrics)
        tvPlayModeHint = root.findViewById(R.id.tvPlayModeHint)
        tvAudioQuality = root.findViewById(R.id.tvAudioQuality)
        pbDownload = root.findViewById(R.id.pbDownload)
        volumeDotView = root.findViewById(R.id.volumeDotView)
        bottomTouchArea = root.findViewById(R.id.bottomTouchArea)
        sbVolumeHint = root.findViewById(R.id.sbVolumeHint)
        llVolumeHint = root.findViewById(R.id.llVolumeHint)
        heartLayout = root.findViewById(R.id.heartLayout)

        ivNeedle?.rotation = -35f

        setupLyrics()
        setupListeners()
        
        controller.addListener(playerListener)
        
        // 核心修复：确保从列表页点击进入时，Metadata 能够被及时同步到旋转唱片
        if (controller.currentMediaItem != null) {
            updateMetadata(controller.currentMediaItem)
        } else {
            // 如果第一次进入时 MediaItem 还未 ready，注册一个一次性监听器等待 Item 准备就绪
            controller.addListener(
                object : Player.Listener {
                    override fun onMediaItemTransition(mediaItem: MediaItem?, reason: Int) {
                        if (mediaItem != null) {
                            updateMetadata(mediaItem)
                            controller.removeListener(this)
                        }
                    }
                },
            )
        }

        updatePlayModeIcon()
        handler.post(updateProgressAction)
        if (controller.isPlaying) handler.post(discRotationRunnable)
    }

    private fun setupLyrics() {
        lyricsAdapter = LyricsAdapter(
            onItemClick = {
                // 平板模式下点击歌词暂无特定动作
            }
        ) { time ->
            controller.seekTo(time)
        }
        val layoutManager = LinearLayoutManager(activity)
        rvLyrics?.layoutManager = layoutManager
        rvLyrics?.adapter = lyricsAdapter
        
        rvLyrics?.addOnScrollListener(
            object : RecyclerView.OnScrollListener() {
                private val resumeRunnable = Runnable { rvLyrics?.setTag(R.id.bottom_container, false) }

            override fun onScrollStateChanged(recyclerView: RecyclerView, newState: Int) {
                if (newState == RecyclerView.SCROLL_STATE_DRAGGING) {
                    rvLyrics?.setTag(R.id.bottom_container, true)
                    handler.removeCallbacks(resumeRunnable)
                } else if (newState == RecyclerView.SCROLL_STATE_IDLE) {
                    handler.postDelayed(resumeRunnable, 3000)
                }
            }
        })
    }

    private fun setupListeners() {
        btnPlayPause?.setOnClickListener {
            if (controller.isPlaying) controller.pause() else controller.play()
        }
        btnPrev?.setOnClickListener { 
            controller.seekToPreviousMediaItem()
        }
        btnNext?.setOnClickListener { 
            controller.seekToNextMediaItem()
            controller.play()
        }
        btnPlayMode?.setOnClickListener { togglePlayMode() }
        btnMore?.setOnClickListener { toggleFavorite() }

        tvArtist?.setOnClickListener {
            val currentItem = controller.currentMediaItem ?: return@setOnClickListener
            val extras = currentItem.mediaMetadata.extras ?: return@setOnClickListener
            val artistId = extras.getString("artist_id")
            val artistName = currentItem.mediaMetadata.artist?.toString() ?: activity.getString(R.string.artists_title)

            if (artistId != null) {
                (activity as? HomeActivity)?.let { activity ->
                    val fragment = LibraryFragment().apply {
                        arguments = android.os.Bundle().apply {
                            putString("artist_id", artistId)
                            putString("artist_name", artistName)
                        }
                    }
                    activity.replaceFragment(fragment, "artist_$artistId")
                }
            }
        }
        
        tvTitle?.setOnClickListener {
            val mediaId = controller.currentMediaItem?.mediaId ?: return@setOnClickListener
            (activity as? HomeActivity)?.let { activity ->
                val fragment = LibraryFragment().apply {
                    arguments = android.os.Bundle().apply {
                        putString("target_item_id", mediaId)
                    }
                }
                activity.replaceFragment(fragment, "library_locate")
            }
        }

        rlDisc?.setOnClickListener { 
            // 平板模式下，可以在这里触发一些视觉反馈
        }

        setupVolumeTouch()
        setupQualityClick()


        
        seekBar?.setOnSeekBarChangeListener(object : SeekBar.OnSeekBarChangeListener {
            override fun onProgressChanged(s: SeekBar?, p: Int, fromUser: Boolean) {
                if (fromUser) tvCurrentTime?.text = formatTime(p.toLong())
            }
            override fun onStartTrackingTouch(s: SeekBar?) {}
            override fun onStopTrackingTouch(s: SeekBar?) {
                s?.let { 
                    MediaItemUtils.seekToPosition(controller, it.progress.toLong())
                }
            }
        })
    }

    private val playerListener = object : Player.Listener {
        override fun onMediaItemTransition(mediaItem: MediaItem?, reason: Int) {
            // 彻底防止音质切换 (Playlist 变更但歌曲未变) 导致封面被清空或抖动
            val currentMediaId = controller.currentMediaItem?.mediaId?.split("_")?.firstOrNull()
            val incomingMediaId = mediaItem?.mediaId?.split("_")?.firstOrNull()
            if ((reason == Player.MEDIA_ITEM_TRANSITION_REASON_PLAYLIST_CHANGED) && (currentMediaId == incomingMediaId)) {
                // 如果是同一个歌曲更新（如音质转码），绝不重置全部元数据与封面！
                // 仅更新音质标签、收藏状态即可
                mediaItem?.let { updateAudioQuality(it) }
                return
            }
            updateMetadata(mediaItem)
        }
        override fun onIsPlayingChanged(isPlaying: Boolean) {
            btnPlayPause?.setImageResource(if (isPlaying) R.drawable.ic_pause_vector else R.drawable.ic_play_vector)
            updateNeedle(isPlaying)
            if (isPlaying) handler.post(discRotationRunnable) else handler.removeCallbacks(discRotationRunnable)
        }
        override fun onRepeatModeChanged(repeatMode: Int) { updatePlayModeIcon() }
        override fun onShuffleModeEnabledChanged(enabled: Boolean) { updatePlayModeIcon() }
        override fun onMediaMetadataChanged(mediaMetadata: androidx.media3.common.MediaMetadata) {
            updateFavoriteIcon(mediaMetadata.extras?.getBoolean("is_favorite", false) ?: false)
        }
    }

    private fun updateMetadata(item: MediaItem?) {
        val isDark = (activity as? HomeActivity)?.isDarkForce() ?: true
        
        if (item == null) {
            tvTitle?.text = activity.getString(R.string.not_playing)
            tvArtist?.text = ""
            tvAudioQuality?.visibility = View.GONE
            ivAlbumArt?.setImageResource(R.drawable.disk)
            return
        }
        val metadata = item.mediaMetadata
        
        val textColorPrimary = if (isDark) Color.WHITE else Color.BLACK
        val textColorSecondary = if (isDark) 0xB3FFFFFF.toInt() else 0xE6000000.toInt()
        val iconTint = if (isDark) Color.WHITE else Color.BLACK
        val iconTintSecondary = if (isDark) 0xB3FFFFFF.toInt() else 0x99000000.toInt()

        tvTitle?.apply {
            text = metadata.title ?: "Unknown"
            setTextColor(textColorPrimary)
            setShadowLayer(if (isDark) 10f else 0f, 0f, 4f, if (isDark) 0xCC000000.toInt() else Color.TRANSPARENT)
            isSelected = true
            requestFocus()
        }
        tvArtist?.apply {
            val artist = (metadata.artist ?: "Unknown Artist").toString().replace("\n", " ")
            val album = metadata.albumTitle?.toString()?.replace("\n", " ")
            text = if (album.isNullOrEmpty()) artist else "$artist - $album"
            setTextColor(if (isDark) 0xE6FFFFFF.toInt() else 0xE6000000.toInt())
            setShadowLayer(if (isDark) 8f else 0f, 0f, 2f, if (isDark) 0x99000000.toInt() else Color.TRANSPARENT)
            isSelected = true
            requestFocus()
        }
        
        tvCurrentTime?.setTextColor(textColorSecondary)
        tvTotalTime?.setTextColor(textColorSecondary)
        btnPrev?.imageTintList = android.content.res.ColorStateList.valueOf(iconTint)
        btnPlayPause?.imageTintList = android.content.res.ColorStateList.valueOf(iconTint)
        btnNext?.imageTintList = android.content.res.ColorStateList.valueOf(iconTint)
        btnPlayMode?.imageTintList = android.content.res.ColorStateList.valueOf(iconTintSecondary)
        seekBar?.progressTintList = android.content.res.ColorStateList.valueOf(textColorPrimary)
        seekBar?.thumbTintList = android.content.res.ColorStateList.valueOf(textColorPrimary)
        
        val mediaId = item.mediaId
        val itemId = mediaId.substringBefore('_')
        
        val prefs = activity.getSharedPreferences("embysic_prefs", Context.MODE_PRIVATE)
        val serverUrl = prefs.getString("server_url", "")?.trimEnd('/') ?: ""
        val accessToken = prefs.getString("access_token", "") ?: ""
        
        // 显式构造 Emby 图片请求 URL（图片接口需要鉴权，api_key 也要带上）
        val imageUrl = "$serverUrl/emby/Items/$itemId/Images/Primary?MaxWidth=800&api_key=$accessToken"
        // 没有真封面时不要再往 404 的地址上撞，先看本地补过的封面，再决定要不要去网易云拉
        val hasEmbyArt = metadata.extras?.getBoolean("has_primary_image", false) ?: false
        val cachedCover = CoverResolver.coverFile(activity, itemId).takeIf { it.exists() && it.length() > 0 }

        val imageModel: Any? = when {
            cachedCover != null -> cachedCover
            hasEmbyArt -> imageUrl
            else -> null
        }
        if (imageModel != null) {
            ivAlbumArt?.load(imageModel) {
                crossfade(600)
                placeholder(R.drawable.disk)
                error(R.drawable.disk)
                addHeader("X-Emby-Authorization", "MediaBrowser Token=\"$accessToken\"")
            }
        }
        if (cachedCover == null) {
            activity.lifecycleScope.launch {
                // 先按 Emby 候选地址逐张试，实在没有再去网易云
                val candidates = metadata.extras?.getStringArrayList("image_candidates").orEmpty()
                val ok = CoverResolver.ensureFromCandidates(activity, itemId, candidates) ||
                    CoverResolver.ensure(
                        context = activity,
                        itemId = itemId,
                        title = metadata.title?.toString(),
                        artist = metadata.artist?.toString(),
                        album = metadata.albumTitle?.toString(),
                    )
                if (ok) {
                    ivAlbumArt?.load(CoverResolver.coverFile(activity, itemId)) {
                        crossfade(500)
                        placeholder(R.drawable.disk)
                    }
                }
            }
        }
        
        // 只有在明确没有其他可用图片时，再尝试同步网易云
        syncNeteaseData(item)

        updateFavoriteIcon(metadata.extras?.getBoolean("is_favorite", false) ?: false)
        updateAudioQuality(item)
        
        // 加载歌词
        val cached = LyricUtils.lyricsCache[itemId] ?: run {
            val lyricPrefs = activity.getSharedPreferences("lyrics_disk_cache", Context.MODE_PRIVATE)
            val cachedJson = lyricPrefs.getString(itemId, null)
            if (cachedJson != null) {
                try {
                    val type = object : com.google.gson.reflect.TypeToken<List<LrcLine>>() {}.type
                    val diskLines: List<LrcLine> = com.google.gson.Gson().fromJson(cachedJson, type)
                    LyricUtils.lyricsCache.put(itemId, diskLines)
                    diskLines
                } catch (_: Exception) { null }
            } else null
        }

        if (cached != null) {
            lyricsAdapter?.lines = cached
        } else {
            fetchEmbyLyricsThenFallback(item)
        }
    }

    private fun fetchEmbyLyricsThenFallback(item: MediaItem) {
        val itemId = item.mediaId.substringBefore('_')
        val metadata = item.mediaMetadata

        activity.lifecycleScope.launch {
            // 1. 优先用 Emby 内置歌词（歌词以字幕流形式存在，走 Subtitles/{index}/Stream.js）
            val embyLines = EmbyLyrics.fetch(
                context = activity,
                itemId = itemId,
                mediaSourceId = metadata.extras?.getString("media_source_id"),
                title = metadata.title?.toString(),
                artist = metadata.artist?.toString(),
            )

            if (embyLines.isNotEmpty()) {
                LyricUtils.lyricsCache.put(itemId, embyLines)
                activity.getSharedPreferences("lyrics_disk_cache", Context.MODE_PRIVATE).edit {
                    putString(itemId, com.google.gson.Gson().toJson(embyLines))
                }
                if (controller.currentMediaItem?.mediaId?.substringBefore('_') == itemId) {
                    lyricsAdapter?.lines = embyLines
                }
                return@launch
            }

            // 2. 服务端无内置歌词时降级到网易云
            syncNeteaseData(item)
        }
    }

    private fun syncNeteaseData(item: MediaItem) {
        val baseId = item.mediaId.substringBefore('_')
        val metadata = item.mediaMetadata
        val durationMs = controller.duration.let { if (it > 0) it else metadata.extras?.getLong("duration_ms") ?: 0L }
        
        activity.lifecycleScope.launch {
            LyricUtils.fetchNeteaseMetadata(
                context = activity,
                itemId = baseId,
                title = metadata.title?.toString(),
                artist = metadata.artist?.toString(),
                album = metadata.albumTitle?.toString(),
                durationMs = durationMs,
                onCoverReady = { source ->
                    if (controller.currentMediaItem?.mediaId?.substringBefore('_') == baseId) {
                        ivAlbumArt?.load(source) {
                            crossfade(600)
                            placeholder(R.drawable.disk)
                        }
                    }
                },
                onLyricsReady = { lines ->
                    if (controller.currentMediaItem?.mediaId?.substringBefore('_') == baseId) {
                        lyricsAdapter?.lines = lines
                    }
                },
            )
        }
    }

    private fun updateAudioQuality(item: MediaItem) {
        val extras = item.mediaMetadata.extras ?: return
        val isDark = (activity as? HomeActivity)?.isDarkForce() ?: true
        val codec = extras.getString("codec", activity.getString(R.string.unknown_codec))
        val bitrate = extras.getInt("bitrate", 0) / 1000
        val isTranscoding = extras.getBoolean("is_transcoding", false)
        val qualityText = if (!isTranscoding) activity.getString(R.string.source_playback, codec, bitrate) else activity.getString(R.string.transcoding, codec, bitrate)
        tvAudioQuality?.apply {
            text = qualityText
            setTextColor(
                if (!isTranscoding) {
                    if (isDark) 0xFFFF6A35.toInt() else 0xFFF0541E.toInt()   // Honey Bead ember
                } else {
                    if (isDark) 0xFFA09C92.toInt() else 0xFF77746D.toInt()   // Honey Bead secondary
                },
            )
            visibility = View.VISIBLE
        }
    }

    private fun setupQualityClick() {
        var qualityClickCount = 0
        var lastClickTime = 0L
        tvAudioQuality?.setOnClickListener {
            val currentTime = System.currentTimeMillis()
            if ((currentTime - lastClickTime) < 500) qualityClickCount++ else qualityClickCount = 1
            lastClickTime = currentTime
            if (qualityClickCount >= 5) {
                qualityClickCount = 0
                MediaItemUtils.isForceDirectMode = !MediaItemUtils.isForceDirectMode
                val currentPos = controller.currentPosition
                val currentItem = controller.currentMediaItem ?: return@setOnClickListener
                val itemId = currentItem.mediaMetadata.extras?.getString("item_id") ?: return@setOnClickListener
                val service = RetrofitClient.getEmbyApiService(activity) ?: return@setOnClickListener
                activity.lifecycleScope.launch {
                    try {
                        val prefs = activity.getSharedPreferences("embysic_prefs", Context.MODE_PRIVATE)
                        val serverUrl = prefs.getString("server_url", "") ?: ""
                        val accessToken = prefs.getString("access_token", "") ?: ""
                        val userId = prefs.getString("user_id", "") ?: ""
                        val embyItem = service.getItem(userId, itemId, "MediaBrowser Token=\"$accessToken\"")
                        val newItem = MediaItemUtils.buildMediaItem(
                            activity, 
                            embyItem, 
                            serverUrl, 
                            accessToken, 
                            userId, 
                            forceDirect = MediaItemUtils.isForceDirectMode,
                            existingMetadata = currentItem.mediaMetadata
                        )
                        controller.setMediaItem(newItem)
                        controller.seekTo(currentPos)
                        controller.prepare()
                        controller.play()
                        
                        // 彻底避免触发 updateMetadata，仅同步关键状态
                        val metadata = newItem.mediaMetadata
                        tvTitle?.text = metadata.title ?: "Unknown"
                        tvArtist?.text = (metadata.artist ?: "Unknown Artist").toString()
                        updateAudioQuality(newItem)
                        updateFavoriteIcon(metadata.extras?.getBoolean("is_favorite", false) ?: false)
                        
                        // 强制显式刷新一下封面，确保它读取的是最新的 newItem
                        val currentTag = ivAlbumArt?.getTag(R.id.ivAlbumArt)
                        val hasEmbyArt = metadata.extras?.getBoolean("has_primary_image", false) ?: false
                        val imageUrl = metadata.extras?.getString("image_url")
                        val baseId = newItem.mediaId.substringBefore('_')
                        val cached = CoverResolver.coverFile(activity, baseId).takeIf { it.exists() && it.length() > 0 }
                        // 本地缓存最可信：Emby 那个地址可能是空壳专辑的 404，不能压住真图
                        if (cached != null) {
                            if (currentTag != cached.path) {
                                ivAlbumArt?.load(cached) {
                                    crossfade(300)
                                    listener(onSuccess = { _, _ ->
                                        ivAlbumArt?.setTag(R.id.ivAlbumArt, cached.path)
                                    })
                                }
                            }
                        } else if (hasEmbyArt && !imageUrl.isNullOrEmpty()) {
                            if (currentTag != imageUrl) {
                                ivAlbumArt?.load(imageUrl.toUri()) {
                                    crossfade(600)
                                    listener(onSuccess = { _, _ ->
                                        ivAlbumArt?.setTag(R.id.ivAlbumArt, imageUrl)
                                    })
                                }
                            }
                        } else {
                            // 换到一首 Emby 没封面的歌：先清掉上一首的图，再用在线补
                            ivAlbumArt?.load(R.drawable.disk) {
                                crossfade(300)
                                placeholder(R.drawable.disk)
                                error(R.drawable.disk)
                            }
                        }
                        if (cached == null) {
                            activity.lifecycleScope.launch {
                                val candidates = metadata.extras?.getStringArrayList("image_candidates").orEmpty()
                                val ok = CoverResolver.ensureFromCandidates(activity, baseId, candidates) ||
                                    CoverResolver.ensure(
                                        context = activity,
                                        itemId = baseId,
                                        title = metadata.title?.toString(),
                                        artist = metadata.artist?.toString(),
                                        album = metadata.albumTitle?.toString(),
                                    )
                                if (ok) {
                                    ivAlbumArt?.load(CoverResolver.coverFile(activity, baseId)) {
                                        crossfade(500)
                                        placeholder(R.drawable.disk)
                                    }
                                }
                            }
                        }
                    } catch (e: Exception) { e.printStackTrace() }
                }
            }
        }
    }

    @android.annotation.SuppressLint("ClickableViewAccessibility")
    private fun setupVolumeTouch() {
        var startX = 0f
        var startVolume = 0
        bottomTouchArea?.setOnTouchListener { v, event ->
            val audioManager = (activity.getSystemService(Context.AUDIO_SERVICE) as? android.media.AudioManager) ?: return@setOnTouchListener false
            val maxVolume = audioManager.getStreamMaxVolume(android.media.AudioManager.STREAM_MUSIC)
            val currentVolume = audioManager.getStreamVolume(android.media.AudioManager.STREAM_MUSIC)
            when (event.action) {
                android.view.MotionEvent.ACTION_DOWN -> {
                    startX = event.x
                    startVolume = currentVolume
                    sbVolumeHint?.max = maxVolume
                    sbVolumeHint?.progress = currentVolume
                    volumeDotView?.setVolume(if (maxVolume > 0) currentVolume.toFloat() / maxVolume else 0f)
                    handler.removeCallbacks(hideVolumeHintRunnable)
                    llVolumeHint?.alpha = 1f
                    llVolumeHint?.visibility = View.VISIBLE
                    volumeDotView?.setTouchPosition(event.x, pressed = true)
                    volumeDotView?.animate()?.alpha(1f)?.setDuration(200)?.start()
                    true
                }
                android.view.MotionEvent.ACTION_MOVE -> {
                    val deltaX = event.x - startX
                    val sensitivityWidth = v.width / 3f
                    val targetVolume = (startVolume + ((deltaX / sensitivityWidth) * maxVolume).toInt()).coerceIn(0, maxVolume)
                    audioManager.setStreamVolume(android.media.AudioManager.STREAM_MUSIC, targetVolume, 0)
                    sbVolumeHint?.progress = targetVolume
                    volumeDotView?.setVolume(if (maxVolume > 0) targetVolume.toFloat() / maxVolume else 0f)
                    volumeDotView?.setTouchPosition(event.x, pressed = true)
                    true
                }
                android.view.MotionEvent.ACTION_UP, android.view.MotionEvent.ACTION_CANCEL -> {
                    handler.postDelayed(hideVolumeHintRunnable, 2000)
                    volumeDotView?.setTouchPosition(event.x, pressed = false)
                    volumeDotView?.animate()?.alpha(0f)?.setDuration(200)?.start()
                    true
                }
                else -> false
            }
        }
    }

    private fun updateUIProgress(player: Player) {
        val duration = player.duration.let { if (it > 0) it else player.currentMediaItem?.mediaMetadata?.extras?.getLong("duration_ms") ?: 0L }
        val current = player.currentPosition
        if (duration > 0) {
            seekBar?.max = duration.toInt()
            seekBar?.progress = current.toInt()
            tvTotalTime?.text = formatTime(duration)
            tvCurrentTime?.text = formatTime(current)
            val isUserScrolling = (rvLyrics?.getTag(R.id.bottom_container) as? Boolean) ?: false
            lyricsAdapter?.updateActiveLine(current)?.let { index ->
                if ((index != -1) && !isUserScrolling) {
                    (rvLyrics?.layoutManager as? LinearLayoutManager)?.scrollToPositionWithOffset(index, (rvLyrics?.height ?: 0) / 4)
                }
            }
        }
    }

    private fun updateNeedle(playing: Boolean) {
        ivNeedle?.animate()?.rotation(if (playing) -8f else -35f)?.setDuration(400)?.start()
    }

    private fun togglePlayMode() {
        // 单键循环：顺序 → 列表循环 → 单曲循环 → 随机，状态统一存进 PlaybackMode
        val oldShuffle = PlaybackMode.shuffle
        val nextShuffle: Boolean
        val nextRepeat: Int
        val hint: String
        when {
            oldShuffle -> {
                nextShuffle = false
                nextRepeat = Player.REPEAT_MODE_OFF
                hint = activity.getString(R.string.repeat_off)
            }
            PlaybackMode.repeatMode == Player.REPEAT_MODE_OFF -> {
                nextShuffle = false
                nextRepeat = Player.REPEAT_MODE_ALL
                hint = activity.getString(R.string.repeat_all)
            }
            PlaybackMode.repeatMode == Player.REPEAT_MODE_ALL -> {
                nextShuffle = false
                nextRepeat = Player.REPEAT_MODE_ONE
                hint = activity.getString(R.string.repeat_one)
            }
            else -> {
                nextShuffle = true
                nextRepeat = Player.REPEAT_MODE_ALL
                hint = activity.getString(R.string.shuffle)
            }
        }
        PlaybackMode.setShuffle(activity, nextShuffle)
        PlaybackMode.setRepeat(activity, nextRepeat)
        if (controller.shuffleModeEnabled) controller.shuffleModeEnabled = false
        controller.repeatMode = nextRepeat
        if (oldShuffle != nextShuffle) (activity as? HomeActivity)?.updatePlaylistByMode(nextShuffle)
        updatePlayModeUI(nextShuffle, nextRepeat, hint)
    }

    private fun updatePlayModeIcon() { updatePlayModeUI(PlaybackMode.shuffle, PlaybackMode.repeatMode, null) }

    private fun updatePlayModeUI(shuffleEnabled: Boolean, repeatMode: Int, hint: String?) {
        val resId = when {
            shuffleEnabled -> R.drawable.ic_shuffle_vector
            repeatMode == Player.REPEAT_MODE_ONE -> R.drawable.ic_repeat_one_vector
            repeatMode == Player.REPEAT_MODE_ALL -> R.drawable.ic_repeat_vector
            else -> R.drawable.ic_sequential_vector
        }
        btnPlayMode?.setImageResource(resId)
        val text = hint ?: when {
            shuffleEnabled -> activity.getString(R.string.shuffle)
            repeatMode == Player.REPEAT_MODE_ONE -> activity.getString(R.string.repeat_one)
            else -> activity.getString(R.string.repeat_all)
        }
        showPlayModeHint(text)
    }

    private fun showPlayModeHint(text: String) {
        tvPlayModeHint?.text = text
        tvPlayModeHint?.isVisible = true
        tvPlayModeHint?.alpha = 1f
        handler.removeCallbacks(hidePlayModeHintRunnable)
        handler.postDelayed(hidePlayModeHintRunnable, 2000)
    }

    private val hidePlayModeHintRunnable = Runnable {
        tvPlayModeHint?.animate()?.alpha(0f)?.setDuration(500)?.withEndAction { tvPlayModeHint?.isVisible = false }?.start()
    }

    private val hideVolumeHintRunnable = Runnable {
        llVolumeHint?.animate()?.alpha(0f)?.setDuration(500)?.withEndAction { llVolumeHint?.visibility = View.INVISIBLE }?.start()
    }

    fun onConfigurationChanged() { updateMetadata(controller.currentMediaItem) }

    private fun formatTime(ms: Long): String {
        val totalSeconds = ms / 1000
        val minutes = totalSeconds / 60
        val seconds = totalSeconds % 60
        return String.format(Locale.getDefault(), "%02d:%02d", minutes, seconds)
    }

    private fun updateFavoriteIcon(isFavorite: Boolean) {
        btnMore?.setImageResource(if (isFavorite) R.drawable.ic_heart else R.drawable.ic_heart_border)
        btnMore?.imageTintList = android.content.res.ColorStateList.valueOf(
            if (isFavorite) {
                0xFFF0541E.toInt()   // Honey Bead ember
            } else if ((activity as? HomeActivity)?.isDarkForce() == true) {
                0xFFA9A69F.toInt()
            } else {
                0xFFA9A69F.toInt()
            },
        )
    }

    private fun toggleFavorite() {
        val currentItem = controller.currentMediaItem ?: return
        val itemId = currentItem.mediaId
        val extras = currentItem.mediaMetadata.extras ?: return
        val isFavorite = extras.getBoolean("is_favorite", false)
        val service = RetrofitClient.getEmbyApiService(activity) ?: return
        
        activity.lifecycleScope.launch {
            try {
                val prefs = activity.getSharedPreferences("embysic_prefs", Context.MODE_PRIVATE)
                val userId = prefs.getString("user_id", "") ?: ""
                val accessToken = prefs.getString("access_token", "") ?: ""
                val authHeader = "MediaBrowser Token=\"$accessToken\""
                
                // Calculate position for animation before potential UI changes
                val loc = IntArray(2)
                btnMore?.getLocationInWindow(loc)
                val centerX = loc[0] + ((btnMore?.width ?: 0) / 2f)
                val centerY = loc[1] + ((btnMore?.height ?: 0) / 2f)

                if (isFavorite) {
                    service.unmarkFavorite(userId, itemId, authHeader)
                    heartLayout?.shatterHeart(centerX, centerY)
                } else {
                    service.markFavorite(userId, itemId, authHeader)
                    repeat(3) {
                        handler.postDelayed({
                            heartLayout?.addHeart(centerX, centerY)
                        }, it * 100L)
                    }
                }
                
                extras.putBoolean("is_favorite", !isFavorite)
                updateFavoriteIcon(!isFavorite)
            } catch (e: Exception) { e.printStackTrace() }
        }
    }
}
