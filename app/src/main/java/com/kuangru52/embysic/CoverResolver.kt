package com.kuangru52.embysic

import android.content.Context
import android.graphics.Bitmap
import android.graphics.drawable.BitmapDrawable
import android.util.Log
import coil.imageLoader
import coil.request.ImageRequest
import coil.request.SuccessResult
import coil.request.ErrorResult
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.sync.Semaphore
import kotlinx.coroutines.sync.withPermit
import kotlinx.coroutines.withContext
import java.io.File
import java.util.Collections

/**
 * 在线补封面。
 *
 * Emby 上没存封面的条目（单曲文件夹、内嵌图缺失的专辑）以前只能看占位海报：
 * 原来唯一的在线兜底藏在「打开歌词页 + Emby 无歌词」这条分支里，所以列表页永远不会补图。
 * 现在把这条路拆成独立能力，曲库列表 / 专辑详情 / 播放页都能直接调用：
 *
 *  - 网易云搜索（歌名 + 艺术家 + 专辑）→ 取最匹配那首的 `al.picUrl` → 下载 300px 小图；
 *  - 存到 `cache/covers/{itemId}.jpg`（与旧歌词兜底同一路径，播放器/通知栏/迷你条都会自动认）；
 *  - 同一条目并发只跑一次，失败的记在内存里不再重试，靠 [version] 通知 UI 重取。
 */
object CoverResolver {
    private const val TAG = "CoverResolver"
    private const val COVER_PARAM = "?param=300y300"

    /** 小于这个体积的「封面」一定是坏文件（真实 300px JPEG 普遍 5KB 以上） */
    private const val MIN_COVER_BYTES = 1024L

    /** 正在请求的条目，避免列表滚动时同一条目被打多次 */
    private val inFlight = Collections.synchronizedSet(mutableSetOf<String>())

    /** 已经确认补不到图的条目，本次进程内不再重试 */
    private val failed = Collections.synchronizedSet(mutableSetOf<String>())

    /** 正在按 Emby 候选地址试图的条目 */
    private val candidatesInFlight = Collections.synchronizedSet(mutableSetOf<String>())

    /** 全局并发闸门：一次滚动可能几十行同时缺图，放开会把网易云打成限流 */
    private val gate = Semaphore(2)

    /** Emby 候选地址的闸门：取的是自己的服务器，可以宽一点，否则一屏曲目要排队很久 */
    private val embyGate = Semaphore(4)

    private val _version = MutableStateFlow(0)

    /** 每补到一张图 +1，UI 用它当 remember key 重新读本地文件 */
    val version: StateFlow<Int> = _version

    fun coverFile(context: Context, itemId: String): File =
        File(File(context.cacheDir, "covers"), "$itemId.jpg")

    fun hasCover(context: Context, itemId: String): Boolean =
        itemId.isNotBlank() && coverFile(context, itemId).let { it.exists() && it.length() > 0 }

    /**
     * 体检本地封面缓存。
     *
     * 老版本在「取到图就算数」的地方会把半截文件、0 字节文件也落盘，
     * 之后所有页面看到 `文件存在` 就直接拿它当封面、不再联网补图，
     * 显示端解码失败 → 永远停在占位海报上。启动时清一遍，坏的删掉自然会被重新补。
     */
    suspend fun pruneBrokenCovers(context: Context) = withContext(Dispatchers.IO) {
        val dir = File(context.cacheDir, "covers")
        if (!dir.isDirectory) return@withContext
        val files = dir.listFiles() ?: return@withContext
        var removed = 0
        for (file in files) {
            if (!file.isFile) continue
            if (file.name.endsWith(".tmp")) {
                if (file.delete()) removed++
                continue
            }
            val broken = file.length() < MIN_COVER_BYTES || run {
                val opts = android.graphics.BitmapFactory.Options().apply { inJustDecodeBounds = true }
                android.graphics.BitmapFactory.decodeFile(file.absolutePath, opts)
                if (opts.outWidth <= 0 || opts.outHeight <= 0) {
                    true
                } else {
                    // 抽小图判纯白，避免把「Emby 的白板图」当封面留着
                    val small = android.graphics.BitmapFactory.decodeFile(
                        file.absolutePath,
                        android.graphics.BitmapFactory.Options().apply {
                            inSampleSize = (maxOf(opts.outWidth, opts.outHeight) / 96).coerceAtLeast(1)
                        },
                    )
                    val blank = small == null || isBlankImage(small)
                    small?.recycle()
                    blank
                }
            }
            if (broken) {
                if (file.delete()) removed++
            }
        }
        if (removed > 0) {
            Log.w(TAG, "pruned $removed broken covers")
            bump()
        }
    }

