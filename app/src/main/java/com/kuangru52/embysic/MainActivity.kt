package com.kuangru52.embysic

import android.content.Intent
import android.content.pm.ActivityInfo
import android.content.res.Configuration
import android.graphics.Color
import android.os.Bundle
import android.util.Log
import android.widget.Toast
import androidx.activity.compose.setContent
import androidx.annotation.OptIn
import androidx.appcompat.app.AppCompatActivity
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsFocusedAsState
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Visibility
import androidx.compose.material.icons.filled.VisibilityOff
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color as ComposeColor
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.text.input.VisualTransformation
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.core.view.WindowCompat
import androidx.lifecycle.lifecycleScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import androidx.media3.common.util.UnstableApi
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.RequestBody.Companion.toRequestBody
import org.json.JSONObject

class MainActivity : AppCompatActivity() {

    @Suppress("DEPRECATION")
    @OptIn(UnstableApi::class)
    override fun onCreate(savedInstanceState: Bundle?) {
        val isTablet = (resources.configuration.screenLayout and Configuration.SCREENLAYOUT_SIZE_MASK) >= Configuration.SCREENLAYOUT_SIZE_LARGE
        
        // 平板允许旋转，手机强制竖屏
        requestedOrientation = if (isTablet) {
            ActivityInfo.SCREEN_ORIENTATION_FULL_SENSOR
        } else {
            ActivityInfo.SCREEN_ORIENTATION_PORTRAIT
        }

        super.onCreate(savedInstanceState)
        // 深浅色统一跟随系统：应用内的深浅色开关已移除，不再读 app_theme_mode
        androidx.appcompat.app.AppCompatDelegate.setDefaultNightMode(
            androidx.appcompat.app.AppCompatDelegate.MODE_NIGHT_FOLLOW_SYSTEM,
        )

        // 播放质量：每次冷启动都回到转码播放（省流量）。
        // 源码播放只是本次会话里的临时开关，靠播放页连点音质文案 5 次打开，不跨启动保留。
        MediaItemUtils.isForceDirectMode = false
        getSharedPreferences("embysic_prefs", MODE_PRIVATE)
            .edit().putBoolean("play_force_direct", false).apply()

        // 随机 / 循环模式跨启动保留（与 Emby 官方客户端一致），默认不随机、不循环
        PlaybackMode.restore(this)
        
        // 沉浸式与键盘适配
        WindowCompat.setDecorFitsSystemWindows(window, false)
        window.statusBarColor = Color.TRANSPARENT
        window.navigationBarColor = Color.TRANSPARENT
        
        // 检查是否已经登录
        val prefs = getSharedPreferences("embysic_prefs", MODE_PRIVATE)
        val savedServer = prefs.getString("server_url", null)
        val savedToken = prefs.getString("access_token", null)
        val savedUserId = prefs.getString("user_id", null)

        if (!savedServer.isNullOrEmpty() && !savedToken.isNullOrEmpty() && !savedUserId.isNullOrEmpty()) {
            val intent = Intent(this, HomeActivity::class.java)
            intent.addFlags(Intent.FLAG_ACTIVITY_CLEAR_TOP)
            startActivity(intent)
            finish()
            return
        }

        // 使用 Compose 构建登录页面
        setContent {
            LoginScreen(
                onLogin = { server, user, pass -> loginToEmby(server, user, pass) },
            )
        }
    }

