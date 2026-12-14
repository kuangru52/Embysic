package com.kuangru52.embysic

import android.content.res.Configuration
import android.net.Uri
import androidx.annotation.OptIn
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.ui.graphics.RectangleShape
import androidx.compose.ui.graphics.Brush
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.layout.boundsInWindow
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.media3.common.MediaMetadata
import androidx.media3.common.Player
import androidx.media3.common.util.UnstableApi
import androidx.media3.session.MediaController
import coil.compose.AsyncImage
import coil.request.ImageRequest
import com.kyant.backdrop.backdrops.LayerBackdrop
import com.kyant.backdrop.backdrops.layerBackdrop
import com.kyant.backdrop.backdrops.emptyBackdrop
import com.kyant.backdrop.drawBackdrop
import com.kyant.backdrop.effects.blur
import com.kyant.backdrop.effects.lens
import com.kyant.backdrop.effects.vibrancy
import com.kyant.backdrop.shadow.Shadow
import kotlinx.coroutines.delay
import kotlin.time.Duration.Companion.milliseconds

@Composable
fun BottomTabs(
    controller: MediaController?,
    selectedTab: String,
    onPlayerClick: () -> Unit,
    onNavigation: (String) -> Unit,
    onLibraryScan: () -> Unit = {},
    isDevMode: Boolean = false,
    isDark: Boolean = false,
    onOpenGlassTuning: () -> Unit = {},
    cornerRadius: Float = 38f,
    blurRadius: Float = 18f,
    refractionAmount: Float = 60f,
    refractionHeight: Float = 12f,
    bleedAmount: Float = 10f,
    bleedOpacity: Float = 0.3f,
    chromaMultiplier: Float = 1.5f,
    contrast: Float = 0.15f,
    whitePoint: Float = 0.20f,
    backdrop: LayerBackdrop? = null,
    miniBarAlpha: Float = 1f,
    onMiniBarBounds: (androidx.compose.ui.geometry.Rect) -> Unit = {},
) {
    val notPlayingStr = stringResource(R.string.not_playing)

    var title by remember { mutableStateOf(controller?.currentMediaItem?.mediaMetadata?.title?.toString() ?: notPlayingStr) }
    var artist by remember { mutableStateOf(controller?.currentMediaItem?.mediaMetadata?.artist?.toString() ?: "") }
    var album by remember { mutableStateOf(controller?.currentMediaItem?.mediaMetadata?.albumTitle?.toString() ?: "") }
    var artworkUri by remember { mutableStateOf(controller?.currentMediaItem?.mediaMetadata?.artworkUri) }
    var mediaId by remember { mutableStateOf(controller?.currentMediaItem?.mediaId?.substringBefore('_') ?: "") }
    var isPlaying by remember { mutableStateOf(controller?.isPlaying ?: false) }
    var progress by remember { mutableFloatStateOf(0f) }

    // Emby 没有封面时 PlaybackService 会把网易云封面存到 cache/covers/{id}.jpg，这里也用它兜底
    val hostContext = LocalContext.current
    val localCover = remember(mediaId) {
        if (mediaId.isBlank()) {
            null
        } else {
            java.io.File(hostContext.cacheDir, "covers/$mediaId.jpg").takeIf { it.exists() }
        }
    }

    DisposableEffect(controller) {
        val listener = object : Player.Listener {
            override fun onMediaMetadataChanged(metadata: MediaMetadata) {
                title = metadata.title?.toString() ?: notPlayingStr
                artist = metadata.artist?.toString() ?: ""
                album = metadata.albumTitle?.toString() ?: ""
                artworkUri = metadata.artworkUri
                mediaId = controller?.currentMediaItem?.mediaId?.substringBefore('_') ?: ""
            }
            override fun onIsPlayingChanged(playing: Boolean) { isPlaying = playing }
        }
        controller?.addListener(listener)
        onDispose { controller?.removeListener(listener) }
    }

    LaunchedEffect(controller, isPlaying) {
        while (isPlaying && (controller != null)) {
            val extras = controller.currentMediaItem?.mediaMetadata?.extras
            val injectDuration = extras?.getLong("duration_ms") ?: 0L
            val dur = if (controller.duration > 0) controller.duration else injectDuration
            if (dur > 0) {
                progress = (controller.currentPosition.toFloat() / dur.toFloat()).coerceIn(0f, 1f)
            }
            delay(500.milliseconds)
        }
    }

    BottomTabsUI(
        selectedTab = selectedTab,
        title = title,
        artist = artist,
        album = album,
        artworkUri = artworkUri,
        localCover = localCover,
        isPlaying = isPlaying,
        progress = progress,
        isDark = isDark,
        onPlayerClick = onPlayerClick,
        onPlayPauseClick = {
            val ctrl = controller ?: return@BottomTabsUI
            if (isPlaying) ctrl.pause() else ctrl.play()
        },
        onNavigation = onNavigation,
        onLibraryScan = onLibraryScan,
        isDevMode = isDevMode,
        onOpenGlassTuning = onOpenGlassTuning,
        cornerRadius = cornerRadius,
        blurRadius = blurRadius,
        refractionAmount = refractionAmount,
        refractionHeight = refractionHeight,
        bleedAmount = bleedAmount,
        bleedOpacity = bleedOpacity,
        miniBarAlpha = miniBarAlpha,
        onMiniBarBounds = onMiniBarBounds,
        chromaMultiplier = chromaMultiplier,
        contrast = contrast,
        whitePoint = whitePoint,
        backdrop = backdrop,
    )
}

