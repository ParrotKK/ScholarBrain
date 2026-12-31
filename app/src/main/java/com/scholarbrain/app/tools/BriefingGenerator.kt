package com.scholarbrain.app.tools

import android.content.Context
import com.scholarbrain.app.agent.WebSearchService
import com.scholarbrain.app.core.model.AppMode
import com.scholarbrain.app.core.model.ChatMessageDto
import com.scholarbrain.app.core.model.LearningBriefing
import com.scholarbrain.app.core.model.LlmSettings
import com.scholarbrain.app.data.remote.OpenAiCompatibleClient
import com.scholarbrain.app.data.repository.BriefingRepository
import com.scholarbrain.app.data.repository.KnowledgeRepository
import com.scholarbrain.app.data.repository.StudyRepository
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import java.util.UUID

data class BriefingGenerationResult(
    val briefing: LearningBriefing,
    val notificationPosted: Boolean
)

class BriefingGenerator(
    private val context: Context,
    private val llmClient: OpenAiCompatibleClient,
    private val webSearchService: WebSearchService,
    private val knowledgeRepository: KnowledgeRepository,
    private val studyRepository: StudyRepository,
    private val briefingRepository: BriefingRepository
) {
    /**
     * Mode-aware Active Briefing:
     * - COURSE mode: Generates a "每日备考早报" (Upcoming DDL + Unmastered Flashcards + 1 Daily Quiz from local courseware — ZERO out-of-place arXiv!)
     * - RESEARCH mode: Generates an "arXiv 前沿论文日报" (Latest arXiv papers for user topics + Research deadlines/reading cards)
     */
    suspend fun generateAndNotify(settings: LlmSettings): Result<BriefingGenerationResult> = runCatching {
        val (unmasteredCards, pendingTodos) = studyRepository.getSnapshotForBriefing(settings.appMode)
        val todayStr = SimpleDateFormat("yyyy-MM-dd", Locale.getDefault()).format(Date())

        if (settings.appMode == AppMode.COURSE) {
            generateCourseBriefing(settings, todayStr, unmasteredCards.map { "[${it.topic}] ${it.question}" }, pendingTodos.map { "${it.title}（截止 ${it.dueDate}）" })
        } else {
            generateResearchBriefing(settings, todayStr, unmasteredCards.map { "[${it.topic}] ${it.question}" }, pendingTodos.map { "${it.title}（截止 ${it.dueDate}）" })
        }
    }

    private suspend fun generateCourseBriefing(
        settings: LlmSettings,
        todayStr: String,
        unmasteredQuestions: List<String>,
        pendingTodos: List<String>
    ): BriefingGenerationResult {
        val docTitles = knowledgeRepository.getAllDocumentTitles(AppMode.COURSE)
        val sampleChunks = knowledgeRepository.hybridSearch("核心 原理 定义 公式 重点", settings, topK = 2)
        val title = "每日备考早报 · $todayStr"

        val llmSummary = if (settings.isConfigured) {
            val prompt = buildString {
                appendLine("你是「糯米」课程复习助手。请根据以下学习状态，生成一份简洁有温度的中文 Markdown《每日备考早报》（260字内），包含「### 近期 DDL 提醒」「### 待复习闪卡」「### 今日一练（根据课件出 1 道自测题与简短解析）」：")
                appendLine("【待办 DDL】${pendingTodos.ifEmpty { listOf("暂无未完成 DDL") }.joinToString("；")}")
                appendLine("【待复习闪卡】${unmasteredQuestions.take(4).ifEmpty { listOf("暂无待复习卡片") }.joinToString("；")}")
                appendLine("【已入库课件】${docTitles.ifEmpty { listOf("暂未导入课件") }.joinToString("、")}")
                if (sampleChunks.isNotEmpty()) {
                    appendLine("【课件节选】${sampleChunks.first().chunk.content.take(260)}")
                }
            }
            llmClient.chatCompletion(
                settings = settings,
                messages = listOf(ChatMessageDto("user", prompt)),
                useFastModel = true,
                temperature = 0.35,
                maxTokens = 500
            ).getOrNull()
        } else {
            null
        }

        val markdown = llmSummary ?: buildString {
            appendLine("### 近期 DDL 提醒")
            if (pendingTodos.isEmpty()) {
                appendLine("- 暂无临近截止作业，今天可以安心推进复习节奏！")
            } else {
                pendingTodos.take(4).forEach { appendLine("- $it") }
            }
            appendLine()
            appendLine("### 今日待复习闪卡（${unmasteredQuestions.size} 张）")
            if (unmasteredQuestions.isEmpty()) {
                appendLine("- 暂未创建待复习闪卡，去和糯米聊聊课件难点自动生成吧。")
            } else {
                unmasteredQuestions.take(4).forEach { appendLine("- $it") }
            }
            appendLine()
            appendLine("### 课件知识库状态")
            if (docTitles.isEmpty()) {
                appendLine("> 提示：导入你的 PPT / PDF 课件后，早报会自动为你生成「今日一练」自测题。")
            } else {
                appendLine("- 已收录 **${docTitles.size}** 份课件，今天建议重点回顾 `${docTitles.first()}`。")
            }
        }

        val briefing = LearningBriefing(
            id = UUID.randomUUID().toString(),
            title = title,
            summaryMarkdown = markdown,
            topics = "课程复习 · 每日一练",
            paperCount = docTitles.size,
            createdAt = System.currentTimeMillis()
        )
        briefingRepository.saveBriefing(briefing)
        val notified = BriefingNotifier.postBriefingNotification(context, briefing)
        return BriefingGenerationResult(briefing, notified)
    }

    private suspend fun generateResearchBriefing(
        settings: LlmSettings,
        todayStr: String,
        unmasteredQuestions: List<String>,
        pendingTodos: List<String>
    ): BriefingGenerationResult {
        val topics = settings.briefingTopics.ifBlank { "World Models, Video Generation, Embodied AI" }
        val arxivPapers = webSearchService.searchArxiv(topics, maxResults = 3).getOrDefault(emptyList())
        val title = "arXiv 前沿日报 · $todayStr"

        val llmSummary = if (settings.isConfigured) {
            val prompt = buildString {
                appendLine("你是「糯米」科研文献管家。请用简洁清晰的中文 Markdown 撰写《arXiv 前沿日报》（300字内），包含「### arXiv 新论文速览」「### 组会与截稿提醒」：")
                appendLine("【研究方向】$topics")
                appendLine("【日程待办】${pendingTodos.ifEmpty { listOf("暂无截稿或组会待办") }.joinToString("；")}")
                appendLine("【论文精读卡待回顾】${unmasteredQuestions.take(3).joinToString("；")}")
                appendLine("【arXiv 最新论文（${arxivPapers.size}篇）】")
                arxivPapers.forEach {
                    appendLine("- ${it.title} | 摘要：${it.snippet.take(180)}")
                }
            }
            llmClient.chatCompletion(
                settings = settings,
                messages = listOf(ChatMessageDto("user", prompt)),
                useFastModel = true,
                temperature = 0.3,
                maxTokens = 550
            ).getOrNull()
        } else {
            null
        }

        val markdown = llmSummary ?: buildString {
            appendLine("### arXiv 最新论文（$topics）")
            if (arxivPapers.isEmpty()) {
                appendLine("> 提示：当前未能连上 arXiv，联网后再点生成即可抓取最新预印本。")
            } else {
                arxivPapers.forEach {
                    appendLine("- **${it.title}**")
                    appendLine("  > ${it.snippet.take(130)}...")
                }
            }
            appendLine()
            appendLine("### 组会与截稿提醒")
            if (pendingTodos.isEmpty()) {
                appendLine("- 暂无待办截稿或组会任务。")
            } else {
                pendingTodos.take(4).forEach { appendLine("- $it") }
            }
        }

        val briefing = LearningBriefing(
            id = UUID.randomUUID().toString(),
            title = title,
            summaryMarkdown = markdown,
            topics = topics,
            paperCount = arxivPapers.size,
            createdAt = System.currentTimeMillis()
        )
        briefingRepository.saveBriefing(briefing)
        val notified = BriefingNotifier.postBriefingNotification(context, briefing)
        return BriefingGenerationResult(briefing, notified)
    }
}
