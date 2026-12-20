package com.ouac.app.agent.sandbox

import android.content.Context
import com.ouac.app.device.DeviceController
import com.ouac.app.device.DeviceResult
import java.io.File

/**
 * AI 执行沙盒（类 Termux 的轻量隔离环境）。
 *
 * 设计目标：让 AI 的 shell 工具在一个受限、可审计的隔离目录内执行，而不是直接暴露真机系统。
 * 与 Termux 的差异与边界（诚实说明）：
 *  - Termux 是完整的 Linux 用户态（proot + 包管理），本沙盒是「受限 shell + 虚拟文件系统」，
 *    不提供完整 apt 生态，但提供了同样的「隔离工作目录 + 文件系统 + 命令执行 + 历史」体验。
 *  - 真正需要系统级能力的操作（亮度/WiFi/安装）不经过沙盒，仍走 Shizuku 专用工具并二次确认。
 *
 * 安全机制：
 *  1. 所有命令的 cwd 锁定在沙盒根目录，环境变量最小化（PATH/HOME/TMPDIR 隔离）
 *  2. 危险命令黑名单（rm -rf /、mkfs、reboot、格式化、提权等）直接拒绝
 *  3. 路径越界检测：解析命令里的绝对路径，禁止访问沙盒外的敏感目录
 *  4. 只读命令白名单提示 + 全量审计日志（时间/命令/结果/风险）
 */
class SandboxEngine(private val context: Context, private val device: DeviceController) {

    /** 沙盒根目录：应用私有目录，其它 App 无法访问 */
    val root: File by lazy {
        File(context.filesDir, "sandbox").apply {
            if (!exists()) mkdirs()
            File(this, "home").mkdirs()
            File(this, "tmp").mkdirs()
            File(this, "bin").mkdirs()
            File(this, "workspace").mkdirs()
        }
    }

    private val auditFile: File get() = File(root, "audit.log")

    /** 执行结果：带上沙盒元信息 */
    data class SandboxResult(
        val success: Boolean,
        val output: String,
        val command: String,
        val blocked: Boolean = false,
        val reason: String = ""
    )

    /** 危险命令特征（命中即拒绝，不执行） */
    private val dangerousPatterns = listOf(
        Regex("""\brm\s+(-[a-zA-Z]*f[a-zA-Z]*\s+)?/\s*""", RegexOption.IGNORE_CASE), // rm -rf /
        Regex("""\brm\s+-rf\s+(\*|/|~)\b""", RegexOption.IGNORE_CASE),
        Regex("""\bmkfs\b""", RegexOption.IGNORE_CASE),
        Regex("""\bdd\s+if=.*of=/dev/""", RegexOption.IGNORE_CASE),
        Regex("""\breboot\b|\bshutdown\b|\bhalt\b|\bpoweroff\b""", RegexOption.IGNORE_CASE),
        Regex("""\bchmod\s+777\s+/""", RegexOption.IGNORE_CASE),
        Regex("""\bchown\s+.*\s+/""", RegexOption.IGNORE_CASE),
        Regex("""\b(setenforce|setprop|insmod|modprobe)\b""", RegexOption.IGNORE_CASE),
        Regex("""\bcurl\b.*\|\s*sh\b|\bwget\b.*\|\s*sh\b""", RegexOption.IGNORE_CASE), // 管道执行远程脚本
        Regex("""\bpm\s+(clear|uninstall|disable)\b""", RegexOption.IGNORE_CASE),
        Regex("""\bsu\b|magisk""", RegexOption.IGNORE_CASE)
    )

    /** 沙盒外敏感路径（命令中出现即拒绝读取/写入） */
    private val forbiddenPaths = listOf(
        "/data/data/", "/data/app/", "/system/", "/vendor/", "/proc/", "/dev/",
        "/sdcard/", "/storage/emulated/", "/mnt/", "/acct/", "/root/"
    )

    /** 允许的基础命令（用于给 AI 提示能力边界，不做强限制——黑名单已兜底） */
    private val suggestedCommands = listOf(
        "pwd", "ls", "cd", "cat", "echo", "mkdir", "touch", "cp", "mv", "rm",
        "head", "tail", "wc", "grep", "find", "date", "uname", "id", "whoami",
        "printf", "sort", "uniq", "sed", "awk", "df", "du", "history", "clear"
    )

    /**
     * 预检命令安全性。
     * @return null 表示安全；否则返回拒绝原因
     */
    fun precheck(command: String): String? {
        val cmd = command.trim()
        if (cmd.isBlank()) return "命令为空"
        // 危险特征
        for (pattern in dangerousPatterns) {
            if (pattern.containsMatchIn(cmd)) return "危险命令被拦截：命中安全规则 ${pattern.pattern}"
        }
        // 越界路径
        for (path in forbiddenPaths) {
            if (cmd.contains(path)) return "路径越界被拦截：禁止访问 $path（沙盒根为 ${root.absolutePath}）"
        }
        // 禁止通过 .. 逃逸（统计：连续出现 3 次以上 ../ 视为可疑）
        val dotDot = Regex("""(\.\./){3,}""").findAll(cmd).count()
        if (dotDot > 0) return "疑似目录逃逸（../ 过多）被拦截"
        return null
    }

