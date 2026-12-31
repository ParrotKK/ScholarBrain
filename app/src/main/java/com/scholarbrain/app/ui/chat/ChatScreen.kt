package com.scholarbrain.app.ui.chat

import android.content.Intent
import android.graphics.BitmapFactory
import android.net.Uri
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.defaultMinSize
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.DeleteOutline
import androidx.compose.material.icons.rounded.ExpandLess
import androidx.compose.material.icons.rounded.ExpandMore
import androidx.compose.material.icons.rounded.History
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.scholarbrain.app.R
import com.scholarbrain.app.core.model.AgentTraceStep
import com.scholarbrain.app.core.model.AppMode
import com.scholarbrain.app.core.model.CitationItem
import com.scholarbrain.app.core.model.KnowledgeDocument
import com.scholarbrain.app.core.model.PendingToolAction
import com.scholarbrain.app.data.repository.ChatSessionSummary
import com.scholarbrain.app.tools.CalendarTool
import com.scholarbrain.app.ui.components.AiThinkingParticleBanner
import com.scholarbrain.app.ui.components.CircleIconButton
import com.scholarbrain.app.ui.components.DuoButton
import com.scholarbrain.app.ui.components.DuoCard
import com.scholarbrain.app.ui.components.DuoChip
import com.scholarbrain.app.ui.components.DuoPillInput
import com.scholarbrain.app.ui.components.DuoSecondaryButton
import com.scholarbrain.app.ui.components.DuoTextAction
import com.scholarbrain.app.ui.components.EditorialBentoTile
import com.scholarbrain.app.ui.components.LuminousAiHeroOrb
import com.scholarbrain.app.ui.components.MascotMood
import com.scholarbrain.app.ui.components.ModeSwitchPill
import com.scholarbrain.app.ui.components.PastelBadge
import com.scholarbrain.app.ui.components.RichMarkdownText
import com.scholarbrain.app.ui.components.ScholarMascot
import com.scholarbrain.app.ui.components.ScholarTopBar
import com.scholarbrain.app.ui.components.StudyPulseMiniChartCard
import com.scholarbrain.app.ui.theme.ScholarColors
import com.scholarbrain.app.ui.theme.ScholarRadius
import com.scholarbrain.app.ui.theme.ScholarType
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun ChatScreen(
    viewModel: ChatViewModel,
    onNavigateToSettings: () -> Unit,
    onNavigateToStudy: () -> Unit,
    modifier: Modifier = Modifier
) {
    val uiState by viewModel.uiState.collectAsStateWithLifecycle()
    val listState = rememberLazyListState()
    val context = LocalContext.current
    val isResearch = uiState.settings.appMode == AppMode.RESEARCH
    val inConversation = uiState.activeSessionId != null
    val imagePickerLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.GetContent()
    ) { uri ->
        if (uri != null) viewModel.attachImage(uri)
    }

    LaunchedEffect(uiState.messages.size, uiState.messages.lastOrNull()?.traces?.size) {
        if (uiState.messages.isNotEmpty()) {
            listState.animateScrollToItem(uiState.messages.lastIndex)
        }
    }

    Column(
        modifier = modifier
            .fillMaxSize()
            .background(ScholarColors.Background)
            .imePadding()
    ) {
        if (!inConversation) {
            ScholarTopBar(
                title = if (isResearch) "科研糯米" else "嗨，糯米",
                subtitle = if (uiState.settings.isConfigured) {
                    "${uiState.settings.appMode.displayName} · ${uiState.settings.providerPreset.displayName}"
                } else {
                    "${uiState.settings.appMode.displayName} · 轻点配置模型"
                },
                trailing = {
                    VectorCircleButton(
                        icon = Icons.Rounded.History,
                        contentDescription = "历史对话",
                        showDot = uiState.sessions.isNotEmpty(),
                        onClick = viewModel::openHistorySheet
                    )
                    ModeSwitchPill(
                        currentMode = uiState.settings.appMode,
                        onSelect = viewModel::setAppMode
                    )
                }
            )
        } else {
            ConversationTopBar(
                title = uiState.activeSessionTitle.ifBlank { if (isResearch) "科研对话" else "课程对话" },
                subtitle = "已自动保存至历史记录",
                currentMode = uiState.settings.appMode,
                hasHistory = uiState.sessions.size > 1,
                onBackHome = viewModel::returnToHome,
                onOpenHistory = viewModel::openHistorySheet,
                onSelectMode = viewModel::setAppMode
            )
        }

        uiState.toastBanner?.let { banner ->
            Surface(
                color = ScholarColors.MintTint,
                shape = RoundedCornerShape(16.dp),
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 18.dp, vertical = 4.dp)
            ) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 14.dp, vertical = 8.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(
                        text = banner,
                        style = ScholarType.CaptionBold,
                        color = ScholarColors.MintDeep,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                        modifier = Modifier.weight(1f)
                    )
                    DuoTextAction(
                        text = "去查看",
                        color = ScholarColors.MintDeep,
                        onClick = {
                            viewModel.dismissToast()
                            onNavigateToStudy()
                        }
                    )
                }
            }
        }

        if (!inConversation) {
            EditorialAiWelcome(
                appMode = uiState.settings.appMode,
                isConfigured = uiState.settings.isConfigured,
                localDocs = uiState.localDocs,
                onSelectPrompt = { prompt ->
                    if (uiState.settings.isConfigured) {
                        viewModel.sendMessage(prompt)
                    } else {
                        onNavigateToSettings()
                    }
                },
                onNavigateToSettings = onNavigateToSettings,
                modifier = Modifier
                    .weight(1f)
                    .fillMaxWidth()
            )
        } else {
            val itemsList = uiState.messages
            LazyColumn(
                state = listState,
                modifier = Modifier
                    .weight(1f)
                    .fillMaxWidth(),
                contentPadding = PaddingValues(horizontal = 18.dp, vertical = 12.dp),
                verticalArrangement = Arrangement.spacedBy(14.dp)
            ) {
                itemsIndexed(itemsList, key = { _, msg -> msg.id }) { _, msg ->
                    ChatMessageItem(
                        message = msg,
                        researchMode = isResearch,
                        onCitationClick = viewModel::openCitation,
                        onConfirmTool = { viewModel.confirmToolAction(msg.id) },
                        onDismissTool = { viewModel.dismissToolAction(msg.id) },
                        onWriteTodoToCalendar = { idx, action ->
                            viewModel.toCalendarTodo(idx, action)?.let { todo ->
                                CalendarTool.openInsertCalendarEvent(context, todo)
                            }
                        },
                        onNavigateToStudy = onNavigateToStudy
                    )
                }
            }
        }

        // Optional attached image thumbnail bar above composer
        uiState.pendingImagePath?.let { imgPath ->
            val previewBmp = remember(imgPath) {
                runCatching { BitmapFactory.decodeFile(imgPath)?.asImageBitmap() }.getOrNull()
            }
            Surface(
                color = ScholarColors.Surface,
                shape = RoundedCornerShape(18.dp),
                shadowElevation = 2.dp,
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 18.dp)
                    .padding(top = 4.dp)
            ) {
                Row(
                    modifier = Modifier.padding(horizontal = 10.dp, vertical = 8.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    if (previewBmp != null) {
                        Image(
                            bitmap = previewBmp,
                            contentDescription = "已选图片",
                            contentScale = ContentScale.Crop,
                            modifier = Modifier
                                .size(48.dp)
                                .clip(RoundedCornerShape(12.dp))
                        )
                    }
                    Column(modifier = Modifier.weight(1f)) {
                        Text("已附加图片", style = ScholarType.CaptionBold, color = ScholarColors.Ink)
                        Text(
                            text = if (uiState.settings.hasVisionModel) {
                                "输入 Prompt，将由 ${uiState.settings.visionModel} 多模态解析"
                            } else {
                                "输入问题（当前走本地 OCR，配置视觉模型可看懂图表）"
                            },
                            style = ScholarType.FinePrint,
                            color = ScholarColors.InkSecondary,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                    IconButton(onClick = viewModel::clearPendingImage, modifier = Modifier.size(30.dp)) {
                        Icon(
                            imageVector = Icons.Rounded.Close,
                            contentDescription = "移除图片",
                            tint = ScholarColors.InkMuted,
                            modifier = Modifier.size(17.dp)
                        )
                    }
                }
            }
        }

        // Borderless Floating Composer Dock (Image Picker + Pure White Pill + Velvet Ink Send Circle)
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .background(ScholarColors.Background)
                .padding(horizontal = 18.dp, vertical = 10.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            CircleIconButton(
                iconRes = R.drawable.ic_lucide_image,
                contentDescription = "附加图片提问",
                containerColor = if (uiState.pendingImagePath != null) ScholarColors.PeriwinkleTint else ScholarColors.Surface,
                iconTint = if (uiState.pendingImagePath != null) ScholarColors.PeriwinkleDeep else ScholarColors.Ink,
                size = 46.dp,
                onClick = { if (!uiState.isGenerating) imagePickerLauncher.launch("image/*") }
            )

            DuoPillInput(
                value = uiState.inputText,
                onValueChange = viewModel::updateInput,
                placeholder = when {
                    uiState.pendingImagePath != null -> "输入对这张图的提问或指令…"
                    isResearch -> "问论文方法、实验对比，或发图提问…"
                    else -> "问课件考点、概念公式，或发图提问…"
                },
                singleLine = false,
                maxLines = 4,
                modifier = Modifier.weight(1f)
            )

            val canSend = (uiState.inputText.isNotBlank() || uiState.pendingImagePath != null) && !uiState.isGenerating
            Box(
                modifier = Modifier
                    .size(46.dp)
                    .clip(CircleShape)
                    .background(if (canSend) ScholarColors.Obsidian else ScholarColors.SurfaceSoft)
                    .clickable(enabled = canSend) {
                        if (uiState.settings.isConfigured) {
                            viewModel.sendMessage()
                        } else {
                            onNavigateToSettings()
                        }
                    },
                contentAlignment = Alignment.Center
            ) {
                Icon(
                    painter = painterResource(R.drawable.ic_lucide_send),
                    contentDescription = "发送",
                    tint = if (canSend) ScholarColors.OnColor else ScholarColors.InkMuted,
                    modifier = Modifier.size(19.dp)
                )
            }
        }
    }

    // History Drawer Sheet (Multi-Session Conversation Manager)
    if (uiState.showHistorySheet) {
        ModalBottomSheet(
            onDismissRequest = viewModel::closeHistorySheet,
            containerColor = ScholarColors.Background,
            shape = RoundedCornerShape(topStart = ScholarRadius.Xl, topEnd = ScholarRadius.Xl)
        ) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 20.dp)
                    .padding(bottom = 28.dp),
                verticalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    Column {
                        Text(
                            text = if (isResearch) "科研对话历史" else "课程对话历史",
                            style = ScholarType.NavTitle,
                            color = ScholarColors.Ink
                        )
                        Text(
                            text = "共保存 ${uiState.sessions.size} 条会话，轻点即可续聊",
                            style = ScholarType.FinePrint,
                            color = ScholarColors.InkSecondary
                        )
                    }
                    if (inConversation) {
                        Surface(
                            color = ScholarColors.Obsidian,
                            shape = CircleShape,
                            modifier = Modifier
                                .clip(CircleShape)
                                .clickable {
                                    viewModel.closeHistorySheet()
                                    viewModel.returnToHome()
                                }
                        ) {
                            Text(
                                text = "返回主页",
                                style = ScholarType.FinePrint,
                                color = ScholarColors.OnColor,
                                modifier = Modifier.padding(horizontal = 13.dp, vertical = 7.dp)
                            )
                        }
                    }
                }

                if (uiState.sessions.isEmpty()) {
                    DuoCard(padding = PaddingValues(20.dp)) {
                        Text("暂无历史对话", style = ScholarType.CardTitle, color = ScholarColors.Ink)
                        Text(
                            text = "在主页提问后，每一轮对话和思考轨迹都会自动归档在这里。",
                            style = ScholarType.FinePrint,
                            color = ScholarColors.InkSecondary
                        )
                    }
                } else {
                    LazyColumn(
                        modifier = Modifier.height(340.dp),
                        verticalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        items(uiState.sessions, key = { it.id }) { session ->
                            SessionHistoryRow(
                                session = session,
                                isActive = session.id == uiState.activeSessionId,
                                onClick = { viewModel.openSession(session) },
                                onDelete = { viewModel.deleteSession(session.id) }
                            )
                        }
                    }
                }
            }
        }
    }

    // Citation Evidence Sheet
    uiState.selectedCitation?.let { cite ->
        ModalBottomSheet(
            onDismissRequest = viewModel::closeCitation,
            containerColor = ScholarColors.Surface,
            shape = RoundedCornerShape(topStart = ScholarRadius.Xl, topEnd = ScholarRadius.Xl)
        ) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 22.dp)
                    .padding(bottom = 28.dp),
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                PastelBadge(
                    text = if (cite.sourceType == "LOCAL") "本地资料 [${cite.index}]" else "联网溯源 [${cite.index}]",
                    bgColor = ScholarColors.PeriwinkleTint,
                    fgColor = ScholarColors.PeriwinkleDeep
                )
                Text(cite.title, style = ScholarType.CardTitle, color = ScholarColors.Ink)
                Text(cite.location, style = ScholarType.FinePrint, color = ScholarColors.PeriwinkleDeep)
                HorizontalDivider(thickness = 1.dp, color = ScholarColors.Border)
                RichMarkdownText(
                    markdown = cite.snippet,
                    modifier = Modifier.verticalScroll(rememberScrollState())
                )
                if (cite.sourceType == "WEB" && cite.location.startsWith("http")) {
                    DuoButton(
                        text = "打开原文链接",
                        onClick = {
                            runCatching {
                                context.startActivity(Intent(Intent.ACTION_VIEW, Uri.parse(cite.location)))
                            }
                        },
                        modifier = Modifier.fillMaxWidth()
                    )
                }
            }
        }
    }
}

