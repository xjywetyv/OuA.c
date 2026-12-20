package com.ouac.app.device

import android.Manifest
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.net.Uri
import android.os.Environment
import android.telephony.SmsManager
import androidx.core.content.ContextCompat
import com.ouac.app.agent.memory.MemoryStore
import com.ouac.app.agent.sandbox.DistroManager
import com.ouac.app.agent.sandbox.SandboxEngine
import com.ouac.app.agent.scheduler.ScheduledTaskStore
import com.ouac.app.agent.skill.SkillsCatalog
import com.ouac.app.agent.web.WebSearch
import com.ouac.app.service.OuAAccessibilityService
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.withTimeout
import java.io.File

/**
 * 统一设备操控门面：把 AI 的工具调用分发到无障碍或 Shizuku。
 */
@Suppress("DEPRECATION")
class DeviceController(private val context: Context) {

    private val shizuku = ShizukuController(context.packageName)
    private val a11y: OuAAccessibilityService? get() = OuAAccessibilityService.instance
    private val memory by lazy { MemoryStore.get(context) }
    private val schedule by lazy { ScheduledTaskStore.get(context) }
    private val sandbox by lazy { SandboxEngine.get(context, this) }
    private val distro by lazy { DistroManager.get(context, this) }

    fun sandbox(): SandboxEngine = sandbox
    fun distro(): DistroManager = distro

    fun isAccessibilityReady(): Boolean = a11y != null
    fun isShizukuReady(): Boolean = shizuku.isAvailable()

    fun memoryStore(): MemoryStore = memory
    fun scheduleStore(): ScheduledTaskStore = schedule

    /** 供 AI 沙盒引擎调用：在隔离环境中执行命令 */
    fun executeInSandbox(command: String, sandboxRoot: String): DeviceResult =
        shizuku.executeInSandbox(command, sandboxRoot)

    /** 供真实 Linux 发行版沙盒调用：以自定义 argv/env/cwd 启动新进程（proot） */
    fun executeProcess(argv: Array<String>, env: Array<String>?, cwd: String?): DeviceResult =
        shizuku.executeProcess(argv, env, cwd)

    /** Shizuku 授权状态细分 */
    fun shizukuStatus(): ShizukuController.Status = shizuku.status()

