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
        var x: Float,
        var y: Float,
        var vx: Float,
        var vy: Float,
        var rotation: Float,
        var spin: Float,
        var bounces: Int = 0,
        var restAt: Float = -1f,
        var touched: Boolean = false,
    )

    /** 碎片落地时溅起的一点尘影，让“掉地上”有落点 */
    private class Puff(val x: Float, val y: Float, val bornAt: Float)

    /**
     * 心碎掉地上：先沿裂缝碎成心形薄片并被弹开一点，随后受重力加速下坠，
     * 落到下方的“地面”上弹一两次，摊平停住后再淡出。
     */
    private inner class ShatterView(ctx: Context, private val heart: Bitmap) : View(ctx) {
        private val shards = ArrayList<Shard>()
        private val puffs = ArrayList<Puff>()
        private val heartSize = heart.width.toFloat()
        private val paint = Paint(Paint.ANTI_ALIAS_FLAG or Paint.FILTER_BITMAP_FLAG)
        private val puffPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            style = Paint.Style.FILL
            color = accentColor()
        }
        private val density = resources.displayMetrics.density
        private val gravity = 2600f // px/s²，慢慢坠下去才有“掉”的感觉
        private val totalMs = 1600f
        private val crackMs = 90f
        private var centerX = 0f
        private var centerY = 0f
        private var floorY = 0f
        private var elapsed = 0f
        private var animator: ValueAnimator? = null

        fun burst(x: Float, y: Float) {
            centerX = x
            centerY = y
            val areaHeight = if (height > 0) height.toFloat() else resources.displayMetrics.heightPixels.toFloat()
            floorY = areaHeight - 130f * density
            buildShards()

            animator = ValueAnimator.ofFloat(0f, 1f).apply {
                duration = totalMs.toLong()
                interpolator = LinearInterpolator()
                addUpdateListener { anim ->
                    val target = (anim.animatedValue as Float) * totalMs
                    val stepMs = target - elapsed
                    elapsed = target
                    if (elapsed > crackMs) step(stepMs / 1000f)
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
            val count = 8
            val radius = heartSize / 2f
            val rect = RectF(-radius, -radius, radius, radius)
            val base = random.nextFloat() * 360f
            val step = 360f / count
            for (i in 0 until count) {
                val start = base + i * step + (random.nextFloat() - 0.5f) * 14f
                val end = base + (i + 1) * step + (random.nextFloat() - 0.5f) * 14f
                // 每片都是绕中心切开的扇形，落在心上就是被撕开的几瓣
                val path = Path().apply {
                    moveTo(0f, 0f)
                    arcTo(rect, start, end - start, false)
                    close()
                }
                val dir = random.nextFloat() * 2f - 1.45f // 偏向左侧散开，收藏按钮贴着屏幕右边
                shards += Shard(
                    path = path,
                    x = centerX,
                    y = centerY,
                    vx = dir * 150f,
                    vy = -(50f + random.nextFloat() * 150f),
                    rotation = random.nextFloat() * 40f - 20f,
                    spin = (random.nextFloat() - 0.5f) * 260f,
                )
            }
        }

        private fun step(rawDt: Float) {
            val dt = rawDt.coerceIn(0f, 0.034f)
            if (dt <= 0f) return
            for (shard in shards) {
                if (shard.restAt >= 0f) continue
                shard.vy += gravity * dt
                shard.x += shard.vx * dt
                shard.y += shard.vy * dt
                shard.rotation += shard.spin * dt

                // 碎片别飞出屏幕，撞到左右边缘就弹回来一点
                val minX = 10f * density
                val maxX = (if (width > 0) width.toFloat() else resources.displayMetrics.widthPixels.toFloat()) - 10f * density
                if (shard.x < minX) {
                    shard.x = minX
                    shard.vx = -shard.vx * 0.4f
                } else if (shard.x > maxX) {
                    shard.x = maxX
                    shard.vx = -shard.vx * 0.4f
                }

                if (shard.y >= floorY) {
                    shard.y = floorY
                    if (!shard.touched) {
                        shard.touched = true
                        puffs += Puff(shard.x, floorY, elapsed)
                    }
                    if (shard.bounces < 2 && shard.vy > 320f) {
                        shard.vy = -shard.vy * 0.34f
                        shard.vx *= 0.62f
                        shard.spin *= 0.5f
                        shard.bounces++
                    } else {
                        shard.vy = 0f
                        shard.vx = 0f
                        shard.spin = 0f
                        shard.restAt = elapsed
                    }
                }
            }
        }

        override fun onDraw(canvas: Canvas) {
            if (shards.isEmpty()) return
            // 碎裂那一下整颗心轻微颤动
            val jitter = if (elapsed < crackMs) (1f - elapsed / crackMs) * 1.6f * density else 0f

            for (shard in shards) {
                val alpha = if (shard.restAt >= 0f) {
                    (1f - (elapsed - shard.restAt) / 320f).coerceIn(0f, 1f)
                } else {
                    1f
                }
                if (alpha <= 0f) continue

                canvas.save()
                canvas.translate(shard.x + jitter * (random.nextFloat() - 0.5f), shard.y)
                canvas.rotate(shard.rotation)
                canvas.clipPath(shard.path)
                paint.alpha = (alpha * 255).toInt()
                canvas.drawBitmap(heart, -heartSize / 2f, -heartSize / 2f, paint)
                canvas.restore()
            }

            // 落点处的尘影：很快扩散、很快消失
            for (puff in puffs) {
                val age = elapsed - puff.bornAt
                if (age < 0f || age > 260f) continue
                val p = age / 260f
                puffPaint.alpha = ((1f - p) * 60).toInt()
                canvas.drawCircle(puff.x, puff.y, (2f + 9f * p) * density, puffPaint)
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