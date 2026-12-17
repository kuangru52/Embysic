package com.kuangru52.embysic

import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectHorizontalDragGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import com.kyant.backdrop.backdrops.LayerBackdrop
import com.kyant.backdrop.drawBackdrop
import com.kyant.backdrop.effects.blur
import com.kyant.backdrop.effects.lens
import com.kyant.backdrop.effects.vibrancy
import com.kyant.backdrop.shadow.Shadow
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawWithCache
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.TransformOrigin
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp

/**
 * Honey Bead design tokens - the single source of truth for the mobile UI.
 * See DESIGN.md at the project root; do not hardcode colours outside this file.
 */
data class HoneyPalette(
    val canvas: Color,
    val surface: Color,
    val tile: Color,
    val hairline: Color,
    val ink: Color,
    val text: Color,
    val secondary: Color,
    val tertiary: Color,
    val stripeGreen: Color,
    val stripeCyan: Color,
    val stripeBlue: Color,
    val stripeViolet: Color,
    val stripePink: Color,
    val artNavy: Color,
    val artPlum: Color,
    val isDarkMode: Boolean = false,
) {
    /**
     * 蜂蜜色系不是写死的：整页渐变、胶囊、海报圆点、进度填充都由用户选的
     * 主题色（HoneyAccentStore）现算出来，所以换色是整页换，而不是只换一个小圆点。
     */
    private val theme: HoneyTheme get() = HoneyAccentStore.theme(isDarkMode)

    val honey: Color get() = theme.honey
    val honeyDeep: Color get() = theme.honeyDeep
    val honeySoft: Color get() = theme.honeySoft
    val cream: Color get() = theme.cream

    /** 深色强调色：墨环珠子、正在播放的波形、收藏/无损指示灯都用它。 */
    val accent: Color get() = theme.accent
}

object HoneyBead {

    val light = HoneyPalette(
        canvas = Color(0xFFF7F7F5),
        surface = Color(0xFFFFFFFF),
        tile = Color(0xFFEEEDEA),
        hairline = Color(0xFFE4E2DC),
        ink = Color(0xFF141414),
        text = Color(0xFF2B2A28),
        secondary = Color(0xFF77746D),
        tertiary = Color(0xFFA9A69F),
        stripeGreen = Color(0xFF1FA33B),
        stripeCyan = Color(0xFF4FE3E8),
        stripeBlue = Color(0xFF2F7BF0),
        stripeViolet = Color(0xFF7B3FD1),
        stripePink = Color(0xFFF56FD0),
        artNavy = Color(0xFF1D2440),
        artPlum = Color(0xFF5B4BD6),
    )

    val dark = HoneyPalette(
        canvas = Color(0xFF141310),
        surface = Color(0xFF211F1A),
        tile = Color(0xFF2A2823),
        hairline = Color(0xFF38352E),
        ink = Color(0xFFF6F4EE),
        text = Color(0xFFE4E1D9),
        secondary = Color(0xFFA09C92),
        tertiary = Color(0xFF6E6A62),
        stripeGreen = Color(0xFF35C456),
        stripeCyan = Color(0xFF5CE9EE),
        stripeBlue = Color(0xFF5594FF),
        stripeViolet = Color(0xFF9A68F0),
        stripePink = Color(0xFFFF86DC),
        artNavy = Color(0xFF2A3358),
        artPlum = Color(0xFF7466EA),
        isDarkMode = true,
    )

    fun of(isDark: Boolean): HoneyPalette = if (isDark) dark else light

    /** Deterministic stripe colour for an item, so a genre/artist always keeps the same stripe. */
    fun stripeFor(key: String, p: HoneyPalette): Color {
        val palette = listOf(p.stripeGreen, p.stripeCyan, p.stripeBlue, p.stripeViolet, p.stripePink, p.accent)
        if (key.isEmpty()) return palette[0]
        var hash = 0
        for (ch in key) hash = (hash * 31 + ch.code) and 0x7FFFFFFF
        return palette[hash % palette.size]
    }

    // ---- spacing ----
    val margin = 20.dp
    val columnGap = 12.dp
    val tileGap = 10.dp
    val cardPadding = 12.dp
    val sectionGap = 22.dp
    val buttonHeight = 50.dp
    val compactButtonHeight = 34.dp
    val stripeTileHeight = 50.dp
    val stripeWidth = 6.dp

