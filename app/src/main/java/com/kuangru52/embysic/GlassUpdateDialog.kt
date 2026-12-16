package com.kuangru52.embysic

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
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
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

/**
 * 发现新版本时的液态玻璃弹窗。
 *
 * 和删除确认弹窗同一套做法：挂在页面自己的 Compose 树里渲染，
 * 所以能把页面的 LayerBackdrop交给玻璃采样，背后是真的界面在实时模糊。
 */
@Composable
fun GlassUpdateDialog(
    release: GithubRelease?,
    isDark: Boolean,
    backdrop: Backdrop? = null,
    onDismiss: () -> Unit,
    onUpdate: (GithubRelease) -> Unit,
) {
    val rel = release ?: return
    val p = HoneyBead.of(isDark)
    val cardShape = remember { RoundedCornerShape(28.dp) }

    var shown by remember(rel.tag_name) { mutableStateOf(false) }
    LaunchedEffect(rel.tag_name) { shown = true }
    val scale by animateFloatAsState(
        targetValue = if (shown) 1f else 0.9f,
        animationSpec = spring(dampingRatio = 0.62f, stiffness = 480f),
        label = "updateScale",
    )
    val fade by animateFloatAsState(
        targetValue = if (shown) 1f else 0f,
        animationSpec = tween(160),
        label = "updateFade",
    )

    Box(modifier = Modifier.fillMaxSize()) {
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
                .padding(horizontal = 28.dp)
                .widthIn(max = 360.dp)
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
                .background(if (isDark) Color.Black.copy(alpha = 0.34f) else Color.White.copy(alpha = 0.52f))
                .border(
                    width = 0.6.dp,
                    color = if (isDark) Color.White.copy(alpha = 0.16f) else Color.White.copy(alpha = 0.62f),
                    shape = cardShape,
                )
                .padding(horizontal = 22.dp, vertical = 22.dp),
        ) {
            Text(
                text = stringResource(R.string.new_version_found),
                style = HoneyBead.title,
                color = p.ink,
            )

            Spacer(Modifier.height(6.dp))

            Text(
                text = stringResource(R.string.current_to_latest, BuildConfig.VERSION_NAME, rel.tag_name),
                style = HoneyBead.meta,
                color = p.secondary,
            )

            val body = rel.body?.trim().orEmpty()
            if (body.isNotEmpty()) {
                Spacer(Modifier.height(14.dp))
                Text(
                    text = body,
                    style = HoneyBead.meta,
                    color = p.secondary,
                    modifier = Modifier
                        .heightIn(max = 220.dp)
                        .verticalScroll(rememberScrollState()),
                )
            }

            Spacer(Modifier.height(20.dp))

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(10.dp, Alignment.End),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Text(
                    text = stringResource(R.string.later),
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
                        .background(p.accent)
                        .clickable(
                            interactionSource = remember { MutableInteractionSource() },
                            indication = null,
                        ) {
                            onUpdate(rel)
                        }
                        .padding(horizontal = 20.dp, vertical = 10.dp),
                ) {
                    Text(
                        text = stringResource(R.string.update_now),
                        fontSize = 15.sp,
                        fontWeight = FontWeight.Bold,
                        color = Color.White,
                    )
                }
            }
        }
    }
}