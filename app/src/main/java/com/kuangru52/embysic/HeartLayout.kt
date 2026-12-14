package com.kuangru52.embysic

import android.animation.Animator
import android.animation.AnimatorListenerAdapter
import android.animation.AnimatorSet
import android.animation.ObjectAnimator
import android.animation.ValueAnimator
import android.content.Context
import android.content.res.Configuration
import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Paint
import android.graphics.Path
import android.graphics.RectF
import android.util.AttributeSet
import android.view.View
import android.view.ViewGroup
import android.view.animation.AccelerateDecelerateInterpolator
import android.view.animation.DecelerateInterpolator
import android.view.animation.LinearInterpolator
import android.widget.FrameLayout
import android.widget.ImageView
import androidx.compose.ui.graphics.toArgb
import java.util.Random
import kotlin.math.cos
import kotlin.math.sin

class HeartLayout @JvmOverloads constructor(
    context: Context,
    attrs: AttributeSet? = null,
    defStyleAttr: Int = 0,
) : FrameLayout(context, attrs, defStyleAttr) {

    private val random = Random()

    fun addHeart(x: Float, y: Float) {
        val heart = ImageView(context)
        heart.setImageResource(R.drawable.ic_heart)

        val palette = accentPalette()
        heart.setColorFilter(palette[random.nextInt(palette.size)])

        val size = (30 + random.nextInt(20)).dpToPx()
        val params = LayoutParams(size, size)
        heart.layoutParams = params

        heart.x = x - (size / 2)
        heart.y = y - (size / 2)

        addView(heart)
        animateHeart(heart)
    }

    /**
     * 取消收藏：整颗心先轻微一颤，再沿几条裂缝碎成心形的薄片，
     * 带着一点上浮向外散开、边转边缩小淡出，最后补一圈很淡的蜜色光晕。
     * 原来那版是 4×4 的方形色块往下掉，跟收藏时的爱心完全不像一套东西。
     */
    fun shatterHeart(x: Float, y: Float) {
        val heart = heartBitmap() ?: return
        val view = ShatterView(context, heart)
        addView(view, LayoutParams(LayoutParams.MATCH_PARENT, LayoutParams.MATCH_PARENT))
        view.burst(x, y)
    }

    private fun heartBitmap(): Bitmap? {
        val size = 46.dpToPx()
        val drawable = context.getDrawable(R.drawable.ic_heart) ?: return null
        val bitmap = Bitmap.createBitmap(size, size, Bitmap.Config.ARGB_8888)
        val canvas = Canvas(bitmap)
        drawable.setBounds(0, 0, size, size)
        drawable.setTint(accentColor())
        drawable.draw(canvas)
        return bitmap
    }

    private fun accentColor(): Int {
        val isDark = (resources.configuration.uiMode and Configuration.UI_MODE_NIGHT_MASK) ==
            Configuration.UI_MODE_NIGHT_YES
        HoneyAccentStore.ensureLoaded(context)
        return HoneyAccentStore.theme(isDark).accent.toArgb()
    }

    /** 跟随主题色的几档明暗，替代原来写死的粉红，飞出去的心才和按钮同色系 */
    private fun accentPalette(): IntArray {
        val base = accentColor()
        val white = 0xFFFFFFFF.toInt()
        val black = 0xFF000000.toInt()
        return intArrayOf(
            base,
            blend(base, white, 0.18f),
            blend(base, black, 0.12f),
            blend(base, white, 0.34f),
            blend(base, white, 0.08f),
        )
    }

    private fun blend(from: Int, to: Int, fraction: Float): Int {
        val r = ((from shr 16 and 0xFF) + (((to shr 16 and 0xFF) - (from shr 16 and 0xFF)) * fraction)).toInt()
        val g = ((from shr 8 and 0xFF) + (((to shr 8 and 0xFF) - (from shr 8 and 0xFF)) * fraction)).toInt()
        val b = ((from and 0xFF) + (((to and 0xFF) - (from and 0xFF)) * fraction)).toInt()
        return (0xFF shl 24) or (r shl 16) or (g shl 8) or b
    }

    private class Shard(
        val path: Path,
        val angle: Float,
        val distance: Float,
        val rotation: Float,
        val delay: Float,
        val scaleEnd: Float,
    )

    private inner class ShatterView(ctx: Context, private val heart: Bitmap) : View(ctx) {
        private val shards = ArrayList<Shard>()
        private val heartSize = heart.width.toFloat()
        private val paint = Paint(Paint.ANTI_ALIAS_FLAG or Paint.FILTER_BITMAP_FLAG)
        private val ringPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            style = Paint.Style.STROKE
            strokeWidth = 1.4f * resources.displayMetrics.density
            color = accentColor()
        }
        private var centerX = 0f
        private var centerY = 0f
        private var progress = 0f
        private var animator: ValueAnimator? = null

        fun burst(x: Float, y: Float) {
            centerX = x
            centerY = y
            buildShards()

            animator = ValueAnimator.ofFloat(0f, 1f).apply {
                duration = 840
                interpolator = LinearInterpolator()
                addUpdateListener {
                    progress = it.animatedValue as Float
                    invalidate()
                }
                addListener(
                    object : AnimatorListenerAdapter() {
                        override fun onAnimationEnd(animation: Animator) {
                            (parent as? ViewGroup)?.removeView(this@ShatterView)
                        }
                    },
                )
                start()
            }
        }

        private fun buildShards() {
            val count = 7
            val radius = heartSize / 2f
            val rect = RectF(-radius, -radius, radius, radius)
            val base = random.nextFloat() * 360f
            val step = 360f / count
            for (i in 0 until count) {
                val start = base + i * step + (random.nextFloat() - 0.5f) * 12f
                val end = base + (i + 1) * step + (random.nextFloat() - 0.5f) * 12f
                // 每片都是从中心散开的扇形，落在心上就是被撕开的几瓣
                val path = Path().apply {
                    moveTo(0f, 0f)
                    arcTo(rect, start, end - start, false)
                    close()
                }
                shards += Shard(
                    path = path,
                    angle = (start + end) / 2f,
                    distance = (34 + random.nextInt(34)).dpToPx().toFloat(),
                    rotation = (random.nextFloat() - 0.5f) * 80f,
                    delay = random.nextFloat() * 0.10f,
                    scaleEnd = 0.45f + random.nextFloat() * 0.2f,
                )
            }
        }

        override fun onDraw(canvas: Canvas) {
            if (shards.isEmpty()) return
            val t = progress
            val burstStart = 0.10f
            val jitter = if (t < burstStart) (1f - t / burstStart) * 2f.dp else 0f

            for (shard in shards) {
                val span = (1f - burstStart - shard.delay).coerceAtLeast(0.01f)
                val p = ((t - burstStart - shard.delay) / span).coerceIn(0f, 1f)
                val alpha = (1f - p * p).coerceIn(0f, 1f)
                if (alpha <= 0f) continue

                val ease = p * p
                val rad = Math.toRadians(shard.angle.toDouble())
                val dx = cos(rad).toFloat() * shard.distance * ease + jitter * (random.nextFloat() - 0.5f)
                val dy = sin(rad).toFloat() * shard.distance * ease - 16f * resources.displayMetrics.density * ease
                val scale = 1f - (1f - shard.scaleEnd) * p

                canvas.save()
                canvas.translate(centerX + dx, centerY + dy)
                canvas.rotate(shard.rotation * ease)
                canvas.scale(scale, scale)
                canvas.clipPath(shard.path)
                paint.alpha = (alpha * 255).toInt()
                canvas.drawBitmap(heart, -heartSize / 2f, -heartSize / 2f, paint)
                canvas.restore()
            }

            // 很淡的一圈光晕，补足“心碎”那一下的空落感
            val ringP = (t / 0.5f).coerceIn(0f, 1f)
            if (ringP < 1f) {
                ringPaint.alpha = ((1f - ringP) * 70).toInt()
                val ringRadius = heartSize / 2f * (1f + ringP * 1.6f)
                canvas.drawCircle(centerX, centerY, ringRadius, ringPaint)
            }
        }
    }

    private fun animateHeart(heart: View) {
        heart.scaleX = 0f
        heart.scaleY = 0f
        heart.rotation = random.nextInt(40) - 20f

        val appearScaleX = ObjectAnimator.ofFloat(heart, SCALE_X, 0f, 1.2f, 1.0f)
        val appearScaleY = ObjectAnimator.ofFloat(heart, SCALE_Y, 0f, 1.2f, 1.0f)
        val appearAlpha = ObjectAnimator.ofFloat(heart, ALPHA, 0f, 1f)

        val appearSet = AnimatorSet().apply {
            playTogether(appearScaleX, appearScaleY, appearAlpha)
            duration = 300
            interpolator = DecelerateInterpolator()
        }

        val flyY = ObjectAnimator.ofFloat(heart, TRANSLATION_Y, heart.translationY, heart.translationY - 300 - random.nextInt(200))
        val flyX = ObjectAnimator.ofFloat(heart, TRANSLATION_X, heart.translationX, heart.translationX + (random.nextInt(200) - 100))
        val fadeOut = ObjectAnimator.ofFloat(heart, ALPHA, 1f, 0f)
        val scaleOutX = ObjectAnimator.ofFloat(heart, SCALE_X, 1.0f, 1.5f)
        val scaleOutY = ObjectAnimator.ofFloat(heart, SCALE_Y, 1.0f, 1.5f)

        val flySet = AnimatorSet().apply {
            playTogether(flyY, flyX, fadeOut, scaleOutX, scaleOutY)
            duration = 800 + random.nextInt(400).toLong()
            interpolator = AccelerateDecelerateInterpolator()
            startDelay = 200
        }

        AnimatorSet().apply {
            playSequentially(appearSet, flySet)
            addListener(
                object : AnimatorListenerAdapter() {
                    override fun onAnimationEnd(animation: Animator) {
                        removeView(heart)
                    }
                },
            )
            start()
        }
    }

    private val Float.dp: Float
        get() = this * resources.displayMetrics.density

    private val Int.dpToPx: Int
        get() = (this * resources.displayMetrics.density).toInt()

    private fun Int.dpToPx(): Int = (this * resources.displayMetrics.density).toInt()
}