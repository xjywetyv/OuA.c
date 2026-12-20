package com.ouac.app.ai

/** AI 服务商统一接口。所有厂商走 OpenAI 兼容协议，便于随时切换。 */
interface AIProvider {
    val config: ProviderConfig
    suspend fun chat(messages: List<ChatMessage>, tools: List<ToolDefinition>): AIResponse
}
