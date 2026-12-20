package com.ouac.app.agent.web

import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import okhttp3.OkHttpClient
import okhttp3.Request
import org.jsoup.Jsoup
import java.util.concurrent.TimeUnit

/**
 * 联网搜索（移植自 Eta 的 agent/web/PublicWebSearch 设计思想）。
 * 使用 DuckDuckGo 的公开 HTML 结果页，无需 API Key。
 */
object WebSearch {
    private val client = OkHttpClient.Builder()
        .connectTimeout(15, TimeUnit.SECONDS)
        .readTimeout(20, TimeUnit.SECONDS)
        .build()

    data class Result(val title: String, val url: String, val snippet: String)

    suspend fun search(query: String, limit: Int = 5): String = withContext(Dispatchers.IO) {
        try {
            val encoded = java.net.URLEncoder.encode(query, "UTF-8")
            val url = "https://html.duckduckgo.com/html/?q=$encoded"
            val request = Request.Builder()
                .url(url)
                .header("User-Agent", "Mozilla/5.0 (Linux; Android 13) OuA.c/1.0")
                .build()
            val html = client.newCall(request).execute().use { resp ->
                if (!resp.isSuccessful) return@withContext "搜索失败：HTTP ${resp.code}"
                resp.body?.string().orEmpty()
            }
            val doc = Jsoup.parse(html)
            val results = mutableListOf<Result>()
            doc.select(".result").forEach { el ->
                if (results.size >= limit.coerceIn(1, 10)) return@forEach
                val titleEl = el.selectFirst(".result__a") ?: return@forEach
                val snippetEl = el.selectFirst(".result__snippet")
                results.add(
                    Result(
                        title = titleEl.text(),
                        url = titleEl.attr("href"),
                        snippet = snippetEl?.text().orEmpty()
                    )
                )
            }
            if (results.isEmpty()) {
                "未找到搜索结果（可能触发了频率限制，请稍后重试）"
            } else {
                buildString {
                    append("搜索「$query」的结果：\n")
                    results.forEachIndexed { i, r ->
                        append("${i + 1}. ${r.title}\n")
                        append("   ${r.url}\n")
                        if (r.snippet.isNotBlank()) append("   ${r.snippet.take(160)}\n")
                    }
                }
            }
        } catch (e: Exception) {
            "搜索失败：${e.javaClass.simpleName}: ${e.message}"
        }
    }
}
