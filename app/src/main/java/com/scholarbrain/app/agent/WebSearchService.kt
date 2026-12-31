package com.scholarbrain.app.agent

import android.util.Xml
import com.scholarbrain.app.core.model.AppMode
import com.scholarbrain.app.core.model.LlmSettings
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import kotlinx.serialization.SerialName
import kotlinx.serialization.Serializable
import kotlinx.serialization.encodeToString
import kotlinx.serialization.json.Json
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.RequestBody.Companion.toRequestBody
import org.xmlpull.v1.XmlPullParser
import java.io.StringReader
import java.net.URLEncoder
import java.util.concurrent.TimeUnit

data class WebSearchHit(
    val title: String,
    val url: String,
    val snippet: String,
    val sourceLabel: String // "Tavily", "维基百科", or "arXiv"
)

@Serializable
private data class TavilyRequest(
    @SerialName("api_key")
    val apiKey: String,
    val query: String,
    @SerialName("max_results")
    val maxResults: Int = 4,
    @SerialName("search_depth")
    val searchDepth: String = "basic"
)

@Serializable
private data class TavilyResponse(
    val results: List<TavilyItem> = emptyList()
)

@Serializable
private data class TavilyItem(
    val title: String = "",
    val url: String = "",
    val content: String = ""
)

@Serializable
private data class WikiQueryResponse(
    val query: WikiQueryBody? = null
)

@Serializable
private data class WikiQueryBody(
    val search: List<WikiSearchItem> = emptyList()
)

@Serializable
private data class WikiSearchItem(
    val title: String = "",
    val snippet: String = ""
)

