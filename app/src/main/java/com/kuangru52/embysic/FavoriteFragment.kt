package com.kuangru52.embysic

import android.content.Intent
import android.content.res.Configuration
import android.os.Build
import android.os.Bundle
import android.util.Log
import android.view.LayoutInflater
import android.view.View
import android.view.ViewGroup
import android.view.animation.Animation
import android.widget.FrameLayout
import android.widget.ProgressBar
import android.widget.Toast
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.ComposeView
import androidx.compose.ui.res.stringResource
import androidx.core.graphics.drawable.toDrawable
import androidx.core.view.ViewCompat
import androidx.core.view.WindowInsetsCompat
import com.kyant.backdrop.backdrops.layerBackdrop
import androidx.fragment.app.Fragment
import androidx.lifecycle.lifecycleScope
import androidx.media3.common.MediaItem
import androidx.media3.common.util.UnstableApi
import androidx.recyclerview.widget.LinearLayoutManager
import androidx.recyclerview.widget.RecyclerView
import coil.load
import kotlinx.coroutines.launch

@UnstableApi
class FavoriteFragment : Fragment() {

    private companion object {
        // 收藏列表每次拉取的条数
        const val PAGE_SIZE = 100
    }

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

    private lateinit var recyclerView: RecyclerView

    // 列表滚动联动页头收缩
    private val headerCollapse = CollapsingHeaderState()

    // 列表容器与状态栏高度：页头收缩要直接改这个容器的顶部留白
    private var listContainer: android.view.View? = null
    private var statusTopInsetPx = 0
    private lateinit var progressBar: ProgressBar
    private lateinit var adapter: LibraryAdapter
    private var apiService: EmbyApiService? = null

    // 分页状态
    private var loadedItems: List<EmbyItem> = emptyList()
    private var isLoadingMore = false
    private var hasMore = true
    
    private var serverUrl: String = ""
    private var accessToken: String = ""
    private var userId: String = ""

    private val authHeader: String
        get() {
            val ctx = context ?: return ""
            return "MediaBrowser Client=\"Embysic\", Device=\"${MediaItemUtils.getDeviceId(ctx)}\", DeviceId=\"${MediaItemUtils.getDeviceId(ctx)}\", Version=\"${BuildConfig.VERSION_NAME}\", Token=\"$accessToken\""
        }

    private var fragmentBackdrop: com.kyant.backdrop.backdrops.LayerBackdrop? = null

    override fun onCreateView(inflater: LayoutInflater, container: ViewGroup?, savedInstanceState: Bundle?): View {
        val composeView = ComposeView(requireContext())
        composeView.setContent {
            val favoriteBackdrop = com.kyant.backdrop.backdrops.rememberLayerBackdrop()
            fragmentBackdrop = favoriteBackdrop
            val context = androidx.compose.ui.platform.LocalContext.current
            val homeActivity = androidx.compose.runtime.remember(context) { context.findHomeActivity() }

            androidx.compose.runtime.SideEffect {
                homeActivity?.homeBackdrop = favoriteBackdrop
            }

            androidx.compose.foundation.layout.Box(
                modifier = Modifier.fillMaxSize().layerBackdrop(favoriteBackdrop),
            ) {
                val fgIsDark = homeActivity?.isAppDark() ?: false

                // 0. Honey Bead 底色光晕
                HoneyGlowBackdrop(isDark = fgIsDark, modifier = Modifier.fillMaxSize())

                // 1.5 Honey Bead 顶部光洗
                HoneyGlowWash(isDark = fgIsDark, modifier = Modifier.fillMaxSize())

                // 2. 页面交互层 (RecyclerView + ProgressBar)
                androidx.compose.ui.viewinterop.AndroidView(
                    factory = { ctx ->
                        val root = FrameLayout(ctx).apply {
                            id = R.id.fragment_recent_root
                        }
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
                            val headerPx = (HoneyBead.headerHeight.value * ctx.resources.displayMetrics.density).toInt()
                            v.setPadding(0, systemBars.top + headerPx, 0, 0)
                            insets
                        }

                        recyclerView = rv
                        progressBar = pb

                        setupRecyclerView()
                        loadPrefs()
                        initApiService()
                        loadFavoriteItems()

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
                    title = getString(R.string.favorite_title),
                    isDark = fgIsDark,
                    collapse = headerCollapseAnim.value,
                    onRecordClick = {
                        (activity as? HomeActivity)?.replaceFragment(SearchFragment(), "Search")
                    },
                )
            }
        }
        return composeView
    }

    private val playerListener = object : androidx.media3.common.Player.Listener {
        override fun onMediaItemTransition(mediaItem: MediaItem?, reason: Int) {
            updatePlaybackState(mediaItem)
        }
        override fun onPositionDiscontinuity(oldPosition: androidx.media3.common.Player.PositionInfo, newPosition: androidx.media3.common.Player.PositionInfo, reason: Int) {
            updatePlaybackState((activity as? HomeActivity)?.mediaController?.currentMediaItem)
        }
    }

    private fun updatePlaybackState(mediaItem: MediaItem?) {
        if (!::adapter.isInitialized) return
        val mediaId = mediaItem?.mediaId
        val albumId = mediaItem?.mediaMetadata?.extras?.getString("album_id")
        val path = mediaItem?.mediaMetadata?.extras?.getString("path")
        adapter.setCurrentMediaId(mediaId, albumId, path)
    }

