package com.kuangru52.embysic

import android.content.Intent
import android.os.Bundle
import android.util.Log
import android.view.LayoutInflater
import android.view.View
import android.view.ViewGroup
import android.widget.ProgressBar
import android.widget.TextView
import android.widget.Toast
import androidx.appcompat.app.AlertDialog
import androidx.appcompat.app.AppCompatActivity
import androidx.fragment.app.Fragment
import androidx.lifecycle.lifecycleScope
import androidx.recyclerview.widget.LinearLayoutManager
import androidx.recyclerview.widget.RecyclerView
import android.view.animation.Animation
import android.view.animation.AnimationUtils
import androidx.media3.common.MediaItem
import androidx.media3.common.Player
import androidx.media3.common.util.UnstableApi
import androidx.core.view.ViewCompat
import androidx.core.view.WindowInsetsCompat
import androidx.core.graphics.drawable.toDrawable
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.runtime.remember
import com.kyant.backdrop.backdrops.layerBackdrop
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import coil.load
import kotlinx.coroutines.launch

@UnstableApi
class LibraryFragment : Fragment() {

    override fun onCreateAnimation(transit: Int, enter: Boolean, nextAnim: Int): Animation? {
        val activity = activity as? HomeActivity
        if (activity?.isSwipingBack == true) {
            return object : Animation() {}.apply { duration = 0 }
        }
        if (nextAnim != 0) {
            try {
                return AnimationUtils.loadAnimation(context, nextAnim)
            } catch (_: Exception) {}
        }
        return super.onCreateAnimation(transit, enter, nextAnim)
    }

    private lateinit var ivFragmentBackground: android.widget.ImageView
    private lateinit var recyclerView: RecyclerView

    // 列表滚动联动页头收缩
    private val headerCollapse = CollapsingHeaderState()

    // 列表容器与状态栏高度：页头收缩要直接改这个容器的顶部留白
    private var listContainer: android.view.View? = null
    private var statusTopInsetPx = 0
    private lateinit var progressBar: ProgressBar
    private lateinit var adapter: LibraryAdapter
    private lateinit var selectionBar: View
    private lateinit var btnDeleteBatch: View
    private lateinit var btnCancelSelection: View
    
    private var apiService: EmbyApiService? = null
    private var serverUrl = ""
    private var accessToken = ""
    private var userId = ""
    
    private val authHeader: String
        get() {
            val ctx = context ?: return ""
            return "MediaBrowser Client=\"Embysic\", Device=\"${MediaItemUtils.getDeviceName(ctx)}\", DeviceId=\"${MediaItemUtils.getDeviceId(ctx)}\", Version=\"${BuildConfig.VERSION_NAME}\", Token=\"$accessToken\""
        }

    private var fragmentBackdrop: com.kyant.backdrop.backdrops.LayerBackdrop? = null
    // 删除确认弹窗：挂在页面 Compose 树里，液态玻璃直接采样这一页
    private val confirmRequest = androidx.compose.runtime.mutableStateOf<ConfirmRequest?>(null)

    /** Honey Bead 头部标题（当前层级名），Compose 可观察 */
    private val headerTitle = androidx.compose.runtime.mutableStateOf("音乐库")

    // 专辑模式（最后一个文件夹里只有曲目时整页换成专辑详情）
    private val albumMode = androidx.compose.runtime.mutableStateOf(false)
    private val albumTracks = androidx.compose.runtime.mutableStateOf<List<EmbyItem>>(emptyList())
    private val albumArtist = androidx.compose.runtime.mutableStateOf("")
    private val albumCoverUrls = androidx.compose.runtime.mutableStateOf<List<String>>(emptyList())

    /** 专辑页里那行小字：曲目所在的文件夹路径（不是专辑名，专辑名来自曲目 tag）。 */
    private val albumPath = androidx.compose.runtime.mutableStateOf("")

    /** 每个层级的路径，用来拼「音乐库 / 1单曲-华语 / …」这样的面包屑。 */
    private val folderPaths = mutableMapOf<String, String>()

