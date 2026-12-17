package com.kuangru52.embysic

import android.annotation.SuppressLint
import android.app.Dialog
import kotlin.time.Duration.Companion.milliseconds
import android.content.Context
import android.graphics.Color as AndroidColor
import android.media.AudioManager
import android.os.Bundle
import android.os.Handler
import android.os.Looper
import android.view.LayoutInflater
import android.view.View
import android.view.ViewGroup
import android.view.WindowManager
import android.widget.Toast
import androidx.annotation.OptIn
import androidx.appcompat.app.AppCompatActivity
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.basicMarquee
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.detectVerticalDragGestures
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.gestures.detectHorizontalDragGestures
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.draw.rotate
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.graphics.TransformOrigin
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.layout.boundsInWindow
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.input.pointer.positionChanged
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.layout.positionInWindow
import androidx.compose.ui.platform.ComposeView
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.core.view.ViewCompat
import androidx.core.view.WindowCompat
import androidx.core.view.WindowInsetsControllerCompat
import androidx.lifecycle.lifecycleScope
import androidx.media3.common.MediaItem
import androidx.media3.common.Player
import androidx.media3.common.util.UnstableApi
import coil.compose.AsyncImage
import coil.request.ImageRequest
import com.google.android.material.bottomsheet.BottomSheetBehavior
import com.google.android.material.bottomsheet.BottomSheetDialog
import com.google.android.material.bottomsheet.BottomSheetDialogFragment
import jp.wasabeef.transformers.coil.BlurTransformation
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import java.io.File
import java.util.Locale

@OptIn(UnstableApi::class, androidx.compose.material3.ExperimentalMaterial3Api::class)
class PlayerDialogFragment : BottomSheetDialogFragment() {

    private var player: Player? = null
    fun setPlayer(player: Player) {
        this.player = player
    }

    private var apiService: EmbyApiService? = null
    private var heartLayoutInstance: HeartLayout? = null
    // 缩回迷你播放条的收尾动作，返回键触发 onCancel 时复用
    private var closeAction: (() -> Unit)? = null
    private var closingToMini = false
    private var miniPlayerTransitioned = false

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        setStyle(STYLE_NORMAL, R.style.Theme_PlayerBottomSheet)
    }

    override fun onCreateDialog(savedInstanceState: Bundle?): Dialog {
        val dialog = super.onCreateDialog(savedInstanceState) as BottomSheetDialog
        dialog.behavior.apply {
            state = BottomSheetBehavior.STATE_EXPANDED
            skipCollapsed = true
            isHideable = true
            // 下滑关闭改由 Compose 自己做「缩回迷你播放条」的容器变换，避免 sheet 一路滑出屏幕
            isDraggable = false
        }
        dialog.window?.let { window ->
            // 动效自己画，关掉系统窗口动画与遮罩，收缩过程中才能看到底下的迷你播放条
            window.setWindowAnimations(0)
            window.clearFlags(WindowManager.LayoutParams.FLAG_DIM_BEHIND)
            window.setDimAmount(0f)
            window.setLayout(WindowManager.LayoutParams.MATCH_PARENT, WindowManager.LayoutParams.MATCH_PARENT)
            WindowCompat.setDecorFitsSystemWindows(window, false)
            if (android.os.Build.VERSION.SDK_INT >= android.os.Build.VERSION_CODES.P) {
                window.attributes.layoutInDisplayCutoutMode = WindowManager.LayoutParams.LAYOUT_IN_DISPLAY_CUTOUT_MODE_SHORT_EDGES
            }
        }
        return dialog
    }

    @SuppressLint("DiscouragedApi")
    override fun onStart() {
        super.onStart()
        val dialog = dialog as? BottomSheetDialog
        dialog?.let {
            val res = requireContext().resources
            val bottomSheetId = res.getIdentifier("design_bottom_sheet", "id", "com.google.android.material")
            val bottomSheet = it.findViewById<View>(bottomSheetId)
            bottomSheet?.let { sheet ->
                sheet.layoutParams.height = ViewGroup.LayoutParams.MATCH_PARENT
                sheet.setBackgroundColor(AndroidColor.TRANSPARENT)
                sheet.fitsSystemWindows = false
                
                val behavior = BottomSheetBehavior.from(sheet)
                behavior.state = BottomSheetBehavior.STATE_EXPANDED
                behavior.skipCollapsed = true
            }

            val containerId = res.getIdentifier("container", "id", "com.google.android.material")
            val container = it.findViewById<View>(containerId)
            val coordinatorId = res.getIdentifier("coordinator", "id", "com.google.android.material")
            val coordinator = it.findViewById<View>(coordinatorId)
            
            container?.fitsSystemWindows = false
            container?.let { c -> ViewCompat.setOnApplyWindowInsetsListener(c) { _, insets -> insets } }
            
            coordinator?.fitsSystemWindows = false
            coordinator?.let { co -> ViewCompat.setOnApplyWindowInsetsListener(co) { _, insets -> insets } }
            
            it.window?.let { window ->
                window.setLayout(WindowManager.LayoutParams.MATCH_PARENT, WindowManager.LayoutParams.MATCH_PARENT)
                WindowCompat.setDecorFitsSystemWindows(window, false)
                window.setFlags(WindowManager.LayoutParams.FLAG_LAYOUT_NO_LIMITS, WindowManager.LayoutParams.FLAG_LAYOUT_NO_LIMITS)

                if (android.os.Build.VERSION.SDK_INT >= android.os.Build.VERSION_CODES.P) {
                    window.attributes.layoutInDisplayCutoutMode = WindowManager.LayoutParams.LAYOUT_IN_DISPLAY_CUTOUT_MODE_SHORT_EDGES
                }

                val controller = WindowInsetsControllerCompat(window, window.decorView)
                controller.isAppearanceLightStatusBars = false
                controller.isAppearanceLightNavigationBars = false
            }
        }
    }

    override fun onCreateView(inflater: LayoutInflater, container: ViewGroup?, savedInstanceState: Bundle?): View {
        apiService = RetrofitClient.getEmbyApiService(requireContext())
        val p = player ?: (activity as? HomeActivity)?.mediaController

        val composeView = ComposeView(requireContext())
        composeView.setContent {
            var heartLayoutState by remember { mutableStateOf<HeartLayout?>(null) }

            val host = remember { activity as? HomeActivity }
            val scope = rememberCoroutineScope()
            var dragPx by remember { mutableFloatStateOf(0f) }

            BoxWithConstraints(modifier = Modifier.fillMaxSize()) {
                val screenH = constraints.maxHeight.toFloat()
                val density = resources.displayMetrics.density
                // 竖直位移：0 = 整页占据屏幕；screenH = 完全滑出屏幕底部
                val slideY = remember { Animatable(screenH) }

                LaunchedEffect(Unit) {
                    slideY.animateTo(0f, tween(300, easing = FastOutSlowInEasing))
                }

                val closeToMini: () -> Unit = {
                    if (!closingToMini) {
                        closingToMini = true
                        scope.launch {
                            // 把已经拖下来的位移交接到 slideY 上再继续下推，
                            // 否则松手瞬间会弹回顶部重新滑一遍，看起来很不跟手
                            val from = (slideY.value + dragPx).coerceIn(0f, screenH)
                            dragPx = 0f
                            slideY.snapTo(from)
                            val remain = ((screenH - from) / screenH).coerceIn(0f, 1f)
                            slideY.animateTo(
                                screenH,
                                tween(
                                    (260f * remain).toInt().coerceIn(70, 260),
                                    easing = FastOutSlowInEasing,
                                ),
                            )
                            dismissAllowingStateLoss()
                        }
                    }
                }
                SideEffect { closeAction = closeToMini }

                Box(
                    modifier = Modifier
                        .fillMaxSize()
                        .graphicsLayer {
                            // 只做竖直位移，全程不透明：下滑时不应该变半透明。
                            // 夹在 0 以上：回弹不能把整页顶上去，否则歌词会被顶进状态栏
                            translationY = (slideY.value + dragPx).coerceAtLeast(0f)
                        },
                ) {
                    val settleBack: () -> Unit = {
                        scope.launch {
                            androidx.compose.animation.core.animate(
                                initialValue = dragPx,
                                targetValue = 0f,
                                // 不给回弹留过冲量：过冲就是「词往时间上撞」的那一下
                                animationSpec = spring(dampingRatio = 1f, stiffness = 380f),
                            ) { value, _ -> dragPx = value }
                        }
                    }
                    val releasePull: () -> Unit = {
                        val threshold = maxOf(120f * density, screenH * 0.08f)
                        if (dragPx > threshold) closeToMini() else settleBack()
                    }
                    p?.let { activePlayer ->
                        PlayerComposeScreen(
                            player = activePlayer,
                            apiService = apiService,
                            onDismiss = closeToMini,
                            heartLayout = heartLayoutState,
                            onPullDown = { delta -> dragPx = (dragPx + delta).coerceAtLeast(0f) },
                            onPullRelease = releasePull,
                            onPullCancel = settleBack,
                        )
                    }

                    AndroidView(
                        factory = { context ->
                            HeartLayout(context).also {
                                heartLayoutInstance = it
                                heartLayoutState = it
                            }
                        },
                        modifier = Modifier.fillMaxSize(),
                    )
                }
            }
        }
        return composeView
    }

    override fun onCancel(dialog: android.content.DialogInterface) {
        // 返回键手势也走「缩回迷你播放条」，不再直接消失
        val action = closeAction
        if ((action != null) && !closingToMini) {
            action()
        } else {
            super.onCancel(dialog)
        }
    }

    override fun onDismiss(dialog: android.content.DialogInterface) {
        // 兜底：系统/返回键直接关掉时也把迷你播放条还原
        (activity as? HomeActivity)?.playerTransition = 1f
        closeAction = null
        super.onDismiss(dialog)
    }
}