/**
 * Docked bottom chrome in the Honey Bead system: a white mini-player slab, a 2pt honey progress
 * hairline and a flat canvas tab bar separated by a single 0.5pt hairline. No glass, no float.
 */
@OptIn(UnstableApi::class)
@Composable
fun BottomTabsUI(
    selectedTab: String,
    title: String,
    artist: String,
    album: String = "",
    artworkUri: Uri? = null,
    localCover: java.io.File? = null,
    isPlaying: Boolean,
    progress: Float,
    isDark: Boolean = false,
    onPlayerClick: () -> Unit,
    onPlayPauseClick: () -> Unit,
    onNavigation: (String) -> Unit,
    onLibraryScan: () -> Unit = {},
    isDevMode: Boolean = false,
    onOpenGlassTuning: () -> Unit = {},
    cornerRadius: Float = 38f,
    blurRadius: Float = 18f,
    refractionAmount: Float = 60f,
    refractionHeight: Float = 12f,
    bleedAmount: Float = 10f,
    bleedOpacity: Float = 0.3f,
    chromaMultiplier: Float = 1.5f,
    contrast: Float = 0.15f,
    whitePoint: Float = 0.20f,
    backdrop: LayerBackdrop? = null,
    miniBarAlpha: Float = 1f,
    onMiniBarBounds: (androidx.compose.ui.geometry.Rect) -> Unit = {},
) {
    val configuration = LocalConfiguration.current
    val isTabletLandscape = ((configuration.screenLayout and Configuration.SCREENLAYOUT_SIZE_MASK) >= Configuration.SCREENLAYOUT_SIZE_LARGE) &&
        (configuration.orientation == Configuration.ORIENTATION_LANDSCAPE)

    val context = LocalContext.current
    val homeActivity = remember(context) { context.findHomeActivity() }
    val currentThemeMode = homeActivity?.themeMode ?: "system"

    val effectiveIsDark = if (isTabletLandscape) true else when (currentThemeMode) {
        "light" -> false
        "dark" -> true
        else -> isDark
    }

    val p = HoneyBead.of(effectiveIsDark)

    var lastRecentClickTime by remember { mutableLongStateOf(0L) }
    var libraryClickCount by remember { mutableIntStateOf(0) }
    var lastLibraryClickTime by remember { mutableLongStateOf(0L) }

    Column(
        // 整条 dock 不再铺底色：播放条要浮在内容之上，四周不能被一块实色底板框住
        modifier = Modifier.fillMaxWidth(),
    ) {
        // Mini player: 液态玻璃卡（Kyant0/AndroidLiquidGlass 的 drawBackdrop）
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(start = 12.dp, end = 12.dp, top = 10.dp, bottom = 0.dp)
                // 播放页展开时淡出、收起时淡入；同时把真实位置交给容器变换做落点
                .graphicsLayer { alpha = miniBarAlpha }
                .onGloballyPositioned { coords -> onMiniBarBounds(coords.boundsInWindow()) }
                .drawBackdrop(
                    backdrop = backdrop ?: emptyBackdrop(),
                    shape = { HoneyBead.cardShape },
                    effects = {
                        vibrancy()
                        blur(24.dp.toPx())
                        // 边缘折射 + 色散，玻璃"厚度"就靠它
                        lens(
                            refractionHeight = 12.dp.toPx(),
                            refractionAmount = 48.dp.toPx(),
                            depthEffect = true,
                            chromaticAberration = true,
                        )
                    },
                    shadow = {
                        Shadow(
                            radius = 22.dp,
                            color = Color.Black.copy(alpha = if (effectiveIsDark) 0.45f else 0.20f),
                        )
                    },
                )
                .clip(HoneyBead.cardShape)
                // 只加一层很淡的染色，玻璃本体仍是后面内容的实时取样
                .background(
                    if (effectiveIsDark) Color.Black.copy(alpha = 0.28f)
                    else Color.White.copy(alpha = 0.34f),
                )
                .border(
                    width = 0.5.dp,
                    color = if (effectiveIsDark) Color.White.copy(alpha = 0.16f) else Color.White.copy(alpha = 0.55f),
                    shape = HoneyBead.cardShape,
                )
                .clickable(onClick = onPlayerClick),
        ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(start = 10.dp, end = 10.dp, top = 8.dp, bottom = 6.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            // 圆形播放/暂停键（最左）：不填底色，只有一圈细描边 + 内部符号
            Box(
                modifier = Modifier
                    .size(36.dp)
                    .clip(CircleShape)
                    // 几乎看不出的半透明底，只为保证玻璃条上仍有一点点实体感
                    .background(
                        if (effectiveIsDark) Color.White.copy(alpha = 0.08f)
                        else Color.White.copy(alpha = 0.30f),
                    )
                    .border(
                        width = 0.9.dp,
                        color = if (effectiveIsDark) Color.White.copy(alpha = 0.38f)
                        else Color.Black.copy(alpha = 0.26f),
                        shape = CircleShape,
                    )
                    .clickable(onClick = onPlayPauseClick),
                contentAlignment = Alignment.Center,
            ) {
                Icon(
                    painterResource(if (isPlaying) R.drawable.ic_pause_vector else R.drawable.ic_play_vector),
                    contentDescription = null,
                    tint = p.ink,
                    modifier = Modifier.size(14.dp),
                )
            }

            Spacer(modifier = Modifier.width(12.dp))

            Column(
                modifier = Modifier.weight(1f),
                horizontalAlignment = Alignment.End,
            ) {
                Text(
                    text = title,
                    style = HoneyBead.rowTitle,
                    color = p.ink,
                    maxLines = 1,
                    textAlign = TextAlign.End,
                    overflow = androidx.compose.ui.text.style.TextOverflow.Ellipsis,
                )
                if (artist.isNotEmpty()) {
                    val displayArtist = if (album.isNotEmpty()) "$artist · $album" else artist
                    Text(
                        text = displayArtist,
                        style = HoneyBead.meta,
                        color = p.secondary,
                        maxLines = 1,
                        textAlign = TextAlign.End,
                        overflow = androidx.compose.ui.text.style.TextOverflow.Ellipsis,
                    )
                }
            }

            Spacer(modifier = Modifier.width(12.dp))

            // 封面（改到最右）
            Box(
                modifier = Modifier
                    .size(46.dp)
                    .clip(HoneyBead.artShape),
            ) {
                // 兜底：没有封面时画 Honey Bead 的扁平海报，不再用旧 logo
                HoneyAlbumPoster(seed = title, isDark = effectiveIsDark)
                AsyncImage(
                    model = ImageRequest.Builder(context)
                        .data(artworkUri ?: localCover)
                        .crossfade(enable = true)
                        .build(),
                    contentDescription = null,
                    modifier = Modifier.fillMaxSize(),
                    contentScale = ContentScale.Crop,
                )
            }
        }

            // 进度线贴着卡片底边，左右不再留内缩
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(2.dp)
                    .background(p.ink.copy(alpha = 0.08f)),
            ) {
                Box(
                    modifier = Modifier
                        .fillMaxHeight()
                        .fillMaxWidth(progress.coerceIn(0f, 1f))
                        .background(p.honeyDeep),
                )
            }
        }

        // 标签栏：贴底液态玻璃（不悬浮、不缩边，尺寸和位置都不变），列表从它下面穿过去被实时采样
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .drawBackdrop(
                    backdrop = backdrop ?: emptyBackdrop(),
                    shape = { RectangleShape },
                    effects = {
                        vibrancy()
                        // 重度模糊：底下滚动的歌名只留一层色块，不会跟标签文字打架
                        blur(40.dp.toPx())
                    },
                )
                .background(
                    // 自上而下加深的染色：上沿保持玻璃的通透，标签所在的下半段压住滚动内容
                    if (effectiveIsDark) {
                        Brush.verticalGradient(
                            0f to Color.Black.copy(alpha = 0.45f),
                            0.45f to Color.Black.copy(alpha = 0.74f),
                            1f to Color.Black.copy(alpha = 0.92f),
                        )
                    } else {
                        Brush.verticalGradient(
                            0f to Color.White.copy(alpha = 0.45f),
                            0.45f to Color.White.copy(alpha = 0.74f),
                            1f to Color.White.copy(alpha = 0.92f),
                        )
                    },
                ),
        ) {
        // 播放条到分隔线之间的留白也算玻璃的一部分，否则中间会漏出一条生硬的内容
        Spacer(Modifier.height(16.dp))
        HoneyHairline(isDark = effectiveIsDark)

        Row(
            modifier = Modifier
                .fillMaxWidth()
                .height(58.dp),
            horizontalArrangement = Arrangement.SpaceEvenly,
            verticalAlignment = Alignment.CenterVertically,
        ) {
            val tabs = listOf("Recent", "Library", "Favorite")
            tabs.forEach { tab ->
                val isSelected = selectedTab == tab

                Box(
                    modifier = Modifier
                        .weight(1f)
                        .fillMaxHeight()
                        .clickable {
                            when (tab) {
                                "Library" -> {
                                    val currentTime = System.currentTimeMillis()
                                    if ((currentTime - lastLibraryClickTime) < 300) {
                                        libraryClickCount++
                                    } else {
                                        libraryClickCount = 1
                                    }
                                    lastLibraryClickTime = currentTime
                                    if (libraryClickCount >= 5) {
                                        onLibraryScan()
                                        libraryClickCount = 0
                                    } else {
                                        onNavigation("Library")
                                    }
                                }
                                else -> onNavigation(tab)
                            }
                        },
                    contentAlignment = Alignment.Center,
                ) {
                    Column(horizontalAlignment = Alignment.CenterHorizontally) {
                        val iconRes = when (tab) {
                            "Recent" -> R.drawable.ic_recent
                            "Library" -> R.drawable.ic_music_note
                            "Favorite" -> R.drawable.ic_heart
                            else -> R.drawable.ic_person
                        }
                        Box(contentAlignment = Alignment.TopEnd) {
                            Icon(
                                painterResource(iconRes),
                                contentDescription = null,
                                tint = if (isSelected) p.ink else p.tertiary,
                                modifier = Modifier.size(21.dp),
                            )
                            if (isSelected) {
                                Box(
                                    modifier = Modifier
                                        .padding(top = 14.dp, end = 0.dp)
                                        .size(5.dp)
                                        .clip(CircleShape)
                                        .background(p.honeyDeep),
                                )
                            }
                        }
                        Spacer(modifier = Modifier.height(4.dp))
                        val textRes = when (tab) {
                            "Recent" -> R.string.nav_recent
                            "Library" -> R.string.nav_library
                            "Favorite" -> R.string.nav_favorite
                            else -> R.string.nav_recent
                        }
                        Text(
                            text = stringResource(textRes),
                            style = HoneyBead.tabStyle,
                            color = if (isSelected) p.ink else p.tertiary,
                            fontWeight = if (isSelected) FontWeight.Bold else FontWeight.Medium,
                        )
                    }
                }
            }
        }
        }
    }
}

@Preview(name = "Bottom Tabs Preview", showBackground = true)
@Composable
fun BottomTabsPreview() {
    MaterialTheme {
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .background(HoneyBead.light.canvas)
                .padding(vertical = 16.dp),
        ) {
            BottomTabsUI(
                selectedTab = "Recent",
                title = "蜜色黄昏",
                artist = "示例歌手",
                album = "示例专辑",
                artworkUri = null,
                isPlaying = true,
                progress = 0.4f,
                onPlayerClick = {},
                onPlayPauseClick = {},
                onNavigation = {},
                onLibraryScan = {},
            )
        }
    }
}