    private fun bump() {
        _version.value = _version.value + 1
    }

    /**
     * 没有本地封面时去网易云补一张。
     * @param allowRetry 专辑页先按专辑名找、失败后按第一首歌再找一次时用。
     * @return 是否已经拿到封面（含本地已存在）。
     */
    suspend fun ensure(
        context: Context,
        itemId: String,
        title: String?,
        artist: String?,
        album: String?,
        allowRetry: Boolean = false,
    ): Boolean {
        if (itemId.isBlank()) return false
        val app = context.applicationContext
        if (hasCover(app, itemId)) return true
        if (allowRetry) failed.remove(itemId)
        if (failed.contains(itemId)) return false
        if (!inFlight.add(itemId)) return false

        Log.w(TAG, "ensure $itemId title=$title artist=$artist album=$album")

        return try {
            val bitmap = gate.withPermit { queryCover(app, title, artist, album) }
            if (bitmap == null || isBlankImage(bitmap)) {
                failed.add(itemId)
                false
            } else {
                withContext(Dispatchers.IO) { MediaItemUtils.saveCoverToFile(app, itemId, bitmap) }
                failed.remove(itemId)
                bump()
                true
            }
        } catch (t: Throwable) {
            Log.w(TAG, "cover $itemId failed: ${t.message}")
            failed.add(itemId)
            false
        } finally {
            inFlight.remove(itemId)
        }
    }

    /**
     * 专辑级兜底。像「1单曲-华语」这种文件夹里塞了 23 首不同专辑的单曲，
     * 拿文件夹名去搜必然搜不到，所以失败后再用第一首歌去搜、取它所属专辑的封面。
     */
    suspend fun ensureForAlbum(
        context: Context,
        albumId: String,
        albumName: String?,
        artist: String?,
        firstTrackTitle: String?,
    ): Boolean {
        if (albumId.isBlank()) return false
        val byAlbum = if (!albumName.isNullOrBlank() && albumName.trim().length in 2..40) {
            ensure(context, albumId, albumName, artist, null)
        } else false
        if (byAlbum) return true
        if (firstTrackTitle.isNullOrBlank()) return false
        return ensure(context, albumId, firstTrackTitle, artist, albumName, allowRetry = true)
    }

    /**
     * Emby 侧候选地址兜底。
     *
     * 曲目自己没有图时，图可能挂在专辑条上、也可能只是父文件夹里的 folder.jpg，
     * 而 Emby 返回的 `AlbumPrimaryImageTag` 有时候指向一个空壳专辑（拿 tag 也 404）。
     * 这里按可信度逐张去取，第一张真能解码的就落盘到 `covers/{itemId}.jpg`，
     * 之后迷你条、播放页唱片、通知栏全都读同一份本地文件。
     */
    suspend fun ensureFromCandidates(context: Context, itemId: String, candidates: List<String>): Boolean {
        if (itemId.isBlank() || candidates.isEmpty()) return false
        val app = context.applicationContext
        if (hasCover(app, itemId)) return true
        if (!candidatesInFlight.add(itemId)) return false

        return try {
            for (url in candidates.distinct()) {
                // 专辑页一屏几十首会同时缺图，闸门别把服务端打满（自己服务器，放 4 路）
                val bitmap = embyGate.withPermit { loadBitmap(app, url, neteaseSizing = false) } ?: continue
                // Emby 对空壳专辑有时会回一张纯白图（200 + 全白像素），存下来就永远挡住网易云兜底
                if (isBlankImage(bitmap)) {
                    Log.w(TAG, "blank candidate $url")
                    continue
                }
                withContext(Dispatchers.IO) { MediaItemUtils.saveCoverToFile(app, itemId, bitmap) }
                bump()
                return true
            }
            false
        } catch (t: Throwable) {
            Log.w(TAG, "cover candidates $itemId failed: ${t.message}")
            false
        } finally {
            candidatesInFlight.remove(itemId)
        }
    }

