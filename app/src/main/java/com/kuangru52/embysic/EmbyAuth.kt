package com.kuangru52.embysic

import android.content.Context

/**
 * Single place that builds the Emby authorization header.
 *
 * Emby ties a playback session to the DeviceId carried in this header, so every request that
 * reports playback must send the full identity - not the bare "MediaBrowser Token=..." form.
 */
object EmbyAuth {

    @Volatile private var cachedHeader: String? = null
    @Volatile private var cachedToken: String? = null

    fun header(context: Context): String {
        val app = context.applicationContext
        val prefs = app.getSharedPreferences("embysic_prefs", Context.MODE_PRIVATE)
        val token = prefs.getString("access_token", "") ?: ""

        cachedHeader?.let { if (token == cachedToken) return it }

        val built = "MediaBrowser Client=\"Embysic\", " +
            "Device=\"${MediaItemUtils.getDeviceName(app)}\", " +
            "DeviceId=\"${MediaItemUtils.getDeviceId(app)}\", " +
            "Version=\"${BuildConfig.VERSION_NAME}\", " +
            "Token=\"$token\""

        cachedToken = token
        cachedHeader = built
        return built
    }
}