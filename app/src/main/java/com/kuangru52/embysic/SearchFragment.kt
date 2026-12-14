package com.kuangru52.embysic

import android.content.Intent
import android.os.Bundle
import android.util.Log
import android.view.LayoutInflater
import android.view.View
import android.view.ViewGroup
import android.view.animation.Animation
import android.widget.FrameLayout
import android.widget.ImageView
import android.widget.ProgressBar
import android.widget.Toast
import androidx.appcompat.app.AppCompatActivity
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectVerticalDragGestures
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.Clear
import androidx.compose.material.icons.filled.MoreVert
import androidx.compose.material.icons.filled.Search
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.Text
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.TransformOrigin
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.ComposeView
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalSoftwareKeyboardController
import androidx.core.graphics.drawable.toDrawable
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.core.view.ViewCompat
import androidx.core.view.WindowInsetsCompat
import androidx.fragment.app.Fragment
import androidx.lifecycle.lifecycleScope
import androidx.compose.runtime.rememberCoroutineScope
import kotlinx.coroutines.withContext
import kotlinx.coroutines.Dispatchers
import androidx.media3.common.util.UnstableApi
import androidx.recyclerview.widget.LinearLayoutManager
import androidx.recyclerview.widget.RecyclerView
import coil.compose.AsyncImage
import coil.load
import com.kyant.backdrop.backdrops.LayerBackdrop
import com.kyant.backdrop.backdrops.layerBackdrop
import com.kyant.backdrop.backdrops.rememberLayerBackdrop
import com.kyant.backdrop.drawBackdrop
import com.kyant.backdrop.effects.blur
import com.kyant.backdrop.effects.lens
import com.kyant.backdrop.effects.vibrancy
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch

@UnstableApi
class SearchFragment : Fragment() {

    override fun onCreateAnimation(transit: Int, enter: Boolean, nextAnim: Int): Animation? {
        if ((activity as? HomeActivity)?.isSwipingBack == true) {
            return object : Animation() {}.apply { duration = 0 }
        }
        if (nextAnim != 0) {
            try {
                return android.view.animation.AnimationUtils.loadAnimation(context, nextAnim)
            } catch (_: Exception) {}
        }
        return super.onCreateAnimation(transit, enter, nextAnim)
    }

    private lateinit var ivFragmentBackground: ImageView
    private lateinit var recyclerView: RecyclerView
    private lateinit var progressBar: ProgressBar
    private lateinit var adapter: LibraryAdapter

    private var fragmentBackdrop: LayerBackdrop? = null
    private val confirmRequest = androidx.compose.runtime.mutableStateOf<ConfirmRequest?>(null)
    private var searchJob: Job? = null

    private var apiService: EmbyApiService? = null
    private var serverUrl = ""
    private var accessToken = ""
    private var userId = ""

    private val authHeader: String
        get() {
            val ctx = context ?: return ""
            return "MediaBrowser Client=\"Embysic\", Device=\"${MediaItemUtils.getDeviceName(ctx)}\", DeviceId=\"${MediaItemUtils.getDeviceId(ctx)}\", Version=\"${BuildConfig.VERSION_NAME}\", Token=\"$accessToken\""
        }

