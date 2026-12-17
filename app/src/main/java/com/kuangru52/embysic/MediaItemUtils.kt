package com.kuangru52.embysic

import android.content.Context
import android.graphics.Bitmap
import android.os.Bundle
import android.provider.Settings
import androidx.annotation.OptIn
import androidx.core.content.edit
import androidx.core.net.toUri
import androidx.media3.common.MediaItem
import androidx.media3.common.MediaMetadata
import androidx.media3.common.MimeTypes
import androidx.media3.common.util.UnstableApi
import java.io.File
import java.io.FileOutputStream
import java.util.UUID

object MediaItemUtils {
    /**
     * 获取设备唯一 ID，用于 Emby 会话识别
     */
    @Suppress("HardwareIds")
    fun getDeviceId(context: Context): String {
        return Settings.Secure.getString(context.contentResolver, Settings.Secure.ANDROID_ID) ?: "123456"
    }

    /**
     * 获取设备市场名称 (如 "Xiaomi Pad 6S Pro 12.4") 而不是认证型号 (如 "24018RPACC")
     */
    @Suppress("PrivateApi", "DiscouragedPrivateApi")
    fun getDeviceName(context: Context): String {
        var name = ""
        
        try {
            name = Settings.Global.getString(context.contentResolver, "device_name") ?: ""
        } catch (_: Exception) {}

        if (name.isBlank()) {
            val props = arrayOf(
                "ro.product.odm.marketname",
                "ro.product.marketname",
                "ro.config.marketing_name",
                "ro.product.model.name",
                "ro.product.nickname",
            )
            try {
                val systemProperties = Class.forName("android.os.SystemProperties")
                val getMethod = systemProperties.getMethod("get", String::class.java, String::class.java)
                for (prop in props) {
                    val value = getMethod.invoke(null, prop, "") as String
                    if (value.isNotBlank()) {
                        name = value
                        break
                    }
                }
            } catch (_: Exception) {}
        }

        if (name.isBlank()) {
            try {
                val file = File("/vendor/odm/etc/build.prop")
                if (file.exists() && file.canRead()) {
                    file.useLines { lines ->
                        for (line in lines) {
                            if (line.startsWith("ro.product.odm.marketname=")) {
                                val value = line.substringAfter("=").trim()
                                if (value.isNotBlank()) {
                                    name = value
                                    break
                                }
                            }
                        }
                    }
                }
            } catch (_: Exception) {}
        }

        if (name.isBlank()) {
            name = android.os.Build.MODEL
        }
        return name
    }

    /**
     * 播放质量开关：默认走服务端转码（256k AAC），省流量。
     * 只在本次 App 会话内有效，冷启动一律回到转码；想听源码要在播放页连点音质文案 5 次。
     */
    var isForceDirectMode = false

    /**
     * 本次会话里转码连续失败的次数。服务端没装 ffmpeg 或压不动某些文件时，
     * 每首歌都先试转码再兜底会多等好几秒；连着失败两次之后，本次会话直接走源码，
     * 不再每次都先撞一遍错误（冷启动会重置，仍然优先省流）。
     */
    @Volatile
    var transcodeFailCount = 0