    private fun loginToEmby(server: String, username: String, password: String) {
        val cleanServer = if (server.endsWith("/")) server.removeSuffix("/") else server
        val url = "$cleanServer/emby/Users/AuthenticateByName"

        lifecycleScope.launch {
            try {
                val result = withContext(Dispatchers.IO) {
                    val client = OkHttpClient()
                    
                    val json = JSONObject().apply {
                        put("Username", username)
                        put("Pw", password)
                    }

                    val requestBody = json.toString().toRequestBody("application/json".toMediaType())

                    val authHeader = "MediaBrowser Client=\"Embysic\", Device=\"${MediaItemUtils.getDeviceName(this@MainActivity)}\", DeviceId=\"${MediaItemUtils.getDeviceId(this@MainActivity)}\", Version=\"${BuildConfig.VERSION_NAME}\""
                    // Never log authentication headers, login payloads, or credentials.

                    val request = Request.Builder()
                        .url(url)
                        .post(requestBody)
                        .addHeader("X-Emby-Authorization", authHeader)
                        .build()

                    client.newCall(request).execute().use { response ->
                        val responseCode = response.code
                        val responseMessage = response.message
                        val responseBody = response.body?.string()

                        if (response.isSuccessful) {
                            Pair(true, responseBody)
                        } else {
                            // The response body is returned to the UI, but must not be written to logs.
                            val displayError = if (!responseBody.isNullOrBlank()) {
                                responseBody
                            } else {
                                getString(R.string.login_error_code, responseCode, responseMessage ?: "")
                            }
                            Pair(false, displayError)
                        }
                    }
                }

                if (result.first) {
                    val responseBody = result.second
                    val jsonResponse = JSONObject(responseBody ?: "{}")
                    val accessToken = jsonResponse.optString("AccessToken")
                    val userObj = jsonResponse.optJSONObject("User")
                    val userId = userObj?.optString("Id") ?: ""

                    // 保存登录信息
                    val prefs = getSharedPreferences("embysic_prefs", MODE_PRIVATE)
                    prefs.edit().apply {
                        putString("server_url", cleanServer)
                        putString("access_token", accessToken)
                        putString("user_id", userId)
                        apply()
                    }
                    
                    Toast.makeText(this@MainActivity, getString(R.string.login_success), Toast.LENGTH_SHORT).show()

                    @OptIn(UnstableApi::class)
                    val intent = Intent(this@MainActivity, HomeActivity::class.java)
                    intent.addFlags(Intent.FLAG_ACTIVITY_CLEAR_TOP)
                    startActivity(intent)
                    finish()
                } else {
                    val errorMsg = result.second ?: getString(R.string.server_error)
                    Toast.makeText(this@MainActivity, errorMsg, Toast.LENGTH_SHORT).show()
                    Log.w("EmbyLogin", "Authentication failed (HTTP/server response omitted)")
                }
            } catch (e: Exception) {
                Toast.makeText(this@MainActivity, getString(R.string.connect_failed, e.message ?: ""), Toast.LENGTH_SHORT).show()
                Log.e("EmbyLogin", "Login request failed (${e.javaClass.simpleName})")
            }
        }
    }
}

// --- Top Level Composables for Liquid Glass & Previews ---

@Composable
fun LiquidGlassBackdropScaffold(
    backLayerContent: @Composable () -> Unit,
    frontLayerContent: @Composable () -> Unit,
    modifier: Modifier = Modifier,
) {
    Box(modifier = modifier.fillMaxSize()) {
        backLayerContent()
        frontLayerContent()
    }
}

@Composable
fun LoginScreen(
    onLogin: (String, String, String) -> Unit, 
    onAboutClick: (() -> Unit)? = null,
) {
    val configuration = LocalConfiguration.current
    val useTabletLayout = (((configuration.screenLayout and Configuration.SCREENLAYOUT_SIZE_MASK) >= Configuration.SCREENLAYOUT_SIZE_LARGE) 
            && (configuration.orientation == Configuration.ORIENTATION_LANDSCAPE))

    var serverState by remember { mutableStateOf("") }
    var usernameState by remember { mutableStateOf("") }
    var passwordState by remember { mutableStateOf("") }

    val loginIsDark = isSystemInDarkTheme()

    LiquidGlassBackdropScaffold(
        backLayerContent = {
            Box(modifier = Modifier.fillMaxSize()) {
                HoneyGlowBackdrop(isDark = loginIsDark, modifier = Modifier.fillMaxSize())
            }
        },
        frontLayerContent = {
            if (useTabletLayout) {
                TabletLoginLayout(
                    server = serverState,
                    onServerChange = { serverState = it },
                    username = usernameState,
                    onUsernameChange = { usernameState = it },
                    password = passwordState,
                    onPasswordChange = { passwordState = it },
                    onLogin = { onLogin(serverState, usernameState, passwordState) },
                    onAboutClick = onAboutClick,
                )
            } else {
                PhoneLoginLayout(
                    server = serverState,
                    onServerChange = { serverState = it },
                    username = usernameState,
                    onUsernameChange = { usernameState = it },
                    password = passwordState,
                    onPasswordChange = { passwordState = it },
                    onLogin = { onLogin(serverState, usernameState, passwordState) },
                    onAboutClick = onAboutClick,
                )
            }
        },
    )
}

