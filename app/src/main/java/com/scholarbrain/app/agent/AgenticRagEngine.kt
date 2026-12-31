package com.scholarbrain.app.agent

import com.scholarbrain.app.core.model.AgentTraceStep
import com.scholarbrain.app.core.model.AppMode
import com.scholarbrain.app.core.model.ChatMessageDto
import com.scholarbrain.app.core.model.CitationItem
import com.scholarbrain.app.core.model.LlmSettings
import com.scholarbrain.app.core.model.PendingToolAction
import com.scholarbrain.app.core.model.RetrievedChunk
import com.scholarbrain.app.data.remote.OpenAiCompatibleClient
import com.scholarbrain.app.data.repository.KnowledgeRepository
import com.scholarbrain.app.rag.HybridRetriever
import com.scholarbrain.app.rag.VisionImageAnalyzer
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.flow
import java.io.File
import java.util.UUID

sealed interface AgentProgressEvent {
    data class TraceUpdated(val steps: List<AgentTraceStep>) : AgentProgressEvent
    data class CitationsUpdated(val citations: List<CitationItem>) : AgentProgressEvent
    data class AnswerDelta(val delta: String) : AgentProgressEvent
    data class ToolActionProposed(val action: PendingToolAction) : AgentProgressEvent
    data class Completed(
        val finalAnswer: String,
        val traces: List<AgentTraceStep>,
        val citations: List<CitationItem>,
        val pendingAction: PendingToolAction?
    ) : AgentProgressEvent

    data class Failed(
        val errorMessage: String,
        val traces: List<AgentTraceStep>
    ) : AgentProgressEvent
}