    /**
     * 源码直连失败（比如 APE 这种 ExoPlayer 解不了的容器）时的兜底：
     * 用同一首歌的信息重建一个转码 MediaItem，让服务端现转 an AAC 流。
     */
    fun transcodeFallback(context: Context, item: MediaItem, startMs: Long = 0L): MediaItem? {
        val extras = item.mediaMetadata.extras ?: return null
        if (extras.getBoolean("is_transcoding", false)) return null
        val itemId = extras.getString("item_id") ?: return null
        val mediaSourceId = extras.getString("media_source_id") ?: itemId
        val sessionId = extras.getString("play_session_id")
            ?: UUID.randomUUID().toString().replace("-", "")

        val prefs = context.getSharedPreferences("embysic_prefs", Context.MODE_PRIVATE)
        val server = prefs.getString("server_url", "") ?: return null
        val token = prefs.getString("access_token", "") ?: return null
        if (server.isBlank() || token.isBlank()) return null

        val baseUrl = if (server.endsWith("/")) server else "$server/"
        val url = "${baseUrl}emby/Audio/$itemId/stream?api_key=$token" +
                "&DeviceId=${getDeviceId(context)}" +
                "&MediaSourceId=$mediaSourceId" +
                "&PlaySessionId=$sessionId" +
                "&MaxStreamingBitrate=256000" +
                "&AudioBitrate=256000" +
                "&AudioCodec=aac" +
                "&Container=aac" +
                "&Static=false" +
                "&EnableDirectPlay=false" +
                "&EnableDirectStream=false" +
                if (startMs > 0) "&StartPositionTicks=${startMs * 10000}" else ""

        val newExtras = Bundle(extras).apply {
            putString("play_session_id", sessionId)
            putInt("fallback_count", extras.getInt("fallback_count", 0) + 1)
            putString("codec", "AAC")
            putInt("bitrate", 256000)
            putBoolean("is_transcoding", true)
            putLong("real_start_ms", startMs)
        }

        return item.buildUpon()
            .setUri(url.toUri())
            .setMimeType(null)
            .setMediaMetadata(item.mediaMetadata.buildUpon().setExtras(newExtras).build())
            .build()
    }

    /**
     * 转码失败（服务端没装 ffmpeg、转码被拒、码率不被接受等）时的反向兜底：
     * 同一首改成源码直连，从当前进度接着播。默认播放策略是转码，所以没有这层兜底时
     * 只要服务端转不了码，点播放就是一句 Source error，彻底放不出声。
     */
    fun directFallback(context: Context, item: MediaItem, startMs: Long = 0L): MediaItem? {
        val extras = item.mediaMetadata.extras ?: return null
        if (!extras.getBoolean("is_transcoding", false)) return null
        val itemId = extras.getString("item_id") ?: return null
        val mediaSourceId = extras.getString("media_source_id") ?: itemId
        val sessionId = extras.getString("play_session_id")
            ?: UUID.randomUUID().toString().replace("-", "")

        val prefs = context.getSharedPreferences("embysic_prefs", Context.MODE_PRIVATE)
        val server = prefs.getString("server_url", "") ?: return null
        val token = prefs.getString("access_token", "") ?: return null
        if (server.isBlank() || token.isBlank()) return null

        val baseUrl = if (server.endsWith("/")) server else "$server/"
        val url = "${baseUrl}emby/Audio/$itemId/stream?api_key=$token" +
                "&Static=true" +
                "&MediaSourceId=$mediaSourceId" +
                "&PlaySessionId=$sessionId" +
                if (startMs > 0) "&StartPositionTicks=${startMs * 10000}" else ""

        val newExtras = Bundle(extras).apply {
            putInt("fallback_count", extras.getInt("fallback_count", 0) + 1)
            putBoolean("is_transcoding", false)
            putLong("real_start_ms", startMs)
            // 音质文案要跟着换回源码的真实容器，别还挂着转码时写下的 AAC 256kbps
            putString("codec", extras.getString("source_container").orEmpty().ifBlank { "SOURCE" }.uppercase())
            putInt("bitrate", 0)
        }
        transcodeFailCount += 1

        return item.buildUpon()
            .setUri(url.toUri())
            .setMimeType(null)
            .setMediaMetadata(item.mediaMetadata.buildUpon().setExtras(newExtras).build())
            .build()
    }