@Composable
fun PhoneLoginLayout(
    server: String,
    onServerChange: (String) -> Unit,
    username: String,
    onUsernameChange: (String) -> Unit,
    password: String,
    onPasswordChange: (String) -> Unit,
    onLogin: () -> Unit,
    onAboutClick: (() -> Unit)? = null,
) {
    val isDark = isSystemInDarkTheme()
    val p = HoneyBead.of(isDark)
    val contentColor = p.ink

    Box(
        modifier = Modifier
            .fillMaxSize()
            .navigationBarsPadding()
            .imePadding(),
    ) {
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(horizontal = 32.dp)
                .statusBarsPadding(),
            horizontalAlignment = Alignment.CenterHorizontally,
        ) {
            Spacer(modifier = Modifier.height(56.dp))

            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = "Emby music player",
                        style = HoneyBead.eyebrow,
                        color = p.ink.copy(alpha = 0.62f),
                    )
                    Spacer(modifier = Modifier.height(2.dp))
                    Text(
                        text = "Embysic",
                        style = HoneyBead.display,
                        color = p.ink,
                    )
                    Spacer(modifier = Modifier.height(6.dp))
                    Text(
                        text = stringResource(R.string.login_tagline),
                        style = HoneyBead.meta,
                        color = p.secondary,
                    )
                }
                RecordRing(isDark = isDark, modifier = Modifier.size(28.dp))
            }

            Spacer(modifier = Modifier.weight(1f))

            LoginForm(
                server = server,
                onServerChange = onServerChange,
                username = username,
                onUsernameChange = onUsernameChange,
                password = password,
                onPasswordChange = onPasswordChange,
                onLogin = onLogin,
            )

            Spacer(modifier = Modifier.height(24.dp))

            AboutUsButton(onAboutClick = onAboutClick)

            Spacer(modifier = Modifier.height(20.dp))

            VersionText()

            Spacer(modifier = Modifier.height(16.dp))
        }
    }
}

@Composable
private fun getLoginBackgroundBrush(): Brush {
    val configuration = LocalConfiguration.current
    val isTabletLandscape = ((configuration.screenLayout and Configuration.SCREENLAYOUT_SIZE_MASK) >= Configuration.SCREENLAYOUT_SIZE_LARGE) 
            && (configuration.orientation == Configuration.ORIENTATION_LANDSCAPE)
    
    val isDark = if (isTabletLandscape) true else isSystemInDarkTheme()
    return if (isDark) {
        Brush.linearGradient(
            colors = listOf(
                ComposeColor(0xFF540004),
                ComposeColor(0xFF2B002B),
                ComposeColor(0xFF000040),
            ),
            start = Offset.Infinite,
            end = Offset.Zero,
        )
    } else {
        Brush.verticalGradient(
            colors = listOf(
                ComposeColor(0xFFCBD9E5),
                ComposeColor(0xFFE3EBF2),
                ComposeColor(0xFFF2F5F8),
            ),
        )
    }
}

