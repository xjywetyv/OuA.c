package com.ouac.app.ai

import com.google.gson.JsonParser
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import okhttp3.OkHttpClient
import okhttp3.Request
import java.util.concurrent.TimeUnit

/**
 * 远端模型列表拉取器：
 * 从服务商的 /models 端点自动拉取可用模型 ID，省去手动填写。
 *
 * 支持各协议的常见模型列表端点：
 * - OpenAI Chat / Responses：GET {baseUrl}/models → data[].id
 * - Anthropic：GET {baseUrl}/models → data[].id（x-api-key + anthropic-version）
 * - Gemini：GET {baseUrl}/models?key=... → models[].name（去掉 models/ 前缀）
 *
 * 认证与自定义 Header 复用 ProviderConfig：免密网关用 Bearer public，其余用用户 Key。
 * 移植自 Eta 的「从 models.dev / 服务端点导入模型」思想。
 */
object ModelFetcher {

    /** 拉取结果：成功时 models 非空，失败时 error 非空 */
    data class FetchResult(
        val models: List<String> = emptyList(),
        val error: String? = null
    ) {
        val ok: Boolean get() = error == null && models.isNotEmpty()
    }

    private val client = OkHttpClient.Builder()
        .connectTimeout(20, TimeUnit.SECONDS)
        .readTimeout(30, TimeUnit.SECONDS)
        .build()

    suspend fun fetch(config: ProviderConfig): FetchResult = withContext(Dispatchers.IO) {
        if (config.baseUrl.isBlank()) {
            return@withContext FetchResult(error = "请先填写 Base URL")
        }
        try {
            val url = buildUrl(config)
            val request = buildRequest(config, url)
            client.newCall(request).execute().use { resp ->
                val raw = resp.body?.string().orEmpty()
                if (!resp.isSuccessful) {
                    val msg = when (resp.code) {
                        401, 403 -> "认证失败（${resp.code}），请检查 API Key"
                        404 -> "该服务不支持 /models 端点，请手动填写模型"
                        429 -> "请求过于频繁（429），请稍后再试"
                        else -> "HTTP ${resp.code}: ${raw.take(160)}"
                    }
                    return@use FetchResult(error = msg)
                }
                val models = parseModels(config.protocol, raw)
                if (models.isEmpty()) {
                    FetchResult(error = "未解析到模型，请检查接口返回格式，或手动填写")
                } else {
                    FetchResult(models = models)
                }
            }
        } catch (e: Exception) {
            FetchResult(error = "${e.javaClass.simpleName}: ${e.message}")
        }
    }

    /** 构造模型列表端点 URL */
    private fun buildUrl(config: ProviderConfig): String {
        val base = config.baseUrl.trim().trimEnd('/')
        return when (config.protocol) {
            ApiProtocol.GEMINI -> {
                // 原生 Gemini 端点用查询参数传 Key；OpenAI 兼容端点则走 Bearer
                val key = if (config.keyless) "public" else config.apiKey
                "$base/models?key=$key"
            }
            else -> "$base/models"
        }
    }

    /** 构造请求（GET）并附加认证与自定义 Header */
    private fun buildRequest(config: ProviderConfig, url: String): Request {
        val builder = Request.Builder().url(url).get()
        when (config.protocol) {
            ApiProtocol.ANTHROPIC_MESSAGES -> {
                builder.header("x-api-key", if (config.keyless) "public" else config.apiKey)
                builder.header("anthropic-version", "2023-06-01")
            }
            ApiProtocol.GEMINI -> {
                // Key 已在 URL 查询参数中
            }
            else -> {
                builder.header("Authorization", "Bearer ${if (config.keyless) "public" else config.apiKey}")
            }
        }
        config.customHeaders.forEach { h ->
            if (h.name.isNotBlank()) builder.header(h.name, h.value)
        }
        return builder.build()
    }

    /** 解析各协议返回的模型列表，并做去重 / 过滤 */
    private fun parseModels(protocol: ApiProtocol, raw: String): List<String> {
        val root = try {
            JsonParser.parseString(raw).asJsonObject
        } catch (_: Exception) {
            return emptyList()
        }
        val result = LinkedHashSet<String>()
        try {
            when (protocol) {
                ApiProtocol.GEMINI -> {
                    root.getAsJsonArray("models")?.forEach { el ->
                        val name = el.asJsonObject.get("name")?.asString ?: return@forEach
                        result.add(name.removePrefix("models/"))
                    }
                }
                else -> {
                    // OpenAI / Anthropic 均为 data[].id
                    val array = root.getAsJsonArray("data")
                        ?: root.getAsJsonArray("models") // 兼容个别服务用 models 字段
                    array?.forEach { el ->
                        val id = when {
                            el.isJsonPrimitive -> el.asString
                            el.isJsonObject -> el.asJsonObject.get("id")?.asString
                                ?: el.asJsonObject.get("name")?.asString
                            else -> null
                        }
                        if (!id.isNullOrBlank()) result.add(id)
                    }
                }
            }
        } catch (_: Exception) {
            // 解析异常时返回已收集到的部分
        }
        return result.toList()
    }
}
