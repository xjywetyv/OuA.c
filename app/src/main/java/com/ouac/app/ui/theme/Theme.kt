package com.ouac.app.ui.theme

import android.app.Activity
import android.os.Build
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.material3.ColorScheme
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.dynamicDarkColorScheme
import androidx.compose.material3.dynamicLightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.SideEffect
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.material3.LocalTextStyle
import androidx.core.view.WindowCompat

// 兼容旧代码引用的品牌色
val Purple40 = Color(0xFF8A7BFF)
val Purple80 = Color(0xFFCFC4FF)
val PurpleGrey40 = Color(0xFF4A4458)
val Teal40 = Color(0xFF3DDC97)
val Teal80 = Color(0xFFA6F5D0)

/** 主题模式：跟随系统 / 浅色 / 深色 */
enum class ThemeMode { SYSTEM, LIGHT, DARK }

@Composable
fun OuACTheme(
    themeMode: ThemeMode = ThemeMode.SYSTEM,
    accentSeed: AccentSeed = AccentSeed.SYSTEM,
    paletteStyle: PaletteStyle = PaletteStyle.TONAL_SPOT,
    pureBlack: Boolean = false,
    dynamicColor: Boolean = true,
    content: @Composable () -> Unit
) {
    val darkTheme = when (themeMode) {
        ThemeMode.SYSTEM -> isSystemInDarkTheme()
        ThemeMode.LIGHT -> false
        ThemeMode.DARK -> true
    }
    val context = LocalContext.current
    // 系统动态色：仅当选择「跟随系统」强调色且系统支持时启用（Eta Monet 行为）
    val useDynamic = dynamicColor &&
        accentSeed == AccentSeed.SYSTEM &&
        Build.VERSION.SDK_INT >= Build.VERSION_CODES.S
    val colorScheme: ColorScheme = when {
        useDynamic && darkTheme -> dynamicDarkColorScheme(context)
        useDynamic -> dynamicLightColorScheme(context)
        accentSeed.seed != null -> colorSchemeFromSeed(
            seed = Color(accentSeed.seed),
            style = paletteStyle,
            dark = darkTheme,
            pureBlack = pureBlack
        )
        // 强调色=跟随系统但系统不支持动态色时，回退到品牌紫
        darkTheme -> colorSchemeFromSeed(Purple40, paletteStyle, true, pureBlack)
        else -> colorSchemeFromSeed(Purple40, paletteStyle, false, pureBlack)
    }

    val view = LocalView.current
    if (!view.isInEditMode) {
        SideEffect {
            val window = (view.context as Activity).window
            window.statusBarColor = Color.Transparent.toArgb()
            window.navigationBarColor = colorScheme.surface.toArgb()
            WindowCompat.getInsetsController(window, view).apply {
                isAppearanceLightStatusBars = !darkTheme
                isAppearanceLightNavigationBars = !darkTheme
            }
        }
    }
    MaterialTheme(
        colorScheme = colorScheme,
        typography = Typography
    ) {
        // 全局兜底：任何未显式指定 fontFamily 的 Text 都强制走内置字体，
        // 避免个别组件漏写时回退到系统字体。已显式指定的不受影响。
        CompositionLocalProvider(
            LocalTextStyle provides TextStyle(fontFamily = AppFonts.Default)
        ) {
            content()
        }
    }
}