@OptIn(UnstableApi::class, androidx.compose.material3.ExperimentalMaterial3Api::class)
@Composable
fun PlayerComposeScreen(
    player: Player,
    apiService: EmbyApiService?,
    onDismiss: () -> Unit,
    heartLayout: HeartLayout? = null,
    // 下滑收起播放页：由内部各手势区上报位移，外层负责动画与落点
    onPullDown: ((Float) -> Unit)? = null,
    onPullRelease: (() -> Unit)? = null,
    onPullCancel: (() -> Unit)? = null,
    // 平板三栏用：中栏常驻播放页，不点唱片切歌词、不吃系统状态栏留白、圆角由外层面板决定
    allowLyricsToggle: Boolean = true,
    applyStatusInset: Boolean = true,
    cornerRadiusOverride: androidx.compose.ui.unit.Dp? = null,
    // 三栏模式里底色与光晕由外层面板统一画，播放页自己不再铺一层，免得三栏底色不一样
    drawOwnBackdrop: Boolean = true,
) {
    val context = LocalContext.current
    val activity = context as? AppCompatActivity

    // Honey Bead token：跟随应用主题
    val homeActivityForTheme = context.findHomeActivity()
    val isDark = homeActivityForTheme?.isAppDark() ?: androidx.compose.foundation.isSystemInDarkTheme()
    val p = HoneyBead.of(isDark)
    val handler = remember { Handler(Looper.getMainLooper()) }

    var currentItem by remember { mutableStateOf(player.currentMediaItem) }
    var isPlaying by remember { mutableStateOf(player.isPlaying) }
    var currentPosition by remember { mutableLongStateOf(player.currentPosition) }
    var duration by remember { mutableLongStateOf(player.duration) }
    var repeatMode by remember { mutableIntStateOf(player.repeatMode) }
    var shuffleMode by remember { mutableStateOf(PlaybackMode.shuffle) }

    var isLyricsVisible by remember { mutableStateOf(false) }
    var lyricsLines by remember { mutableStateOf<List<LrcLine>>(emptyList()) }
    // 当前高亮行随播放进度走，用 derivedStateOf 只在真正跨行时才触发重组
    val activeLyricIndex by remember(lyricsLines) {
        derivedStateOf {
            if (lyricsLines.isEmpty()) 0
            else lyricsLines.indexOfLast { it.timeMs <= currentPosition }.coerceAtLeast(0)
        }
    }

    var isDraggingSeekBar by remember { mutableStateOf(false) }
    var dragProgressMs by remember { mutableLongStateOf(0L) }

    var showModeHint by remember { mutableStateOf(false) }
    var modeHintText by remember { mutableStateOf("") }

    var isVolumeHintVisible by remember { mutableStateOf(false) }
    var volumeProgress by remember { mutableIntStateOf(0) }
    var volumeMax by remember { mutableIntStateOf(15) }

    val discAngle = remember { Animatable(0f) }
    var volumeDotViewRef by remember { mutableStateOf<VolumeDotView?>(null) }

    // 唱片旋转：交给动画时钟，只在 graphicsLayer 里读取角度，不触发任何重组
    LaunchedEffect(isPlaying) {
        if (isPlaying) {
            discAngle.animateTo(
                targetValue = discAngle.value + 360f,
                animationSpec = infiniteRepeatable(
                    animation = tween(durationMillis = 24000, easing = LinearEasing),
                    repeatMode = RepeatMode.Restart,
                ),
            )
        }
    }

    // 进度刷新：100ms 一次足够跟手，比原来 30ms 少三分之二的重组
    LaunchedEffect(isPlaying) {
        while (isPlaying) {
            if (!isDraggingSeekBar) {
                currentPosition = player.currentPosition
                val injectDur = player.currentMediaItem?.mediaMetadata?.extras?.getLong("duration_ms") ?: 0L
                duration = if (player.duration > 0) player.duration else injectDur
            }
            delay(100.milliseconds)
        }
    }

    // 监听 Player 事件
    DisposableEffect(player) {
        val listener = object : Player.Listener {
            override fun onMediaItemTransition(mediaItem: MediaItem?, reason: Int) {
                currentItem = mediaItem
                lyricsLines = emptyList()
            }
            override fun onIsPlayingChanged(playing: Boolean) { isPlaying = playing }
            override fun onRepeatModeChanged(rm: Int) { repeatMode = rm }
            override fun onMediaMetadataChanged(metadata: androidx.media3.common.MediaMetadata) {
                currentItem = player.currentMediaItem
            }
        }
        player.addListener(listener)
        onDispose { player.removeListener(listener) }
    }

    // 唱针旋转动画
    val needleAngle by animateFloatAsState(
        targetValue = if (isPlaying) -8f else -35f,
        animationSpec = tween(400),
        label = "needleRotation"
    )

    // 元数据提取
    val metadata = currentItem?.mediaMetadata
    val rawMediaId = currentItem?.mediaId ?: ""
    val itemId = rawMediaId.substringBefore('_')
    val title = metadata?.title?.toString() ?: stringResource(R.string.unknown_song)
    val artist = metadata?.artist?.toString() ?: stringResource(R.string.unknown_artist)
    val album = metadata?.albumTitle?.toString() ?: ""
    val artistAlbumText = if (album.isEmpty()) artist else "$artist - $album"
    val isFavorite = metadata?.extras?.getBoolean("is_favorite", false) ?: false
    val isTranscoding = metadata?.extras?.getBoolean("is_transcoding", false) ?: false
    val codec = metadata?.extras?.getString("codec", stringResource(R.string.unknown_codec))
        ?: stringResource(R.string.unknown_codec)
    val bitrate = (metadata?.extras?.getInt("bitrate", 0) ?: 0) / 1000
    val artworkUri = metadata?.artworkUri

    val safeDuration = if (duration > 0) duration else 1L
    val displayPos = if (isDraggingSeekBar) dragProgressMs else currentPosition.coerceAtMost(safeDuration)

    // 定制拉取 Emby/网易云歌词
    LaunchedEffect(itemId, isLyricsVisible) {
        if (isLyricsVisible && lyricsLines.isEmpty() && itemId.isNotEmpty()) {
            val cachedLyrics = LyricUtils.lyricsCache.get(itemId)
            if (cachedLyrics != null) {
                lyricsLines = cachedLyrics
            } else {
                // Emby 把歌词存成字幕流，走 Subtitles/{index}/Stream.js；没有才降级到网易云
                val embyLines = EmbyLyrics.fetch(
                    context = context,
                    itemId = itemId,
                    mediaSourceId = metadata?.extras?.getString("media_source_id"),
                    title = title,
                    artist = artist,
                )
                if (embyLines.isNotEmpty()) {
                    LyricUtils.lyricsCache.put(itemId, embyLines)
                    lyricsLines = embyLines
                } else {
                    LyricUtils.fetchNeteaseMetadata(
                        context = context,
                        itemId = itemId,
                        title = title,
                        artist = artist,
                        album = album,
                        durationMs = safeDuration,
                        // 封面统一交给 CoverResolver（有候选链 + 匹配校验），
                        // 这里只取歌词，免得把搜错的歌的封面写进缓存
                        skipCover = true,
                        onLyricsReady = { lines -> lyricsLines = lines }
                    )
                }
            }
        }
    }

    val screenCornerRadiusDp = remember {
        if (android.os.Build.VERSION.SDK_INT >= android.os.Build.VERSION_CODES.S) {
            val window = (context as? android.app.Activity)?.window
            val insets = window?.decorView?.rootWindowInsets
            val topLeft = insets?.getRoundedCorner(android.view.RoundedCorner.POSITION_TOP_LEFT)
            val topRight = insets?.getRoundedCorner(android.view.RoundedCorner.POSITION_TOP_RIGHT)
            val radiusPx = topLeft?.radius ?: topRight?.radius ?: (28 * context.resources.displayMetrics.density).toInt()
            (radiusPx / context.resources.displayMetrics.density).dp
        } else {
            28.dp
        }
    }

    Box(
        modifier = Modifier
            .fillMaxSize()
            .clip(RoundedCornerShape(cornerRadiusOverride ?: screenCornerRadiusDp))
            .then(if (drawOwnBackdrop) Modifier.background(p.canvas) else Modifier)
            .clickable { if (allowLyricsToggle && isLyricsVisible) isLyricsVisible = false }
    ) {
        // 1. Honey Bead 底色光晕（替代原来的模糊封面背景）
        if (drawOwnBackdrop) {
            HoneyGlowBackdrop(
                isDark = isDark,
                modifier = Modifier.fillMaxSize(),
                glowHeightFraction = 0.5f,
            )
        }

        val coverVersion by CoverResolver.version.collectAsState()
        val coverFile = remember(itemId, coverVersion) { CoverResolver.coverFile(context, itemId) }
        // 曲目在 Emby 上没有真封面时，建 MediaItem 时就不会再塞 image_url / artworkUri，
        // 这里据此判断要不要去网易云补一张，而不是等一张必然 404 的图挂在那儿。
        val hasEmbyArt = metadata?.extras?.getBoolean("has_primary_image", false) ?: false
        val extraImageUrl = metadata?.extras?.getString("image_url")?.takeIf { it.isNotBlank() }

        LaunchedEffect(itemId, coverVersion, hasEmbyArt, artworkUri) {
            if (itemId.isNotEmpty() && !CoverResolver.hasCover(context, itemId)) {
                // 先按 Emby 的候选地址逐张试（自己/专辑/父文件夹），全都取不到再去网易云。
                // 「服务端说有图」不再等于「这张图能显示」：空壳专辑的地址照样 404。
                val candidates = metadata?.extras?.getStringArrayList("image_candidates").orEmpty()
                if (!CoverResolver.ensureFromCandidates(context, itemId, candidates)) {
                    CoverResolver.ensure(context, itemId, title, artist, album)
                }
            }
        }

        val coverModel: Any? = when {
            CoverResolver.hasCover(context, itemId) -> coverFile
            hasEmbyArt && artworkUri != null -> artworkUri
            hasEmbyArt && !extraImageUrl.isNullOrBlank() -> extraImageUrl
            artworkUri != null -> artworkUri
            !extraImageUrl.isNullOrBlank() -> extraImageUrl
            else -> null
        }

        // 2. 主内容区域
        // 播放页是一个 LAYOUT_NO_LIMITS 的全屏弹窗，rootWindowInsets 在这里经常给 0，
        // 光靠 statusBarsPadding() 会让歌词一路画到时间/Wi-Fi/电池底下。
        // 所以取「系统甜点值」和「inset 值」里更大的那个，保证内容永远从状态栏下方开始。
        val insetTopDp = WindowInsets.statusBars.asPaddingValues().calculateTopPadding()
        val sysBarTopDp = with(LocalDensity.current) { statusBarHeightPx(context).toDp() }
        val contentTopPadding = if (!applyStatusInset) 0.dp
        else if (insetTopDp > sysBarTopDp) insetTopDp else sysBarTopDp

        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(top = contentTopPadding)
                .navigationBarsPadding()
                .padding(horizontal = 24.dp)
        ) {
            // 歌词页不留额外空档：裁切线要正好压在状态栏下沿，和列表页一样齐
            Spacer(modifier = Modifier.height(if (isLyricsVisible) 0.dp else 16.dp))

            // 中间唱片区 / 歌词区（提示文字要落在唱片底部到歌名之间的正中）
            BoxWithConstraints(
                modifier = Modifier
                    .fillMaxWidth()
                    .weight(1f),
                contentAlignment = Alignment.Center
            ) {
                val boxHeight = maxHeight
                val discBottom = maxHeight / 2 + 30.dp + 156.dp
                val gapBelowDisc = maxHeight - discBottom
                val hintY = if (gapBelowDisc > 32.dp) {
                    // 唱片底边到歌名之间（含下方 32dp 留白）取正中
                    discBottom + gapBelowDisc / 2
                } else {
                    maxHeight - 16.dp
                }
                if (!isLyricsVisible) {
                    // 唱片区 (rlDiscContainer: translationY = 30dp)
                    Box(
                        modifier = Modifier
                            .fillMaxSize()
                            .offset(y = 30.dp)
                            .clickable(enabled = allowLyricsToggle) { isLyricsVisible = true }
                            .pullDownToDismiss(onPullDown, onPullRelease, onPullCancel),
                        contentAlignment = Alignment.Center
                    ) {
                        // 唱片区整体等比缩放：平板中栏比手机矮，唱针不至于顶出卡片被切掉
                        val fitScale = ((boxHeight / 2) / 230.dp).coerceIn(0.5f, 1f)
                        Box(
                            modifier = Modifier
                                .requiredSize(310.dp)
                                .graphicsLayer {
                                    scaleX = fitScale
                                    scaleY = fitScale
                                },
                            contentAlignment = Alignment.Center,
                        ) {
                        // 1. 唱片盘框 Ring (310dp x 310dp)
                        Surface(
                            shape = CircleShape,
                            color = p.ink.copy(alpha = 0.05f),
                            border = BorderStroke(1.dp, p.hairline),
                            modifier = Modifier.size(310.dp)
                        ) {}

                        // 2. 黑胶唱片 (300dp x 300dp, 旋转)
                        //    角度在 graphicsLayer 里读取：只重绘这一层，不参与重组
                        Box(
                            modifier = Modifier
                                .size(300.dp)
                                .graphicsLayer { rotationZ = discAngle.value },
                            contentAlignment = Alignment.Center
                        ) {
                            Image(
                                painter = painterResource(id = R.drawable.disk),
                                contentDescription = null,
                                modifier = Modifier.fillMaxSize(),
                                contentScale = ContentScale.Fit
                            )

                            // 200dp 圆形专辑封面（兜底用 Honey Bead 扁平海报，不再出现旧 logo）
                            Surface(
                                shape = CircleShape,
                                modifier = Modifier.size(200.dp)
                            ) {
                                Box(modifier = Modifier.fillMaxSize()) {
                                    HoneyAlbumPoster(seed = title, isDark = isDark)
                                    AsyncImage(
                                        model = coverModel,
                                        contentDescription = null,
                                        modifier = Modifier.fillMaxSize(),
                                        contentScale = ContentScale.Crop,
                                    )
                                }
                            }
                        }

                        // 3. 唱针 ivNeedle (132dp x 161dp, translationX = 30dp, translationY = -145dp, pivot = 25dp)
                        Image(
                            painter = painterResource(id = R.drawable.styli2),
                            contentDescription = null,
                            modifier = Modifier
                                .size(width = 132.dp, height = 161.dp)
                                .offset(x = 30.dp, y = (-145).dp)
                                .graphicsLayer {
                                    rotationZ = needleAngle
                                    transformOrigin = TransformOrigin(25f / 132f, 25f / 161f)
                                }
                        )
                        }
                    }
                } else {
                    // 歌词区：中间歌词列表自己滚动；两侧空白点一下回唱片、下滑收起播放页
                    val listState = rememberLazyListState()
                    LaunchedEffect(activeLyricIndex) {
                        val idx = activeLyricIndex
                        if (lyricsLines.isNotEmpty() && (idx in lyricsLines.indices) && !listState.isScrollInProgress) {
                            listState.animateScrollToItem(idx)
                        }
                    }
                    val blankZone = Modifier
                        .fillMaxHeight()
                        .clickable(
                            interactionSource = remember { MutableInteractionSource() },
                            indication = null
                        ) { isLyricsVisible = false }
                        .pullDownToDismiss(onPullDown, onPullRelease, onPullCancel)

                    Row(modifier = Modifier.fillMaxSize()) {
                        Box(modifier = Modifier.weight(0.32f).then(blankZone))

                        LazyColumn(
                            state = listState,
                            modifier = Modifier
                                .weight(1f)
                                .fillMaxHeight()
                                // 歌词往上滚时在歌区边界就裁掉，别画到状态栏和唱片上面
                                .clipToBounds(),
                            contentPadding = PaddingValues(vertical = 120.dp),
                            horizontalAlignment = Alignment.CenterHorizontally
                        ) {
                            itemsIndexed(lyricsLines) { idx, line ->
                                val isActive = idx == activeLyricIndex
                                Box(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .padding(vertical = 10.dp),
                                    contentAlignment = Alignment.Center
                                ) {
                                    Text(
                                        text = line.text,
                                        fontSize = if (isActive) 18.sp else 15.sp,
                                        fontWeight = if (isActive) FontWeight.Bold else FontWeight.Normal,
                                        color = if (isActive) p.ink else p.ink.copy(alpha = 0.38f),
                                        textAlign = TextAlign.Center,
                                        modifier = Modifier
                                            .clickable {
                                                if (line.timeMs >= 0) {
                                                    // 点哪一句就从这一句开始播
                                                    player.seekTo(line.timeMs)
                                                    player.play()
                                                }
                                            }
                                            .padding(horizontal = 12.dp, vertical = 6.dp)
                                    )
                                }
                            }
                        }

                        Box(modifier = Modifier.weight(0.32f).then(blankZone))
                    }
                }

                // 唱片页：提示文字浮在唱片底部与歌名之间的正中
                if (!isLyricsVisible && (showModeHint || isVolumeHintVisible)) {
                    Box(
                        modifier = Modifier
                            .align(Alignment.TopCenter)
                            .offset(y = hintY)
                            .fillMaxWidth()
                            .height(32.dp),
                        contentAlignment = Alignment.Center
                    ) {
                        PlayerHint(
                            showModeHint = showModeHint,
                            modeHintText = modeHintText,
                            isVolumeHintVisible = isVolumeHintVisible,
                            volumeProgress = volumeProgress,
                            volumeMax = volumeMax,
                            p = p,
                        )
                    }
                }
            }

            // 歌词页把提示放回歌词下方；唱片页这里只留固定高度，保证歌名位置不跳动
            if (isLyricsVisible) {
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(32.dp)
                        .padding(top = 8.dp, bottom = 4.dp),
                    contentAlignment = Alignment.Center
                ) {
                    PlayerHint(
                        showModeHint = showModeHint,
                        modeHintText = modeHintText,
                        isVolumeHintVisible = isVolumeHintVisible,
                        volumeProgress = volumeProgress,
                        volumeMax = volumeMax,
                        p = p,
                    )
                }
            } else {
                Spacer(modifier = Modifier.height(32.dp))
            }

            // 歌名、歌手与收藏按钮
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Column(
                    modifier = Modifier
                        .weight(1f)
                        .clickable {
                            if (itemId.isNotEmpty()) {
                                onDismiss()
                                val fragment = LibraryFragment().apply {
                                    arguments = Bundle().apply { putString("target_item_id", rawMediaId) }
                                }
                                (activity as? HomeActivity)?.replaceFragment(fragment, "library_locate")
                            }
                        }
                ) {
                    Text(
                        text = title,
                        style = HoneyBead.title,
                        color = p.ink,
                        maxLines = 1,
                        modifier = Modifier.basicMarquee()
                    )
                    Spacer(modifier = Modifier.height(4.dp))
                    Text(
                        text = artistAlbumText,
                        fontSize = 15.sp,
                        color = p.secondary,
                        maxLines = 1,
                        modifier = Modifier
                            .basicMarquee()
                            .clickable {
                                // 点「歌手 · 专辑」直接进这张专辑的专辑页（专辑页拿不到才退回所在文件夹）
                                val albumId = metadata?.extras?.getString("album_id")?.takeIf { it.isNotBlank() }
                                    ?: metadata?.extras?.getString("parent_id")?.takeIf { it.isNotBlank() }
                                if (albumId != null) {
                                    onDismiss()
                                    val fragment = LibraryFragment().apply {
                                        arguments = Bundle().apply {
                                            putString("album_id", albumId)
                                            putString("album_name", album)
                                        }
                                    }
                                    (activity as? HomeActivity)?.replaceFragment(fragment, "album_$albumId")
                                }
                            }
                    )
                }

                Spacer(modifier = Modifier.width(16.dp))

                // 收藏按钮 (带 Q 弹缩放 + HeartLayout 爱心碎裂/飞出动效)
                var isHeartBouncing by remember { mutableStateOf(false) }
                val heartScale by animateFloatAsState(
                    targetValue = if (isHeartBouncing) 1.35f else 1.0f,
                    animationSpec = spring(dampingRatio = Spring.DampingRatioMediumBouncy, stiffness = Spring.StiffnessLow),
                    label = "heartScale",
                    finishedListener = { isHeartBouncing = false }
                )
                var heartCenterPos by remember { mutableStateOf<androidx.compose.ui.geometry.Offset?>(null) }

                IconButton(
                    onClick = {
                        isHeartBouncing = true
                        val isFav = metadata?.extras?.getBoolean("is_favorite", false) ?: false
                        val prefsEdit = context.getSharedPreferences("embysic_prefs", Context.MODE_PRIVATE)
                        val uId = prefsEdit.getString("user_id", "") ?: ""
                        val token = prefsEdit.getString("access_token", "") ?: ""
                        val auth = "MediaBrowser Token=\"$token\""

                        activity?.lifecycleScope?.launch {
                            try {
                                val dm = context.resources.displayMetrics
                                val centerX = heartCenterPos?.x ?: (dm.widthPixels - 40f * dm.density)
                                val centerY = heartCenterPos?.y ?: (dm.heightPixels - 250f * dm.density)

                                if (isFav) {
                                    apiService?.unmarkFavorite(uId, itemId, auth)
                                    heartLayout?.shatterHeart(centerX, centerY)
                                } else {
                                    apiService?.markFavorite(uId, itemId, auth)
                                    repeat(5) { step ->
                                        handler.postDelayed(
                                            {
                                                heartLayout?.addHeart(centerX, centerY)
                                            },
                                            step * 100L,
                                        )
                                    }
                                }
                                metadata?.extras?.putBoolean("is_favorite", !isFav)
                                Toast.makeText(
                                    context,
                                    if (!isFav) context.getString(R.string.added_to_favorites)
                                    else context.getString(R.string.removed_from_favorites),
                                    Toast.LENGTH_SHORT,
                                ).show()
                            } catch (_: Exception) {}
                        }
                    },
                    modifier = Modifier
                        .size(32.dp)
                        .onGloballyPositioned { coords ->
                            val pos = coords.positionInWindow()
                            val sz = coords.size
                            heartCenterPos = androidx.compose.ui.geometry.Offset(pos.x + (sz.width / 2f), pos.y + (sz.height / 2f))
                        }
                        .graphicsLayer {
                            scaleX = heartScale
                            scaleY = heartScale
                        }
                ) {
                    Icon(
                        painter = painterResource(id = if (isFavorite) R.drawable.ic_heart else R.drawable.ic_heart_border),
                        contentDescription = stringResource(R.string.cd_favorite),
                        tint = if (isFavorite) p.accent else p.tertiary,
                        modifier = Modifier.size(32.dp)
                    )
                }
            }

            // 音质标签 (tvAudioQuality: 11sp, marginTop 12dp)
            var qualityClickCount by remember { mutableIntStateOf(0) }
            var lastQualityClickTime by remember { mutableLongStateOf(0L) }

            val qualityText = if (!isTranscoding) stringResource(R.string.source_playback, codec, bitrate) else stringResource(R.string.transcoding, codec, bitrate)
            Text(
                text = qualityText,
                fontSize = 11.sp,
                color = if (!isTranscoding) p.accent else p.tertiary,
                modifier = Modifier
                    .padding(top = 12.dp)
                    .clickable {
                        val now = System.currentTimeMillis()
                        if (now - lastQualityClickTime < 500) {
                            qualityClickCount++
                        } else {
                            qualityClickCount = 1
                        }
                        lastQualityClickTime = now

                        if (qualityClickCount >= 5) {
                            qualityClickCount = 0
                            // 只在本次会话内切换：冷启动会回到转码，不写 prefs
                            MediaItemUtils.isForceDirectMode = !MediaItemUtils.isForceDirectMode
                            val currentPos = player.currentPosition
                            val prefsEdit = context.getSharedPreferences("embysic_prefs", Context.MODE_PRIVATE)
                            val server = prefsEdit.getString("server_url", "") ?: ""
                            val token = prefsEdit.getString("access_token", "") ?: ""
                            val uId = prefsEdit.getString("user_id", "") ?: ""
                            val auth = "MediaBrowser Token=\"$token\""

                            activity?.lifecycleScope?.launch {
                                try {
                                    val embyItem = apiService?.getItem(uId, itemId, auth) ?: return@launch
                                    val newItem = MediaItemUtils.buildMediaItem(
                                        context, embyItem, server, token, uId,
                                        forceDirect = MediaItemUtils.isForceDirectMode
                                    )
                                    player.setMediaItem(newItem)
                                    player.seekTo(currentPos)
                                    player.prepare()
                                    player.play()
                                } catch (_: Exception) {}
                            }
                        }
                    }
            )

            // 进度条 (1:1 还原原版半月/竖向胶囊滑块与 2.5dp 细轨道)
            val progressFraction = if (safeDuration > 0) displayPos.toFloat() / safeDuration.toFloat() else 0f
            val density = androidx.compose.ui.platform.LocalDensity.current

            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(top = 12.dp)
                    .height(24.dp)
                    .pointerInput(safeDuration) {
                        // 按下就跟随（点哪跳哪），拖动过程中只更新预览，抬手才真正 seek
                        awaitEachGesture {
                            val down = awaitFirstDown(requireUnconsumed = false)
                            val width = size.width.toFloat()
                            if (width <= 0f) return@awaitEachGesture

                            fun msAt(x: Float): Long =
                                ((x / width).coerceIn(0f, 1f) * safeDuration).toLong()

                            val wasPlaying = player.playWhenReady
                            isDraggingSeekBar = true
                            dragProgressMs = msAt(down.position.x)
                            down.consume()

                            var pointer = down
                            while (pointer.pressed) {
                                val event = awaitPointerEvent()
                                val change = event.changes.firstOrNull { it.id == down.id } ?: break
                                if (change.positionChanged()) {
                                    dragProgressMs = msAt(change.position.x)
                                    change.consume()
                                }
                                pointer = change
                            }

                            MediaItemUtils.seekToPosition(player, dragProgressMs)
                            isDraggingSeekBar = false
                            // 拖动不该改变播放状态：原本在播就继续播
                            if (wasPlaying) player.play()
                        }
                    },
                contentAlignment = Alignment.CenterStart
            ) {
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(3.dp)
                        .clip(RoundedCornerShape(1.5.dp))
                        .background(p.ink.copy(alpha = 0.10f))
                ) {
                    Box(
                        modifier = Modifier
                            .fillMaxHeight()
                            .fillMaxWidth(progressFraction)
                            .background(p.honeyDeep)
                    )
                }

                // 18dp 蜜珠滑块：白环 + 蜜色珠 + 墨色瞳孔
                Row(
                    modifier = Modifier
                        .offset(x = with(density) { ((progressFraction * (context.resources.displayMetrics.widthPixels - 56.dp.toPx())) - 9.dp.toPx()).toDp() }),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Box(
                        modifier = Modifier
                            .size(18.dp)
                            .background(Color.White, CircleShape),
                        contentAlignment = Alignment.Center,
                    ) {
                        Box(
                            modifier = Modifier
                                .size(13.dp)
                                .background(p.honeyDeep, CircleShape),
                            contentAlignment = Alignment.Center,
                        ) {
                            Box(
                                modifier = Modifier
                                    .size(4.dp)
                                    .offset(x = 2.dp, y = 1.dp)
                                    .background(p.ink, CircleShape),
                            )
                        }
                    }
                }
            }

            // 播放时间行 (marginTop = 4dp)
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(top = 4.dp),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(
                    text = formatTime(displayPos),
                    fontSize = 12.sp,
                    color = p.secondary
                )

                // 播放模式：随机 + 循环两个纯线条图标（无底框，选中墨色、未选浅灰）
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(4.dp),
                ) {
                    val showHint: (String) -> Unit = { text ->
                        modeHintText = text
                        showModeHint = true
                        activity?.lifecycleScope?.launch {
                            delay(2000.milliseconds)
                            showModeHint = false
                        }
                    }

                    // 1. 随机播放：只在「打乱/不被打乱」之间切换，不动循环模式
                    ModeButton(
                        iconRes = R.drawable.ic_shuffle_vector,
                        active = shuffleMode,
                        contentDescription = stringResource(R.string.cd_shuffle),
                        onClick = {
                            // 与官方一致：随机=把当前队列重排一次，ExoPlayer 自身随机保持关闭
                            val nextShuffle = !PlaybackMode.shuffle
                            PlaybackMode.setShuffle(context, nextShuffle)
                            shuffleMode = nextShuffle
                            player.shuffleModeEnabled = false
                            (activity as? HomeActivity)?.updatePlaylistByMode(nextShuffle)
                            showHint(
                                context.getString(
                                    if (nextShuffle) R.string.shuffle else R.string.shuffle_off,
                                ),
                            )
                        },
                    )

                    // 2. 循环模式：顺序播放 → 列表循环 → 单曲循环 → 顺序播放（与官方一致）
                    ModeButton(
                        iconRes = when (repeatMode) {
                            Player.REPEAT_MODE_ONE -> R.drawable.ic_repeat_one_vector
                            Player.REPEAT_MODE_ALL -> R.drawable.ic_repeat_vector
                            else -> R.drawable.ic_sequential_vector
                        },
                        active = repeatMode != Player.REPEAT_MODE_OFF,
                        contentDescription = stringResource(R.string.cd_repeat_mode),
                        onClick = {
                            val nextRepeat = PlaybackMode.nextRepeatMode()
                            PlaybackMode.setRepeat(context, nextRepeat)
                            player.repeatMode = nextRepeat
                            repeatMode = nextRepeat
                            showHint(
                                context.getString(
                                    when (nextRepeat) {
                                        Player.REPEAT_MODE_ONE -> R.string.repeat_one
                                        Player.REPEAT_MODE_ALL -> R.string.repeat_all
                                        else -> R.string.repeat_off
                                    },
                                ),
                            )
                        },
                    )
                }

                Text(
                    text = formatTime(safeDuration),
                    fontSize = 12.sp,
                    color = p.secondary
                )
            }

            // 播放控制按钮行 (marginTop = 16dp, marginBottom = 8dp)
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(top = 16.dp, bottom = 8.dp),
                horizontalArrangement = Arrangement.Center,
                verticalAlignment = Alignment.CenterVertically
            ) {
                IconButton(
                    onClick = {
                        player.seekToPreviousMediaItem()
                        player.play()
                    },
                    modifier = Modifier.size(48.dp)
                ) {
                    Icon(
                        painter = painterResource(id = R.drawable.ic_skip_previous_vector),
                        contentDescription = stringResource(R.string.cd_previous),
                        tint = p.ink,
                        modifier = Modifier.size(36.dp)
                    )
                }

                Spacer(modifier = Modifier.width(28.dp))

                // 主播放键：Honey Bead 的墨色实心圆
                Box(
                    modifier = Modifier
                        .size(68.dp)
                        .clip(CircleShape)
                        .background(p.ink)
                        .clickable {
                            if (isPlaying) player.pause() else player.play()
                        },
                    contentAlignment = Alignment.Center,
                ) {
                    Icon(
                        painter = painterResource(id = if (isPlaying) R.drawable.ic_pause_vector else R.drawable.ic_play_vector),
                        contentDescription = stringResource(R.string.cd_play_pause),
                        tint = p.canvas,
                        modifier = Modifier.size(32.dp)
                    )
                }

                Spacer(modifier = Modifier.width(28.dp))

                IconButton(
                    onClick = {
                        player.seekToNextMediaItem()
                        player.play()
                    },
                    modifier = Modifier.size(48.dp)
                ) {
                    Icon(
                        painter = painterResource(id = R.drawable.ic_skip_next_vector),
                        contentDescription = stringResource(R.string.cd_next),
                        tint = p.ink,
                        modifier = Modifier.size(36.dp)
                    )
                }
            }

            // 底部 64dp 音量手势触摸区域 (1/3 屏幕宽度灵敏度手势 + VolumeDotView 动效)
            var dragStartX by remember { mutableFloatStateOf(0f) }
            var dragStartVolume by remember { mutableIntStateOf(0) }

            val audioManager = remember { context.getSystemService(Context.AUDIO_SERVICE) as? AudioManager }
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(top = 12.dp, bottom = 20.dp)
                    .height(64.dp)
            ) {
                AndroidView(
                    factory = { ctx ->
                        VolumeDotView(ctx).also { v ->
                            v.setStyle(accent = p.honeyDeep.toArgb(), base = p.ink.toArgb())
                            volumeDotViewRef = v
                        }
                    },
                    update = { v ->
                        v.setStyle(accent = p.honeyDeep.toArgb(), base = p.ink.toArgb())
                        v.setVolume(if (volumeMax > 0) volumeProgress.toFloat() / volumeMax.toFloat() else 0f)
                    },
                    modifier = Modifier
                        .fillMaxSize()
                        .pointerInput(Unit) {
                            detectHorizontalDragGestures(
                                onDragStart = { offset ->
                                    audioManager?.let { am ->
                                        volumeMax = am.getStreamMaxVolume(AudioManager.STREAM_MUSIC)
                                        volumeProgress = am.getStreamVolume(AudioManager.STREAM_MUSIC)
                                        dragStartVolume = volumeProgress
                                        dragStartX = offset.x
                                        isVolumeHintVisible = true
                                    }
                                    volumeDotViewRef?.setTouchPosition(offset.x, offset.y, true)
                                    volumeDotViewRef?.animate()?.alpha(1f)?.setDuration(200)?.start()
                                },
                                onDragEnd = {
                                    isVolumeHintVisible = false
                                    volumeDotViewRef?.setTouchPosition(0f, 0f, false)
                                    volumeDotViewRef?.animate()?.alpha(0f)?.setDuration(200)?.start()
                                },
                                onDragCancel = {
                                    isVolumeHintVisible = false
                                    volumeDotViewRef?.setTouchPosition(0f, 0f, false)
                                    volumeDotViewRef?.animate()?.alpha(0f)?.setDuration(200)?.start()
                                },
                                onHorizontalDrag = { change, _ ->
                                    audioManager?.let { am ->
                                        val max = am.getStreamMaxVolume(AudioManager.STREAM_MUSIC)
                                        val screenWidth = context.resources.displayMetrics.widthPixels.toFloat()
                                        val sensitivityWidth = (screenWidth / 3f).coerceAtLeast(100f)
                                        val deltaX = change.position.x - dragStartX
                                        val volumeDelta = (deltaX / sensitivityWidth * max).toInt()
                                        val targetVolume = (dragStartVolume + volumeDelta).coerceIn(0, max)

                                        am.setStreamVolume(AudioManager.STREAM_MUSIC, targetVolume, 0)
                                        volumeProgress = targetVolume
                                        volumeMax = max
                                    }
                                    volumeDotViewRef?.setTouchPosition(change.position.x, change.position.y, true)
                                }
                            )
                        }
                )
            }

            Spacer(modifier = Modifier.height(16.dp))
        }
    }
}

