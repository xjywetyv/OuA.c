package com.ouac.app.widget

import android.app.PendingIntent
import android.appwidget.AppWidgetManager
import android.appwidget.AppWidgetProvider
import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.os.BatteryManager
import android.widget.RemoteViews
import com.ouac.app.R
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

/**
 * OuA.c 桌面小组件：显示问候/时间/连接状态，4 个快捷按钮直达对话/技能/沙盒/设置。
 * 传统 RemoteViews 实现，兼容性好、不依赖 Glance。
 */
class OuAWidgetProvider : AppWidgetProvider() {

    override fun onUpdate(context: Context, manager: AppWidgetManager, appWidgetIds: IntArray) {
        appWidgetIds.forEach { id -> updateWidget(context, manager, id) }
    }

    override fun onEnabled(context: Context) {
        super.onEnabled(context)
        refreshAll(context)
    }

    companion object {
        /** 刷新所有已添加的桌面小组件（供 App 状态变化时调用） */
        fun refreshAll(context: Context) {
            try {
                val manager = AppWidgetManager.getInstance(context)
                val ids = manager.getAppWidgetIds(
                    ComponentName(context, OuAWidgetProvider::class.java)
                )
                ids.forEach { updateWidget(context, manager, it) }
            } catch (_: Throwable) { }
        }

        private fun updateWidget(context: Context, manager: AppWidgetManager, id: Int) {
            val views = RemoteViews(context.packageName, R.layout.widget_main)

            val now = Date()
            val hour = SimpleDateFormat("HH", Locale.getDefault()).format(now).toIntOrNull() ?: 12
            val greeting = when (hour) {
                in 5..10 -> "早上好"
                in 11..13 -> "中午好"
                in 14..17 -> "下午好"
                in 18..22 -> "晚上好"
                else -> "夜深了"
            }
            val time = SimpleDateFormat("HH:mm", Locale.getDefault()).format(now)
            val date = SimpleDateFormat("M月d日 EEEE", Locale.getDefault()).format(now)
            views.setTextViewText(R.id.widget_greeting, "$greeting，我是 OuA.c")
            views.setTextViewText(R.id.widget_time, time)
            views.setTextViewText(R.id.widget_status, "$date · 本机智能助手")

            // 电量信息（widget 进程轻量查询，不触碰 Shizuku 以免阻塞）
            val battery = readBattery(context)
            val status = if (battery >= 0) "电量 $battery% · 本机智能助手" else "本机智能助手"
            views.setTextViewText(R.id.widget_status, "$date · $status")

            // 4 个快捷按钮
            views.setOnClickPendingIntent(R.id.widget_btn_chat, activityIntent(context, "com.ouac.app.ui.MainActivity"))
            views.setOnClickPendingIntent(R.id.widget_btn_skills, activityIntent(context, "com.ouac.app.ui.SkillsActivity"))
            views.setOnClickPendingIntent(R.id.widget_btn_tools, activityIntent(context, "com.ouac.app.ui.ToolsActivity"))
            views.setOnClickPendingIntent(R.id.widget_btn_sandbox, activityIntent(context, "com.ouac.app.ui.SandboxActivity"))
            views.setOnClickPendingIntent(R.id.widget_btn_settings, activityIntent(context, "com.ouac.app.ui.SettingsActivity"))

            manager.updateAppWidget(id, views)
        }

        private fun activityIntent(context: Context, className: String): PendingIntent {
            val intent = Intent().setComponent(ComponentName(context.packageName, className))
            intent.flags = Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP
            return PendingIntent.getActivity(
                context, className.hashCode(), intent,
                PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
            )
        }

        private fun readBattery(context: Context): Int = try {
            val intent = context.registerReceiver(null, android.content.IntentFilter(Intent.ACTION_BATTERY_CHANGED))
            val level = intent?.getIntExtra(BatteryManager.EXTRA_LEVEL, -1) ?: -1
            val scale = intent?.getIntExtra(BatteryManager.EXTRA_SCALE, 100) ?: 100
            if (level >= 0 && scale > 0) level * 100 / scale else -1
        } catch (_: Exception) { -1 }
    }
}
