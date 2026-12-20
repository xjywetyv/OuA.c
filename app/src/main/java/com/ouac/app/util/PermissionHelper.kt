package com.ouac.app.util

import android.Manifest
import android.accessibilityservice.AccessibilityServiceInfo
import android.app.Activity
import android.app.NotificationManager
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.net.Uri
import android.os.Build
import android.os.PowerManager
import android.provider.Settings
import android.view.accessibility.AccessibilityManager
import androidx.core.content.ContextCompat
import com.ouac.app.service.OuAAccessibilityService

/**
 * 权限集中管理：统一检测与跳转，供引导页 / 主界面 / 设置页复用。
 * 设计原则：需要高权限的能力一律优先走 Shizuku（ADB/Root 授权），不依赖 Root。
 */
class PermissionHelper(private val context: Context) {

    /** 单项权限状态 */
    data class PermState(
        val key: String,
        val title: String,
        val desc: String,
        val granted: Boolean,
        /** 是否必需：引导页据此决定是否强制 */
        val required: Boolean,
        /** 跳转设置的动作，null 表示由调用方用运行时权限 API 申请 */
        val settingsIntent: Intent? = null,
        /** 运行时权限名（若有） */
        val runtimePermission: String? = null,
        /** 是否通过 Shizuku 满足（无需 Root） */
        val viaShizuku: Boolean = false
    )

    private fun a11yEnabled(): Boolean {
        val am = context.getSystemService(Context.ACCESSIBILITY_SERVICE) as? AccessibilityManager
            ?: return false
        return am.getEnabledAccessibilityServiceList(AccessibilityServiceInfo.FEEDBACK_ALL_MASK)
            ?.any { it.resolveInfo.serviceInfo.name == OuAAccessibilityService::class.java.name }
            ?: false
    }

    private fun shizukuGranted(): Boolean = try {
        rikka.shizuku.Shizuku.checkSelfPermission() == PackageManager.PERMISSION_GRANTED
    } catch (_: Throwable) {
        false
    }

    fun shizukuInstalled(): Boolean = try {
        context.packageManager.getPackageInfo("moe.shizuku.privileged.api", 0)
        true
    } catch (_: Throwable) {
        false
    }

    fun shizukuBinderAlive(): Boolean = try {
        rikka.shizuku.Shizuku.getBinder() != null
    } catch (_: Throwable) {
        false
    }

    private fun runtimeGranted(permission: String): Boolean =
        ContextCompat.checkSelfPermission(context, permission) == PackageManager.PERMISSION_GRANTED

    private fun overlayGranted(): Boolean =
        Build.VERSION.SDK_INT < Build.VERSION_CODES.M || Settings.canDrawOverlays(context)

