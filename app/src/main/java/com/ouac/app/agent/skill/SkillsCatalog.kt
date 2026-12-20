package com.ouac.app.agent.skill

/**
 * 本地技能库（移植自 Eta 的 agent/skill 设计思想）。
 * 技能是预置或用户安装的专家 instruction，AI 可通过 list_skills 发现，用户可在对话中按名称调用。
 * 内置技能 + 用户安装的技能（SkillStore，支持 GitHub raw / ZIP / Markdown 导入）。
 */
object SkillsCatalog {

    data class Skill(
        val id: String,
        val name: String,
        val description: String,
        val instruction: String,
        val source: String = "builtin",
        val isInstalled: Boolean = false,
        val enabled: Boolean = true
    )

    private val builtin = listOf(
        Skill(
            "daily_brief",
            "每日简报",
            "汇总通知、日程与天气，生成一段简报",
            "请读取最近通知与设备状态，整理成一段简洁的每日简报，包含：重要通知摘要、设备状态、提醒事项。"
        ),
        Skill(
            "device_checkup",
            "设备体检",
            "检查系统状态并给出优化建议",
            "请读取设备状态（亮度、勿扰、省电模式）、已安装应用数量，生成设备体检报告，指出可优化项。"
        ),
        Skill(
            "focus_mode",
            "专注模式",
            "开启勿扰并调低亮度，进入专注状态",
            "请开启勿扰模式，将亮度设为 80（0-255），然后回复已开启专注模式。"
        ),
        Skill(
            "app_finder",
            "应用查找",
            "按名称模糊查找已安装应用",
            "请列出已安装应用包名，从中筛选出与用户描述相关的应用并说明用途。"
        ),
        Skill(
            "web_research",
            "联网调研",
            "针对一个主题联网搜索并总结要点",
            "请联网搜索用户指定的主题，从结果中提炼 3-5 条要点，并给出信息来源链接。"
        ),
        Skill(
            "memory_note",
            "记忆便签",
            "把重要信息写入长期记忆",
            "请把用户希望记住的关键信息，用 memory_write 工具写入长期记忆。"
        )
    )

    /** 当前已安装（且启用）的技能，由 SkillStore 在初始化/变更后刷新 */
    @Volatile
    private var installed: List<Skill> = emptyList()

    fun reloadInstalled(store: SkillStore) {
        installed = store.installedSkills.filter { it.enabled }
    }

    /** 全部技能：内置 + 已安装 */
    val skills: List<Skill>
        get() = builtin + installed

    fun listMarkdown(): String = buildString {
        append("可用技能：\n")
        skills.forEach { append("- ").append(it.name).append("（").append(it.id).append("）：").append(it.description).append('\n') }
    }

    fun find(idOrName: String): Skill? =
        skills.find { it.id.equals(idOrName, true) || it.name == idOrName }
}
