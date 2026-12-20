package com.ouac.app.ui.theme

import androidx.compose.ui.text.font.Font
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontStyle
import androidx.compose.ui.text.font.FontWeight
import com.ouac.app.R

/**
 * 内置字体（不使用系统字体）。
 *
 * - JetBrains Mono（SIL OFL 1.1）：等宽、斜线零、连字风格，科技感强，
 *   用于代码 / 终端 / 数字 / 英文标题。
 * - Noto Sans SC（SIL OFL 1.1，已裁剪至 GB2312 常用字）：中文正文回退字体。
 *
 * 组合策略：FontFamily 按列表顺序匹配字形，JetBrains Mono 负责拉丁与符号，
 * 缺失的中文字形自动回退到 Noto Sans SC。这样英文/数字呈现科技风斜线零，
 * 中文仍有内置字形，全程不依赖系统字体。
 */
object AppFonts {

    /** 等宽科技字体（代码、终端、数字、命令） */
    val Mono = FontFamily(
        Font(R.font.jetbrains_mono_regular, FontWeight.Normal),
        Font(R.font.jetbrains_mono_bold, FontWeight.Bold),
        Font(R.font.jetbrains_mono_italic, FontWeight.Normal, FontStyle.Italic)
    )

    /** 中文正文：Noto Sans SC 优先，JetBrains Mono 兜底拉丁 */
    val Chinese = FontFamily(
        Font(R.font.noto_sans_sc_subset, FontWeight.Normal),
        Font(R.font.jetbrains_mono_regular, FontWeight.Normal)
    )

    /**
     * 全局默认字体：拉丁/符号先走 JetBrains Mono（科技风），
     * 中文回退 Noto Sans SC。
     */
    val Default = FontFamily(
        Font(R.font.jetbrains_mono_regular, FontWeight.Normal),
        Font(R.font.noto_sans_sc_subset, FontWeight.Normal),
        Font(R.font.jetbrains_mono_bold, FontWeight.Bold),
        Font(R.font.jetbrains_mono_italic, FontWeight.Normal, FontStyle.Italic)
    )
}
