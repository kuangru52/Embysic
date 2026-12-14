package com.kuangru52.embysic

import android.content.Context
import androidx.media3.common.Player

/**
 * 播放模式（随机 / 循环），语义与 Emby 官方客户端保持一致。
 *
 * 关键点：官方客户端只有「一套」随机机制——随机就是把当前的播放队列重排一次，
 * 之后上一首/下一首严格按队列前后走。ExoPlayer 自带的 shuffle 是「另一套」随机，
 * 两套叠在一起会导致上一首跳到的不是刚听过的那首，所以这里：
 *   - 随机状态存在这里（持久化，跨启动保留）
 *   - player.shuffleModeEnabled 永远保持 false，队列顺序由 updatePlaylistByMode 决定
 *   - 循环模式用 player.repeatMode 表达（OFF / ALL / ONE），同样持久化
 */
object PlaybackMode {
    private const val PREFS = "embysic_prefs"
    private const val KEY_REPEAT = "playback_repeat_mode"
    private const val KEY_SHUFFLE = "playback_shuffle"

    /** 默认与官方一致：不随机、不循环。 */
    @Volatile
    var shuffle: Boolean = false
        private set

    @Volatile
    var repeatMode: Int = Player.REPEAT_MODE_OFF
        private set

    fun restore(context: Context) {
        val prefs = context.getSharedPreferences(PREFS, Context.MODE_PRIVATE)
        repeatMode = prefs.getInt(KEY_REPEAT, Player.REPEAT_MODE_OFF)
        shuffle = prefs.getBoolean(KEY_SHUFFLE, false)
    }

    fun setRepeat(context: Context?, mode: Int) {
        repeatMode = mode
        context?.getSharedPreferences(PREFS, Context.MODE_PRIVATE)?.edit()?.putInt(KEY_REPEAT, mode)?.apply()
    }

    fun setShuffle(context: Context?, enabled: Boolean) {
        shuffle = enabled
        context?.getSharedPreferences(PREFS, Context.MODE_PRIVATE)?.edit()?.putBoolean(KEY_SHUFFLE, enabled)?.apply()
    }

    /** 循环按钮的顺序：顺序播放 → 列表循环 → 单曲循环 → 顺序播放。 */
    fun nextRepeatMode(): Int = when (repeatMode) {
        Player.REPEAT_MODE_OFF -> Player.REPEAT_MODE_ALL
        Player.REPEAT_MODE_ALL -> Player.REPEAT_MODE_ONE
        else -> Player.REPEAT_MODE_OFF
    }

    /** 上报给 Emby 的循环状态字符串。 */
    fun repeatName(): String = when (repeatMode) {
        Player.REPEAT_MODE_ONE -> "RepeatOne"
        Player.REPEAT_MODE_ALL -> "RepeatAll"
        else -> "RepeatNone"
    }

    /** 把当前模式落到播放器上：循环交给 ExoPlayer，随机由队列本身表达。 */
    fun applyTo(player: Player) {
        player.repeatMode = repeatMode
        if (player.shuffleModeEnabled) player.shuffleModeEnabled = false
    }
}