package com.kuangru52.embysic

import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.setValue
import androidx.recyclerview.widget.RecyclerView

/**
 * 列表滚动与 Honey Bead 页头联动的收缩状态。
 *
 * fraction: 0 = 完整页头，1 = 完全收缩（标题变小）。
 * 直接由「列表已滚动的绝对距离」推导，而不是累加 dy，
 * 这样刷新数据、切回页面、惯性滑动回顶部都能自然回到正确状态。
 */
class CollapsingHeaderState(private val travelDp: Float = 64f) {

    var fraction by mutableFloatStateOf(0f)
        private set

    fun update(scrollOffsetPx: Int, density: Float) {
        val max = (travelDp * density).coerceAtLeast(1f)
        fraction = (scrollOffsetPx / max).coerceIn(0f, 1f)
    }
}

/** 让一个列表页的 RecyclerView 驱动页头收缩动画。 */
fun RecyclerView.bindCollapsingHeader(state: CollapsingHeaderState) {
    addOnScrollListener(object : RecyclerView.OnScrollListener() {
        override fun onScrolled(recyclerView: RecyclerView, dx: Int, dy: Int) {
            state.update(recyclerView.computeVerticalScrollOffset(), resources.displayMetrics.density)
        }
    })
}

/**
 * 把页头收缩量落到列表容器的顶部留白上：完整态 66dp，收缩到底 44dp。
 * 这样顶部那片空白是真正变矮，列表整体上移，而不是内容被压着往下拽。
 */
fun android.view.View.applyCollapsingHeaderInset(
    statusTopPx: Int,
    collapse: Float,
    expandedDp: Float = 66f,
    shrinkDp: Float = 32f,
) {
    val density = resources.displayMetrics.density
    val top = statusTopPx + ((expandedDp - shrinkDp * collapse.coerceIn(0f, 1f)) * density).toInt()
    if (paddingTop != top) setPadding(paddingLeft, top, paddingRight, paddingBottom)
}