package com.scholarbrain.app

import com.scholarbrain.app.agent.AgentJsonParser
import com.scholarbrain.app.agent.WebSearchService
import com.scholarbrain.app.core.model.DocumentChunk
import com.scholarbrain.app.core.model.LlmSettings
import com.scholarbrain.app.rag.DocumentChunker
import com.scholarbrain.app.rag.DocumentParser
import com.scholarbrain.app.rag.HybridRetriever
import com.scholarbrain.app.rag.PptxParser
import com.scholarbrain.app.rag.SampleCourseData
import com.scholarbrain.app.tools.CalendarDateUtils
import com.scholarbrain.app.tools.CalendarTool
import com.scholarbrain.app.ui.components.MarkdownBlock
import com.scholarbrain.app.ui.components.MarkdownBlockParser
import kotlinx.coroutines.runBlocking
import java.io.ByteArrayInputStream
import java.io.ByteArrayOutputStream
import java.util.zip.ZipEntry
import java.util.zip.ZipOutputStream
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class AgenticRagCoreTest {

    @Test
    fun chunker_splitsSampleCourseDocumentsWithPageNumbers() {
        val sample = SampleCourseData.sampleDocs.first()
        val parsed = DocumentParser.parseRawMarkdown(sample.title, sample.sourceType, sample.content)
        val chunks = DocumentChunker.chunkPages(parsed.pages, maxChunkChars = 350, overlapChars = 60)

        assertTrue(parsed.pages.size >= 3)
        assertTrue(chunks.size >= 4)
        assertTrue(chunks.all { it.pageNumber >= 1 && it.content.isNotBlank() })
    }

    @Test
    fun hybridRetriever_ranksRelevantChineseAndEnglishChunksFirst() {
        val chunks = listOf(
            DocumentChunk(
                id = "c1",
                docId = "d1",
                docTitle = "Transformer 讲义",
                pageNumber = 1,
                chunkIndex = 0,
                content = "FlashAttention 利用硬件 IO 感知的分块计算避免 HBM 频繁读写，实现 2-4 倍加速。",
                embedding = floatArrayOf(0.1f, 0.9f, 0.0f)
            ),
            DocumentChunk(
                id = "c2",
                docId = "d2",
                docTitle = "Agentic RAG 讲义",
                pageNumber = 3,
                chunkIndex = 1,
                content = "Self-RAG 引入相关性评估器 Grader 对召回切片打分，不足时触发 Query Rewrite 改写重检。",
                embedding = floatArrayOf(0.95f, 0.05f, 0.0f)
            ),
            DocumentChunk(
                id = "c3",
                docId = "d3",
                docTitle = "课程大纲",
                pageNumber = 2,
                chunkIndex = 2,
                content = "实验三截止时间为 2026-12-18 23:59，逾期按每日扣分。",
                embedding = floatArrayOf(0.0f, 0.0f, 1.0f)
            )
        )

        // Pure BM25 bilingual retrieval
        val bm25Hits = HybridRetriever.rankChunks("Self-RAG 检索自检改写 Grader", chunks, null, topK = 2)
        assertTrue(bm25Hits.isNotEmpty())
        assertEquals("c2", bm25Hits.first().chunk.id)

        // Hybrid BM25 + Vector cosine fusion
        val hybridHits = HybridRetriever.rankChunks(
            query = "显存加速",
            chunks = chunks,
            queryEmbedding = floatArrayOf(0.1f, 0.95f, 0.0f),
            topK = 2
        )
        assertTrue(hybridHits.isNotEmpty())
        assertEquals("c1", hybridHits.first().chunk.id)
        assertTrue(hybridHits.first().vectorScore > 0.9)
    }

    @Test
    fun agentJsonParser_extractsFencedJsonAndInfersTools() {
        val fenced = """
            好的，这是路由结果：
            ```json
            {
              "route": "hybrid",
              "reason": "需结合本地课件与最新论文",
              "localQuery": "Self-RAG Grader",
              "webQuery": "Self-RAG 2026",
              "suggestedTool": "NONE"
            }
            ```
        """.trimIndent()

        val decision = AgentJsonParser.parseRouteDecision(fenced, "对比课件并帮我生成复习闪卡")
        assertEquals("HYBRID", decision.route)
        assertEquals("CREATE_FLASHCARDS", decision.suggestedTool)

        val gradeRaw = """{"sufficient": false, "relevanceScore": 2, "reason": "术语不匹配", "rewrittenQuery": "Self-RAG 幻觉 Grader"}"""
        val grade = AgentJsonParser.parseGradeDecision(gradeRaw, "原问题")
        assertFalse(grade.sufficient)
        assertEquals(2, grade.relevanceScore)
        assertEquals("Self-RAG 幻觉 Grader", grade.rewrittenQuery)
    }

    @Test
    fun arxivQueryHelper_mapsChineseTopicsToEnglishKeywords() {
        val q = WebSearchService.toArxivEnglishQuery("大语言模型注意力机制与显存优化")
        assertTrue(q.contains("Large Language Model") || q.contains("Transformer"))
    }

    @Test
    fun calendarTool_parsesExactTimestampAndAllDayDates() {
        val (start1, end1, allDay1) = CalendarTool.parseDeadlineWindow("2026-12-18 23:59")
        assertFalse(allDay1)
        assertEquals(60L * 60L * 1000L, end1 - start1)

        val (start2, end2, allDay2) = CalendarTool.parseDeadlineWindow("2026-12-25")
        assertTrue(allDay2)
        assertEquals(24L * 60L * 60L * 1000L, end2 - start2)
    }

    @Test
    fun pptxParser_extractsSlidesNotesAndImageTargets() = runBlocking {
        val baos = ByteArrayOutputStream()
        ZipOutputStream(baos).use { zos ->
            fun addEntry(name: String, content: String) {
                zos.putNextEntry(ZipEntry(name))
                zos.write(content.toByteArray(Charsets.UTF_8))
                zos.closeEntry()
            }
            addEntry(
                "ppt/slides/slide1.xml",
                """<p:sld><a:p><a:r><a:t>第1讲：Transformer 架构</a:t></a:r></a:p><a:p><a:r><a:t>核心公式 Attention(Q,K,V)</a:t></a:r></a:p></p:sld>"""
            )
            addEntry(
                "ppt/notesSlides/notesSlide1.xml",
                """<p:notes><a:p><a:r><a:t>考试重点：解释为什么除以 sqrt(d_k)</a:t></a:r></a:p></p:notes>"""
            )
            addEntry(
                "ppt/slides/_rels/slide1.xml.rels",
                """<Relationships><Relationship Id="rId2" Target="../media/image1.png"/></Relationships>"""
            )
            addEntry(
                "ppt/slides/slide2.xml",
                """<p:sld><a:p><a:r><a:t>第2页：FlashAttention 与 KV Cache</a:t></a:r></a:p></p:sld>"""
            )
        }

        val parsed = PptxParser.parsePptxStream(
            inputStream = ByteArrayInputStream(baos.toByteArray()),
            title = "Lecture3.pptx",
            settings = LlmSettings(),
            visionAnalyzer = null
        )

        assertEquals("PPTX", parsed.sourceType)
        assertEquals(2, parsed.pages.size)
        assertTrue(parsed.pages[0].text.contains("Transformer"))
        assertTrue(parsed.pages[0].text.contains("考试重点"))
        assertTrue(parsed.pages[1].text.contains("FlashAttention"))

        val targets = PptxParser.extractImageTargetsFromRels(
            """<Relationships><Relationship Id="rId2" Target="../media/image1.png"/></Relationships>"""
        )
        assertEquals(listOf("ppt/media/image1.png"), targets)
    }

    @Test
    fun markdownBlockParser_parsesHeadingsListsCodeQuotesAndTables() {
        val md = """
            ### 核心原理
            Self-RAG 通过 **Grader** 过滤噪声 [1]。
            - 支持 `BM25` + 向量检索
            1. 先路由判断
            > 注意：最多重试 2 次
            | 维度 | Naive RAG | Agentic RAG |
            | --- | --- | --- |
            | 纠错 | 无 | Self-RAG 自检 |
            ```kotlin
            val ok = true
            ```
        """.trimIndent()

        val blocks = MarkdownBlockParser.parse(md)
        assertTrue(blocks.any { it is MarkdownBlock.Heading && it.level == 3 })
        assertTrue(blocks.any { it is MarkdownBlock.BulletItem })
        assertTrue(blocks.any { it is MarkdownBlock.NumberedItem })
        assertTrue(blocks.any { it is MarkdownBlock.Blockquote })
        assertTrue(blocks.any { it is MarkdownBlock.TableBlock && it.headers.size == 3 && it.rows.size == 1 })
        assertTrue(blocks.any { it is MarkdownBlock.CodeBlock && it.language == "kotlin" })
    }

    @Test
    fun calendarDateUtils_parsesDatesTimesAndBuildsGrids() {
        assertEquals("2026-12-18", CalendarDateUtils.parseDueDateKey("2026-12-18 23:59"))
        assertEquals("2026-12-05", CalendarDateUtils.parseDueDateKey("2026/12/5"))
        assertEquals("23:59", CalendarDateUtils.extractTimeLabel("2026-12-18 23:59"))
        assertEquals("全天", CalendarDateUtils.extractTimeLabel("2026-12-18"))
        assertEquals("2026-12-20", CalendarDateUtils.shiftDays("2026-12-13", 7))
        assertEquals("2027-01-01", CalendarDateUtils.shiftMonths("2026-12-13", 1))
        assertEquals("12月13日 周日 · 今天", CalendarDateUtils.formatChineseDayHeader("2026-12-13", "2026-12-13"))

        val week = CalendarDateUtils.buildWeekCells("2026-12-13", "2026-12-13")
        assertEquals(7, week.size)
        assertEquals("2026-12-13", week.first().dateKey)
        assertEquals("2026-12-19", week.last().dateKey)
        assertTrue(week.first().isToday)

        val month = CalendarDateUtils.buildMonthCells("2026-12-13", "2026-12-13")
        assertTrue(month.size == 35 || month.size == 42)
        assertEquals(31, month.count { it.inCurrentMonth })
        assertTrue(month.any { it.dateKey == "2026-12-18" && it.inCurrentMonth })
    }

    @Test
    fun hybridRetriever_doesNotInflatePartialWordCollisionToOne() {
        val worldModelChunks = listOf(
            DocumentChunk("w1", "d1", "世界模型前沿进展组会汇报.pptx", 2, 0, "世界模型的核心是学习环境动力学模型，在隐空间预测下一帧状态与奖励。"),
            DocumentChunk("w2", "d1", "世界模型前沿进展组会汇报.pptx", 7, 1, "DreamerV3 通过 RSSM 隐状态动力学模型与 Actor-Critic 在梦境中优化策略。"),
            DocumentChunk("w3", "d2", "TD-MPC2 论文", 1, 2, "Decoder-free 隐式动力学世界模型在测试时使用 MPPI 轨迹规划。"),
            DocumentChunk("w4", "d3", "Genie 论文", 3, 3, "无监督隐动作模型 LAM 从无标注视频帧中学习离散动作空间。")
        )

        val falseHits = HybridRetriever.rankChunks("分子动力学讲解", worldModelChunks, topK = 4)
        // Must NOT inflate partial match "动力学" to 1.00 (previously caused false 4/5 Self-RAG pass!)
        assertTrue(falseHits.all { it.score < 0.45 })

        val trueHits = HybridRetriever.rankChunks("DreamerV3 RSSM 隐状态动力学模型", worldModelChunks, topK = 4)
        assertTrue(trueHits.isNotEmpty())
        assertEquals("w2", trueHits.first().chunk.id)
        assertTrue(trueHits.first().score > 0.55)
    }

    @Test
    fun agentJsonParser_stripsThinkTagsAndEnforcesLowScoreRejection() {
        val raw = """
            <think>先看看用户问的是分子动力学，但片段是世界模型，完全无关 {"debug": true}</think>
            ```json
            {"sufficient": true, "relevanceScore": 2, "reason": "仅字面撞车动力学", "rewrittenQuery": ""}
            ```
        """.trimIndent()
        val grade = AgentJsonParser.parseGradeDecision(raw, "分子动力学")
        assertFalse(grade.sufficient)
        assertEquals(2, grade.relevanceScore)
    }
}
