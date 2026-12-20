package com.ouac.app.util

import android.content.Context
import com.google.gson.Gson
import com.google.gson.JsonParser
import com.google.gson.reflect.TypeToken
import com.ouac.app.ai.ApiProtocol
import com.ouac.app.ai.CustomHeader
import com.ouac.app.ai.ProviderConfig
import com.ouac.app.ai.ProviderUsage

/** 配置与额度统计的本地持久化 */
class SettingsStore(context: Context) {

    private val prefs = context.applicationContext
        .getSharedPreferences("ouac_settings", Context.MODE_PRIVATE)
    private val gson = Gson()

    var providers: MutableList<ProviderConfig>
        get() {
            val json = prefs.getString("providers", null) ?: return mutableListOf()
            return try {
                // Gson 用 Unsafe 绕过 Kotlin 构造函数，旧数据缺失的字段会被注入 null，
                // 导致 ProviderConfig.candidates（modelCandidates + model）等计算属性空指针闪退。
                // 这里改为手动从 JSON 逐字段构造，所有字段都有非空兜底，彻底避免注入 null。
                val array = JsonParser.parseString(json).asJsonArray
                val result = mutableListOf<ProviderConfig>()
                for (i in 0 until array.size()) {
                    val el = array.get(i)
                    if (!el.isJsonObject) continue
                    val o = el.asJsonObject
                    fun str(key: String, def: String = ""): String =
                        if (o.has(key) && !o.get(key).isJsonNull) o.get(key).asString else def
                    fun bool(key: String, def: Boolean = false): Boolean =
                        if (o.has(key) && !o.get(key).isJsonNull) o.get(key).asBoolean else def

                    // 协议：兼容旧值/非法值，回退 OPENAI_CHAT
                    val protocol = try {
                        ApiProtocol.valueOf(str("protocol", "OPENAI_CHAT"))
                    } catch (_: Exception) {
                        ApiProtocol.OPENAI_CHAT
                    }
                    // 自定义请求头
                    val headers = mutableListOf<CustomHeader>()
                    if (o.has("customHeaders") && o.get("customHeaders").isJsonArray) {
                        o.getAsJsonArray("customHeaders").forEach { h ->
                            if (h.isJsonObject) {
                                val ho = h.asJsonObject
                                headers += CustomHeader(
                                    name = ho.get("name")?.asString ?: "",
                                    value = ho.get("value")?.asString ?: ""
                                )
                            }
                        }
                    }
                    // 候选模型
                    val candidates = mutableListOf<String>()
                    if (o.has("modelCandidates") && o.get("modelCandidates").isJsonArray) {
                        o.getAsJsonArray("modelCandidates").forEach { c ->
                            if (!c.isJsonNull) candidates += c.asString
                        }
                    }
                    result += ProviderConfig(
                        id = str("id", "legacy_$i"),
                        displayName = str("displayName", "旧服务商 $i"),
                        baseUrl = str("baseUrl"),
                        apiKey = str("apiKey"),
                        model = str("model"),
                        note = str("note"),
                        isFree = bool("isFree"),
                        keyless = bool("keyless"),
                        isCustom = bool("isCustom", true),
                        protocol = protocol,
                        customHeaders = headers,
                        systemPrompt = str("systemPrompt"),
                        modelCandidates = candidates
                    )
                }
                result
            } catch (_: Exception) {
                mutableListOf()
            }
        }
        set(value) {
            prefs.edit().putString("providers", gson.toJson(value)).apply()
        }

    var usages: MutableMap<String, ProviderUsage>
        get() {
            val json = prefs.getString("usages", null) ?: return mutableMapOf()
            return try {
                gson.fromJson<MutableMap<String, ProviderUsage>>(
                    json, object : TypeToken<MutableMap<String, ProviderUsage>>() {}.type
                ) ?: mutableMapOf()
            } catch (_: Exception) {
                mutableMapOf()
            }
        }
        set(value) {
            prefs.edit().putString("usages", gson.toJson(value)).apply()
        }

    var primaryId: String
        get() = prefs.getString("primary_id", "") ?: ""
        set(value) = prefs.edit().putString("primary_id", value).apply()

    var maxRounds: Int
        get() = prefs.getInt("max_rounds", 6)
        set(value) = prefs.edit().putInt("max_rounds", value).apply()

    var themeMode: String
        get() = prefs.getString("theme_mode", "LIGHT") ?: "LIGHT"
        set(value) = prefs.edit().putString("theme_mode", value).apply()

    /** 强调色种子（移植自 Eta），值取 AccentSeed.name。默认蓝，贴近 Eta 经典外观 */
    var accentSeed: String
        get() = prefs.getString("accent_seed", "BLUE") ?: "BLUE"
        set(value) = prefs.edit().putString("accent_seed", value).apply()

    /** 配色风格（移植自 Eta），值取 PaletteStyle.name */
    var paletteStyle: String
        get() = prefs.getString("palette_style", "TONAL_SPOT") ?: "TONAL_SPOT"
        set(value) = prefs.edit().putString("palette_style", value).apply()

    /** 深色模式纯黑背景（AMOLED） */
    var pureBlack: Boolean
        get() = prefs.getBoolean("pure_black", false)
        set(value) = prefs.edit().putBoolean("pure_black", value).apply()

    /** 首次启动引导是否已完成 */
    var onboardingDone: Boolean
        get() = prefs.getBoolean("onboarding_done", false)
        set(value) = prefs.edit().putBoolean("onboarding_done", value).apply()

    /** 沙盒是否启用（AI 的 shell 命令在隔离环境执行） */
    var sandboxEnabled: Boolean
        get() = prefs.getBoolean("sandbox_enabled", true)
        set(value) = prefs.edit().putBoolean("sandbox_enabled", value).apply()

    /** v3.0 语音播报：AI 回复后自动朗读 */
    var voiceReplyEnabled: Boolean
        get() = prefs.getBoolean("voice_reply", false)
        set(value) = prefs.edit().putBoolean("voice_reply", value).apply()

    /** v3.0 视觉增强：截图工具返回图片供模型分析 */
    var visionEnabled: Boolean
        get() = prefs.getBoolean("vision_enabled", true)
        set(value) = prefs.edit().putBoolean("vision_enabled", value).apply()

    /** 危险操作是否允许「本次会话始终允许」（内存态，不持久化更安全） */
    @Volatile
    var sessionAllowAll: Boolean = false

    companion object {
        @Volatile
        private var INSTANCE: SettingsStore? = null
        fun get(context: Context): SettingsStore =
            INSTANCE ?: synchronized(this) {
                INSTANCE ?: SettingsStore(context).also { INSTANCE = it }
            }
    }
}
