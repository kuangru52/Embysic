@file:Suppress("RedundantQualifierName")

package com.kuangru52.embysic

import android.content.Context
import android.graphics.Canvas
import android.graphics.LinearGradient
import android.graphics.Paint
import android.graphics.Shader
import android.util.AttributeSet
import android.view.MotionEvent
import android.view.View
import android.widget.FrameLayout
import androidx.core.graphics.withSave
import androidx.core.graphics.withScale
import androidx.compose.ui.graphics.toArgb
import androidx.customview.widget.ViewDragHelper

@androidx.media3.common.util.UnstableApi
class SwipeBackLayout @JvmOverloads constructor(
    context: Context, attrs: AttributeSet? = null, defStyleAttr: Int = 0,
) : FrameLayout(context, attrs, defStyleAttr) {

    private val dragHelper: ViewDragHelper
    private var swipeBackListener: (() -> Unit)? = null
    private var contentView: View? = null
    
    private var previousView: View? = null
    private val shadowWidth = 60f
    private var dragOffset = 0f
    private val ignoreViews = mutableListOf<View>()

    /** 上一层 view 原本是隐藏的（Fragment hide 会置 GONE），拖动时临时放出来，松手取消再收回去。 */
    private var prevShown = false
    private var prevOriginalVisibility = View.GONE

    /** 把拖动位移（px）报给页面，让页头/背景跟列表一起平移。 */
    private var onDragPx: ((Int) -> Unit)? = null

    /** 只用来画当前页左缘那道阴影。 */
    private val shadowPaint = Paint()

    fun addIgnoreView(view: View) {
        ignoreViews.add(view)
    }

    fun setPreviousView(view: View?) {
        this.previousView = view
    }

    fun setOnDragPxListener(listener: (Int) -> Unit) {
        onDragPx = listener
    }

    override fun onViewAdded(child: View) {
        super.onViewAdded(child)
        if (contentView == null) {
            contentView = child
        }
    }

    init {
        dragHelper = ViewDragHelper.create(
            this,
            1.0f,
            object : ViewDragHelper.Callback() {
                override fun tryCaptureView(child: View, pointerId: Int): Boolean {
                    if (contentView == null && childCount > 0) {
                        contentView = getChildAt(0)
                    }
                    return (child == contentView || contentView == null) && !isTouchOnIgnoreViews()
                }

                override fun clampViewPositionHorizontal(child: View, left: Int, dx: Int): Int {
                    return left.coerceIn(0, width)
                }

                override fun getViewHorizontalDragRange(child: View): Int {
                    return width
                }

                override fun onViewPositionChanged(changedView: View, left: Int, top: Int, dx: Int, dy: Int) {
                    dragOffset = left.toFloat() / width.coerceAtLeast(1)
                    applyPreviousView(dragOffset)
                    onDragPx?.invoke(left)
                    invalidate()
                }

                override fun onViewReleased(releasedChild: View, xvel: Float, yvel: Float) {
                    val threshold = width / 3
                    if ((xvel > 1000f) || ((releasedChild.left > threshold) && (xvel >= 0f))) {
                        (context as? HomeActivity)?.isSwipingBack = true
                        dragHelper.settleCapturedViewAt(width, 0)
                    } else {
                        dragHelper.settleCapturedViewAt(0, 0)
                    }
                    invalidate()
                }
            },
        )
        dragHelper.setEdgeTrackingEnabled(ViewDragHelper.EDGE_LEFT)
    }

    private fun isTouchOnIgnoreViews(): Boolean {
        val location = IntArray(2)
        val evX = lastTouchX
        val evY = lastTouchY
        for (view in ignoreViews) {
            view.getLocationOnScreen(location)
            val rect = android.graphics.Rect(
                location[0],
                location[1],
                location[0] + view.width,
                location[1] + view.height,
            )
            if (rect.contains(evX.toInt(), evY.toInt())) {
                return true
            }
        }
        return false
    }

    private var lastTouchX = 0f
    private var lastTouchY = 0f

    override fun onInterceptTouchEvent(ev: MotionEvent): Boolean {
        if (swipeBackListener == null) return false
        if (ev.action == MotionEvent.ACTION_DOWN) {
            lastTouchX = ev.x
            lastTouchY = ev.y
        }
        return try {
            dragHelper.shouldInterceptTouchEvent(ev)
        } catch (_: Exception) {
            false
        }
    }

    override fun onTouchEvent(ev: MotionEvent): Boolean {
        if (ev.action == MotionEvent.ACTION_UP) {
            performClick()
        }
        if (swipeBackListener == null) return super.onTouchEvent(ev)
        return try {
            dragHelper.processTouchEvent(ev)
            true
        } catch (_: Exception) {
            super.onTouchEvent(ev)
        }
    }

    override fun performClick(): Boolean {
        super.performClick()
        return true
    }

    override fun computeScroll() {
        if (dragHelper.continueSettling(true)) {
            invalidate()
        } else {
            if (dragOffset >= 1.0f) {
                val listener = swipeBackListener
                swipeBackListener = null
                listener?.invoke()
            } else if (dragOffset <= 0f) {
                (context as? HomeActivity)?.isSwipingBack = false
                restorePreviousView()
                onDragPx?.invoke(0)
            }
        }
    }

    /**
     * iOS 式可预览返回：把上一层 Fragment 的 view 真正露出来（不是画一份假的），
     * 从 -15% / 0.95 缩放滑回原位；当前页则由页面自己整体右移（页头、背景、列表一起走），
     * 所以露出来的左边那块看到的是货真价实的上一级页面。
     */
    private fun applyPreviousView(offset: Float) {
        val prev = previousView ?: return
        if (offset <= 0f) {
            restorePreviousView()
            return
        }
        if (!prevShown) {
            prevOriginalVisibility = prev.visibility
            prev.visibility = View.VISIBLE
            prevShown = true
            prev.pivotX = prev.width / 2f
            prev.pivotY = prev.height / 2f
        }
        val scale = 0.95f + 0.05f * offset
        prev.scaleX = scale
        prev.scaleY = scale
        prev.translationX = -width * 0.15f * (1f - offset)
    }

    private fun restorePreviousView() {
        val prev = previousView ?: return
        if (!prevShown) return
        prev.scaleX = 1f
        prev.scaleY = 1f
        prev.translationX = 0f
        prev.visibility = prevOriginalVisibility
        prevShown = false
    }

    override fun dispatchDraw(canvas: Canvas) {
        super.dispatchDraw(canvas)
        // 当前页左缘压在上一层上的那道阴影
        if (dragOffset > 0f) {
            val edge = contentView?.left ?: 0
            if (edge <= 1) return
            val start = (edge - shadowWidth).coerceAtLeast(0f)
            val alpha = (0.22f * (1f - dragOffset * 0.4f) * 255).toInt().coerceIn(0, 255)
            shadowPaint.shader = LinearGradient(
                start, 0f, edge.toFloat(), 0f,
                intArrayOf(android.graphics.Color.TRANSPARENT, android.graphics.Color.argb(alpha, 0, 0, 0)),
                null,
                Shader.TileMode.CLAMP,
            )
            canvas.drawRect(start, 0f, edge.toFloat(), height.toFloat(), shadowPaint)
            shadowPaint.shader = null
        }
    }

    fun setOnSwipeBackListener(listener: () -> Unit) {
        swipeBackListener = listener
    }
}