    private suspend fun queryCover(
        context: Context,
        title: String?,
        artist: String?,
        album: String?,
    ): Bitmap? {
        val cleanTitle = title?.replace(Regex("\\s*[(\\[].*?[)\\]]"), "")?.trim().orEmpty()
        if (cleanTitle.isEmpty()) return null

        val api = RetrofitClient.neteaseApi
        // 多艺术家（"邵夷贝, GALA"）整个塞进搜索词会把结果打到别的歌上，再单独用第一位艺术家补一条
        val firstArtist = artist
            ?.split(',', '、', '/', '&', ';', '；')
            ?.firstOrNull()
            ?.trim()
        val queries = buildList {
            if (!firstArtist.isNullOrBlank() && !isUnknown(firstArtist)) add("$cleanTitle $firstArtist")
            if (!artist.isNullOrBlank() && !isUnknown(artist)) add("$cleanTitle $artist")
            if (!album.isNullOrBlank() && !isUnknown(album) && !album.equals(title, ignoreCase = true)) {
                add("$cleanTitle $album")
            }
            add(cleanTitle)
        }.distinct()

        for (query in queries) {
            val songs = runCatching { api.searchSong(query, limit = 10).result?.songs }
                .getOrNull()
                .orEmpty()
            if (songs.isEmpty()) continue

            // 借用歌词那套打分，但必须再过一道「歌名/艺术家确实对得上」的校验，
            // 否则 findBestMatch 在全是陌生结果时也会硬塞一个回来。
            val best = LyricUtils.findBestMatch(songs, cleanTitle, artist, album, 0L) ?: continue
            if (!looksLikeSameSong(best, cleanTitle, artist)) {
                Log.w(TAG, "netease reject $query -> ${best.name} / ${best.artists?.joinToString { it.name }}")
                continue
            }

            val detail = runCatching { api.getSongDetail("[{\"id\":${best.id}}]") }.getOrNull()
            val picUrl = detail?.songs?.firstOrNull()?.al?.picUrl
                ?.replace("http://", "https://")
                ?.takeIf { it.isNotBlank() }
                ?: continue

            Log.w(TAG, "netease hit $query -> $picUrl")

            loadBitmap(context, picUrl)?.let { return it }
        }
        Log.w(TAG, "netease miss: title=$cleanTitle artist=$artist album=$album")
        return null
    }

    private fun looksLikeSameSong(song: NeteaseSearchSong, title: String, artist: String?): Boolean {
        val targetTitle = LyricUtils.cleanString(title)
        if (targetTitle.isEmpty()) return false
        val songTitle = LyricUtils.cleanString(song.name)
        val titleOk = songTitle == targetTitle ||
            (songTitle.isNotEmpty() && (songTitle.contains(targetTitle) || targetTitle.contains(songTitle)))
        if (!titleOk) return false

        if (artist.isNullOrBlank() || isUnknown(artist)) return true
        val targetArtist = LyricUtils.cleanString(artist)
        if (targetArtist.isEmpty()) return true
        return song.artists?.any { neteaseArtist ->
            val name = LyricUtils.cleanString(neteaseArtist.name)
            name.isNotEmpty() && (name == targetArtist || targetArtist.contains(name) || name.contains(targetArtist))
        } == true
    }

    private suspend fun loadBitmap(context: Context, url: String, neteaseSizing: Boolean = true): Bitmap? {
        // 网易云的图走 ?param= 缩图；Emby 的地址自己带 MaxWidth，再拼就变成两个查询参数
        val sized = if (!neteaseSizing || url.contains("param=")) url else "$url$COVER_PARAM"
        val request = ImageRequest.Builder(context)
            .data(sized)
            .allowHardware(false)
            .build()
        val result = context.imageLoader.execute(request)
        return if (result is SuccessResult) {
            (result.drawable as? BitmapDrawable)?.bitmap
        } else {
            Log.w(TAG, "load failed ${sized.take(90)} -> ${(result as? ErrorResult)?.throwable?.message}")
            null
        }
    }

    private fun isUnknown(value: String): Boolean =
        value.contains("未知") || value.contains("Unknown", ignoreCase = true)

    /**
     * 判断一张图是不是「没有内容的白板」。
     *
     * Emby 对没有封面的空壳专辑，有时不是 404，而是 200 回一张全白图片；
     * 这种图存进缓存后，所有页面都以为封面已经有了，网易云兜底就再也不会触发
     * （表现就是唱片中间、列表缩略图是一块纯白）。抽 9×9 个点看亮度起伏即可。
     */
    fun isBlankImage(bitmap: Bitmap): Boolean {
        val w = bitmap.width
        val h = bitmap.height
        if (w <= 0 || h <= 0) return true
        var minL = 255
        var maxL = 0
        var sum = 0L
        var count = 0
        val stepX = (w / 8).coerceAtLeast(1)
        val stepY = (h / 8).coerceAtLeast(1)
        var x = 0
        while (x < w) {
            var y = 0
            while (y < h) {
                val c = bitmap.getPixel(x, y)
                val l = (0.299f * android.graphics.Color.red(c) +
                    0.587f * android.graphics.Color.green(c) +
                    0.114f * android.graphics.Color.blue(c)).toInt()
                if (l < minL) minL = l
                if (l > maxL) maxL = l
                sum += l
                count++
                y += stepY
            }
            x += stepX
        }
        if (count == 0) return true
        val avg = sum / count
        return (maxL - minL) <= 6 && avg >= 240
    }
}