    /** Height of [HoneyScreenHeader] below the status bar (无 eyebrow 版：8 + 墨环 44 + 14); list content pads by this. */
    val headerHeight = 66.dp

    // ---- shapes ----
    val buttonShape = RoundedCornerShape(10.dp)
    val artShape = RoundedCornerShape(10.dp)
    val stripeTileShape = RoundedCornerShape(7.dp)
    val quickTileShape = RoundedCornerShape(14.dp)
    val cardShape = RoundedCornerShape(18.dp)
    val playerShape = RoundedCornerShape(24.dp)

    // ---- typography ----
    // SF Pro has no Android equivalent: system sans + ExtraBold/Bold approximates the width+0.08 cut.
    val display = TextStyle(fontSize = 30.sp, lineHeight = 33.sp, fontWeight = FontWeight.ExtraBold, fontFeatureSettings = "wdth 108")
    val figure = TextStyle(fontSize = 42.sp, lineHeight = 42.sp, fontWeight = FontWeight.ExtraBold)
    val title = TextStyle(fontSize = 23.sp, lineHeight = 26.sp, fontWeight = FontWeight.ExtraBold)
    val section = TextStyle(fontSize = 19.sp, lineHeight = 23.sp, fontWeight = FontWeight.Bold)
    val button = TextStyle(fontSize = 16.sp, lineHeight = 16.sp, fontWeight = FontWeight.Bold)
    val rowTitle = TextStyle(fontSize = 15.sp, lineHeight = 19.sp, fontWeight = FontWeight.Bold)
    val tileStyle = TextStyle(fontSize = 14.5.sp, lineHeight = 17.sp, fontWeight = FontWeight.Medium)
    val eyebrow = TextStyle(fontSize = 13.sp, lineHeight = 16.sp, fontWeight = FontWeight.SemiBold)
    val meta = TextStyle(fontSize = 12.5.sp, lineHeight = 16.sp, fontWeight = FontWeight.Normal)
    val tabStyle = TextStyle(fontSize = 11.sp, lineHeight = 11.sp, fontWeight = FontWeight.Bold)
}

/** Honey glow: deep honey at the status bar melting into the off-white canvas, with two bokeh circles. */
@Composable
fun HoneyGlowBackdrop(
    isDark: Boolean,
    modifier: Modifier = Modifier,
    glowHeightFraction: Float = 0.62f,
) {
    val p = HoneyBead.of(isDark)
    Canvas(modifier = modifier.fillMaxSize()) {
        if (size.width <= 1f || size.height <= 1f) return@Canvas
        val glowBottom = size.height * glowHeightFraction
        // 先铺底色，再叠带透明度的蜂蜜渐变：浅色是明亮的阳光，深色是一层被压暗的琥珀
        drawRect(color = p.canvas, size = size)
        val stops = if (isDark) {
            listOf(
                p.honey.copy(alpha = 0.46f),
                p.honeySoft.copy(alpha = 0.86f),
                p.canvas,
            )
        } else {
            listOf(p.honeyDeep, p.honey, p.honeySoft, p.canvas)
        }
        drawRect(
            brush = Brush.verticalGradient(
                colors = stops,
                startY = 0f,
                endY = glowBottom,
            ),
            size = Size(size.width, glowBottom),
        )
        drawCircle(
            color = Color.White.copy(alpha = if (isDark) 0.05f else 0.14f),
            radius = size.width * 0.46f,
            center = Offset(size.width * 0.86f, size.height * 0.06f),
        )
        drawCircle(
            color = Color.White.copy(alpha = if (isDark) 0.04f else 0.10f),
            radius = size.width * 0.30f,
            center = Offset(size.width * 0.06f, size.height * 0.26f),
        )
    }
}

/**
 * Honey wash drawn *on top of* a wallpaper: same honey gradient but fading to transparent,
 * so user wallpapers stay visible while the header keeps the Honey Bead glow.
 */
