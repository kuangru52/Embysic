package com.kuangru52.embysic

import android.content.Context
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.graphics.Color

/**
 * 一套从同一个色相推出的页面配色。
 *
 * 换主题色不是给某个小圆点上色，而是整页换：
 * 页头那层渐变（honeyDeep → honey → honeySoft → canvas）、卡片上的胶囊、
 * 海报里的圆点、进度条填充，连同墨环珠子、播放波形、收藏指示灯。
 */
data class HoneyTheme(
    val honey: Color,
    val honeyDeep: Color,
    val honeySoft: Color,
    val cream: Color,
    val accent: Color,
)

/** 一个主题 = 浅色一套 + 深色一套，色板都手工压过饱和度，避免刺眼的纯色。 */
data class HoneyAccentOption(
    val id: String,
    @androidx.annotation.StringRes val labelRes: Int,
    val light: HoneyTheme,
    val dark: HoneyTheme,
) {
    fun theme(isDark: Boolean): HoneyTheme = if (isDark) dark else light
}

object HoneyAccentStore {

    private const val PREFS = "embysic_prefs"
    private const val KEY = "theme_hue_id"

    private fun theme(
        deep: Long,
        honey: Long,
        soft: Long,
        cream: Long,
        accent: Long,
    ) = HoneyTheme(
        honeyDeep = Color(deep),
        honey = Color(honey),
        honeySoft = Color(soft),
        cream = Color(cream),
        accent = Color(accent),
    )