@Composable
private fun ConversationTopBar(
    title: String,
    subtitle: String,
    currentMode: AppMode,
    hasHistory: Boolean,
    onBackHome: () -> Unit,
    onOpenHistory: () -> Unit,
    onSelectMode: (AppMode) -> Unit
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .background(ScholarColors.Background)
            .statusBarsPadding()
            .defaultMinSize(minHeight = 54.dp)
            .padding(horizontal = 18.dp, vertical = 8.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        VectorCircleButton(
            icon = Icons.AutoMirrored.Rounded.ArrowBack,
            contentDescription = "返回主页",
            onClick = onBackHome
        )
        Spacer(modifier = Modifier.width(10.dp))
        Column(modifier = Modifier.weight(1f)) {
            Text(
                text = title,
                style = ScholarType.CardTitle,
                color = ScholarColors.Ink,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
            Text(
                text = subtitle,
                style = ScholarType.FinePrint,
                color = ScholarColors.InkMuted,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
        }
        Spacer(modifier = Modifier.width(8.dp))
        VectorCircleButton(
            icon = Icons.Rounded.History,
            contentDescription = "历史对话",
            showDot = hasHistory,
            onClick = onOpenHistory
        )
        Spacer(modifier = Modifier.width(6.dp))
        ModeSwitchPill(
            currentMode = currentMode,
            onSelect = onSelectMode
        )
    }
}

@Composable
private fun VectorCircleButton(
    icon: ImageVector,
    contentDescription: String,
    onClick: () -> Unit,
    showDot: Boolean = false
) {
    Box(
        modifier = Modifier
            .size(38.dp)
            .shadow(
                elevation = 3.dp,
                shape = CircleShape,
                ambientColor = ScholarColors.Shadow,
                spotColor = ScholarColors.Shadow
            )
            .clip(CircleShape)
            .background(ScholarColors.Surface)
            .clickable(onClick = onClick),
        contentAlignment = Alignment.Center
    ) {
        Icon(
            imageVector = icon,
            contentDescription = contentDescription,
            tint = ScholarColors.Ink,
            modifier = Modifier.size(19.dp)
        )
        if (showDot) {
            Box(
                modifier = Modifier
                    .align(Alignment.TopEnd)
                    .padding(top = 7.dp, end = 7.dp)
                    .size(6.dp)
                    .clip(CircleShape)
                    .background(ScholarColors.PeriwinkleDeep)
            )
        }
    }
}

@Composable
private fun SessionHistoryRow(
    session: ChatSessionSummary,
    isActive: Boolean,
    onClick: () -> Unit,
    onDelete: () -> Unit
) {
    val timeText = SimpleDateFormat("MM-dd HH:mm", Locale.getDefault()).format(Date(session.updatedAt))
    DuoCard(
        backgroundColor = if (isActive) ScholarColors.PeriwinkleTint else ScholarColors.Surface,
        cornerRadius = 20.dp,
        padding = PaddingValues(14.dp),
        onClick = onClick
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            Column(
                modifier = Modifier.weight(1f),
                verticalArrangement = Arrangement.spacedBy(3.dp)
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    Text(
                        text = session.title,
                        style = ScholarType.CaptionBold,
                        color = ScholarColors.Ink,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                        modifier = Modifier.weight(1f, fill = false)
                    )
                    if (isActive) {
                        PastelBadge(
                            text = "当前",
                            bgColor = ScholarColors.Surface,
                            fgColor = ScholarColors.PeriwinkleDeep
                        )
                    }
                }
                if (session.preview.isNotBlank()) {
                    Text(
                        text = session.preview,
                        style = ScholarType.FinePrint,
                        color = ScholarColors.InkSecondary,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }
                Text(
                    text = "$timeText · ${session.messageCount} 条消息",
                    style = ScholarType.FinePrint,
                    color = ScholarColors.InkMuted
                )
            }
            IconButton(onClick = onDelete, modifier = Modifier.size(32.dp)) {
                Icon(
                    imageVector = Icons.Rounded.DeleteOutline,
                    contentDescription = "删除会话",
                    tint = ScholarColors.InkMuted,
                    modifier = Modifier.size(18.dp)
                )
            }
        }
    }
}

/**
 * Editorial AI Assistant Hero + High-Contrast Bento Welcome.
 * Dynamically adapts quick suggestions to whatever documents the user currently has in their library.
 */
@Composable
private fun EditorialAiWelcome(
    appMode: AppMode,
    isConfigured: Boolean,
    localDocs: List<KnowledgeDocument>,
    onSelectPrompt: (String) -> Unit,
    onNavigateToSettings: () -> Unit,
    modifier: Modifier = Modifier
) {
    val isResearch = appMode == AppMode.RESEARCH
    val localDocCount = localDocs.size
    val heroGradient = if (isResearch) {
        Brush.linearGradient(listOf(Color(0xFF93A6E8), Color(0xFFC8BFF0)))
    } else {
        Brush.linearGradient(listOf(ScholarColors.Periwinkle, ScholarColors.PeriwinkleLight))
    }

    // Dynamically pick representative docs currently in the user's library (prefer text-rich PDF/PPTX)
    val featuredDocs = remember(localDocs) {
        val primary = localDocs.filter { it.sourceType == "PDF" || it.sourceType == "PPTX" }
        val pool = primary.ifEmpty { localDocs }
        pool.take(3)
    }
    val doc0 = featuredDocs.getOrNull(0)
    val doc1 = featuredDocs.getOrNull(1)

    // Generic, library-adaptive prompts (zero hardcoded subject matter!)
    val flashPrompt = when {
        doc0 != null && isResearch ->
            "结合我本地论文库里的《${doc0.title}》等文献，提炼核心方法与创新点，整理 4 张论文精读卡"
        doc0 != null ->
            "结合我本地课件库里的《${doc0.title}》等资料，总结高频核心考点，做成 4 张复习闪卡"
        isResearch ->
            "帮我整理当前研究方向的核心概念与方法框架，生成 4 张精读卡片"
        else ->
            "帮我梳理一门专业课的复习方法与高频考点模板，生成 4 张复习闪卡"
    }
    val mainPrompt = when {
        doc0 != null && doc1 != null && isResearch ->
            "结合我本地论文库中的《${doc0.title}》和《${doc1.title}》，用 Markdown 表格对比它们的核心方法、假设与优缺点"
        doc0 != null && isResearch ->
            "结合我本地论文库里的《${doc0.title}》，拆解核心方法流程、关键模块与局限性"
        doc0 != null ->
            "结合我已导入的《${doc0.title}》，系统串讲最核心的原理、概念与易错考点"
        isResearch ->
            "请结合 arXiv 最新文献，帮我梳理当前领域的主流技术路线与代表方法"
        else ->
            "请用结构化笔记和生活类比，帮我系统讲清一个专业课核心概念"
    }
    val comparePrompt = when {
        doc0 != null && isResearch ->
            "结合我本地论文库中的《${doc0.title}》与 arXiv 最新前沿论文，对比核心技术演进与未来趋势"
        doc0 != null && doc1 != null ->
            "对比我本地课件中《${doc0.title}》与《${doc1.title}》的核心概念与易混淆点，并用表格汇总"
        else ->
            "帮我跨资料对比两个常见核心概念的异同与适用场景，用表格总结"
    }

    val quickPills: List<Pair<String, () -> Unit>> = buildList {
        if (doc0 != null) {
            add(
                "速览 ${shortDocLabel(doc0.title)}" to {
                    onSelectPrompt("请结合本地《${doc0.title}》，提炼核心框架与关键要点")
                }
            )
        } else {
            add(
                (if (isResearch) "联网搜前沿论文" else "联网查知识点") to {
                    onSelectPrompt(if (isResearch) "帮我联网检索近期值得关注的代表性论文并做要点速览" else "帮我用通俗易懂的例子讲解一个核心专业概念")
                }
            )
        }

        if (doc1 != null) {
            add(
                "精讲 ${shortDocLabel(doc1.title)}" to {
                    onSelectPrompt("请结合本地《${doc1.title}》，详细拆解核心原理与重点难点")
                }
            )
        } else {
            add(
                (if (isResearch) "提炼方法表格" else "整理复习闪卡") to {
                    onSelectPrompt(flashPrompt)
                }
            )
        }

        if (!isConfigured) {
            add("配置模型 Key" to onNavigateToSettings)
        } else if (isResearch) {
            add(
                "结合 arXiv 对比" to { onSelectPrompt(comparePrompt) }
            )
        } else {
            add(
                "出题考前自测" to {
                    val prompt = if (doc0 != null) {
                        "根据我本地课件《${doc0.title}》等内容，出 3 道典型自测题并附详细解析"
                    } else {
                        "请帮我设计一套高效的考前自测复习思路与示例练习题"
                    }
                    onSelectPrompt(prompt)
                }
            )
        }
    }

    Column(
        modifier = modifier
            .verticalScroll(rememberScrollState())
            .padding(horizontal = 18.dp, vertical = 4.dp),
        verticalArrangement = Arrangement.spacedBy(11.dp)
    ) {
        // 1. Periwinkle Gradient AI Hero Card
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .clip(RoundedCornerShape(26.dp))
                .background(heroGradient)
                .padding(horizontal = 16.dp, vertical = 14.dp)
        ) {
            Column(
                modifier = Modifier.fillMaxWidth(),
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.spacedBy(7.dp)
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    Surface(
                        color = Color.White.copy(alpha = 0.30f),
                        shape = CircleShape
                    ) {
                        Text(
                            text = if (isResearch) "Self-RAG · 本地论文库" else "Self-RAG · 本地课件库",
                            style = ScholarType.FinePrint,
                            color = ScholarColors.Obsidian,
                            modifier = Modifier.padding(horizontal = 11.dp, vertical = 5.dp)
                        )
                    }
                    CircleIconButton(
                        iconRes = R.drawable.ic_lucide_sliders_horizontal,
                        contentDescription = "模型设置",
                        onClick = onNavigateToSettings,
                        containerColor = Color.White.copy(alpha = 0.34f),
                        iconTint = ScholarColors.Obsidian,
                        size = 34.dp,
                        showBadgeDot = !isConfigured
                    )
                }

                LuminousAiHeroOrb(
                    mood = if (isConfigured) MascotMood.HAPPY else MascotMood.IDLE,
                    researchMode = isResearch,
                    size = 104.dp
                )

                Surface(
                    color = Color.White.copy(alpha = 0.28f),
                    shape = CircleShape
                ) {
                    Text(
                        text = if (!isConfigured) {
                            "点右上角配置 API，马上开启智能伴学"
                        } else if (isResearch) {
                            "嗨！今天想精读哪篇论文或方向？"
                        } else {
                            "嗨！今天想攻克哪门课程或难点？"
                        },
                        style = ScholarType.FinePrint,
                        color = ScholarColors.Obsidian,
                        modifier = Modifier.padding(horizontal = 13.dp, vertical = 5.dp)
                    )
                }

                // 3-Circle Action Bar (Flashcards / Core Grounded Q&A / Multi-Doc Comparison)
                Row(
                    modifier = Modifier.padding(top = 1.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(16.dp)
                ) {
                    CircleIconButton(
                        iconRes = R.drawable.ic_lucide_brain,
                        contentDescription = "闪卡精读",
                        onClick = { onSelectPrompt(flashPrompt) },
                        containerColor = ScholarColors.Surface,
                        iconTint = ScholarColors.Obsidian,
                        size = 42.dp
                    )
                    CircleIconButton(
                        iconRes = R.drawable.ic_lucide_sparkles,
                        contentDescription = "核心精讲",
                        onClick = { onSelectPrompt(mainPrompt) },
                        containerColor = ScholarColors.Obsidian,
                        iconTint = ScholarColors.OnColor,
                        size = 50.dp
                    )
                    CircleIconButton(
                        iconRes = R.drawable.ic_lucide_layers,
                        contentDescription = "跨文档对比",
                        onClick = { onSelectPrompt(comparePrompt) },
                        containerColor = ScholarColors.Surface,
                        iconTint = ScholarColors.Obsidian,
                        size = 42.dp
                    )
                }
            }
        }

        // 2. Dynamic Quick Prompt Pills derived from user's actual uploaded library
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .horizontalScroll(rememberScrollState()),
            horizontalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            quickPills.forEach { (label, action) ->
                DuoChip(
                    label = label,
                    selected = false,
                    onClick = action
                )
            }
        }

        // 3. Asymmetric High-Contrast 2-Column Editorial Bento (Generic capability tiles)
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            EditorialBentoTile(
                title = if (isResearch) "论文精读" else "考点闪卡",
                subtitle = if (isResearch) "提炼方法与创新点" else "从已传课件生成",
                iconRes = R.drawable.ic_lucide_brain,
                backgroundColor = ScholarColors.Lilac,
                contentColor = ScholarColors.Ink,
                badgeBgColor = Color.White.copy(alpha = 0.52f),
                arrowBgColor = Color.White.copy(alpha = 0.65f),
                topRightTag = if (isResearch) "精读" else "闪卡",
                onClick = { onSelectPrompt(flashPrompt) },
                modifier = Modifier.weight(1f)
            )
            EditorialBentoTile(
                title = if (isResearch) "多文对比" else "重点串讲",
                subtitle = if (isResearch) "跨文献结构化表格" else "溯源梳理核心原理",
                iconRes = R.drawable.ic_lucide_compass,
                backgroundColor = ScholarColors.ObsidianCard,
                contentColor = ScholarColors.OnColor,
                badgeBgColor = ScholarColors.ObsidianSoft,
                arrowBgColor = ScholarColors.ObsidianSoft,
                topRightTag = if (isResearch) "对比" else "精讲",
                onClick = { onSelectPrompt(mainPrompt) },
                modifier = Modifier.weight(1f)
            )
        }

        // 4. Live Knowledge Pulse Mini Bar Chart Card
        val pulseBars = rememberPulseBars(localDocCount, isResearch)
        StudyPulseMiniChartCard(
            title = if (isResearch) "论文库检索脉搏" else "课件库检索脉搏",
            badgeLabel = if (isConfigured) "已就绪" else "待配 API",
            summaryText = if (isResearch) {
                "本地 $localDocCount 篇文献 · 未命中自动联网"
            } else {
                "本地 $localDocCount 份资料 · 回答自动标页码"
            },
            barHeights = pulseBars
        )

        Spacer(modifier = Modifier.height(2.dp))
    }
}

