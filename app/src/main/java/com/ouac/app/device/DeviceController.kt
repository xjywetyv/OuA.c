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
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.util.Base64
import java.io.ByteArrayOutputStream
import java.io.File
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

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
    private val deviceTools by lazy { DeviceTools(context) }

    fun sandbox(): SandboxEngine = sandbox
    fun distro(): DistroManager = distro
    fun deviceTools(): DeviceTools = deviceTools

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

    /**
     * 用 app 自身进程执行本地二进制（proot 就在本 app 私有目录，自身有执行权限）。
     * 这是 Termux 的标准做法：无需 Shizuku/shell，app 对自己的 files 目录有完整权限，
     * proot 通过 ptrace 自己的子进程实现用户态 rootfs 隔离，不需要 Android 高权限。
     * 这样即使 Shizuku 未授权，真实 Linux 沙盒也能工作。
     */
    fun executeLocalProcess(argv: Array<String>, env: Array<String>?, cwd: String?): DeviceResult {
        if (argv.isEmpty()) return DeviceResult.fail("空命令")
        return try {
            val pb = ProcessBuilder(*argv)
            if (!env.isNullOrEmpty()) {
                pb.environment().clear()
                env.forEach { kv ->
                    val i = kv.indexOf('=')
                    if (i > 0) pb.environment()[kv.substring(0, i)] = kv.substring(i + 1)
                }
            }
            if (cwd != null) {
                val dir = File(cwd)
                if (dir.exists()) pb.directory(dir)
            }
            pb.redirectErrorStream(false)
            val process = pb.start()
            val out = process.inputStream.bufferedReader(Charsets.UTF_8).readText()
            val err = process.errorStream.bufferedReader(Charsets.UTF_8).readText()
            val code = try { process.waitFor() } catch (_: Throwable) { -1 }
            try { process.destroy() } catch (_: Throwable) { }
            if (code == 0) {
                DeviceResult.ok(out.ifBlank { "命令执行成功（无输出）" })
            } else {
                val detail = err.ifBlank { out }.take(600)
                DeviceResult.fail("退出码 $code：$detail")
            }
        } catch (e: Throwable) {
            DeviceResult.fail("本地进程执行失败：${e.javaClass.simpleName}: ${e.message}")
        }
    }

    /** Shizuku 授权状态细分 */
    fun shizukuStatus(): ShizukuController.Status = shizuku.status()

    suspend fun execute(action: DeviceAction): DeviceResult {
        val a = action.args
        fun str(key: String): String = a[key]?.toString() ?: ""
        fun int(key: String, def: Int = 0): Int =
            (a[key] as? Number)?.toInt() ?: str(key).toIntOrNull() ?: def
        fun long(key: String, def: Long = 0L): Long =
            (a[key] as? Number)?.toLong() ?: str(key).toLongOrNull() ?: def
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

            // ===== v3.0 视觉工具 =====
            "see_screen" -> captureScreenBase64()

            // ===== 真实设备工具：状态读取 =====
            "get_battery" -> shizuku.getBattery()
            "get_network" -> shizuku.getNetwork()
            "get_device_info" -> shizuku.getDeviceInfo()
            "get_foreground_app" -> {
                val a = a11y?.foregroundPackage()
                if (!a.isNullOrBlank()) DeviceResult.ok("当前前台应用：$a")
                else shizuku.getForegroundApp()
            }
            "get_date_time" -> DeviceResult.ok(
                SimpleDateFormat("yyyy年MM月dd日 HH:mm:ss E", Locale.CHINA).format(Date())
            )
            "get_screen_timeout" -> shizuku.getScreenTimeout().let {
                DeviceResult.ok("屏幕超时：${it.output.ifBlank { it.error }} ms")
            }

            // ===== 真实设备工具：界面/系统操作 =====
            "click_text" -> clickByText(str("text"))
            "open_notifications" -> run { a11y?.notifications(); DeviceResult.ok("已展开通知栏") }
            "open_quick_settings" -> run { a11y?.quickSettings(); DeviceResult.ok("已展开快捷设置") }
            "open_recents" -> run { a11y?.recents(); DeviceResult.ok("已打开最近任务") }
            "lock_screen" ->
                if (a11y?.lockScreen() == true) DeviceResult.ok("已锁屏")
                else DeviceResult.fail("锁屏失败：无障碍服务未开启或系统版本不支持")
            "clipboard_write" -> deviceTools.writeClipboard(str("text"))
            "speak" -> deviceTools.speak(str("text"))
            "toast" -> deviceTools.toast(str("text"))
            "open_url" -> deviceTools.openUrl(str("url"))
            "dial" -> deviceTools.dial(str("number"))
            "share_text" -> deviceTools.shareText(str("text"))
            "open_settings" -> deviceTools.openSettings(str("section"))
            "set_alarm" -> deviceTools.setAlarm(int("hour"), int("minute"), str("label"))
            "add_calendar_event" -> deviceTools.addCalendarEvent(
                str("title"), long("start_ms"), int("duration_minutes", 60).toLong()
            )
            "media_control" -> shizuku.mediaKey(str("action"))
            "vibrate" -> deviceTools.vibrate(int("ms", 200).toLong())
            "set_screen_timeout" -> shizuku.setScreenTimeout(int("ms", 30000).toLong()).let {
                DeviceResult.ok("屏幕超时已设为 ${int("ms", 30000)} ms")
            }
            "set_mobile_data" -> shizuku.setMobileData(bool("enabled"))
            "force_stop_app" -> shizuku.forceStopApp(str("package"))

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
            "clear_app_cache" -> shizuku.clearAppCache(str("package")).let {
                if (it.success) DeviceResult.ok("已清除 ${str("package")} 的全部数据")
                else it
            }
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

    /** v3.0 视觉：截取屏幕并压缩为 base64 JPEG（最长边 1280，质量 72），交给多模态模型分析 */
    private fun captureScreenBase64(): DeviceResult {
        val dir = context.getExternalFilesDir(Environment.DIRECTORY_PICTURES) ?: context.filesDir
        val path = File(dir, "vision_${System.currentTimeMillis()}.png").absolutePath
        val shot = shizuku.screenshot(path)
        if (!shot.success) return DeviceResult.fail("截图失败：${shot.error}")
        return try {
            val original = BitmapFactory.decodeFile(path)
                ?: return DeviceResult.fail("截图解码失败")
            val maxSide = 1280
            val scale = (maxSide.toFloat() / maxOf(original.width, original.height)).coerceAtMost(1f)
            val bitmap = if (scale < 1f) Bitmap.createScaledBitmap(
                original, (original.width * scale).toInt(), (original.height * scale).toInt(), true
            ) else original
            val dims = "${bitmap.width}×${bitmap.height}"
            val baos = ByteArrayOutputStream()
            bitmap.compress(Bitmap.CompressFormat.JPEG, 72, baos)
            val b64 = Base64.encodeToString(baos.toByteArray(), Base64.NO_WRAP)
            if (bitmap !== original) bitmap.recycle()
            original.recycle()
            File(path).delete()
            DeviceResult.image(b64, "已捕获当前屏幕（$dims），请分析画面内容。")
        } catch (e: Exception) {
            DeviceResult.fail("截图处理失败：${e.message}")
        }
    }

    private fun clickByText(text: String): DeviceResult {
        val service = a11y ?: return DeviceResult.fail("无障碍服务未开启")
        val node = service.findNodeByText(text)
            ?: return DeviceResult.fail("屏幕上未找到文字：$text")
        return if (service.clickNode(node)) DeviceResult.ok("已点击：$text")
        else DeviceResult.fail("控件不可点击：$text")
    }

    private fun inputText(text: String): DeviceResult {
        val service = a11y ?: return DeviceResult.fail("无障碍服务未开启")
        return if (service.inputText(text)) DeviceResult.ok("已输入文本") else
            DeviceResult.fail("没有找到可输入的焦点，请先点击输入框")
    }

    /** 常见应用中文名/别名 → 包名（覆盖国内主流 App，避免 AI 反复 list_packages 查找） */
    private val appAliases = mapOf(
        "qq" to "com.tencent.mobileqq",
        "微信" to "com.tencent.mm", "wechat" to "com.tencent.mm",
        "支付宝" to "com.eg.android.AlipayGphone", "alipay" to "com.eg.android.AlipayGphone",
        "淘宝" to "com.taobao.taobao", "天猫" to "com.taobao.taobao",
        "京东" to "com.jingdong.app.mall",
        "抖音" to "com.ss.android.ugc.aweme",
        "快手" to "com.smile.gifmaker",
        "微博" to "com.sina.weibo",
        "百度" to "com.baidu.searchbox",
        "高德地图" to "com.autonavi.minimap", "高德" to "com.autonavi.minimap",
        "百度地图" to "com.baidu.BaiduMap",
        "网易云音乐" to "com.netease.cloudmusic",
        "QQ音乐" to "com.tencent.qqmusic",
        "腾讯视频" to "com.tencent.qqlive",
        "爱奇艺" to "com.qiyi.video",
        "哔哩哔哩" to "tv.danmaku.bili", "b站" to "tv.danmaku.bili", "bilibili" to "tv.danmaku.bili",
        "小红书" to "com.xingin.xhs",
        "知乎" to "com.zhihu.android",
        "钉钉" to "com.alibaba.android.dingtalk",
        "企业微信" to "com.tencent.wework",
        "设置" to "com.android.settings",
        "相机" to "com.android.camera2",
        "电话" to "com.google.android.dialer",
        "短信" to "com.google.android.apps.messaging",
        "浏览器" to "com.android.browser",
        "文件管理" to "com.android.documentsui",
        "应用商店" to "com.android.vending"
    )

    /**
     * 把用户输入（中文名/别名/包名片段）解析为已安装的包名。
     * 步骤：精确包名 → 别名表 → 已安装应用标签模糊匹配 → 包名片段匹配。
     */
    private fun resolvePackage(query: String): String? {
        val q = query.trim()
        if (q.isBlank()) return null
        // 已是完整包名且已安装
        if (q.contains(".") && isPackageInstalled(q)) return q
        // 别名表
        appAliases[q.lowercase()]?.let { if (isPackageInstalled(it)) return it }
        appAliases[q]?.let { if (isPackageInstalled(it)) return it }

        val pm = context.packageManager
        val installed = try {
            pm.getInstalledApplications(0)
        } catch (_: Throwable) { return null }
        // 按应用标签模糊匹配（中文名最常见）
        for (app in installed) {
            val label = try { pm.getApplicationLabel(app).toString() } catch (_: Throwable) { continue }
            if (label.equals(q, true) || label.contains(q, true) || q.contains(label, true)) {
                return app.packageName
            }
        }
        // 包名片段匹配（如输入 "qq" 命中 com.tencent.mobileqq）
        for (app in installed) {
            if (app.packageName.contains(q, true)) return app.packageName
        }
        return null
    }

    private fun isPackageInstalled(pkg: String): Boolean = try {
        context.packageManager.getApplicationInfo(pkg, 0).enabled
    } catch (_: Throwable) { false }

    private fun launchApp(appName: String): DeviceResult {
        if (appName.isBlank()) return DeviceResult.fail("应用名为空")
        val pkg = resolvePackage(appName)
            ?: return DeviceResult.fail("未找到应用「$appName」。请确认名称，或用 list_packages 查看已安装应用。")
        val service = a11y
        val ok = service?.launchApp(pkg) ?: shizuku.openApp(pkg).success
        return if (ok) DeviceResult.ok("已启动「$appName」（$pkg）") else DeviceResult.fail("无法启动「$appName」（$pkg）")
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