    override fun onCreateView(inflater: LayoutInflater, container: ViewGroup?, savedInstanceState: Bundle?): View {
        val composeView = ComposeView(requireContext()).apply {
            setContent {
                val context = LocalContext.current
                val homeActivity = remember(context) { context.findHomeActivity() }
                val appLanguage = homeActivity?.appLanguage ?: "system"

                // 深浅色统一跟随系统
                val isDark = isSystemInDarkTheme()

                val localizedContext = remember(appLanguage) {
                    LanguageHelper.getLocalizedContext(context, appLanguage)
                }

                CompositionLocalProvider(
                    LocalContext provides localizedContext,
                    LocalConfiguration provides localizedContext.resources.configuration,
                ) {
                    val searchBackdrop = rememberLayerBackdrop()
                    fragmentBackdrop = searchBackdrop
                    SideEffect {
                        homeActivity?.wallpaperBackdrop = searchBackdrop
                    }

                    Box(modifier = Modifier.fillMaxSize()) {
                        // 0. Honey Bead 底色光晕
                        HoneyGlowBackdrop(isDark = isDark, modifier = Modifier.fillMaxSize())

                        // 1. 全屏壁纸底层：单独挂载 layerBackdrop(searchBackdrop)，纯抓取背景图！
                        AndroidView(
                            factory = { context ->
                                ImageView(context).apply {
                                    id = R.id.ivFragmentBackground
                                    scaleType = ImageView.ScaleType.CENTER_CROP
                                    layoutParams = FrameLayout.LayoutParams(
                                        FrameLayout.LayoutParams.MATCH_PARENT,
                                        FrameLayout.LayoutParams.MATCH_PARENT,
                                    )
                                    ivFragmentBackground = this
                                    syncBackground()
                                }
                            },
                            modifier = Modifier
                                .fillMaxSize()
                                .layerBackdrop(searchBackdrop),
                        )

                        // 1.5 Honey Bead 顶部光洗
                        HoneyGlowWash(isDark = isDark, modifier = Modifier.fillMaxSize())

                        // 2. RecyclerView 列表与 ProgressBar 视图层
                        AndroidView(
                            factory = { context ->
                                val root = FrameLayout(context).apply {
                                    layoutParams = ViewGroup.LayoutParams(
                                        ViewGroup.LayoutParams.MATCH_PARENT,
                                        ViewGroup.LayoutParams.MATCH_PARENT,
                                    )
                                    setBackgroundColor(android.graphics.Color.TRANSPARENT)
                                }

                                val contentContainer = FrameLayout(context).apply {
                                    layoutParams = FrameLayout.LayoutParams(
                                        FrameLayout.LayoutParams.MATCH_PARENT,
                                        FrameLayout.LayoutParams.MATCH_PARENT,
                                    )
                                }

                                ViewCompat.setOnApplyWindowInsetsListener(contentContainer) { v, insets ->
                                    val systemBars = insets.getInsets(WindowInsetsCompat.Type.systemBars())
                                    v.setPadding(0, systemBars.top, 0, 0)
                                    insets
                                }

                                recyclerView = RecyclerView(context).apply {
                                    layoutParams = FrameLayout.LayoutParams(
                                        FrameLayout.LayoutParams.MATCH_PARENT,
                                        FrameLayout.LayoutParams.MATCH_PARENT,
                                    ).apply {
                                        topMargin = (125 * context.resources.displayMetrics.density).toInt()
                                    }
                                    layoutManager = LinearLayoutManager(context)
                                    setPadding(0, 0, 0, (180 * context.resources.displayMetrics.density).toInt())
                                    clipToPadding = false
                                }

                                progressBar = ProgressBar(context).apply {
                                    val size = (48 * context.resources.displayMetrics.density).toInt()
                                    layoutParams = FrameLayout.LayoutParams(size, size).apply {
                                        gravity = android.view.Gravity.CENTER
                                    }
                                    visibility = View.GONE
                                }

                                contentContainer.addView(recyclerView)
                                contentContainer.addView(progressBar)
                                root.addView(contentContainer)

                                setupRecyclerView()
                                loadPrefs()
                                initApiService()

                                root
                            },
                            modifier = Modifier.fillMaxSize(),
                        )

                        // 3. 顶层纯 Compose：返回 + 标题 + 搜索框（挂载状态栏 padding）
                        val queryState = remember { mutableStateOf("") }
                        val focusTick = remember { mutableStateOf(0) }

                        // 入场动效：从右上角那颗搜索图标的位置放大淡入，看起来像从图标里展开
                        var entered by remember { mutableStateOf(false) }
                        LaunchedEffect(Unit) { entered = true }
                        val enterScale by androidx.compose.animation.core.animateFloatAsState(
                            targetValue = if (entered) 1f else 0.90f,
                            animationSpec = androidx.compose.animation.core.spring(
                                dampingRatio = 0.78f,
                                stiffness = 420f,
                            ),
                            label = "searchEnterScale",
                        )
                        val enterAlpha by androidx.compose.animation.core.animateFloatAsState(
                            targetValue = if (entered) 1f else 0f,
                            animationSpec = androidx.compose.animation.core.tween(190),
                            label = "searchEnterAlpha",
                        )

                        Column(
                            modifier = Modifier
                                .fillMaxWidth()
                                .statusBarsPadding()
                                .graphicsLayer {
                                    scaleX = enterScale
                                    scaleY = enterScale
                                    alpha = enterAlpha
                                    // 缩放锚点放在原来墨环的位置（右上角）
                                    transformOrigin = TransformOrigin(0.90f, 0.04f)
                                },
                        ) {
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(start = 8.dp, end = HoneyBead.margin, top = 10.dp, bottom = 8.dp),
                                verticalAlignment = Alignment.CenterVertically,
                            ) {
                                IconButton(
                                    onClick = { parentFragmentManager.popBackStack() },
                                    modifier = Modifier.size(44.dp),
                                ) {
                                    Icon(
                                        imageVector = Icons.AutoMirrored.Filled.ArrowBack,
                                        contentDescription = "返回",
                                        tint = HoneyBead.of(isDark).ink,
                                        modifier = Modifier.size(24.dp),
                                    )
                                }
                                Text(
                                    text = "搜索",
                                    style = HoneyBead.display,
                                    color = HoneyBead.of(isDark).ink,
                                    maxLines = 1,
                                    modifier = Modifier.weight(1f),
                                )
                                // 原墨环的位置换成「刷新媒体库」胶囊，等效于连点 5 次底栏「曲库」
                                ScanLibraryCapsule(
                                    isDark = isDark,
                                    backdrop = searchBackdrop,
                                ) { scanLibrary() }
                            }

                            XiaomiSearchBar(
                                backdrop = searchBackdrop,
                                isDark = isDark,
                                focusTick = focusTick.value,
                                onDonateClick = {
                                    startActivity(
                                        Intent(requireActivity(), DonationActivity::class.java),
                                    )
                                },
                            ) { query ->
                                queryState.value = query
                                performSearch(query)
                            }

                            if (queryState.value.isBlank()) {
                                SearchSuggestions(
                                    isDark = isDark,
                                    backdrop = searchBackdrop,
                                    modifier = Modifier.weight(1f),
                                    onKeywordClick = { keyword ->
                                        queryState.value = keyword
                                        performSearch(keyword)
                                    },
                                    onSongClick = { song -> playSongInline(song) },
                                    onContainerClick = { item -> handleItemClick(item) },
                                )
                            } else {
                                Spacer(Modifier.height(12.dp))
                            }
                        }
                    }

                    GlassConfirmDialog(
                        request = confirmRequest.value,
                        isDark = isDark,
                        backdrop = searchBackdrop,
                        onDismiss = { confirmRequest.value = null },
                    )
                }
            }
        }
        return composeView
    }

    @Composable
    fun XiaomiSearchBar(
        backdrop: LayerBackdrop? = null,
        isDark: Boolean = true,
        focusTick: Int = 0,
        onDonateClick: (() -> Unit)? = null,
        onSearch: (String) -> Unit,
    ) {
        var text by remember { mutableStateOf("") }
        val focusRequester = remember { FocusRequester() }
        val keyboardController = LocalSoftwareKeyboardController.current

        val context = LocalContext.current
        val homeActivity = remember(context) { context.findHomeActivity() }

        val p = HoneyBead.of(isDark)

        LaunchedEffect(Unit) {
            focusRequester.requestFocus()
            keyboardController?.show()
        }

        // 点页头墨环 = 再次把焦点交还给搜索框
        LaunchedEffect(focusTick) {
            if (focusTick > 0) {
                focusRequester.requestFocus()
                keyboardController?.show()
            }
        }

        val isDevMode = homeActivity?.isDevMode ?: false

        // 搜索框圆角放大：50dp 高做 24dp 圆角，接近胶囊但两边仍留一点直边
        val searchShape = RoundedCornerShape(24.dp)

        Box(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = HoneyBead.margin)
                .height(50.dp)
                // 液态玻璃搜索框：实时取样底下的壁纸层
                .liquidGlassSurface(
                    backdrop = backdrop,
                    isDark = isDark,
                    accent = p.accent,
                    corner = 24.dp,
                    shadowRadius = 16.dp,
                )
                .then(
                    if (isDevMode) {
                        Modifier.pointerInput(Unit) {
                            detectVerticalDragGestures { _, dragAmount ->
                                if (dragAmount > 12f) {
                                    homeActivity.let {
                                        it.tuningTarget = "search"
                                        it.showGlassTuningDialog = true
                                        it.updateTuningOverlay()
                                    }
                                }
                            }
                        }
                    } else {
                        Modifier
                    },
                ),
        ) {
            Row(
                modifier = Modifier
                    .fillMaxSize()
                    .padding(horizontal = 14.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Icon(
                    imageVector = Icons.Default.Search,
                    contentDescription = null,
                    tint = p.ink,
                    modifier = Modifier.size(20.dp),
                )
                Spacer(modifier = Modifier.width(10.dp))

                BasicTextField(
                    value = text,
                    onValueChange = {
                        text = it
                        onSearch(it)
                    },
                    modifier = Modifier
                        .weight(1f)
                        .focusRequester(focusRequester),
                    singleLine = true,
                    textStyle = TextStyle(
                        color = p.ink,
                        fontSize = 16.sp,
                        fontWeight = FontWeight.Medium,
                    ),
                    cursorBrush = SolidColor(p.honeyDeep),
                    decorationBox = { innerTextField ->
                        Box(contentAlignment = Alignment.CenterStart) {
                            if (text.isEmpty()) {
                                Text(
                                    text = stringResource(R.string.search_hint),
                                    style = TextStyle(
                                        color = p.tertiary,
                                        fontSize = 16.sp,
                                    ),
                                )
                            }
                            innerTextField()
                        }
                    },
                )

                if (text.isNotEmpty()) {
                    IconButton(
                        onClick = {
                            text = ""
                            onSearch("")
                        },
                        modifier = Modifier.size(32.dp),
                    ) {
                        Icon(
                            imageVector = Icons.Default.Clear,
                            contentDescription = stringResource(R.string.clear),
                            tint = p.secondary,
                            modifier = Modifier.size(18.dp),
                        )
                    }
                }

                // 搜索框右边的三点（⋮）：直接进捐赠页
                Box(
                    modifier = Modifier
                        .size(32.dp)
                        .clip(CircleShape)
                        .clickable { onDonateClick?.invoke() },
                    contentAlignment = Alignment.Center,
                ) {
                    HoneyDots(isDark = isDark)
                }
            }
        }
    }