/**
 * Turns any user-uploaded filename or title into a crisp 6-9 char chip label dynamically.
 */
private fun shortDocLabel(rawTitle: String): String {
    val noExt = rawTitle
        .replace(Regex("\\.(pdf|pptx|ppt|md|txt|png|jpg|jpeg|webp)$", RegexOption.IGNORE_CASE), "")
        .trim()
    val colonIdx = noExt.indexOfFirst { it == '：' || it == ':' }
    val candidate = if (colonIdx in 1 until noExt.lastIndex) {
        val left = noExt.substring(0, colonIdx).trim()
        val right = noExt.substring(colonIdx + 1).trim()
        if (left.contains("第") && left.contains("章") && right.isNotBlank()) {
            right
        } else if (left.length <= 14) {
            left
        } else {
            right.ifBlank { left }
        }
    } else {
        noExt
    }
    val cleaned = candidate
        .replace(Regex("[《》]"), "")
        .replace(Regex("[（(][^）)]*[）)]"), "")
        .trim()
        .ifBlank { noExt }
    return if (cleaned.length > 9) cleaned.take(8) + "…" else cleaned
}

private fun rememberPulseBars(docCount: Int, isResearch: Boolean): List<Float> {
    val boost = (docCount.coerceAtMost(8) * 0.03f)
    return if (isResearch) {
        listOf(0.36f, 0.24f, 0.48f, 0.66f, 0.52f, 0.88f, 0.72f, 0.58f, 0.82f, 0.64f, 0.46f, 0.60f).map { (it + boost).coerceAtMost(1f) }
    } else {
        listOf(0.42f, 0.24f, 0.52f, 0.64f, 0.46f, 0.90f, 0.74f, 0.56f, 0.78f, 0.62f, 0.44f, 0.58f).map { (it + boost).coerceAtMost(1f) }
    }
}