@Composable
fun HoneyGlowWash(
    isDark: Boolean,
    modifier: Modifier = Modifier,
    glowHeightFraction: Float = 0.46f,
    strength: Float = 1f,
) {
    val p = HoneyBead.of(isDark)
    Canvas(modifier = modifier.fillMaxSize()) {
        if (size.width <= 1f || size.height <= 1f) return@Canvas
        val glowBottom = size.height * glowHeightFraction
        val stops = if (isDark) {
            listOf(
                p.honey.copy(alpha = 0.40f * strength),
                p.honeySoft.copy(alpha = 0.88f * strength),
                p.honeySoft.copy(alpha = 0.42f * strength),
                Color.Transparent,
            )
        } else {
            listOf(
                p.honeyDeep.copy(alpha = 0.95f * strength),
                p.honey.copy(alpha = 0.90f * strength),
                p.honeySoft.copy(alpha = 0.55f * strength),
                Color.Transparent,
            )
        }
        drawRect(
            brush = Brush.verticalGradient(
                colors = stops,
                startY = 0f,
                endY = glowBottom,
            ),
            size = Size(size.width, glowBottom),
        )
        drawCircle(
            color = Color.White.copy(alpha = (if (isDark) 0.04f else 0.12f) * strength),
            radius = size.width * 0.44f,
            center = Offset(size.width * 0.86f, size.height * 0.03f),
        )
    }
}

/** Eyebrow + display title on the left, the ink ring with an ember dot on the right. */
@Composable
fun HoneyScreenHeader(
    title: String,
    isDark: Boolean,
    modifier: Modifier = Modifier,
    eyebrow: String? = null,
    /** 0 = 完整页头，1 = 列表向上滑动后的收缩态；由列表滚动联动传入 */
    collapse: Float = 0f,
    onRecordClick: (() -> Unit)? = null,
) {
    val p = HoneyBead.of(isDark)
    val c = collapse.coerceIn(0f, 1f)
    // 没有 eyebrow 时不再补行高，标题紧贴状态栏，整块页头也压矮
    val baseTop = if (eyebrow.isNullOrBlank()) 8.dp else 18.dp
    // 上滑时页头整块收掉：内边距压到 0、整体上移并淡出，
    // 列表顶部留白同步减到 0（见 applyCollapsingHeaderInset），空出的高度直接还给列表。
    val topPadding = baseTop * (1f - c)
    val bottomPadding = 14.dp * (1f - c)
    Row(
        modifier = modifier
            .fillMaxWidth()
            .statusBarsPadding()
            .padding(start = HoneyBead.margin, end = HoneyBead.margin, top = topPadding, bottom = bottomPadding)
            .graphicsLayer {
                translationY = -c * 26.dp.toPx()
                // 前 40% 的收起量里就淡完，避免停在「半透明标题压在列表上」的尴尬状态
                alpha = (1f - c * 2.4f).coerceIn(0f, 1f)
            },
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Column(modifier = Modifier.weight(1f)) {
            if (!eyebrow.isNullOrBlank()) {
                Text(
                    text = eyebrow,
                    style = HoneyBead.eyebrow,
                    color = p.ink.copy(alpha = 0.62f),
                    maxLines = 1,
                )
                Spacer(Modifier.height(2.dp))
            }
            Text(
                text = title,
                style = HoneyBead.display,
                color = p.ink,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
                // 收缩时整块等比缩小：宽度和高度一起收，锚点落在左边中线
                modifier = Modifier.graphicsLayer {
                    val s = 1f - 0.35f * c
                    scaleX = s
                    scaleY = s
                    transformOrigin = TransformOrigin(0f, 0.5f)
                },
            )
        }
        Spacer(Modifier.width(8.dp))
        // 墨环：右侧唯一的动作位（现在承担搜索键），完整态触摸区 44dp，收缩时行高一起压下 24dp
        Box(
            modifier = Modifier
                .size(44.dp - 20.dp * c)
                .clip(CircleShape)
                // 收起来的页头不吃触摸：藏在状态栏边上的不可见按钮最烦人
                .then(
                    if (onRecordClick != null && c < 0.5f) Modifier.clickable { onRecordClick() }
                    else Modifier
                ),
            contentAlignment = Alignment.Center,
        ) {
            RecordRing(isDark = isDark, modifier = Modifier.size(28.dp - 8.dp * c))
        }
    }
}

