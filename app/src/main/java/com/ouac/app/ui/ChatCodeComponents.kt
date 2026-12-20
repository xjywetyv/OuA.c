package com.ouac.app.ui

import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import android.view.ViewGroup
import android.webkit.WebView
import android.webkit.WebViewClient
import androidx.compose.animation.animateContentSize
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.ContentCopy
import androidx.compose.material.icons.filled.ExpandLess
import androidx.compose.material.icons.filled.ExpandMore
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.Visibility
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.TextUnit
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.viewinterop.AndroidView
import com.ouac.app.OuAApplication
import com.ouac.app.ui.theme.AppFonts
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch

/**
 * 聊天富文本组件集。
 *
 * 这几个 Composable 是**公开、可复用、零侵入**的：任何消息（AI 回复、用户消息、
 * 技能说明、沙盒说明等）只要把一段可能含 ``` 代码块的文本交给 [RichMessageText]，
 * 就能直接渲染出科技风代码块卡片，卡片自带语法高亮、复制、运行、HTML 预览按钮。
 *
 * 用法（直接插进聊天列表的某个 item）：
 * ```
 * RichMessageText(text = message.text)
 * ```
 * 单独渲染一个代码块：
 * ```
 * CodeBlockCard(lang = "python", code = "print('hi')")
 * ```
 */
object ChatCodeComponents {
    /** 代码块卡片主色（深色霓虹，科技风） */
    val CardBackground = Color(0xFF0D1117)
    val HeaderBackground = Color(0xFF161B22)
    val OutputBackground = Color(0xFF010409)
    val AccentBlue = Color(0xFF1F6FEB)
}

/**
 * 把一段可能含 Markdown ``` 代码块的文本渲染为富文本，可直接插入聊天消息列表。
 *
 * @param text 原始文本（含可选 ```lang ... ``` 代码块）
 * @param modifier 外部 Modifier
 * @param fontSize 普通文本字号
 * @param lineHeight 普通文本行高
 * @param color 普通文本颜色（默认跟随主题）
 * @param enableRun 是否允许代码块显示「运行」按钮（默认 true）
 * @param enablePreview 是否允许代码块显示「预览」按钮（默认 true）
 */
@Composable
fun RichMessageText(
    text: String,
    modifier: Modifier = Modifier,
    fontSize: TextUnit = 15.sp,
    lineHeight: TextUnit = 23.sp,
    color: Color = MaterialTheme.colorScheme.onSurface,
    enableRun: Boolean = true,
    enablePreview: Boolean = true
) {
    val blocks = remember(text) { CodeHighlighter.parseMessage(text) }
    Column(
        modifier = modifier.fillMaxWidth(),
        verticalArrangement = androidx.compose.foundation.layout.Arrangement.spacedBy(8.dp)
    ) {
        blocks.forEach { block ->
            when (block) {
                is CodeHighlighter.Block.Text -> {
                    if (block.content.isNotBlank()) {
                        Text(
                            block.content,
                            fontSize = fontSize,
                            color = color,
                            lineHeight = lineHeight,
                            fontFamily = AppFonts.Default,
                            modifier = Modifier.fillMaxWidth().animateContentSize()
                        )
                    }
                }
                is CodeHighlighter.Block.Code -> CodeBlockCard(
                    lang = block.lang,
                    code = block.code,
                    enableRun = enableRun,
                    enablePreview = enablePreview
                )
            }
        }
    }
}

/**
 * 科技风代码块卡片：斜线纹理头 + 语法高亮 + 复制 / 预览 / 运行按钮 + 可折叠运行结果。
 * 可独立插入任意 Composable 树。
 *
 * @param lang 语言标识（如 python / html / kotlin），决定高亮方案与可用按钮
 * @param code 源码正文
 * @param enableRun 是否显示运行按钮
 * @param enablePreview 是否显示预览按钮
 */
