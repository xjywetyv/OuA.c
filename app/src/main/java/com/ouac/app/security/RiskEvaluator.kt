package com.ouac.app.security

import com.ouac.app.ai.ToolDefinitions
import com.ouac.app.device.DeviceAction
import com.ouac.app.device.RiskLevel

/**
 * 风险分级：Kotlin 工具表 + C++ native 规则双重判定，取更高等级。
 */
object RiskEvaluator {

    init {
        System.loadLibrary("ouac-risk")
    }

    private external fun assessNative(action: String): Int

    fun assess(action: DeviceAction): RiskLevel {
        val tableRisk = ToolDefinitions.riskOf(action.name)
        val nativeRisk = try {
            fromInt(assessNative(action.name + " " + action.describe()))
        } catch (_: Throwable) {
            RiskLevel.SAFE
        }
        return maxOf(tableRisk, nativeRisk)
    }

    private fun fromInt(value: Int): RiskLevel = when (value) {
        2 -> RiskLevel.DANGEROUS
        1 -> RiskLevel.MODERATE
        else -> RiskLevel.SAFE
    }
}
