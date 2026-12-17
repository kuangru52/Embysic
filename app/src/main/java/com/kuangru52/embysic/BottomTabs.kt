package com.kuangru52.embysic

import android.content.res.Configuration
import android.net.Uri
import androidx.annotation.OptIn
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsPressedAsState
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
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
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
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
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
    // 曲目在 Emby 上到底有没有真封面（没有的话 MediaItem 不会带 artworkUri，需要去网上补）
    var hasEmbyArt by remember {
        mutableStateOf(
            controller?.currentMediaItem?.mediaMetadata?.extras?.getBoolean("has_primary_image", false) ?: false
        )
    }

    // Emby 没有封面时 CoverResolver 会把网易云封面存到 cache/covers/{id}.jpg，这里也用它兜底
    val hostContext = LocalContext.current
    val coverVersion by CoverResolver.version.collectAsState()
    val localCover = remember(mediaId, coverVersion) {
        if (mediaId.isBlank()) {
            null
        } else {
            CoverResolver.coverFile(hostContext, mediaId).takeIf { it.exists() && it.length() > 0 }
        }
    }

    // 迷你条自己也补一次：不依赖播放页被打开过。
    // 不再因为「服务端说有图」就放弃兜底——那张图可能只是空壳专辑的 404 地址。
    LaunchedEffect(mediaId, coverVersion) {
        if (mediaId.isBlank() || localCover != null) return@LaunchedEffect
        val candidates = controller?.currentMediaItem?.mediaMetadata?.extras
            ?.getStringArrayList("image_candidates").orEmpty()
        if (CoverResolver.ensureFromCandidates(hostContext, mediaId, candidates)) return@LaunchedEffect
        CoverResolver.ensure(hostContext, mediaId, title, artist, album)
    }

    DisposableEffect(controller) {
        val listener = object : Player.Listener {
            override fun onMediaMetadataChanged(metadata: MediaMetadata) {
                title = metadata.title?.toString() ?: notPlayingStr
                artist = metadata.artist?.toString() ?: ""
                album = metadata.albumTitle?.toString() ?: ""
                artworkUri = metadata.artworkUri
                hasEmbyArt = metadata.extras?.getBoolean("has_primary_image", false) ?: false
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
        hasEmbyArt = hasEmbyArt,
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
    hasEmbyArt: Boolean = false,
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
                .padding(start = 12.dp, end = 12.dp, top = 10.dp, bottom = 12.dp)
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
                        // 本地已落盘的封面最可信（可能是 Emby 候选地址取回来的，也可能是网易云补的），
                        // 只有本地没有时才用远端地址，避免一个 404 地址把真图挡住。
                        .data(localCover ?: artworkUri)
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

        // 标签栏：贴底液态玻璃（不悬浮、不缩边，尺寸和位置都不变）。
        // 注意 blur 必须写在 vibrancy 之前：库里的 blur() 若发现已有 renderEffect，会给玻璃层加一圈 padding，
        // 在这条满宽的贴底长条上这圈 padding 会让下半截采样错位、把列表文字原样漏出来。
        // 折射用比播放条更浅的一档，整条宽度下才不会被拉成一条不均匀的带子。
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .drawBackdrop(
                    backdrop = backdrop ?: emptyBackdrop(),
                    // lens() 只认 CornerBasedShape，用 0 圆角的 RoundedCornerShape 保持"贴底直角"
                    shape = { RoundedCornerShape(0.dp) },
                    effects = {
                        blur(24.dp.toPx())
                        vibrancy()
                        lens(
                            refractionHeight = 6.dp.toPx(),
                            refractionAmount = 16.dp.toPx(),
                            depthEffect = true,
                            chromaticAberration = false,
                        )
                    },
                )
                // 染色压在模糊之上，压掉残留的形状
                .background(
                    if (effectiveIsDark) Color.Black.copy(alpha = 0.40f)
                    else Color.White.copy(alpha = 0.45f),
                ),
        ) {
        // 玻璃从标签行上沿开始，不再向上多铺一段：播放条和底栏之间留出干净的间隙，两者不会连成一块
        // 标签行：选中状态靠一枚会滑动的蜜色胶囊表达，切换时用弹簧缓动平移过去；
        // 按下不再走系统矩形水波纹（在玻璃条上会糊出一整块灰方块），改成图标轻微回缩。
        val tabs = listOf("Recent", "Library", "Favorite")
        val selectedIndex = tabs.indexOf(selectedTab).coerceAtLeast(0)
        val slideIndex by animateFloatAsState(
            targetValue = selectedIndex.toFloat(),
            animationSpec = spring(
                dampingRatio = 0.72f,
                stiffness = Spring.StiffnessMediumLow,
            ),
            label = "tabSlide",
        )
        val pillColor = p.honeyDeep.copy(alpha = if (effectiveIsDark) 0.26f else 0.16f)

        Row(
            modifier = Modifier
                .fillMaxWidth()
                .height(58.dp)
                .drawBehind {
                    val cellWidth = size.width / tabs.size
                    val pillWidth = 40.dp.toPx()
                    val pillHeight = 29.dp.toPx()
                    val centerX = cellWidth * (slideIndex + 0.5f)
                    drawRoundRect(
                        color = pillColor,
                        topLeft = Offset(centerX - pillWidth / 2f, 7.dp.toPx()),
                        size = Size(pillWidth, pillHeight),
                        cornerRadius = CornerRadius(pillHeight / 2f),
                    )
                },
            horizontalArrangement = Arrangement.SpaceEvenly,
            verticalAlignment = Alignment.CenterVertically,
        ) {
            tabs.forEach { tab ->
                val isSelected = selectedTab == tab
                val interaction = remember { MutableInteractionSource() }
                val isPressed by interaction.collectIsPressedAsState()
                val iconScale by animateFloatAsState(
                    targetValue = when {
                        isPressed -> 0.84f
                        isSelected -> 1.06f
                        else -> 1f
                    },
                    animationSpec = spring(
                        dampingRatio = 0.55f,
                        stiffness = Spring.StiffnessMedium,
                    ),
                    label = "tabIconScale",
                )

                Box(
                    modifier = Modifier
                        .weight(1f)
                        .fillMaxHeight()
                        .clickable(
                            interactionSource = interaction,
                            indication = null,
                        ) {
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
                        val iconTint by animateColorAsState(
                            targetValue = if (isSelected) p.ink else p.tertiary,
                            animationSpec = androidx.compose.animation.core.tween(220),
                            label = "tabTint",
                        )
                        Box(contentAlignment = Alignment.TopEnd) {
                            Icon(
                                painterResource(iconRes),
                                contentDescription = null,
                                tint = iconTint,
                                modifier = Modifier
                                    .size(21.dp)
                                    .graphicsLayer {
                                        scaleX = iconScale
                                        scaleY = iconScale
                                    },
                            )
                            // 小蜜点跟着淡入淡出，避免切换时硬生生地跳一格
                            val dotScale by animateFloatAsState(
                                targetValue = if (isSelected) 1f else 0f,
                                animationSpec = spring(
                                    dampingRatio = 0.7f,
                                    stiffness = Spring.StiffnessMedium,
                                ),
                                label = "tabDot",
                            )
                            Box(
                                modifier = Modifier
                                    .padding(top = 14.dp, end = 0.dp)
                                    .size(5.dp)
                                    .graphicsLayer {
                                        scaleX = dotScale
                                        scaleY = dotScale
                                        alpha = dotScale
                                    }
                                    .clip(CircleShape)
                                    .background(p.honeyDeep),
                            )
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
                            color = iconTint,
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
