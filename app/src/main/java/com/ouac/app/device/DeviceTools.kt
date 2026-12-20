package com.ouac.app.device

import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import android.content.Intent
import android.net.Uri
import android.os.Build
import android.os.Bundle
import android.os.VibrationEffect
import android.os.Vibrator
import android.provider.AlarmClock
import android.provider.CalendarContract
import android.speech.tts.TextToSpeech
import android.widget.Toast
import java.util.Locale

/**
 * 需要 Android Context / Intent 能力的工具集合（与 Shizuku shell 工具互补）。
 * 这些工具大多用系统公开的 Intent API 完成，无需高权限；少数（TTS/震动）用系统服务。
 */
class DeviceTools(private val context: Context) {

    private var tts: TextToSpeech? = null

    /** 写入剪贴板（真实执行） */
    fun writeClipboard(text: String): DeviceResult = try {
        val cm = context.getSystemService(Context.CLIPBOARD_SERVICE) as ClipboardManager
        cm.setPrimaryClip(ClipData.newPlainText("OuA.c", text))
        DeviceResult.ok("已写入剪贴板：${text.take(60)}")
    } catch (e: Exception) {
        DeviceResult.fail("写入剪贴板失败：${e.message}")
    }

    /** 语音播报（TTS）。中文优先，不支持时回退默认语言。 */
    fun speak(text: String): DeviceResult {
        if (text.isBlank()) return DeviceResult.fail("播报内容为空")
        return try {
            val engine = tts ?: TextToSpeech(context.applicationContext) { }.also { tts = it }
            val r = engine.setLanguage(Locale.CHINA)
            if (r == TextToSpeech.LANG_MISSING_DATA || r == TextToSpeech.LANG_NOT_SUPPORTED) {
                engine.setLanguage(Locale.US)
            }
            engine.speak(text, TextToSpeech.QUEUE_FLUSH, null, "ouac_tts")
            DeviceResult.ok("开始语音播报：${text.take(40)}")
        } catch (e: Exception) {
            DeviceResult.fail("语音播报失败：${e.message}")
        }
    }

    /** 屏幕提示 Toast */
    fun toast(text: String): DeviceResult = try {
        Toast.makeText(context.applicationContext, text, Toast.LENGTH_LONG).show()
        DeviceResult.ok("已显示提示")
    } catch (e: Exception) {
        DeviceResult.fail("显示提示失败：${e.message}")
    }

    /** 打开网页/链接（浏览器） */
    fun openUrl(url: String): DeviceResult {
        val target = when {
            url.startsWith("http://", true) || url.startsWith("https://", true) -> url
            url.contains(".") -> "https://$url"
            else -> return DeviceResult.fail("无效的网址：$url")
        }
        return try {
            val intent = Intent(Intent.ACTION_VIEW, Uri.parse(target)).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            context.startActivity(intent)
            DeviceResult.ok("正在打开：$target")
        } catch (e: Exception) {
            DeviceResult.fail("打开失败：${e.message}")
        }
    }

    /** 打开拨号盘（不直接拨出，低风险） */
    fun dial(number: String): DeviceResult = try {
        val intent = Intent(Intent.ACTION_DIAL, Uri.parse("tel:$number")).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        context.startActivity(intent)
        DeviceResult.ok("已打开拨号盘：$number")
    } catch (e: Exception) {
        DeviceResult.fail("打开拨号盘失败：${e.message}")
    }

    /** 创建日历事件 */
    fun addCalendarEvent(title: String, startMs: Long, durationMinutes: Long): DeviceResult = try {
        val intent = Intent(Intent.ACTION_INSERT).apply {
            data = CalendarContract.Events.CONTENT_URI
            putExtra(CalendarContract.Events.TITLE, title)
            if (startMs > 0) putExtra(CalendarContract.EXTRA_EVENT_BEGIN_TIME, startMs)
            putExtra(
                CalendarContract.EXTRA_EVENT_END_TIME,
                if (startMs > 0) startMs + durationMinutes * 60_000 else System.currentTimeMillis() + durationMinutes * 60_000
            )
            addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        }
        context.startActivity(intent)
        DeviceResult.ok("已打开日历编辑：$title")
    } catch (e: Exception) {
        DeviceResult.fail("创建日历事件失败：${e.message}")
    }

    /** 创建闹钟 */
    fun setAlarm(hour: Int, minute: Int, label: String): DeviceResult = try {
        val intent = Intent(AlarmClock.ACTION_SET_ALARM).apply {
            putExtra(AlarmClock.EXTRA_HOUR, hour.coerceIn(0, 23))
            putExtra(AlarmClock.EXTRA_MINUTES, minute.coerceIn(0, 59))
            if (label.isNotBlank()) putExtra(AlarmClock.EXTRA_MESSAGE, label)
            putExtra(AlarmClock.EXTRA_SKIP_UI, false)
            addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        }
        context.startActivity(intent)
        DeviceResult.ok("已设置闹钟：${hour.toString().padStart(2, '0')}:${minute.toString().padStart(2, '0')} $label")
    } catch (e: Exception) {
        DeviceResult.fail("设置闹钟失败：${e.message}")
    }

    /** 震动 */
    fun vibrate(ms: Long): DeviceResult {
        val vibrator = context.getSystemService(Context.VIBRATOR_SERVICE) as? Vibrator
            ?: return DeviceResult.fail("设备不支持震动")
        return try {
            val duration = ms.coerceIn(50, 5000)
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
                vibrator.vibrate(VibrationEffect.createOneShot(duration, VibrationEffect.DEFAULT_AMPLITUDE))
            } else {
                @Suppress("DEPRECATION")
                vibrator.vibrate(duration)
            }
            DeviceResult.ok("已震动 ${duration}ms")
        } catch (e: Exception) {
            DeviceResult.fail("震动失败：${e.message}")
        }
    }

    /** 系统分享文本 */
    fun shareText(text: String): DeviceResult = try {
        val intent = Intent(Intent.ACTION_SEND).apply {
            type = "text/plain"
            putExtra(Intent.EXTRA_TEXT, text)
            addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        }
        context.startActivity(Intent.createChooser(intent, "分享到").addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))
        DeviceResult.ok("已打开分享面板")
    } catch (e: Exception) {
        DeviceResult.fail("分享失败：${e.message}")
    }

    /** 打开系统设置页 */
    fun openSettings(section: String): DeviceResult = try {
        val action = when (section.lowercase()) {
            "wifi" -> android.provider.Settings.ACTION_WIFI_SETTINGS
            "bluetooth" -> android.provider.Settings.ACTION_BLUETOOTH_SETTINGS
            "display" -> android.provider.Settings.ACTION_DISPLAY_SETTINGS
            "sound" -> android.provider.Settings.ACTION_SOUND_SETTINGS
            "battery" -> android.provider.Settings.ACTION_BATTERY_SAVER_SETTINGS
            "app", "apps" -> android.provider.Settings.ACTION_APPLICATION_SETTINGS
            "accessibility" -> android.provider.Settings.ACTION_ACCESSIBILITY_SETTINGS
            "date", "time" -> android.provider.Settings.ACTION_DATE_SETTINGS
            else -> android.provider.Settings.ACTION_SETTINGS
        }
        context.startActivity(Intent(action).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))
        DeviceResult.ok("已打开系统设置：$section")
    } catch (e: Exception) {
        DeviceResult.fail("打开设置失败：${e.message}")
    }
}
