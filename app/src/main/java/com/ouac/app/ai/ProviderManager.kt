package com.ouac.app.ai

import com.ouac.app.util.SettingsStore

/**
 * 管理多家服务商：
 * - 优先使用主服务商；
 * - 主服务商失败（额度耗尽/限流/网络错误）时自动切换到下一个已配置服务商；
 * - 记录每个服务商的成功/失败次数，供「薅羊毛」额度追踪。
 */
class ProviderManager(private val store: SettingsStore) {

    /** 429 限额后的临时退避时长 */
    private companion object {
        const val COOLDOWN_MS = 45_000L
    }

    /** 首次启动写入预设：Zen 免密网关排第一，无需注册即可用 */
    fun ensureDefaults() {
        if (store.providers.isEmpty()) {
            store.providers = FreeProviders.presets.toMutableList()
            store.primaryId = FreeProviders.presets.first().id
        }
    }

    fun listProviders(): List<ProviderConfig> = store.providers

    fun addOrUpdate(config: ProviderConfig) {
        val list = store.providers
        val idx = list.indexOfFirst { it.id == config.id }
        if (idx >= 0) list[idx] = config else list.add(config)
        store.providers = list
    }

    fun remove(id: String) {
        val list = store.providers
        list.removeAll { it.id == id }
        store.providers = list
    }

    fun setPrimary(id: String) {
        store.primaryId = id
    }

    fun getPrimary(): String = store.primaryId

    fun resetUsage() {
        store.usages = mutableMapOf()
    }

    /** 带故障转移的调用 */
    suspend fun chat(messages: List<ChatMessage>, tools: List<ToolDefinition>): AIResponse {
        val configured = store.providers.filter { it.isConfigured }
        if (configured.isEmpty()) {
            return AIResponse(error = "还没有配置任何服务商。请到设置里填写 API Key。")
        }

        val usages = store.usages
        val ordered = configured.sortedWith(
            compareByDescending<ProviderConfig> { it.id == store.primaryId }
                .thenByDescending { usages[it.id]?.lastSuccessMs ?: 0L }
        )

        var lastError: AIResponse? = null
        val attempted = mutableSetOf<String>()

        val now = System.currentTimeMillis()
        for (config in ordered) {
            if (!attempted.add(config.id)) continue
            val usage = usages[config.id]
            if (usage?.disabled == true) continue
            // 处于 429 退避期内的服务商本轮跳过，到期后自动恢复
            if (usage != null && usage.rateLimitedUntilMs > now) continue

            val response = OpenAICompatibleProvider(config).chat(messages, tools)

            val u = usages.getOrPut(config.id) { ProviderUsage() }
            if (!response.isError) {
                u.successCount += 1
                u.lastSuccessMs = System.currentTimeMillis()
                u.lastError = ""
                u.isRateLimited = false
                u.rateLimitedUntilMs = 0L
                store.usages = usages
                return response
            } else {
                u.failCount += 1
                u.lastError = response.error ?: ""
                if (response.rateLimited || response.statusCode == 429) {
                    // 限额：临时退避（默认 45 秒），下轮自动恢复，不永久禁用
                    u.isRateLimited = true
                    u.rateLimitedUntilMs = System.currentTimeMillis() + COOLDOWN_MS
                } else {
                    val e = response.error.orEmpty()
                    // 401/403：Key 无效或无权限，禁用；网络错误仅计数不禁用
                    if (e.contains("401") || e.contains("403")) {
                        u.disabled = true
                    }
                }
                store.usages = usages
                lastError = response
            }
        }

        return lastError ?: AIResponse(error = "所有服务商都不可用，请检查配置或额度。")
    }

    /** 额度/状态报告（设置页展示） */
    fun usageReport(): String = buildString {
        val usages = store.usages
        store.providers.forEach { c ->
            val u = usages[c.id]
            append("• ${c.displayName}\n")
            append("  ${c.model}  ")
            append("成功 ${u?.successCount ?: 0} / 失败 ${u?.failCount ?: 0}")
            if (u?.disabled == true) append("  [已停用]")
            if (u?.isRateLimited == true) {
                val remain = ((u.rateLimitedUntilMs - System.currentTimeMillis()) / 1000).coerceAtLeast(0)
                append("  [已达限额，${remain}s 后恢复]")
            }
            if (!u?.lastError.isNullOrBlank()) append("\n  ${u?.lastError?.take(80)}")
            append('\n')
        }
    }
}
