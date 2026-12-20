package com.ouac.app.device

/** 操作风险等级 */
enum class RiskLevel { SAFE, MODERATE, DANGEROUS }

/** 设备操作结果 */
data class DeviceResult(
    val success: Boolean,
    val output: String = "",
    val error: String? = null
) {
    companion object {
        fun ok(output: String) = DeviceResult(true, output)
        fun fail(error: String) = DeviceResult(false, error = error)
    }
}

/** 一次待执行的操作，由 AI 的工具调用解析而来 */
data class DeviceAction(
    val name: String,
    val args: Map<String, Any?>,
    val callId: String
) {
    /** 人类可读描述，用于确认弹窗 */
    fun describe(): String = buildString {
        append(name).append('(')
        append(args.entries.joinToString { "${it.key}=${it.value}" })
        append(')')
    }
}
