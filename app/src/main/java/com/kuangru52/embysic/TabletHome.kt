package com.kuangru52.embysic

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsDraggedAsState
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.media3.common.MediaItem
import androidx.media3.common.MediaMetadata
import androidx.media3.common.Player
import androidx.media3.common.util.UnstableApi
import kotlinx.coroutines.delay

/**
 * 平板横屏三栏：左边和手机竖屏完全一样（列表 + 玻璃底栏），
 * 中间是常驻播放页（唱片 / 进度 / 控制），右边是当前歌词。
 *
 * 左栏内容由调用方注入：fragment 容器只能有一个实例，必须留在 [HomeScreen] 的 Compose 树里。
 */
@OptIn(UnstableApi::class)
@Composable
fun TabletThreePane(
    player: Player?,
    apiService: EmbyApiService?,
    isDark: Boolean,
    modifier: Modifier = Modifier,
    left: @Composable (Modifier) -> Unit,
) {
    val p = HoneyBead.of(isDark)

    Row(
        modifier = modifier
            .fillMaxSize()
            .statusBarsPadding()
            .navigationBarsPadding()
            .padding(horizontal = 14.dp, vertical = 10.dp),
        horizontalArrangement = Arrangement.spacedBy(14.dp),
    ) {
        // 左：手机竖屏那一套（同样包在圆角面板里，三栏共用一套底色与光晕）
        TabletPane(isDark = isDark, modifier = Modifier.weight(1f).fillMaxHeight()) {
            left(Modifier.fillMaxSize())
        }

        // 中：播放页
        TabletPane(isDark = isDark, modifier = Modifier.weight(1.15f).fillMaxHeight()) {
            if (player != null) {
                PlayerComposeScreen(
                    player = player,
                    apiService = apiService,
                    onDismiss = {},
                    allowLyricsToggle = false,
                    applyStatusInset = false,
                    cornerRadiusOverride = 28.dp,
                    // 面板已经铺了底色，播放页别再叠一层
                    drawOwnBackdrop = false,
                )
            } else {
                Box(modifier = Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                    Text(
                        text = stringResource(R.string.not_playing),
                        color = p.secondary,
                        fontSize = 14.sp,
                    )
                }
            }
        }

        // 右：歌词
        TabletPane(isDark = isDark, modifier = Modifier.weight(0.95f).fillMaxHeight()) {
            TabletLyricsPane(
                player = player,
                isDark = isDark,
                modifier = Modifier.fillMaxSize(),
            )
        }
    }
}

/** 三栏共用的面板：同一张圆角卡、同一条 hairline、同一层 Honey Bead 底光。 */
@Composable
private fun TabletPane(
    isDark: Boolean,
    modifier: Modifier = Modifier,
    content: @Composable () -> Unit,
) {
    val p = HoneyBead.of(isDark)
    Surface(
        modifier = modifier,
        shape = RoundedCornerShape(28.dp),
        color = p.canvas,
        border = BorderStroke(1.dp, p.hairline),
    ) {
        Box(modifier = Modifier.fillMaxSize()) {
            HoneyGlowBackdrop(
                isDark = isDark,
                modifier = Modifier.fillMaxSize(),
                // 和播放页一样只在上面一半铺光，下半回底色，三栏看上去是一张脸
                glowHeightFraction = 0.5f,
            )
            content()
        }
    }
}

