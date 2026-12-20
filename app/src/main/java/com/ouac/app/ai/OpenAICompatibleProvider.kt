package com.ouac.app.ai

import com.google.gson.Gson
import com.google.gson.JsonArray
import com.google.gson.JsonObject
import com.google.gson.JsonParser
import com.google.gson.JsonPrimitive
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.RequestBody.Companion.toRequestBody
import java.util.concurrent.TimeUnit

/**
 * 多协议 Provider 实现（BYOK 增强，移植自 Eta 的多协议 ProviderSetting 思想）：
 * - OpenAI Chat Completions（默认，绝大多数厂商）
 * - OpenAI Responses
 * - Anthropic Messages
 * - Gemini GenerateContent
 * 支持自定义 Headers 与 systemPrompt 注入。
 */
class OpenAICompatibleProvider(override val config: ProviderConfig) : AIProvider {

    private val gson = Gson()
    private val client = OkHttpClient.Builder()
        .connectTimeout(20, TimeUnit.SECONDS)
        .readTimeout(120, TimeUnit.SECONDS)
        .writeTimeout(30, TimeUnit.SECONDS)
        .build()

    override suspend fun chat(
        messages: List<ChatMessage>,
        tools: List<ToolDefinition>
    ): AIResponse = withContext(Dispatchers.IO) {
        try {
            when (config.protocol) {
                ApiProtocol.OPENAI_CHAT -> chatOpenAi(messages, tools)
                ApiProtocol.OPENAI_RESPONSES -> chatOpenAiResponses(messages, tools)
                ApiProtocol.ANTHROPIC_MESSAGES -> chatAnthropic(messages, tools)
                ApiProtocol.GEMINI -> chatGemini(messages, tools)
            }
        } catch (e: Exception) {
            AIResponse(error = "${e.javaClass.simpleName}: ${e.message}", providerId = config.id)
        }
    }

    /** 免密网关固定 public；其余使用用户 Key */
    private fun bearer(): String = if (config.keyless) "public" else config.apiKey

    /** 构造带自定义 Header 的请求 */
    private fun buildRequest(url: String, body: String, vararg extra: Pair<String, String>): Request {
        val builder = Request.Builder()
            .url(url)
            .header("Content-Type", "application/json")
            .post(body.toRequestBody("application/json; charset=utf-8".toMediaType()))
        // 认证头：Anthropic 用 x-api-key，Gemini 用查询参数，OpenAI 用 Bearer
        extra.forEach { (k, v) -> builder.header(k, v) }
        config.customHeaders.forEach { h ->
            if (h.name.isNotBlank()) builder.header(h.name, h.value)
        }
        return builder.build()
    }

    /** 统一错误响应 */
    private fun errorResponse(code: Int, raw: String): AIResponse {
        val limited = code == 429
        return AIResponse(
            error = if (limited) "已达限额（429），下轮自动恢复" else "HTTP $code: ${raw.take(240)}",
            providerId = config.id,
            statusCode = code,
            rateLimited = limited
        )
    }

    // ---------- OpenAI Chat Completions ----------
    private fun chatOpenAi(messages: List<ChatMessage>, tools: List<ToolDefinition>): AIResponse {
        val url = config.baseUrl.trimEnd('/') + "/chat/completions"
        val finalMessages = injectSystem(messages)
        val toolArray = tools.map {
            mapOf(
                "type" to "function",
                "function" to mapOf(
                    "name" to it.name,
                    "description" to it.description,
                    "parameters" to it.parameters
                )
            )
        }
        val root = JsonObject().apply {
            addProperty("model", config.model)
            add("messages", openAiMessagesJson(finalMessages))
            add("tools", gson.toJsonTree(toolArray))
            addProperty("tool_choice", "auto")
            addProperty("temperature", 0.2)
        }
        val request = buildRequest(
            url, root.toString(),
            "Authorization" to "Bearer ${bearer()}"
        )
        return client.newCall(request).execute().use { resp ->
            val raw = resp.body?.string().orEmpty()
            if (!resp.isSuccessful) return@use errorResponse(resp.code, raw)
            parseOpenAi(raw)
        }
    }

    // ---------- OpenAI Responses ----------
    private fun chatOpenAiResponses(messages: List<ChatMessage>, tools: List<ToolDefinition>): AIResponse {
        val url = config.baseUrl.trimEnd('/') + "/responses"
        val finalMessages = injectSystem(messages)
        val toolArray = tools.map {
            mapOf(
                "type" to "function",
                "name" to it.name,
                "description" to it.description,
                "parameters" to it.parameters
            )
        }
        val root = JsonObject().apply {
            addProperty("model", config.model)
            add("input", gson.toJsonTree(finalMessages))
            add("tools", gson.toJsonTree(toolArray))
        }
        val request = buildRequest(
            url, root.toString(),
            "Authorization" to "Bearer ${bearer()}"
        )
        return client.newCall(request).execute().use { resp ->
            val raw = resp.body?.string().orEmpty()
            if (!resp.isSuccessful) return@use errorResponse(resp.code, raw)
            parseResponses(raw)
        }
    }

