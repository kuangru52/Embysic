package com.kuangru52.embysic

import android.content.ContentValues
import android.content.Context
import android.content.Intent
import android.content.pm.ActivityInfo
import android.content.res.Configuration
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.RenderEffect
import android.graphics.Shader
import android.graphics.Color as AndroidColor
import android.net.Uri
import android.os.Build
import android.os.Bundle
import android.provider.MediaStore
import android.view.View
import android.view.ViewGroup
import android.view.WindowManager
import android.widget.ImageView
import android.widget.Toast
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.annotation.OptIn
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.core.net.toUri
import androidx.lifecycle.lifecycleScope
import androidx.media3.common.util.UnstableApi
import coil.load
import jp.wasabeef.transformers.coil.BlurTransformation
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.io.OutputStream

@OptIn(UnstableApi::class)
class DonationActivity : ComponentActivity() {

    private val aliPayCode = "a6x04287fr0sxv9zqrc0m31"
    private val telegramUrl = "https://t.me/+FFEviJJq9GkyOWFl"
    private val qqGroupId = "1027610757"
    private val githubUrl = "https://github.com/kuangru52/Embysic"

    override fun onCreate(savedInstanceState: Bundle?) {
        val isTablet = (resources.configuration.screenLayout and Configuration.SCREENLAYOUT_SIZE_MASK) >= Configuration.SCREENLAYOUT_SIZE_LARGE
        requestedOrientation = if (isTablet) {
            ActivityInfo.SCREEN_ORIENTATION_FULL_SENSOR
        } else {
            ActivityInfo.SCREEN_ORIENTATION_PORTRAIT
        }

        super.onCreate(savedInstanceState)

        @Suppress("DEPRECATION")
        window.apply {
            clearFlags(WindowManager.LayoutParams.FLAG_TRANSLUCENT_STATUS)
            addFlags(WindowManager.LayoutParams.FLAG_DRAWS_SYSTEM_BAR_BACKGROUNDS)
            decorView.systemUiVisibility = View.SYSTEM_UI_FLAG_LAYOUT_FULLSCREEN or View.SYSTEM_UI_FLAG_LAYOUT_STABLE
            statusBarColor = AndroidColor.TRANSPARENT
        }

        setContent {
            val isDark = androidx.compose.foundation.isSystemInDarkTheme()
            // 仓库里最新的 release；查到且比当前版本新，就在版本号右边挂一个「可更新」胶囊
            var latestRelease by remember { mutableStateOf<GithubRelease?>(null) }
            var showUpdateDialog by remember { mutableStateOf(false) }
            LaunchedEffect(Unit) {
                runCatching { RetrofitClient.githubApi.getLatestRelease() }.getOrNull()?.let { release ->
                    val latestVersion = release.tag_name.removePrefix("v").removePrefix("V")
                    if (isNewerVersion(latestVersion)) latestRelease = release
                }
            }
            DonationScreen(
                onAlipayClick = { donateToAlipaySafe() },
                onWeChatClick = { saveWeChatCodeToGallery() },
                onQQClick = { joinQQGroup() },
                onBackClick = { finish() },
                githubUrl = githubUrl,
                onGithubClick = { openLink(githubUrl) },
                updateAvailable = latestRelease != null,
                onUpdateClick = { showUpdateDialog = true },
            )
            GlassUpdateDialog(
                release = if (showUpdateDialog) latestRelease else null,
                isDark = isDark,
                onDismiss = { showUpdateDialog = false },
                onUpdate = { release ->
                    openLink(release.html_url)
                    showUpdateDialog = false
                },
            )
        }
    }

    private fun openLink(url: String) {
        try {
            startActivity(Intent(Intent.ACTION_VIEW, url.toUri()))
        } catch (_: Exception) {
            Toast.makeText(this, getString(R.string.cannot_open_link), Toast.LENGTH_SHORT).show()
        }
    }

