package com.ouac.app.agent.automation

import com.google.gson.Gson
import com.google.gson.JsonParser
import com.ouac.app.ai.ToolDefinitions
import com.ouac.app.agent.automation.AutomationStore.Automation
import com.ouac.app.device.DeviceAction
import com.ouac.app.device.DeviceController
import com.ouac.app.device.DeviceResult
import com.ouac.app.security.ApprovalManager
import com.ouac.app.security.RiskEvaluator

/**
 * v3.0 自动化执行器：顺序执行一条自动化的所有步骤，每步都走与 AI 完全相同的
 * 「风险评估 → 授权确认 → 设备执行」链路，保证安全策略不被绕过。
 */
class AutomationEngine(
    private val device: DeviceController,
    private val approval: ApprovalManager,
    private val store: AutomationStore
) {
    private val gson = Gson()

    data class StepResult(val tool: String, val ok: Boolean, val detail: String)

    suspend fun run(automation: Automation): List<StepResult> {
        val results = mutableListOf<StepResult>()
        for (step in automation.steps) {
            if (ToolDefinitions.ALL.none { it.definition.name == step.tool }) {
                results += StepResult(step.tool, false, "未知工具：${step.tool}")
                continue
            }
            val args = parseArgs(step.args)
            val action = DeviceAction(step.tool, args, "auto_${System.currentTimeMillis()}")
            val risk = RiskEvaluator.assess(action)
            val approved = approval.authorize(action, risk)
            val result: DeviceResult = if (approved) device.execute(action)
            else DeviceResult.fail("用户拒绝执行该步骤")
            results += StepResult(
                tool = step.tool,
                ok = result.success,
                detail = if (result.success) result.output else (result.error ?: "失败")
            )
        }
        return results
    }

    suspend fun runById(id: String): List<StepResult>? {
        val a = store.get(id) ?: return null
        return run(a)
    }

    fun report(results: List<StepResult>): String = buildString {
        val okCount = results.count { it.ok }
        append("自动化执行完成：$okCount/${results.size} 步成功\n")
        results.forEachIndexed { i, r ->
            append("${i + 1}. ${r.tool} · ${if (r.ok) "成功" else "失败"}：").append(r.detail.take(120)).append('\n')
        }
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
}
