package com.kuangru52.embysic

import android.content.Intent
import android.content.res.Configuration
import android.os.Build
import android.os.Bundle
import android.util.Log
import android.view.LayoutInflater
import android.view.View
import android.view.ViewGroup
import android.widget.FrameLayout
import android.widget.ImageView
import android.widget.ProgressBar
import android.widget.Toast
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.Box
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.ComposeView
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.viewinterop.AndroidView
import com.kyant.backdrop.backdrops.layerBackdrop
import androidx.core.graphics.drawable.toDrawable
import androidx.core.view.ViewCompat
import androidx.core.view.WindowInsetsCompat
import androidx.fragment.app.Fragment
import androidx.lifecycle.lifecycleScope
import androidx.media3.common.MediaItem
import androidx.media3.common.Player
import androidx.media3.common.util.UnstableApi
import androidx.recyclerview.widget.LinearLayoutManager
import androidx.recyclerview.widget.RecyclerView
import coil.load
import kotlinx.coroutines.launch

@UnstableApi
class RecentFragment : Fragment() {

    override fun onCreateAnimation(transit: Int, enter: Boolean, nextAnim: Int): android.view.animation.Animation? {
        if ((activity as? HomeActivity)?.isSwipingBack == true) {
            return object : android.view.animation.Animation() {}.apply { duration = 0 }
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

    private var adapter = LibraryAdapter(
        onItemClick = { item -> handleItemClick(item) },
        onItemDoubleClick = { item -> handleItemDoubleClick(item) },
        onItemDelete = { item -> confirmDelete(item) },
    )

    private var apiService: EmbyApiService? = null
    private var serverUrl: String = ""
    private var accessToken: String = ""
    private var userId: String = ""

    private val authHeader: String
        get() {
            val ctx = context ?: return ""
            return "MediaBrowser Client=\"Embysic\", Device=\"${MediaItemUtils.getDeviceName(ctx)}\", DeviceId=\"${MediaItemUtils.getDeviceId(ctx)}\", Version=\"${BuildConfig.VERSION_NAME}\", Token=\"$accessToken\""
        }

    private var fragmentBackdrop: com.kyant.backdrop.backdrops.LayerBackdrop? = null
    // 删除确认弹窗挂在页面 Compose 树里，好让液态玻璃能采样到页面本身
    private val confirmRequest = androidx.compose.runtime.mutableStateOf<ConfirmRequest?>(null)

    // 列表滚动联动页头收缩
    private val headerCollapse = CollapsingHeaderState()

    // 列表容器与状态栏高度：页头收缩要直接改这个容器的顶部留白
    private var listContainer: android.view.View? = null
    private var statusTopInsetPx = 0

    override fun onCreateView(inflater: LayoutInflater, container: ViewGroup?, savedInstanceState: Bundle?): View {
        val composeView = ComposeView(requireContext())
        composeView.setContent {
            val recentBackdrop = com.kyant.backdrop.backdrops.rememberLayerBackdrop()
            fragmentBackdrop = recentBackdrop
            val context = androidx.compose.ui.platform.LocalContext.current
            val homeActivity = androidx.compose.runtime.remember(context) { context.findHomeActivity() }

            androidx.compose.runtime.SideEffect {
                homeActivity?.wallpaperBackdrop = recentBackdrop
                homeActivity?.homeBackdrop = recentBackdrop
            }

            // 整页内容录进同一个 backdrop 层，供底部迷你播放条的液态玻璃取景
            // 外层 Box 不录：删除弹窗要放在录制层外面，否则玻璃会采到自己
            Box(modifier = Modifier.fillMaxSize()) {
            Box(modifier = Modifier.fillMaxSize().layerBackdrop(recentBackdrop)) {
                val fgIsDark = homeActivity?.isAppDark() ?: false

                // 0. Honey Bead 底色光晕（无壁纸模式下作为页面底）
                HoneyGlowBackdrop(isDark = fgIsDark, modifier = Modifier.fillMaxSize())

                // 1. 全屏壁纸底层（无壁纸模式下 GONE）
                AndroidView(
                    factory = { ctx ->
                        ImageView(ctx).apply {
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
                    modifier = Modifier.fillMaxSize(),
                )

                // 1.5 Honey Bead 顶部光洗：压在壁纸之上，让页头始终是蜂蜜色
                HoneyGlowWash(isDark = fgIsDark, modifier = Modifier.fillMaxSize())

                // 2. 前景 Interaction 层：RecyclerView 列表与 ProgressBar
                AndroidView(
                    factory = { ctx ->
                        val root = FrameLayout(ctx).apply { id = R.id.fragment_recent_root }
                        val contentContainer = FrameLayout(ctx).apply {
                            layoutParams = FrameLayout.LayoutParams(
                                FrameLayout.LayoutParams.MATCH_PARENT,
                                FrameLayout.LayoutParams.MATCH_PARENT,
                            )
                        }
                        val rv = RecyclerView(ctx).apply {
                            id = R.id.rvRecent
                            setPadding(0, 0, 0, (170 * ctx.resources.displayMetrics.density).toInt())
                            clipToPadding = false
                            layoutParams = FrameLayout.LayoutParams(
                                FrameLayout.LayoutParams.MATCH_PARENT,
                                FrameLayout.LayoutParams.MATCH_PARENT,
                            )
                        }
                        val pb = ProgressBar(ctx).apply {
                            id = R.id.progressBar
                            visibility = View.GONE
                            layoutParams = FrameLayout.LayoutParams(
                                FrameLayout.LayoutParams.WRAP_CONTENT,
                                FrameLayout.LayoutParams.WRAP_CONTENT,
                                android.view.Gravity.CENTER,
                            )
                        }

                        contentContainer.addView(rv)
                        contentContainer.addView(pb)
                        root.addView(contentContainer)
                        listContainer = contentContainer

                        ViewCompat.setOnApplyWindowInsetsListener(contentContainer) { v, insets ->
                            val systemBars = insets.getInsets(WindowInsetsCompat.Type.systemBars())
                            statusTopInsetPx = systemBars.top
                            // 标题 83：搜索胶囊已撤，只在页头留一个搜索键
                            val headerPx = (HoneyBead.headerHeight.value * ctx.resources.displayMetrics.density).toInt()
                            v.setPadding(0, systemBars.top + headerPx, 0, 0)
                            insets
                        }

                        recyclerView = rv
                        progressBar = pb

                        setupRecyclerView()
                        loadPrefs()
                        initApiService()
                        loadRecentItems()

                        root
                    },
                    modifier = Modifier.fillMaxSize(),
                )

                // 3. Honey Bead 头部：墨环即搜索键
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
                    title = "最近播放",
                    isDark = fgIsDark,
                    collapse = headerCollapseAnim.value,
                    onRecordClick = {
                        (activity as? HomeActivity)?.replaceFragment(SearchFragment(), "Search")
                    },
                )

                // 4. 删除确认：液态玻璃弹窗，玻璃采样的是这一页自己
            }

            GlassConfirmDialog(
                request = confirmRequest.value,
                isDark = homeActivity?.isAppDark() ?: false,
                backdrop = recentBackdrop,
                onDismiss = { confirmRequest.value = null },
            )
            }
        }
        return composeView
    }

    private val playerListener = object : Player.Listener {
        override fun onMediaItemTransition(mediaItem: MediaItem?, reason: Int) {
            updatePlaybackState(mediaItem)
            syncBackground()
        }
        override fun onPositionDiscontinuity(oldPosition: Player.PositionInfo, newPosition: Player.PositionInfo, reason: Int) {
            updatePlaybackState((activity as? HomeActivity)?.mediaController?.currentMediaItem)
        }
    }

    internal fun syncBackground() {
        if (!isAdded || !::ivFragmentBackground.isInitialized) return

        val homeActivity = activity as? HomeActivity
        if (WallpaperManager.getMode(requireContext()) == "none") {
            // Honey Bead：无壁纸模式直接让底层的 HoneyGlowBackdrop 露出来
            ivFragmentBackground.visibility = View.GONE
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
                ivFragmentBackground.setRenderEffect(null)
            }
            return
        }

        val isTabletLandscape = ((resources.configuration.screenLayout and Configuration.SCREENLAYOUT_SIZE_MASK) >= Configuration.SCREENLAYOUT_SIZE_LARGE)
                && (resources.configuration.orientation == Configuration.ORIENTATION_LANDSCAPE)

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

    private fun updatePlaybackState(mediaItem: MediaItem?) {
        val currentMediaId = mediaItem?.mediaId?.split("_")?.firstOrNull() ?: mediaItem?.mediaId
        val currentAlbumId = mediaItem?.mediaMetadata?.extras?.getString("album_id")
        val currentPath = mediaItem?.mediaMetadata?.extras?.getString("path")
        adapter.setCurrentMediaId(currentMediaId, currentAlbumId, currentPath)
    }

    private fun loadPrefs() {
        val prefs = context?.getSharedPreferences("embysic_prefs", android.content.Context.MODE_PRIVATE) ?: return
        serverUrl = prefs.getString("server_url", "") ?: ""
        accessToken = prefs.getString("access_token", "") ?: ""
        userId = prefs.getString("user_id", "") ?: ""
    }

    private fun initApiService() {
        val ctx = context ?: return
        apiService = RetrofitClient.getEmbyApiService(ctx)
    }

    private fun setupRecyclerView() {
        adapter = LibraryAdapter(
            onItemClick = { item -> handleItemClick(item) },
            onItemDoubleClick = { item -> handleItemDoubleClick(item) },
            onItemDelete = { item -> confirmDelete(item) },
            backdropProvider = { fragmentBackdrop },
        )
        recyclerView.layoutManager = LinearLayoutManager(context)
        recyclerView.adapter = adapter
        recyclerView.bindCollapsingHeader(headerCollapse)
    }

    private fun handleItemClick(item: EmbyItem) {
        if (item.IsFolder) {
            (activity as? HomeActivity)?.replaceFragment(
                LibraryFragment.newInstance(item.Id, item.Name),
                "Library_${item.Id}",
            )
        } else {
            playSong(item)
        }
    }

    private fun handleItemDoubleClick(item: EmbyItem) {
        if (!item.IsFolder) {
            val ctx = context ?: return
            val controller = (activity as? HomeActivity)?.mediaController ?: return
            controller.clearMediaItems()
            val mediaItem = MediaItemUtils.buildMediaItem(ctx, item, serverUrl, accessToken, userId)
            controller.setMediaItem(mediaItem)
            controller.prepare()
            controller.play()
            (activity as? HomeActivity)?.showPlayer()
            Toast.makeText(ctx, "已清空队列并播放：${item.Name}", Toast.LENGTH_SHORT).show()
        }
    }

    private fun playSong(item: EmbyItem) {
        val ctx = context ?: return
        val controller = (activity as? HomeActivity)?.mediaController ?: return
        val items = adapter.items.filter { !it.IsFolder }
        val startIndex = items.indexOfFirst { it.Id == item.Id }

        if (startIndex != -1) {
            val mediaItems = items.map { MediaItemUtils.buildMediaItem(ctx, it, serverUrl, accessToken, userId) }
            controller.setMediaItems(mediaItems, startIndex, 0)
            controller.prepare()
            controller.play()
        } else {
            val mediaItem = MediaItemUtils.buildMediaItem(ctx, item, serverUrl, accessToken, userId)
            controller.setMediaItem(mediaItem)
            controller.prepare()
            controller.play()
        }
        (activity as? HomeActivity)?.showPlayer()
    }

    private fun loadRecentItems() {
        if (userId.isEmpty() || accessToken.isEmpty()) return

        // 1. 零延迟优先渲染内存数据 (0ms，瞬间呈现，零转圈)
        MemoryCache.recentItems?.let { cached ->
            if (cached.isNotEmpty()) {
                val ctx = context ?: return@let
                adapter.submitList(cached, ctx)
                if (::progressBar.isInitialized) progressBar.visibility = View.GONE
            }
        }

        if (MemoryCache.recentItems.isNullOrEmpty() && ::progressBar.isInitialized) {
            progressBar.visibility = View.VISIBLE
        }

        lifecycleScope.launch {
            try {
                val response = apiService?.getRecentlyPlayedItems(userId = userId, limit = 50, auth = authHeader)
                val items = response?.Items ?: emptyList()
                MemoryCache.recentItems = items
                val ctx = context ?: return@launch
                adapter.submitList(items, ctx)
                updatePlaybackState((activity as? HomeActivity)?.mediaController?.currentMediaItem)
            } catch (e: Exception) {
                Log.e("RecentFragment", "Error loading recent items", e)
            } finally {
                if (::progressBar.isInitialized) progressBar.visibility = View.GONE
            }
        }
    }

    private fun confirmDelete(item: EmbyItem) {
        confirmRequest.value = ConfirmRequest(
            title = "确认删除",
            message = "确定要从媒体库中永久删除 \"${item.Name}\" 吗？此操作不可恢复。",
        ) { deleteItem(item) }
    }

    private fun deleteItem(item: EmbyItem) {
        val service = apiService ?: return
        lifecycleScope.launch {
            try {
                service.deleteItem(item.Id, authHeader)
                Toast.makeText(context, "已删除: ${item.Name}", Toast.LENGTH_SHORT).show()
                loadRecentItems()
            } catch (e: Exception) {
                Log.e("RecentFragment", "Error deleting item", e)
                Toast.makeText(context, "删除失败: ${e.message}", Toast.LENGTH_SHORT).show()
            }
        }
    }

    override fun onResume() {
        super.onResume()
        (activity as? HomeActivity)?.mediaController?.addListener(playerListener)
        updatePlaybackState((activity as? HomeActivity)?.mediaController?.currentMediaItem)
        syncBackground()
    }

    override fun onPause() {
        (activity as? HomeActivity)?.mediaController?.removeListener(playerListener)
        super.onPause()
    }
}