@OptIn(UnstableApi::class)
@Composable
fun TabletLyricsPane(
    player: Player?,
    isDark: Boolean,
    modifier: Modifier = Modifier,
) {
    val p = HoneyBead.of(isDark)
    val context = LocalContext.current

    var itemId by remember(player) {
        mutableStateOf(player?.currentMediaItem?.mediaId?.substringBefore('_').orEmpty())
    }
    var lines by remember { mutableStateOf<List<LrcLine>>(emptyList()) }
    var isLoading by remember { mutableStateOf(false) }
    val positionMs = remember { mutableLongStateOf(0L) }

    DisposableEffect(player) {
        if (player == null) return@DisposableEffect onDispose { }
        val listener = object : Player.Listener {
            override fun onMediaItemTransition(mediaItem: MediaItem?, reason: Int) {
                itemId = mediaItem?.mediaId?.substringBefore('_').orEmpty()
            }

            override fun onMediaMetadataChanged(mediaMetadata: MediaMetadata) {
                itemId = player.currentMediaItem?.mediaId?.substringBefore('_').orEmpty()
            }
        }
        player.addListener(listener)
        onDispose { player.removeListener(listener) }
    }

    // 歌词来源：内存缓存 → Emby 字幕流 → 网易云
    LaunchedEffect(itemId) {
        lines = emptyList()
        if (itemId.isEmpty() || player == null) return@LaunchedEffect
        val cached = LyricUtils.lyricsCache[itemId]
        if (cached != null) {
            lines = cached
            return@LaunchedEffect
        }
        isLoading = true
        val metadata = player.currentMediaItem?.mediaMetadata
        val title = metadata?.title?.toString().orEmpty()
        val artist = metadata?.artist?.toString().orEmpty()
        val album = metadata?.albumTitle?.toString().orEmpty()

        val embyLines = EmbyLyrics.fetch(
            context = context,
            itemId = itemId,
            mediaSourceId = metadata?.extras?.getString("media_source_id"),
            title = title,
            artist = artist,
        )
        if (embyLines.isNotEmpty()) {
            LyricUtils.lyricsCache.put(itemId, embyLines)
            lines = embyLines
        } else {
            val durationMs = player.duration.takeIf { it > 0 }
                ?: (metadata?.extras?.getLong("duration_ms") ?: 0L)
            LyricUtils.fetchNeteaseMetadata(
                context = context,
                itemId = itemId,
                title = title,
                artist = artist,
                album = album,
                durationMs = durationMs,
                skipCover = true,
                onLyricsReady = { got ->
                    if (player.currentMediaItem?.mediaId?.substringBefore('_') == itemId) lines = got
                },
            )
        }
        isLoading = false
    }

    LaunchedEffect(player) {
        if (player == null) return@LaunchedEffect
        while (true) {
            positionMs.longValue = player.currentPosition
            delay(200)
        }
    }

    val activeIndex by remember(lines) {
        derivedStateOf {
            if (lines.isEmpty()) -1
            else lines.indexOfLast { it.timeMs <= positionMs.longValue }.coerceAtLeast(0)
        }
    }

    val listState = rememberLazyListState()
    val dragging by listState.interactionSource.collectIsDraggedAsState()
    LaunchedEffect(activeIndex, dragging) {
        // 用户手动翻歌词时不抢滚动，松手后由下一句接管
        if (!dragging && activeIndex >= 0) {
            listState.animateScrollToItem((activeIndex - 3).coerceAtLeast(0))
        }
    }

    Column(modifier = modifier.padding(horizontal = 22.dp, vertical = 18.dp)) {
        Text(
            text = stringResource(R.string.lyrics),
            color = p.secondary,
            fontSize = 12.sp,
            letterSpacing = 2.sp,
        )
        Spacer(modifier = Modifier.height(10.dp))

        if (lines.isEmpty()) {
            Box(modifier = Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                Text(
                    text = stringResource(if (isLoading) R.string.loading_lyrics else R.string.no_lyrics),
                    color = p.tertiary,
                    fontSize = 13.sp,
                    textAlign = TextAlign.Center,
                )
            }
        } else {
            val interaction = remember { MutableInteractionSource() }
            LazyColumn(
                state = listState,
                modifier = Modifier.fillMaxSize().clipToBounds(),
                contentPadding = PaddingValues(vertical = 40.dp),
                verticalArrangement = Arrangement.spacedBy(16.dp),
            ) {
                itemsIndexed(lines) { index, line ->
                    val isActive = index == activeIndex
                    Text(
                        text = line.text.ifBlank { "♪" },
                        color = if (isActive) p.ink else p.secondary,
                        fontSize = if (isActive) 17.sp else 15.sp,
                        fontWeight = if (isActive) FontWeight.SemiBold else FontWeight.Normal,
                        textAlign = TextAlign.Center,
                        modifier = Modifier
                            .fillMaxWidth()
                            .clickable(interactionSource = interaction, indication = null) {
                                // 点一句直接跳过去
                                player?.seekTo(line.timeMs)
                                player?.play()
                            }
                            .padding(vertical = 2.dp),
                    )
                }
            }
        }
    }
}
