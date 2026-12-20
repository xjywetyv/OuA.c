package com.ouac.app.agent.automation

import android.content.Context
import com.google.gson.Gson
import com.google.gson.reflect.TypeToken

/**
 * v3.0 自动化工作流：把多个工具步骤串成一条可复用的流程。
 * 用户可通过触发词让 AI 一键运行，也可在「自动化」页面手动执行。
 */
class AutomationStore(context: Context) {

    data class Step(
        val tool: String,
        /** 工具参数 JSON 对象字符串，如 {"text":"你好"} */
        val args: String = "{}"
    )

    data class Automation(
        val id: String,
        val name: String,
        /** 触发词：用户输入包含任一关键词时 AI 可匹配运行；用英文逗号分隔 */
        val triggers: String = "",
        val steps: List<Step> = emptyList(),
        val enabled: Boolean = true,
        val description: String = "",
        val createdAt: Long = System.currentTimeMillis()
    )

    private val prefs = context.applicationContext
        .getSharedPreferences("ouac_automations", Context.MODE_PRIVATE)
    private val gson = Gson()

    private var items: MutableList<Automation>
        get() {
            val json = prefs.getString("items", null) ?: return mutableListOf()
            return try {
                gson.fromJson<MutableList<Automation>>(json, object : TypeToken<MutableList<Automation>>() {}.type)
                    ?: mutableListOf()
            } catch (_: Exception) {
                mutableListOf()
            }
        }
        set(value) = prefs.edit().putString("items", gson.toJson(value)).apply()

    fun list(): List<Automation> = items.sortedByDescending { it.createdAt }

    fun get(id: String): Automation? = items.find { it.id == id }

    fun add(automation: Automation): Automation {
        val list = items
        val withId = if (automation.id.isBlank()) automation.copy(id = "auto_${System.currentTimeMillis()}") else automation
        list.add(withId)
        items = list
        return withId
    }

    fun update(automation: Automation) {
        items = items.map { if (it.id == automation.id) automation else it }.toMutableList()
    }

    fun remove(id: String) {
        items = items.filterNot { it.id == id }.toMutableList()
    }

    fun setEnabled(id: String, enabled: Boolean) {
        items = items.map { if (it.id == id) it.copy(enabled = enabled) else it }.toMutableList()
    }

    /** 按用户输入的文本匹配启用的自动化（触发词命中） */
    fun match(input: String): List<Automation> {
        val text = input.lowercase()
        return items.filter { a ->
            a.enabled && a.triggers.split(",").map { it.trim().lowercase() }
                .filter { it.isNotBlank() }.any { text.contains(it) }
        }
    }

    fun listMarkdown(): String {
        val list = list()
        if (list.isEmpty()) return "（暂无自动化）"
        return buildString {
            append("自动化流程：\n")
            list.forEach {
                append("- ").append(it.name).append("（").append(it.id).append("）")
                if (it.triggers.isNotBlank()) append(" 触发词：").append(it.triggers)
                append(" · ").append(it.steps.size).append(" 步")
                if (!it.enabled) append(" [已停用]")
                append('\n')
            }
        }
    }

    companion object {
        @Volatile
        private var INSTANCE: AutomationStore? = null
        fun get(context: Context): AutomationStore =
            INSTANCE ?: synchronized(this) {
                INSTANCE ?: AutomationStore(context).also { INSTANCE = it }
            }
    }
}
