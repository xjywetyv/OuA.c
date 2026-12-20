package com.ouac.app.device

import android.content.pm.PackageManager
import android.os.ParcelFileDescriptor
import moe.shizuku.server.IShizukuService
import rikka.shizuku.Shizuku

/**
 * 通过 Shizuku 执行高权限 shell 命令。
 * Shizuku 是开源项目，通过 ADB 或 Root 授权，无需 Root 也能获得 adb 级权限。
 * 13.x 版本需通过 binder 的 IShizukuService.newProcess 创建远程进程。
 */
class ShizukuController(private val packageName: String = "") {

    /** Shizuku 连接状态：用于引导页/设置页精确提示，替代旧的「是否 Root」判断 */
    enum class Status {
        NOT_INSTALLED,   // 未安装 Shizuku
        NOT_RUNNING,     // 已安装但服务未启动（未通过 ADB/Root 激活）
        NEED_PERMISSION, // 服务已连接但未授权给本 App
        READY            // 已授权，可执行高权限命令
    }

    fun isAvailable(): Boolean = try {
        Shizuku.checkSelfPermission() == PackageManager.PERMISSION_GRANTED
    } catch (_: Throwable) {
        false
    }

    fun status(): Status = try {
        when {
            Shizuku.checkSelfPermission() == PackageManager.PERMISSION_GRANTED -> Status.READY
            Shizuku.getBinder() != null -> Status.NEED_PERMISSION
            else -> Status.NOT_RUNNING
        }
    } catch (_: Throwable) {
        Status.NOT_RUNNING
    }

    fun requestPermission(requestCode: Int, listener: Shizuku.OnRequestPermissionResultListener) {
        Shizuku.addRequestPermissionResultListener(listener)
        Shizuku.requestPermission(requestCode)
    }

    private fun readAll(pfd: ParcelFileDescriptor?): String {
        if (pfd == null) return ""
        return try {
            ParcelFileDescriptor.AutoCloseInputStream(pfd).bufferedReader().use { it.readText() }
        } catch (_: Throwable) {
            ""
        }
    }

    /** 执行 shell 命令并返回输出（默认在应用沙盒根目录运行） */
    fun execute(command: String): DeviceResult =
        executeWithEnv(command, sandboxRoot = null, isolated = false)

    /**
     * 在隔离环境中执行 shell 命令（AI 沙盒核心）。
     * @param command 待执行命令
     * @param sandboxRoot 沙盒根目录，命令的 cwd 会被限定在此；null 表示不隔离
     * @param isolated 是否使用最小化环境变量（隔离 PATH/HOME/TMPDIR）
     */
    fun executeWithEnv(
        command: String,
        sandboxRoot: String?,
        isolated: Boolean
    ): DeviceResult {
        if (!isAvailable()) {
            return DeviceResult.fail("Shizuku 未授权。请先在设置中连接 Shizuku。")
        }
        return try {
            val binder = Shizuku.getBinder()
                ?: return DeviceResult.fail("Shizuku 服务未连接")
            val service = IShizukuService.Stub.asInterface(binder)
            // newProcess(cmd, env, cwd)：隔离时注入最小环境并把工作目录锁在沙盒内
            val env: Array<String>? = if (isolated && sandboxRoot != null) arrayOf(
                "PATH=/system/bin:/system/xbin:/vendor/bin",
                "HOME=$sandboxRoot",
                "TMPDIR=$sandboxRoot/tmp",
                "SHELL=/system/bin/sh",
                "TERM=xterm"
            ) else null
            val cwd: String? = if (isolated) sandboxRoot else null
            val argv = arrayOf("sh", "-c", command)
            var result = runProcess(service, argv, env, cwd)
            if (result.first == 0) return DeviceResult.ok(result.second.ifBlank { "命令执行成功（无输出）" })

            // shell 进不了 app 私有目录时，用 run-as 以 app uid 重试（debug 包可用）
            if (packageName.isNotBlank() && isPermissionError(result.third)) {
                val cd = if (sandboxRoot != null) "cd '$sandboxRoot' 2>/dev/null && " else ""
                val wrapped = arrayOf(
                    "/system/bin/run-as", packageName, "sh", "-c", cd + command
                )
                result = runProcess(service, wrapped, null, null)
                if (result.first == 0) return DeviceResult.ok(result.second.ifBlank { "命令执行成功（无输出）" })
            }

            val detail = result.third.ifBlank { result.second }.take(400)
            DeviceResult.fail("退出码 ${result.first}：$detail")
        } catch (e: Throwable) {
            DeviceResult.fail("Shizuku 执行失败：${e.javaClass.simpleName}: ${e.message}")
        }
    }

    /** 执行一条「仅限沙盒内」的安全命令（供沙盒引擎调用） */
    fun executeInSandbox(command: String, sandboxRoot: String): DeviceResult =
        executeWithEnv(command, sandboxRoot, isolated = true)

