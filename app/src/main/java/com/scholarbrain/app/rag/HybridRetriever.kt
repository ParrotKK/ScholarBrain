package com.scholarbrain.app.rag

import com.scholarbrain.app.core.model.DocumentChunk
import com.scholarbrain.app.core.model.RetrievedChunk
import kotlin.math.ln
import kotlin.math.sqrt

object HybridRetriever {

    private val STOP_WORDS = setOf(
        "the", "is", "are", "was", "were", "a", "an", "of", "in", "to", "for", "on", "with",
        "and", "or", "by", "at", "from", "as", "that", "this", "it", "be", "can", "how", "what",
        "explain", "introduce", "summary", "summarize", "about", "please",
        "的", "了", "是", "在", "和", "与", "吗", "呢", "啊", "吧", "请", "帮", "我", "你", "他", "她", "它",
        "什么", "怎么", "如何", "为何", "为什么", "哪些", "一下", "一些", "关于", "相关",
        "讲解", "解释", "介绍", "总结", "归纳", "概括", "梳理", "说明", "分析", "对比", "比较", "区别", "详细",
        "请问", "帮我", "告诉", "讲讲", "说说", "看看", "一下", "内容", "问题", "资料", "文档", "课件", "论文", "本地",
        "讲", "解", "说", "问", "看", "做", "给", "把", "被", "对", "这", "那", "个", "种", "中", "上", "下"
    )

    private val QUERY_FILLER_PHRASES = listOf(
        "请详细讲解", "详细讲解", "请帮我讲解", "帮我讲解", "请讲解", "讲解一下", "讲解",
        "请详细解释", "详细解释", "解释一下", "解释",
        "介绍一下", "请介绍", "介绍",
        "总结一下", "请总结", "帮我总结", "总结",
        "分析一下", "请分析", "分析",
        "结合本地课件", "结合本地论文", "结合本地资料", "根据本地课件", "根据本地论文",
        "请问一下", "请问", "帮我", "一下"
    )

    /**
     * Removes instructional filler phrases from a user query before tokenizing for retrieval
     * so generic verbs like "讲解" never falsely match unrelated documents.
     */
    fun stripQueryFillers(query: String): String {
        var cleaned = query
        for (phrase in QUERY_FILLER_PHRASES) {
            cleaned = cleaned.replace(phrase, " ")
        }
        val trimmed = cleaned.replace(Regex("\\s+"), " ").trim()
        return if (trimmed.isNotBlank()) trimmed else query.trim()
    }

    /**
     * Bilingual tokenizer:
     * - English/numbers: lowercased word tokens
     * - CJK characters: unigrams + bigrams so Chinese queries match robustly without external NLP libs
     */
    fun tokenize(text: String): List<String> {
        val tokens = mutableListOf<String>()
        val lower = text.lowercase()
        val latinBuffer = StringBuilder()
        val cjkRun = mutableListOf<Char>()

        fun flushLatin() {
            if (latinBuffer.isNotEmpty()) {
                val word = latinBuffer.toString()
                if (word.length >= 2 && word !in STOP_WORDS) {
                    tokens.add(word)
                }
                latinBuffer.clear()
            }
        }

        fun flushCjk() {
            if (cjkRun.isEmpty()) return
            for (i in cjkRun.indices) {
                val uni = cjkRun[i].toString()
                if (uni !in STOP_WORDS) {
                    tokens.add(uni)
                }
                if (i + 1 < cjkRun.size) {
                    val bi = "${cjkRun[i]}${cjkRun[i + 1]}"
                    if (bi !in STOP_WORDS) {
                        tokens.add(bi)
                    }
                }
            }
            cjkRun.clear()
        }

        for (ch in lower) {
            when {
                ch.isLetterOrDigit() && ch.code < 128 -> {
                    flushCjk()
                    latinBuffer.append(ch)
                }
                isCjk(ch) -> {
                    flushLatin()
                    cjkRun.add(ch)
                }
                else -> {
                    flushLatin()
                    flushCjk()
                }
            }
        }
        flushLatin()
        flushCjk()
        return tokens
    }

    private fun isCjk(ch: Char): Boolean {
        val code = ch.code
        return code in 0x4E00..0x9FFF || code in 0x3400..0x4DBF
    }

    fun cosineSimilarity(a: FloatArray, b: FloatArray): Double {
        if (a.isEmpty() || a.size != b.size) return 0.0
        var dot = 0.0
        var normA = 0.0
        var normB = 0.0
        for (i in a.indices) {
            val av = a[i].toDouble()
            val bv = b[i].toDouble()
            dot += av * bv
            normA += av * av
            normB += bv * bv
        }
        if (normA <= 1e-12 || normB <= 1e-12) return 0.0
        return (dot / (sqrt(normA) * sqrt(normB))).coerceIn(-1.0, 1.0)
    }