    // ---------- Anthropic Messages ----------
    private fun chatAnthropic(messages: List<ChatMessage>, tools: List<ToolDefinition>): AIResponse {
        val url = config.baseUrl.trimEnd('/') + "/messages"
        val toolArray = tools.map {
            mapOf(
                "name" to it.name,
                "description" to it.description,
                "input_schema" to it.parameters
            )
        }
        val messagesJson = JsonArray()
        messages.forEach { m ->
            val o = JsonObject()
            o.addProperty("role", if (m.role == "assistant") "assistant" else "user")
            val imgs = m.images?.filter { it.isNotBlank() }.orEmpty()
            if (imgs.isEmpty()) {
                o.addProperty("content", m.content ?: "")
            } else {
                val parts = JsonArray()
                if (!m.content.isNullOrBlank()) parts.add(JsonObject().apply {
                    addProperty("type", "text"); addProperty("text", m.content)
                })
                imgs.forEach { b64 -> parts.add(JsonObject().apply {
                    addProperty("type", "image")
                    add("source", JsonObject().apply {
                        addProperty("type", "base64")
                        addProperty("media_type", "image/jpeg")
                        addProperty("data", b64)
                    })
                }) }
                o.add("content", parts)
            }
            messagesJson.add(o)
        }
        val root = JsonObject().apply {
            addProperty("model", config.model)
            addProperty("max_tokens", 4096)
            if (config.systemPrompt.isNotBlank()) addProperty("system", config.systemPrompt)
            add("messages", messagesJson)
            add("tools", gson.toJsonTree(toolArray))
        }
        val request = buildRequest(
            url, root.toString(),
            "x-api-key" to bearer(),
            "anthropic-version" to "2023-06-01"
        )
        return client.newCall(request).execute().use { resp ->
            val raw = resp.body?.string().orEmpty()
            if (!resp.isSuccessful) return@use errorResponse(resp.code, raw)
            parseAnthropic(raw)
        }
    }

    // ---------- Gemini GenerateContent ----------
    private fun chatGemini(messages: List<ChatMessage>, tools: List<ToolDefinition>): AIResponse {
        val base = config.baseUrl.trimEnd('/')
        val url = "$base/models/${config.model}:generateContent?key=${bearer()}"
        val contents = JsonArray()
        messages.filter { it.role != "system" }.forEach { m ->
            val parts = JsonArray()
            if (!m.content.isNullOrBlank()) parts.add(JsonObject().apply { addProperty("text", m.content) })
            m.images?.filter { it.isNotBlank() }?.forEach { b64 ->
                parts.add(JsonObject().apply {
                    add("inline_data", JsonObject().apply {
                        addProperty("mime_type", "image/jpeg")
                        addProperty("data", b64)
                    })
                })
            }
            val content = JsonObject()
            content.add("parts", parts)
            content.addProperty("role", if (m.role == "assistant") "model" else "user")
            contents.add(content)
        }
        val root = JsonObject().apply { add("contents", contents) }
        if (config.systemPrompt.isNotBlank()) {
            val sys = JsonObject()
            sys.addProperty("text", config.systemPrompt)
            root.add("systemInstruction", JsonObject().apply { add("parts", JsonArray().apply { add(sys) }) })
        }
        val request = buildRequest(url, root.toString())
        return client.newCall(request).execute().use { resp ->
            val raw = resp.body?.string().orEmpty()
            if (!resp.isSuccessful) return@use errorResponse(resp.code, raw)
            parseGemini(raw)
        }
    }

    // ---------- systemPrompt 注入（OpenAI 系）----------
    private fun injectSystem(messages: List<ChatMessage>): List<ChatMessage> {
        if (config.systemPrompt.isBlank()) return messages
        if (messages.firstOrNull()?.role == "system") return messages
        return listOf(ChatMessage("system", config.systemPrompt)) + messages
    }

    // ---------- v3.0 多模态消息构建 ----------
    /** OpenAI Chat：把一条消息转成带图片 part 的 content（无图时退化为纯字符串） */
    private fun openAiContent(m: ChatMessage): Any {
        val imgs = m.images?.filter { it.isNotBlank() }.orEmpty()
        if (imgs.isEmpty()) return m.content ?: ""
        val parts = JsonArray()
        if (!m.content.isNullOrBlank()) {
            parts.add(JsonObject().apply {
                addProperty("type", "text")
                addProperty("text", m.content)
            })
        }
        imgs.forEach { b64 ->
            parts.add(JsonObject().apply {
                addProperty("type", "image_url")
                add("image_url", JsonObject().apply {
                    addProperty("url", "data:image/jpeg;base64,$b64")
                })
            })
        }
        return parts
    }

