package com.kuangru52.embysic

import android.animation.ValueAnimator
import android.content.Context
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Paint
import android.graphics.RadialGradient
import android.graphics.Shader
import android.util.AttributeSet
import android.view.View
import android.view.animation.DecelerateInterpolator
import androidx.core.graphics.toColorInt
import kotlin.math.abs
import kotlin.math.cos
import kotlin.math.sin
import kotlin.math.sqrt

/**
 * 音量手势的视觉反馈：一排点阵随手指亮起，同时按「已达成音量」把左侧点阵点亮成
 * 蜜色进度。越靠近手指的点越大越亮，并带一圈柔和的蜂蜜光晕，松手后整片淡出。
 *
 * 设计取向：不再是铺满整屏的白色小点，而是三行、有进度含义、带蜜色光晕的点阵带，
 * 亮底与暗底各自取色，避免在浅色页面上「看不见 / 脏」。
 */
class VolumeDotView @JvmOverloads constructor(
    context: Context, attrs: AttributeSet? = null, defStyleAttr: Int = 0,
) : View(context, attrs, defStyleAttr) {

    private val dotPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply { style = Paint.Style.FILL }
    private val glowPaint = Paint(Paint.ANTI_ALIAS_FLAG)
    private val cursorPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply { style = Paint.Style.FILL }

    private var accentColor = "#E9A83C".toColorInt()
    private var baseColor = "#2B2926".toColorInt()
    private var volumeFraction = 0f

    private var touchX = -1f
    private var isPressed = false
    private var screenWidth = 0f

    private var bloomProgress = 0f
    private var bloomAnimator: ValueAnimator? = null
    private var glowRadius = 0f

    private val dotRadiusDp = 1.5f
    private val spacingDp = 11f
    private val rowCount = 1 // ±1 行，共 3 行

    /** 主题色：accent 用于音量进度与手指光晕，base 用于未点亮的底点。 */
    fun setStyle(accent: Int, base: Int) {
        if (accent == accentColor && base == baseColor) return
        accentColor = accent
        baseColor = base
        invalidate()
    }

    /** 0f..1f，已达成音量在点阵上的位置。 */
    fun setVolume(fraction: Float) {
        val next = fraction.coerceIn(0f, 1f)
        if (abs(next - volumeFraction) < 0.001f) return
        volumeFraction = next
        invalidate()
    }

    override fun onSizeChanged(w: Int, h: Int, oldw: Int, oldh: Int) {
        super.onSizeChanged(w, h, oldw, oldh)
        screenWidth = w.toFloat()
    }

    fun setTouchPosition(x: Float, y: Float = 0f, pressed: Boolean) {
        if (y == -999f) return
        if (pressed && !isPressed) startBloomAnimation()

        touchX = x
        isPressed = pressed

        if (!pressed) {
            bloomAnimator?.cancel()
            bloomProgress = 0f
        }
        invalidate()
    }

    private fun startBloomAnimation() {
        bloomAnimator?.cancel()
        bloomAnimator = ValueAnimator.ofFloat(0f, 1f).apply {
            duration = 420
            interpolator = DecelerateInterpolator(1.4f)
            addUpdateListener {
                bloomProgress = it.animatedValue as Float
                invalidate()
            }
            start()
        }
    }

    override fun onDraw(canvas: Canvas) {
        super.onDraw(canvas)
        if (screenWidth <= 0f) return
        if (!isPressed && bloomProgress <= 0f) return

        val density = resources.displayMetrics.density
        val r = dotRadiusDp * density
        val s = spacingDp * density
        val time = System.currentTimeMillis()

        val centerY = height / 2f
        val colCount = (screenWidth / s).toInt()
        val halfCol = colCount / 2
        val fadeOut = if (isPressed) 1f else (1f - bloomProgress).coerceIn(0f, 1f)

        // 手指处的软光晕：比点阵更早铺开，负责「有没有折射感」的观感
        if (isPressed && touchX > 0f) {
            glowRadius = s * 5.5f
            glowPaint.shader = RadialGradient(
                touchX, centerY, glowRadius,
                intArrayOf(
                    (accentColor and 0x00FFFFFF) or (0x2E shl 24),
                    (accentColor and 0x00FFFFFF) or (0x10 shl 24),
                    (accentColor and 0x00FFFFFF),
                ),
                floatArrayOf(0f, 0.55f, 1f),
                Shader.TileMode.CLAMP,
            )
            canvas.drawCircle(touchX, centerY, glowRadius, glowPaint)
        }

        val volumeCursorX = s + (screenWidth - 2 * s) * volumeFraction

        for (row in -rowCount..rowCount) {
            for (col in -halfCol..halfCol) {
                val absRow = abs(row)
                // 三行长度递减，收成一条柔和的梭形，而不是生硬的矩形块
                if (absRow == 1 && abs(col) > halfCol - 2) continue

                val baseDotX = screenWidth / 2f + col * s
                // 中间行略高、两侧行略低，整条带子呈柔和的弧形，避免直条的生硬感
                val arc = -(1f - abs(col).toFloat() / (halfCol.coerceAtLeast(1))) * 1.6f * density
                val baseDotY = centerY + row * s + arc

                // 左右两端淡出，不让点阵在屏幕边缘被切断
                val edge = (col + halfCol).toFloat() / (halfCol * 2f).coerceAtLeast(1f)
                val edgeFade = minOf(1f, edge / 0.10f, (1f - edge) / 0.10f).coerceIn(0f, 1f)

                var influence = 0f
                var magneticX = 0f
                var magneticY = 0f

                if (isPressed) {
                    val dx = baseDotX - touchX
                    val dy = baseDotY - centerY
                    val dist = sqrt((dx * dx + dy * dy).toDouble()).toFloat()
                    val reach = s * 6f
                    if (dist < reach) {
                        influence = (1f - dist / reach).let { it * it }
                        magneticX = -dx * 0.12f * influence
                        magneticY = -dy * 0.12f * influence
                    }
                }

                // 点阵的「已点亮」段：按音量进度着色
                val inVolume = baseDotX <= volumeCursorX
                val baseAlpha = if (inVolume) 0.78f else 0.12f
                val color = if (inVolume) accentColor else baseColor

                var alphaFactor = baseAlpha + 0.22f * influence
                val wave = sin(time / 260.0 - (baseDotX / screenWidth) * 3.0).toFloat() * 0.05f
                var scale = 1f + 0.9f * influence + if (isPressed && inVolume) 0.05f else 0f
                if (isPressed) scale += wave * 0.6f

                var appear = 1f
                if (!isPressed) {
                    val gridDist = sqrt((row * row + col * col * 0.35f).toDouble()).toFloat()
                    appear = (bloomProgress * 1.6f - gridDist * 0.12f).coerceIn(0f, 1f)
                    if (appear <= 0f) continue
                }

                dotPaint.color = color
                dotPaint.alpha = (255 * alphaFactor * appear * fadeOut * edgeFade).toInt().coerceIn(0, 255)
                val radius = r * scale * (0.9f + 0.35f * appear)

                val floatX = sin((time / 1600.0) + col * 0.5).toFloat() * 0.6f * density
                val floatY = cos((time / 1400.0) + row * 0.9).toFloat() * 0.5f * density

                canvas.drawCircle(
                    baseDotX + floatX + magneticX,
                    baseDotY + floatY + magneticY,
                    radius,
                    dotPaint,
                )
            }
        }

        // 音量游标：进度末端留一颗更实的蜜色圆点，读数更明确
        if (isPressed || bloomProgress > 0f) {
            cursorPaint.color = accentColor
            cursorPaint.alpha = (255 * 0.9f * fadeOut).toInt().coerceIn(0, 255)
            canvas.drawCircle(volumeCursorX, centerY, r * 1.55f, cursorPaint)
        }

        if (isPressed || bloomProgress > 0f) postInvalidateOnAnimation()
    }
}