@Composable
fun TabletLoginLayout(
    server: String,
    onServerChange: (String) -> Unit,
    username: String,
    onUsernameChange: (String) -> Unit,
    password: String,
    onPasswordChange: (String) -> Unit,
    onLogin: () -> Unit,
    onAboutClick: (() -> Unit)? = null
) {
    val tabletLoginDark = isSystemInDarkTheme()
    val p = HoneyBead.of(tabletLoginDark)
    val contentColor = p.ink

    Box(
        modifier = Modifier
            .fillMaxSize()
            .navigationBarsPadding()
            .imePadding()
    ) {
        Row(modifier = Modifier.fillMaxSize()) {
            Box(
                modifier = Modifier
                    .weight(1f)
                    .fillMaxHeight()
            ) {
                Column(
                    modifier = Modifier
                        .fillMaxSize()
                        .padding(horizontal = 48.dp)
                        .statusBarsPadding(),
                    horizontalAlignment = Alignment.CenterHorizontally
                ) {
                    Spacer(modifier = Modifier.height(64.dp))
                    
                    Text(
                        text = "Embysic",
                        fontSize = 42.sp,
                        fontWeight = FontWeight.Black,
                        color = contentColor
                    )
                    Text(
                        text = stringResource(R.string.login_tagline),
                        fontSize = 14.sp,
                        color = contentColor.copy(alpha = 0.6f),
                        modifier = Modifier.padding(top = 8.dp)
                    )

                    Spacer(modifier = Modifier.weight(1f))

                    LoginForm(
                        server = server,
                        onServerChange = onServerChange,
                        username = username,
                        onUsernameChange = onUsernameChange,
                        password = password,
                        onPasswordChange = onPasswordChange,
                        onLogin = onLogin
                    )

                    Spacer(modifier = Modifier.height(32.dp))
                    AboutUsButton(onAboutClick = onAboutClick)
                    
                    Spacer(modifier = Modifier.height(24.dp))
                    VersionText()
                    Spacer(modifier = Modifier.height(16.dp))
                }
            }

            VerticalDivider()

            Box(
                modifier = Modifier
                    .weight(1f)
                    .fillMaxHeight(),
                contentAlignment = Alignment.Center
            ) {
                Column(horizontalAlignment = Alignment.CenterHorizontally) {
                    Box(contentAlignment = Alignment.Center) {
                        Box(
                            modifier = Modifier
                                .size(320.dp)
                                .background(contentColor.copy(alpha = 0.06f), CircleShape)
                        )
                        Image(
                            painter = painterResource(id = R.drawable.disk),
                            contentDescription = null,
                            modifier = Modifier.size(310.dp)
                        )
                        Surface(
                            modifier = Modifier.size(200.dp),
                            shape = RoundedCornerShape(100.dp),
                            color = contentColor.copy(alpha = 0.1f)
                        ) {
                            Image(
                                painter = painterResource(id = R.drawable.logo),
                                contentDescription = null,
                                modifier = Modifier.padding(20.dp),
                                contentScale = ContentScale.Fit
                            )
                        }
                    }
                    
                    Spacer(modifier = Modifier.height(40.dp))
                    
                    Text(stringResource(R.string.not_playing), color = contentColor.copy(alpha = 0.7f), fontSize = 22.sp, fontWeight = FontWeight.Bold)
                    Text(stringResource(R.string.login_after_hint), color = contentColor.copy(alpha = 0.4f), fontSize = 14.sp)
                    
                    Spacer(modifier = Modifier.height(40.dp))
                    
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Icon(painterResource(id = R.drawable.ic_skip_previous_vector), null, tint = contentColor.copy(alpha = 0.5f), modifier = Modifier.size(44.dp))
                        Spacer(modifier = Modifier.width(32.dp))
                        Icon(painterResource(id = R.drawable.ic_play_vector), null, tint = contentColor.copy(alpha = 0.5f), modifier = Modifier.size(64.dp))
                        Spacer(modifier = Modifier.width(32.dp))
                        Icon(painterResource(id = R.drawable.ic_skip_next_vector), null, tint = contentColor.copy(alpha = 0.5f), modifier = Modifier.size(44.dp))
                    }
                }
            }

            VerticalDivider()

            Box(
                modifier = Modifier
                    .weight(1f)
                    .fillMaxHeight(),
                contentAlignment = Alignment.Center
            ) {
                Column(horizontalAlignment = Alignment.CenterHorizontally) {
                    repeat(5) { i ->
                        Text(
                            if (i == 2) stringResource(R.string.login_feature_1) else "...",
                            color = if (i == 2) contentColor.copy(alpha = 0.7f) else contentColor.copy(alpha = 0.2f),
                            fontSize = if (i == 2) 24.sp else 18.sp,
                            modifier = Modifier.padding(vertical = 12.dp),
                            textAlign = TextAlign.Center
                        )
                    }
                }
            }
        }
    }
}