@Composable
fun CodeBlockCard(
    lang: String,
    code: String,
    modifier: Modifier = Modifier,
    enableRun: Boolean = true,
    enablePreview: Boolean = true
) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val hScroll = rememberScrollState()

    var copied by remember { mutableStateOf(false) }
    var running by remember { mutableStateOf(false) }
    var runResult by remember { mutableStateOf<CodeRunner.RunResult?>(null) }
    var showPreview by remember { mutableStateOf(false) }
    var expandedOutput by remember { mutableStateOf(true) }

    val canRun = enableRun && CodeRunner.canRun(lang)
    val canPreview = enablePreview && CodeRunner.canPreview(lang)
    val diagColor = ChatCodeComponents.AccentBlue

    Card(
        shape = RoundedCornerShape(12.dp),
        colors = CardDefaults.cardColors(containerColor = ChatCodeComponents.CardBackground),
        modifier = modifier.fillMaxWidth()
    ) {
        Column {
            // 科技风斜线纹理头部
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(34.dp)
                    .drawBehind {
                        drawRect(ChatCodeComponents.HeaderBackground)
                        val step = 14f
                        var x = -size.height
                        while (x < size.width) {
                            drawLine(
                                color = diagColor.copy(alpha = 0.22f),
                                start = Offset(x, size.height),
                                end = Offset(x + size.height, 0f),
                                strokeWidth = 1.5f
                            )
                            x += step
                        }
                    }
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth().padding(horizontal = 12.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(
                        if (lang.isBlank()) "CODE" else lang.uppercase(),
                        fontFamily = AppFonts.Mono,
                        fontSize = 11.sp,
                        fontWeight = FontWeight.Bold,
                        color = Color(0xFF79C0FF)
                    )
                    Spacer(Modifier.weight(1f))
                    IconButton(onClick = {
                        val cm = context.getSystemService(Context.CLIPBOARD_SERVICE) as ClipboardManager
                        cm.setPrimaryClip(ClipData.newPlainText("code", code))
                        copied = true
                        scope.launch {
                            delay(1200)
                            copied = false
                        }
                    }, modifier = Modifier.size(30.dp)) {
                        Icon(
                            Icons.Default.ContentCopy, contentDescription = "复制代码",
                            tint = if (copied) Color(0xFF7EE787) else Color(0xFF8B949E),
                            modifier = Modifier.size(16.dp)
                        )
                    }
                    if (canPreview) {
                        IconButton(onClick = { showPreview = true }, modifier = Modifier.size(30.dp)) {
                            Icon(
                                Icons.Default.Visibility, contentDescription = "预览 HTML",
                                tint = Color(0xFFD2A8FF), modifier = Modifier.size(16.dp)
                            )
                        }
                    }
                    if (canRun) {
                        IconButton(
                            onClick = {
                                if (!running) {
                                    val app = context.applicationContext as? OuAApplication
                                    if (app == null) return@IconButton
                                    running = true
                                    runResult = null
                                    scope.launch {
                                        runResult = CodeRunner.run(app.deviceController.distro(), lang, code)
                                        expandedOutput = true
                                        running = false
                                    }
                                }
                            },
                            modifier = Modifier.size(30.dp),
                            enabled = !running
                        ) {
                            if (running) {
                                CircularProgressIndicator(
                                    modifier = Modifier.size(14.dp), strokeWidth = 2.dp,
                                    color = Color(0xFF7EE787)
                                )
                            } else {
                                Icon(
                                    Icons.Default.PlayArrow, contentDescription = "运行代码",
                                    tint = Color(0xFF7EE787), modifier = Modifier.size(17.dp)
                                )
                            }
                        }
                    }
                }
            }

            // 高亮代码（等宽内置字体，可横向滚动）
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .horizontalScroll(hScroll)
                    .padding(horizontal = 12.dp, vertical = 10.dp)
            ) {
                Text(
                    text = CodeHighlighter.highlight(code, lang),
                    fontFamily = AppFonts.Mono,
                    fontSize = 12.sp,
                    lineHeight = 18.sp,
                    style = TextStyle(color = CodeHighlighter.Colors.Plain)
                )
            }

            // 运行结果折叠区
            runResult?.let { result ->
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .background(ChatCodeComponents.OutputBackground)
                        .clickable { expandedOutput = !expandedOutput }
                        .padding(horizontal = 12.dp, vertical = 8.dp)
                ) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Text(
                            if (result.success) "● 运行完成" else "● 运行失败",
                            fontFamily = AppFonts.Mono, fontSize = 11.sp,
                            color = if (result.success) Color(0xFF7EE787) else Color(0xFFFF7B72)
                        )
                        Spacer(Modifier.width(8.dp))
                        Text(
                            "${result.elapsedMs} ms", fontFamily = AppFonts.Mono,
                            fontSize = 10.sp, color = Color(0xFF6E7681)
                        )
                        Spacer(Modifier.weight(1f))
                        Icon(
                            if (expandedOutput) Icons.Default.ExpandLess else Icons.Default.ExpandMore,
                            contentDescription = null, tint = Color(0xFF6E7681), modifier = Modifier.size(16.dp)
                        )
                    }
                    if (expandedOutput) {
                        Spacer(Modifier.height(6.dp))
                        Text(
                            result.output,
                            fontFamily = AppFonts.Mono, fontSize = 11.sp,
                            lineHeight = 16.sp, color = Color(0xFFC9D1D9)
                        )
                    }
                }
            }
        }
    }

    if (showPreview) {
        HtmlPreviewDialog(html = CodeRunner.wrapHtmlForPreview(code), onDismiss = { showPreview = false })
    }
}

/** 内置 WebView 的 HTML 预览弹窗（公开可复用） */
@Composable
fun HtmlPreviewDialog(html: String, onDismiss: () -> Unit) {
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("HTML 预览", fontFamily = AppFonts.Mono, fontWeight = FontWeight.Bold) },
        text = {
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(360.dp)
                    .border(1.dp, MaterialTheme.colorScheme.outlineVariant, RoundedCornerShape(8.dp))
                    .clip(RoundedCornerShape(8.dp))
                    .background(Color.White)
            ) {
                AndroidView(
                    factory = { ctx ->
                        WebView(ctx).apply {
                            settings.javaScriptEnabled = true
                            settings.domStorageEnabled = true
                            settings.loadWithOverviewMode = true
                            settings.useWideViewPort = true
                            webViewClient = WebViewClient()
                            layoutParams = ViewGroup.LayoutParams(
                                ViewGroup.LayoutParams.MATCH_PARENT,
                                ViewGroup.LayoutParams.MATCH_PARENT
                            )
                            loadDataWithBaseURL(null, html, "text/html", "UTF-8", null)
                        }
                    },
                    modifier = Modifier.fillMaxSize()
                )
            }
        },
        confirmButton = { TextButton(onClick = onDismiss) { Text("关闭") } }
    )
}
