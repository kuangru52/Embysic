@file:Suppress("UnstableApiUsage", "OPT_IN_IS_NOT_ENABLED")

package com.kuangru52.embysic

import android.content.Intent
import android.content.pm.ActivityInfo
import android.content.res.Configuration
import android.os.Build
import android.os.Bundle
import android.util.Log
import android.view.View
import androidx.compose.ui.platform.ComposeView
import android.widget.FrameLayout
import android.widget.Toast
import androidx.activity.OnBackPressedCallback
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.annotation.OptIn
import androidx.appcompat.app.AppCompatActivity
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color as ComposeColor
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalInspectionMode
import androidx.compose.ui.unit.dp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.core.content.edit
import androidx.core.net.toUri
import androidx.core.view.WindowCompat
import androidx.fragment.app.Fragment
import androidx.lifecycle.lifecycleScope
import androidx.media3.common.MediaItem
import androidx.media3.common.Player
import androidx.media3.common.util.UnstableApi
import androidx.media3.session.MediaController
import androidx.media3.session.SessionToken
import coil.load
import com.google.common.util.concurrent.ListenableFuture
import com.google.common.util.concurrent.MoreExecutors
import com.kyant.backdrop.backdrops.LayerBackdrop
import com.kyant.backdrop.backdrops.layerBackdrop
import com.kyant.backdrop.backdrops.rememberLayerBackdrop
import androidx.core.graphics.drawable.toDrawable
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

@UnstableApi
class HomeActivity : AppCompatActivity() {
    private var controllerFuture: ListenableFuture<MediaController>? = null
    var mediaController: MediaController? by mutableStateOf(null)
        private set

    private var selectedTab by mutableStateOf("Recent")
    private var lastBackTime: Long = 0
    private var apiService: EmbyApiService? = null

    private var isPlayerShown = false

    var tuningTarget by mutableStateOf("dock")
    var homeBackdrop: LayerBackdrop? by mutableStateOf(null)

    // 播放页 ⇄ 迷你播放条 的容器变换：1 = 迷你条完全露出，0 = 播放页完全展开
    var playerTransition by mutableFloatStateOf(1f)
    // 迷你播放条在窗口里的真实位置，播放页收起时往这里缩
    var miniPlayerBounds by mutableStateOf<androidx.compose.ui.geometry.Rect?>(null)
    var themeMode by mutableStateOf("system")
    var appLanguage by mutableStateOf("system")
    var isDevMode by mutableStateOf(value = false)

    // 底栏专属 3D 玻璃参数
    var glassCornerRadius by mutableFloatStateOf(38f)
    var glassBlurRadius by mutableFloatStateOf(18f)
    var glassRefractionAmount by mutableFloatStateOf(-60f)
    var glassRefractionHeight by mutableFloatStateOf(12f)
    var glassBleedAmount by mutableFloatStateOf(10f)
    var glassBleedOpacity by mutableFloatStateOf(0.3f)
    var glassChromaMultiplier by mutableFloatStateOf(1.5f)
    var glassContrast by mutableFloatStateOf(0.15f)
    var glassWhitePoint by mutableFloatStateOf(0.20f)

    // 搜索框专属参数
    var searchCornerRadius by mutableFloatStateOf(26f)
    var searchBlurRadius by mutableFloatStateOf(18f)
    var searchRefractionAmount by mutableFloatStateOf(-60f)
    var searchRefractionHeight by mutableFloatStateOf(12f)
    var searchBleedAmount by mutableFloatStateOf(10f)
    var searchBleedOpacity by mutableFloatStateOf(0.3f)
    var searchChromaMultiplier by mutableFloatStateOf(1.5f)
    var searchContrast by mutableFloatStateOf(0.15f)
    var searchWhitePoint by mutableFloatStateOf(0.20f)

    var showGlassTuningDialog by mutableStateOf(value = false)

    // 检测到新版本时挂在这里，交给 Compose 层的液态玻璃弹窗渲染
    var pendingUpdate by mutableStateOf<GithubRelease?>(null)

    val authHeader: String
        get() {
            val prefs = getSharedPreferences("embysic_prefs", MODE_PRIVATE)
            val accessToken = prefs.getString("access_token", "") ?: ""
            return "MediaBrowser Client=\"Embysic\", Device=\"${MediaItemUtils.getDeviceName(this)}\", DeviceId=\"${MediaItemUtils.getDeviceId(this)}\", Version=\"${BuildConfig.VERSION_NAME}\", Token=\"$accessToken\""
        }

    private var isTablet: Boolean = false

    /** 重建后只处理一次 Fragment 恢复，避免容器反复重建时把页面拆了又装。 */
    private var fragmentRestoreHandled = false
    private var tabletPlayerHandler: TabletPlayerHandler? = null
    var isSwipingBack: Boolean = false

    fun isDarkForce(): Boolean = isAppDark()

    private val recentFragment by lazy { RecentFragment() }
    private val favoriteFragment by lazy { FavoriteFragment() }
    private val libraryFragment by lazy { LibraryFragment() }
    private val searchFragment by lazy { SearchFragment() }