    @Suppress("UNUSED_PARAMETER")
    @OptIn(UnstableApi::class)
    fun buildMediaItem(
        context: Context,
        song: EmbyItem,
        serverUrl: String,
        accessToken: String,
        userId: String,
        startMs: Long = 0L,
        endMs: Long = 0L,
        forceDirect: Boolean = isForceDirectMode || transcodeFailCount >= 2,
        overrideSessionId: String? = null,
        existingMetadata: MediaMetadata? = null,
    ): MediaItem {
        val baseUrl = if (serverUrl.endsWith("/")) serverUrl else "$serverUrl/"
        val mediaSourceId = song.MediaSources?.firstOrNull()?.Id ?: song.Id
        val sessionId = overrideSessionId ?: UUID.randomUUID().toString().replace("-", "")
        val deviceId = getDeviceId(context)

        val finalUrl = if (forceDirect) {
            "${baseUrl}emby/Audio/${song.Id}/stream?api_key=$accessToken&Static=true&MediaSourceId=$mediaSourceId&PlaySessionId=$sessionId" +
                    if (startMs > 0) "&StartPositionTicks=${startMs * 10000}" else ""
        } else {
            "${baseUrl}emby/Audio/${song.Id}/stream?api_key=$accessToken" +
                    "&DeviceId=$deviceId" +
                    "&MediaSourceId=$mediaSourceId" +
                    "&PlaySessionId=$sessionId" +
                    "&MaxStreamingBitrate=256000" +
                    "&AudioBitrate=256000" +
                    "&AudioCodec=aac" +
                    "&Container=aac" +
                    "&Static=false" +
                    "&EnableDirectPlay=false" +
                    "&EnableDirectStream=false" +
                    if (startMs > 0) "&StartPositionTicks=${startMs * 10000}" else ""
        }

        val streamUrl = if (song.IsFolder) "" else finalUrl

        val durationMs = if (endMs > startMs) (endMs - startMs) else ((song.RunTimeTicks ?: 0L) / 10000)
        // primaryImageUrl 在没有图时也会退到 ParentId 拼一个 404 地址，所以先用 hasPrimaryImage() 判真伪，
        // 免得播放页/迷你条拿到一个永远加载失败的地址后彻底不去网上补封面。
        val hasEmbyArt = song.hasPrimaryImage()
        // 候选按可信度排队：自己的图 → 服务端标注的继承图 → 专辑图 → 父文件夹图。
        // 单张地址猜不准（空壳专辑会 404），播放页/迷你条/通知栏拿到列表后逐张试。
        val artCandidates = song.primaryImageCandidates(serverUrl, accessToken, 600)
        val artworkUrl = if (hasEmbyArt) artCandidates.firstOrNull() else null

        val source = song.MediaSources?.firstOrNull()
        val mimeType: String? = if (forceDirect) {
            when (source?.Container?.lowercase()) {
                "flac" -> MimeTypes.AUDIO_FLAC
                "mp3" -> MimeTypes.AUDIO_MPEG
                "wav" -> MimeTypes.AUDIO_WAV
                "ogg" -> MimeTypes.AUDIO_OGG
                "m4a", "aac" -> MimeTypes.AUDIO_AAC
                "opus" -> MimeTypes.AUDIO_OPUS
                else -> null
            }
        } else {
            null // 转码模式下由 ExoPlayer 自动嗅探格式，避免 ID3/ADTS 报 MimeType 错误
        }

        val extras = Bundle().apply {
            putString("item_id", song.Id)
            putString("parent_id", song.ParentId ?: song.AlbumId)
            putString("album_id", song.AlbumId)
            putString("path", song.Path)
            putString("media_source_id", mediaSourceId)
            putString("play_session_id", sessionId)
            putLong("duration_ms", durationMs)
            val codec = if (forceDirect) (source?.Container ?: "Source") else "AAC"
            val bitrate = if (forceDirect) (source?.Bitrate ?: 0) else 256000
            putString("codec", codec.uppercase())
            putString("source_container", source?.Container ?: "")
            putInt("bitrate", bitrate)
            putBoolean("is_transcoding", !forceDirect)
            putBoolean("is_favorite", song.UserData?.IsFavorite ?: false)
            putBoolean("has_primary_image", hasEmbyArt)
            putBoolean("has_lyrics", song.HasLyrics == true)
            putLong("real_start_ms", startMs)
            putString("parent_id", song.ParentId ?: song.AlbumId)
            
            val artistId = song.ArtistItems?.firstOrNull()?.Id ?: song.AlbumArtists?.firstOrNull()?.Id
            putString("artist_id", artistId)
            putString("image_url", artworkUrl ?: "")
            putStringArrayList("image_candidates", ArrayList(artCandidates))
        }

        val metadataBuilder = existingMetadata?.buildUpon() ?: MediaMetadata.Builder()
        metadataBuilder
            .setTitle(song.Name)
            .setDisplayTitle(song.Name)
            .setArtist(song.Artists?.joinToString(", ") ?: context.getString(R.string.unknown_artist))
            .setAlbumTitle(song.Album)
            .setAlbumArtist(song.AlbumArtists?.firstOrNull()?.Name ?: song.Artists?.firstOrNull())
            .setMediaType(MediaMetadata.MEDIA_TYPE_MUSIC)
            .setIsPlayable(true)
            .setExtras(extras)
        artworkUrl?.let { metadataBuilder.setArtworkUri(it.toUri()) }
        // 总时长必须先写进元数据：控制中心/通知栏在播放器还没 prepare 好时也要知道歌有多长，
        // 否则进度条只会显示 00:00 / 00:00 且无法拖动。
        if (durationMs > 0) metadataBuilder.setDurationMs(durationMs)
        // 通知栏在播放开始时立刻就要有封面，不能等异步网络回填；本地已缓存的封面直接读字节塞进元数据。
        cachedCoverBytes(context, song.Id)?.let {
            metadataBuilder.setArtworkData(it, MediaMetadata.PICTURE_TYPE_FRONT_COVER)
        }
        val metadata = metadataBuilder.build()

        val builder = MediaItem.Builder()
            .setUri(streamUrl.toUri())
            .setMediaId(if (startMs > 0) "${song.Id}_$startMs" else song.Id)
            .setClippingConfiguration(
                MediaItem.ClippingConfiguration.Builder()
                    .setStartPositionMs(startMs)
                    .apply { if (endMs > startMs) setEndPositionMs(endMs) }
                    .build(),
            )
            .setMediaMetadata(metadata)

        mimeType?.let { builder.setMimeType(it) }

        return builder.build()
    }