    /** 构造 OpenAI Chat messages 数组（含 tool_calls / tool_call_id / images） */
    private fun openAiMessagesJson(messages: List<ChatMessage>): JsonArray {
        val arr = JsonArray()
        messages.forEach { m ->
            val o = JsonObject()
            o.addProperty("role", m.role)
            o.add("content", gson.toJsonTree(openAiContent(m)))
            m.toolCallId?.let { o.addProperty("tool_call_id", it) }
            m.name?.let { o.addProperty("name", it) }
            m.toolCalls?.let { calls ->
                val tcArr = JsonArray()
                calls.forEach { c ->
                    val tc = JsonObject()
                    tc.addProperty("id", c.id)
                    tc.addProperty("type", c.type)
                    tc.add("function", JsonObject().apply {
                        addProperty("name", c.function.name)
                        addProperty("arguments", c.function.arguments)
                    })
                    tcArr.add(tc)
                }
                o.add("tool_calls", tcArr)
            }
            arr.add(o)
        }
        return arr
    }

    // ---------- 响应解析 ----------
    private fun parseOpenAi(raw: String): AIResponse {
        val obj = JsonParser.parseString(raw).asJsonObject
        val choices = obj.getAsJsonArray("choices")
        if (choices == null || choices.size() == 0)
            return AIResponse(error = "响应中没有 choices: ${raw.take(240)}", providerId = config.id)
        val message = choices[0].asJsonObject.getAsJsonObject("message")
        val content = message.get("content")?.takeIf { !it.isJsonNull }
            ?.let { if (it is JsonPrimitive) it.asString else it.toString() }
        val calls = mutableListOf<ToolCall>()
        message.getAsJsonArray("tool_calls")?.forEach { element ->
            val tc = element.asJsonObject
            val fn = tc.getAsJsonObject("function")
            val args = when (val a = fn.get("arguments")) {
                null -> "{}"
                is JsonPrimitive -> a.asString
                else -> a.toString()
            }
            calls.add(
                ToolCall(
                    id = tc.get("id")?.asString ?: "call_${System.currentTimeMillis()}",
                    function = ToolFunction(name = fn.get("name").asString, arguments = args)
                )
            )
        }
        return AIResponse(text = content, toolCalls = if (calls.isEmpty()) null else calls, providerId = config.id)
    }

    private fun parseResponses(raw: String): AIResponse {
        val obj = JsonParser.parseString(raw).asJsonObject
        val text = obj.getAsJsonArray("output")?.firstOrNull()?.asJsonObject
            ?.getAsJsonArray("content")?.firstOrNull()?.asJsonObject
            ?.get("text")?.asString
        val calls = mutableListOf<ToolCall>()
        obj.getAsJsonArray("output")?.forEach { o ->
            val name = o.asJsonObject.get("name")?.asString ?: return@forEach
            val args = o.asJsonObject.get("arguments")?.asString ?: "{}"
            val callId = o.asJsonObject.get("call_id")?.asString ?: "call_${System.currentTimeMillis()}"
            calls.add(ToolCall(callId, function = ToolFunction(name, args)))
        }
        return AIResponse(text = text, toolCalls = if (calls.isEmpty()) null else calls, providerId = config.id)
    }

    private fun parseAnthropic(raw: String): AIResponse {
        val obj = JsonParser.parseString(raw).asJsonObject
        val text = obj.getAsJsonArray("content")?.firstOrNull()?.asJsonObject
            ?.get("text")?.asString
        val calls = mutableListOf<ToolCall>()
        obj.getAsJsonArray("content")?.forEach { c ->
            if (c.asJsonObject.get("type")?.asString == "tool_use") {
                val id = c.asJsonObject.get("id").asString
                val name = c.asJsonObject.get("name").asString
                val args = c.asJsonObject.get("input")?.toString() ?: "{}"
                calls.add(ToolCall(id, function = ToolFunction(name, args)))
            }
        }
        return AIResponse(text = text, toolCalls = if (calls.isEmpty()) null else calls, providerId = config.id)
    }

    private fun parseGemini(raw: String): AIResponse {
        val obj = JsonParser.parseString(raw).asJsonObject
        val candidate = obj.getAsJsonArray("candidates")?.firstOrNull()?.asJsonObject
        val parts = candidate?.getAsJsonObject("content")?.getAsJsonArray("parts")
        var text: String? = null
        val calls = mutableListOf<ToolCall>()
        parts?.forEach { p ->
            val po = p.asJsonObject
            if (po.has("text")) text = po.get("text").asString
            if (po.has("functionCall")) {
                val fc = po.getAsJsonObject("functionCall")
                calls.add(
                    ToolCall(
                        "call_${System.currentTimeMillis()}",
                        function = ToolFunction(
                            fc.get("name").asString,
                            fc.get("args")?.toString() ?: "{}"
                        )
                    )
                )
            }
        }
        return AIResponse(text = text, toolCalls = if (calls.isEmpty()) null else calls, providerId = config.id)
    }
}