/**
 * 搜索页空态：三块内容，全部有实际用处，不再堆推荐词。
 *
 * 1. 搜索记录：有历史就铺 chips，不再挂「最近搜索」标题；
 * 2. 改变强调色：墨环珠子、播放波形、收藏指示用的那颗色，可整体换掉；
 * 3. 最新音乐：直接取 Emby 服务器上刚入库的几首，点一下就在后台播，不用先跳专辑。
 */
@Composable
private fun SearchSuggestions(
    isDark: Boolean,
    backdrop: LayerBackdrop? = null,
    modifier: Modifier = Modifier,
    onKeywordClick: (String) -> Unit,
    onSongClick: (EmbyItem) -> Unit,
    onContainerClick: (EmbyItem) -> Unit = {},
) {
    val p = HoneyBead.of(isDark)
    val ctx = LocalContext.current
    var recent by remember { mutableStateOf(loadRecentSearches(ctx)) }

    // 0 = 最新音乐，1 = 经常播放
    var tab by remember { mutableIntStateOf(0) }
    var latest by remember { mutableStateOf<List<EmbyItem>>(emptyList()) }
    var frequent by remember { mutableStateOf<List<EmbyItem>>(emptyList()) }
    var loadingLatest by remember { mutableStateOf(true) }
    var loadingFrequent by remember { mutableStateOf(true) }
    // 最新取不到时整块退化成随机推荐，标签也跟着换
    var isRandomFallback by remember { mutableStateOf(false) }

    LaunchedEffect(Unit) {
        val service = apiService ?: return@LaunchedEffect
        if (userId.isEmpty()) return@LaunchedEffect

        // 音乐库 id：和曲库页一样从 Views 里挑 CollectionType = music 的那个
        var musicLibraryId: String? = null
        runCatching {
            val views = service.getUserViews(userId, authHeader)
            musicLibraryId = views.Items
                .firstOrNull { it.CollectionType.equals("music", ignoreCase = true) }
                ?.Id
        }

        // 最新音乐：完全按 Emby 网页端的 /Items/Latest 来，服务器给什么就摆什么
        // （这台服务器是「歌曲 + 专辑/文件夹」混排），不再自己按 Audio 过滤。
        runCatching {
            latest = service.getLatestItems(
                userId = userId,
                includeItemTypes = "Audio,MusicAlbum,Folder,MusicArtist",
                limit = 40,
                parentId = musicLibraryId,
                auth = authHeader,
            )
                .filter { !looksBrokenName(it.Name) }
                .distinctBy { "${it.Type}|${it.Name}|${it.Album}" }
        }
        if (latest.isEmpty()) {
            // 兜底：服务器没返回任何东西就整块换成随机推荐
            isRandomFallback = true
            runCatching {
                val fallback = service.getItems(
                    userId = userId,
                    includeItemTypes = "Audio",
                    recursive = true,
                    limit = 14,
                    sortBy = "Random",
                    auth = authHeader,
                )
                latest = fallback.Items
                    .filter { it.Type == "Audio" && !looksBrokenName(it.Name) }
                    .distinctBy { "${it.Name}|${it.Album}" }
            }
        }
        loadingLatest = false

        // 经常播放：只听过的歌，按播放次数倒序（与网页端「经常播放」同一份数据）
        if (musicLibraryId != null) {
            runCatching {
                val res = service.getItems(
                    userId = userId,
                    includeItemTypes = "Audio",
                    recursive = true,
                    limit = 8,
                    sortBy = "PlayCount",
                    sortOrder = "Descending",
                    parentId = musicLibraryId,
                    filters = "IsPlayed",
                    auth = authHeader,
                )
                frequent = res.Items.filter { it.Type == "Audio" && !looksBrokenName(it.Name) }
            }
        }
        loadingFrequent = false
    }

    Column(
        modifier = modifier
            .fillMaxWidth()
            .verticalScroll(rememberScrollState())
            .padding(top = 4.dp, bottom = 170.dp),
    ) {
        if (recent.isNotEmpty()) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .horizontalScroll(rememberScrollState())
                    .padding(horizontal = HoneyBead.margin, vertical = 14.dp),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                recent.take(8).forEach { keyword ->
                    SearchKeywordChip(text = keyword, isDark = isDark, backdrop = backdrop) { onKeywordClick(keyword) }
                }
            }
        }

        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(start = HoneyBead.margin, end = HoneyBead.margin - 8.dp, top = 10.dp, bottom = 6.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Text(
                text = stringResource(R.string.search_change_accent),
                style = HoneyBead.section,
                color = p.ink,
                maxLines = 1,
                modifier = Modifier.weight(1f),
            )
            Text(
                text = HoneyAccentStore.options.firstOrNull { it.id == HoneyAccentStore.selectedId }?.label ?: "",
                style = HoneyBead.meta,
                color = p.tertiary,
                maxLines = 1,
            )
        }
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = HoneyBead.margin - 8.dp),
            verticalArrangement = Arrangement.spacedBy(2.dp),
        ) {
            HoneyAccentStore.options.chunked(6).forEach { rowOptions ->
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    rowOptions.forEach { option ->
                        AccentDot(option = option, isDark = isDark) {
                            HoneyAccentStore.select(ctx.applicationContext, option.id)
                        }
                    }
                }
            }
        }

        // 两个标签：最新音乐（服务器最新混排） / 经常播放（播放次数倒序）
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(start = HoneyBead.margin, end = HoneyBead.margin, top = 22.dp, bottom = 4.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(16.dp),
        ) {
            DiscoverTab(
                text = stringResource(
                    if (isRandomFallback) R.string.search_random_picks else R.string.search_latest_music,
                ),
                isDark = isDark,
                selected = tab == 0,
            ) { tab = 0 }
            DiscoverTab(
                text = "经常播放",
                isDark = isDark,
                selected = tab == 1,
            ) { tab = 1 }
        }

        val list = if (tab == 0) latest else frequent
        val loadingNow = if (tab == 0) loadingLatest else loadingFrequent
        if (list.isEmpty() && loadingNow) {
            Text(
                text = if (tab == 0) "正在取服务器上的最新音乐…" else "正在取服务器上的播放记录…",
                style = HoneyBead.meta,
                color = p.secondary,
                modifier = Modifier.padding(horizontal = HoneyBead.margin, vertical = 12.dp),
            )
        } else if (list.isEmpty()) {
            Text(
                text = if (tab == 0) "服务器上暂时没有可显示的内容" else "还没有播放记录",
                style = HoneyBead.meta,
                color = p.secondary,
                modifier = Modifier.padding(horizontal = HoneyBead.margin, vertical = 12.dp),
            )
        } else {
            list.take(8).forEach { item ->
                val isSong = item.Type == "Audio" || (!item.IsFolder && item.Type != "MusicAlbum")
                DiscoverRow(
                    item = item,
                    isDark = isDark,
                    serverUrl = serverUrl,
                    accessToken = accessToken,
                    trailingPlay = isSong,
                ) {
                    if (isSong) onSongClick(item) else onContainerClick(item)
                }
            }
        }

        if (recent.isEmpty() && latest.isEmpty() && frequent.isEmpty()) {
            Text(
                text = "输入歌名、歌手或专辑，或者先在「曲库」里逛逛。",
                style = HoneyBead.meta,
                color = p.secondary,
                modifier = Modifier.padding(horizontal = HoneyBead.margin, vertical = 24.dp),
            )
        }
    }
}