/** 搜索入口胶囊：白底 + hairline，放在标题下方，点开整页搜索。 */
@Composable
fun HoneySearchPill(
    isDark: Boolean,
    hint: String,
    modifier: Modifier = Modifier,
    onDotClick: (() -> Unit)? = null,
    onClick: () -> Unit,
) {
    val p = HoneyBead.of(isDark)
    Row(
        modifier = modifier
            .fillMaxWidth()
            .padding(horizontal = HoneyBead.margin)
            .height(46.dp)
            .clip(HoneyBead.buttonShape)
            .background(if (isDark) p.surface else p.surface.copy(alpha = 0.94f))
            .border(1.dp, p.hairline, HoneyBead.buttonShape)
            .clickable(onClick = onClick)
            .padding(horizontal = 14.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Icon(
            painter = painterResource(id = R.drawable.ic_search),
            contentDescription = null,
            tint = p.ink.copy(alpha = 0.72f),
            modifier = Modifier.size(18.dp),
        )
        Spacer(Modifier.width(10.dp))
        Text(
            text = hint,
            style = HoneyBead.meta.copy(fontSize = 14.sp),
            color = p.tertiary,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
            modifier = Modifier.weight(1f),
        )
        if (onDotClick != null) {
            Box(
                modifier = Modifier
                    .size(30.dp)
                    .clip(CircleShape)
                    .clickable(onClick = onDotClick),
                contentAlignment = Alignment.Center,
            ) {
                HoneyDots(isDark = isDark)
            }
        }
    }
}

/** 三点（⋮）：Honey Bead 里唯一的次级入口标记，用于捐赠等非主流程动作。竖直排列。 */
@Composable
fun HoneyDots(
    isDark: Boolean,
    modifier: Modifier = Modifier,
) {
    val p = HoneyBead.of(isDark)
    Canvas(modifier = modifier.size(width = 4.dp, height = 16.dp)) {
        val r = 1.7.dp.toPx()
        val step = size.height / 2f / 1.6f
        listOf(center.y - step * 1.6f, center.y, center.y + step * 1.6f).forEach { y ->
            drawCircle(color = p.ink.copy(alpha = 0.78f), radius = r, center = Offset(center.x, y))
        }
    }
}

@Composable
fun RecordRing(isDark: Boolean, modifier: Modifier = Modifier, dotSize: Dp = 9.dp) {
    val p = HoneyBead.of(isDark)
    Canvas(modifier = modifier) {
        val stroke = 2.dp.toPx()
        drawCircle(
            color = p.ink,
            radius = (size.minDimension - stroke) / 2f,
            style = androidx.compose.ui.graphics.drawscope.Stroke(width = stroke),
        )
        drawCircle(
            color = p.accent,
            radius = dotSize.toPx() / 2f,
            center = center,
        )
    }
}

/** Bead progress line: 3dp ink track, honey fill, 18dp bead with white ring, pupil and sparkle. */
@Composable
fun HoneyBeadProgress(
    progress: Float,
    isDark: Boolean,
    modifier: Modifier = Modifier,
    onSeek: ((Float) -> Unit)? = null,
) {
    val p = HoneyBead.of(isDark)
    val fraction = progress.coerceIn(0f, 1f)
    Box(
        modifier = modifier
            .fillMaxWidth()
            .height(26.dp)
            .then(
                if (onSeek != null) {
                    Modifier.pointerInput(Unit) {
                        detectHorizontalDragGestures(
                            onDragStart = { offset ->
                                if (size.width > 0) onSeek((offset.x / size.width).coerceIn(0f, 1f))
                            },
                            onHorizontalDrag = { change, _ ->
                                if (size.width > 0) onSeek((change.position.x / size.width).coerceIn(0f, 1f))
                            },
                        )
                    }
                } else Modifier
            ),
    ) {
        Canvas(modifier = Modifier.fillMaxSize()) {
            val cy = size.height / 2f
            val trackHeight = 3.dp.toPx()
            val corner = CornerRadius(trackHeight, trackHeight)
            val left = 10.dp.toPx()
            val right = size.width - 10.dp.toPx()
            val trackWidth = (right - left).coerceAtLeast(1f)

            drawRoundRect(
                color = p.ink.copy(alpha = 0.10f),
                topLeft = Offset(left, cy - trackHeight / 2f),
                size = Size(trackWidth, trackHeight),
                cornerRadius = corner,
            )
            val filled = trackWidth * fraction
            if (filled > 0f) {
                drawRoundRect(
                    color = p.honeyDeep,
                    topLeft = Offset(left, cy - trackHeight / 2f),
                    size = Size(filled, trackHeight),
                    cornerRadius = corner,
                )
            }

            val beadRadius = 9.dp.toPx()
            val cx = (left + filled).coerceIn(left + beadRadius, right - beadRadius)
            drawCircle(Color.White, radius = beadRadius + 2.dp.toPx(), center = Offset(cx, cy))
            drawCircle(p.honeyDeep, radius = beadRadius, center = Offset(cx, cy))
            drawCircle(
                color = p.ink,
                radius = 2.5.dp.toPx(),
                center = Offset(cx + beadRadius * 0.42f, cy + beadRadius * 0.18f),
            )
            drawSparkle(
                color = Color.White,
                center = Offset(cx + beadRadius * 1.15f, cy - beadRadius * 1.25f),
                radius = 4.5.dp.toPx(),
            )
        }
    }
}

private fun androidx.compose.ui.graphics.drawscope.DrawScope.drawSparkle(
    color: Color,
    center: Offset,
    radius: Float,
) {
    val thin = radius * 0.34f
    val path = Path().apply {
        moveTo(center.x, center.y - radius)
        quadraticBezierTo(center.x + thin * 0.2f, center.y - thin, center.x + radius, center.y)
        quadraticBezierTo(center.x + thin * 0.2f, center.y + thin, center.x, center.y + radius)
        quadraticBezierTo(center.x - thin * 0.2f, center.y + thin, center.x - radius, center.y)
        quadraticBezierTo(center.x - thin * 0.2f, center.y - thin, center.x, center.y - radius)
        close()
    }
    drawPath(path, color.copy(alpha = 0.9f))
}

/** Solid black rounded-rectangle: the only primary action style in the system. */
@Composable
fun HoneyPrimaryButton(
    text: String,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    compact: Boolean = false,
    enabled: Boolean = true,
    iconRes: Int? = null,
) {
    val height = if (compact) HoneyBead.compactButtonHeight else HoneyBead.buttonHeight
    val bg = Color(0xFF141414)
    Box(
        modifier = modifier
            .height(height)
            .clip(HoneyBead.buttonShape)
            .background(bg.copy(alpha = if (enabled) 1f else 0.35f))
            .clickable(enabled = enabled, onClick = onClick)
            .padding(horizontal = if (compact) 14.dp else 20.dp),
        contentAlignment = Alignment.Center,
    ) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            if (iconRes != null) {
                Icon(
                    painter = painterResource(iconRes),
                    contentDescription = null,
                    tint = Color.White,
                    modifier = Modifier.size(if (compact) 14.dp else 18.dp),
                )
                Spacer(Modifier.width(8.dp))
            }
            Text(
                text = text,
                style = HoneyBead.button.copy(fontSize = if (compact) 14.sp else 16.sp),
                color = Color.White,
            )
        }
    }
}

