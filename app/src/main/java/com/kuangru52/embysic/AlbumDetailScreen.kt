package com.kuangru52.embysic

import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material3.LocalContentColor
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.Alignment
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import coil.compose.AsyncImage
import coil.request.ImageRequest

/**
 * Honey Bead "单张专辑播放详情"：蜂蜜页头里放封面 + eyebrow + 大标题 + 歌手 + 曲目统计，
 * 下面是墨色「全部播放」/ 白色「随机」，再往下是 canvas 上的曲目行（正在播放那行浮起成白卡）。
 * 纯展示层，所有动作都通过回调交给 LibraryFragment，不改任何数据链路。
 */
@Composable
fun AlbumDetailScreen(
    title: String,
    path: String = "",
    artist: String,
    tracks: List<EmbyItem>,
    coverUrls: List<String>,
    serverUrl: String,
    accessToken: String,
    isDark: Boolean,
    playingMediaId: String?,
    isPlaying: Boolean,
    onBack: () -> Unit,
    onPlayAll: () -> Unit,
    onShuffle: () -> Unit,
    onTrackClick: (Int) -> Unit,
    onTrackDelete: (EmbyItem) -> Unit,
) {
    val p = HoneyBead.of(isDark)
    val totalMs = tracks.sumOf { ((it.RunTimeTicks ?: 0L) / 10_000L) }
    val totalMin = (totalMs / 60_000L).coerceAtLeast(0L)
    val playingBaseId = playingMediaId?.substringBefore('_')
    // 这一层是「一张专辑」还是「合集杂文件夹」：后者每首属于不同专辑，
    // 不能拿文件夹封面顶替（会把 20 多首不同的歌统统显示成同一张图）。
    val singleAlbum = tracks.mapNotNull { it.Album?.takeIf { name -> name.isNotBlank() } }.distinct().size <= 1
    // -1 = 没有行处于「长按待删除」状态
    var deletePos by remember { mutableIntStateOf(-1) }

    Box(modifier = Modifier.fillMaxSize()) {
        HoneyGlowBackdrop(
            isDark = isDark,
            modifier = Modifier.fillMaxSize(),
            glowHeightFraction = 0.52f,
        )

        LazyColumn(
            modifier = Modifier.fillMaxSize(),
            contentPadding = PaddingValues(bottom = 190.dp),
        ) {
            item { AlbumTopBar(isDark, onBack) }

            item {
                AlbumHeader(
                    title = title,
                    path = path,
                    artist = artist,
                    trackCount = tracks.size,
                    totalMin = totalMin,
                    coverUrls = coverUrls,
                    isDark = isDark,
                )
            }

            item { AlbumActions(isDark, onPlayAll, onShuffle) }

            item {
                Text(
                    text = stringResource(R.string.tracks),
                    style = HoneyBead.section,
                    color = p.ink,
                    modifier = Modifier.padding(
                        start = HoneyBead.margin,
                        end = HoneyBead.margin,
                        top = 16.dp,
                        bottom = 6.dp,
                    ),
                )
            }

            itemsIndexed(tracks, key = { _, item -> item.Id }) { index, track ->
                val isCurrent = playingBaseId != null && playingBaseId == track.Id
                AlbumTrackRow(
                    track = track,
                    serverUrl = serverUrl,
                    accessToken = accessToken,
                    allowFolderFallback = singleAlbum,
                    isDark = isDark,
                    isCurrent = isCurrent,
                    isPlaying = isCurrent && isPlaying,
                    fallbackArtist = artist,
                    showDelete = deletePos == index,
                    onLongPress = {
                        val prev = deletePos
                        deletePos = index
                        if (prev == index) deletePos = -1
                    },
                    onClick = {
                        deletePos = -1
                        onTrackClick(index)
                    },
                    onDelete = {
                        deletePos = -1
                        onTrackDelete(track)
                    },
                )
            }
        }
    }
}

/** 层级路径太长时只留最后两段，前面用省略号，保证一行放得下。 */
private fun shortFolderPath(path: String): String {
    val parts = path.split(" / ").map { it.trim() }.filter { it.isNotEmpty() }
    return if (parts.size <= 3) parts.joinToString(" / ")
    else "… / " + parts.takeLast(2).joinToString(" / ")
}