    private fun batteryIgnored(): Boolean {
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.M) return true
        val pm = context.getSystemService(Context.POWER_SERVICE) as? PowerManager ?: return true
        return pm.isIgnoringBatteryOptimizations(context.packageName)
    }

    private fun notificationsGranted(): Boolean {
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.TIRAMISU) return true
        return ContextCompat.checkSelfPermission(
            context, Manifest.permission.POST_NOTIFICATIONS
        ) == PackageManager.PERMISSION_GRANTED
    }

    private fun installUnknownGranted(): Boolean =
        Build.VERSION.SDK_INT < Build.VERSION_CODES.O || context.packageManager.canRequestPackageInstalls()

    /** 返回全部权限状态（顺序即引导顺序） */
    fun all(): List<PermState> {
        val pkg = context.packageName
        val list = mutableListOf<PermState>()

        // 1. 无障碍：设备操控核心通道，无 Shizuku 时的点击/滑动/读屏依赖它
        list += PermState(
            key = "a11y",
            title = "无障碍服务",
            desc = "读取屏幕、模拟点击/滑动/输入。危险操作仍会二次确认。",
            granted = a11yEnabled(),
            required = true,
            settingsIntent = Intent(Settings.ACTION_ACCESSIBILITY_SETTINGS)
        )

        // 2. Shizuku：替代 Root 的高权限通道（ADB/Root 二选一授权，无需 Root）
        list += PermState(
            key = "shizuku",
            title = "Shizuku 高权限通道",
            desc = "替代 Root 执行系统级命令（亮度/WiFi/安装/截图等）。安装 Shizuku 后经 ADB 或 Root 激活即可，本 App 不需要 Root。",
            granted = shizukuGranted(),
            required = false,
            settingsIntent = shizukuLaunchIntent(),
            viaShizuku = true
        )

        // 3. 运行时权限：拨号 / 短信
        list += PermState(
            key = "phone",
            title = "电话与短信",
            desc = "允许 AI 在你确认后拨打电话、发送短信。",
            granted = runtimeGranted(Manifest.permission.CALL_PHONE) &&
                runtimeGranted(Manifest.permission.SEND_SMS),
            required = false,
            runtimePermission = Manifest.permission.CALL_PHONE
        )

        // 4. 通知（Android 13+）
        list += PermState(
            key = "notification",
            title = "通知权限",
            desc = "用于后台任务完成提醒（定时任务/长任务）。",
            granted = notificationsGranted(),
            required = false,
            settingsIntent = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU)
                Intent(Settings.ACTION_APP_NOTIFICATION_SETTINGS).apply {
                    putExtra(Settings.EXTRA_APP_PACKAGE, pkg)
                }
            else null,
            runtimePermission = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU)
                Manifest.permission.POST_NOTIFICATIONS else null
        )

        // 5. 悬浮窗：后台虚拟屏/快捷面板预留
        list += PermState(
            key = "overlay",
            title = "悬浮窗",
            desc = "允许在其它应用之上显示控制面板（可选）。",
            granted = overlayGranted(),
            required = false,
            settingsIntent = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.M)
                Intent(Settings.ACTION_MANAGE_OVERLAY_PERMISSION)
                    .setData(Uri.parse("package:$pkg")) else null
        )

        // 6. 电池优化白名单：后台定时任务可靠性
        list += PermState(
            key = "battery",
            title = "忽略电池优化",
            desc = "让定时任务与后台执行更可靠（可选）。",
            granted = batteryIgnored(),
            required = false,
            settingsIntent = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.M)
                Intent(Settings.ACTION_REQUEST_IGNORE_BATTERY_OPTIMIZATIONS)
                    .setData(Uri.parse("package:$pkg")) else null
        )

        // 7. 安装未知来源：通过 Shizuku pm install 时部分 ROM 仍需此权限
        list += PermState(
            key = "install",
            title = "安装未知应用",
            desc = "安装 APK 时所需（Shizuku 通道下部分 ROM 仍要求）。",
            granted = installUnknownGranted(),
            required = false,
            settingsIntent = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O)
                Intent(Settings.ACTION_MANAGE_UNKNOWN_APP_SOURCES)
                    .setData(Uri.parse("package:$pkg")) else null
        )

        return list
    }

    /** 必需权限是否全部就绪（引导页据此放行） */
    fun requiredReady(): Boolean = all().filter { it.required }.all { it.granted }

    /** 已授权数量 */
    fun grantedCount(): Int = all().count { it.granted }

    /** 全部数量 */
    fun totalCount(): Int = all().size

    /** 隐藏的运行时权限申请列表（拨号/短信/通知） */
    fun runtimePermissions(): Array<String> {
        val perms = mutableListOf<String>()
        if (!runtimeGranted(Manifest.permission.CALL_PHONE)) perms += Manifest.permission.CALL_PHONE
        if (!runtimeGranted(Manifest.permission.SEND_SMS)) perms += Manifest.permission.SEND_SMS
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU &&
            !notificationsGranted()
        ) perms += Manifest.permission.POST_NOTIFICATIONS
        return perms.toTypedArray()
    }

    fun shizukuLaunchIntent(): Intent? = try {
        context.packageManager.getLaunchIntentForPackage("moe.shizuku.privileged.api")
    } catch (_: Throwable) {
        null
    }

    /** 跳转系统浏览器打开 Shizuku 官网（未安装时） */
    fun shizukuDownloadIntent(): Intent =
        Intent(Intent.ACTION_VIEW, Uri.parse("https://github.com/RikkaApps/Shizuku"))
            .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)

    companion object {
        @Volatile
        private var INSTANCE: PermissionHelper? = null
        fun get(context: Context): PermissionHelper =
            INSTANCE ?: synchronized(this) {
                INSTANCE ?: PermissionHelper(context.applicationContext).also { INSTANCE = it }
            }
    }
}