private fun formatTime(ms: Long): String {
    val sec = (ms / 1000) % 60
    val min = (ms / (1000 * 60)) % 60
    return String.format(Locale.getDefault(), "%02d:%02d", min, sec)
}

/**
 * 下滑收起播放页的手势：只接管向下的竖直拖拽，向上拖或水平操作一律放行，
 * 因此放在歌词列表两侧的空白区里不会影响歌词自己滚动。
 */
private fun Modifier.pullDownToDismiss(
    onPullDown: ((Float) -> Unit)?,
    onPullRelease: (() -> Unit)?,
    onPullCancel: (() -> Unit)?,
): Modifier {
    if (onPullDown == null) return this
    return this.pointerInput(onPullRelease, onPullCancel) {
        var pulled = false
        detectVerticalDragGestures(
            onDragStart = { pulled = false },
            onDragEnd = { if (pulled) onPullRelease?.invoke() else onPullCancel?.invoke() },
            onDragCancel = { if (pulled) onPullCancel?.invoke() },
            onVerticalDrag = { change, amount ->
                if ((amount > 0f) || pulled) {
                    pulled = true
                    onPullDown.invoke(amount)
                    change.consume()
                }
            },
        )
    }
}

// --- Android Studio 1:1 高保真动态背景与效果预览 ---

