package com.scholarbrain.app.agent

import com.scholarbrain.app.core.model.ExtractedFlashcardDraft
import com.scholarbrain.app.core.model.ExtractedTodoDraft
import kotlinx.serialization.Serializable
import kotlinx.serialization.json.Json

@Serializable
data class RouteDecisionDto(
    val route: String = "LOCAL_ONLY", // LOCAL_ONLY, WEB_ONLY, HYBRID, DIRECT
    val reason: String = "优先检索本地课程资料",
    val localQuery: String = "",
    val webQuery: String = "",
    val suggestedTool: String = "NONE" // NONE, CREATE_FLASHCARDS, EXTRACT_TODO
)

@Serializable
data class GradeDecisionDto(
    val sufficient: Boolean = true,
    val relevanceScore: Int = 3,
    val reason: String = "检索片段与问题相关",
    val rewrittenQuery: String = ""
)

@Serializable
data class FlashcardsExtractionDto(
    val topic: String = "课程复习",
    val cards: List<ExtractedFlashcardDraft> = emptyList()
)

@Serializable
data class TodosExtractionDto(
    val todos: List<ExtractedTodoDraft> = emptyList()
)

object AgentJsonParser {
    private val json = Json {
        ignoreUnknownKeys = true
        isLenient = true
        coerceInputValues = true
    }

    /**
     * Strips markdown code fences and extracts the outermost JSON object block `{ ... }`.
     */
    fun extractJsonObject(raw: String): String {
        val withoutThink = raw.replace(
            Regex("<think>.*?</think>", setOf(RegexOption.DOT_MATCHES_ALL, RegexOption.IGNORE_CASE)),
            ""
        )
        val trimmed = withoutThink.trim()
            .removePrefix("```json")
            .removePrefix("```JSON")
            .removePrefix("```")
            .removeSuffix("```")
            .trim()

        val start = trimmed.indexOf('{')
        val end = trimmed.lastIndexOf('}')
        return if (start >= 0 && end > start) {
            trimmed.substring(start, end + 1)
        } else {
            trimmed
        }
    }

    fun parseRouteDecision(raw: String, fallbackQuery: String): RouteDecisionDto {
        val cleaned = extractJsonObject(raw)
        val parsed = runCatching { json.decodeFromString<RouteDecisionDto>(cleaned) }.getOrNull()
        val normalizedRoute = when (parsed?.route?.uppercase()) {
            "LOCAL_ONLY", "WEB_ONLY", "HYBRID", "DIRECT" -> parsed.route.uppercase()
            else -> "LOCAL_ONLY"
        }
        val normalizedTool = when (parsed?.suggestedTool?.uppercase()) {
            "CREATE_FLASHCARDS", "EXTRACT_TODO", "NONE" -> parsed.suggestedTool.uppercase()
            else -> inferToolIntent(fallbackQuery)
        }
        return RouteDecisionDto(
            route = normalizedRoute,
            reason = parsed?.reason?.takeIf { it.isNotBlank() } ?: "自动路由决策",
            localQuery = parsed?.localQuery?.takeIf { it.isNotBlank() } ?: fallbackQuery,
            webQuery = parsed?.webQuery?.takeIf { it.isNotBlank() } ?: fallbackQuery,
            suggestedTool = if (normalizedTool == "NONE") inferToolIntent(fallbackQuery) else normalizedTool
        )
    }

    fun parseGradeDecision(raw: String, fallbackQuery: String): GradeDecisionDto {
        val cleaned = extractJsonObject(raw)
        val parsed = runCatching { json.decodeFromString<GradeDecisionDto>(cleaned) }.getOrNull()
        return if (parsed != null) {
            val score = parsed.relevanceScore.coerceIn(1, 5)
            // Guardrail: relevance <= 2 can never be treated as sufficient
            val strictSufficient = parsed.sufficient && score >= 3
            parsed.copy(
                sufficient = strictSufficient,
                relevanceScore = score,
                rewrittenQuery = parsed.rewrittenQuery.trim()
            )
        } else {
            GradeDecisionDto(
                sufficient = false,
                relevanceScore = 2,
                reason = "自检输出格式异常，保守触发改写或降级",
                rewrittenQuery = fallbackQuery
            )
        }
    }

    fun parseFlashcards(raw: String): FlashcardsExtractionDto {
        val cleaned = extractJsonObject(raw)
        return runCatching { json.decodeFromString<FlashcardsExtractionDto>(cleaned) }
            .getOrDefault(FlashcardsExtractionDto())
    }

    fun parseTodos(raw: String): TodosExtractionDto {
        val cleaned = extractJsonObject(raw)
        return runCatching { json.decodeFromString<TodosExtractionDto>(cleaned) }
            .getOrDefault(TodosExtractionDto())
    }

    fun inferToolIntent(query: String): String {
        val q = query.lowercase()
        return when {
            listOf("闪卡", "复习卡", "背诵卡", "flashcard", "测验题", "复习题").any { it in q } -> "CREATE_FLASHCARDS"
            listOf("ddl", "截止", "待办", "日历", "日程", "提醒", "作业时间", "什么时候交").any { it in q } -> "EXTRACT_TODO"
            else -> "NONE"
        }
    }
}