@Composable
private fun ChatMessageItem(
    message: ChatUiMessage,
    researchMode: Boolean,
    onCitationClick: (CitationItem) -> Unit,
    onConfirmTool: () -> Unit,
    onDismissTool: () -> Unit,
    onWriteTodoToCalendar: (Int, PendingToolAction) -> Unit,
    onNavigateToStudy: () -> Unit
) {
    if (message.isUser) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.End
        ) {
            Surface(
                color = ScholarColors.Obsidian,
                shape = RoundedCornerShape(22.dp, 22.dp, 6.dp, 22.dp),
                modifier = Modifier.widthIn(max = 290.dp)
            ) {
                Column(
                    modifier = Modifier.padding(horizontal = 14.dp, vertical = 11.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    message.imagePath?.let { path ->
                        val bmp = remember(path) {
                            runCatching { BitmapFactory.decodeFile(path)?.asImageBitmap() }.getOrNull()
                        }
                        if (bmp != null) {
                            Image(
                                bitmap = bmp,
                                contentDescription = "已发送的图片",
                                contentScale = ContentScale.Crop,
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .heightIn(min = 100.dp, max = 180.dp)
                                    .clip(RoundedCornerShape(14.dp))
                            )
                        }
                    }
                    Text(
                        text = message.content,
                        style = ScholarType.Body,
                        color = ScholarColors.OnColor
                    )
                }
            }
        }
    } else {
        Column(
            modifier = Modifier.fillMaxWidth(),
            verticalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            if (message.isStreaming) {
                val activeStep = message.traces.lastOrNull()
                AiThinkingParticleBanner(
                    stageTitle = activeStep?.title ?: "糯米正在思考",
                    stageDetail = activeStep?.detail ?: "正在路由并检索最相关的资料证据",
                    researchMode = researchMode
                )
            }

            // Live-expanded while Agent is thinking; automatically collapses cleanly once finished!
            if (message.traces.isNotEmpty()) {
                AgentTraceTimelineCard(
                    messageId = message.id,
                    steps = message.traces,
                    isStreaming = message.isStreaming
                )
            }

            if (message.content.isNotBlank() || !message.isStreaming) {
                DuoCard(
                    backgroundColor = if (message.isError) ScholarColors.CoralTint else ScholarColors.Surface,
                    cornerRadius = 24.dp,
                    padding = PaddingValues(18.dp)
                ) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        Box(
                            modifier = Modifier
                                .size(30.dp)
                                .clip(CircleShape)
                                .background(if (researchMode) ScholarColors.LilacTint else ScholarColors.PeriwinkleTint),
                            contentAlignment = Alignment.Center
                        ) {
                            ScholarMascot(
                                mood = if (message.isError) MascotMood.CURIOUS else MascotMood.IDLE,
                                size = 26.dp,
                                showParticles = false,
                                researchMode = researchMode
                            )
                        }
                        Text(
                            text = if (researchMode) "科研糯米" else "糯米",
                            style = ScholarType.CaptionBold,
                            color = if (message.isError) ScholarColors.CoralDeep else ScholarColors.Ink
                        )
                    }

                    RichMarkdownText(
                        markdown = message.content.ifBlank { "（未生成内容）" },
                        textColor = if (message.isError) ScholarColors.CoralDeep else ScholarColors.Ink
                    )

                    if (message.citations.isNotEmpty()) {
                        HorizontalDivider(thickness = 1.dp, color = ScholarColors.Border)
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .horizontalScroll(rememberScrollState()),
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            message.citations.forEach { cite ->
                                Surface(
                                    color = ScholarColors.PeriwinkleTint,
                                    shape = CircleShape,
                                    modifier = Modifier
                                        .clip(CircleShape)
                                        .clickable { onCitationClick(cite) }
                                ) {
                                    Text(
                                        text = if (cite.sourceType == "LOCAL") {
                                            "[${cite.index}] ${cite.location}"
                                        } else {
                                            "[${cite.index}] 联网文献"
                                        },
                                        style = ScholarType.FinePrint,
                                        color = ScholarColors.PeriwinkleDeep,
                                        maxLines = 1,
                                        softWrap = false,
                                        modifier = Modifier.padding(horizontal = 11.dp, vertical = 5.dp)
                                    )
                                }
                            }
                        }
                    }
                }
            }

            message.pendingAction?.takeIf { !it.dismissed }?.let { action ->
                ToolConfirmCard(
                    action = action,
                    onConfirm = onConfirmTool,
                    onDismiss = onDismissTool,
                    onWriteCalendar = { idx -> onWriteTodoToCalendar(idx, action) },
                    onNavigateToStudy = onNavigateToStudy
                )
            }
        }
    }
}