class WebSearchService(
    private val httpClient: OkHttpClient = OkHttpClient.Builder()
        .connectTimeout(15, TimeUnit.SECONDS)
        .readTimeout(25, TimeUnit.SECONDS)
        .build()
) {
    private val json = Json { ignoreUnknownKeys = true; isLenient = true; encodeDefaults = true }
    private val jsonMediaType = "application/json; charset=utf-8".toMediaType()

    /**
     * Mode-aware web retrieval:
     * - If Tavily key is configured, uses Tavily first.
     * - COURSE mode fallback: Free zero-key Wikipedia (zh -> en) for clear conceptual explanations.
     * - RESEARCH mode fallback: Free zero-key arXiv Atom API for cutting-edge papers.
     */
    suspend fun search(
        query: String,
        settings: LlmSettings,
        maxResults: Int = 4
    ): Result<List<WebSearchHit>> = withContext(Dispatchers.IO) {
        if (settings.hasTavilyKey) {
            val tavily = searchTavily(query, settings.tavilyApiKey, maxResults)
            if (tavily.isSuccess && !tavily.getOrNull().isNullOrEmpty()) {
                return@withContext tavily
            }
        }
        return@withContext when (settings.appMode) {
            AppMode.COURSE -> {
                val wiki = searchWikipedia(query, maxResults)
                if (wiki.isSuccess && !wiki.getOrNull().isNullOrEmpty()) wiki
                else searchArxiv(query, maxResults)
            }
            AppMode.RESEARCH -> {
                val arxiv = searchArxiv(query, maxResults)
                if (arxiv.isSuccess && !arxiv.getOrNull().isNullOrEmpty()) arxiv
                else searchWikipedia(query, maxResults)
            }
        }
    }

    suspend fun searchWikipedia(
        query: String,
        maxResults: Int = 3
    ): Result<List<WebSearchHit>> = withContext(Dispatchers.IO) {
        runCatching {
            val zhHits = queryWikiHost("zh.wikipedia.org", query, maxResults)
            if (zhHits.isNotEmpty()) return@runCatching zhHits
            queryWikiHost("en.wikipedia.org", toArxivEnglishQuery(query), maxResults)
        }
    }

    private fun queryWikiHost(host: String, query: String, limit: Int): List<WebSearchHit> {
        val encoded = URLEncoder.encode(query.trim(), "UTF-8")
        val url = "https://$host/w/api.php?action=query&list=search&srsearch=$encoded&srlimit=$limit&utf8=1&format=json"
        val request = Request.Builder()
            .url(url)
            .header("User-Agent", "ScholarBrain-Android/1.0 (Academic Study Companion)")
            .get()
            .build()

        return runCatching {
            httpClient.newCall(request).execute().use { resp ->
                if (!resp.isSuccessful) return emptyList()
                val parsed = json.decodeFromString<WikiQueryResponse>(resp.body.string())
                parsed.query?.search.orEmpty().map { item ->
                    val cleanSnippet = item.snippet
                        .replace(Regex("<[^>]+>"), "")
                        .replace("&quot;", "\"")
                        .replace("&amp;", "&")
                        .trim()
                    val pageUrl = "https://$host/wiki/${URLEncoder.encode(item.title.replace(' ', '_'), "UTF-8")}"
                    WebSearchHit(
                        title = item.title,
                        url = pageUrl,
                        snippet = cleanSnippet,
                        sourceLabel = "维基百科"
                    )
                }
            }
        }.getOrDefault(emptyList())
    }

    suspend fun searchArxiv(
        rawQuery: String,
        maxResults: Int = 4
    ): Result<List<WebSearchHit>> = withContext(Dispatchers.IO) {
        runCatching {
            val cleanQuery = toArxivEnglishQuery(rawQuery)
            val encoded = URLEncoder.encode(cleanQuery, "UTF-8")
            val url = "https://export.arxiv.org/api/query?search_query=all:$encoded&start=0&max_results=$maxResults&sortBy=submittedDate&sortOrder=descending"
            val request = Request.Builder()
                .url(url)
                .header("User-Agent", "ScholarBrain-Android/1.0")
                .get()
                .build()

            httpClient.newCall(request).execute().use { resp ->
                if (!resp.isSuccessful) {
                    error("arXiv 查询失败: HTTP ${resp.code}")
                }
                parseArxivAtom(resp.body.string())
            }
        }
    }

    private fun searchTavily(
        query: String,
        apiKey: String,
        maxResults: Int
    ): Result<List<WebSearchHit>> = runCatching {
        val payload = json.encodeToString(
            TavilyRequest(apiKey = apiKey.trim(), query = query, maxResults = maxResults)
        )
        val request = Request.Builder()
            .url("https://api.tavily.com/search")
            .post(payload.toRequestBody(jsonMediaType))
            .build()

        httpClient.newCall(request).execute().use { resp ->
            if (!resp.isSuccessful) error("Tavily 搜索失败: HTTP ${resp.code}")
            val parsed = json.decodeFromString<TavilyResponse>(resp.body.string())
            parsed.results.map {
                WebSearchHit(
                    title = it.title.ifBlank { "网页结果" },
                    url = it.url,
                    snippet = it.content.trim().take(360),
                    sourceLabel = "Tavily"
                )
            }
        }
    }

    private fun parseArxivAtom(xml: String): List<WebSearchHit> {
        val hits = mutableListOf<WebSearchHit>()
        val parser = Xml.newPullParser()
        parser.setFeature(XmlPullParser.FEATURE_PROCESS_NAMESPACES, false)
        parser.setInput(StringReader(xml))

        var inEntry = false
        var currentTag = ""
        var title = ""
        var summary = ""
        var link = ""
        var published = ""

        var eventType = parser.eventType
        while (eventType != XmlPullParser.END_DOCUMENT) {
            when (eventType) {
                XmlPullParser.START_TAG -> {
                    currentTag = parser.name
                    if (currentTag == "entry") {
                        inEntry = true
                        title = ""
                        summary = ""
                        link = ""
                        published = ""
                    } else if (inEntry && currentTag == "link") {
                        val rel = parser.getAttributeValue(null, "rel")
                        val href = parser.getAttributeValue(null, "href")
                        if ((rel == "alternate" || link.isBlank()) && !href.isNullOrBlank()) {
                            link = href
                        }
                    }
                }
                XmlPullParser.TEXT -> {
                    if (inEntry) {
                        val text = parser.text.orEmpty()
                        when (currentTag) {
                            "title" -> title += text
                            "summary" -> summary += text
                            "id" -> if (link.isBlank()) link = text.trim()
                            "published" -> published += text
                        }
                    }
                }
                XmlPullParser.END_TAG -> {
                    if (parser.name == "entry" && inEntry) {
                        val cleanTitle = title.replace(Regex("\\s+"), " ").trim()
                        val datePrefix = published.trim().take(10)
                        val cleanSummary = summary.replace(Regex("\\s+"), " ").trim().take(340)
                        if (cleanTitle.isNotBlank()) {
                            hits.add(
                                WebSearchHit(
                                    title = if (datePrefix.isNotBlank()) "[$datePrefix] $cleanTitle" else cleanTitle,
                                    url = link.trim(),
                                    snippet = cleanSummary,
                                    sourceLabel = "arXiv"
                                )
                            )
                        }
                        inEntry = false
                    }
                    currentTag = ""
                }
            }
            eventType = parser.next()
        }
        return hits
    }

    companion object {
        private val CN_TO_EN_HINTS = listOf(
            "世界模型" to "World Models",
            "具身" to "Embodied AI",
            "视频生成" to "Video Generation",
            "扩散" to "Diffusion Policy",
            "机器人" to "Robotic Manipulation",
            "强化学习" to "Model-Based Reinforcement Learning",
            "视觉语言动作" to "Vision Language Action VLA",
            "自动驾驶" to "Autonomous Driving World Model",
            "自检" to "Self-RAG",
            "路由" to "Agentic RAG routing",
            "检索增强" to "Retrieval Augmented Generation",
            "智能体" to "LLM Agent",
            "大模型" to "Large Language Model",
            "注意力" to "Transformer attention",
            "位置编码" to "Rotary Position Embedding RoPE",
            "显存" to "FlashAttention KV Cache",
            "量化" to "LLM quantization",
            "微调" to "LoRA fine-tuning",
            "多模态" to "Multimodal LLM"
        )

        fun toArxivEnglishQuery(raw: String): String {
            val latinWords = Regex("[A-Za-z0-9\\-]{2,}").findAll(raw).map { it.value }.toList()
            if (latinWords.size >= 2) {
                return latinWords.take(6).joinToString(" ")
            }
            val mapped = CN_TO_EN_HINTS
                .filter { (cn, _) -> cn in raw }
                .map { it.second }
                .distinct()
            return when {
                mapped.isNotEmpty() -> (latinWords + mapped).distinct().take(5).joinToString(" ")
                latinWords.isNotEmpty() -> latinWords.joinToString(" ")
                else -> raw.trim()
            }
        }
    }
}