    fun switchTab(tabTag: String) {
        selectedTab = tabTag
        
        val container = findViewById<FrameLayout>(R.id.fragment_container) ?: return
        if (supportFragmentManager.backStackEntryCount > 0) {
            supportFragmentManager.popBackStackImmediate(null, androidx.fragment.app.FragmentManager.POP_BACK_STACK_INCLUSIVE)
        }

        val targetFragment = when (tabTag) {
            "Recent" -> recentFragment
            "Favorite" -> favoriteFragment
            "Library" -> libraryFragment
            "Search" -> searchFragment
            else -> recentFragment
        }

        val transaction = supportFragmentManager.beginTransaction()
        transaction.replace(container.id, targetFragment, tabTag)
        transaction.commitAllowingStateLoss()
    }

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        setIntent(intent)
        if (intent.getBooleanExtra("show_player", false)) {
            showPlayer()
        }
    }

    @OptIn(UnstableApi::class)
    override fun onCreate(savedInstanceState: Bundle?) {
        isTablet = (resources.configuration.screenLayout and Configuration.SCREENLAYOUT_SIZE_MASK) >= Configuration.SCREENLAYOUT_SIZE_LARGE
        
        requestedOrientation = if (isTablet) {
            ActivityInfo.SCREEN_ORIENTATION_FULL_SENSOR
        } else {
            ActivityInfo.SCREEN_ORIENTATION_PORTRAIT
        }

        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        // 启动时体检本地封面缓存：坏图/半截图删掉，否则页面会一直拿它当封面、永远不联网补
        lifecycleScope.launch(Dispatchers.IO) { CoverResolver.pruneBrokenCovers(this@HomeActivity) }
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
            window.decorView.isForceDarkAllowed = false
        }

        val prefs = getSharedPreferences("embysic_prefs", MODE_PRIVATE)
        val savedTabRaw = savedInstanceState?.getString("selected_tab") ?: prefs.getString("last_active_tab", "Recent") ?: "Recent"
        val savedTab = if (savedTabRaw in listOf("Recent", "Library", "Favorite")) savedTabRaw else "Recent"
        selectedTab = savedTab

        // 设置里的深浅色开关已经删掉：界面统一跟随系统
        themeMode = "system"
        prefs.edit().putString("app_theme_mode", "system").apply()
        appLanguage = prefs.getString("app_language", "system") ?: "system"
        isDevMode = prefs.getBoolean("developer_mode", false)

        glassCornerRadius = prefs.getFloat("glass_corner_radius", 38f)
        glassBlurRadius = prefs.getFloat("glass_blur_radius", 18f)
        glassRefractionAmount = prefs.getFloat("glass_refraction_amount", -60f)
        glassRefractionHeight = prefs.getFloat("glass_refraction_height", 12f)
        glassBleedAmount = prefs.getFloat("glass_bleed_amount", 10f)
        glassBleedOpacity = prefs.getFloat("glass_bleed_opacity", 0.3f)
        glassChromaMultiplier = prefs.getFloat("glass_chroma_multiplier", 1.5f)
        glassContrast = prefs.getFloat("glass_contrast", 0.15f)
        glassWhitePoint = prefs.getFloat("glass_white_point", 0.20f)

        searchCornerRadius = prefs.getFloat("search_corner_radius", 26f)
        searchBlurRadius = prefs.getFloat("search_blur_radius", 18f)
        searchRefractionAmount = prefs.getFloat("search_refraction_amount", -60f)
        searchRefractionHeight = prefs.getFloat("search_refraction_height", 12f)
        searchBleedAmount = prefs.getFloat("search_bleed_amount", 10f)
        searchBleedOpacity = prefs.getFloat("search_bleed_opacity", 0.3f)
        searchChromaMultiplier = prefs.getFloat("search_chroma_multiplier", 1.5f)
        searchContrast = prefs.getFloat("search_contrast", 0.15f)
        searchWhitePoint = prefs.getFloat("search_white_point", 0.20f)

        HoneyAccentStore.ensureLoaded(this)

        initApiService()

        setContent {
            val localizedContext = remember(appLanguage) {
                LanguageHelper.getLocalizedContext(this@HomeActivity, appLanguage)
            }

            CompositionLocalProvider(
                LocalContext provides localizedContext,
                LocalConfiguration provides localizedContext.resources.configuration,
            ) {
                val isTabletLandscape = isTablet && (resources.configuration.orientation == Configuration.ORIENTATION_LANDSCAPE)

                HomeScreen(
                    isTabletLandscape = isTabletLandscape,
                    isDark = isAppDark(),
                    selectedTab = selectedTab,
                    onTabSelected = { tab -> switchTab(tab) },
                    onShowPlayer = { showPlayer() },
                    onLibraryScan = { scanLibrary() },
                    mediaController = mediaController,
                    apiService = apiService,
                    isDevMode = isDevMode,
                    showGlassTuningDialog = showGlassTuningDialog,
                    updateRelease = pendingUpdate,
                    onDismissUpdate = { pendingUpdate = null },
                    onUpdateClick = { release ->
                        runCatching {
                            startActivity(Intent(Intent.ACTION_VIEW, release.html_url.toUri()))
                        }
                        pendingUpdate = null
                    },
                    tuningTarget = tuningTarget,
                    onOpenGlassTuning = {
                        tuningTarget = "dock"
                        showGlassTuningDialog = true
                        updateTuningOverlay()
                    },
                    onCloseGlassTuning = { showGlassTuningDialog = false },
                    glassCornerRadius = glassCornerRadius,
                    glassBlurRadius = glassBlurRadius,
                    glassRefractionAmount = glassRefractionAmount,
                    glassRefractionHeight = glassRefractionHeight,
                    glassBleedAmount = glassBleedAmount,
                    glassBleedOpacity = glassBleedOpacity,
                    glassChromaMultiplier = glassChromaMultiplier,
                    glassContrast = glassContrast,
                    glassWhitePoint = glassWhitePoint,
                    onParamChange = { radius, blur, amount, height, bleed, opacity, chroma, cnt, wp ->
                        glassCornerRadius = radius
                        glassBlurRadius = blur
                        glassRefractionAmount = amount
                        glassRefractionHeight = height
                        glassBleedAmount = bleed
                        glassBleedOpacity = opacity
                        glassChromaMultiplier = chroma
                        glassContrast = cnt
                        glassWhitePoint = wp
                        updateBottomDockUI()
                    },
                    onReset = {
                        glassCornerRadius = 38f
                        glassBlurRadius = 18f
                        glassRefractionAmount = -60f
                        glassRefractionHeight = 12f
                        glassBleedAmount = 10f
                        glassBleedOpacity = 0.3f
                        glassChromaMultiplier = 1.5f
                        glassContrast = 0.15f
                        glassWhitePoint = 0.20f
                        updateBottomDockUI()
                    },
                    onSave = {
                        getSharedPreferences("embysic_prefs", MODE_PRIVATE).edit {
                            putFloat("glass_corner_radius", glassCornerRadius)
                            putFloat("glass_blur_radius", glassBlurRadius)
                            putFloat("glass_refraction_amount", glassRefractionAmount)
                            putFloat("glass_refraction_height", glassRefractionHeight)
                            putFloat("glass_bleed_amount", glassBleedAmount)
                            putFloat("glass_bleed_opacity", glassBleedOpacity)
                            putFloat("glass_chroma_multiplier", glassChromaMultiplier)
                            putFloat("glass_contrast", glassContrast)
                            putFloat("glass_white_point", glassWhitePoint)
                        }
                        Toast.makeText(this@HomeActivity, getString(R.string.saved_dock_glass), Toast.LENGTH_SHORT).show()
                    },
                    searchCornerRadius = searchCornerRadius,
                    searchBlurRadius = searchBlurRadius,
                    searchRefractionAmount = searchRefractionAmount,
                    searchRefractionHeight = searchRefractionHeight,
                    searchBleedAmount = searchBleedAmount,
                    searchBleedOpacity = searchBleedOpacity,
                    searchChromaMultiplier = searchChromaMultiplier,
                    searchContrast = searchContrast,
                    searchWhitePoint = searchWhitePoint,
                    onSearchParamChange = { radius, blur, amount, height, bleed, opacity, chroma, cnt, wp ->
                        searchCornerRadius = radius
                        searchBlurRadius = blur
                        searchRefractionAmount = amount
                        searchRefractionHeight = height
                        searchBleedAmount = bleed
                        searchBleedOpacity = opacity
                        searchChromaMultiplier = chroma
                        searchContrast = cnt
                        searchWhitePoint = wp
                    },
                    onSearchReset = {
                        searchCornerRadius = 26f
                        searchBlurRadius = 18f
                        searchRefractionAmount = -60f
                        searchRefractionHeight = 12f
                        searchBleedAmount = 10f
                        searchBleedOpacity = 0.3f
                        searchChromaMultiplier = 1.5f
                        searchContrast = 0.15f
                        searchWhitePoint = 0.20f
                    },
                    onSearchSave = {
                        getSharedPreferences("embysic_prefs", MODE_PRIVATE).edit {
                            putFloat("search_corner_radius", searchCornerRadius)
                            putFloat("search_blur_radius", searchBlurRadius)
                            putFloat("search_refraction_amount", searchRefractionAmount)
                            putFloat("search_refraction_height", searchRefractionHeight)
                            putFloat("search_bleed_amount", searchBleedAmount)
                            putFloat("search_bleed_opacity", searchBleedOpacity)
                            putFloat("search_chroma_multiplier", searchChromaMultiplier)
                            putFloat("search_contrast", searchContrast)
                            putFloat("search_white_point", searchWhitePoint)
                        }
                        Toast.makeText(this@HomeActivity, getString(R.string.saved_search_glass), Toast.LENGTH_SHORT).show()
                    }
                ) {
                    // 容器就绪兜底：Activity 被重建（转屏 / 改屏幕参数）时，FragmentManager
                    // 在 onCreate 阶段先恢复了一次，而那时这个 Compose 容器还不存在，
                    // 恢复出来的 fragment 没有 view，页面就整片空白。
                    // 这里把恢复结果清掉、按当前 tab 重新挂一次，保证重建后一定有内容。
                    if (!fragmentRestoreHandled) {
                        fragmentRestoreHandled = true
                        val restored = supportFragmentManager.fragments
                        if (savedInstanceState != null && restored.isNotEmpty()) {
                            supportFragmentManager.beginTransaction().apply {
                                restored.forEach { remove(it) }
                            }.commitNowAllowingStateLoss()
                        }
                        if (supportFragmentManager.findFragmentById(R.id.fragment_container) == null) {
                            switchTab(selectedTab)
                        }
                    }
                }
            }
        }

        setupMediaController()
        setupFragmentLifecycleListener()
        updateStatusBarIcons()
        checkUpdate()

        onBackPressedDispatcher.addCallback(
            this,
            object : OnBackPressedCallback(enabled = true) {
                override fun handleOnBackPressed() {
                    if (showGlassTuningDialog) {
                        showGlassTuningDialog = false
                        return
                    }

                    val activeFragment = supportFragmentManager.findFragmentById(R.id.fragment_container)
                    if (activeFragment != null) {
                        val fields = activeFragment.javaClass.declaredFields
                        for (field in fields) {
                            if (LibraryAdapter::class.java.isAssignableFrom(field.type)) {
                                field.isAccessible = true
                                val adapter = field[activeFragment] as? LibraryAdapter
                                if (adapter?.clearExpandedDelete() == true) {
                                    return
                                }
                            }
                        }
                    }

                    // 核心逻辑：若 Fragment 回退栈中有子目录/子层级/设置 Fragment，优先 popBackStack 返回上级
                    if (supportFragmentManager.backStackEntryCount > 0) {
                        supportFragmentManager.popBackStack()
                        return
                    }

                    if (selectedTab != "Recent") {
                        selectedTab = "Recent"
                        switchTab("Recent")
                        return
                    }

                    val currentTime = System.currentTimeMillis()
                    if ((currentTime - lastBackTime) < 2000) {
                        finish()
                    } else {
                        lastBackTime = currentTime
                        Toast.makeText(this@HomeActivity, R.string.press_again_to_exit, Toast.LENGTH_SHORT).show()
                    }
                }
            },
        )
    }

    private fun initApiService() {
        apiService = RetrofitClient.getEmbyApiService(this)
    }

    private fun setupMediaController() {
        val sessionToken = SessionToken(this, android.content.ComponentName(this, PlaybackService::class.java))
        controllerFuture = MediaController.Builder(this, sessionToken).buildAsync()
        controllerFuture?.addListener(
            {
                val controller = controllerFuture?.get() ?: return@addListener
                mediaController = controller

                // 与 Emby 官方客户端一致：随机 / 循环属于持久化的播放模式，启动时原样恢复，
                // 不再强制重置成「列表循环 + 不随机」。
                PlaybackMode.applyTo(controller)

                if (controller.currentMediaItem == null) {
                    restoreLastPlayedItem(controller)
                } else {
                    updatePlaylistByMode(PlaybackMode.shuffle)
                }

                if (isTablet) {
                    tabletPlayerHandler = TabletPlayerHandler(this, controller)
                    tabletPlayerHandler?.init()
                }
                if (!isTablet) {
                    controller.addListener(
                        object : Player.Listener {
                            override fun onMediaItemTransition(mediaItem: MediaItem?, reason: Int) {
                                mediaItem?.let {
                                    saveLastPlayedMetadata(it)
                                }
                            }

                            override fun onIsPlayingChanged(isPlaying: Boolean) {
                                // 驱动列表里「正在播放」的波形律动
                                PlaybackUiState.isPlaying = isPlaying
                            }
                        },
                    )
                    PlaybackUiState.isPlaying = controller.isPlaying
                }

                if (intent.getBooleanExtra("show_player", false)) {
                    showPlayer()
                }
            },
            MoreExecutors.directExecutor(),
        )
    }

    fun updatePlaylistByMode(isShuffle: Boolean) {
        lifecycleScope.launch(Dispatchers.IO) {
            val controller = mediaController ?: return@launch
            val service = apiService ?: return@launch
            val prefs = getSharedPreferences("embysic_prefs", MODE_PRIVATE)
            val userId = prefs.getString("user_id", "") ?: ""

            try {
                val currentMediaItem = controller.currentMediaItem ?: return@launch
                val extras = currentMediaItem.mediaMetadata.extras ?: return@launch
                val parentId = extras.getString("parent_id") ?: return@launch

                val folderResponse = service.getItems(
                    userId = userId,
                    parentId = parentId,
                    sortBy = "SortName",
                    sortOrder = "Ascending",
                    auth = authHeader,
                )

                val folderItems = folderResponse.Items.filter { (!it.IsFolder) && (it.Type == "Audio") }
                if (folderItems.isEmpty()) return@launch

                val currentId = currentMediaItem.mediaId.split("_").firstOrNull() ?: currentMediaItem.mediaId
                val splitIndex = folderItems.indexOfFirst { it.Id == currentId }.coerceAtLeast(0)

                val serverUrl = prefs.getString("server_url", "") ?: ""
                val accessToken = prefs.getString("access_token", "") ?: ""

                val beforeItems = mutableListOf<MediaItem>()
                val afterItems = mutableListOf<MediaItem>()

                if (splitIndex > 0) {
                    // 随机只在这里洗一次牌：队列顺序即播放顺序，上一首/下一首严格按队列走
                    val beforeOrder = if (isShuffle) {
                        folderItems.subList(0, splitIndex).shuffled()
                    } else {
                        folderItems.subList(0, splitIndex)
                    }
                    beforeItems.addAll(
                        beforeOrder.map {
                            MediaItemUtils.buildMediaItem(this@HomeActivity, it, serverUrl, accessToken, userId)
                        },
                    )
                }

                if (splitIndex < (folderItems.size - 1)) {
                    val afterOrder = if (isShuffle) {
                        folderItems.subList(splitIndex + 1, folderItems.size).shuffled()
                    } else {
                        folderItems.subList(splitIndex + 1, folderItems.size)
                    }
                    afterItems.addAll(
                        afterOrder.map {
                            MediaItemUtils.buildMediaItem(this@HomeActivity, it, serverUrl, accessToken, userId)
                        },
                    )
                }

                withContext(Dispatchers.Main) {
                    val currentIndex = controller.currentMediaItemIndex
                    val totalItems = controller.mediaItemCount

                    if (totalItems > (currentIndex + 1)) {
                        controller.removeMediaItems(currentIndex + 1, totalItems)
                    }

                    if (currentIndex > 0) {
                        controller.removeMediaItems(0, currentIndex)
                    }

                    if (beforeItems.isNotEmpty()) {
                        controller.addMediaItems(0, beforeItems)
                    }

                    if (afterItems.isNotEmpty()) {
                        controller.addMediaItems(controller.mediaItemCount, afterItems)
                    }

                    if (controller.playbackState == Player.STATE_IDLE) {
                        controller.prepare()
                    }

                    // 队列顺序本身就是随机结果，ExoPlayer 自带的随机必须保持关闭，否则两套随机互相打架
                    if (controller.shuffleModeEnabled) controller.shuffleModeEnabled = false
                    if (controller.repeatMode != PlaybackMode.repeatMode) {
                        controller.repeatMode = PlaybackMode.repeatMode
                    }
                }
            } catch (_: Exception) {
            }
        }
    }

    fun updateAppTheme(mode: String) {
        themeMode = mode
        getSharedPreferences("embysic_prefs", MODE_PRIVATE).edit {
            putString("app_theme_mode", mode)
        }
        updateStatusBarIcons()
    }

    fun updateAppLanguage(langCode: String) {
        appLanguage = langCode
        getSharedPreferences("embysic_prefs", MODE_PRIVATE).edit {
            putString("app_language", langCode)
        }
    }


    fun saveLastPlayedMetadata(item: MediaItem) {
        val prefs = getSharedPreferences("embysic_prefs", MODE_PRIVATE)
        val title = item.mediaMetadata.title?.toString()
        if (!title.isNullOrEmpty()) {
            prefs.edit {
                putString("last_played_id", item.mediaId)
                putString("last_played_title", title)
                putString("last_played_artist", item.mediaMetadata.artist?.toString() ?: "")
                putString("last_played_album", item.mediaMetadata.albumTitle?.toString() ?: "")
                putString("last_played_artwork", item.mediaMetadata.artworkUri?.toString() ?: "")
            }
        }
    }

    private fun restoreLastPlayedItem(controller: MediaController) {
        val prefs = getSharedPreferences("embysic_prefs", MODE_PRIVATE)
        val lastId = prefs.getString("last_played_id", null)
        val lastTitle = prefs.getString("last_played_title", null)
        val lastArtist = prefs.getString("last_played_artist", "") ?: ""
        val lastAlbum = prefs.getString("last_played_album", "") ?: ""
        val lastArtwork = prefs.getString("last_played_artwork", null)

        // 1. 冷启动 0ms 瞬间本地离线渲染底栏，播放条绝不为空
        if (!lastId.isNullOrEmpty() && !lastTitle.isNullOrEmpty()) {
            val metadata = androidx.media3.common.MediaMetadata.Builder()
                .setTitle(lastTitle)
                .setArtist(lastArtist)
                .setAlbumTitle(lastAlbum)
                .setArtworkUri(lastArtwork?.toUri())
                .build()

            val localItem = MediaItem.Builder()
                .setMediaId(lastId)
                .setUri(lastArtwork?.toUri() ?: "http://dummy/audio.mp3".toUri())
                .setMediaMetadata(metadata)
                .build()

            // 只放一个占位条目撑住界面：不要 prepare()。
            // 占位条的 URI 是假的（封面图/假音频），一 prepare 就会在网络层报错，
            // 冷启动后第一次点播放会因为播放器还停在错误态而没有反应。
            controller.setMediaItem(localItem)
        }

        val service = apiService ?: return
        val userId = prefs.getString("user_id", "") ?: ""
        val serverUrl = prefs.getString("server_url", "") ?: ""
        val accessToken = prefs.getString("access_token", "") ?: ""

        lifecycleScope.launch(Dispatchers.IO) {
            try {
                val response = service.getRecentlyPlayedItems(userId = userId, limit = 1, auth = authHeader)
                response.Items.firstOrNull()?.let { item ->
                    val parentId = item.ParentId ?: item.AlbumId
                    val folderResponse = parentId?.let {
                        service.getItems(userId, parentId = it, auth = authHeader)
                    }
                    
                    val currentId = item.Id
                    val mediaItems = if ((folderResponse != null) && folderResponse.Items.isNotEmpty()) {
                        val sorted = folderResponse.Items.sortedBy { it.SortName ?: it.Name }
                        sorted.map { MediaItemUtils.buildMediaItem(this@HomeActivity, it, serverUrl, accessToken, userId) }
                    } else {
                        listOf(MediaItemUtils.buildMediaItem(this@HomeActivity, item, serverUrl, accessToken, userId))
                    }
                    
                    val startIndex = mediaItems.indexOfFirst { it.mediaId == currentId }.coerceAtLeast(0)
                    withContext(Dispatchers.Main) {
                        // 冷启动只恢复队列和进度，不能自己出声：ExoPlayer 建好后 playWhenReady 默认是 true，
                        // 一 prepare 就会立刻播。先按回暂停，再装队列。
                        controller.playWhenReady = false
                        controller.setMediaItems(mediaItems, startIndex, (item.UserData?.PlaybackPositionTicks ?: 0L) / 10000)
                        controller.prepare()
                    }
                }
            } catch (_: Exception) {
            }
        }
    }

    private fun scanLibrary() {
        Toast.makeText(this, getString(R.string.syncing_library), Toast.LENGTH_SHORT).show()
        lifecycleScope.launch(Dispatchers.IO) {
            try {
                apiService?.refreshLibrary(authHeader)
                withContext(Dispatchers.Main) {
                    Toast.makeText(this@HomeActivity, getString(R.string.scan_complete), Toast.LENGTH_SHORT).show()
                }
            } catch (e: Exception) {
                withContext(Dispatchers.Main) {
                    Toast.makeText(this@HomeActivity, getString(R.string.scan_failed, e.message ?: ""), Toast.LENGTH_SHORT).show()
                }
            }
        }
    }

    fun isAppDark(): Boolean {
        // 深浅色不再由应用内开关决定，始终跟随系统的深色/浅色模式
        return (resources.configuration.uiMode and Configuration.UI_MODE_NIGHT_MASK) ==
            Configuration.UI_MODE_NIGHT_YES
    }

    fun updateStatusBarIcons() {
        WindowCompat.getInsetsController(window, window.decorView).apply {
            val dark = isAppDark()
            isAppearanceLightStatusBars = !dark
            isAppearanceLightNavigationBars = !dark
        }
    }

    private fun setupFragmentLifecycleListener() {
        supportFragmentManager.registerFragmentLifecycleCallbacks(
            object : androidx.fragment.app.FragmentManager.FragmentLifecycleCallbacks() {
            override fun onFragmentResumed(fm: androidx.fragment.app.FragmentManager, f: Fragment) {
                super.onFragmentResumed(fm, f)
                if (f is PlayerDialogFragment) {
                    isPlayerShown = true
                }
            }

            override fun onFragmentPaused(fm: androidx.fragment.app.FragmentManager, f: Fragment) {
                super.onFragmentPaused(fm, f)
                if (f is PlayerDialogFragment) {
                    isPlayerShown = false
                }
            }
        }, false)
    }

    fun updateBottomDockUI() {}

    fun updateTuningOverlay() {
        val tuningContainer = findViewById<ComposeView>(R.id.tuning_container) ?: return
        if (!showGlassTuningDialog) {
            tuningContainer.visibility = View.GONE
            return
        }
        tuningContainer.visibility = View.VISIBLE
        tuningContainer.setContent {
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .statusBarsPadding(),
                contentAlignment = Alignment.TopStart,
            ) {
                if (tuningTarget == "search") {
                    SearchGlassTuningDialog(
                        cornerRadius = searchCornerRadius,
                        blurRadius = searchBlurRadius,
                        refractionAmount = searchRefractionAmount,
                        refractionHeight = searchRefractionHeight,
                        bleedAmount = searchBleedAmount,
                        bleedOpacity = searchBleedOpacity,
                        chromaMultiplier = searchChromaMultiplier,
                        contrast = searchContrast,
                        whitePoint = searchWhitePoint,
                        onParamChange = { radius, blur, amount, height, bleed, opacity, chroma, cnt, wp ->
                            searchCornerRadius = radius
                            searchBlurRadius = blur
                            searchRefractionAmount = amount
                            searchRefractionHeight = height
                            searchBleedAmount = bleed
                            searchBleedOpacity = opacity
                            searchChromaMultiplier = chroma
                            searchContrast = cnt
                            searchWhitePoint = wp
                        },
                        onReset = {
                            searchCornerRadius = 26f
                            searchBlurRadius = 18f
                            searchRefractionAmount = -60f
                            searchRefractionHeight = 12f
                            searchBleedAmount = 10f
                            searchBleedOpacity = 0.3f
                            searchChromaMultiplier = 1.5f
                            searchContrast = 0.15f
                            searchWhitePoint = 0.20f
                        },
                        onSave = {
                            getSharedPreferences("embysic_prefs", MODE_PRIVATE).edit {
                                putFloat("search_corner_radius", searchCornerRadius)
                                putFloat("search_blur_radius", searchBlurRadius)
                                putFloat("search_refraction_amount", searchRefractionAmount)
                                putFloat("search_refraction_height", searchRefractionHeight)
                                putFloat("search_bleed_amount", searchBleedAmount)
                                putFloat("search_bleed_opacity", searchBleedOpacity)
                                putFloat("search_chroma_multiplier", searchChromaMultiplier)
                                putFloat("search_contrast", searchContrast)
                                putFloat("search_white_point", searchWhitePoint)
                            }
                            Toast.makeText(this@HomeActivity, getString(R.string.saved_search_glass), Toast.LENGTH_SHORT).show()
                        },
                        onClose = {
                            showGlassTuningDialog = false
                            updateTuningOverlay()
                        },
                    )
                } else {
                    DockGlassTuningDialog(
                        cornerRadius = glassCornerRadius,
                        blurRadius = glassBlurRadius,
                        refractionAmount = glassRefractionAmount,
                        refractionHeight = glassRefractionHeight,
                        bleedAmount = glassBleedAmount,
                        bleedOpacity = glassBleedOpacity,
                        chromaMultiplier = glassChromaMultiplier,
                        contrast = glassContrast,
                        whitePoint = glassWhitePoint,
                        onParamChange = { radius, blur, amount, height, bleed, opacity, chroma, cnt, wp ->
                            glassCornerRadius = radius
                            glassBlurRadius = blur
                            glassRefractionAmount = amount
                            glassRefractionHeight = height
                            glassBleedAmount = bleed
                            glassBleedOpacity = opacity
                            glassChromaMultiplier = chroma
                            glassContrast = cnt
                            glassWhitePoint = wp
                        },
                        onReset = {
                            glassCornerRadius = 38f
                            glassBlurRadius = 18f
                            glassRefractionAmount = -60f
                            glassRefractionHeight = 12f
                            glassBleedAmount = 10f
                            glassBleedOpacity = 0.3f
                            glassChromaMultiplier = 1.5f
                            glassContrast = 0.15f
                            glassWhitePoint = 0.20f
                        },
                        onSave = {
                            getSharedPreferences("embysic_prefs", MODE_PRIVATE).edit {
                                putFloat("glass_corner_radius", glassCornerRadius)
                                putFloat("glass_blur_radius", glassBlurRadius)
                                putFloat("glass_refraction_amount", glassRefractionAmount)
                                putFloat("glass_refraction_height", glassRefractionHeight)
                                putFloat("glass_bleed_amount", glassBleedAmount)
                                putFloat("glass_bleed_opacity", glassBleedOpacity)
                                putFloat("glass_chroma_multiplier", glassChromaMultiplier)
                                putFloat("glass_contrast", glassContrast)
                                putFloat("glass_white_point", glassWhitePoint)
                            }
                            Toast.makeText(this@HomeActivity, getString(R.string.saved_dock_glass), Toast.LENGTH_SHORT).show()
                        },
                        onClose = {
                            showGlassTuningDialog = false
                            updateTuningOverlay()
                        },
                    )
                }
            }
        }
    }

    fun showPlayer() {
        if ((isPlayerShown || (supportFragmentManager.findFragmentByTag("player") != null)) || (mediaController == null)) {
            return
        }
        if (isTablet && (resources.configuration.orientation == Configuration.ORIENTATION_LANDSCAPE)) {
            return
        }
        val dialog = PlayerDialogFragment()
        mediaController?.let { dialog.setPlayer(it) }
        dialog.show(supportFragmentManager, "player")
    }

    override fun onConfigurationChanged(newConfig: Configuration) {
        super.onConfigurationChanged(newConfig)
        tabletPlayerHandler?.onConfigurationChanged()
    }

    fun replaceFragment(fragment: Fragment, tag: String? = null) {
        val fragmentTag = tag ?: fragment.javaClass.simpleName
        val transaction = supportFragmentManager.beginTransaction()
        // 之前这里挂的是 400ms 的 iOS 侧滑动画，动画期间上一层还留在容器里，
        // 而 Honey Bead 页面本身没有不透明底，两层列表会叠在一起变成「半透明」。
        // 现在直接硬切 + 重排序，旧页在新页出现前就已经隐藏，不会再透出来。
        transaction.setReorderingAllowed(true)
        val currentFragment = supportFragmentManager.findFragmentById(R.id.fragment_container)
        if (currentFragment != null) {
            transaction.add(R.id.fragment_container, fragment)
            transaction.hide(currentFragment)
            transaction.addToBackStack(fragmentTag)
        } else {
            transaction.replace(R.id.fragment_container, fragment, fragmentTag)
        }
        transaction.commit()
    }

    override fun onSaveInstanceState(outState: Bundle) {
        super.onSaveInstanceState(outState)
        outState.putString("selected_tab", selectedTab)
        getSharedPreferences("embysic_prefs", MODE_PRIVATE).edit {
            putString("last_active_tab", selectedTab)
        }
    }

    fun popBackStackWithNoAnim() {
        supportFragmentManager.popBackStack()
    }

    private fun checkUpdate() {
        lifecycleScope.launch(Dispatchers.IO) {
            try {
                val latestRelease = RetrofitClient.githubApi.getLatestRelease()
                val latestVersion = latestRelease.tag_name.replace("v", "")

                if (isNewerVersion(latestVersion)) {
                    withContext(Dispatchers.Main) {
                        showUpdateDialog(latestRelease)
                    }
                }
            } catch (e: Exception) {
                Log.e("HomeActivity", "Check update failed", e)
            }
        }
    }

    private fun isNewerVersion(latestVersion: String): Boolean {
        val currentVersion = BuildConfig.VERSION_NAME
        val currentParts = currentVersion.split(".").map { it.toIntOrNull() ?: 0 }
        val latestParts = latestVersion.split(".").map { it.toIntOrNull() ?: 0 }

        val maxLength = maxOf(currentParts.size, latestParts.size)
        for (i in 0 until maxLength) {
            val currentPart = currentParts.getOrElse(i) { 0 }
            val latestPart = latestParts.getOrElse(i) { 0 }
            if (latestPart > currentPart) return true
            if (latestPart < currentPart) return false
        }
        return false
    }

    private fun showUpdateDialog(release: GithubRelease) {
        // 交给 Compose 层的液态玻璃弹窗渲染
        pendingUpdate = release
    }
}