    /**
     * 通用新进程执行：直接把 argv/env/cwd 交给 Shizuku 的 newProcess。
     * 供真实 Linux 发行版沙盒使用——需要启动 proot 二进制并注入自定义环境。
     * @param argv 完整参数数组，argv[0] 为可执行文件绝对路径
     * @param env 环境变量数组（KEY=VALUE）；null 表示继承
     * @param cwd 工作目录；null 表示默认
     */
    fun executeProcess(argv: Array<String>, env: Array<String>?, cwd: String?): DeviceResult {
        if (!isAvailable()) {
            return DeviceResult.fail("Shizuku 未授权。真实 Linux 发行版沙盒需要 Shizuku 执行 proot。")
        }
        return try {
            val binder = Shizuku.getBinder()
                ?: return DeviceResult.fail("Shizuku 服务未连接")
            val service = IShizukuService.Stub.asInterface(binder)

            // 1) 先按 shell 身份直接执行
            var result = runProcess(service, argv, env, cwd)
            if (result.first == 0) return DeviceResult.ok(result.second.ifBlank { "命令执行成功（无输出）" })

            // 2) shell 无法访问 app 私有目录（Permission denied）时，用 run-as 以 app uid 重试。
            //    debug 包（debuggable）支持 run-as，可访问私有目录里的 proot 二进制与 rootfs。
            if (packageName.isNotBlank() && isPermissionError(result.third)) {
                val wrapped = wrapWithRunAs(argv, env)
                result = runProcess(service, wrapped, null, null)
                if (result.first == 0) return DeviceResult.ok(result.second.ifBlank { "命令执行成功（无输出）" })
            }

            val detail = result.third.ifBlank { result.second }.take(600)
            DeviceResult.fail("退出码 ${result.first}：$detail")
        } catch (e: Throwable) {
            DeviceResult.fail("proot 执行失败：${e.javaClass.simpleName}: ${e.message}")
        }
    }

    /**
     * 真正调用 newProcess 并收集输出：返回 (退出码, stdout, stderr)。
     * 关键：绝不向外抛异常——Shizuku 服务端执行私有目录里的二进制（如 proot）时，
     * 会把 IOException 包装成 IllegalStateException("Cannot run program ...") 经 Binder 传回。
     * 若在这里抛出，executeProcess 的 run-as 兜底就永远没机会执行（历史 bug）。
     * 因此统一转成 stderr 文本返回，让上层按「权限/执行失败」走兜底。
     */
    private fun runProcess(
        service: IShizukuService,
        argv: Array<String>,
        env: Array<String>?,
        cwd: String?
    ): Triple<Int, String, String> {
        val process = try {
            service.newProcess(argv, env, cwd)
        } catch (e: Throwable) {
            return Triple(-1, "", "newProcess 失败: ${e.javaClass.simpleName}: ${e.message}")
        } ?: return Triple(-1, "", "无法创建远程进程")
        return try {
            val output = readAll(process.inputStream)
            val error = readAll(process.errorStream)
            val code = try { process.waitFor() } catch (_: Throwable) { -1 }
            try { process.destroy() } catch (_: Throwable) { }
            Triple(code, output, error)
        } catch (e: Throwable) {
            Triple(-1, "", "读取进程输出失败: ${e.javaClass.simpleName}: ${e.message}")
        }
    }

    private fun isPermissionError(text: String): Boolean =
        text.contains("Permission denied", true) || text.contains("denied", true) ||
            text.contains("not found", true) || text.contains("No such file", true) ||
            text.contains("Cannot run program", true) || text.contains("newProcess 失败", true) ||
            text.contains("exec", true) || text.contains("not executable", true)

    /** 用 run-as <pkg> env KEY=VALUE ... 包装，使命令以 app uid 运行并保留环境 */
    private fun wrapWithRunAs(argv: Array<String>, env: Array<String>?): Array<String> {
        val cmd = mutableListOf("/system/bin/run-as", packageName)
        if (!env.isNullOrEmpty()) {
            cmd.add("/system/bin/env")
            cmd.addAll(env)
        }
        cmd.addAll(argv)
        return cmd.toTypedArray()
    }

    fun installApk(path: String) = execute("pm install -r '$path'")

    fun uninstallApp(packageName: String) = execute("pm uninstall '$packageName'")

    fun screenshot(path: String) = execute("screencap -p '$path'")

    fun setVolume(level: Int) =
        execute("cmd media_session volume --stream 3 --set ${level.coerceIn(0, 100)}")

    fun openApp(packageName: String) =
        execute("monkey -p '$packageName' -c android.intent.category.LAUNCHER 1")

    // ===== 以下系统状态控制能力移植自 Eta 的 DisplaySoundControls / SystemStateControls =====

    /** 设置屏幕亮度（1-255），0 表示自动亮度 */
    fun setBrightness(value: Int): DeviceResult {
        val v = value.coerceIn(0, 255)
        return if (v == 0) {
            execute("settings put system screen_brightness_mode 1")
        } else {
            execute("settings put system screen_brightness_mode 0 && settings put system screen_brightness $v")
        }
    }

    /** 读取当前亮度与是否自动 */
    fun getBrightness(): DeviceResult = execute(
        "echo mode=\$(settings get system screen_brightness_mode) value=\$(settings get system screen_brightness)"
    )