@Composable
private fun AlbumTopBar(
    isDark: Boolean,
    onBack: () -> Unit,
) {
    val p = HoneyBead.of(isDark)

    Row(
        modifier = Modifier
            .fillMaxWidth()
            .statusBarsPadding()
            .padding(start = 8.dp, end = 14.dp, top = 6.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        IconButton(onClick = onBack, modifier = Modifier.size(44.dp)) {
            Icon(
                imageVector = Icons.AutoMirrored.Filled.ArrowBack,
                contentDescription = stringResource(R.string.cd_back),
                tint = p.ink,
                modifier = Modifier.size(24.dp),
            )
        }
    }
}

@Composable
private fun AlbumHeader(
    title: String,
    path: String,
    artist: String,
    trackCount: Int,
    totalMin: Long,
    coverUrls: List<String>,
    isDark: Boolean,
) {
    val p = HoneyBead.of(isDark)
    var attempt by remember(coverUrls) { mutableIntStateOf(0) }

    Row(
        modifier = Modifier
            .fillMaxWidth()
            .padding(start = HoneyBead.margin, end = HoneyBead.margin, top = 8.dp),
        verticalAlignment = Alignment.Top,
    ) {
        Box(
            modifier = Modifier
                .size(150.dp)
                .clip(HoneyBead.artShape),
        ) {
            // 底层永远是扁平海报，封面加载失败/不存在时也不会留白
            HoneyAlbumPoster(seed = title, isDark = isDark)
            val url = coverUrls.getOrNull(attempt)
            if (!url.isNullOrBlank()) {
                AsyncImage(
                    model = url,
                    contentDescription = null,
                    modifier = Modifier.fillMaxSize(),
                    contentScale = ContentScale.Crop,
                    onError = { attempt += 1 },
                )
            }
        }

        Spacer(Modifier.width(14.dp))

        Column(modifier = Modifier.weight(1f)) {
            Text(text = stringResource(R.string.kind_album), style = HoneyBead.eyebrow, color = p.ink.copy(alpha = 0.62f))
            Spacer(Modifier.height(2.dp))
            Text(
                text = title,
                style = HoneyBead.title,
                color = p.ink,
                maxLines = 3,
                overflow = TextOverflow.Ellipsis,
            )
            Spacer(Modifier.height(8.dp))
            Row(verticalAlignment = Alignment.CenterVertically) {
                ArtistAvatar(name = artist, isDark = isDark, size = 20.dp)
                Spacer(Modifier.width(6.dp))
                Text(
                    text = artist,
                    style = HoneyBead.meta,
                    color = p.ink.copy(alpha = 0.75f),
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
            }
            Spacer(Modifier.height(4.dp))
            Text(
                text = stringResource(R.string.album_stats, trackCount, totalMin),
                style = HoneyBead.meta,
                color = p.ink.copy(alpha = 0.55f),
            )
            // 曲目所在的文件夹路径：小字放在统计行下面，替代原先拿文件夹名当专辑名的做法
            if (path.isNotBlank()) {
                Spacer(Modifier.height(3.dp))
                Text(
                    text = shortFolderPath(path),
                    style = HoneyBead.meta.copy(fontSize = 11.sp),
                    color = p.ink.copy(alpha = 0.42f),
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
            }
        }
    }
}

@Composable
private fun AlbumActions(
    isDark: Boolean,
    onPlayAll: () -> Unit,
    onShuffle: () -> Unit,
) {
    // 0 = 全部播放，1 = 随机播放：选中的那个放大一点、变白，动画在两种状态间过渡
    var selected by remember { mutableIntStateOf(0) }

    Row(
        modifier = Modifier
            .fillMaxWidth()
            .padding(start = HoneyBead.margin, end = HoneyBead.margin, top = 16.dp),
        horizontalArrangement = Arrangement.spacedBy(10.dp),
    ) {
        AlbumActionButton(
            label = stringResource(R.string.play_all),
            active = selected == 0,
            modifier = Modifier.weight(1f),
            onClick = {
                selected = 0
                onPlayAll()
            },
        ) {
            Icon(
                imageVector = Icons.Default.PlayArrow,
                contentDescription = null,
                modifier = Modifier.size(20.dp),
            )
        }

        AlbumActionButton(
            label = stringResource(R.string.shuffle),
            active = selected == 1,
            modifier = Modifier.weight(1f),
            onClick = {
                selected = 1
                onShuffle()
            },
        ) {
            Icon(
                painter = painterResource(id = R.drawable.ic_shuffle_vector),
                contentDescription = null,
                modifier = Modifier.size(18.dp),
            )
        }
    }
}

/** 未选中是黑底白字，选中后放大 6% 并翻成白底黑字。 */
@Composable
private fun AlbumActionButton(
    label: String,
    active: Boolean,
    modifier: Modifier = Modifier,
    onClick: () -> Unit,
    icon: @Composable () -> Unit,
) {
    val scale by animateFloatAsState(
        targetValue = if (active) 1.06f else 1f,
        animationSpec = spring(dampingRatio = 0.55f, stiffness = 420f),
        label = "albumActionScale",
    )
    val bg by animateColorAsState(
        targetValue = if (active) Color.White else Color(0xFF141414),
        animationSpec = tween(220),
        label = "albumActionBg",
    )
    val fg by animateColorAsState(
        targetValue = if (active) Color(0xFF141414) else Color.White,
        animationSpec = tween(220),
        label = "albumActionFg",
    )

    Row(
        modifier = modifier
            .graphicsLayer {
                scaleX = scale
                scaleY = scale
            }
            .height(HoneyBead.buttonHeight)
            .clip(HoneyBead.buttonShape)
            .background(bg)
            .clickable(onClick = onClick),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.Center,
    ) {
        CompositionLocalProvider(LocalContentColor provides fg) { icon() }
        Spacer(Modifier.width(6.dp))
        Text(text = label, style = HoneyBead.button, color = fg)
    }
}

@OptIn(ExperimentalFoundationApi::class)
@Composable
private fun AlbumTrackRow(
    track: EmbyItem,
    serverUrl: String,
    accessToken: String,
    allowFolderFallback: Boolean,
    isDark: Boolean,
    isCurrent: Boolean,
    isPlaying: Boolean,
    fallbackArtist: String,
    showDelete: Boolean,
    onLongPress: () -> Unit,
    onClick: () -> Unit,
    onDelete: () -> Unit,
) {
    val p = HoneyBead.of(isDark)
    val shape = RoundedCornerShape(12.dp)
    val durationMs = (track.RunTimeTicks ?: 0L) / 10_000L
    val trackArtist = track.Artists?.takeIf { it.isNotEmpty() }?.joinToString(" / ")
        ?: track.AlbumArtist
        ?: fallbackArtist
    val qualityTag = remember(track.Id) { getQualityTag(track) }
    // 真实音轨号优先用服务器解析出的标签值；文件没有标签时，退一步用文件名前缀
    // （"01 - xxx.flac" 这种）；两者都没有就留空——绝不按列表位置硬编号。
    val trackNumber: Int? = track.IndexNumber?.takeIf { it > 0 } ?: run {
        val nameToMatch = track.FileName ?: track.Filename ?: track.Name
        Regex("""^(\d{1,3})[\s._\-]""").find(nameToMatch.trim())?.groupValues?.get(1)?.toIntOrNull()
            ?.takeIf { it > 0 }
    }

    Box(
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = 14.dp, vertical = 2.dp)
            .then(
                // 正在播放的曲目用强调色磨砂底 + 强调色标题
                if (isCurrent) {
                    Modifier.frostedRow(isDark = isDark, accent = p.accent, corner = 14.dp)
                } else {
                    Modifier
                },
            )
            .clip(if (isCurrent) RoundedCornerShape(14.dp) else shape)
            .background(Color.Transparent)
            .combinedClickable(onClick = onClick, onLongClick = onLongPress),
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(start = 12.dp, end = 10.dp)
                .height(56.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Box(modifier = Modifier.width(26.dp), contentAlignment = Alignment.CenterStart) {
                if (isCurrent) {
                    EmberWaveform(isDark = isDark, barCount = 3, modifier = Modifier.size(16.dp), isPlaying = PlaybackUiState.isPlaying)
                } else {
                    Text(
                        text = trackNumber?.toString() ?: "",
                        style = HoneyBead.meta,
                        color = p.tertiary,
                    )
                }
            }

            Spacer(Modifier.width(6.dp))

            // 每首歌自己的封面：单张专辑的文件夹里是全一样的图，合集杂文件夹则是各首不同的图
            TrackThumb(
                track = track,
                serverUrl = serverUrl,
                accessToken = accessToken,
                allowFolderFallback = allowFolderFallback,
                artist = trackArtist,
                isDark = isDark,
            )

            Spacer(Modifier.width(10.dp))

            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = track.Name,
                    style = HoneyBead.rowTitle,
                    color = if (isCurrent) p.accent else p.text,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
                Spacer(Modifier.height(1.dp))
                Text(
                    text = trackArtist,
                    style = HoneyBead.meta,
                    color = if (isCurrent) p.accent.copy(alpha = 0.78f) else p.secondary,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
            }

            Spacer(Modifier.width(8.dp))

            // 和最近列表一致：上面是音质格式胶囊，下面是时长
            Column(
                horizontalAlignment = Alignment.End,
                verticalArrangement = Arrangement.Center,
            ) {
                if (!qualityTag.isNullOrEmpty()) {
                    HoneyCapsule(text = qualityTag, isDark = isDark)
                    Spacer(Modifier.height(2.dp))
                }
                if (durationMs > 0) {
                    Text(
                        text = formatTrackTime(durationMs),
                        style = HoneyBead.meta,
                        color = p.tertiary,
                    )
                }
            }

            if (showDelete) {
                Spacer(Modifier.width(8.dp))
                Surface(
                    onClick = onDelete,
                    color = HoneyDanger,
                    shape = HoneyBead.buttonShape,
                ) {
                    Text(
                        text = stringResource(R.string.delete),
                        fontSize = 13.sp,
                        color = Color.White,
                        fontWeight = FontWeight.Bold,
                        modifier = Modifier.padding(horizontal = 12.dp, vertical = 5.dp),
                    )
                }
            }
        }
    }
}

/**
 * 曲目行左侧的小封面。
 *
 * 先读本地缓存（`cache/covers/{歌曲id}.jpg`），没有就按「自身图 → 继承图 → 专辑图 → 父文件夹图」
 * 逐张去 Emby 试，全失败再让网易云补；用的是和迷你条/播放页同一份缓存，
 * 所以一首歌在哪里补到的图，别的地方立刻也能用。
 */
@Composable
private fun TrackThumb(
    track: EmbyItem,
    serverUrl: String,
    accessToken: String,
    allowFolderFallback: Boolean,
    artist: String,
    isDark: Boolean,
) {
    val context = LocalContext.current
    val coverVersion by CoverResolver.version.collectAsState()
    val localCover = remember(track.Id, coverVersion) {
        CoverResolver.coverFile(context, track.Id).takeIf { it.exists() && it.length() > 0 }
    }
    val candidates = remember(track.Id, serverUrl, accessToken, allowFolderFallback) {
        val all = track.primaryImageCandidates(serverUrl, accessToken, 300)
        // 合集文件夹里每首歌属于不同专辑，父文件夹那张图不是它的封面，别拿来顶替
        if (allowFolderFallback) all else all.filterNot { it.contains("/Items/${track.ParentId}/") }
    }

    LaunchedEffect(track.Id, coverVersion) {
        if (localCover == null) {
            if (!CoverResolver.ensureFromCandidates(context, track.Id, candidates)) {
                CoverResolver.ensure(context, track.Id, track.Name, artist, track.Album)
            }
        }
    }

    Box(
        modifier = Modifier
            .size(40.dp)
            .clip(HoneyBead.artShape),
    ) {
        HoneyAlbumPoster(seed = track.Name ?: track.Id, isDark = isDark, modifier = Modifier.fillMaxSize())
        val model = localCover ?: candidates.firstOrNull()
        if (model != null) {
            AsyncImage(
                model = ImageRequest.Builder(context)
                    .data(model)
                    .crossfade(enable = true)
                    .build(),
                contentDescription = null,
                modifier = Modifier.fillMaxSize(),
                contentScale = ContentScale.Crop,
            )
        }
    }
}

/** 歌手首字母圆头像：饱和度来自名字，和封面/条纹同一套配色。 */
@Composable
fun ArtistAvatar(name: String, isDark: Boolean, size: androidx.compose.ui.unit.Dp = 24.dp) {
    val p = HoneyBead.of(isDark)
    val field = HoneyBead.stripeFor(name, p)
    Box(
        modifier = Modifier
            .size(size)
            .clip(CircleShape)
            .background(field),
        contentAlignment = Alignment.Center,
    ) {
        Text(
            text = name.trim().take(1).ifEmpty { "♪" },
            style = HoneyBead.tabStyle,
            color = if (isDark) p.canvas else Color.White,
        )
    }
}

/** 无封面时的扁平海报：深蓝底 + 蜂蜜落日 + 几道横条，和规范的 “cover art” 一致。 */
@Composable
fun HoneyAlbumPoster(seed: String, isDark: Boolean, modifier: Modifier = Modifier) {
    val p = HoneyBead.of(isDark)
    Canvas(modifier = modifier.fillMaxSize()) {
        val w = size.width
        val h = size.height
        drawRect(color = p.artNavy)
        drawRect(
            color = HoneyBead.stripeFor(seed, p).copy(alpha = 0.55f),
            topLeft = androidx.compose.ui.geometry.Offset(0f, h * 0.30f),
            size = androidx.compose.ui.geometry.Size(w, h * 0.24f),
        )
        drawCircle(
            color = p.honey,
            radius = w * 0.20f,
            center = androidx.compose.ui.geometry.Offset(w * 0.5f, h * 0.42f),
        )
        val barTop = h * 0.60f
        val barHeight = h * 0.075f
        for (i in 0 until 4) {
            drawRect(
                color = p.artNavy.copy(alpha = 0.92f),
                topLeft = androidx.compose.ui.geometry.Offset(0f, barTop + i * (barHeight + h * 0.03f)),
                size = androidx.compose.ui.geometry.Size(w, barHeight),
            )
        }
    }
}

private fun formatTrackTime(ms: Long): String {
    val totalSec = (ms / 1000).toInt()
    val minutes = totalSec / 60
    val seconds = totalSec % 60
    return String.format(java.util.Locale.getDefault(), "%d:%02d", minutes, seconds)
}