    /** 本层文件夹的完整路径，由上一层传进来；专辑页那行小字用它。 */
    private val folderPath: String by lazy { arguments?.getString("folder_path").orEmpty() }

    /** 侧滑返回时整页（页头 + 背景 + 列表）一起右移的位移，px。 */
    private val backDragPx = androidx.compose.runtime.mutableFloatStateOf(0f)

    // 正在播放的曲目，用于列表里那行浮起成白卡
    private val playingMediaId = androidx.compose.runtime.mutableStateOf<String?>(null)
    private val playingIsPlaying = androidx.compose.runtime.mutableStateOf(false)

    private var currentParentId: String? = null
    private var currentParentKey: String? = null

    override fun onCreateView(inflater: LayoutInflater, container: ViewGroup?, savedInstanceState: Bundle?): View {
        val composeView = androidx.compose.ui.platform.ComposeView(requireContext())
        composeView.setContent {
            val libraryBackdrop = com.kyant.backdrop.backdrops.rememberLayerBackdrop()
            fragmentBackdrop = libraryBackdrop
            val context = androidx.compose.ui.platform.LocalContext.current
            val homeActivity = remember(context) { context.findHomeActivity() }

            androidx.compose.runtime.SideEffect {
                homeActivity?.wallpaperBackdrop = libraryBackdrop
                homeActivity?.homeBackdrop = libraryBackdrop
            }

            // 整页内容都录进同一个 backdrop 层：底部迷你播放条的液态玻璃就从这里取景
            // 外面再包一层不录制的 Box，删除弹窗放在录制层之外，玻璃才不会采到自己
            androidx.compose.foundation.layout.Box(
                modifier = Modifier.fillMaxSize(),
            ) {
            androidx.compose.foundation.layout.Box(
                modifier = Modifier.fillMaxSize().layerBackdrop(libraryBackdrop),
            ) {
                val fgIsDark = homeActivity?.isAppDark() ?: false

                // 侧滑返回时，背景层跟着整页一起右移，左边露出的就是真正的上一层页面
                val pageShift = Modifier.offset {
                    androidx.compose.ui.unit.IntOffset(backDragPx.floatValue.toInt(), 0)
                }

                androidx.compose.foundation.layout.Box(
                    modifier = Modifier.fillMaxSize().then(pageShift),
                ) {
                // 0. Honey Bead 底色光晕
                HoneyGlowBackdrop(isDark = fgIsDark, modifier = Modifier.fillMaxSize())

                // 1. 全屏壁纸底层（无壁纸模式下 GONE，露出 HoneyGlowBackdrop）
                androidx.compose.ui.viewinterop.AndroidView(
                    factory = { context ->
                        android.widget.ImageView(context).apply {
                            id = R.id.ivFragmentBackground
                            scaleType = android.widget.ImageView.ScaleType.CENTER_CROP
                            ivFragmentBackground = this
                            syncBackground()
                        }
                    },
                    modifier = Modifier.fillMaxSize(),
                )

                // 1.5 Honey Bead 顶部光洗
                HoneyGlowWash(isDark = fgIsDark, modifier = Modifier.fillMaxSize())
                }

                // 2. 前景 Interaction 层：SwipeBackLayout, RecyclerView, selectionBar 等
                androidx.compose.ui.viewinterop.AndroidView(
                    factory = { context ->
                        val swipeBack = SwipeBackLayout(context).apply { id = R.id.swipeBackLayout }
                        val frameRoot = android.widget.FrameLayout(context)
                        val constraint = androidx.constraintlayout.widget.ConstraintLayout(context)
                        val searchCompose = androidx.compose.ui.platform.ComposeView(context).apply {
                            id = R.id.search_bar_compose
                        }
                        val rv = RecyclerView(context).apply {
                            id = R.id.rvLibrary
                            setPadding(0, 0, 0, (170 * context.resources.displayMetrics.density).toInt())
                            clipToPadding = false
                        }
                        val selBar = android.widget.LinearLayout(context).apply {
                            id = R.id.selectionBar
                            orientation = android.widget.LinearLayout.HORIZONTAL
                            gravity = android.view.Gravity.CENTER_VERTICAL
                            setPadding((16 * context.resources.displayMetrics.density).toInt(), 0, (16 * context.resources.displayMetrics.density).toInt(), 0)
                            visibility = View.GONE
                        }
                        val btnCancel = TextView(context).apply {
                            id = R.id.btnCancelSelection
                            text = getString(R.string.cancel)
                            textSize = 16f
                        }
                        val spaceView = View(context)
                        val btnDel = TextView(context).apply {
                            id = R.id.btnDeleteBatch
                            text = getString(R.string.delete_selected)
                            setTextColor(android.graphics.Color.RED)
                            textSize = 16f
                        }
                        selBar.addView(btnCancel)
                        selBar.addView(spaceView, android.widget.LinearLayout.LayoutParams(0, 0, 1f))
                        selBar.addView(btnDel)

                        val pb = ProgressBar(context).apply {
                            id = R.id.progressBar
                            visibility = View.GONE
                        }

                        val searchParams = androidx.constraintlayout.widget.ConstraintLayout.LayoutParams(0, androidx.constraintlayout.widget.ConstraintLayout.LayoutParams.WRAP_CONTENT).apply {
                            topToTop = androidx.constraintlayout.widget.ConstraintLayout.LayoutParams.PARENT_ID
                            startToStart = androidx.constraintlayout.widget.ConstraintLayout.LayoutParams.PARENT_ID
                            endToEnd = androidx.constraintlayout.widget.ConstraintLayout.LayoutParams.PARENT_ID
                        }
                        val rvParams = androidx.constraintlayout.widget.ConstraintLayout.LayoutParams(0, 0).apply {
                            topToBottom = R.id.search_bar_compose
                            bottomToBottom = androidx.constraintlayout.widget.ConstraintLayout.LayoutParams.PARENT_ID
                            startToStart = androidx.constraintlayout.widget.ConstraintLayout.LayoutParams.PARENT_ID
                            endToEnd = androidx.constraintlayout.widget.ConstraintLayout.LayoutParams.PARENT_ID
                        }
                        val selParams = androidx.constraintlayout.widget.ConstraintLayout.LayoutParams(androidx.constraintlayout.widget.ConstraintLayout.LayoutParams.MATCH_PARENT, (64 * context.resources.displayMetrics.density).toInt()).apply {
                            bottomToBottom = androidx.constraintlayout.widget.ConstraintLayout.LayoutParams.PARENT_ID
                            bottomMargin = (180 * context.resources.displayMetrics.density).toInt()
                        }
                        val pbParams = androidx.constraintlayout.widget.ConstraintLayout.LayoutParams(androidx.constraintlayout.widget.ConstraintLayout.LayoutParams.WRAP_CONTENT, androidx.constraintlayout.widget.ConstraintLayout.LayoutParams.WRAP_CONTENT).apply {
                            topToTop = androidx.constraintlayout.widget.ConstraintLayout.LayoutParams.PARENT_ID
                            bottomToBottom = androidx.constraintlayout.widget.ConstraintLayout.LayoutParams.PARENT_ID
                            startToStart = androidx.constraintlayout.widget.ConstraintLayout.LayoutParams.PARENT_ID
                            endToEnd = androidx.constraintlayout.widget.ConstraintLayout.LayoutParams.PARENT_ID
                        }

                        constraint.addView(searchCompose, searchParams)
                        constraint.addView(rv, rvParams)
                        constraint.addView(selBar, selParams)
                        constraint.addView(pb, pbParams)

                        frameRoot.addView(constraint, android.widget.FrameLayout.LayoutParams(android.widget.FrameLayout.LayoutParams.MATCH_PARENT, android.widget.FrameLayout.LayoutParams.MATCH_PARENT))
                        swipeBack.addView(frameRoot, android.widget.FrameLayout.LayoutParams(android.widget.FrameLayout.LayoutParams.MATCH_PARENT, android.widget.FrameLayout.LayoutParams.MATCH_PARENT))

                        recyclerView = rv
                        progressBar = pb
                        selectionBar = selBar
                        btnDeleteBatch = btnDel
                        btnCancelSelection = btnCancel

                        btnCancelSelection.setOnClickListener { adapter.setSelectionMode(enabled = false) }
                        btnDeleteBatch.setOnClickListener {
                            val selectedItems = adapter.getSelectedItems()
                            if (selectedItems.isNotEmpty()) showBatchDeleteConfirmation(selectedItems)
                        }

                        listContainer = constraint

                        ViewCompat.setOnApplyWindowInsetsListener(constraint) { v, insets ->
                            val systemBars = insets.getInsets(WindowInsetsCompat.Type.systemBars())
                            statusTopInsetPx = systemBars.top
                            // 标题 83 + 搜索胶囊 58（专辑页不显示胶囊，靠 albumMode 自行全幅布局）
                            val headerPx = (HoneyBead.headerHeight.value * context.resources.displayMetrics.density).toInt()
                            v.setPadding(0, systemBars.top + headerPx, 0, 0)
                            insets
                        }

                        syncBackground()
                        setupRecyclerView()
                        loadPrefs()
                        initApiService()

                        val artistId = arguments?.getString("artist_id")
                        val artistName = arguments?.getString("artist_name")
                        val targetItemId = arguments?.getString("target_item_id")
                        val albumId = arguments?.getString("album_id")
                        val albumName = arguments?.getString("album_name")

                        (activity as? HomeActivity)?.findViewById<View>(R.id.bottom_container)?.visibility = View.VISIBLE

                        val fragments = parentFragmentManager.fragments
                        val myIndex = fragments.indexOf(this@LibraryFragment)
                        val prevFragment = if (myIndex > 0) fragments[myIndex - 1] else if (fragments.size >= 2) fragments[fragments.size - 2] else null

                        swipeBack.setOnDragPxListener { px ->
                            backDragPx.floatValue = px.toFloat()
                        }
                        if (prevFragment != null && (parentFragmentManager.backStackEntryCount > 0 || artistId != null || targetItemId != null)) {
                            swipeBack.setPreviousView(prevFragment.view)
                            swipeBack.setOnSwipeBackListener {
                                requireActivity().onBackPressedDispatcher.onBackPressed()
                            }
                        }

                        if (targetItemId != null) {
                            locateAndLoadParent(targetItemId)
                        } else if (albumId != null) {
                            // 从播放页点「歌手 - 专辑」进来：直接落在这张专辑的专辑页
                            loadItems(albumId, albumName ?: "专辑")
                        } else if (artistId != null) {
                            loadItems(artistId, artistName ?: "层级")
                        } else {
                            loadItems(null, "音乐库")
                        }

                        swipeBack
                    },
                    modifier = Modifier.fillMaxSize(),
                )

                // 3. 页头 / 专辑页：同样跟着整页一起右移，拖动时不会只剩它钉在原地
                androidx.compose.foundation.layout.Box(
                    modifier = Modifier.fillMaxSize().then(pageShift),
                ) {
                // 3. 专辑模式：这一层只有曲目（最后一个文件夹）时，整页换成「单张专辑播放详情」
                if (albumMode.value) {
                    AlbumDetailScreen(
                        title = headerTitle.value,
                        path = albumPath.value,
                        artist = albumArtist.value,
                        tracks = albumTracks.value,
                        coverUrls = albumCoverUrls.value,
                        isDark = fgIsDark,
                        playingMediaId = playingMediaId.value,
                        isPlaying = playingIsPlaying.value,
                        onBack = { requireActivity().onBackPressedDispatcher.onBackPressed() },
                        onPlayAll = { playAlbumFrom(0, shuffle = false) },
                        onShuffle = { playAlbumFrom(0, shuffle = true) },
                        onTrackClick = { index -> playAlbumFrom(index, shuffle = false) },
                        onTrackDelete = { item -> showDeleteConfirmation(item) },
                    )
                } else {
                    // 4. 文件夹模式：Honey Bead 页头（标题随当前层级变化），墨环是搜索键
                    val headerCollapseAnim = androidx.compose.animation.core.animateFloatAsState(
                        targetValue = headerCollapse.fraction,
                        animationSpec = androidx.compose.animation.core.spring(
                            dampingRatio = 0.88f,
                            stiffness = 480f,
                        ),
                        label = "headerCollapse",
                    )
                    // 页头收缩时把列表容器顶部留白真的压矮（66dp → 44dp），顶部空白变小
                    val collapseValue = headerCollapseAnim.value
                    androidx.compose.runtime.SideEffect {
                        listContainer?.applyCollapsingHeaderInset(statusTopInsetPx, collapseValue)
                    }
                    HoneyScreenHeader(
                        title = headerTitle.value,
                        isDark = fgIsDark,
                        collapse = headerCollapseAnim.value,
                        onRecordClick = {
                            (activity as? HomeActivity)?.replaceFragment(SearchFragment(), "Search")
                        },
                    )
                }

                // 专辑模式下把底下的 RecyclerView 收起来，避免它继续吃触摸
                androidx.compose.runtime.LaunchedEffect(albumMode.value) {
                    if (::recyclerView.isInitialized) {
                        recyclerView.visibility = if (albumMode.value) View.GONE else View.VISIBLE
                    }
                }
                }

                // 删除确认：液态玻璃弹窗，玻璃采样的就是这一页（列表 + 渐变）
                }

                GlassConfirmDialog(
                    request = confirmRequest.value,
                    isDark = homeActivity?.isAppDark() ?: false,
                    backdrop = libraryBackdrop,
                    onDismiss = { confirmRequest.value = null },
                )
            }
        }
        return composeView
    }

