package com.ouac.app.agent.skill

import android.content.Context
import com.google.gson.Gson
import com.google.gson.reflect.TypeToken

/**
 * 已安装技能的本地持久化（移植自 Eta 的 Skills 安装能力思想）。
 * 每个 Skill 以 SKILL.md 形式描述：YAML frontmatter（name / description）+ 正文 instruction。
 * 安装来源：GitHub raw 链接、本地 ZIP、直接粘贴 Markdown。
 */
class SkillStore(context: Context) {

    private val prefs = context.applicationContext
        .getSharedPreferences("ouac_skills", Context.MODE_PRIVATE)
    private val gson = Gson()

    var installedSkills: MutableList<SkillsCatalog.Skill>
        get() {
            val json = prefs.getString("installed", null) ?: return mutableListOf()
            return try {
                gson.fromJson<MutableList<SkillsCatalog.Skill>>(
                    json, object : TypeToken<MutableList<SkillsCatalog.Skill>>() {}.type
                ) ?: mutableListOf()
            } catch (_: Exception) {
                mutableListOf()
            }
        }
        set(value) = prefs.edit().putString("installed", gson.toJson(value)).apply()

    fun add(skill: SkillsCatalog.Skill) {
        val list = installedSkills
        list.removeAll { it.id == skill.id }
        list.add(skill.copy(isInstalled = true))
        installedSkills = list
        SkillsCatalog.reloadInstalled(this)
    }

    fun remove(id: String) {
        val list = installedSkills
        list.removeAll { it.id == id }
        installedSkills = list
        SkillsCatalog.reloadInstalled(this)
    }

    fun setEnabled(id: String, enabled: Boolean) {
        val list = installedSkills
        val idx = list.indexOfFirst { it.id == id }
        if (idx >= 0) list[idx] = list[idx].copy(enabled = enabled)
        installedSkills = list
        SkillsCatalog.reloadInstalled(this)
    }

    companion object {
        /** 解析 SKILL.md：支持 --- frontmatter --- 头部的 name/description，正文为 instruction */
        fun parseSkillMarkdown(markdown: String, source: String): SkillsCatalog.Skill? {
            val text = markdown.trim().removePrefix("\uFEFF")
            var name: String? = null
            var description: String? = null
            var body = text

            if (text.startsWith("---")) {
                val end = text.indexOf("---", 3)
                if (end > 0) {
                    val front = text.substring(3, end)
                    body = text.substring(end + 3).trim()
                    front.lineSequence().forEach { line ->
                        val idx = line.indexOf(':')
                        if (idx > 0) {
                            val key = line.substring(0, idx).trim().lowercase()
                            val value = line.substring(idx + 1).trim().trim('"', '\'')
                            when (key) {
                                "name" -> name = value
                                "description", "desc" -> description = value
                            }
                        }
                    }
                }
            }

            val finalName = name?.takeIf { it.isNotBlank() }
                ?: body.lineSequence().firstOrNull { it.startsWith("#") }
                    ?.removePrefix("#")?.trim()?.takeIf { it.isNotBlank() }
                ?: return null
            val finalDesc = description?.takeIf { it.isNotBlank() }
                ?: body.lineSequence().map { it.trim() }.firstOrNull { it.isNotBlank() && !it.startsWith("#") }
                    ?.take(80)
                ?: "自定义技能"
            val id = "skill_" + finalName.lowercase().replace(Regex("[^a-z0-9\\u4e00-\\u9fa5]+"), "_")
                .trim('_').take(40)

            return SkillsCatalog.Skill(
                id = id,
                name = finalName,
                description = finalDesc,
                instruction = body.trim(),
                source = source,
                isInstalled = true
            )
        }

        @Volatile
        private var INSTANCE: SkillStore? = null
        fun get(context: Context): SkillStore =
            INSTANCE ?: synchronized(this) {
                INSTANCE ?: SkillStore(context).also { INSTANCE = it }
            }
    }
}
