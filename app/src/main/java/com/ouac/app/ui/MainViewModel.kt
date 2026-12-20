package com.ouac.app.ui

import android.app.Application
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import com.ouac.app.OuAApplication
import com.ouac.app.ai.ProviderConfig
import com.ouac.app.ai.ToolDefinitions
import com.ouac.app.device.DeviceAction
import com.ouac.app.device.DeviceResult
import com.ouac.app.device.RiskLevel
import com.ouac.app.security.ApprovalManager
import com.ouac.app.ui.theme.AccentSeed
import com.ouac.app.ui.theme.PaletteStyle
import com.ouac.app.ui.theme.ThemeMode
import com.ouac.app.util.SettingsStore
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharedFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asSharedFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch
import kotlinx.coroutines.delay

/** 界面消息 */
data class UiMessage(
    val id: Long = System.currentTimeMillis() + Math.random().toLong(),
    val role: Role,
    val text: String,
    /** 工作过程阶段（移植自 Eta 的 AgentEvent 分类） */
    val phase: Phase = Phase.NONE,
    /** 是否正在逐字流式输出（用于显示打字光标） */
    val streaming: Boolean = false
) {
    enum class Role { USER, ASSISTANT, LOG, ERROR }

    /** 工作过程阶段：折叠为一条可展开的时间线 */
    enum class Phase {
        NONE, ROUND, THINKING, TOOL, RESULT, RISK, DONE, RETRY
    }
}

/** 待确认的授权请求 */
data class UiApproval(
    val describe: String,
    val risk: RiskLevel,
    val actionName: String
)

class MainViewModel(app: Application) : AndroidViewModel(app) {

    private val application = app as OuAApplication
    private val store: SettingsStore get() = application.store

    private val _messages = MutableStateFlow<List<UiMessage>>(
        listOf(
            UiMessage(
                role = UiMessage.Role.ASSISTANT,
                text = "你好，我是 OuA.c，你的本机智能助手。我支持设备操控、联网搜索、长期记忆与定时任务。" +
                    "危险操作会先征得你的同意。设计灵感源自开源项目 Eta（GPL-3.0）。"
            )
        )
    )
    val messages: StateFlow<List<UiMessage>> = _messages.asStateFlow()

    private val _running = MutableStateFlow(false)
    val running: StateFlow<Boolean> = _running.asStateFlow()

    private val _approval = MutableStateFlow<UiApproval?>(null)
    val approval: StateFlow<UiApproval?> = _approval.asStateFlow()

    private val _toast = MutableSharedFlow<String>(extraBufferCapacity = 8)
    val toast: SharedFlow<String> = _toast.asSharedFlow()

    private val _shizukuReady = MutableStateFlow(false)
    val shizukuReady: StateFlow<Boolean> = _shizukuReady.asStateFlow()

    private val _a11yReady = MutableStateFlow(false)
    val a11yReady: StateFlow<Boolean> = _a11yReady.asStateFlow()

    private val _themeMode = MutableStateFlow(
        runCatching { ThemeMode.valueOf(store.themeMode) }.getOrDefault(ThemeMode.SYSTEM)
    )
    val themeMode: StateFlow<ThemeMode> = _themeMode.asStateFlow()

    private val _accentSeed = MutableStateFlow(AccentSeed.from(store.accentSeed))
    val accentSeed: StateFlow<AccentSeed> = _accentSeed.asStateFlow()

    private val _paletteStyle = MutableStateFlow(PaletteStyle.from(store.paletteStyle))
    val paletteStyle: StateFlow<PaletteStyle> = _paletteStyle.asStateFlow()

    private val _pureBlack = MutableStateFlow(store.pureBlack)
    val pureBlack: StateFlow<Boolean> = _pureBlack.asStateFlow()

    private val _sandboxEnabled = MutableStateFlow(store.sandboxEnabled)
    val sandboxEnabled: StateFlow<Boolean> = _sandboxEnabled.asStateFlow()

    private val _voiceReplyEnabled = MutableStateFlow(store.voiceReplyEnabled)
    val voiceReplyEnabled: StateFlow<Boolean> = _voiceReplyEnabled.asStateFlow()

    private val _visionEnabled = MutableStateFlow(store.visionEnabled)
    val visionEnabled: StateFlow<Boolean> = _visionEnabled.asStateFlow()

