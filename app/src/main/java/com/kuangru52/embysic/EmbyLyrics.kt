package com.kuangru52.embysic

import android.content.Context
import android.util.Log
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

/**
 * Reads timed lyrics from an Emby server.
 *
 * Emby has no `/Items/{id}/Lyrics` route: lyrics live in the item's MediaStreams as a Subtitle
 * stream (Codec = lrc / text / srt ...). The timed version is served by
 *
 *     GET /emby/Items/{itemId}/{mediaSourceId}/Subtitles/{index}/Stream.js
 *
 * which answers `{ "TrackEvents": [ { "Text": "...", "StartPositionTicks": 0 } ] }`.
 * Ticks are 10,000,000 per second, so `StartPositionTicks / 10_000` gives milliseconds.
 */
object EmbyLyrics {

    private val LYRIC_CODECS = setOf("lrc", "text", "txt", "srt", "subrip", "ass", "ssa", "vtt", "sub")

    /**
     * Returns the lyrics of [itemId], with the song title/artist prepended as untimed header lines.
     * Returns an empty list when the server has no lyrics for the item, so callers can fall back.
     */
    suspend fun fetch(
        context: Context,
        itemId: String,
        mediaSourceId: String? = null,
        title: String? = null,
        artist: String? = null,
    ): List<LrcLine> = withContext(Dispatchers.IO) {
        if (itemId.isBlank()) return@withContext emptyList()

        try {
            val prefs = context.applicationContext
                .getSharedPreferences("embysic_prefs", Context.MODE_PRIVATE)
            val userId = prefs.getString("user_id", "") ?: ""
            if (userId.isBlank()) return@withContext emptyList()

            val service = RetrofitClient.getEmbyApiService(context) ?: return@withContext emptyList()
            val auth = EmbyAuth.header(context)

            val item = service.getItem(userId, itemId, auth)
            val source = item.MediaSources?.firstOrNull { it.Id == mediaSourceId }
                ?: item.MediaSources?.firstOrNull()
                ?: return@withContext emptyList()

            val stream = source.MediaStreams?.firstOrNull { it.isLyricStream() }
                ?: return@withContext emptyList()
            val index = stream.Index ?: return@withContext emptyList()

            val events = service.getLyricTrackEvents(itemId, source.Id, index, auth)
                .TrackEvents
                .orEmpty()

            val lines = events.mapNotNull { event ->
                val text = event.Text?.replace("\r", "")?.trim().orEmpty()
                if (text.isEmpty()) {
                    null
                } else {
                    LrcLine((event.StartPositionTicks ?: 0L) / 10_000L, text)
                }
            }.sortedBy { it.timeMs }

            if (lines.isEmpty()) return@withContext emptyList()

            val header = buildList {
                title?.takeIf { it.isNotBlank() }?.let { add(LrcLine(-1, it)) }
                artist?.takeIf { it.isNotBlank() }?.let { add(LrcLine(-1, it)) }
            }
            header + lines
        } catch (e: Exception) {
            Log.d("EmbyLyrics", "No Emby lyrics for $itemId (${e.javaClass.simpleName})")
            emptyList()
        }
    }

    private fun MediaStream.isLyricStream(): Boolean {
        if (!Type.isNullOrEmpty() && !Type.equals("Subtitle", ignoreCase = true)) return false
        val codec = Codec?.lowercase() ?: return false
        return codec in LYRIC_CODECS
    }
}