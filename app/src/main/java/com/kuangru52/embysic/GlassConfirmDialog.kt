package com.kuangru52.embysic

import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.Alignment
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.kyant.backdrop.Backdrop
import com.kyant.backdrop.backdrops.emptyBackdrop
import com.kyant.backdrop.drawBackdrop
import com.kyant.backdrop.effects.blur
import com.kyant.backdrop.effects.lens
import com.kyant.backdrop.effects.vibrancy
import com.kyant.backdrop.shadow.Shadow

/** 删除危险操作的红色，和列表里那颗「删除」胶囊同一色号。 */
val HoneyDanger = Color(0xFFE5484D)

/**
 * 删除类操作的确认弹窗请求。
 *
 * 挂在页面自己的 Compose 树里渲染，所以能把页面的 LayerBackdrop 交给液态玻璃采样——
 * 弹窗后面是真的列表/渐变，而不是一张假的底色。
 */
data class ConfirmRequest(
    val title: String,
    val message: String,
    val confirmLabel: String? = null,
    val onConfirm: () -> Unit,
)

@Composable
fun GlassConfirmDialog(
    request: ConfirmRequest?,
    isDark: Boolean,
    backdrop: Backdrop? = null,
    onDismiss: () -> Unit,
) {
    val req = request ?: return
    val p = HoneyBead.of(isDark)
    val cardShape = remember { RoundedCornerShape(28.dp) }

    // 出现时轻轻放大淡入
    var shown by remember(req) { mutableStateOf(false) }
    androidx.compose.runtime.LaunchedEffect(req) { shown = true }
    val scale by animateFloatAsState(
        targetValue = if (shown) 1f else 0.9f,
        animationSpec = spring(dampingRatio = 0.62f, stiffness = 480f),
        label = "confirmScale",
    )
    val fade by animateFloatAsState(
        targetValue = if (shown) 1f else 0f,
        animationSpec = tween(160),
        label = "confirmFade",
    )
    val tint by animateColorAsState(
        targetValue = if (isDark) Color.Black.copy(alpha = 0.34f) else Color.White.copy(alpha = 0.52f),
        animationSpec = tween(180),
        label = "confirmTint",
    )

    Box(modifier = Modifier.fillMaxSize()) {
        // 遮罩：点空白处取消
        Box(
            modifier = Modifier
                .fillMaxSize()
                .background(Color.Black.copy(alpha = if (isDark) 0.45f else 0.32f))
                .clickable(
                    interactionSource = remember { MutableInteractionSource() },
                    indication = null,
                    onClick = onDismiss,
                ),
        )

        Column(
            modifier = Modifier
                .align(Alignment.Center)
                .padding(horizontal = 32.dp)
                .widthIn(max = 340.dp)
                .fillMaxWidth()
                .graphicsLayer {
                    scaleX = scale
                    scaleY = scale
                    alpha = fade
                }
                .drawBackdrop(
                    backdrop = backdrop ?: emptyBackdrop(),
                    shape = { cardShape },
                    effects = {
                        vibrancy()
                        blur(26.dp.toPx())
                        lens(
                            refractionHeight = 16.dp.toPx(),
                            refractionAmount = 42.dp.toPx(),
                            depthEffect = true,
                            chromaticAberration = true,
                        )
                    },
                    shadow = {
                        Shadow(
                            radius = 30.dp,
                            color = Color.Black.copy(alpha = if (isDark) 0.55f else 0.24f),
                        )
                    },
                )
                .clip(cardShape)
                .background(tint)
                .border(
                    width = 0.6.dp,
                    color = if (isDark) Color.White.copy(alpha = 0.16f) else Color.White.copy(alpha = 0.62f),
                    shape = cardShape,
                )
                .padding(horizontal = 22.dp, vertical = 22.dp),
        ) {
            Text(
                text = req.title,
                style = HoneyBead.title,
                color = p.ink,
            )

            Spacer(Modifier.height(10.dp))

            Text(
                text = req.message,
                style = HoneyBead.meta,
                color = p.secondary,
            )

            Spacer(Modifier.height(22.dp))

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(10.dp, Alignment.End),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Text(
                    text = stringResource(R.string.cancel),
                    fontSize = 15.sp,
                    fontWeight = FontWeight.Bold,
                    color = p.secondary,
                    modifier = Modifier
                        .clip(RoundedCornerShape(12.dp))
                        .clickable(
                            interactionSource = remember { MutableInteractionSource() },
                            indication = null,
                            onClick = onDismiss,
                        )
                        .padding(horizontal = 16.dp, vertical = 10.dp),
                )

                Box(
                    modifier = Modifier
                        .clip(RoundedCornerShape(12.dp))
                        .background(HoneyDanger)
                        .clickable(
                            interactionSource = remember { MutableInteractionSource() },
                            indication = null,
                        ) {
                            onDismiss()
                            req.onConfirm()
                        }
                        .padding(horizontal = 20.dp, vertical = 10.dp),
                ) {
                    Text(
                        text = req.confirmLabel ?: stringResource(R.string.delete),
                        fontSize = 15.sp,
                        fontWeight = FontWeight.Bold,
                        color = Color.White,
                    )
                }
            }
        }
    }
}