    private fun loadPrefs() {
        val ctx = context ?: return
        val prefs = ctx.getSharedPreferences("embysic_prefs", android.content.Context.MODE_PRIVATE)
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
            onItemClick = { item -> playMusic(item) },
            onItemDelete = { item -> removeFavorite(item) },
            backdropProvider = { fragmentBackdrop },
        )
        recyclerView.layoutManager = LinearLayoutManager(context)
        recyclerView.adapter = adapter
        recyclerView.bindCollapsingHeader(headerCollapse)
        // 滚到离底部还有 8 行时补下一页，收藏几千首也不会一次性全拉
        recyclerView.addOnScrollListener(object : RecyclerView.OnScrollListener() {
            override fun onScrolled(rv: RecyclerView, dx: Int, dy: Int) {
                if (dy <= 0 || isLoadingMore || !hasMore) return
                val lm = rv.layoutManager as? LinearLayoutManager ?: return
                if (lm.findLastVisibleItemPosition() >= loadedItems.size - 8) {
                    loadFavoritePage(append = true)
                }
            }
        })
    }

    private fun loadFavoriteItems() {
        if (userId.isEmpty() || accessToken.isEmpty()) return

        // 1. 零延迟优先渲染内存收藏数据 (0ms 瞬间呈现，零转圈)
        MemoryCache.favoriteItems?.let { cached ->
            if (cached.isNotEmpty()) {
                val ctx = context ?: return@let
                loadedItems = cached
                if (::adapter.isInitialized) {
                    adapter.submitList(cached, ctx)
                }
                if (::progressBar.isInitialized) progressBar.visibility = View.GONE
            }
        }

        if (MemoryCache.favoriteItems.isNullOrEmpty() && ::progressBar.isInitialized) {
            progressBar.visibility = View.VISIBLE
        }

        // 2. 重新拉第一页（内存里那份可能已经过期）
        loadedItems = emptyList()
        hasMore = true
        loadFavoritePage(append = false)
    }

    private fun loadFavoritePage(append: Boolean) {
        if (isLoadingMore || (!hasMore && append)) return
        isLoadingMore = true
        val requestStart = if (append) loadedItems.size else 0

        lifecycleScope.launch {
            try {
                val response = apiService?.getItems(
                    userId = userId,
                    includeItemTypes = "Audio",
                    recursive = true,
                    sortBy = "SortName",
                    filters = "IsFavorite",
                    startIndex = requestStart,
                    limit = PAGE_SIZE,
                    auth = authHeader,
                )
                val pageItems = response?.Items?.filter { it.UserData?.IsFavorite == true } ?: emptyList()
                val total = response?.TotalRecordCount ?: 0

                val merged = if (requestStart == 0) pageItems else loadedItems + pageItems
                loadedItems = merged
                hasMore = pageItems.isNotEmpty() && (total > 0 && merged.size < total || pageItems.size >= PAGE_SIZE)
                MemoryCache.favoriteItems = merged

                val ctx = context ?: return@launch
                if (!::adapter.isInitialized) return@launch
                adapter.submitList(merged, ctx)
                if (!append) {
                    updatePlaybackState((activity as? HomeActivity)?.mediaController?.currentMediaItem)
                }
            } catch (e: Exception) {
                Log.e("FavoriteFragment", "Error loading favorites", e)
            } finally {
                isLoadingMore = false
                if (!append && ::progressBar.isInitialized) progressBar.visibility = View.GONE
            }
        }
    }

    private fun playMusic(item: EmbyItem) {
        val controller = (activity as? HomeActivity)?.mediaController ?: return

        val currentMediaItem = controller.currentMediaItem
        val currentId = currentMediaItem?.mediaId

        val isSameSong = item.Id == currentId

        if (isSameSong) {
            controller.play()
        } else {
            val mediaItem = MediaItemUtils.buildMediaItem(context ?: return, item, serverUrl, accessToken, userId)
            controller.setMediaItem(mediaItem)

            controller.prepare()
            controller.play()

            (activity as? HomeActivity)?.updatePlaylistByMode(PlaybackMode.shuffle)
            PlaybackMode.applyTo(controller)
        }

        (activity as? HomeActivity)?.showPlayer()
    }

    private fun removeFavorite(item: EmbyItem) {
        val service = apiService ?: return
        lifecycleScope.launch {
            try {
                service.unmarkFavorite(userId, item.Id, authHeader)
                Toast.makeText(context, getString(R.string.unfavorited_named, item.Name), Toast.LENGTH_SHORT).show()
                loadFavoriteItems()
            } catch (e: Exception) {
                Log.e("FavoriteFragment", "Error removing favorite", e)
                Toast.makeText(context, getString(R.string.operation_failed, e.message ?: ""), Toast.LENGTH_SHORT).show()
            }
        }
    }

    override fun onResume() {
        super.onResume()
        (activity as? HomeActivity)?.mediaController?.addListener(playerListener)
        updatePlaybackState((activity as? HomeActivity)?.mediaController?.currentMediaItem)
    }

    override fun onPause() {
        (activity as? HomeActivity)?.mediaController?.removeListener(playerListener)
        super.onPause()
    }
}
