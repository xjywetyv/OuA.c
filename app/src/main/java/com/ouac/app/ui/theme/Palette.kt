package com.ouac.app.ui.theme

import androidx.compose.material3.ColorScheme
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.graphics.toArgb

/**
 * 设计系统移植自 Eta（GPL-3.0, Mangi-11/Eta）的配色理念：
 * - 强调色种子（8 色 + 系统动态）
 * - 配色风格（灵动/鲜艳/中性/表现/单色）
 * - 纯黑（AMOLED）背景
 * 这里用轻量 HSV 方案生成 Material 3 tonal 色阶，不引入 Miuix 重依赖。
 */

/** 强调色种子色，色值对齐 Eta 的 AppearanceAccentColor */
enum class AccentSeed(val label: String, val seed: Long?) {
    SYSTEM("跟随系统", null),
    BLUE("蓝", 0xFF4285F4),
    PURPLE("紫", 0xFF7C4DFF),
    PINK("粉", 0xFFE91E63),
    RED("红", 0xFFEA4335),
    ORANGE("橙", 0xFFFF5722),
    YELLOW("黄", 0xFFFBBC04),
    GREEN("绿", 0xFF34A853),
    TEAL("青", 0xFF00BCD4);

    companion object {
        fun from(name: String): AccentSeed =
            values().find { it.name == name } ?: SYSTEM
    }
}

/** 配色风格，对齐 Eta 的 AppearancePaletteStyle */
enum class PaletteStyle(val label: String) {
    TONAL_SPOT("灵动"),
    VIBRANT("鲜艳"),
    NEUTRAL("中性"),
    EXPRESSIVE("表现"),
    MONOCHROME("单色");

    companion object {
        fun from(name: String): PaletteStyle =
            values().find { it.name == name } ?: TONAL_SPOT
    }
}

private fun hsv(h: Float, s: Float, v: Float): Color {
    val argb = android.graphics.Color.HSVToColor(
        floatArrayOf(((h % 360f) + 360f) % 360f, s.coerceIn(0f, 1f), v.coerceIn(0f, 1f))
    )
    return Color(argb)
}

private fun Color.toHsv(): FloatArray {
    val out = floatArrayOf(0f, 0f, 0f)
    android.graphics.Color.colorToHSV(this.toArgb(), out)
    return out
}

/** 根据底色明度选择可读的前景文字色 */
private fun onColor(c: Color): Color =
    if (c.luminance() > 0.5f) Color(0xFF1B1930) else Color(0xFFFFFFFF)

/**
 * 由种子色 + 配色风格派生完整 ColorScheme。
 * @param pureBlack 深色模式启用纯黑背景（AMOLED 省电）
 */
