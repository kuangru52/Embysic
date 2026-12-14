package com.kuangru52.embysic

import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue

/**
 * 全局的「现在是不是真的在出声」。
 *
 * 列表里的跳动波形图标要跟着播放/暂停动和停，但列表是 RecyclerView + ComposeView，
 * 一层层把 Player 状态传进适配器很啰嗦，所以在这里放一个 Compose 可观察的状态，
 * 由 HomeActivity 的播放器监听统一写入，各处只读。
 */
object PlaybackUiState {
    var isPlaying by mutableStateOf(false)
}