    suspend fun execute(action: DeviceAction): DeviceResult {
        val a = action.args
        fun str(key: String): String = a[key]?.toString() ?: ""
        fun int(key: String, def: Int = 0): Int =
            (a[key] as? Number)?.toInt() ?: str(key).toIntOrNull() ?: def
        fun bool(key: String): Boolean = a[key] as? Boolean ?: str(key).toBoolean()

        return when (action.name) {
            "read_screen" -> DeviceResult.ok(a11y?.readScreen() ?: "无障碍服务未开启，无法读取屏幕")
            "screenshot" -> screenshot()
            "launch_app" -> launchApp(str("package"))
            "press_back" -> run { a11y?.back(); DeviceResult.ok("已按下返回键") }
            "press_home" -> run { a11y?.home(); DeviceResult.ok("已回到主屏幕") }
            "set_volume" -> shizuku.setVolume(int("level", 50))
            // ===== Eta 基础功能 =====
            "get_device_state" -> when (str("target")) {
                "brightness" -> shizuku.getBrightness()
                "power" -> shizuku.getPowerSave().let { DeviceResult.ok("省电模式(low_power)=${it.output.ifBlank { it.error }}") }
                else -> DeviceResult.ok("亮度：${shizuku.getBrightness().output}\n省电模式：${shizuku.getPowerSave().output}")
            }
            "list_packages" -> shizuku.listPackages(str("filter"))
            "read_notifications" -> shizuku.readNotifications()
            "read_clipboard" -> shizuku.readClipboard()
            "web_search" -> WebSearch.search(str("query"), int("limit", 5))
                .let { DeviceResult.ok(it) }
            "memory_read" -> DeviceResult.ok(memory.exportMarkdown())
            "memory_write" -> DeviceResult.ok(memory.add(str("fact")))
            "list_skills" -> DeviceResult.ok(SkillsCatalog.listMarkdown())
            "use_skill" -> {
                val skill = SkillsCatalog.find(str("name"))
                if (skill == null) DeviceResult.fail("未找到技能：${str("name")}。可用技能见 list_skills。")
                else DeviceResult.ok("技能「${skill.name}」的执行指令（请据此完成任务）：\n${skill.instruction}")
            }
            "schedule_task" -> {
                val t = schedule.add(str("name").ifBlank { "定时任务" }, str("prompt"), int("delay_minutes", 60))
                DeviceResult.ok("已创建定时任务「${t.name}」，将在 ${int("delay_minutes", 60)} 分钟后执行")
            }
            "set_brightness" -> shizuku.setBrightness(int("value", 128))
            "set_dnd" -> shizuku.setDnd(bool("enabled"))
            "set_wifi" -> shizuku.setWifi(bool("enabled"))
            "set_bluetooth" -> shizuku.setBluetooth(bool("enabled"))
            "set_flashlight" -> shizuku.setFlashlight(bool("enabled"))
            "click" -> click(int("x"), int("y"))
            "swipe" -> swipe(int("x1"), int("y1"), int("x2"), int("y2"), int("duration", 300).toLong())
            "input_text" -> inputText(str("text"))
            "shell" -> {
                // AI 的 shell 命令统一走沙盒：危险拦截 + 路径隔离 + 审计
                val r = sandbox.execute(str("command"))
                if (r.blocked) DeviceResult.fail(r.reason)
                else if (r.success) DeviceResult.ok(r.output)
                else DeviceResult.fail(r.output)
            }
            "sandbox_ls" -> {
                val entries = sandbox.listDir(str("path"))
                DeviceResult.ok(
                    if (entries.isEmpty()) "（空目录）"
                    else entries.joinToString("\n") { "${if (it.isDir) "📁" else "📄"} ${it.name}${if (!it.isDir) " (${it.size}B)" else ""}" }
                )
            }
            "sandbox_read" -> DeviceResult.ok(
                sandbox.readFile(str("path")) ?: "文件不存在或无法读取：${str("path")}"
            )
            "sandbox_write" -> {
                val ok = sandbox.writeFile(str("path"), str("content"))
                if (ok) DeviceResult.ok("已写入沙盒文件：${str("path")}")
                else DeviceResult.fail("写入失败：${str("path")}")
            }
            "sandbox_audit" -> {
                val logs = sandbox.auditLog(50)
                val text = if (logs.isEmpty()) "暂无审计记录" else logs.joinToString("\n")
                DeviceResult.ok(text)
            }
            // ===== 真实 Linux 发行版沙盒 =====
            "distro_status" -> {
                val s = distro.status()
                DeviceResult.ok(
                    "发行版：${s.distroName}（${s.arch}）\n" +
                    "状态：${s.state}\n${s.message}\n" +
                    "提示：命令通过 shell 工具执行时，若发行版就绪会自动在真实 Linux 用户态中运行。"
                )
            }
            "distro_install" -> {
                val s = distro.install { _, _ -> }
                if (s.state == DistroManager.State.READY) {
                    DeviceResult.ok("已安装并就绪：${s.message}")
                } else {
                    DeviceResult.fail("安装未完成：${s.message}")
                }
            }
            "distro_uninstall" -> {
                val s = distro.uninstall()
                DeviceResult.ok(s.message)
            }
            "distro_mode" -> {
                val mode = str("mode").ifBlank { "auto" }
                if (mode in setOf("auto", "lite", "distro")) {
                    sandbox.setMode(mode)
                    DeviceResult.ok("沙盒执行模式已设为：$mode（auto=发行版就绪时自动用真实 Linux，lite=轻量沙盒，distro=强制真实 Linux）")
                } else DeviceResult.fail("未知模式：$mode，可选 auto/lite/distro")
            }
            "install_apk" -> shizuku.installApk(str("path"))
            "uninstall_app" -> shizuku.uninstallApp(str("package"))
            "make_call" -> makeCall(str("number"))
            "send_sms" -> sendSms(str("number"), str("text"))
            else -> DeviceResult.fail("未知操作：${action.name}")
        }
    }

