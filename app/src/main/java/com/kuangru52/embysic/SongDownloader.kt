@file:Suppress("unused")

package com.kuangru52.embysic

import android.content.Context
import android.os.Environment
import android.util.Log
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.HttpUrl.Companion.toHttpUrlOrNull
import java.io.File
import java.io.FileOutputStream
import java.util.concurrent.ConcurrentHashMap
import java.util.concurrent.CopyOnWriteArrayList
import java.util.concurrent.Executors
import java.util.concurrent.TimeUnit

/**
 * Application-scoped download helper.
 * Public method signatures are kept compatible with the existing UI.
 */
object SongDownloader {
    private val executor = Executors.newFixedThreadPool(3)
    private val client = OkHttpClient.Builder()
        .connectTimeout(15, TimeUnit.SECONDS)
        .readTimeout(60, TimeUnit.SECONDS)
        .writeTimeout(30, TimeUnit.SECONDS)
        .retryOnConnectionFailure(true)
        .build()

    private val progressMap = ConcurrentHashMap<String, Int>()
    private val listeners = CopyOnWriteArrayList<(String, Int) -> Unit>()
    private val inFlight = HashSet<String>()
    private val pendingCallbacks = HashMap<String, MutableList<(File?) -> Unit>>()
    private val taskLock = Any()

    fun addProgressListener(listener: (String, Int) -> Unit) {
        listeners.addIfAbsent(listener)
    }

    fun removeProgressListener(listener: (String, Int) -> Unit) {
        listeners.remove(listener)
    }

    fun getProgress(itemId: String): Int = progressMap[itemId] ?: 0

    fun isDownloaded(itemId: String, context: Context? = null): Boolean {
        if (progressMap[itemId] == 100) return true
        if (context == null) return false
        val dir = context.getExternalFilesDir(Environment.DIRECTORY_DOWNLOADS) ?: return false
        val file = File(dir, "${safeFileId(itemId)}.aac")
        return file.isFile && file.length() > 0L
    }

    /** Downloads an Emby audio stream transcoded to AAC into app-private storage. */
    fun downloadSong(
        context: Context,
        itemId: String,
        baseUrl: String,
        token: String,
        userId: String,
        onComplete: (File?) -> Unit = {}
    ) {
        val appContext = context.applicationContext
        val dir = appContext.getExternalFilesDir(Environment.DIRECTORY_DOWNLOADS)
        if (dir == null || (!dir.exists() && !dir.mkdirs())) {
            onComplete(null)
            return
        }

        val safeFileId = safeFileId(itemId)
        val outputFile = File(dir, "$safeFileId.aac")
        if (outputFile.isFile && outputFile.length() > 0L) {
            progressMap[itemId] = 100
            onComplete(outputFile)
            return
        }

        synchronized(taskLock) {
            val callbacks = pendingCallbacks.getOrPut(itemId) { mutableListOf() }
            callbacks.add(onComplete)
            if (!inFlight.add(itemId)) return
        }

        executor.execute {
            var resultFile: File? = null
            val tempFile = File(dir, "$safeFileId.tmp")
            try {
                progressMap[itemId] = 1
                notifyProgress(itemId, 1)

                val normalizedBase = baseUrl.trimEnd('/') + "/"
                val parsedBase = normalizedBase.toHttpUrlOrNull()
                    ?: throw IllegalArgumentException("Invalid Emby server URL")
                val url = parsedBase.newBuilder()
                    .addPathSegment("emby")
                    .addPathSegment("Audio")
                    .addPathSegment(itemId)
                    .addPathSegment("universal")
                    .addQueryParameter("api_key", token)
                    .addQueryParameter("UserId", userId)
                    .addQueryParameter("DeviceId", MediaItemUtils.getDeviceId(appContext))
                    .addQueryParameter("MaxStreamingBitrate", "256000")
                    .addQueryParameter("AudioBitrate", "256000")
                    .addQueryParameter("Container", "aac")
                    .addQueryParameter("AudioCodec", "aac")
                    .addQueryParameter("TranscodingContainer", "aac")
                    .addQueryParameter("TranscodingProtocol", "http")
                    .build()

                // Authentication values are intentionally never logged.
                val request = Request.Builder()
                    .url(url)
                    .header("X-Emby-Token", token)
                    .build()

                client.newCall(request).execute().use { response ->
                    if (!response.isSuccessful) {
                        throw java.io.IOException("Emby download failed with HTTP ${response.code}")
                    }
                    val body = response.body ?: throw java.io.IOException("Empty download response")
                    val totalBytes = body.contentLength()
                    var downloadedBytes = 0L
                    var lastReportedProgress = 1

                    FileOutputStream(tempFile).use { output ->
                        body.byteStream().use { input ->
                            val buffer = ByteArray(64 * 1024)
                            while (true) {
                                val count = input.read(buffer)
                                if (count < 0) break
                                output.write(buffer, 0, count)
                                downloadedBytes += count

                                if (totalBytes > 0L) {
                                    val progress = ((downloadedBytes * 100L) / totalBytes)
                                        .toInt().coerceIn(1, 99)
                                    if (progress > lastReportedProgress) {
                                        lastReportedProgress = progress
                                        progressMap[itemId] = progress
                                        notifyProgress(itemId, progress)
                                    }
                                }
                            }
                        }
                        output.fd.sync()
                    }

                    if (!tempFile.isFile || tempFile.length() <= 0L) {
                        throw java.io.IOException("Downloaded file is empty")
                    }
                    if (outputFile.exists() && !outputFile.delete()) {
                        throw java.io.IOException("Unable to replace existing download")
                    }
                    if (!tempFile.renameTo(outputFile)) {
                        throw java.io.IOException("Unable to finalize downloaded file")
                    }
                    resultFile = outputFile
                }

                progressMap[itemId] = 100
                notifyProgress(itemId, 100)
            } catch (e: Exception) {
                tempFile.delete()
                progressMap.remove(itemId)
                Log.w("SongDownloader", "Download failed for item $itemId (${e.javaClass.simpleName})")
                notifyProgress(itemId, 0)
            } finally {
                tempFile.delete()
                completeCallbacks(itemId, resultFile)
            }
        }
    }

    private fun safeFileId(itemId: String): String =
        itemId.replace(Regex("[^A-Za-z0-9._-]"), "_").take(180).ifBlank { "unknown" }

    private fun notifyProgress(itemId: String, progress: Int) {
        listeners.forEach { listener ->
            try {
                listener(itemId, progress)
            } catch (e: Exception) {
                Log.w("SongDownloader", "Progress listener failed (${e.javaClass.simpleName})")
            }
        }
    }

    private fun completeCallbacks(itemId: String, file: File?) {
        val callbacks = synchronized(taskLock) {
            inFlight.remove(itemId)
            pendingCallbacks.remove(itemId)?.toList().orEmpty()
        }
        callbacks.forEach { callback ->
            try {
                callback(file)
            } catch (e: Exception) {
                Log.w("SongDownloader", "Completion callback failed (${e.javaClass.simpleName})")
            }
        }
    }

    fun getLocalFileUri(context: Context, itemId: String): android.net.Uri? {
        val dir = context.getExternalFilesDir(Environment.DIRECTORY_DOWNLOADS) ?: return null
        val file = File(dir, "${safeFileId(itemId)}.aac")
        return if (file.isFile && file.length() > 0L) android.net.Uri.fromFile(file) else null
    }
}