    /** 执行一条沙盒命令 */
    fun execute(command: String): SandboxResult {
        val reason = precheck(command)
        if (reason != null) {
            audit(command, false, "BLOCKED: $reason")
            return SandboxResult(false, "", command, blocked = true, reason = reason)
        }

        // 解释内建命令：cd 需要维护工作目录（记录在 .cwd 文件），clear 交给 UI
        val actualCommand = resolveBuiltins(command.trim())

        val deviceResult: DeviceResult = device.executeInSandbox(actualCommand, root.absolutePath)
        val ok = deviceResult.success
        val output = if (ok) deviceResult.output else (deviceResult.error ?: deviceResult.output)
        audit(command, ok, output.take(200))
        return SandboxResult(ok, output, command)
    }

    /** 维护虚拟工作目录：cd 命令改写为在沙盒内的绝对路径 */
    private fun resolveBuiltins(command: String): String {
        val cdMatch = Regex("""^cd\s+(.+)$""").find(command)
        if (cdMatch != null) {
            val target = cdMatch.groupValues[1].trim().trim('"', '\'')
            val cwdFile = File(root, ".cwd")
            val current = if (cwdFile.exists()) cwdFile.readText().trim() else "workspace"
            val newDir = when {
                target == "~" || target.isEmpty() -> "home"
                target == ".." -> {
                    val parts = current.split("/").filter { it.isNotBlank() }
                    if (parts.isEmpty()) "workspace" else parts.dropLast(1).joinToString("/").ifBlank { "workspace" }
                }
                target.startsWith("/") -> target.trimStart('/').removePrefix(root.name).trimStart('/')
                    .ifBlank { "workspace" }
                else -> "$current/$target".replace(Regex("""[^a-zA-Z0-9._/\-]"""), "")
            }
            cwdFile.writeText(newDir)
            val abs = File(root, newDir).absolutePath
            return "cd '$abs' && pwd"
        }
        if (command == "pwd") return "pwd"
        // 其它命令：先切到虚拟 cwd 再执行
        val cwdFile = File(root, ".cwd")
        val current = if (cwdFile.exists()) cwdFile.readText().trim() else "workspace"
        val abs = File(root, current).absolutePath
        return "cd '$abs' 2>/dev/null || cd '${root.absolutePath}'; $command"
    }

    /** 当前虚拟工作目录（相对沙盒根） */
    fun currentDir(): String {
        val cwdFile = File(root, ".cwd")
        return if (cwdFile.exists()) cwdFile.readText().trim() else "workspace"
    }

    /** 虚拟文件系统列表（用于 UI 文件浏览器） */
    fun listDir(relative: String = ""): List<FSEntry> {
        val dir = File(root, relative)
        if (!dir.exists() || !dir.isDirectory) return emptyList()
        return dir.listFiles()?.sortedWith(compareBy({ !it.isDirectory }, { it.name }))
            ?.map { FSEntry(it.name, it.isDirectory, if (it.isFile) it.length() else 0) }
            ?: emptyList()
    }

    data class FSEntry(val name: String, val isDir: Boolean, val size: Long)

    /** 写入沙盒文件（AI 可直接用命令，这里给 UI 用） */
    fun writeFile(relative: String, content: String): Boolean = try {
        val f = File(root, relative)
        f.parentFile?.mkdirs()
        f.writeText(content)
        true
    } catch (_: Throwable) {
        false
    }

    /** 读取沙盒文件 */
    fun readFile(relative: String): String? = try {
        val f = File(root, relative)
        if (f.exists() && f.isFile) f.readText() else null
    } catch (_: Throwable) {
        null
    }

    /** 审计日志：全量记录，可追溯 */
    private fun audit(command: String, success: Boolean, output: String) {
        try {
            val line = "${System.currentTimeMillis()}\t${if (success) "OK" else "FAIL"}\t" +
                "$command\t${output.replace("\n", " ").take(160)}\n"
            auditFile.appendText(line)
        } catch (_: Throwable) { }
    }

    /** 读取审计日志（最近 N 条），供 UI 展示 */
    fun auditLog(limit: Int = 100): List<String> = try {
        if (!auditFile.exists()) emptyList()
        else auditFile.readLines().takeLast(limit).map { it.replace("\t", "  ") }
    } catch (_: Throwable) {
        emptyList()
    }

    /** 清空审计日志 */
    fun clearAudit() {
        try { auditFile.writeText("") } catch (_: Throwable) { }
    }

    /** 生成一段给 AI 的沙盒能力说明（注入 system prompt，让 AI 知道边界） */
    fun capabilityPrompt(): String = buildString {
        append("【执行环境】你在一个隔离沙盒中工作，根目录：${root.absolutePath}。\n")
        append("可用命令（仅沙盒内）：${suggestedCommands.joinToString(", ")}。\n")
        append("shell 工具在此沙盒内执行，禁止访问 /data /system /sdcard 等系统路径；")
        append("危险命令会被自动拦截。需要系统级操作（开关 WiFi/亮度、安装应用）请使用专用工具，")
        append("这些操作会向用户二次确认。\n")
        append("当前工作目录：${currentDir()}。\n")
    }

    companion object {
        @Volatile
        private var INSTANCE: SandboxEngine? = null
        fun get(context: Context, device: DeviceController): SandboxEngine =
            INSTANCE ?: synchronized(this) {
                INSTANCE ?: SandboxEngine(context.applicationContext, device).also { INSTANCE = it }
            }
    }
}