fun colorSchemeFromSeed(
    seed: Color,
    style: PaletteStyle,
    dark: Boolean,
    pureBlack: Boolean
): ColorScheme {
    val hsv = seed.toHsv()
    var h = hsv[0]
    var s = hsv[1]
    when (style) {
        PaletteStyle.TONAL_SPOT -> Unit
        PaletteStyle.VIBRANT -> s = (s * 1.28f).coerceAtMost(1f)
        PaletteStyle.NEUTRAL -> s *= 0.35f
        PaletteStyle.EXPRESSIVE -> { h += 90f; s = (s * 0.92f).coerceAtMost(1f) }
        PaletteStyle.MONOCHROME -> s = 0.04f
    }

    fun tone(v: Float, satScale: Float = 1f, hueOffset: Float = 0f) =
        hsv(h + hueOffset, (s * satScale).coerceIn(0f, 1f), v)

    val tertHue = 60f
    return if (dark) {
        val primary = tone(0.82f)
        val secondary = tone(0.62f, 0.55f)
        val tertiary = tone(0.80f, 0.85f, tertHue)
        darkColorScheme(
            primary = primary,
            onPrimary = onColor(primary),
            primaryContainer = tone(0.34f),
            onPrimaryContainer = tone(0.92f),
            secondary = secondary,
            onSecondary = onColor(secondary),
            secondaryContainer = tone(0.30f, 0.55f),
            onSecondaryContainer = tone(0.86f, 0.55f),
            tertiary = tertiary,
            onTertiary = onColor(tertiary),
            tertiaryContainer = tone(0.32f, 0.85f, tertHue),
            onTertiaryContainer = tone(0.90f, 0.85f, tertHue),
            background = if (pureBlack) Color.Black else Color(0xFF141414),
            onBackground = Color(0xFFE6E6E6),
            surface = if (pureBlack) Color.Black else Color(0xFF1C1C1C),
            onSurface = Color(0xFFE6E6E6),
            surfaceVariant = if (pureBlack) Color(0xFF191919) else Color(0xFF27272C),
            onSurfaceVariant = Color(0xFFC5C5CE),
            error = Color(0xFFFF6B6B),
            onError = Color(0xFF3D0000),
            errorContainer = Color(0xFF8B1A1A),
            onErrorContainer = Color(0xFFFFDAD6),
            outline = Color(0xFF6E6E78),
            outlineVariant = Color(0xFF3A3A42),
        )
    } else {
        val primary = tone(0.52f)
        val secondary = tone(0.56f, 0.5f)
        val tertiary = tone(0.54f, 0.85f, tertHue)
        lightColorScheme(
            primary = primary,
            onPrimary = onColor(primary),
            primaryContainer = tone(0.90f),
            onPrimaryContainer = tone(0.20f),
            secondary = secondary,
            onSecondary = onColor(secondary),
            secondaryContainer = tone(0.92f, 0.5f),
            onSecondaryContainer = tone(0.22f, 0.5f),
            tertiary = tertiary,
            onTertiary = onColor(tertiary),
            tertiaryContainer = tone(0.92f, 0.85f, tertHue),
            onTertiaryContainer = tone(0.22f, 0.85f, tertHue),
            // Eta 风格：浅灰画布 + 纯白卡片 + 克制的灰色文字
            background = Color(0xFFF5F6F8),
            onBackground = Color(0xFF1A1C1E),
            surface = Color(0xFFFFFFFF),
            onSurface = Color(0xFF1A1C1E),
            surfaceVariant = Color(0xFFF0F1F3),
            onSurfaceVariant = Color(0xFF8A8D93),
            error = Color(0xFFE5484D),
            onError = Color(0xFFFFFFFF),
            errorContainer = Color(0xFFFFE4E4),
            onErrorContainer = Color(0xFF8B1A1A),
            outline = Color(0xFFC7C9CD),
            outlineVariant = Color(0xFFE7E8EB),
        )
    }
}

/** 语义状态色，移植自 Eta 的 StatusColors（Google 标准色系，饱和度克制） */
object StatusColors {
    val Success = Color(0xFF34A853)
    val Warning = Color(0xFFF9AB00)
    val Error = Color(0xFFEA4335)
    val Idle = Color(0xFF9AA0A6)
}

/**
 * Eta 风格彩色图标色板：设置页每项使用不同颜色的小圆角图标，
 * 对应截图中「模型提供商=蓝色 / 记忆=橙色 / Skills=绿色 / 定时任务=蓝色」等。
 */
object EtaColors {
    val Blue = Color(0xFF3B82F6)
    val Indigo = Color(0xFF6366F1)
    val Cyan = Color(0xFF06B6D4)
    val Teal = Color(0xFF14B8A6)
    val Green = Color(0xFF22A06B)
    val Amber = Color(0xFFF5A524)
    val Orange = Color(0xFFF97316)
    val Pink = Color(0xFFEC4899)
    val Purple = Color(0xFF8B5CF6)
    val Red = Color(0xFFE5484D)
    val Slate = Color(0xFF64748B)
}
