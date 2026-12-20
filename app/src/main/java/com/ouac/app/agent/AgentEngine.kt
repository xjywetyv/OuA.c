package com.ouac.app.agent

import com.google.gson.Gson
import com.google.gson.JsonParser
import com.ouac.app.ai.AIResponse
import com.ouac.app.ai.ChatMessage
import com.ouac.app.ai.ProviderManager
import com.ouac.app.ai.ToolCall
import com.ouac.app.ai.ToolDefinitions
import com.ouac.app.ai.ToolFunction
import com.ouac.app.agent.automation.AutomationEngine
import com.ouac.app.agent.automation.AutomationStore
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
    private val store: SettingsStore,
    private val automationStore: AutomationStore? = null,
    private val automationEngine: AutomationEngine? = null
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
            // 设备能力说明：明确告诉 AI「能真正操控这台手机」，并给出无原生 function-calling 时的文本协议
            history.add(ChatMessage("system", deviceCapabilityPrompt()))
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
        // 收敛控制：记录已成功执行的操作指纹，避免「打开 QQ」这类简单指令因重复验证而空转到最大轮数
        val doneFingerprints = mutableSetOf<String>()
        var noProgressRounds = 0
        for (round in 1..maxRounds) {
            emit(AgentStep.Phase.ROUND, "第 $round/$maxRounds 轮 · 请求模型")
            // 连续无进展时，注入强收敛提示，逼迫模型给出最终答复而不是继续调工具
            if (noProgressRounds >= 2) {
                history.add(
                    ChatMessage(
                        "system",
                        "【收敛要求】目标操作已经完成或已多次尝试，不要再调用任何工具。" +
                            "请立即用一句话如实说明已完成的结果；若确实失败则说明原因。这是最后答复，不得再发起工具调用。"
                    )
                )
                emit(AgentStep.Phase.THINKING, "检测到重复操作，要求模型收敛并给出最终答复")
            }
            // v3.0：视觉开关关闭时不向模型暴露 see_screen，避免无图模型误调用
            val tools = if (store.visionEnabled) ToolDefinitions.definitions
            else ToolDefinitions.definitions.filterNot { it.name == "see_screen" }
            val response: AIResponse = providerManager.chat(history, tools)

            if (response.isError) {
                // 429 限额属于可恢复的临时状态，单独标记 RETRY
                val phase = if (response.rateLimited) AgentStep.Phase.RETRY else AgentStep.Phase.ROUND
                val msg = "模型调用失败：${response.error}"
                emit(phase, msg)
                history.removeAt(history.size - 1) // 回滚本次 user 消息，便于重试
                return msg
            }

            // 原生 function-calling 优先；若无，则从文本里解析工具调用协议（兼容免费网关模型）
            var calls = response.toolCalls
            var displayText = response.text
            if (calls.isNullOrEmpty()) {
                val parsed = parseTextToolCalls(response.text.orEmpty())
                if (parsed.first.isNotEmpty()) {
                    calls = parsed.first
                    displayText = parsed.second // 去掉工具标记后的说明文字
                    emit(AgentStep.Phase.ROUND, "模型以文本协议发起了 ${calls.size} 个工具调用")
                }
            }
            if (calls.isNullOrEmpty()) {
                val finalText = response.text?.ifBlank { "（无内容）" } ?: "（模型未返回内容）"
                history.add(ChatMessage("assistant", finalText))
                emit(AgentStep.Phase.DONE, "完成")
                return finalText
            }

            // 记录 assistant 的工具调用意图
            history.add(ChatMessage("assistant", displayText, toolCalls = calls))

            var roundHadNewAction = false
            for (call in calls) {
                val args = parseArgs(call.function.arguments)
                val action = DeviceAction(
                    name = call.function.name,
                    args = args,
                    callId = call.id
                )

                // 重复成功操作短路：同一工具+相同关键参数已成功执行过，直接回填"已完成"，不再真正执行
                val fingerprint = "${action.name}(${args.entries.sortedBy { it.key }.joinToString(",") { "${it.key}=${it.value}" }})"
                if (doneFingerprints.contains(fingerprint)) {
                    emit(AgentStep.Phase.RESULT, "跳过重复操作：${action.name}（本轮已成功执行过）")
                    history.add(
                        ChatMessage(
                            role = "tool",
                            content = gson.toJson(
                                mapOf("ok" to true, "output" to "该操作已成功执行过，无需重复。请据此直接给出最终答复。", "error" to null)
                            ),
                            toolCallId = call.id
                        )
                    )
                    continue
                }

                val risk = RiskEvaluator.assess(action)
                emit(AgentStep.Phase.RISK, "工具 ${action.name} · 风险等级：$risk")

                // v3.0 自动化工具：list_automations / run_automation 不经过设备层，直接处理
                val result: DeviceResult = when (action.name) {
                    "list_automations" -> {
                        emit(AgentStep.Phase.TOOL, "列出自动化流程")
                        DeviceResult.ok(automationStore?.listMarkdown() ?: "（自动化不可用）")
                    }
                    "run_automation" -> {
                        val name = args["name"]?.toString().orEmpty()
                        val target = automationStore?.list()?.find {
                            it.id.equals(name, true) || it.name == name
                                || it.triggers.split(",").any { t -> t.trim().equals(name, true) }
                        }
                        if (target == null || automationEngine == null) {
                            DeviceResult.fail("未找到自动化：$name。可用流程见 list_automations。")
                        } else {
                            emit(AgentStep.Phase.TOOL, "运行自动化「${target.name}」(${target.steps.size} 步)")
                            val results = automationEngine.run(target)
                            val report = automationEngine.report(results)
                            emit(AgentStep.Phase.RESULT, report)
                            DeviceResult.ok(report)
                        }
                    }
                    else -> {
                        val approved = approvalManager.authorize(action, risk)
                        if (approved) {
                            emit(AgentStep.Phase.TOOL, "执行 ${action.describe()}")
                            deviceController.execute(action)
                        } else {
                            emit(AgentStep.Phase.TOOL, "已拒绝：${action.name}")
                            DeviceResult.fail("用户拒绝执行该操作")
                        }
                    }
                }

                emit(AgentStep.Phase.RESULT, if (result.success) "成功 · ${result.output}" else "失败 · ${result.error}")
                if (result.success) {
                    doneFingerprints.add(fingerprint)
                    roundHadNewAction = true
                }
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
                        toolCallId = call.id,
                        // v3.0 视觉：截图结果随 tool 消息把图片回灌给模型，形成「看→懂→做」闭环
                        images = result.imageBase64?.let { listOf(it) }
                    )
                )
            }
            // 更新无进展计数：本轮有新成功操作则清零，否则累加（触发收敛提示）
            noProgressRounds = if (roundHadNewAction) 0 else noProgressRounds + 1
        }

        // 达到最大轮数：不再抛生硬的"任务中止"，而是让模型基于已有工具结果收尾总结
        val summary = trySummarize(history, providerManager)
        val msg = summary ?: "操作已执行，但未能在限定轮数内生成总结。请查看上方步骤了解已完成的动作。"
        emit(AgentStep.Phase.DONE, msg)
        return msg
    }

    /** 用一次不带工具的轻量请求，让模型基于已有结果给出最终答复；失败返回 null */
    private suspend fun trySummarize(
        history: MutableList<ChatMessage>,
        pm: ProviderManager
    ): String? = try {
        val messages = history + ChatMessage(
            "user",
            "现在请立即停止调用工具，用一句话如实总结刚才已经完成的操作和结果。不要再发起任何工具调用。"
        )
        val resp = pm.chat(messages, emptyList())
        if (!resp.isError && !resp.text.isNullOrBlank()) resp.text else null
    } catch (_: Throwable) { null }

    /**
     * 设备能力 system prompt：明确 AI 能真正操控手机，并规定无原生 function-calling 时的
     * 文本工具协议——让免费网关模型也能真实执行工具，而不是只说不做。
     */
    private fun deviceCapabilityPrompt(): String {
        val toolNames = (if (store.visionEnabled) ToolDefinitions.ALL
        else ToolDefinitions.ALL.filterNot { it.definition.name == "see_screen" })
            .joinToString("、") { it.definition.name }
        return "【OuA.c 设备能力】你现在连接到一台真实的 Android 手机，可以通过工具真实读取状态、操控界面和系统。" +
            "当用户要求查看电量/网络/设备信息、打开应用或设置、点击/输入、播报、写剪贴板、设置闹钟日历、控制媒体等时，" +
            "你必须调用对应工具去真实执行，绝不能假装完成或编造结果。执行后依据工具返回的结果如实回答。" +
            "【重要·避免空转】启动应用（launch_app 可直接传中文名如 QQ/微信）、设置开关这类单一操作，工具返回成功后就立刻用一句话答复用户，任务即告完成；" +
            "绝对不要反复调用 get_foreground_app、read_screen、see_screen 等去验证，也不要重复执行同一个操作。连续验证或重复调用会被系统拦截。" +
            "可用工具：$toolNames。" +
            "若当前模型不支持原生 function calling，请改用下面的文本协议发起工具调用（每行一个，可连续多个）：" +
            "「<<TOOL>>{\"name\":\"工具名\",\"arguments\":{...JSON参数...}}」" +
            "例如查询电量：<<TOOL>>{\"name\":\"get_battery\",\"arguments\":{}}。" +
            "用户说要跑某个自动化/流程时，先用 list_automations 找到名称，再用 run_automation 运行。" +
            (if (store.visionEnabled) "【视觉操作】当你需要理解屏幕上正在显示什么、或要按画面内容操作时，先调用 see_screen 工具——你会收到真实截图，" +
                "据此判断界面元素位置，再用 click/swipe/click_text 操作，必要时再次 see_screen 验证结果，形成「看→懂→做→再看」闭环。" else "") +
            "一次只在你确实需要读取真实数据或改变设备状态时发起工具调用；普通聊天直接回答。"
    }

    /**
     * 从文本中解析 <<TOOL>> 协议。返回 (工具调用列表, 移除标记后的文本)。
     * 兼容部分模型把 JSON 包在 ```json ``` 或多余空白里的情况。
     */
    private fun parseTextToolCalls(text: String): Pair<List<ToolCall>, String> {
        val calls = mutableListOf<ToolCall>()
        val regex = Regex("<<TOOL>>\\s*(\\{[\\s\\S]*?\\})")
        var clean = text
        regex.findAll(text).forEach { m ->
            try {
                val obj = JsonParser.parseString(m.groupValues[1]).asJsonObject
                val name = obj.get("name")?.asString ?: return@forEach
                val args = obj.get("arguments")?.toString() ?: "{}"
                // 只接受已定义的工具，防止模型幻觉出不存在的工具名
                if (ToolDefinitions.ALL.none { it.definition.name == name }) return@forEach
                calls.add(
                    ToolCall(
                        id = "text_${System.currentTimeMillis()}_${calls.size}",
                        function = ToolFunction(name, args)
                    )
                )
            } catch (_: Exception) { }
        }
        if (calls.isNotEmpty()) clean = text.replace(regex, "").trim()
        return calls to clean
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