    private fun locateAndLoadParent(itemId: String) {
        val service = apiService ?: return
        lifecycleScope.launch {
            progressBar.visibility = View.VISIBLE
            try {
                // 1. 获取歌曲详情以拿到 ParentId
                val item = service.getItem(userId, itemId, authHeader)
                val parentId = item.ParentId
                if (parentId != null) {
                    // 2. 加载父文件夹内容
                    loadItems(parentId, "所在目录")
                } else {
                    loadItems(null, "音乐库")
                }
            } catch (_: Exception) {
                loadItems(null, "音乐库")
            } finally {
                progressBar.visibility = View.GONE
            }
        }
    }

    private val playerListener = object : Player.Listener {
        override fun onMediaItemTransition(mediaItem: MediaItem?, reason: Int) {
            updatePlaybackState(mediaItem)
            syncBackground()
        }
        override fun onPositionDiscontinuity(oldPosition: Player.PositionInfo, newPosition: Player.PositionInfo, reason: Int) {
            updatePlaybackState((activity as? HomeActivity)?.mediaController?.currentMediaItem)
        }
        override fun onIsPlayingChanged(isPlaying: Boolean) {
            playingIsPlaying.value = isPlaying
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

        val isTabletLand = (resources.configuration.smallestScreenWidthDp >= 600) &&
                          (resources.configuration.orientation == android.content.res.Configuration.ORIENTATION_LANDSCAPE)
        
        if (isTabletLand) {
            ivFragmentBackground.visibility = View.GONE
            return
        }

        val activityBg = homeActivity?.findViewById<android.widget.ImageView>(R.id.ivBlurBackground)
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

    private fun updatePlaybackState(mediaItem: MediaItem?) {
        playingMediaId.value = mediaItem?.mediaId
        playingIsPlaying.value = (activity as? HomeActivity)?.mediaController?.isPlaying == true
        if (!::adapter.isInitialized) return
        val extras = mediaItem?.mediaMetadata?.extras
        val albumId = extras?.getString("album_id")
        val path = extras?.getString("path")
        adapter.setCurrentMediaId(mediaItem?.mediaId, albumId, path)
    }

    override fun onStart() {
        super.onStart()
        val controller = (activity as? HomeActivity)?.mediaController
        controller?.let { 
            it.addListener(playerListener)
            updatePlaybackState(it.currentMediaItem)
        }
    }

    override fun onStop() {
        super.onStop()
        (activity as? HomeActivity)?.mediaController?.removeListener(playerListener)
    }

    private fun setupRecyclerView() {
        adapter = LibraryAdapter(
            onItemClick = { item ->
                if (item.Id == "BACK_FOLDER") {
                    parentFragmentManager.popBackStack()
                    return@LibraryAdapter
                }
                if (item.IsFolder) {
                    val fragment = LibraryFragment().apply {
                        arguments = Bundle().apply {
                            putString("artist_id", item.Id)
                            putString("artist_name", item.Name)
                            // 目录路径逐层累加，专辑页那行小字不用文件夹名冒充专辑名
                            putString(
                                "folder_path",
                                listOf(folderPath.ifBlank { "音乐库" }, item.Name).joinToString(" / "),
                            )
                        }
                    }
                    (activity as? HomeActivity)?.replaceFragment(fragment, "Library_${item.Id}")
                } else {
                    playMusic(item)
                }
            },
            onItemDelete = { item ->
                showDeleteConfirmation(item)
            },
            backdropProvider = { fragmentBackdrop },
        ) { enabled ->
            selectionBar.visibility = if (enabled) View.VISIBLE else View.GONE
        }
        
        recyclerView.layoutManager = LinearLayoutManager(context)
        recyclerView.adapter = adapter
        recyclerView.bindCollapsingHeader(headerCollapse)
    }

    private fun showBatchDeleteConfirmation(items: List<EmbyItem>) {
        confirmRequest.value = ConfirmRequest(
            title = getString(R.string.confirm_delete),
            message = getString(R.string.batch_delete_msg, items.size),
        ) { performBatchDelete(items) }
    }

    private fun performBatchDelete(items: List<EmbyItem>) {
        val service = apiService ?: return
        lifecycleScope.launch {
            progressBar.visibility = View.VISIBLE
            var successCount = 0
            var failCount = 0
            for (item in items) {
                try {
                    service.deleteItem(item.Id, authHeader)
                    successCount++
                } catch (_: Exception) {
                    failCount++
                }
            }
            progressBar.visibility = View.GONE
            val msg = getString(R.string.deleted_success) + " $successCount items" + (if (failCount > 0) ", $failCount failed" else "")
            Toast.makeText(context, msg, Toast.LENGTH_SHORT).show()
            adapter.setSelectionMode(enabled = false)
            val artistId = arguments?.getString("artist_id")
            val artistName = arguments?.getString("artist_name")
            loadItems(artistId, artistName ?: "层级")
        }
    }

    private fun showDeleteConfirmation(item: EmbyItem) {
        confirmRequest.value = ConfirmRequest(
            title = getString(R.string.confirm_delete),
            message = getString(R.string.delete_msg, item.Name),
        ) { performDelete(item) }
    }

    private fun performDelete(item: EmbyItem) {
        val service = apiService ?: return
        lifecycleScope.launch {
            try {
                service.deleteItem(item.Id, authHeader)
                Toast.makeText(context, R.string.deleted_success, Toast.LENGTH_SHORT).show()
                // 刷新当前列表
                val artistId = arguments?.getString("artist_id")
                val artistName = arguments?.getString("artist_name")
                loadItems(artistId, artistName ?: "层级")
            } catch (e: Exception) {
                Toast.makeText(context, "删除失败: ${e.message}", Toast.LENGTH_SHORT).show()
                Log.e("LibraryFragment", "Delete error", e)
            }
        }
    }

    private fun loadItems(parentId: String?, title: String) {
        val service = apiService ?: return
        headerTitle.value = title
        val currentUserId = userId 
        val currentAuth = authHeader
        val cacheKey = parentId ?: "ROOT"

        // 1. 内存缓存 0ms 瞬间渲染，零转圈
        MemoryCache.libraryFoldersCache[cacheKey]?.let { cached ->
            if (cached.isNotEmpty()) {
                val ctx = context ?: return@let
                if (::adapter.isInitialized) {
                    adapter.submitList(cached, ctx)
                }
                if (::progressBar.isInitialized) progressBar.visibility = View.GONE
            }
        }

        if (MemoryCache.libraryFoldersCache[cacheKey].isNullOrEmpty() && ::progressBar.isInitialized) {
            progressBar.visibility = View.VISIBLE
        }

        lifecycleScope.launch {
            try {
                val response = if (parentId == null) {
                    val views = service.getUserViews(currentUserId, currentAuth)
                    val musicLibrary = views.Items.find { it.CollectionType.equals("music", ignoreCase = true) }
                    if (musicLibrary != null) {
                        service.getItems(
                            userId = currentUserId,
                            parentId = musicLibrary.Id,
                            recursive = false,
                            auth = currentAuth,
                            includeItemTypes = "Audio,Folder,MusicAlbum,MusicArtist,CollectionFolder",
                            fields = EmbyApiService.DEFAULT_FIELDS,
                            sortBy = "IsFolder,SortName",
                            sortOrder = "Ascending",
                        )
                    } else {
                        views
                    }
                } else {
                    service.getItems(
                        userId = currentUserId, 
                        parentId = parentId, 
                        recursive = false, 
                        auth = currentAuth,
                        includeItemTypes = "Audio,Folder,MusicAlbum,MusicArtist,CollectionFolder",
                        fields = EmbyApiService.DEFAULT_FIELDS,
                        sortBy = "IsFolder,SortName",
                        sortOrder = "Ascending",
                    )
                }

                val filteredItems = response.Items.filter { item ->
                    if (item.Name == "Artwork") return@filter false
                    if (item.IsFolder && (item.Type != "MusicArtist") && ((item.RecursiveItemCount ?: 0) <= 0) && ((item.ChildCount ?: 0) <= 0)) {
                        return@filter false
                    }
                    true
                }

                val folders = filteredItems.filter { it.IsFolder || (it.Type != "Audio") }
                val music = filteredItems.asSequence().filter { !it.IsFolder && (it.Type == "Audio") }
                    .sortedWith(
                        compareBy<EmbyItem> { it.ParentIndexNumber ?: 0 }
                            .thenBy { it.IndexNumber ?: 0 }
                            .thenBy(String.CASE_INSENSITIVE_ORDER) { it.SortName ?: it.Name },
                    ).toList()

                val sortedItems = folders + music

                // 最后一个文件夹：里面只剩曲目 → 整页切换成「单张专辑播放详情」
                currentParentId = parentId
                currentParentKey = cacheKey
                val isAlbumLevel = folders.isEmpty() && music.isNotEmpty()
                albumMode.value = isAlbumLevel
                albumTracks.value = if (isAlbumLevel) music else emptyList()

                // 标题：文件夹层沿用文件夹名；进了专辑层，只有整层曲目都属于同一张专辑时才用 tag 里的专辑名。
                // 像「单曲-华语」这种 23 首来自 23 张专辑的文件夹，硬用第一首的专辑名会误导，仍显示文件夹名。
                val albumNames = music.mapNotNull { it.Album?.takeIf { name -> name.isNotBlank() } }.distinct()
                val sharedAlbumName = albumNames.singleOrNull()
                if (isAlbumLevel) {
                    if (!sharedAlbumName.isNullOrBlank()) headerTitle.value = sharedAlbumName
                    // 文件夹路径挪到下面那行小字，不用来冒充专辑名
                    albumPath.value = folderPath
                } else {
                    albumPath.value = ""
                }

                albumArtist.value = music.firstOrNull()?.let { first ->
                    first.AlbumArtist
                        ?: first.Artists?.firstOrNull()
                        ?: ""
                } ?: ""

                // 封面候选：曲目自带专辑图 → 文件夹主图，逐个尝试
                albumCoverUrls.value = if (isAlbumLevel) {
                    val candidates = mutableListOf<String>()
                    music.forEach { track ->
                        track.primaryImageUrl(serverUrl, accessToken, 600)?.let { if (!candidates.contains(it)) candidates.add(it) }
                        if (candidates.size >= 3) return@forEach
                    }
                    parentId?.let {
                        candidates.add("${serverUrl.trimEnd('/')}/emby/Items/$it/Images/Primary?MaxWidth=600&api_key=$accessToken")
                    }
                    candidates
                } else emptyList()

                var showBackFolder = false
                if (parentId != null && !isAlbumLevel) {
                    val views = service.getUserViews(userId, authHeader)
                    val musicLibrary = views.Items.find { it.CollectionType == "music" }
                    if ((musicLibrary != null) && (parentId != musicLibrary.Id)) {
                        showBackFolder = true
                    }
                }

                val finalItems = if (showBackFolder) {
                    val parentItem = EmbyItem(
                        Id = "BACK_FOLDER",
                        Name = title,
                        Type = "Folder",
                        IsFolder = true,
                    )
                    listOf(parentItem) + sortedItems
                } else {
                    sortedItems
                }

                MemoryCache.libraryFoldersCache[cacheKey] = finalItems
                
                val ctx = context ?: return@launch
                if (!::adapter.isInitialized) return@launch
                adapter.submitList(finalItems, ctx)
            } catch (_: Exception) {
            } finally {
                if (::progressBar.isInitialized) progressBar.visibility = View.GONE
            }
        }
    }

    private fun playMusic(item: EmbyItem) {
        val controller = (activity as? HomeActivity)?.mediaController ?: return
        
        // 备份当前模式
        val currentRepeatMode = controller.repeatMode
        val currentShuffleMode = controller.shuffleModeEnabled

        val currentMediaItem = controller.currentMediaItem
        val currentId = currentMediaItem?.mediaId
        val isSameSong = item.Id == currentId
        
        if (isSameSong) {
            controller.play()
        } else {
            // 构建一个只包含当前歌曲的列表，然后通过 updatePlaylistByMode 自动拉取同文件夹列表
            val mediaItem = MediaItemUtils.buildMediaItem(requireContext(), item, serverUrl, accessToken, userId)
            controller.setMediaItem(mediaItem)
            
            controller.prepare()
            controller.play()

            // 无论当前模式是什么，都根据当前模式更新为同文件夹或随机列表
            (activity as? HomeActivity)?.updatePlaylistByMode(controller.shuffleModeEnabled)
        }

        // 核心修正：在 Media3 更新列表后，强制写回之前的播放模式，防止其重置为列表循环
        controller.repeatMode = currentRepeatMode
        controller.shuffleModeEnabled = currentShuffleMode

        (activity as? HomeActivity)?.showPlayer()
    }

    /** 专辑页播放入口：按整张专辑的顺序（或随机）播放，队列沿用 updatePlaylistByMode 的同文件夹逻辑 */
    private fun playAlbumFrom(index: Int, shuffle: Boolean) {
        val controller = (activity as? HomeActivity)?.mediaController ?: return
        val tracks = albumTracks.value
        if (tracks.isEmpty()) return

        val target = tracks.getOrNull(index) ?: tracks.first()
        val mediaItem = MediaItemUtils.buildMediaItem(requireContext(), target, serverUrl, accessToken, userId)
        controller.setMediaItem(mediaItem)
        controller.prepare()
        controller.play()

        (activity as? HomeActivity)?.updatePlaylistByMode(shuffle)
        controller.shuffleModeEnabled = shuffle
        controller.repeatMode = androidx.media3.common.Player.REPEAT_MODE_ALL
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

    companion object {
        fun newInstance(parentId: String, title: String): LibraryFragment {
            return LibraryFragment().apply {
                arguments = Bundle().apply {
                    putString("parent_id", parentId)
                    putString("title", title)
                }
            }
        }
    }
}