    /** 十二档：蜂蜜金是规范原色，Emby 绿取自服务器品牌绿，其余按同一明度层级配的邻近色。两行六颗刚好铺满。 */
    val options: List<HoneyAccentOption> = listOf(
        HoneyAccentOption(
            id = "amber",
            labelRes = R.string.accent_amber,
            light = theme(0xFFFFB81F, 0xFFFFC83A, 0xFFFFE08C, 0xFFFFF4D6, 0xFFD8860A),
            dark = theme(0xFFC98E10, 0xFFE0A51F, 0xFF4A3A12, 0xFF2E2815, 0xFFFFC83A),
        ),
        HoneyAccentOption(
            id = "peach",
            labelRes = R.string.accent_peach,
            light = theme(0xFFFF9C6E, 0xFFFFAF85, 0xFFFFD9C6, 0xFFFFF0E8, 0xFFD97044),
            dark = theme(0xFFB9663F, 0xFFD97E50, 0xFF472A1D, 0xFF2C1A12, 0xFFFFAF85),
        ),
        HoneyAccentOption(
            id = "rose",
            labelRes = R.string.accent_berry,
            light = theme(0xFFE25273, 0xFFE9708D, 0xFFF7C0CD, 0xFFFBE6EC, 0xFFC13B5B),
            dark = theme(0xFFA63F58, 0xFFC24A66, 0xFF45202A, 0xFF2B1419, 0xFFF08DA6),
        ),
        HoneyAccentOption(
            id = "pink",
            labelRes = R.string.accent_rose,
            light = theme(0xFFD173A3, 0xFFDD8CB3, 0xFFF2CCDD, 0xFFFAEAF1, 0xFFAF5482),
            dark = theme(0xFFA65980, 0xFFC16996, 0xFF3E2433, 0xFF27151F, 0xFFE29EBF),
        ),
        HoneyAccentOption(
            id = "violet",
            labelRes = R.string.accent_dusk,
            light = theme(0xFF8663CF, 0xFF9C7ED9, 0xFFD6C8F0, 0xFFEEE8F9, 0xFF6B49B0),
            dark = theme(0xFF6A4DA5, 0xFF7C5CBE, 0xFF2A2141, 0xFF1A142B, 0xFFA98CEA),
        ),
        HoneyAccentOption(
            id = "indigo",
            labelRes = R.string.accent_indigo,
            light = theme(0xFF5A67CE, 0xFF7883D9, 0xFFCBD0F0, 0xFFE9EBF9, 0xFF414DA3),
            dark = theme(0xFF4C57A3, 0xFF5B66BE, 0xFF202441, 0xFF14162B, 0xFF8B95EB),
        ),
        HoneyAccentOption(
            id = "ocean",
            labelRes = R.string.accent_lake,
            light = theme(0xFF4A84DA, 0xFF6B9CE3, 0xFFC5D7F1, 0xFFE6EEF9, 0xFF2F63A6),
            dark = theme(0xFF4470AC, 0xFF5183C9, 0xFF1B2B42, 0xFF111C2C, 0xFF7FA9F0),
        ),
        HoneyAccentOption(
            id = "teal",
            labelRes = R.string.accent_turquoise,
            light = theme(0xFF2FA395, 0xFF4BB6A9, 0xFFBEE4DF, 0xFFE4F3F0, 0xFF237F75),
            dark = theme(0xFF34847A, 0xFF3F9A8F, 0xFF193B37, 0xFF102523, 0xFF5FC9BD),
        ),
        HoneyAccentOption(
            id = "emby",
            labelRes = R.string.accent_emby,
            // 基准色 #FF53B54D：渐变中段就是它本身，深浅两套都以它为锚点。
            light = theme(0xFF43A33E, 0xFF53B54D, 0xFFC9E9C6, 0xFFEAF5E9, 0xFF3A8A35),
            dark = theme(0xFF3F8F3A, 0xFF53B54D, 0xFF213A1F, 0xFF152612, 0xFF7CD675),
        ),
        HoneyAccentOption(
            id = "lime",
            labelRes = R.string.accent_sprout,
            light = theme(0xFF7FA82E, 0xFF97BF3C, 0xFFDCEBC0, 0xFFF2F8E4, 0xFF648A1E),
            dark = theme(0xFF6D9128, 0xFF8CB033, 0xFF2D3818, 0xFF1C2410, 0xFFB6D96A),
        ),
        HoneyAccentOption(
            id = "sand",
            labelRes = R.string.accent_sand,
            light = theme(0xFFB08968, 0xFFC49B79, 0xFFEADCCB, 0xFFF7F1E8, 0xFF8E6845),
            dark = theme(0xFF8A6A4F, 0xFFA9835F, 0xFF35291F, 0xFF211913, 0xFFD9B48C),
        ),
        HoneyAccentOption(
            id = "graphite",
            labelRes = R.string.accent_graphite,
            light = theme(0xFF8A877F, 0xFFA19E95, 0xFFDBD9D3, 0xFFEFEEE9, 0xFF514E48),
            dark = theme(0xFF76736C, 0xFF8B877F, 0xFF2E2C28, 0xFF1E1C19, 0xFFD7D3CA),
        ),
    )

    private var loaded = false

    var selectedId by mutableStateOf("amber")
        private set

    fun ensureLoaded(ctx: Context) {
        if (loaded) return
        loaded = true
        val saved = ctx.getSharedPreferences(PREFS, Context.MODE_PRIVATE).getString(KEY, null)
        if (options.any { it.id == saved }) selectedId = saved!!
    }

    fun select(ctx: Context, id: String) {
        if (options.none { it.id == id }) return
        selectedId = id
        ctx.getSharedPreferences(PREFS, Context.MODE_PRIVATE)
            .edit()
            .putString(KEY, id)
            .apply()
    }

    /** 当前色板。读的是 Compose 状态，用到 honey / accent 的界面会跟着重组。 */
    fun theme(isDark: Boolean): HoneyTheme = themeFor(selectedId, isDark)

    /** 某个候选色的色板，用来画色点上的小预览渐变。 */
    fun themeFor(id: String, isDark: Boolean): HoneyTheme {
        val option = options.firstOrNull { it.id == id } ?: options.first()
        return option.theme(isDark)
    }
}