/** 主题色色点：里面就是整页渐变的小样，选中那颗外面套一圈墨色细环。 */
@Composable
private fun AccentDot(option: HoneyAccentOption, isDark: Boolean, onClick: () -> Unit) {
    val p = HoneyBead.of(isDark)
    val selected = option.id == HoneyAccentStore.selectedId
    val preview = HoneyAccentStore.themeFor(option.id, isDark)
    Box(
        modifier = Modifier
            .size(42.dp)
            .clip(CircleShape)
            .clickable(onClick = onClick),
        contentAlignment = Alignment.Center,
    ) {
        Box(
            modifier = Modifier
                .size(if (selected) 32.dp else 30.dp)
                .clip(CircleShape)
                .background(
                    Brush.verticalGradient(
                        listOf(preview.honeyDeep, preview.honey, preview.honeySoft),
                    ),
                )
                .then(
                    if (selected) Modifier.border(2.dp, p.ink, CircleShape) else Modifier,
                ),
        )
    }
}

/** 标签：最新音乐 / 经常播放，选中是墨色，未选中降到三级灰。 */
@Composable
private fun DiscoverTab(text: String, isDark: Boolean, selected: Boolean, onClick: () -> Unit) {
    val p = HoneyBead.of(isDark)
    Text(
        text = text,
        style = HoneyBead.section,
        color = if (selected) p.ink else p.tertiary,
        modifier = Modifier
            .clip(RoundedCornerShape(8.dp))
            .clickable(onClick = onClick)
            .padding(vertical = 2.dp),
    )
}

