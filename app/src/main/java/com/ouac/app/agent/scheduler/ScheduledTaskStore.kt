package com.ouac.app.agent.scheduler

import android.content.Context
import com.google.gson.Gson
import com.google.gson.reflect.TypeToken

/**
 * 定时任务存储（移植自 Eta 的 agent/scheduler 设计思想）。
 * 这里用最小实现：延迟 N 分钟后触发一次指令，由 AlarmManager 唤醒。
 */
class ScheduledTaskStore(context: Context) {
    private val prefs = context.applicationContext.getSharedPreferences("ouac_schedule", Context.MODE_PRIVATE)
    private val gson = Gson()

    data class Task(
        val id: String,
        val name: String,
        val prompt: String,
        val runAtMs: Long,
        val enabled: Boolean = true,
        val createdAt: Long = System.currentTimeMillis()
    )

    private var tasks: MutableList<Task>
        get() {
            val json = prefs.getString("tasks", null) ?: return mutableListOf()
            return try {
                gson.fromJson<MutableList<Task>>(json, object : TypeToken<MutableList<Task>>() {}.type)
                    ?: mutableListOf()
            } catch (_: Exception) {
                mutableListOf()
            }
        }
        set(value) = prefs.edit().putString("tasks", gson.toJson(value)).apply()

    fun add(name: String, prompt: String, delayMinutes: Int): Task {
        val task = Task(
            id = "task_${System.currentTimeMillis()}",
            name = name,
            prompt = prompt,
            runAtMs = System.currentTimeMillis() + delayMinutes.coerceIn(1, 60 * 24 * 30) * 60_000L
        )
        val list = tasks
        list.add(task)
        tasks = list
        return task
    }

    fun list(): List<Task> = tasks.sortedBy { it.runAtMs }

    fun pending(): List<Task> = tasks.filter { it.enabled && it.runAtMs <= System.currentTimeMillis() }

    fun remove(id: String) {
        tasks = tasks.filterNot { it.id == id }.toMutableList()
    }

    fun listMarkdown(): String {
        val list = list()
        if (list.isEmpty()) return "（暂无定时任务）"
        return buildString {
            append("定时任务：\n")
            list.forEach {
                val time = java.text.SimpleDateFormat("MM-dd HH:mm", java.util.Locale.getDefault())
                    .format(java.util.Date(it.runAtMs))
                append("- ").append(it.name).append(" @ ").append(time).append("：").append(it.prompt).append('\n')
            }
        }
    }

    companion object {
        @Volatile
        private var INSTANCE: ScheduledTaskStore? = null
        fun get(context: Context): ScheduledTaskStore =
            INSTANCE ?: synchronized(this) {
                INSTANCE ?: ScheduledTaskStore(context).also { INSTANCE = it }
            }
    }
}
