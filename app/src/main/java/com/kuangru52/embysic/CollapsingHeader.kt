package com.kuangru52.embysic

import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.setValue
import androidx.recyclerview.widget.RecyclerView

/**
 * 列表滚动与 Honey Bead 页头联动的收缩状态。
 *
 * fraction: 0 = 页头完全露出，1 = 页头完全收起（隐藏）。
 * 按滚动方向走：往上滑就把页头收掉、空出的高度还给列表；往下滑再放出来。
 * 只要回到列表顶部，一律强制展开，避免停在半隐藏状态。
 */
class CollapsingHeaderState(private val travelDp: Float = 48f) {

    var fraction by mutableFloatStateOf(0f)
        private set

    fun update(scrollOffsetPx: Int, dy: Int, density: Float) {
        if (scrollOffsetPx <= 0) {
            fraction = 0f
            return
        }
        val travel = (travelDp * density).coerceAtLeast(1f)
        fraction = (fraction + dy / travel).coerceIn(0f, 1f)
    }
}

/** 让一个列表页的 RecyclerView 驱动页头收缩动画。 */
fun RecyclerView.bindCollapsingHeader(state: CollapsingHeaderState) {
    addOnScrollListener(object : RecyclerView.OnScrollListener() {
        override fun onScrolled(recyclerView: RecyclerView, dx: Int, dy: Int) {
            state.update(
                recyclerView.computeVerticalScrollOffset(),
                dy,
                resources.displayMetrics.density,
            )
        }
    })
}

/**
 * 把页头收缩量落到列表容器的顶部留白上：完整态 66dp，收到底 0dp。
 * 这样页头藏起来以后列表直接顶到状态栏下沿，而不是留一条空白。
 */
fun android.view.View.applyCollapsingHeaderInset(
    statusTopPx: Int,
    collapse: Float,
    expandedDp: Float = 66f,
) {
    val density = resources.displayMetrics.density
    val top = statusTopPx + ((expandedDp * (1f - collapse.coerceIn(0f, 1f))) * density).toInt()
    if (paddingTop != top) setPadding(paddingLeft, top, paddingRight, paddingBottom)
}