    init {
        refreshStatus()
        viewModelScope.launch {
            application.agentEngine.events.collect { step ->
                val phase = when (step.phase) {
                    com.ouac.app.agent.AgentStep.Phase.ROUND -> UiMessage.Phase.ROUND
                    com.ouac.app.agent.AgentStep.Phase.THINKING -> UiMessage.Phase.THINKING
                    com.ouac.app.agent.AgentStep.Phase.TOOL -> UiMessage.Phase.TOOL
                    com.ouac.app.agent.AgentStep.Phase.RESULT -> UiMessage.Phase.RESULT
                    com.ouac.app.agent.AgentStep.Phase.RISK -> UiMessage.Phase.RISK
                    com.ouac.app.agent.AgentStep.Phase.DONE -> UiMessage.Phase.DONE
                    com.ouac.app.agent.AgentStep.Phase.RETRY -> UiMessage.Phase.RETRY
                }
                append(UiMessage(role = UiMessage.Role.LOG, text = step.text, phase = phase))
            }
        }
        viewModelScope.launch {
            application.approvalManager.requests.collect { req ->
                _approval.value = UiApproval(
                    describe = req.action.describe(),
                    risk = req.risk,
                    actionName = req.action.name
                )
            }
        }
    }

    fun refreshStatus() {
        _shizukuReady.value = application.deviceController.isShizukuReady()
        _a11yReady.value = application.deviceController.isAccessibilityReady()
    }

    fun setThemeMode(mode: ThemeMode) {
        _themeMode.value = mode
        store.themeMode = mode.name
    }

    fun setAccentSeed(seed: AccentSeed) {
        _accentSeed.value = seed
        store.accentSeed = seed.name
    }

    fun setPaletteStyle(style: PaletteStyle) {
        _paletteStyle.value = style
        store.paletteStyle = style.name
    }

    fun setPureBlack(enabled: Boolean) {
        _pureBlack.value = enabled
        store.pureBlack = enabled
    }

    fun setSandboxEnabled(enabled: Boolean) {
        _sandboxEnabled.value = enabled
        store.sandboxEnabled = enabled
        application.agentEngine.clearHistory()
        showToast(if (enabled) "AI 沙盒已开启（新会话生效）" else "AI 沙盒已关闭（新会话生效）")
    }

    fun setVoiceReplyEnabled(enabled: Boolean) {
        _voiceReplyEnabled.value = enabled
        store.voiceReplyEnabled = enabled
        showToast(if (enabled) "语音播报已开启" else "语音播报已关闭")
    }

    fun setVisionEnabled(enabled: Boolean) {
        _visionEnabled.value = enabled
        store.visionEnabled = enabled
        application.agentEngine.clearHistory()
        showToast(if (enabled) "视觉能力已开启（新会话生效）" else "视觉能力已关闭（新会话生效）")
    }

    fun send(text: String) {
        if (text.isBlank() || _running.value) return
        append(UiMessage(role = UiMessage.Role.USER, text = text))
        _running.value = true
        viewModelScope.launch {
            try {
                val answer = application.agentEngine.run(text)
                // 逐字流式输出：先放一条空消息，再按字符逐步追加，模拟打字机效果
                val msgId = System.currentTimeMillis()
                append(UiMessage(id = msgId, role = UiMessage.Role.ASSISTANT, text = "", streaming = true))
                streamAnswer(msgId, answer)
                // v3.0 语音播报：开启后自动朗读回复（去掉 Markdown 标记，取前 200 字）
                if (store.voiceReplyEnabled && answer.isNotBlank()) {
                    val spoken = answer.replace(Regex("```[\\s\\S]*?```"), "代码略")
                        .replace("**", "").replace("`", "").replace("#", "")
                        .trim().take(200)
                    application.deviceController.deviceTools().speak(spoken)
                }
            } catch (e: Exception) {
                append(UiMessage(role = UiMessage.Role.ERROR, text = "错误：${e.message}"))
            } finally {
                _running.value = false
                refreshStatus()
            }
        }
    }

    /**
     * 打字机逐字输出。按字符追加，标点稍作停顿；长文本自适应提速，避免等待过久。
     * 用户在新消息发出时可点击跳过——这里用 presence 检测，若已有更新消息则直接补全。
     */
    private suspend fun streamAnswer(msgId: Long, answer: String) {
        if (answer.isEmpty()) {
            updateMessage(msgId) { it.copy(text = "（无内容）", streaming = false) }
            return
        }
        val chars = answer.toCharArray()
        // 长文本每帧多吐几个字，控制在合理总时长内
        val chunk = when {
            chars.size > 1200 -> 8
            chars.size > 600 -> 5
            chars.size > 200 -> 3
            else -> 1
        }
        val baseDelay = 18L
        val sb = StringBuilder()
        var i = 0
        while (i < chars.size) {
            // 若这条消息已被新内容取代（例如清空会话），中止流式
            if (_messages.value.none { it.id == msgId }) return
            val end = (i + chunk).coerceAtMost(chars.size)
            for (k in i until end) sb.append(chars[k])
            updateMessage(msgId) { it.copy(text = sb.toString(), streaming = true) }
            i = end
            // 句末标点停顿更自然
            val last = chars[end - 1]
            val pause = if (last == '。' || last == '！' || last == '？' || last == '\n' ||
                last == '.' || last == '!' || last == '?') baseDelay * 4 else baseDelay
            delay(pause)
        }
        updateMessage(msgId) { it.copy(text = answer, streaming = false) }
    }