/** Grey genre tile with one saturated stripe clipped by the 7dp radius. */
@Composable
fun HoneyStripeTile(
    label: String,
    isDark: Boolean,
    modifier: Modifier = Modifier,
    meta: String? = null,
    stripe: Color? = null,
    onClick: () -> Unit,
) {
    val p = HoneyBead.of(isDark)
    Row(
        modifier = modifier
            .height(HoneyBead.stripeTileHeight)
            .clip(HoneyBead.stripeTileShape)
            .background(p.tile)
            .clickable(onClick = onClick),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Box(
            modifier = Modifier
                .width(HoneyBead.stripeWidth)
                .fillMaxSize()
                .background(stripe ?: HoneyBead.stripeFor(label, p)),
        )
        Column(modifier = Modifier.padding(horizontal = 12.dp)) {
            Text(
                text = label,
                style = HoneyBead.tileStyle,
                color = p.text,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
            if (!meta.isNullOrBlank()) {
                Text(text = meta, style = HoneyBead.meta, color = p.secondary, maxLines = 1)
            }
        }
    }
}

/** Frosted quick tile: 34% white pane with bubbles and a white label slab. */
@Composable
fun HoneyQuickTile(
    label: String,
    isDark: Boolean,
    modifier: Modifier = Modifier,
    meta: String? = null,
    iconRes: Int? = null,
    icon: ImageVector? = null,
    onClick: () -> Unit,
) {
    val p = HoneyBead.of(isDark)
    Column(
        modifier = modifier
            .height(132.dp)
            .clip(HoneyBead.quickTileShape)
            .background(if (isDark) p.surface.copy(alpha = 0.55f) else Color.White.copy(alpha = 0.34f))
            .clickable(onClick = onClick),
    ) {
        Box(modifier = Modifier.weight(1f).fillMaxWidth()) {
            Canvas(modifier = Modifier.fillMaxSize()) {
                drawCircle(
                    color = Color.White.copy(alpha = if (isDark) 0.06f else 0.30f),
                    radius = 32.dp.toPx(),
                    center = Offset(size.width * 0.72f, size.height * 0.34f),
                )
                drawCircle(
                    color = Color.White.copy(alpha = if (isDark) 0.05f else 0.22f),
                    radius = 8.dp.toPx(),
                    center = Offset(size.width * 0.26f, size.height * 0.70f),
                )
            }
            Box(modifier = Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                when {
                    iconRes != null -> Icon(
                        painter = painterResource(iconRes),
                        contentDescription = null,
                        tint = p.ink,
                        modifier = Modifier.size(26.dp),
                    )
                    icon != null -> Icon(icon, contentDescription = null, tint = p.ink, modifier = Modifier.size(26.dp))
                }
            }
        }
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .background(Color.White.copy(alpha = if (isDark) 0.07f else 0.92f))
                .padding(horizontal = 12.dp, vertical = 10.dp),
        ) {
            Text(text = label, style = HoneyBead.rowTitle, color = p.ink, maxLines = 1, overflow = TextOverflow.Ellipsis)
            if (!meta.isNullOrBlank()) {
                Text(text = meta, style = HoneyBead.meta, color = p.secondary, maxLines = 1)
            }
        }
    }
}