    /**
     * Hybrid Okapi BM25 + optional Vector Cosine similarity ranking.
     *
     * Uses absolute saturating BM25 scaling weighted by query term coverage (NOT min-max `/ maxBm25`),
     * so weak partial word collisions (e.g. "分子动力学" hitting only "动力学" in a robotics slide)
     * never receive an inflated 1.00 score.
     */
    fun rankChunks(
        query: String,
        chunks: List<DocumentChunk>,
        queryEmbedding: FloatArray? = null,
        topK: Int = 4
    ): List<RetrievedChunk> {
        if (chunks.isEmpty() || query.isBlank()) return emptyList()

        val cleanedQuery = stripQueryFillers(query)
        val queryTokens = tokenize(cleanedQuery).distinct().ifEmpty { tokenize(query).distinct() }
        if (queryTokens.isEmpty()) return emptyList()

        val docTokensList = chunks.map { tokenize("${it.docTitle} ${it.content}") }
        val docCount = chunks.size
        val avgDocLen = docTokensList.map { it.size }.average().coerceAtLeast(1.0)

        // Document frequency per query term
        val dfMap = mutableMapOf<String, Int>()
        for (term in queryTokens) {
            var count = 0
            for (docTokens in docTokensList) {
                if (term in docTokens) count++
            }
            dfMap[term] = count
        }

        val totalQueryWeight = queryTokens.sumOf { if (it.length >= 2) 2.2 else 0.45 }.coerceAtLeast(1.0)
        val specificQueryTokens = queryTokens.filter { it.length >= 2 }

        val k1 = 1.5
        val b = 0.75
        val rawBm25Scores = DoubleArray(docCount)
        val coverages = DoubleArray(docCount)
        val hasMultiCharMatch = BooleanArray(docCount)

        for (i in chunks.indices) {
            val docTokens = docTokensList[i]
            val docLen = docTokens.size.toDouble().coerceAtLeast(1.0)
            val tfMap = mutableMapOf<String, Int>()
            for (tok in docTokens) {
                tfMap[tok] = (tfMap[tok] ?: 0) + 1
            }

            var score = 0.0
            var matchedWeight = 0.0
            var matchedSpecificCount = 0
            for (term in queryTokens) {
                val tf = tfMap[term]?.toDouble() ?: 0.0
                if (tf <= 0.0) continue
                val isSpecific = term.length >= 2
                matchedWeight += if (isSpecific) 2.2 else 0.45
                if (isSpecific) matchedSpecificCount++

                val df = dfMap[term]?.toDouble() ?: 0.0
                val idf = ln(1.0 + (docCount - df + 0.5) / (df + 0.5))
                val weight = if (isSpecific) 1.5 else 0.55
                score += weight * idf * (tf * (k1 + 1.0)) / (tf + k1 * (1.0 - b + b * (docLen / avgDocLen)))
            }
            rawBm25Scores[i] = score
            coverages[i] = (matchedWeight / totalQueryWeight).coerceIn(0.0, 1.0)
            hasMultiCharMatch[i] = specificQueryTokens.isEmpty() || matchedSpecificCount > 0
        }

        val hasUsableVectors = queryEmbedding != null &&
            chunks.any { it.embedding != null && it.embedding.size == queryEmbedding.size }

        val scored = chunks.mapIndexed { idx, chunk ->
            val raw = rawBm25Scores[idx]
            val cov = coverages[idx]
            // Saturating absolute BM25 scaled by query coverage:
            // - Complete multi-term match with strong TF-IDF -> 0.65..0.95
            // - Single accidental partial-word match -> 0.12..0.28
            // - Unigram-only stray character hit -> heavily damped
            val specificityFactor = if (hasMultiCharMatch[idx]) 1.0 else 0.35
            val absBm25 = if (raw > 1e-9) (raw / (raw + 6.0)) else 0.0
            val normBm25 = (absBm25 * (0.20 + 0.80 * cov) * specificityFactor).coerceIn(0.0, 1.0)

            val vecSim = if (hasUsableVectors && chunk.embedding != null) {
                cosineSimilarity(queryEmbedding, chunk.embedding).coerceAtLeast(0.0)
            } else {
                0.0
            }
            val finalScore = if (hasUsableVectors && chunk.embedding != null) {
                0.45 * normBm25 + 0.55 * vecSim
            } else {
                normBm25
            }
            RetrievedChunk(
                chunk = chunk,
                score = finalScore,
                bm25Score = raw,
                vectorScore = vecSim
            )
        }

        return scored
            .filter { it.score >= 0.12 }
            .sortedByDescending { it.score }
            .take(topK)
    }
}