/**
 * 服务器条目行：歌曲、专辑、文件夹共用一套。
 * 歌曲点一下后台起播，专辑/文件夹点一下进到它里面。
 */
@Composable
private fun DiscoverRow(
    item: EmbyItem,
    isDark: Boolean,
    serverUrl: String,
    accessToken: String,
    trailingPlay: Boolean,
    onClick: () -> Unit,
) {
    val p = HoneyBead.of(isDark)
    val cover = remember(item.Id, serverUrl) { item.primaryImageUrl(serverUrl, accessToken, 300) }
    val meta = if (trailingPlay) {
        listOfNotNull(
            item.AlbumArtist?.takeIf { it.isNotBlank() } ?: item.Artists?.firstOrNull()?.takeIf { it.isNotBlank() },
            item.Album?.takeIf { it.isNotBlank() },
        ).joinToString(" · ").ifBlank { "未知专辑" }
    } else {
        val count = item.RecursiveItemCount ?: item.ChildCount ?: 0
        val kind = when (item.Type) {
            "MusicAlbum" -> "专辑"
            "MusicArtist" -> "艺人"
            else -> "文件夹"
        }
        if ((item.Type != "MusicArtist") && (count > 0)) "$kind · $count 首" else kind
    }

    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clip(HoneyBead.buttonShape)
            .clickable(onClick = onClick)
            .padding(horizontal = HoneyBead.margin, vertical = 7.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Box(
            modifier = Modifier
                .size(46.dp)
                .clip(HoneyBead.stripeTileShape)
                .background(p.artNavy),
        ) {
            HoneyAlbumPoster(seed = item.Name, isDark = isDark)
            if (cover != null) {
                AsyncImage(
                    model = cover,
                    contentDescription = null,
                    modifier = Modifier.fillMaxSize(),
                    contentScale = ContentScale.Crop,
                )
            }
        }
        Spacer(Modifier.width(12.dp))
        Column(modifier = Modifier.weight(1f)) {
            Text(
                text = item.Name,
                style = HoneyBead.rowTitle,
                color = p.ink,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
            Text(
                text = meta,
                style = HoneyBead.meta,
                color = p.secondary,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
        }
        Spacer(Modifier.width(10.dp))
        if (trailingPlay) {
            Box(
                modifier = Modifier
                    .size(32.dp)
                    .clip(CircleShape)
                    .background(p.honeySoft)
                    .clickable(onClick = onClick),
                contentAlignment = Alignment.Center,
            ) {
                Canvas(Modifier.size(11.dp)) {
                    val glyph = Path().apply {
                        moveTo(0f, 0f)
                        lineTo(size.width, size.height / 2f)
                        lineTo(0f, size.height)
                        close()
                    }
                    drawPath(glyph, p.accent)
                }
            }
        } else {
            Text(
                text = "›",
                style = HoneyBead.rowTitle,
                color = p.tertiary,
            )
        }
    }
}

@Composable
private fun ScanLibraryCapsule(
    isDark: Boolean,
    backdrop: LayerBackdrop? = null,
    onScan: suspend () -> Unit,
) {
    val p = HoneyBead.of(isDark)
    val scope = rememberCoroutineScope()
    var busy by remember { mutableStateOf(false) }
    Text(
        text = if (busy) "扫描中…" else "刷新媒体库",
        style = HoneyBead.meta.copy(fontSize = 13.sp),
        color = p.ink.copy(alpha = if (busy) 0.55f else 1f),
        maxLines = 1,
        modifier = Modifier
            // 胶囊形液态玻璃按钮，等效于连点 5 次底栏「曲库」
            .liquidGlassSurface(
                backdrop = backdrop,
                isDark = isDark,
                accent = p.accent,
                corner = 17.dp,
                shadowRadius = 8.dp,
            )
            .clip(RoundedCornerShape(17.dp))
            .clickable(enabled = !busy) {
                busy = true
                scope.launch {
                    try {
                        onScan()
                    } finally {
                        busy = false
                    }
                }
            }
            .padding(horizontal = 13.dp, vertical = 8.dp),
    )
}

@Composable
private fun SearchKeywordChip(
    text: String,
    isDark: Boolean,
    backdrop: LayerBackdrop? = null,
    onClick: () -> Unit,
) {
    val p = HoneyBead.of(isDark)
    Text(
        text = text,
        style = HoneyBead.meta.copy(fontSize = 13.sp),
        color = p.ink,
        maxLines = 1,
        modifier = Modifier
            // 搜索记录 chip 同样是液态玻璃
            .liquidGlassSurface(
                backdrop = backdrop,
                isDark = isDark,
                accent = p.accent,
                corner = 12.dp,
                shadowRadius = 8.dp,
            )
            .clickable(onClick = onClick)
            .padding(horizontal = 12.dp, vertical = 8.dp),
    )
}

/** 服务端有条目名称是乱码（问号串或 Latin-1 残字），别把这种东西摆到推荐位上。 */
private fun looksBrokenName(name: String): Boolean {
    val s = name.trim()
    if (s.isEmpty()) return true
    if (s.contains('?')) return true
    return s.any { it.code in 0xC0..0xFF }
}

private fun loadRecentSearches(ctx: android.content.Context): List<String> {
    val raw = ctx.getSharedPreferences("embysic_prefs", AppCompatActivity.MODE_PRIVATE)
        .getString("recent_searches", "") ?: ""
    return raw.split('\n').map { it.trim() }.filter { it.isNotEmpty() }
}

private fun recordRecentSearch(ctx: android.content.Context, query: String) {
    val q = query.trim()
    if (q.isEmpty()) return
    val prefs = ctx.getSharedPreferences("embysic_prefs", AppCompatActivity.MODE_PRIVATE)
    val list = loadRecentSearches(ctx).toMutableList()
    list.remove(q)
    list.add(0, q)
    prefs.edit().putString("recent_searches", list.take(8).joinToString("\n")).apply()
}

private fun setupRecyclerView() {
        adapter = LibraryAdapter(
            onItemClick = { item -> handleItemClick(item) },
            onItemDelete = { item -> confirmDelete(item) },
            backdropProvider = { fragmentBackdrop },
        )
        recyclerView.adapter = adapter
    }

    private fun handleItemClick(item: EmbyItem) {
        // 专辑：直接进这张专辑的专辑页，不要退回到音乐库层级
        if (item.Type == "MusicAlbum") {
            val fragment = LibraryFragment().apply {
                arguments = Bundle().apply {
                    putString("album_id", item.Id)
                    putString("album_name", item.Name)
                }
            }
            (activity as? HomeActivity)?.replaceFragment(fragment, "album_${item.Id}")
            return
        }
        if (item.IsFolder) {
            (activity as? HomeActivity)?.replaceFragment(
                LibraryFragment.newInstance(item.Id, item.Name),
                "Library_${item.Id}",
            )
        } else {
            playMusic(item)
        }
    }

    internal fun syncBackground() {
        if (!isAdded || !::ivFragmentBackground.isInitialized) return

        val homeActivity = activity as? HomeActivity
        if (WallpaperManager.getMode(requireContext()) == "none") {
            // Honey Bead：露出底层 HoneyGlowBackdrop
            ivFragmentBackground.visibility = View.GONE
            if (android.os.Build.VERSION.SDK_INT >= android.os.Build.VERSION_CODES.S) {
                ivFragmentBackground.setRenderEffect(null)
            }
            return
        }

        val isTabletLandscape = ((resources.configuration.screenLayout and android.content.res.Configuration.SCREENLAYOUT_SIZE_MASK) >= android.content.res.Configuration.SCREENLAYOUT_SIZE_LARGE)
                && (resources.configuration.orientation == android.content.res.Configuration.ORIENTATION_LANDSCAPE)

        if (isTabletLandscape) {
            ivFragmentBackground.visibility = View.GONE
            return
        }

        val activityBg = homeActivity?.findViewById<ImageView>(R.id.ivBlurBackground)
        if ((activityBg != null) && (activityBg.drawable != null)) {
            ivFragmentBackground.setImageDrawable(activityBg.drawable.constantState?.newDrawable() ?: activityBg.drawable)
            ivFragmentBackground.alpha = 1.0f
            ivFragmentBackground.visibility = View.VISIBLE
            homeActivity.applyWallpaperBlur(ivFragmentBackground)
        } else {
            lifecycleScope.launch {
                val ctx = context ?: return@launch
                val source = WallpaperManager.getActiveWallpaperSource(ctx)
                ivFragmentBackground.load(source) {
                    crossfade(enable = false)
                    allowHardware(enable = false)
                }
                ivFragmentBackground.alpha = 1.0f
                ivFragmentBackground.visibility = View.VISIBLE
                homeActivity?.applyWallpaperBlur(ivFragmentBackground)
            }
        }
    }

    private fun confirmDelete(item: EmbyItem) {
        confirmRequest.value = ConfirmRequest(
            title = getString(R.string.confirm_delete),
            message = getString(R.string.delete_msg, item.Name),
        ) { deleteItem(item) }
    }

    /** 和连点 5 次底栏「曲库」完全一致：让 Emby 服务器重扫曲库。 */
    private suspend fun scanLibrary() {
        val ctx = context ?: return
        Toast.makeText(ctx, "正在扫描曲库...", Toast.LENGTH_SHORT).show()
        try {
            val service = apiService
            if (service == null) {
                Toast.makeText(ctx, "扫描失败: 未连接服务器", Toast.LENGTH_SHORT).show()
                return
            }
            service.refreshLibrary(authHeader)
            withContext(Dispatchers.Main) {
                Toast.makeText(ctx, "扫描完成", Toast.LENGTH_SHORT).show()
            }
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            Log.e("SearchFragment", "Error scanning library", e)
            withContext(Dispatchers.Main) {
                Toast.makeText(ctx, "扫描失败: ${e.message}", Toast.LENGTH_SHORT).show()
            }
        }
    }

    private fun deleteItem(item: EmbyItem) {
        val service = apiService ?: return
        lifecycleScope.launch {
            try {
                service.deleteItem(item.Id, authHeader)
                Toast.makeText(context, getString(R.string.deleted_success, item.Name), Toast.LENGTH_SHORT).show()
            } catch (e: Exception) {
                Log.e("SearchFragment", "Error deleting item", e)
                Toast.makeText(context, getString(R.string.delete_failed, e.message ?: ""), Toast.LENGTH_SHORT).show()
            }
        }
    }

    private fun performSearch(query: String) {
        searchJob?.cancel()

        if (query.isBlank()) {
            searchJob = null
            if (::adapter.isInitialized) adapter.submitList(emptyList())
            if (::progressBar.isInitialized) progressBar.visibility = View.GONE
            return
        }

        if (userId.isEmpty() || accessToken.isEmpty()) return

        // Debounce rapid keystrokes and cancel the previous Retrofit request.
        searchJob = lifecycleScope.launch {
            delay(300)
            val thisJob = coroutineContext[Job]
            progressBar.visibility = View.VISIBLE
            context?.let { recordRecentSearch(it, query) }
            try {
                val response = apiService?.getItems(
                    userId = userId,
                    searchTerm = query.trim(),
                    includeItemTypes = "Audio",
                    recursive = true,
                    limit = 50,
                    auth = authHeader,
                )
                val items = response?.Items ?: emptyList()
                val ctx = context ?: return@launch
                adapter.submitList(items, ctx)
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                Log.e("SearchFragment", "Search error", e)
                Toast.makeText(context, getString(R.string.load_failed, e.message ?: ""), Toast.LENGTH_SHORT).show()
            } finally {
                // A cancelled older request must not hide the newer request's spinner.
                if (searchJob === thisJob && ::progressBar.isInitialized) {
                    progressBar.visibility = View.GONE
                }
            }
        }
    }

    /** 随机推荐里点一首：后台直接开播，不打断当前页面，底部迷你播放器会跟着走。 */
    private fun playSongInline(item: EmbyItem) {
        val controller = (activity as? HomeActivity)?.mediaController ?: return

        val mediaItem = MediaItemUtils.buildMediaItem(requireContext(), item, serverUrl, accessToken, userId)
        controller.setMediaItem(mediaItem)
        controller.prepare()
        controller.play()

        (activity as? HomeActivity)?.updatePlaylistByMode(controller.shuffleModeEnabled)
    }

    private fun playMusic(item: EmbyItem) {
        val controller = (activity as? HomeActivity)?.mediaController ?: return

        val mediaItem = MediaItemUtils.buildMediaItem(requireContext(), item, serverUrl, accessToken, userId)
        controller.setMediaItem(mediaItem)
        
        controller.prepare()
        controller.play()
        
        (activity as? HomeActivity)?.updatePlaylistByMode(controller.shuffleModeEnabled)
        (activity as? HomeActivity)?.showPlayer()
    }

    private fun loadPrefs() {
        val ctx = context ?: return
        ctx.getSharedPreferences("embysic_prefs", AppCompatActivity.MODE_PRIVATE).apply {
            serverUrl = getString("server_url", "") ?: ""
            accessToken = getString("access_token", "") ?: ""
            userId = getString("user_id", "") ?: ""
        }
    }

    private fun initApiService() {
        val ctx = context ?: return
        apiService = RetrofitClient.getEmbyApiService(ctx)
    }

    override fun onResume() {
        super.onResume()
        syncBackground()
    }
}
