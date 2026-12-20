package com.ouac.app.util

import android.content.Context
import com.google.gson.Gson
import com.google.gson.reflect.TypeToken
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
                gson.fromJson<MutableList<ProviderConfig>>(
                    json, object : TypeToken<MutableList<ProviderConfig>>() {}.type
                ) ?: mutableListOf()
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
