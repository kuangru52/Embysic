package com.kuangru52.embysic

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp

/**
 * 捐赠页：Honey Bead 版。
 * 三个点从搜索框右侧直接进来，所以它得和主界面同一套语言：蜂蜜渐变页头、墨色大标题、白卡正文。
 */
@Composable
fun DonationScreen(
    onAlipayClick: () -> Unit = {},
    onWeChatClick: () -> Unit = {},
    onQQClick: () -> Unit = {},
    onBackClick: () -> Unit = {},
    githubUrl: String = "",
    onGithubClick: () -> Unit = {},
    updateAvailable: Boolean = false,
    onUpdateClick: () -> Unit = {},
) {
    val context = LocalContext.current
    // 深浅色统一跟随系统，和应用内其它页面保持一致
    val isDark = isSystemInDarkTheme()
    val p = HoneyBead.of(isDark)

    Box(modifier = Modifier.fillMaxSize()) {
        HoneyGlowBackdrop(isDark = isDark)
        HoneyGlowWash(isDark = isDark)

        Column(
            modifier = Modifier
                .fillMaxSize()
                .statusBarsPadding(),
        ) {
            // 顶部：返回 + 墨环
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(start = 8.dp, end = HoneyBead.margin, top = 6.dp, bottom = 2.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Box(
                    modifier = Modifier
                        .size(44.dp)
                        .clip(CircleShape)
                        .clickable(onClick = onBackClick),
                    contentAlignment = Alignment.Center,
                ) {
                    Icon(
                        imageVector = Icons.AutoMirrored.Filled.ArrowBack,
                        contentDescription = "返回",
                        tint = p.ink,
                        modifier = Modifier.size(24.dp),
                    )
                }
                Spacer(Modifier.weight(1f))
                RecordRing(isDark = isDark, modifier = Modifier.size(26.dp))
            }

            Column(
                modifier = Modifier
                    .fillMaxSize()
                    .verticalScroll(rememberScrollState())
                    .padding(bottom = 40.dp),
            ) {
                Text(
                    text = "支持",
                    style = HoneyBead.eyebrow,
                    color = p.ink.copy(alpha = 0.55f),
                    modifier = Modifier.padding(start = HoneyBead.margin, top = 2.dp),
                )
                Text(
                    text = "捐赠",
                    style = HoneyBead.display,
                    color = p.ink,
                    modifier = Modifier.padding(start = HoneyBead.margin, top = 2.dp, bottom = 18.dp),
                )

                // 正文卡
                HoneyCard(
                    isDark = isDark,
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = HoneyBead.margin),
                ) {
                    Column(modifier = Modifier.padding(6.dp)) {
                        Text(
                            text = "愿 Embysic 能在你忙碌的生活里，点亮片刻温暖的时光。",
                            style = HoneyBead.rowTitle,
                            color = p.text,
                            lineHeight = 24.sp,
                        )
                        Spacer(Modifier.height(12.dp))
                        Text(
                            text = "我用彻夜未眠的满腔热血，希望能换你一杯咖啡的赞赏。",
                            style = HoneyBead.meta.copy(fontSize = 14.sp),
                            color = p.secondary,
                            lineHeight = 22.sp,
                        )
                        Spacer(Modifier.height(HoneyBead.columnGap))
                        HoneyHairline(isDark = isDark)
                        Spacer(Modifier.height(HoneyBead.columnGap))
                        Text(
                            text = "捐赠全凭自愿，不捐赠也不会影响任何功能使用。",
                            style = HoneyBead.meta.copy(fontSize = 14.sp),
                            color = p.secondary,
                            lineHeight = 22.sp,
                        )
                    }
                }

                Spacer(Modifier.height(18.dp))

                // 两个主按钮：支付宝（墨色实心）/ 微信（白底描边，会保存收款码到相册）
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = HoneyBead.margin),
                    horizontalArrangement = Arrangement.spacedBy(HoneyBead.columnGap),
                ) {
                    Box(modifier = Modifier.weight(1f)) {
                        HoneyPrimaryButton(
                            text = "支付宝捐赠",
                            onClick = onAlipayClick,
                            modifier = Modifier.fillMaxWidth(),
                        )
                    }
                    Box(
                        modifier = Modifier
                            .weight(1f)
                            .height(HoneyBead.buttonHeight)
                            .clip(HoneyBead.buttonShape)
                            .background(p.surface)
                            .border(1.dp, p.hairline, HoneyBead.buttonShape)
                            .clickable(onClick = onWeChatClick),
                        contentAlignment = Alignment.Center,
                    ) {
                        Text(
                            text = "微信捐赠",
                            style = HoneyBead.button,
                            color = p.ink,
                        )
                    }
                }

                Spacer(Modifier.height(10.dp))
                Text(
                    text = "微信捐赠会把收款码存进相册，打开微信扫一扫即可。",
                    style = HoneyBead.meta.copy(fontSize = 12.sp),
                    color = p.tertiary,
                    modifier = Modifier.padding(horizontal = HoneyBead.margin),
                )

                Spacer(Modifier.height(HoneyBead.sectionGap))
                HoneySectionHeader(title = "社群", isDark = isDark)

                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = HoneyBead.margin),
                ) {
                    CommunityTile(
                        title = "QQ 交流群",
                        meta = "群号 1027610757 · 点这里加入",
                        isDark = isDark,
                        modifier = Modifier.fillMaxWidth(),
                        onClick = onQQClick,
                    )
                }

                Spacer(Modifier.height(HoneyBead.sectionGap))
                Text(
                    text = "愿每一段旋律，都能治愈平凡日常，让你重新爱上音乐。",
                    style = HoneyBead.meta.copy(fontSize = 13.sp),
                    color = p.tertiary,
                    modifier = Modifier.padding(horizontal = HoneyBead.margin),
                )

                // 页面最底部的版本号；有新版本时右侧挂一颗「可更新」胶囊
                Spacer(Modifier.height(30.dp))
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.Center,
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Text(
                        text = "Embysic v${BuildConfig.VERSION_NAME}",
                        style = HoneyBead.meta.copy(fontSize = 12.sp),
                        color = p.tertiary.copy(alpha = 0.8f),
                    )
                    if (updateAvailable) {
                        Spacer(Modifier.width(8.dp))
                        Box(
                            modifier = Modifier
                                .clip(RoundedCornerShape(50))
                                .background(p.accent)
                                .clickable(onClick = onUpdateClick)
                                .padding(horizontal = 10.dp, vertical = 3.dp),
                            contentAlignment = Alignment.Center,
                        ) {
                            Text(
                                text = "可更新",
                                style = HoneyBead.meta.copy(fontSize = 11.sp, fontWeight = FontWeight.Bold),
                                color = Color.White,
                            )
                        }
                    }
                }

                // 版本号下面：项目主页，点一下用浏览器打开
                if (githubUrl.isNotBlank()) {
                    Spacer(Modifier.height(6.dp))
                    Text(
                        text = githubUrl,
                        style = HoneyBead.meta.copy(fontSize = 12.sp),
                        color = p.accent.copy(alpha = 0.9f),
                        textAlign = TextAlign.Center,
                        modifier = Modifier
                            .fillMaxWidth()
                            .clickable(onClick = onGithubClick)
                            .padding(vertical = 4.dp),
                    )
                }
            }
        }
    }
}

@Composable
private fun CommunityTile(
    title: String,
    meta: String,
    isDark: Boolean,
    modifier: Modifier = Modifier,
    onClick: () -> Unit,
) {
    val p = HoneyBead.of(isDark)
    Column(
        modifier = modifier
            .clip(HoneyBead.cardShape)
            .background(p.surface)
            .clickable(onClick = onClick)
            .padding(HoneyBead.cardPadding + 2.dp),
    ) {
        Text(text = title, style = HoneyBead.rowTitle, color = p.ink, maxLines = 1)
        Spacer(Modifier.height(4.dp))
        Text(text = meta, style = HoneyBead.meta, color = p.secondary, maxLines = 1)
    }
}