@OptIn(UnstableApi::class)
@Composable
fun HomeScreen(
    isTabletLandscape: Boolean,
    isDark: Boolean = true,
    selectedTab: String,
    onTabSelected: (String) -> Unit,
    onShowPlayer: () -> Unit,
    onLibraryScan: () -> Unit,
    mediaController: MediaController?,
    apiService: EmbyApiService? = null,
    isDevMode: Boolean,
    showGlassTuningDialog: Boolean,
    // 发现新版本时的液态玻璃弹窗
    updateRelease: GithubRelease? = null,
    onDismissUpdate: () -> Unit = {},
    onUpdateClick: (GithubRelease) -> Unit = {},
    tuningTarget: String = "dock",
    onOpenGlassTuning: () -> Unit,
    onCloseGlassTuning: () -> Unit,
    glassCornerRadius: Float,
    glassBlurRadius: Float,
    glassRefractionAmount: Float,
    glassRefractionHeight: Float,
    glassBleedAmount: Float,
    glassBleedOpacity: Float,
    glassChromaMultiplier: Float,
    glassContrast: Float,
    glassWhitePoint: Float,
    onParamChange: (Float, Float, Float, Float, Float, Float, Float, Float, Float) -> Unit,
    onReset: () -> Unit,
    onSave: () -> Unit,
    searchCornerRadius: Float = 26f,
    searchBlurRadius: Float = 18f,
    searchRefractionAmount: Float = -60f,
    searchRefractionHeight: Float = 12f,
    searchBleedAmount: Float = 10f,
    searchBleedOpacity: Float = 0.3f,
    searchChromaMultiplier: Float = 1.5f,
    searchContrast: Float = 0.15f,
    searchWhitePoint: Float = 0.20f,
    onSearchParamChange: (Float, Float, Float, Float, Float, Float, Float, Float, Float) -> Unit = { _, _, _, _, _, _, _, _, _ -> },
    onSearchReset: () -> Unit = {},
    onSearchSave: () -> Unit = {},
    onContainerReady: () -> Unit = {},
) {
    val isPreview = LocalInspectionMode.current
    val homeBackdrop = rememberLayerBackdrop()
    val homeContext = LocalContext.current
    val homeActivity = remember(homeContext) { homeContext.findHomeActivity() }
    // 平板横屏不再强行切深色：中间播放页一直跟系统主题走，三栏必须同一套底色
    val currentIsDark = isDark

    SideEffect {
        homeActivity?.homeBackdrop = homeBackdrop
    }

    BoxWithConstraints(modifier = Modifier.fillMaxSize()) {
        // Layer 0: Honey Bead 底色光晕（整页底）
        HoneyGlowBackdrop(isDark = currentIsDark, modifier = Modifier.fillMaxSize())

        // 平板横屏 + 够宽 -> 左中右三栏；其余情况还是手机那一套
        val threePane = isTabletLandscape && maxWidth >= 900.dp

        // 「手机竖屏那一套」：fragment 容器 + 常驻玻璃底栏。三栏模式下整块塞进左栏。
        val phonePane: @Composable (Modifier, Int) -> Unit = { outerModifier, clipTopPx ->
            Box(modifier = outerModifier) {
                // Layer 1 (底层): 页面容器 -> 挂载 Modifier.layerBackdrop(homeBackdrop) 实时抓取像素画面供底栏采样！
                Box(
                    modifier = Modifier
                        .fillMaxSize()
                        .then(if (!isPreview) Modifier.layerBackdrop(homeBackdrop) else Modifier),
                ) {
                    if (isPreview) {
                        HoneyGlowBackdrop(isDark = currentIsDark, modifier = Modifier.fillMaxSize())
                    } else {
                        // 1.1 Fragment 容器（包含 LibraryFragment, RecentFragment, SwipeBackLayout 等）
                        AndroidView(
                            factory = { context ->
                                FrameLayout(context).apply {
                                    id = R.id.fragment_container
                                    // 页面内容一律不许钻到状态栏底下：把容器整体裁到状态栏以下，
                                    // 列表再怎么上滑也只到时间/Wi-Fi/电池那一条的下沿为止。
                                    // 三栏模式里左栏自己已经避开了状态栏，所以裁切线给 0。
                                    val statusTop = clipTopPx
                                    outlineProvider = object : android.view.ViewOutlineProvider() {
                                        override fun getOutline(view: View, outline: android.graphics.Outline) {
                                            outline.setRect(0, statusTop, view.width, view.height)
                                        }
                                    }
                                    clipToOutline = true
                                    post { onContainerReady() }
                                }
                            },
                            modifier = Modifier.fillMaxSize(),
                        )
                    }
                }

                // Layer 2 & 3 (中层玻璃底座 + 顶层前景内容): 底栏在所有标签页常驻（含「我的」）
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .align(Alignment.BottomCenter),
                ) {
                    BottomTabs(
                        controller = mediaController,
                        selectedTab = selectedTab,
                        onPlayerClick = onShowPlayer,
                        onNavigation = onTabSelected,
                        onLibraryScan = onLibraryScan,
                        isDevMode = isDevMode,
                        isDark = currentIsDark,
                        onOpenGlassTuning = onOpenGlassTuning,
                        cornerRadius = glassCornerRadius,
                        blurRadius = glassBlurRadius,
                        refractionAmount = glassRefractionAmount,
                        refractionHeight = glassRefractionHeight,
                        bleedAmount = glassBleedAmount,
                        bleedOpacity = glassBleedOpacity,
                        chromaMultiplier = glassChromaMultiplier,
                        contrast = glassContrast,
                        whitePoint = glassWhitePoint,
                        backdrop = homeBackdrop,
                        miniBarAlpha = homeActivity?.playerTransition ?: 1f,
                        onMiniBarBounds = { rect -> homeActivity?.miniPlayerBounds = rect },
                    )
                }
            }
        }

        if (threePane) {
            TabletThreePane(
                player = mediaController,
                apiService = apiService,
                isDark = currentIsDark,
                modifier = Modifier.fillMaxSize(),
            ) { paneModifier -> phonePane(paneModifier, 0) }
        } else {
            phonePane(Modifier.fillMaxSize(), statusBarHeightPx(homeContext))
        }

        // Layer 4 (最外层/调参 Overlay)
        if (showGlassTuningDialog) {
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .statusBarsPadding(),
                contentAlignment = Alignment.TopStart,
            ) {
                if (tuningTarget == "search") {
                    SearchGlassTuningDialog(
                        cornerRadius = searchCornerRadius,
                        blurRadius = searchBlurRadius,
                        refractionAmount = searchRefractionAmount,
                        refractionHeight = searchRefractionHeight,
                        bleedAmount = searchBleedAmount,
                        bleedOpacity = searchBleedOpacity,
                        chromaMultiplier = searchChromaMultiplier,
                        contrast = searchContrast,
                        whitePoint = searchWhitePoint,
                        onParamChange = onSearchParamChange,
                        onReset = onSearchReset,
                        onSave = onSearchSave,
                        onClose = onCloseGlassTuning,
                    )
                } else {
                    DockGlassTuningDialog(
                        cornerRadius = glassCornerRadius,
                        blurRadius = glassBlurRadius,
                        refractionAmount = glassRefractionAmount,
                        refractionHeight = glassRefractionHeight,
                        bleedAmount = glassBleedAmount,
                        bleedOpacity = glassBleedOpacity,
                        chromaMultiplier = glassChromaMultiplier,
                        contrast = glassContrast,
                        whitePoint = glassWhitePoint,
                        onParamChange = onParamChange,
                        onReset = onReset,
                        onSave = onSave,
                        onClose = onCloseGlassTuning,
                    )
                }
            }
        }

        AndroidView(
            factory = { context ->
                HeartLayout(context).apply {
                    id = R.id.heartLayout
                }
            },
            modifier = Modifier.fillMaxSize(),
        )

        // Layer 5：新版本提示（液态玻璃，实时取样 homeBackdrop）
        GlassUpdateDialog(
            release = updateRelease,
            isDark = currentIsDark,
            backdrop = homeBackdrop,
            onDismiss = onDismissUpdate,
            onUpdate = onUpdateClick,
        )
    }
}

@Suppress("Unused")
@Composable
fun HomeScreenPreviewContent(isTabletLandscape: Boolean) {
    if (isTabletLandscape) {
        Row(modifier = Modifier.fillMaxSize()) {
            Box(
                modifier = Modifier
                    .weight(1f)
                    .fillMaxHeight()
                    .padding(16.dp),
            )
        }
    }
}

/** 状态栏在像素上的高度（含挖孔屏）；读不到时退回 24dp。 */
internal fun statusBarHeightPx(context: android.content.Context): Int {
    val res = context.resources
    val resId = res.getIdentifier("status_bar_height", "dimen", "android")
    val fromRes = if (resId > 0) res.getDimensionPixelSize(resId) else 0
    return if (fromRes > 0) fromRes else (24 * res.displayMetrics.density).toInt()
}

@Suppress("UnstableApiUsage")
@OptIn(UnstableApi::class)
fun android.content.Context.findHomeActivity(): HomeActivity? {
    var ctx = this
    while (ctx is android.content.ContextWrapper) {
        if (ctx is HomeActivity) return ctx
        ctx = ctx.baseContext
    }
    return null
}