    /** 语义化版本逐段比较，和主界面设置页的检测逻辑保持一致。 */
    private fun isNewerVersion(latestVersion: String): Boolean {
        val currentParts = BuildConfig.VERSION_NAME.split(".").map { it.toIntOrNull() ?: 0 }
        val latestParts = latestVersion.split(".").map { it.toIntOrNull() ?: 0 }
        val maxLength = maxOf(currentParts.size, latestParts.size)
        for (i in 0 until maxLength) {
            val currentPart = currentParts.getOrElse(i) { 0 }
            val latestPart = latestParts.getOrElse(i) { 0 }
            if (latestPart > currentPart) return true
            if (latestPart < currentPart) return false
        }
        return false
    }

    private fun openUrl() {
        try {
            val intent = Intent(Intent.ACTION_VIEW, telegramUrl.toUri())
            startActivity(intent)
        } catch (_: Exception) {
            Toast.makeText(this, getString(R.string.cannot_open_link), Toast.LENGTH_SHORT).show()
        }
    }

    private fun openTelegram() {
        openUrl()
    }

    private fun joinQQGroup() {
        try {
            val url = "mqqapi://card/show_pslcard?src_type=internal&version=1&uin=$qqGroupId&card_type=group&source=qrcode"
            val intent = Intent(Intent.ACTION_VIEW, url.toUri())
            intent.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            startActivity(intent)
        } catch (_: Exception) {
            Toast.makeText(this, getString(R.string.qq_not_installed), Toast.LENGTH_SHORT).show()
        }
    }

    private fun saveWeChatCodeToGallery() {
        lifecycleScope.launch(Dispatchers.IO) {
            try {
                val bitmap = BitmapFactory.decodeResource(resources, R.drawable.wechat)
                val fileName = "Embysic_WeChat_Donate_${System.currentTimeMillis()}.png"
                
                val contentValues = ContentValues().apply {
                    put(MediaStore.Images.Media.DISPLAY_NAME, fileName)
                    put(MediaStore.Images.Media.MIME_TYPE, "image/png")
                    if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
                        put(MediaStore.Images.Media.RELATIVE_PATH, "Pictures/Embysic")
                        put(MediaStore.Images.Media.IS_PENDING, 1)
                    }
                }

                val resolver = contentResolver
                val uri = resolver.insert(MediaStore.Images.Media.EXTERNAL_CONTENT_URI, contentValues)

                uri?.let {
                    val outputStream: OutputStream? = resolver.openOutputStream(it)
                    outputStream?.use { stream ->
                        bitmap.compress(Bitmap.CompressFormat.PNG, 100, stream)
                    }

                    if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
                        contentValues.clear()
                        contentValues.put(MediaStore.Images.Media.IS_PENDING, 0)
                        resolver.update(it, contentValues, null, null)
                    }

                    withContext(Dispatchers.Main) {
                        Toast.makeText(this@DonationActivity, getString(R.string.wechat_code_saved), Toast.LENGTH_LONG).show()
                    }
                } ?: throw Exception("Failed to create MediaStore entry")

            } catch (_: Exception) {
                withContext(Dispatchers.Main) {
                    Toast.makeText(this@DonationActivity, getString(R.string.save_failed), Toast.LENGTH_SHORT).show()
                }
            }
        }
    }

    private fun donateToAlipaySafe() {
        try {
            val alipayIntent = packageManager.getLaunchIntentForPackage("com.eg.android.AlipayGphone")
            
            if (alipayIntent != null) {
                val qrUrl = "https://qr.alipay.com/$aliPayCode"
                val intentUrl = "https://render.alipay.com/p/s/i/?scheme=" + 
                               Uri.encode("alipays://platformapi/startapp?saId=10000007&qrcode=" + Uri.encode(qrUrl))

                val intent = Intent(Intent.ACTION_VIEW, intentUrl.toUri())
                intent.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
                startActivity(intent)
            } else {
                Toast.makeText(this, getString(R.string.alipay_not_installed), Toast.LENGTH_LONG).show()
                val webIntent = Intent(Intent.ACTION_VIEW, "https://ds.alipay.com/".toUri())
                startActivity(webIntent)
            }
        } catch (_: Exception) {
            Toast.makeText(this, getString(R.string.alipay_jump_failed), Toast.LENGTH_SHORT).show()
        }
    }
}