    private suspend fun click(x: Int, y: Int): DeviceResult {
        val service = a11y ?: return DeviceResult.fail("无障碍服务未开启")
        val done = CompletableDeferred<Boolean>()
        service.click(x, y) { done.complete(it) }
        return try {
            withTimeout(3000) {
                if (done.await()) DeviceResult.ok("已点击 ($x, $y)")
                else DeviceResult.fail("点击手势被取消")
            }
        } catch (_: Exception) {
            DeviceResult.ok("点击指令已发出 ($x, $y)")
        }
    }

    private suspend fun swipe(x1: Int, y1: Int, x2: Int, y2: Int, duration: Long): DeviceResult {
        val service = a11y ?: return DeviceResult.fail("无障碍服务未开启")
        val done = CompletableDeferred<Boolean>()
        service.swipe(x1, y1, x2, y2, duration) { done.complete(it) }
        return try {
            withTimeout(4000) {
                if (done.await()) DeviceResult.ok("已滑动 ($x1,$y1) → ($x2,$y2)")
                else DeviceResult.fail("滑动手势被取消")
            }
        } catch (_: Exception) {
            DeviceResult.ok("滑动指令已发出")
        }
    }

    private fun inputText(text: String): DeviceResult {
        val service = a11y ?: return DeviceResult.fail("无障碍服务未开启")
        return if (service.inputText(text)) DeviceResult.ok("已输入文本") else
            DeviceResult.fail("没有找到可输入的焦点，请先点击输入框")
    }

    private fun launchApp(packageName: String): DeviceResult {
        if (packageName.isBlank()) return DeviceResult.fail("包名为空")
        val service = a11y
        val ok = service?.launchApp(packageName) ?: shizuku.openApp(packageName).success
        return if (ok) DeviceResult.ok("已启动 $packageName") else DeviceResult.fail("无法启动 $packageName")
    }

    private fun screenshot(): DeviceResult {
        val dir = context.getExternalFilesDir(Environment.DIRECTORY_PICTURES) ?: context.filesDir
        val path = File(dir, "shot_${System.currentTimeMillis()}.png").absolutePath
        val result = shizuku.screenshot(path)
        return if (result.success) DeviceResult.ok("截图已保存：$path") else result
    }

    private fun makeCall(number: String): DeviceResult {
        if (ContextCompat.checkSelfPermission(context, Manifest.permission.CALL_PHONE)
            != PackageManager.PERMISSION_GRANTED
        ) {
            return DeviceResult.fail("未获得拨打电话权限，请到系统设置中授权")
        }
        return try {
            context.startActivity(
                Intent(Intent.ACTION_CALL, Uri.parse("tel:$number"))
                    .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            )
            DeviceResult.ok("正在拨打 $number")
        } catch (e: Exception) {
            DeviceResult.fail("拨号失败：${e.message}")
        }
    }

    private fun sendSms(number: String, text: String): DeviceResult {
        if (ContextCompat.checkSelfPermission(context, Manifest.permission.SEND_SMS)
            != PackageManager.PERMISSION_GRANTED
        ) {
            return DeviceResult.fail("未获得发送短信权限，请到系统设置中授权")
        }
        return try {
            SmsManager.getDefault().sendTextMessage(number, null, text, null, null)
            DeviceResult.ok("短信已发送至 $number")
        } catch (e: Exception) {
            DeviceResult.fail("短信发送失败：${e.message}")
        }
    }
}