    /** 更新指定 id 的消息 */
    private fun updateMessage(id: Long, transform: (UiMessage) -> UiMessage) {
        _messages.value = _messages.value.map { if (it.id == id) transform(it) else it }
    }

    /** 跳过打字动画：把正在流式的消息一次性补全 */
    fun skipStreaming() {
        _messages.value = _messages.value.map { m ->
            if (m.streaming) m.copy(streaming = false) else m
        }
    }

    fun clearChat() {
        application.agentEngine.clearHistory()
        _messages.value = listOf(
            UiMessage(role = UiMessage.Role.ASSISTANT, text = "对话已清空，我们可以重新开始。")
        )
    }

    fun resolveApproval(approved: Boolean, rememberSession: Boolean) {
        application.approvalManager.resolve(
            ApprovalManager.Decision(approved, rememberSession)
        )
        _approval.value = null
    }

    private fun append(msg: UiMessage) {
        _messages.value = _messages.value + msg
    }

    fun showToast(text: String) {
        _toast.tryEmit(text)
    }

    // ---------- 服务商管理（BYOK） ----------
    fun providers(): List<ProviderConfig> = application.providerManager.listProviders()

    fun primaryId(): String = application.providerManager.getPrimary()

    fun addOrUpdateProvider(config: ProviderConfig) {
        application.providerManager.addOrUpdate(config)
        application.providerManager.setPrimary(config.id)
        showToast("已保存并设为首选：${config.displayName}")
    }

    fun removeProvider(id: String) {
        application.providerManager.remove(id)
        showToast("已删除服务商")
    }

    fun setPrimary(id: String) {
        application.providerManager.setPrimary(id)
        showToast("已切换首选服务商")
    }

    fun usageReport(): String = application.providerManager.usageReport()

    fun resetUsage() {
        application.providerManager.resetUsage()
        showToast("额度统计已重置")
    }

    // ---------- 工具箱：直接执行真实设备工具 ----------
    /** 全部工具及其风险等级（供工具箱展示） */
    fun allTools(): List<Pair<com.ouac.app.ai.ToolDefinition, RiskLevel>> =
        ToolDefinitions.ALL.map { it.definition to it.risk }

    /** 工具的参数 schema（properties 名称→类型描述，required 列表） */
    data class ToolSchema(
        val properties: List<Prop>,
        val required: List<String>
    ) {
        data class Prop(val name: String, val type: String, val description: String, val default: String)
    }

    fun toolSchema(name: String): ToolSchema {
        val def = ToolDefinitions.ALL.firstOrNull { it.definition.name == name }?.definition
            ?: return ToolSchema(emptyList(), emptyList())
        val root = def.parameters
        @Suppress("UNCHECKED_CAST")
        val props = (root["properties"] as? Map<String, Map<String, Any>>) ?: emptyMap()
        @Suppress("UNCHECKED_CAST")
        val required = (root["required"] as? List<String>) ?: emptyList()
        val list = props.map { (key, meta) ->
            ToolSchema.Prop(
                name = key,
                type = (meta["type"] as? String) ?: "string",
                description = (meta["description"] as? String) ?: "",
                default = ""
            )
        }
        return ToolSchema(list, required)
    }

    /**
     * 工具箱直接执行一个工具：仍走风险评估与授权，与 AI 调用完全同一条链路。
     * 参数由 UI 收集为字符串，这里按 schema 类型转换为 Int/Boolean。
     */
    suspend fun runTool(name: String, rawArgs: Map<String, String>): DeviceResult {
        val schema = toolSchema(name)
        val typed = mutableMapOf<String, Any?>()
        rawArgs.forEach { (k, v) ->
            if (v.isBlank()) return@forEach
            val prop = schema.properties.firstOrNull { it.name == k }
            typed[k] = when (prop?.type) {
                "integer", "number" -> v.toIntOrNull() ?: v.toLongOrNull() ?: v
                "boolean" -> v.equals("true", true) || v == "1"
                else -> v
            }
        }
        val action = DeviceAction(name, typed, "manual_${System.currentTimeMillis()}")
        val risk = ToolDefinitions.riskOf(name)
        val approved = application.approvalManager.authorize(action, risk)
        return if (approved) {
            application.deviceController.execute(action)
        } else {
            DeviceResult.fail("已取消执行")
        }
    }
}