@OptIn(androidx.compose.material3.ExperimentalMaterial3Api::class)
@Composable
fun PlayerDialogPreviewContent(
    title: String = "老男孩",
    artist: String = "筷子兄弟",
    album: String = "老男孩",
    isPlaying: Boolean = true,
    isFavorite: Boolean = false,
    isTranscoding: Boolean = true,
    codec: String = "AAC",
    bitrate: Int = 256,
    currentPosMs: Long = 0L,
    totalDurationMs: Long = 299000L,
    isLyricsVisible: Boolean = false,
    sampleLyrics: List<LrcLine> = listOf(
        LrcLine(-1, "来源: 网易云音乐"),
        LrcLine(-1, "作词 : 肖央/Udo Jürgens"),
        LrcLine(0, "作曲 : Udo Jürgens"),
        LrcLine(10000, "晚饭后我对她说"),
        LrcLine(20000, "我想要出去买一包香烟"),
        LrcLine(30000, "她叫我回来时轻一点"),
        LrcLine(40000, "不要打扰孩子的睡眠"),
        LrcLine(50000, "我轻轻打开门走出去"),
        LrcLine(60000, "楼道里昏暗灯光亮起"),
    )
) {
    val context = LocalContext.current
    val p = HoneyBead.of(androidx.compose.foundation.isSystemInDarkTheme())
    var lyricsVisible by remember { mutableStateOf(isLyricsVisible) }

    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(Color.Black)
    ) {
        // 高斯模糊根据封面渲染背景
        AsyncImage(
            model = ImageRequest.Builder(context)
                .data("https://images.unsplash.com/photo-1507525428034-b723cf961d3e?q=80&w=1920")
                .allowHardware(enable = false)
                .transformations(BlurTransformation(context, 25, 4))
                .crossfade(true)
                .build(),
            contentDescription = null,
            modifier = Modifier.fillMaxSize(),
            contentScale = ContentScale.Crop
        )

        Box(
            modifier = Modifier
                .fillMaxSize()
                .background(Color(0x40000000))
        )

        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(horizontal = 24.dp, vertical = 16.dp)
        ) {
            Spacer(modifier = Modifier.height(24.dp))

            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .weight(1f),
                contentAlignment = Alignment.Center
            ) {
                if (!lyricsVisible) {
                    Box(
                        modifier = Modifier
                            .fillMaxSize()
                            .offset(y = 30.dp)
                            .clickable { lyricsVisible = true },
                        contentAlignment = Alignment.Center
                    ) {
                        Surface(
                            shape = CircleShape,
                            color = Color(0x10FFFFFF),
                            border = BorderStroke(1.dp, Color.White.copy(alpha = 0.15f)),
                            modifier = Modifier.size(310.dp)
                        ) {}

                        Box(
                            modifier = Modifier.size(300.dp),
                            contentAlignment = Alignment.Center
                        ) {
                            Image(
                                painter = painterResource(id = R.drawable.disk),
                                contentDescription = null,
                                modifier = Modifier.fillMaxSize(),
                                contentScale = ContentScale.Fit
                            )

                            Surface(
                                shape = CircleShape,
                                modifier = Modifier.size(200.dp)
                            ) {
                                HoneyAlbumPoster(seed = "Embysic", isDark = true)
                            }
                        }

                        Image(
                            painter = painterResource(id = R.drawable.styli2),
                            contentDescription = null,
                            modifier = Modifier
                                .size(width = 132.dp, height = 161.dp)
                                .offset(x = 30.dp, y = (-145).dp)
                                .graphicsLayer {
                                    rotationZ = if (isPlaying) -8f else -35f
                                    transformOrigin = TransformOrigin(25f / 132f, 25f / 161f)
                                }
                        )
                    }
                } else {
                    Box(
                        modifier = Modifier
                            .fillMaxSize()
                            .clickable(
                                interactionSource = remember { MutableInteractionSource() },
                                indication = null
                            ) {
                                lyricsVisible = false
                            },
                        contentAlignment = Alignment.Center
                    ) {
                        LazyColumn(
                            modifier = Modifier.fillMaxSize(),
                            contentPadding = PaddingValues(vertical = 40.dp),
                            horizontalAlignment = Alignment.CenterHorizontally
                        ) {
                            itemsIndexed(sampleLyrics) { idx, line ->
                                val isActive = idx == 3
                                Box(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .padding(vertical = 10.dp, horizontal = 16.dp),
                                    contentAlignment = Alignment.Center
                                ) {
                                    Text(
                                        text = line.text,
                                        fontSize = if (isActive) 18.sp else 15.sp,
                                        fontWeight = if (isActive) FontWeight.Bold else FontWeight.Normal,
                                        color = if (isActive) p.ink else p.ink.copy(alpha = 0.38f),
                                        textAlign = TextAlign.Center,
                                        modifier = Modifier
                                            .clickable { lyricsVisible = false }
                                            .padding(horizontal = 12.dp, vertical = 6.dp)
                                    )
                                }
                            }
                        }
                    }
                }
            }

            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(32.dp),
                contentAlignment = Alignment.Center
            ) {}

            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = title,
                        fontSize = 24.sp,
                        fontWeight = FontWeight.Bold,
                        color = Color.White,
                        maxLines = 1
                    )
                    Spacer(modifier = Modifier.height(4.dp))
                    Text(
                        text = "$artist - $album",
                        fontSize = 16.sp,
                        color = Color.White.copy(alpha = 0.7f),
                        maxLines = 1
                    )
                }

                Spacer(modifier = Modifier.width(16.dp))

                IconButton(
                    onClick = {},
                    modifier = Modifier.size(32.dp)
                ) {
                    Icon(
                        painter = painterResource(id = if (isFavorite) R.drawable.ic_heart else R.drawable.ic_heart_border),
                        contentDescription = stringResource(R.string.cd_favorite),
                        tint = if (isFavorite) p.accent else p.tertiary,
                        modifier = Modifier.size(32.dp)
                    )
                }
            }

            val qualityText = if (!isTranscoding) stringResource(R.string.source_playback, codec, bitrate) else stringResource(R.string.transcoding, codec, bitrate)
            Text(
                text = qualityText,
                fontSize = 11.sp,
                color = if (!isTranscoding) Color.Yellow else Color.White.copy(alpha = 0.6f),
                modifier = Modifier.padding(top = 12.dp)
            )

            // 进度条 (1:1 还原原版半月/竖向胶囊滑块与 2.5dp 细轨道)
            val previewProgressFraction = if (totalDurationMs > 0) currentPosMs.toFloat() / totalDurationMs.toFloat() else 0f
            val densityPreview = androidx.compose.ui.platform.LocalDensity.current

            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(top = 12.dp)
                    .height(18.dp),
                contentAlignment = Alignment.CenterStart
            ) {
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(2.5.dp)
                        .clip(RoundedCornerShape(1.25.dp))
                        .background(Color.White.copy(alpha = 0.25f))
                ) {
                    Box(
                        modifier = Modifier
                            .fillMaxHeight()
                            .fillMaxWidth(previewProgressFraction)
                            .background(Color.White)
                    )
                }

                // 8dp 纯白圆点滑块
                Surface(
                    shape = CircleShape,
                    color = Color.White,
                    modifier = Modifier
                        .offset(x = with(densityPreview) { (previewProgressFraction * (390.dp.toPx() - 56.dp.toPx())).toDp() })
                        .size(8.dp)
                ) {}
            }

            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(top = 4.dp),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(
                    text = formatTime(currentPosMs),
                    fontSize = 12.sp,
                    color = Color.White.copy(alpha = 0.7f)
                )

                IconButton(onClick = {}, modifier = Modifier.size(24.dp)) {
                    Icon(
                        painter = painterResource(id = R.drawable.ic_repeat_vector),
                        contentDescription = stringResource(R.string.cd_play_mode),
                        tint = Color.White.copy(alpha = 0.7f)
                    )
                }

                Text(
                    text = formatTime(totalDurationMs),
                    fontSize = 12.sp,
                    color = Color.White.copy(alpha = 0.7f)
                )
            }

            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(top = 16.dp, bottom = 8.dp),
                horizontalArrangement = Arrangement.Center,
                verticalAlignment = Alignment.CenterVertically
            ) {
                IconButton(onClick = {}, modifier = Modifier.size(48.dp)) {
                    Icon(
                        painter = painterResource(id = R.drawable.ic_skip_previous_vector),
                        contentDescription = stringResource(R.string.cd_previous),
                        tint = p.ink,
                        modifier = Modifier.size(36.dp)
                    )
                }

                Spacer(modifier = Modifier.width(32.dp))

                IconButton(onClick = {}, modifier = Modifier.size(72.dp)) {
                    Icon(
                        painter = painterResource(id = if (isPlaying) R.drawable.ic_pause_vector else R.drawable.ic_play_vector),
                        contentDescription = stringResource(R.string.cd_play_pause),
                        tint = Color.White,
                        modifier = Modifier.size(56.dp)
                    )
                }

                Spacer(modifier = Modifier.width(32.dp))

                IconButton(onClick = {}, modifier = Modifier.size(48.dp)) {
                    Icon(
                        painter = painterResource(id = R.drawable.ic_skip_next_vector),
                        contentDescription = stringResource(R.string.cd_next),
                        tint = p.ink,
                        modifier = Modifier.size(36.dp)
                    )
                }
            }

            Spacer(modifier = Modifier.height(32.dp))
        }
    }
}

