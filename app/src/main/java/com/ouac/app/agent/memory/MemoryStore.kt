package com.ouac.app.agent.memory

import android.content.Context
import com.google.gson.Gson
import com.google.gson.reflect.TypeToken

/**
 * 长期记忆模块（移植自 Eta 的 agent/memory 设计思想）。
 * 用纯文本 Markdown 保存跨会话的事实与偏好，注入到每次模型请求的 system 上下文。
 */
class MemoryStore(context: Context) {
    private val prefs = context.applicationContext.getSharedPreferences("ouac_memory", Context.MODE_PRIVATE)
    private val gson = Gson()

    data class Fact(val text: String, val createdAt: Long = System.currentTimeMillis())

    private var facts: MutableList<Fact>
        get() {
            val json = prefs.getString("facts", null) ?: return mutableListOf()
            return try {
                gson.fromJson<MutableList<Fact>>(json, object : TypeToken<MutableList<Fact>>() {}.type)
                    ?: mutableListOf()
            } catch (_: Exception) {
                mutableListOf()
            }
        }
        set(value) = prefs.edit().putString("facts", gson.toJson(value)).apply()

    /** 写入事实（去重：完全相同的内容不重复保存） */
    fun add(text: String): String {
        val t = text.trim()
        if (t.isBlank()) return "记忆内容为空"
        val list = facts
        if (list.any { it.text.equals(t, ignoreCase = true) }) return "这条记忆已存在"
        list.add(Fact(t))
        // 限制最多 100 条，避免无限膨胀
        while (list.size > 100) list.removeAt(0)
        facts = list
        return "已记住：$t"
    }

    /** 导出为 Markdown 核心记忆（供注入 system） */
    fun exportMarkdown(): String {
        val list = facts
        if (list.isEmpty()) return "（暂无长期记忆）"
        return buildString {
            append("# 长期记忆\n")
            list.takeLast(50).forEach { append("- ").append(it.text).append('\n') }
        }
    }

    fun count(): Int = facts.size

    fun clear() = prefs.edit().remove("facts").apply()

    companion object {
        @Volatile
        private var INSTANCE: MemoryStore? = null
        fun get(context: Context): MemoryStore =
            INSTANCE ?: synchronized(this) {
                INSTANCE ?: MemoryStore(context).also { INSTANCE = it }
            }
    }
}