/**
 * Agentic RAG Reasoning Process Card:
 * Expanded live while streaming, then automatically collapses cleanly once finished (tap to re-expand anytime).
 */
@Composable
private fun AgentTraceTimelineCard(
    messageId: String,
    steps: List<AgentTraceStep>,
    isStreaming: Boolean
) {
    var expanded by rememberSaveable(messageId) { mutableStateOf(isStreaming) }
    LaunchedEffect(isStreaming) {
        expanded = isStreaming
    }
    val retryCount = steps.count { it.status == "RETRY" }

    Surface(
        color = ScholarColors.Surface,
        shape = RoundedCornerShape(20.dp),
        modifier = Modifier.fillMaxWidth()
    ) {
        Column(modifier = Modifier.padding(horizontal = 16.dp, vertical = 12.dp)) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .clickable { expanded = !expanded },
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                Box(
                    modifier = Modifier
                        .size(26.dp)
                        .clip(CircleShape)
                        .background(ScholarColors.PeriwinkleTint),
                    contentAlignment = Alignment.Center
                ) {
                    Icon(
                        painter = painterResource(R.drawable.ic_lucide_compass),
                        contentDescription = null,
                        tint = ScholarColors.PeriwinkleDeep,
                        modifier = Modifier.size(14.dp)
                    )
                }
                Text(
                    text = buildString {
                        append("思维过程 · ${steps.size} 步")
                        if (retryCount > 0) append(" · 自检改写 $retryCount 次")
                    },
                    style = ScholarType.CaptionBold,
                    color = ScholarColors.Ink,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.weight(1f)
                )
                Text(
                    text = if (expanded) "收起" else "展开",
                    style = ScholarType.FinePrint,
                    color = ScholarColors.InkMuted
                )
                Icon(
                    imageVector = if (expanded) Icons.Rounded.ExpandLess else Icons.Rounded.ExpandMore,
                    contentDescription = null,
                    tint = ScholarColors.InkSecondary,
                    modifier = Modifier.size(18.dp)
                )
            }

            AnimatedVisibility(visible = expanded) {
                Column(
                    modifier = Modifier.padding(top = 10.dp),
                    verticalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    HorizontalDivider(thickness = 0.75.dp, color = ScholarColors.Border)
                    steps.forEachIndexed { idx, step ->
                        val (bg, fg) = when (step.status) {
                            "PASSED", "DONE" -> ScholarColors.SageTint to ScholarColors.SageDeep
                            "RETRY" -> ScholarColors.ApricotTint to ScholarColors.ApricotDeep
                            "FALLBACK" -> ScholarColors.CoralTint to ScholarColors.CoralDeep
                            else -> ScholarColors.PeriwinkleTint to ScholarColors.PeriwinkleDeep
                        }
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(9.dp),
                            verticalAlignment = Alignment.Top
                        ) {
                            PastelBadge(
                                text = "${idx + 1} ${shortStageLabel(step.stage, step.status)}",
                                bgColor = bg,
                                fgColor = fg
                            )
                            Column(
                                modifier = Modifier.weight(1f),
                                verticalArrangement = Arrangement.spacedBy(2.dp)
                            ) {
                                Text(
                                    text = step.title,
                                    style = ScholarType.CaptionBold,
                                    color = ScholarColors.Ink
                                )
                                if (step.detail.isNotBlank()) {
                                    Text(
                                        text = step.detail,
                                        style = ScholarType.FinePrint,
                                        color = ScholarColors.InkSecondary,
                                        maxLines = 4,
                                        overflow = TextOverflow.Ellipsis
                                    )
                                }
                            }
                        }
                    }
                }
            }
        }
    }
}