    /** 读取 PlaybackService 早前缓存的封面字节（key: 歌曲 id），没有就返回 null。 */
    private fun cachedCoverBytes(context: Context, itemId: String): ByteArray? {
        val path = context.getSharedPreferences("netease_covers", Context.MODE_PRIVATE)
            .getString(itemId, null) ?: return null
        val file = File(path)
        if (!file.exists()) return null
        return try {
            file.readBytes()
        } catch (_: Exception) {
            null
        }
    }

    fun saveCoverToFile(context: Context, itemId: String, bitmap: Bitmap): String? {
        val dir = File(context.cacheDir, "covers")
        if (!dir.exists()) dir.mkdirs()
        val file = File(dir, "$itemId.jpg")
        // 先写临时文件再原子改名：进程被杀时不会留下半截 jpg，
        // 否则下次所有页面都以为「已经有封面」，再也不会联网补图。
        val tmp = File(dir, "$itemId.jpg.tmp")
        return try {
            FileOutputStream(tmp).use {
                bitmap.compress(Bitmap.CompressFormat.JPEG, 90, it)
            }
            if (tmp.length() < 1024L) {
                tmp.delete()
                return null
            }
            if (file.exists()) file.delete()
            if (!tmp.renameTo(file)) {
                tmp.delete()
                return null
            }
            val path = file.absolutePath
            context.getSharedPreferences("netease_covers", Context.MODE_PRIVATE).edit {
                putString(itemId, path)
            }
            path
        } catch (e: Exception) {
            e.printStackTrace()
            tmp.delete()
            null
        }
    }

    fun bitmapToByteArray(bitmap: Bitmap): ByteArray {
        val stream = java.io.ByteArrayOutputStream()
        bitmap.compress(Bitmap.CompressFormat.JPEG, 85, stream)
        return stream.toByteArray()
    }

    @OptIn(UnstableApi::class)
    fun seekToPosition(player: androidx.media3.common.Player, targetMs: Long) {
        val extras = player.currentMediaItem?.mediaMetadata?.extras
        val injectDuration = extras?.getLong("duration_ms") ?: 0L
        val dur = if (player.duration > 0) player.duration else injectDuration
        val safeTargetMs = if (dur > 0) targetMs.coerceIn(0L, dur) else targetMs.coerceAtLeast(0L)

        player.seekTo(safeTargetMs)
    }
}
