package com.ouac.app.ai

import com.google.gson.annotations.SerializedName

/** 一条对话消息 */
data class ChatMessage(
    val role: String,
    val content: String? = null,
    @SerializedName("tool_calls")
    val toolCalls: List<ToolCall>? = null,
    @SerializedName("tool_call_id")
    val toolCallId: String? = null,
    val name: String? = null,
    /** v3.0 多模态：随消息一起发送的截图（base64，不含 data: 前缀）。仅视觉模型使用。 */
    val images: List<String>? = null
)

/** 一次工具调用（OpenAI function calling 格式） */
data class ToolCall(
    val id: String,
    val type: String = "function",
    val function: ToolFunction
)

data class ToolFunction(
    val name: String,
    val arguments: String
)

/** 工具定义（function calling schema） */
data class ToolDefinition(
    val name: String,
    val description: String,
    val parameters: Map<String, Any>
)

/** AI 响应 */
data class AIResponse(
    val text: String? = null,
    val toolCalls: List<ToolCall>? = null,
    val providerId: String? = null,
    val error: String? = null,
    val statusCode: Int = 0,
    /** 是否限额（429），下轮自动恢复 */
    val rateLimited: Boolean = false
) {
    val isError: Boolean get() = error != null
}

/** 请求协议（移植自 Eta 的 ApiProtocol，与服务商品牌解耦） */
enum class ApiProtocol(val label: String) {
    OPENAI_CHAT("OpenAI Chat Completions"),
    OPENAI_RESPONSES("OpenAI Responses"),
    ANTHROPIC_MESSAGES("Anthropic Messages"),
    GEMINI("Gemini GenerateContent");

    companion object {
        fun from(name: String): ApiProtocol = values().find { it.name == name } ?: OPENAI_CHAT
    }
}

/** 自定义请求头（移植自 Eta 的 CustomHeader） */
data class CustomHeader(val name: String, val value: String)

/** 服务商配置 */
data class ProviderConfig(
    val id: String,
    val displayName: String,
    val baseUrl: String,
    val apiKey: String,
    val model: String,
    val note: String = "",
    val isFree: Boolean = false,
    /** 免密网关：无需用户填写 Key，使用固定公共凭据（如 OpenCode Zen 的 Bearer public） */
    val keyless: Boolean = false,
    /** 用户自定义服务商（BYOK）：可自由编辑/删除 */
    val isCustom: Boolean = false,
    /** 请求协议（默认 OpenAI 兼容） */
    val protocol: ApiProtocol = ApiProtocol.OPENAI_CHAT,
    /** 自定义请求头（BYOK 高级选项） */
    val customHeaders: List<CustomHeader> = emptyList(),
    /** 系统提示词（BYOK 高级选项） */
    val systemPrompt: String = "",
    /** 候选模型列表：从远端 /models 拉取或手动逗号分隔导入，供 UI 选择；model 为其中当前选中项 */
    val modelCandidates: List<String> = emptyList()
) {
    val isConfigured: Boolean
        get() = baseUrl.isNotBlank() && (keyless || apiKey.isNotBlank())

    /** 候选模型（含当前选中项，去重保序），供选择列表使用。做 null 兜底，兼容旧数据反序列化。 */
    val candidates: List<String>
        get() = try {
            ((modelCandidates ?: emptyList()) + (model ?: "")).map { it.trim() }.filter { it.isNotBlank() }.distinct()
        } catch (_: Throwable) {
            listOfNotNull(model).filter { it.isNotBlank() }
        }
}

/** 服务商使用统计（用于额度追踪） */
data class ProviderUsage(
    var successCount: Int = 0,
    var failCount: Int = 0,
    var lastSuccessMs: Long = 0L,
    var disabled: Boolean = false,
    var lastError: String = "",
    /** 429 限额后的临时退避截止时间；到期自动恢复，不做永久禁用 */
    var rateLimitedUntilMs: Long = 0L,
    /** 是否正处于「已达限额」状态（供 UI 展示） */
    var isRateLimited: Boolean = false
)