private fun shortStageLabel(stage: String, status: String): String {
    if (status == "RETRY") return "改写"
    if (status == "FALLBACK") return "兜底"
    return when (stage) {
        "VISION" -> "识图"
        "ROUTER" -> "路由"
        "LOCAL_RETRIEVE" -> "检索"
        "GRADER" -> "自检"
        "WEB_SEARCH" -> "联网"
        "GENERATE" -> "生成"
        "TOOL" -> "工具"
        else -> stage
    }
}

@Composable
private fun ToolConfirmCard(
    action: PendingToolAction,
    onConfirm: () -> Unit,
    onDismiss: () -> Unit,
    onWriteCalendar: (Int) -> Unit,
    onNavigateToStudy: () -> Unit
) {
    val isFlashcards = action.type == "FLASHCARDS"
    DuoCard(
        backgroundColor = if (action.confirmed) ScholarColors.MintTint else ScholarColors.LilacTint,
        cornerRadius = 24.dp,
        padding = PaddingValues(16.dp)
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween
        ) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                Box(
                    modifier = Modifier
                        .size(32.dp)
                        .clip(CircleShape)
                        .background(ScholarColors.Surface),
                    contentAlignment = Alignment.Center
                ) {
                    Icon(
                        painter = painterResource(
                            if (isFlashcards) R.drawable.ic_lucide_layers else R.drawable.ic_lucide_calendar
                        ),
                        contentDescription = null,
                        tint = ScholarColors.Obsidian,
                        modifier = Modifier.size(16.dp)
                    )
                }
                Text(
                    text = if (isFlashcards) "生成复习闪卡" else "提取截止日程",
                    style = ScholarType.CardTitle,
                    color = ScholarColors.Ink
                )
            }
            PastelBadge(
                text = if (action.confirmed) "已保存" else "待确认",
                bgColor = ScholarColors.Surface,
                fgColor = if (action.confirmed) ScholarColors.MintDeep else ScholarColors.LilacDeep
            )
        }

        if (isFlashcards) {
            action.flashcards.take(3).forEachIndexed { idx, card ->
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(16.dp))
                        .background(ScholarColors.Surface)
                        .padding(12.dp),
                    verticalArrangement = Arrangement.spacedBy(2.dp)
                ) {
                    Text(
                        text = "${idx + 1}. ${card.question}",
                        style = ScholarType.CaptionBold,
                        color = ScholarColors.Ink,
                        maxLines = 2,
                        overflow = TextOverflow.Ellipsis
                    )
                    Text(
                        text = card.answer,
                        style = ScholarType.FinePrint,
                        color = ScholarColors.InkSecondary,
                        maxLines = 2,
                        overflow = TextOverflow.Ellipsis
                    )
                }
            }
        } else {
            action.todos.forEachIndexed { idx, todo ->
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(16.dp))
                        .background(ScholarColors.Surface)
                        .padding(horizontal = 14.dp, vertical = 10.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = todo.title,
                            style = ScholarType.CaptionBold,
                            color = ScholarColors.Ink,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                        Text(
                            text = todo.dueDate,
                            style = ScholarType.FinePrint,
                            color = ScholarColors.InkSecondary,
                            maxLines = 1
                        )
                    }
                    DuoTextAction(text = "写日历", color = ScholarColors.PeriwinkleDeep, onClick = { onWriteCalendar(idx) })
                }
            }
        }

        if (!action.confirmed) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                DuoSecondaryButton(
                    text = "忽略",
                    onClick = onDismiss,
                    modifier = Modifier.weight(1f)
                )
                DuoButton(
                    text = "确认保存",
                    onClick = onConfirm,
                    modifier = Modifier.weight(1f)
                )
            }
        } else {
            DuoButton(
                text = "前往学习页",
                onClick = onNavigateToStudy,
                modifier = Modifier.fillMaxWidth()
            )
        }
    }
}