@Composable
fun VerticalDivider() {
    val configuration = LocalConfiguration.current
    val isTabletLandscape = ((configuration.screenLayout and Configuration.SCREENLAYOUT_SIZE_MASK) >= Configuration.SCREENLAYOUT_SIZE_LARGE)
            && (configuration.orientation == Configuration.ORIENTATION_LANDSCAPE)
    
    val isDark = if (isTabletLandscape) true else isSystemInDarkTheme()
    val p = HoneyBead.of(isDark)
    Box(
        modifier = Modifier
            .fillMaxHeight()
            .width(1.dp)
            .padding(vertical = 64.dp)
            .background(p.hairline)
    )
}

@Composable
fun LoginForm(
    server: String,
    onServerChange: (String) -> Unit,
    username: String,
    onUsernameChange: (String) -> Unit,
    password: String,
    onPasswordChange: (String) -> Unit,
    onLogin: () -> Unit
) {
    val configuration = LocalConfiguration.current
    val isTabletLandscape = ((configuration.screenLayout and Configuration.SCREENLAYOUT_SIZE_MASK) >= Configuration.SCREENLAYOUT_SIZE_LARGE) 
            && (configuration.orientation == Configuration.ORIENTATION_LANDSCAPE)
    
    val isDark = if (isTabletLandscape) true else isSystemInDarkTheme()
    val p = HoneyBead.of(isDark)
    val contentColor = p.ink

    Column {
        Surface(
            modifier = Modifier
                .fillMaxWidth()
                .clip(HoneyBead.cardShape)
                .border(1.dp, p.hairline, HoneyBead.cardShape),
            color = p.surface,
            tonalElevation = 0.dp
        ) {
            Column(modifier = Modifier.padding(16.dp)) {
                LoginInput(
                    value = server,
                    onValueChange = onServerChange,
                    placeholder = stringResource(R.string.server_address_hint),
                    isPassword = false
                )
                Spacer(modifier = Modifier.height(8.dp))
                LoginInput(
                    value = username,
                    onValueChange = onUsernameChange,
                    placeholder = stringResource(R.string.username),
                    isPassword = false
                )
                Spacer(modifier = Modifier.height(8.dp))
                LoginInput(
                    value = password,
                    onValueChange = onPasswordChange,
                    placeholder = stringResource(R.string.password),
                    isPassword = true
                )
            }
        }

        Spacer(modifier = Modifier.height(20.dp))

        Surface(
            onClick = onLogin,
            modifier = Modifier
                .fillMaxWidth()
                .height(HoneyBead.buttonHeight)
                .clip(HoneyBead.buttonShape),
            color = p.ink,
            tonalElevation = 0.dp
        ) {
            Box(
                modifier = Modifier.fillMaxSize(),
                contentAlignment = Alignment.Center
            ) {
                Text(
                    stringResource(R.string.login_button),
                    style = HoneyBead.button,
                    color = p.canvas,
                )
            }
        }
    }
}

@Composable
fun AboutUsButton(onAboutClick: (() -> Unit)? = null) {
    val configuration = LocalConfiguration.current
    val isTabletLandscape = ((configuration.screenLayout and Configuration.SCREENLAYOUT_SIZE_MASK) >= Configuration.SCREENLAYOUT_SIZE_LARGE) 
            && (configuration.orientation == Configuration.ORIENTATION_LANDSCAPE)
    
    val isDark = if (isTabletLandscape) true else isSystemInDarkTheme()
    val p = HoneyBead.of(isDark)

    val interactionSource = remember { MutableInteractionSource() }
    val isFocused by interactionSource.collectIsFocusedAsState()
    val context = LocalContext.current

    Surface(
        onClick = {
            if (onAboutClick != null) {
                onAboutClick()
            } else {
                val intent = Intent(context, DonationActivity::class.java)
                context.startActivity(intent)
            }
        },
        interactionSource = interactionSource,
        modifier = Modifier
            .height(HoneyBead.compactButtonHeight + 4.dp)
            .padding(horizontal = if (isFocused) 0.dp else 4.dp),
        shape = RoundedCornerShape(999.dp),
        color = if (isFocused) p.accent.copy(alpha = 0.14f) else p.surface.copy(alpha = 0.7f),
        border = BorderStroke(
            if (isFocused) 2.dp else 1.dp,
            if (isFocused) p.accent else p.hairline
        ),
        tonalElevation = 0.dp
    ) {
        Box(
            modifier = Modifier
                .fillMaxHeight()
                .padding(horizontal = 28.dp),
            contentAlignment = Alignment.Center
        ) {
            Text(
                text = "About Us",
                color = if (isFocused) p.accent else p.secondary,
                fontSize = 14.sp,
                fontWeight = if (isFocused) FontWeight.Bold else FontWeight.Medium
            )
        }
    }
}