    /** 设置屏幕超时时间（毫秒），0 表示永不锁屏 */
    fun setScreenTimeout(ms: Long): DeviceResult =
        execute("settings put system screen_off_timeout ${ms.coerceAtLeast(0)}")

    /** 勿扰模式：on / off */
    fun setDnd(enabled: Boolean): DeviceResult =
        execute("cmd notification set_dnd ${if (enabled) "on" else "off"}")

    /** WiFi / 蓝牙开关 */
    fun setWifi(enabled: Boolean): DeviceResult =
        execute("svc wifi ${if (enabled) "enable" else "disable"}")

    fun setBluetooth(enabled: Boolean): DeviceResult =
        execute("svc bluetooth ${if (enabled) "enable" else "disable"}")

    /** 手电筒：通过 camera service 的 flashlight 开关 */
    fun setFlashlight(enabled: Boolean): DeviceResult =
        execute("cmd camera_manager flashlight ${if (enabled) "on" else "off"}")

    /** 是否处于省电模式 */
    fun getPowerSave(): DeviceResult = execute("settings get global low_power")

    /** 列出已安装应用包名（含名称过滤） */
    fun listPackages(filter: String): DeviceResult {
        val safe = filter.replace(Regex("[^a-zA-Z0-9._-]"), "")
        return execute("pm list packages $safe | sed 's/^package://' | head -80")
    }

    /** 读取通知栏最近通知（ dumpsys 方式，兼容性较好） */
    fun readNotifications(): DeviceResult =
        execute("dumpsys notification --noredact | grep -E 'android.title=|android.text=' | head -40")

    /** 读取剪贴板（Android 10+ 通过服务，可能需要焦点，失败时给出提示） */
    fun readClipboard(): DeviceResult =
        execute("cmd clipboard get 2>/dev/null || echo '当前系统不支持通过命令读取剪贴板'")

    // ===== 更多真实设备能力：状态读取 + 系统控制 =====

    /** 电池状态：电量/充电状态/温度/电压 */
    fun getBattery(): DeviceResult = execute(
        "echo level=\$(dumpsys battery | grep -i 'level:' | awk '{print \$2}')" +
            " status=\$(dumpsys battery | grep -i 'status:' | awk '{print \$2}')" +
            " temp=\$(dumpsys battery | grep -i 'temperature:' | awk '{print \$2}')" +
            " plugged=\$(dumpsys battery | grep -i 'plugged:' | awk '{print \$2}')"
    )

    /** 网络状态：WiFi 开关、连接类型 */
    fun getNetwork(): DeviceResult = execute(
        "echo wifi=\$(svc wifi 2>/dev/null | head -1);" +
            " data=\$(svc data 2>/dev/null | head -1);" +
            " \$(ip -4 addr show 2>/dev/null | grep -o 'inet [0-9.]*' | head -3)"
    )

    /** 设备信息：型号/品牌/安卓版本/ABI */
    fun getDeviceInfo(): DeviceResult = execute(
        "echo model=\$(getprop ro.product.model); brand=\$(getprop ro.product.brand);" +
            " android=\$(getprop ro.build.version.release); sdk=\$(getprop ro.build.version.sdk);" +
            " abi=\$(getprop ro.product.cpu.abi); serial=\$(getprop ro.serialno)"
    )

    /** 当前前台应用（dumpsys activity activities） */
    fun getForegroundApp(): DeviceResult = execute(
        "dumpsys activity activities 2>/dev/null | grep -m1 -E 'mResumedActivity|topResumedActivity' | sed 's/.*u0 //' | cut -d' ' -f1"
    )

    /** 屏幕超时时间（毫秒） */
    fun getScreenTimeout(): DeviceResult = execute("settings get system screen_off_timeout")

    /** 移动数据开关 */
    fun setMobileData(enabled: Boolean): DeviceResult =
        execute("svc data ${if (enabled) "enable" else "disable"}")

    /** 强制停止应用 */
    fun forceStopApp(packageName: String): DeviceResult =
        execute("am force-stop '$packageName'")

    /** 清除应用缓存（pm clear，会同时清数据，属高风险） */
    fun clearAppCache(packageName: String): DeviceResult =
        execute("pm clear '$packageName'")

    /** 打开一个 activity / intent（am start） */
    fun startIntent(intentUri: String): DeviceResult =
        execute("am start -a android.intent.action.VIEW -d '$intentUri'")

    /** 发送媒体按键：play/pause/next/prev，keyevent 85/85/87/88 */
    fun mediaKey(key: String): DeviceResult = execute(
        when (key.lowercase()) {
            "next" -> "input keyevent 87"
            "prev", "previous" -> "input keyevent 88"
            "pause" -> "input keyevent 85"
            else -> "input keyevent 85" // play/pause 切换
        }
    )

    /** 通过 input 注入文本（无障碍不可用时的兜底） */
    fun inputTextShell(text: String): DeviceResult {
        val safe = text.replace("'", "'\\''")
        return execute("input text '$safe'")
    }
}
