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
class ShizukuController {

    fun isAvailable(): Boolean = try {
        Shizuku.checkSelfPermission() == PackageManager.PERMISSION_GRANTED
    } catch (_: Throwable) {
        false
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

    /** 执行 shell 命令并返回输出 */
    fun execute(command: String): DeviceResult {
        if (!isAvailable()) {
            return DeviceResult.fail("Shizuku 未授权。请先在设置中连接 Shizuku。")
        }
        return try {
            val binder = Shizuku.getBinder()
                ?: return DeviceResult.fail("Shizuku 服务未连接")
            val service = IShizukuService.Stub.asInterface(binder)
            val process = service.newProcess(arrayOf("sh", "-c", command), null, null)
                ?: return DeviceResult.fail("无法创建远程进程")

            val output = readAll(process.inputStream)
            val error = readAll(process.errorStream)
            val code = try { process.waitFor() } catch (_: Throwable) { -1 }
            try { process.destroy() } catch (_: Throwable) { }

            if (code == 0 && error.isBlank()) {
                DeviceResult.ok(output.ifBlank { "命令执行成功（无输出）" })
            } else {
                DeviceResult.fail("退出码 $code：${error.ifBlank { output }.take(400)}")
            }
        } catch (e: Throwable) {
            DeviceResult.fail("Shizuku 执行失败：${e.javaClass.simpleName}: ${e.message}")
        }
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
}