@Composable
fun VersionText() {
    val configuration = LocalConfiguration.current
    val isTabletLandscape = ((configuration.screenLayout and Configuration.SCREENLAYOUT_SIZE_MASK) >= Configuration.SCREENLAYOUT_SIZE_LARGE) 
            && (configuration.orientation == Configuration.ORIENTATION_LANDSCAPE)
    
    val isDark = if (isTabletLandscape) true else isSystemInDarkTheme()
    val p = HoneyBead.of(isDark)
    Text(
        text = "Embysic  ${BuildConfig.VERSION_NAME}",
        color = p.tertiary,
        fontSize = 12.sp,
        fontWeight = FontWeight.Normal
    )
}

@Composable
fun LoginInput(
    value: String,
    onValueChange: (String) -> Unit,
    placeholder: String,
    isPassword: Boolean
) {
    var passwordVisible by remember { mutableStateOf(value = false) }
    val configuration = LocalConfiguration.current
    val isTabletLandscape = ((configuration.screenLayout and Configuration.SCREENLAYOUT_SIZE_MASK) >= Configuration.SCREENLAYOUT_SIZE_LARGE) 
            && (configuration.orientation == Configuration.ORIENTATION_LANDSCAPE)
    
    val isDark = if (isTabletLandscape) true else isSystemInDarkTheme()
    val p = HoneyBead.of(isDark)
    val contentColor = p.ink

    TextField(
        value = value,
        onValueChange = onValueChange,
        modifier = Modifier.fillMaxWidth(),
        textStyle = TextStyle(
            textAlign = TextAlign.Start, 
            color = contentColor,
            fontSize = 16.sp
        ),
        placeholder = { 
            Text(
                placeholder, 
                color = p.tertiary,
                fontSize = 16.sp
            ) 
        },
        visualTransformation = if (isPassword && !passwordVisible) PasswordVisualTransformation() else VisualTransformation.None,
        trailingIcon = if (isPassword) {
            {
                val image = if (passwordVisible)
                    Icons.Filled.Visibility
                else Icons.Filled.VisibilityOff

                val description = if (passwordVisible) stringResource(R.string.cd_hide_password) else stringResource(R.string.cd_show_password)

                IconButton(onClick = { passwordVisible = !passwordVisible }) {
                    Icon(imageVector = image, contentDescription = description, tint = contentColor.copy(alpha = 0.4f))
                }
            }
        } else null,
        colors = TextFieldDefaults.colors(
            focusedContainerColor = ComposeColor.Transparent,
            unfocusedContainerColor = ComposeColor.Transparent,
            disabledContainerColor = ComposeColor.Transparent,
            focusedIndicatorColor = contentColor.copy(alpha = 0.4f),
            unfocusedIndicatorColor = contentColor.copy(alpha = 0.1f),
            focusedTextColor = contentColor,
            unfocusedTextColor = contentColor
        ),
        singleLine = true
    )
}

// --- Preview Composables ---

@Preview(name = "Phone Login Preview", showBackground = true)
@Composable
fun PhoneLoginPreview() {
    MaterialTheme {
        LoginScreen(
            onLogin = { _, _, _ -> }
        )
    }
}

@Preview(
    name = "Tablet Login Preview",
    device = "spec:width=1280dp,height=800dp,dpi=240",
    showBackground = true
)
@Composable
fun TabletLoginPreview() {
    MaterialTheme {
        LoginScreen(
            onLogin = { _, _, _ -> }
        )
    }
}
