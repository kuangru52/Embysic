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
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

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
                        contentDescription = stringResource(R.string.cd_back),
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
                    text = stringResource(R.string.support_eyebrow),
                    style = HoneyBead.eyebrow,
                    color = p.ink.copy(alpha = 0.55f),
                    modifier = Modifier.padding(start = HoneyBead.margin, top = 2.dp),
                )
                Text(
                    text = stringResource(R.string.support_title),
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
                            text = stringResource(R.string.donate_body_1),
                            style = HoneyBead.rowTitle,
                            color = p.text,
                            lineHeight = 24.sp,
                        )
                        Spacer(Modifier.height(12.dp))
                        Text(
                            text = stringResource(R.string.donate_body_2),
                            style = HoneyBead.meta.copy(fontSize = 14.sp),
                            color = p.secondary,
                            lineHeight = 22.sp,
                        )
                        Spacer(Modifier.height(HoneyBead.columnGap))
                        HoneyHairline(isDark = isDark)
                        Spacer(Modifier.height(HoneyBead.columnGap))
                        Text(
                            text = stringResource(R.string.donate_body_3),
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
                            text = stringResource(R.string.donate_alipay),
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
                            text = stringResource(R.string.donate_wechat),
                            style = HoneyBead.button,
                            color = p.ink,
                        )
                    }
                }

                Spacer(Modifier.height(10.dp))
                Text(
                    text = stringResource(R.string.donate_wechat_hint),
                    style = HoneyBead.meta.copy(fontSize = 12.sp),
                    color = p.tertiary,
                    modifier = Modifier.padding(horizontal = HoneyBead.margin),
                )

                Spacer(Modifier.height(HoneyBead.sectionGap))
                HoneySectionHeader(title = stringResource(R.string.community_section), isDark = isDark)

                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = HoneyBead.margin),
                ) {
                    CommunityTile(
                        title = stringResource(R.string.qq_group_title),
                        meta = stringResource(R.string.qq_group_meta),
                        isDark = isDark,
                        modifier = Modifier.fillMaxWidth(),
                        onClick = onQQClick,
                    )
                }

                Spacer(Modifier.height(HoneyBead.sectionGap))
                HoneySectionHeader(title = stringResource(R.string.storage_section), isDark = isDark)

                CacheRow(isDark = isDark)

                Spacer(Modifier.height(HoneyBead.sectionGap))
                Text(
                    text = stringResource(R.string.donate_footer),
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
                                text = stringResource(R.string.update_available),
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

/** 缓存占用 + 一键清理。封面图和 Coil 图片缓存都在 cacheDir 里，清掉后会自动重新拉。 */
@Composable
private fun CacheRow(isDark: Boolean) {
    val context = LocalContext.current
    val p = HoneyBead.of(isDark)
    val scope = rememberCoroutineScope()
    var cacheText by remember { mutableStateOf("") }
    var isClearing by remember { mutableStateOf(false) }
    var refreshKey by remember { mutableIntStateOf(0) }

    LaunchedEffect(refreshKey) {
        cacheText = withContext(Dispatchers.IO) { formatCacheSize(cacheSizeBytes(context)) }
    }

    Row(
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = HoneyBead.margin)
            .clip(HoneyBead.cardShape)
            .background(p.surface)
            .padding(horizontal = HoneyBead.margin, vertical = 14.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Column(modifier = Modifier.weight(1f)) {
            Text(text = stringResource(R.string.cache_usage), style = HoneyBead.rowTitle, color = p.ink)
            Spacer(Modifier.height(4.dp))
            Text(
                text = if (isClearing) stringResource(R.string.cache_clearing) else cacheText,
                style = HoneyBead.meta,
                color = p.secondary,
            )
        }
        Box(
            modifier = Modifier
                .clip(RoundedCornerShape(50))
                .background(p.tile)
                .clickable(enabled = !isClearing) {
                    isClearing = true
                    scope.launch {
                        withContext(Dispatchers.IO) { clearAppCache(context) }
                        isClearing = false
                        refreshKey++
                    }
                }
                .padding(horizontal = 14.dp, vertical = 6.dp),
            contentAlignment = Alignment.Center,
        ) {
            Text(
                text = stringResource(R.string.clear),
                style = HoneyBead.button.copy(fontSize = 13.sp),
                color = p.ink,
            )
        }
    }
}

private fun cacheSizeBytes(context: android.content.Context): Long {
    fun sizeOf(dir: java.io.File?): Long {
        if (dir == null || !dir.exists()) return 0L
        var total = 0L
        dir.listFiles()?.forEach { file ->
            total += if (file.isDirectory) sizeOf(file) else file.length()
        }
        return total
    }
    return sizeOf(context.cacheDir) + sizeOf(context.externalCacheDir)
}

private fun clearAppCache(context: android.content.Context) {
    listOf(context.cacheDir, context.externalCacheDir).forEach { dir ->
        dir?.listFiles()?.forEach { child ->
            runCatching { child.deleteRecursively() }
        }
    }
}

private fun formatCacheSize(bytes: Long): String = when {
    bytes >= (1L shl 30) -> String.format(java.util.Locale.getDefault(), "%.1f GB", bytes / 1073741824.0)
    bytes >= (1L shl 20) -> String.format(java.util.Locale.getDefault(), "%.1f MB", bytes / 1048576.0)
    bytes >= 1024L -> String.format(java.util.Locale.getDefault(), "%.0f KB", bytes / 1024.0)
    else -> "$bytes B"
}