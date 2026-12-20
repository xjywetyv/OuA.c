package com.ouac.app.agent

import com.google.gson.Gson
import com.google.gson.JsonParser
import com.ouac.app.ai.AIResponse
import com.ouac.app.ai.ChatMessage
import com.ouac.app.ai.ProviderManager
import com.ouac.app.ai.ToolDefinitions
import com.ouac.app.device.DeviceAction
import com.ouac.app.device.DeviceController
import com.ouac.app.device.DeviceResult
import com.ouac.app.security.ApprovalManager
import com.ouac.app.security.RiskEvaluator
import com.ouac.app.util.SettingsStore
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.asSharedFlow

/**
 * Agent 工作过程步骤（移植自 Eta 的 AgentEvent 分类思想）。
 * 每个步骤带阶段标记，UI 据此渲染成可展开的时间线。
 */
data class AgentStep(
    val phase: Phase,
    val text: String,
    val timeMs: Long = System.currentTimeMillis()
) {
    enum class Phase { ROUND, THINKING, TOOL, RESULT, RISK, DONE, RETRY }
}

/**
 * Agent 循环：
 * 用户指令 → 调用 AI（带工具定义）→ 解析工具调用 → 风险评估 → 授权确认 →
 * 执行设备操作 → 结果回填 → 再次调用 AI，直到 AI 给出最终文本或达到最大轮数。
 */
class AgentEngine(
    private val providerManager: ProviderManager,
    private val deviceController: DeviceController,
    private val approvalManager: ApprovalManager,
    private val store: SettingsStore
) {

    private val gson = Gson()
    private val history = mutableListOf<ChatMessage>()

    private val _events = MutableSharedFlow<AgentStep>(extraBufferCapacity = 64)
    val events = _events.asSharedFlow()

    suspend fun run(userInput: String): String {
        // 会话开始时注入 system 上下文（仅一次）：
        //  1) 沙盒能力说明——告知 AI 执行边界（安全关键）
        //  2) 长期记忆（Eta 设计）
        if (history.none { it.role == "system" }) {
            if (store.sandboxEnabled) {
                history.add(ChatMessage("system", deviceController.sandbox().capabilityPrompt()))
            }
            val memoryMd = deviceController.memoryStore().exportMarkdown()
            if (memoryMd.isNotBlank() && !memoryMd.startsWith("（暂无")) {
                history.add(ChatMessage("system", "以下是关于用户的长期记忆，请在回答时参考：\n$memoryMd"))
            }
            // 内置「高质量工作流」纪律——默认生效的行为准则（精简版，完整版见 use_skill → quality_workflow）
            history.add(
                ChatMessage(
                    "system",
                    "【高质量工作流 · 默认行为准则】始终遵守：先搜后做、改前先读、一次改全、少说废话、不编不漂、该记才记。" +
                        "① 写新功能/造轮子前先搜开源，判断 Star/维护/Issue/License/匹配度，直接用或基于它改，说明用了谁的库；不假装搜过、不编链接。" +
                        "② 改代码/文档前先读原文件，定义处/调用处/配置处/文档处一起改，最小改动、能跑完整、只做当前这件事。" +
                        "③ 表达结论先行、去客套、只答所问、不重复，简单问题一句话、能用列表别写大段，安全/风险/不可逆操作必须说清。" +
                        "④ 不知道就说不知道，不编事实/链接/API；同一问题修到第 3 次仍失败就停下换思路或问用户，不讨好、不硬试。" +
                        "⑤ 只记核心目标/偏好/规矩/决策，不记闲聊；上下文将满先压缩重点；存了要用、过时更新。" +
                        "每步自检：是不是最初要的、有没有编造、改动是否最小且一次改全、第一句是不是答案。需要完整规则时用 use_skill 加载 quality_workflow。"
                )
            )
        }
        history.add(ChatMessage("user", userInput))
        emit(AgentStep.Phase.ROUND, "收到指令：$userInput")

        val maxRounds = store.maxRounds.coerceIn(1, 20)
        for (round in 1..maxRounds) {
            emit(AgentStep.Phase.ROUND, "第 $round/$maxRounds 轮 · 请求模型")
            val response: AIResponse = providerManager.chat(history, ToolDefinitions.definitions)

            if (response.isError) {
                // 429 限额属于可恢复的临时状态，单独标记 RETRY
                val phase = if (response.rateLimited) AgentStep.Phase.RETRY else AgentStep.Phase.ROUND
                val msg = "模型调用失败：${response.error}"
                emit(phase, msg)
                history.removeAt(history.size - 1) // 回滚本次 user 消息，便于重试
                return msg
            }

            val calls = response.toolCalls
            if (calls.isNullOrEmpty()) {
                val finalText = response.text?.ifBlank { "（无内容）" } ?: "（模型未返回内容）"
                history.add(ChatMessage("assistant", finalText))
                emit(AgentStep.Phase.DONE, "完成")
                return finalText
            }

            // 记录 assistant 的工具调用意图
            history.add(ChatMessage("assistant", response.text, toolCalls = calls))

            for (call in calls) {
                val args = parseArgs(call.function.arguments)
                val action = DeviceAction(
                    name = call.function.name,
                    args = args,
                    callId = call.id
                )
                val risk = RiskEvaluator.assess(action)
                emit(AgentStep.Phase.RISK, "工具 ${action.name} · 风险等级：$risk")

                val approved = approvalManager.authorize(action, risk)
                val result: DeviceResult = if (approved) {
                    emit(AgentStep.Phase.TOOL, "执行 ${action.describe()}")
                    deviceController.execute(action)
                } else {
                    emit(AgentStep.Phase.TOOL, "已拒绝：${action.name}")
                    DeviceResult.fail("用户拒绝执行该操作")
                }

                emit(AgentStep.Phase.RESULT, if (result.success) "成功 · ${result.output}" else "失败 · ${result.error}")
                // 以 tool 角色回填结果，tool_call_id 对应本次调用
                history.add(
                    ChatMessage(
                        role = "tool",
                        content = gson.toJson(
                            mapOf(
                                "ok" to result.success,
                                "output" to result.output,
                                "error" to result.error
                            )
                        ),
                        toolCallId = call.id
                    )
                )
            }
        }

        val msg = "已达到最大推理轮数（$maxRounds），任务中止。"
        emit(AgentStep.Phase.DONE, msg)
        return msg
    }

    private fun parseArgs(json: String): Map<String, Any?> = try {
        val obj = JsonParser.parseString(json).asJsonObject
        obj.entrySet().associate { (key, value) ->
            key to when {
                value.isJsonNull -> null
                value.isJsonPrimitive -> value.asJsonPrimitive.let { p ->
                    when {
                        p.isBoolean -> p.asBoolean
                        p.isNumber -> p.asNumber
                        else -> p.asString
                    }
                }
                else -> value.toString()
            }
        }
    } catch (_: Exception) {
        emptyMap()
    }

    fun clearHistory() {
        history.clear()
        _events.tryEmit(AgentStep(AgentStep.Phase.DONE, "对话已清空"))
    }

    private suspend fun emit(phase: AgentStep.Phase, text: String) {
        _events.emit(AgentStep(phase, text))
    }
}