@Preview(
    name = "唱片主界面 1:1 预览",
    showBackground = true,
    backgroundColor = 0xFF000000,
    widthDp = 390,
    heightDp = 844
)
@Composable
fun PlayerDialogDiscPreview() {
    PlayerDialogPreviewContent(isLyricsVisible = false)
}

@Preview(
    name = "歌词动态界面 1:1 预览",
    showBackground = true,
    backgroundColor = 0xFF000000,
    widthDp = 390,
    heightDp = 844
)
@Composable
fun PlayerDialogLyricsPreview() {
    PlayerDialogPreviewContent(isLyricsVisible = true)
}

/** 播放模式提示词 / 音量提示，唱片页和歌词页共用同一份内容。 */
@Composable
private fun PlayerHint(
    showModeHint: Boolean,
    modeHintText: String,
    isVolumeHintVisible: Boolean,
    volumeProgress: Int,
    volumeMax: Int,
    p: HoneyPalette,
) {
    if (showModeHint) {
        Text(
            text = modeHintText,
            color = p.secondary,
            fontSize = 14.sp
        )
    } else if (isVolumeHintVisible) {
        val fraction = if (volumeMax > 0) volumeProgress.toFloat() / volumeMax.toFloat() else 0f
        Row(verticalAlignment = Alignment.CenterVertically) {
            Icon(
                painter = painterResource(id = R.drawable.ic_volume),
                contentDescription = null,
                tint = p.ink.copy(alpha = 0.55f),
                modifier = Modifier.size(15.dp)
            )
            Spacer(modifier = Modifier.width(10.dp))
            LinearProgressIndicator(
                progress = { fraction },
                modifier = Modifier
                    .width(150.dp)
                    .height(3.dp)
                    .clip(RoundedCornerShape(2.dp)),
                color = p.honeyDeep,
                trackColor = p.ink.copy(alpha = 0.12f)
            )
            Spacer(modifier = Modifier.width(10.dp))
            Text(
                text = "${(fraction * 100).toInt()}%",
                color = p.secondary,
                fontSize = 12.sp
            )
        }
    }
}

/** 播放模式按钮：无底框的纯线条图标，选中用墨色、未选用最淡的灰。 */
@Composable
private fun ModeButton(
    iconRes: Int,
    active: Boolean,
    contentDescription: String,
    onClick: () -> Unit,
) {
    val p = HoneyBead.of(androidx.compose.foundation.isSystemInDarkTheme())
    val interaction = remember { MutableInteractionSource() }
    Box(
        modifier = Modifier
            .size(32.dp)
            .clickable(
                interactionSource = interaction,
                indication = null,
                onClick = onClick,
            ),
        contentAlignment = Alignment.Center,
    ) {
        Icon(
            painter = painterResource(id = iconRes),
            contentDescription = contentDescription,
            tint = if (active) p.ink else p.tertiary,
            modifier = Modifier.size(21.dp),
        )
    }
}