@Composable
fun HoneySectionHeader(
    title: String,
    isDark: Boolean,
    modifier: Modifier = Modifier,
    action: (() -> Unit)? = null,
) {
    val p = HoneyBead.of(isDark)
    Row(
        modifier = modifier
            .fillMaxWidth()
            .padding(horizontal = HoneyBead.margin, vertical = 8.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.SpaceBetween,
    ) {
        Text(text = title, style = HoneyBead.section, color = p.ink, maxLines = 1)
        if (action != null) {
            Text(
                text = "›",
                style = HoneyBead.section,
                color = p.tertiary,
                modifier = Modifier.clickable(onClick = action),
            )
        }
    }
}

/** Flat white card: 18dp radius, no border, 5% shadow. */
@Composable
fun HoneyCard(
    isDark: Boolean,
    modifier: Modifier = Modifier,
    content: @Composable () -> Unit,
) {
    val p = HoneyBead.of(isDark)
    Box(
        modifier = modifier
            .clip(HoneyBead.cardShape)
            .background(p.surface)
            .padding(HoneyBead.cardPadding),
    ) {
        content()
    }
}

/** Ember waveform used on the row that is currently playing. */
/**
 * 「正在播放」的跳动波形。播放中三根柱子错相位上下律动，暂停时定住，不再是一张静态图。
 */
@Composable
fun EmberWaveform(
    isDark: Boolean,
    modifier: Modifier = Modifier,
    barCount: Int = 3,
    isPlaying: Boolean = true,
) {
    val p = HoneyBead.of(isDark)
    var phase = 0f
    if (isPlaying) {
        val transition = rememberInfiniteTransition(label = "emberWave")
        phase = transition.animateFloat(
            initialValue = 0f,
            targetValue = (2f * Math.PI).toFloat(),
            animationSpec = infiniteRepeatable(
                animation = tween(durationMillis = 1150, easing = LinearEasing),
                repeatMode = RepeatMode.Restart,
            ),
            label = "emberPhase",
        ).value
    }
    Canvas(modifier = modifier.size(width = 14.dp, height = 14.dp)) {
        val gap = size.width / (barCount * 2f + 1f)
        repeat(barCount) { index ->
            val factor = if (isPlaying) {
                // 每根柱子相位错开 1/3 个周期，形成来回涌动的律动
                val wave = kotlin.math.sin(phase + index * 2.0944f)
                0.30f + 0.70f * ((wave + 1f) / 2f)
            } else {
                if (index % 2 == 0) 0.45f else 0.85f
            }
            val h = size.height * factor
            drawRoundRect(
                color = p.accent,
                topLeft = Offset(gap + index * gap * 2f, (size.height - h) / 2f),
                size = Size(gap, h),
                cornerRadius = CornerRadius(gap / 2f, gap / 2f),
            )
        }
    }
}

/** Small honey-soft capsule, e.g. a quality tag. */
@Composable
fun HoneyCapsule(text: String, isDark: Boolean, modifier: Modifier = Modifier, color: Color? = null) {
    val p = HoneyBead.of(isDark)
    Box(
        modifier = modifier
            .clip(RoundedCornerShape(999.dp))
            .background(color ?: p.honeySoft)
            .padding(horizontal = 7.dp, vertical = 2.dp),
    ) {
        Text(text = text, style = HoneyBead.meta.copy(fontSize = 10.sp, fontWeight = FontWeight.SemiBold), color = p.ink)
    }
}

@Composable
fun HoneyHairline(isDark: Boolean, modifier: Modifier = Modifier) {
    Box(
        modifier = modifier
            .fillMaxWidth()
            .height(0.5.dp)
            .background(if (isDark) HoneyBead.dark.hairline else HoneyBead.light.hairline),
    )
}

@Composable
fun HoneySurface(isDark: Boolean, shape: RoundedCornerShape, modifier: Modifier = Modifier, content: @Composable () -> Unit) {
    val p = HoneyBead.of(isDark)
    Box(modifier = modifier.clip(shape).background(p.surface)) { content() }
}

@Composable
fun HoneyInkIconButton(
    iconRes: Int,
    contentDescription: String?,
    isDark: Boolean,
    modifier: Modifier = Modifier,
    onClick: () -> Unit,
) {
    val p = HoneyBead.of(isDark)
    Box(
        modifier = modifier
            .size(44.dp)
            .clip(RoundedCornerShape(10.dp))
            .clickable(onClick = onClick),
        contentAlignment = Alignment.Center,
    ) {
        Icon(painterResource(iconRes), contentDescription, tint = p.ink, modifier = Modifier.size(22.dp))
    }
}

/**
 * 「正在播放」那一行的液态玻璃底。
 *
 * 这里刻意不做真像素采样：列表行本身就在页面的 layerBackdrop 录制层里，
 * 再从这一层取背景会自己采样自己。页面底色是平滑的蜂蜜渐变，玻璃真正
 * 看得出来的部分是半透明本体 + 上缘高光 + 主题色折射 + 发丝描边 + 外投影，
 * 这几样都手绘出来，在渐变背景上和真模糊几乎分不出差别。
 */
fun Modifier.liquidGlassRow(
    isDark: Boolean,
    accent: Color,
    corner: Dp = 14.dp,
): Modifier = this
    .shadow(
        elevation = 9.dp,
        shape = RoundedCornerShape(corner),
        clip = false,
        ambientColor = Color.Black.copy(alpha = if (isDark) 0.22f else 0.09f),
        spotColor = Color.Black.copy(alpha = if (isDark) 0.26f else 0.11f),
    )
    .drawWithCache {
        val radius = corner.toPx()
        val cr = CornerRadius(radius, radius)
        val w = size.width
        val h = size.height
        val body = Brush.verticalGradient(
            colors = listOf(
                Color.White.copy(alpha = if (isDark) 0.16f else 0.74f),
                Color.White.copy(alpha = if (isDark) 0.05f else 0.40f),
            ),
            endY = h,
        )
        val sheen = Brush.radialGradient(
            colors = listOf(
                accent.copy(alpha = if (isDark) 0.22f else 0.24f),
                Color.Transparent,
            ),
            center = Offset(w * 0.22f, 0f),
            radius = (w * 0.9f).coerceAtLeast(1f),
        )
        val rim = Brush.verticalGradient(
            colors = listOf(
                Color.White.copy(alpha = if (isDark) 0.46f else 0.95f),
                Color.White.copy(alpha = if (isDark) 0.08f else 0.42f),
            ),
            endY = h,
        )
        val rimStroke = Stroke(width = 0.9.dp.toPx())
        val hairline = 0.9.dp.toPx()
        val highlight = Color.White.copy(alpha = if (isDark) 0.34f else 0.90f)
        onDrawBehind {
            drawRoundRect(brush = body, cornerRadius = cr)
            drawRoundRect(brush = sheen, cornerRadius = cr)
            drawRoundRect(brush = rim, cornerRadius = cr, style = rimStroke)
            // 顶缘一道细高光，模拟玻璃厚度
            drawLine(
                color = highlight,
                start = Offset(radius * 1.1f, hairline),
                end = Offset(w - radius * 1.1f, hairline),
                strokeWidth = hairline,
            )
        }
    }

/**
 * 「正在播放」标记：主题色实心磨砂底 + 主题色描边 + 左缘一道色条。
 * 不靠背景明暗取胜——底色、描边、色条三重视觉锚点，白底、深底、彩色壁上都能认出来。
 */
fun Modifier.frostedRow(
    isDark: Boolean,
    accent: Color,
    corner: Dp = 14.dp,
    tintAlpha: Float = 1f,
): Modifier = this.drawWithCache {
    val radius = corner.toPx()
    val cr = CornerRadius(radius, radius)
    val h = size.height
    // 主体：一层实打实的强调色底，浅色下约等于「淡主题色卡片」
    val wash = Brush.verticalGradient(
        colors = listOf(
            accent.copy(alpha = (if (isDark) 0.34f else 0.30f) * tintAlpha),
            accent.copy(alpha = (if (isDark) 0.20f else 0.18f) * tintAlpha),
        ),
        endY = h,
    )
    // 再叠一层很薄的乳白，做出磨砂的哑光感（不是玻璃那种高光）
    val body = Brush.verticalGradient(
        colors = listOf(
            Color.White.copy(alpha = (if (isDark) 0.04f else 0.22f) * tintAlpha),
            Color.White.copy(alpha = 0f),
        ),
        endY = h * 0.7f,
    )
    // 边缘：1.4dp 强调色描边，边界一定看得见
    val edge = accent.copy(alpha = (if (isDark) 0.62f else 0.58f) * tintAlpha)
    val stroke = Stroke(width = 1.4.dp.toPx())
    onDrawBehind {
        drawRoundRect(brush = wash, cornerRadius = cr)
        drawRoundRect(brush = body, cornerRadius = cr)
        drawRoundRect(color = edge, cornerRadius = cr, style = stroke)
    }
}

/**
 * 可复用的液态玻璃面板：背后有真实录制层时走 drawBackdrop（模糊 + 边缘折射 + 色散），
 * 没有录制层时退回手绘玻璃，保证预览和异常情况也不塌。
 */
fun Modifier.liquidGlassSurface(
    backdrop: LayerBackdrop?,
    isDark: Boolean,
    accent: Color,
    corner: Dp = 24.dp,
    shadowRadius: Dp = 14.dp,
): Modifier {
    val shape = RoundedCornerShape(corner)
    val base = if (backdrop != null) {
        this.drawBackdrop(
            backdrop = backdrop,
            shape = { shape },
            effects = {
                vibrancy()
                blur(20.dp.toPx())
                lens(
                    refractionHeight = 10.dp.toPx(),
                    refractionAmount = 34.dp.toPx(),
                    depthEffect = true,
                    chromaticAberration = true,
                )
            },
            shadow = {
                Shadow(
                    radius = shadowRadius,
                    color = Color.Black.copy(alpha = if (isDark) 0.42f else 0.18f),
                )
            },
        )
    } else {
        this.liquidGlassRow(isDark = isDark, accent = accent, corner = corner)
    }
    return base
        .clip(shape)
        .background(if (isDark) Color.Black.copy(alpha = 0.26f) else Color.White.copy(alpha = 0.32f))
        .border(0.6.dp, Color.White.copy(alpha = if (isDark) 0.24f else 0.50f), shape)
}