class AgenticRagEngine(
    private val llmClient: OpenAiCompatibleClient,
    private val knowledgeRepository: KnowledgeRepository,
    private val webSearchService: WebSearchService,
    private val visionAnalyzer: VisionImageAnalyzer? = null
) {

    fun execute(
        userQuery: String,
        chatHistory: List<ChatMessageDto>,
        settings: LlmSettings,
        attachedImagePath: String? = null
    ): Flow<AgentProgressEvent> = flow {
        val traces = mutableListOf<AgentTraceStep>()
        val citations = mutableListOf<CitationItem>()

        suspend fun emitTraces() {
            emit(AgentProgressEvent.TraceUpdated(traces.toList()))
        }

        fun addStep(stage: String, title: String, detail: String, status: String): String {
            val id = UUID.randomUUID().toString()
            traces.add(AgentTraceStep(id = id, stage = stage, title = title, detail = detail, status = status))
            return id
        }

        fun updateStep(id: String, title: String? = null, detail: String? = null, status: String? = null) {
            val idx = traces.indexOfFirst { it.id == id }
            if (idx >= 0) {
                val old = traces[idx]
                traces[idx] = old.copy(
                    title = title ?: old.title,
                    detail = detail ?: old.detail,
                    status = status ?: old.status
                )
            }
        }

        try {
            val docTitles = knowledgeRepository.getAllDocumentTitles(settings.appMode)
            val docUnit = if (settings.appMode == AppMode.RESEARCH) "篇本地论文" else "份本地课件"

            // =========================================================================
            // STEP 0: OPTIONAL MULTIMODAL VISION ANALYSIS (Image + User Custom Prompt)
            // =========================================================================
            var visionAnalysisText = ""
            var visionEngineLabel = ""
            if (!attachedImagePath.isNullOrBlank() && visionAnalyzer != null) {
                val imgFile = File(attachedImagePath)
                if (imgFile.exists()) {
                    val visionId = addStep(
                        stage = "VISION",
                        title = "多模态识图解析中...",
                        detail = if (settings.hasVisionModel) {
                            "调用 ${settings.visionModel} 按你的指令理解图片内容"
                        } else {
                            "未配置视觉模型，自动降级为本地 CPU OCR 提取文字"
                        },
                        status = "RUNNING"
                    )
                    emitTraces()

                    val imgBytes = imgFile.readBytes()
                    val vRes = visionAnalyzer.extractFromImageBytes(
                        bytes = imgBytes,
                        settings = settings,
                        contextHint = if (settings.appMode == AppMode.RESEARCH) "科研论文图表/公式截图" else "课程课件/习题照片",
                        customPrompt = userQuery
                    )
                    if (vRes != null && vRes.text.isNotBlank()) {
                        visionAnalysisText = vRes.text
                        visionEngineLabel = vRes.engineLabel
                        updateStep(
                            id = visionId,
                            title = "识图完成（$visionEngineLabel）",
                            detail = visionAnalysisText.replace("\n", " ").take(140),
                            status = "PASSED"
                        )
                    } else {
                        updateStep(
                            id = visionId,
                            title = "图片未提取到文字或结构信息",
                            detail = "将直接根据你的文字提问继续回答",
                            status = "FALLBACK"
                        )
                    }
                    emitTraces()
                }
            }

            val routingInput = if (visionAnalysisText.isNotBlank()) {
                "$userQuery\n【用户附带图片解析摘要】：${visionAnalysisText.take(280)}"
            } else {
                userQuery
            }

            // =========================================================================
            // STEP 1: ROUTER NODE (Smart Routing)
            // =========================================================================
            val routerId = addStep(
                stage = "ROUTER",
                title = "智能路由判断中...",
                detail = "分析问题意图，结合 ${docTitles.size} $docUnit 决定检索路径",
                status = "RUNNING"
            )
            emitTraces()

            val routeDecision = runRouter(routingInput, docTitles, settings)
            val routeLabel = when (routeDecision.route) {
                "LOCAL_ONLY" -> if (settings.appMode == AppMode.COURSE) "仅查本地课件库" else "仅查本地论文库"
                "WEB_ONLY" -> if (settings.appMode == AppMode.COURSE) "联网查百科/通俗资料" else "检索 arXiv 前沿论文"
                "HYBRID" -> if (settings.appMode == AppMode.COURSE) "课件 + 联网补充联合" else "本地论文 + arXiv 联合"
                else -> "直接对话 / 整理"
            }
            updateStep(
                id = routerId,
                title = "路由决策：$routeLabel",
                detail = "理由：${routeDecision.reason}" +
                    if (routeDecision.suggestedTool != "NONE") "\n检测到工具需求：${routeDecision.suggestedTool}" else "",
                status = "PASSED"
            )
            emitTraces()

            // =========================================================================
            // STEP 2: LOCAL RETRIEVAL + SELF-RAG GRADER / QUERY REWRITE LOOP
            // =========================================================================
            var verifiedLocalHits: List<RetrievedChunk> = emptyList()
            var needWebFallback = false

            if (routeDecision.route == "LOCAL_ONLY" || routeDecision.route == "HYBRID") {
                if (docTitles.isEmpty()) {
                    addStep(
                        stage = "LOCAL_RETRIEVE",
                        title = "本地知识库为空",
                        detail = "未检测到已导入课件，自动降级为联网检索（可在「知识库」一键载入示例课件）",
                        status = "FALLBACK"
                    )
                    emitTraces()
                    needWebFallback = true
                } else {
                    var currentQuery = routeDecision.localQuery.ifBlank { userQuery }
                    val maxRetries = settings.maxSelfRagRetries.coerceIn(1, 3)

                    for (attempt in 0..maxRetries) {
                        val roundTag = if (attempt == 0) "首轮" else "第 ${attempt + 1} 轮改写重检"
                        val retId = addStep(
                            stage = "LOCAL_RETRIEVE",
                            title = "本地混合检索（$roundTag）",
                            detail = "检索词：「$currentQuery」",
                            status = "RUNNING"
                        )
                        emitTraces()

                        val hits = knowledgeRepository.hybridSearch(currentQuery, settings, topK = 4)
                        updateStep(
                            id = retId,
                            title = "本地检索命中 ${hits.size} 段切片（$roundTag）",
                            detail = if (hits.isEmpty()) {
                                "检索词「$currentQuery」未命中有效片段"
                            } else {
                                hits.joinToString("\n") {
                                    "• ${it.chunk.docTitle} (第${it.chunk.pageNumber}页, 得分 ${"%.2f".format(it.score)})"
                                }
                            },
                            status = if (hits.isNotEmpty()) "DONE" else "RETRY"
                        )
                        emitTraces()

                        // Grader Node
                        val graderId = addStep(
                            stage = "GRADER",
                            title = "Self-RAG 检索质量自检中...",
                            detail = "评估 ${hits.size} 段召回内容是否足以准确回答用户问题",
                            status = "RUNNING"
                        )
                        emitTraces()

                        val grade = runGrader(userQuery, currentQuery, hits, settings)
                        if (grade.sufficient && hits.isNotEmpty()) {
                            verifiedLocalHits = hits
                            updateStep(
                                id = graderId,
                                title = "自检通过（相关度 ${grade.relevanceScore}/5）",
                                detail = grade.reason,
                                status = "PASSED"
                            )
                            emitTraces()
                            break
                        } else if (grade.relevanceScore <= 1 && grade.rewrittenQuery.isBlank()) {
                            // Local corpus does not cover this domain at all: skip pointless retries & switch to web!
                            verifiedLocalHits = emptyList()
                            needWebFallback = true
                            updateStep(
                                id = graderId,
                                title = "自检未通过（1/5，主题不匹配）→ 切换联网检索",
                                detail = "${grade.reason}\n已过滤不相关本地片段，转由联网与通用知识作答",
                                status = "FALLBACK"
                            )
                            emitTraces()
                            break
                        } else if (attempt < maxRetries) {
                            val nextQuery = grade.rewrittenQuery.ifBlank { currentQuery }
                            updateStep(
                                id = graderId,
                                title = "自检未通过（${grade.relevanceScore}/5）→ 触发查询改写",
                                detail = "评估：${grade.reason}\n改写检索词：「$nextQuery」",
                                status = "RETRY"
                            )
                            emitTraces()
                            currentQuery = nextQuery
                        } else {
                            // Never poison answer/citations with rejected irrelevant chunks!
                            verifiedLocalHits = if (grade.relevanceScore >= 3) hits else emptyList()
                            needWebFallback = true
                            updateStep(
                                id = graderId,
                                title = "达到最大重试上限（$maxRetries 次）→ 自动降级",
                                detail = if (verifiedLocalHits.isEmpty()) {
                                    "本地资料未覆盖该主题（${grade.reason}），已过滤不相关片段并切换联网检索"
                                } else {
                                    "本地证据仍不足（${grade.reason}），将补充联网检索"
                                },
                                status = "FALLBACK"
                            )
                            emitTraces()
                        }
                    }
                }
            }

            // =========================================================================
            // STEP 3: WEB / ARXIV SEARCH NODE
            // =========================================================================
            var webHits: List<WebSearchHit> = emptyList()
            val shouldRunWeb = routeDecision.route == "WEB_ONLY" ||
                routeDecision.route == "HYBRID" ||
                needWebFallback

            if (shouldRunWeb) {
                val webQuery = routeDecision.webQuery.ifBlank { userQuery }
                val sourceHint = when {
                    settings.hasTavilyKey -> "Tavily 联网搜索"
                    settings.appMode == AppMode.COURSE -> "百科与拓展资料检索"
                    else -> "arXiv 学术论文库"
                }
                val webId = addStep(
                    stage = "WEB_SEARCH",
                    title = "正在执行 $sourceHint...",
                    detail = "搜索词：「$webQuery」",
                    status = "RUNNING"
                )
                emitTraces()

                val searchRes = webSearchService.search(webQuery, settings, maxResults = 3)
                searchRes.fold(
                    onSuccess = { results ->
                        webHits = results
                        updateStep(
                            id = webId,
                            title = "$sourceHint 命中 ${results.size} 条结果",
                            detail = if (results.isEmpty()) {
                                "未找到匹配的外部文献，将基于已有证据谨慎回答"
                            } else {
                                results.joinToString("\n") { "• [${it.sourceLabel}] ${it.title}" }
                            },
                            status = if (results.isNotEmpty()) "PASSED" else "FALLBACK"
                        )
                    },
                    onFailure = { err ->
                        updateStep(
                            id = webId,
                            title = "联网检索跳过（网络不可用或超时）",
                            detail = err.message ?: "请检查模拟器/手机联网状态",
                            status = "FALLBACK"
                        )
                    }
                )
                emitTraces()
            }

            // =========================================================================
            // STEP 4: ASSEMBLE CITATIONS & STREAM GROUNDED ANSWER
            // =========================================================================
            var citeIdx = 1
            for (hit in verifiedLocalHits) {
                citations.add(
                    CitationItem(
                        index = citeIdx++,
                        sourceType = "LOCAL",
                        title = hit.chunk.docTitle,
                        location = "第 ${hit.chunk.pageNumber} 页/节",
                        snippet = hit.chunk.content,
                        score = hit.score
                    )
                )
            }
            for (w in webHits) {
                citations.add(
                    CitationItem(
                        index = citeIdx++,
                        sourceType = "WEB",
                        title = w.title,
                        location = w.url.ifBlank { w.sourceLabel },
                        snippet = w.snippet
                    )
                )
            }
            if (citations.isNotEmpty()) {
                emit(AgentProgressEvent.CitationsUpdated(citations.toList()))
            }

            val genId = addStep(
                stage = "GENERATE",
                title = "综合 ${citations.size} 条证据生成溯源回答...",
                detail = "主模型：${settings.chatModel}",
                status = "RUNNING"
            )
            emitTraces()

            val evidenceContext = if (citations.isEmpty()) {
                "【无匹配的本地知识库片段】当前问题不在已上传的本地资料范围内（或未检索到外部网页）。请先用 `> 提示：当前本地知识库未收录该主题，以下结合通用学科知识为你讲解。` 诚实说明，然后直接给出专业、清晰、结构化的详细讲解，绝不要生搬硬套无关的本地文档或编造页码。"
            } else {
                citations.joinToString("\n\n") { c ->
                    "[${c.index}] (${if (c.sourceType == "LOCAL") "本地资料" else "联网文献"}) ${c.title} | ${c.location}\n内容：${c.snippet}"
                }
            }

            val personaLine = if (settings.appMode == AppMode.COURSE) {
                "你是「糯米」，一位陪伴大学生的课程学习与期末复习助手（课程模式）。请用通俗易懂、条理清晰的中文 Markdown 讲透知识点，善用生活类比、考点总结与步骤拆解。"
            } else {
                "你是「糯米」，一位严谨高效的科研文献助手（科研模式）。请用专业精炼的中文 Markdown 分析论文方法、核心创新点、实验对比与局限性，优先给出结构化对比表格。"
            }

            val visionSection = if (visionAnalysisText.isNotBlank()) {
                "\n\n【用户上传图片的视觉解析结果（$visionEngineLabel，已结合用户指令解析）】\n$visionAnalysisText"
            } else {
                ""
            }

            val systemPrompt = """
                $personaLine
                请严格使用清晰、优雅的 **Markdown** 格式回复，绝不输出杂乱无分段的大段文字：
                1. 用简短的 `### 小标题` 划分要点，核心概念用 **加粗**，术语或公式符号用 `行内代码`，条目用 `- ` 列表；涉及对比时优先使用 Markdown 表格。
                2. 优先依据下方【检索证据】及用户上传图片内容回答，并在引用本地/联网证据后用 [1]、[2] 标注出处编号。
                3. 若本地资料确实没有覆盖用户所问的细节，请用 `> 提示：...` 诚实说明，绝不编造虚假页码或数据。
                $visionSection

                【检索证据】
                $evidenceContext
            """.trimIndent()

            val messages = buildList {
                add(ChatMessageDto("system", systemPrompt))
                addAll(chatHistory.takeLast(6))
                add(ChatMessageDto("user", userQuery))
            }

            val answerBuilder = StringBuilder()
            llmClient.streamChatCompletion(
                settings = settings,
                messages = messages,
                useFastModel = false,
                temperature = 0.35
            ).collect { delta ->
                answerBuilder.append(delta)
                emit(AgentProgressEvent.AnswerDelta(delta))
            }

            val finalAnswer = answerBuilder.toString().ifBlank { "（未生成正文内容）" }
            updateStep(
                id = genId,
                title = "溯源回答生成完成",
                detail = "引用 ${citations.size} 处来源 · 输出 ${finalAnswer.length} 字",
                status = "DONE"
            )
            emitTraces()

            // =========================================================================
            // STEP 5: TOOL CALLING / HUMAN-IN-THE-LOOP EXTRACTION
            // =========================================================================
            var pendingAction: PendingToolAction? = null
            if (routeDecision.suggestedTool == "CREATE_FLASHCARDS" || routeDecision.suggestedTool == "EXTRACT_TODO") {
                val toolLabel = if (routeDecision.suggestedTool == "CREATE_FLASHCARDS") "复习闪卡生成工具" else "DDL 日程提取工具"
                val toolId = addStep(
                    stage = "TOOL",
                    title = "调用 $toolLabel...",
                    detail = "正在从检索证据与对话中抽取结构化行动数据（等待你确认落盘）",
                    status = "RUNNING"
                )
                emitTraces()

                pendingAction = extractToolAction(
                    toolType = routeDecision.suggestedTool,
                    userQuery = userQuery,
                    evidenceContext = evidenceContext,
                    answer = finalAnswer,
                    primaryDoc = verifiedLocalHits.firstOrNull()?.chunk?.docTitle ?: "Agent 对话整理",
                    settings = settings
                )

                if (pendingAction != null) {
                    updateStep(
                        id = toolId,
                        title = "$toolLabel 已就绪（待确认）",
                        detail = pendingAction.summary,
                        status = "PASSED"
                    )
                    emit(AgentProgressEvent.ToolActionProposed(pendingAction))
                } else {
                    updateStep(
                        id = toolId,
                        title = "$toolLabel 未抽取到有效条目",
                        detail = "请提供更明确的知识点或包含具体截止日期的课件内容",
                        status = "FALLBACK"
                    )
                }
                emitTraces()
            }

            emit(
                AgentProgressEvent.Completed(
                    finalAnswer = finalAnswer,
                    traces = traces.toList(),
                    citations = citations.toList(),
                    pendingAction = pendingAction
                )
            )
        } catch (e: Exception) {
            addStep(
                stage = "GENERATE",
                title = "执行中断",
                detail = e.message ?: "未知错误",
                status = "FALLBACK"
            )
            emitTraces()
            emit(AgentProgressEvent.Failed(e.message ?: "Agent 执行失败", traces.toList()))
        }
    }

    private suspend fun runRouter(
        userQuery: String,
        docTitles: List<String>,
        settings: LlmSettings
    ): RouteDecisionDto {
        val libLabel = if (settings.appMode == AppMode.RESEARCH) "本地论文库" else "本地课件库"
        val docsListText = if (docTitles.isEmpty()) "（当前无本地文档）" else docTitles.joinToString("；")
        val prompt = """
            你是 Agentic RAG 的智能路由器（Router）。请先仔细核对【$libLabel 文档列表】涵盖的学科与主题，再分析用户提问，返回严格 json 对象（不要附加任何多余文字）：
            {
              "route": "LOCAL_ONLY | WEB_ONLY | HYBRID | DIRECT",
              "reason": "不超过40字的中文路由理由",
              "localQuery": "优化后的本地检索词（保留核心专业术语）",
              "webQuery": "优化后的英文或双语联网/学术搜索词",
              "suggestedTool": "NONE | CREATE_FLASHCARDS | EXTRACT_TODO"
            }
            路由规则（务必严格遵守）：
            1. LOCAL_ONLY：仅当用户问题**明确属于**上方文档列表所涵盖的学科、章节、论文或作业内容（或明确要求基于本地资料整理闪卡/提取待办）时选择。
            2. WEB_ONLY：当用户问的是**上方本地文档列表中完全没有涉及的学科或主题**（例如本地库没有分子动力学/生物/法律等资料，用户却问了这些主题），或者问最新前沿论文/新闻时，**必须选 WEB_ONLY**，绝不要强行查不相关的本地库！
            3. HYBRID：当问题既涉及本地文档列表中的内容，又需要联网对比最新研究或补充解释时选择。
            4. DIRECT：纯打招呼/闲聊，或用户已附带图片且仅需围绕图片本身解答而无需查库时选择。
            工具规则：
            - 用户明确提到“复习卡片/闪卡/背诵卡/精读卡/测验题”：suggestedTool="CREATE_FLASHCARDS"
            - 用户明确提到“DDL/截止日期/加入待办/写入日历/提醒我交作业”：suggestedTool="EXTRACT_TODO"

            $libLabel 文档列表：$docsListText
            用户提问：$userQuery
        """.trimIndent()

        val raw = llmClient.chatCompletion(
            settings = settings,
            messages = listOf(ChatMessageDto("user", prompt)),
            useFastModel = true,
            temperature = 0.0,
            jsonMode = true,
            maxTokens = 280
        ).getOrElse { err ->
            val cleanedTokens = HybridRetriever.tokenize(HybridRetriever.stripQueryFillers(userQuery))
                .filter { it.length >= 2 }
            val titlesJoined = docTitles.joinToString(" ").lowercase()
            val explicitLocalHint = listOf("本地", "课件", "论文库", "我的文档", "笔记", "闪卡", "ddl", "截止")
                .any { it in userQuery.lowercase() }
            val hasTitleOverlap = cleanedTokens.any { it in titlesJoined }
            val fallbackRoute = when {
                docTitles.isEmpty() -> "WEB_ONLY"
                explicitLocalHint || hasTitleOverlap -> "LOCAL_ONLY"
                else -> "WEB_ONLY"
            }
            val shortErr = err.message?.take(36)?.ifBlank { "网络异常" } ?: "网络异常"
            return RouteDecisionDto(
                route = fallbackRoute,
                reason = if (fallbackRoute == "LOCAL_ONLY") {
                    "路由降级判定（匹配本地文档主题；$shortErr）"
                } else {
                    "本地文档标题未覆盖该主题，自动转联网检索（$shortErr）"
                },
                localQuery = userQuery,
                webQuery = WebSearchService.toArxivEnglishQuery(userQuery),
                suggestedTool = AgentJsonParser.inferToolIntent(userQuery)
            )
        }
        return AgentJsonParser.parseRouteDecision(raw, userQuery)
    }

    private suspend fun runGrader(
        originalQuery: String,
        currentQuery: String,
        hits: List<RetrievedChunk>,
        settings: LlmSettings
    ): GradeDecisionDto {
        if (hits.isEmpty()) {
            val rewritePrompt = """
                用户问题在本地知识库中未检索到有效片段。
                请判断这是否是同一学科下的口语化问法（可改写专业术语重试），还是本地库完全无关的主题，返回严格 json：
                {"sufficient": false, "relevanceScore": 1, "reason": "简短中文原因", "rewrittenQuery": "若值得改写重试则给关键词，否则留空字符串"}
                原问题：$originalQuery
                上次检索词：$currentQuery
            """.trimIndent()
            val raw = llmClient.chatCompletion(
                settings = settings,
                messages = listOf(ChatMessageDto("user", rewritePrompt)),
                useFastModel = true,
                temperature = 0.1,
                jsonMode = true,
                maxTokens = 180
            ).getOrDefault("")
            return AgentJsonParser.parseGradeDecision(raw, "").copy(sufficient = false)
        }

        val snippetsText = hits.mapIndexed { idx, h ->
            "[片段${idx + 1}] ${h.chunk.docTitle} (第${h.chunk.pageNumber}页, 匹配度 ${"%.2f".format(h.score)}): ${h.chunk.content.take(260)}"
        }.joinToString("\n")

        val prompt = """
            你是 Self-RAG 检索质量评估器（Grader）。请严格判断以下召回的本地文档片段是否真正讨论用户所问的核心对象，返回严格 json：
            {
              "sufficient": true或false,
              "relevanceScore": 1到5的整数,
              "reason": "不超过45字的中文评语",
              "rewrittenQuery": "若本地库可能有相关内容只是词没对上，给一组新专业关键词；若本地片段完全属于无关学科（无需再试），请留空字符串"
            }
            严格评分标准：
            - 1~2分（sufficient 必须为 false）：片段与用户提问主题无关，或仅仅因为“动力学/模型/网络/学习”等通用词字面撞车而误召回不同领域的内容。
            - 3~5分（sufficient 可为 true）：片段确实直接讨论用户所问的核心概念、公式、实验或章节内容，能够支撑准确回答。
            用户问题：$originalQuery
            本轮检索词：$currentQuery
            召回片段：
            $snippetsText
        """.trimIndent()

        val raw = llmClient.chatCompletion(
            settings = settings,
            messages = listOf(ChatMessageDto("user", prompt)),
            useFastModel = true,
            temperature = 0.0,
            jsonMode = true,
            maxTokens = 220
        ).getOrElse {
            val topScore = hits.first().score
            return GradeDecisionDto(
                sufficient = topScore >= 0.55,
                relevanceScore = when {
                    topScore >= 0.70 -> 4
                    topScore >= 0.55 -> 3
                    topScore >= 0.30 -> 2
                    else -> 1
                },
                reason = if (topScore >= 0.55) {
                    "自检接口降级：本地匹配度较高（${"%.2f".format(topScore)}）"
                } else {
                    "自检接口降级：本地匹配度偏低（${"%.2f".format(topScore)}），建议补充联网"
                },
                rewrittenQuery = if (topScore < 0.30) "" else originalQuery
            )
        }
        return AgentJsonParser.parseGradeDecision(raw, "")
    }

    private suspend fun extractToolAction(
        toolType: String,
        userQuery: String,
        evidenceContext: String,
        answer: String,
        primaryDoc: String,
        settings: LlmSettings
    ): PendingToolAction? {
        return if (toolType == "CREATE_FLASHCARDS") {
            val prompt = """
                请根据以下学习内容，整理 3 到 5 张高质量复习闪卡（Q&A 问答形式），返回严格 json 对象：
                {
                  "topic": "所属课程或章节主题",
                  "cards": [
                    {"question": "简明考题或概念提问", "answer": "准确精炼的答案（2-4句话）", "topic": "小主题"}
                  ]
                }
                用户请求：$userQuery
                参考答案：$answer
                证据片段：${evidenceContext.take(1200)}
            """.trimIndent()
            val raw = llmClient.chatCompletion(
                settings = settings,
                messages = listOf(ChatMessageDto("user", prompt)),
                useFastModel = true,
                temperature = 0.2,
                jsonMode = true,
                maxTokens = 700
            ).getOrNull() ?: return null

            val parsed = AgentJsonParser.parseFlashcards(raw)
            if (parsed.cards.isEmpty()) return null
            PendingToolAction(
                type = "FLASHCARDS",
                summary = "已生成 ${parsed.cards.size} 张「${parsed.topic}」复习闪卡，确认后存入闪卡库并支持导出 Markdown",
                sourceDoc = primaryDoc,
                flashcards = parsed.cards.map { card ->
                    card.copy(topic = card.topic.ifBlank { parsed.topic })
                }
            )
        } else {
            val prompt = """
                请从以下对话与资料证据中提取所有具体的作业、汇报或考试截止时间（DDL），返回严格 json 对象：
                {
                  "todos": [
                    {
                      "title": "任务标题",
                      "dueDate": "YYYY-MM-DD HH:mm 格式（若无具体时间用 YYYY-MM-DD）",
                      "course": "课程名称",
                      "notes": "关键要求备注"
                    }
                  ]
                }
                用户请求：$userQuery
                参考答案：$answer
                证据片段：${evidenceContext.take(1400)}
            """.trimIndent()
            val raw = llmClient.chatCompletion(
                settings = settings,
                messages = listOf(ChatMessageDto("user", prompt)),
                useFastModel = true,
                temperature = 0.0,
                jsonMode = true,
                maxTokens = 600
            ).getOrNull() ?: return null

            val parsed = AgentJsonParser.parseTodos(raw)
            if (parsed.todos.isEmpty()) return null
            PendingToolAction(
                type = "TODO_DDL",
                summary = "已提取 ${parsed.todos.size} 项课程 DDL 任务，确认后可写入待办并一键加入手机系统日历",
                sourceDoc = primaryDoc,
                todos = parsed.todos
            )
        }
    }
}
