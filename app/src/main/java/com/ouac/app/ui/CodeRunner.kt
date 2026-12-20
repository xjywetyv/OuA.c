package com.ouac.app.ui

import android.content.Context
import android.util.Base64
import com.ouac.app.agent.sandbox.DistroManager
import com.ouac.app.device.DeviceResult
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import kotlinx.coroutines.withTimeout

/**
 * 代码块运行引擎。
 *
 * 在真实 Linux 发行版（Alpine + proot）里执行用户/AI 给出的代码：
 *  - 源码用 base64 传入 proot 内部临时文件，规避私有目录未绑定进 rootfs 的问题；
 *  - 解释器缺失时自动 apk add 安装；
 *  - 全程在 Dispatchers.IO + 超时保护下运行，避免阻塞 UI。
 *
 * HTML 不在此运行，交给内置 WebView 预览。
 */
object CodeRunner {

    data class RunResult(
        val success: Boolean,
        val output: String,
        val language: String,
        val elapsedMs: Long
    )

    /** 可运行的语言 → 解释器包名、扩展名 */
    private data class Runner(val interpreter: String, val apkPkg: String, val ext: String)

    private fun runnerFor(lang: String): Runner? = when (CodeHighlighter.normalizeLang(lang)) {
        "python" -> Runner("python3", "python3", "py")
        "javascript", "typescript", "js", "ts" -> Runner("node", "nodejs", "js")
        "bash", "sh", "shell" -> Runner("sh", "busybox", "sh")
        else -> null
    }

    /** 该语言是否支持真实运行 */
    fun canRun(lang: String): Boolean = runnerFor(lang) != null

    /** 该语言是否支持 WebView 预览 */
    fun canPreview(lang: String): Boolean = CodeHighlighter.normalizeLang(lang) == "html"

    /**
     * 运行代码。需在协程中调用。
     */
    suspend fun run(
        distro: DistroManager,
        lang: String,
        code: String
    ): RunResult {
        val started = System.currentTimeMillis()
        val runner = runnerFor(lang)
            ?: return RunResult(false, "暂不支持运行语言：${lang.ifBlank { "未标注" }}", lang, 0)

        if (!distro.isReady()) {
            return RunResult(
                false,
                "尚未安装 Linux 运行环境。请到「AI 沙盒 → 发行版」下载安装 Alpine Linux 后再运行代码。",
                lang, 0
            )
        }

        return withContext(Dispatchers.IO) {
            withTimeout(180_000L) {
                try {
                    val b64 = Base64.encodeToString(code.toByteArray(Charsets.UTF_8), Base64.NO_WRAP)
                    val file = "/tmp/ouac_${System.currentTimeMillis()}.${runner.ext}"
                    // 确保解释器存在（缺失则用 apk 安装），base64 写入源码，限时执行并合并 stderr
                    val cmd = buildString {
                        append("command -v ${runner.interpreter} >/dev/null 2>&1 || apk add --no-cache ${runner.apkPkg} >/dev/null 2>&1; ")
                        append("echo '$b64' | base64 -d > '$file' && ")
                        append("cd /tmp && timeout 60 ${runner.interpreter} '$file' 2>&1; ")
                        append("rm -f '$file'")
                    }
                    val r: DeviceResult = distro.execute(cmd)
                    val output = if (r.success) {
                        r.output.ifBlank { "（运行成功，无输出）" }
                    } else {
                        "${r.error ?: "运行失败"}\n${r.output}".trim()
                    }
                    RunResult(r.success, output, lang, System.currentTimeMillis() - started)
                } catch (e: kotlinx.coroutines.TimeoutCancellationException) {
                    RunResult(false, "运行超时（超过 3 分钟，可能正在下载解释器或代码执行过久）", lang, 180_000)
                } catch (e: Throwable) {
                    RunResult(false, "运行异常：${e.javaClass.simpleName}: ${e.message}", lang, System.currentTimeMillis() - started)
                }
            }
        }
    }

    /** HTML 预览用的自包含页面（内联基础样式，深色科技风） */
    fun wrapHtmlForPreview(raw: String): String {
        // 若已是完整文档则直接返回；否则补充最小 html 骨架
        if (Regex("""<html[\s>]""", RegexOption.IGNORE_CASE).containsMatchIn(raw)) return raw
        return """
            <!doctype html><html><head><meta charset="utf-8">
            <meta name="viewport" content="width=device-width,initial-scale=1">
            <style>body{font-family:monospace;margin:12px;color:#e6edf3;background:#0d1117}
            a{color:#79c0ff}</style></head><body>$raw</body></html>
        """.trimIndent()
    }
}
