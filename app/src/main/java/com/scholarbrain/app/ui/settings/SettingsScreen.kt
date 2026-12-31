package com.scholarbrain.app.ui.settings

import android.Manifest
import android.os.Build
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.DeleteOutline
import androidx.compose.material.icons.rounded.ExpandLess
import androidx.compose.material.icons.rounded.ExpandMore
import androidx.compose.material.icons.rounded.Visibility
import androidx.compose.material.icons.rounded.VisibilityOff
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.SwitchDefaults
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.text.input.VisualTransformation
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.scholarbrain.app.R
import com.scholarbrain.app.core.model.AppMode
import com.scholarbrain.app.core.model.ConnectionTestResult
import com.scholarbrain.app.core.model.LearningBriefing
import com.scholarbrain.app.core.model.LlmProviderPreset
import com.scholarbrain.app.tools.BriefingNotifier
import com.scholarbrain.app.ui.components.DuoButton
import com.scholarbrain.app.ui.components.DuoCard
import com.scholarbrain.app.ui.components.DuoChip
import com.scholarbrain.app.ui.components.DuoSecondaryButton
import com.scholarbrain.app.ui.components.DuoSegmentedControl
import com.scholarbrain.app.ui.components.MascotMood
import com.scholarbrain.app.ui.components.MascotSpeechCard
import com.scholarbrain.app.ui.components.ModeSwitchPill
import com.scholarbrain.app.ui.components.PastelBadge
import com.scholarbrain.app.ui.components.RichMarkdownText
import com.scholarbrain.app.ui.components.ScholarTopBar
import com.scholarbrain.app.ui.theme.ScholarColors
import com.scholarbrain.app.ui.theme.ScholarRadius
import com.scholarbrain.app.ui.theme.ScholarType
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun SettingsScreen(
    viewModel: SettingsViewModel,
    initialSection: Int = 0,
    modifier: Modifier = Modifier
) {
    val uiState by viewModel.uiState.collectAsStateWithLifecycle()
    val draft = uiState.draft
    val isResearch = draft.appMode == AppMode.RESEARCH
    val context = LocalContext.current

    var selectedSection by rememberSaveable { mutableIntStateOf(initialSection) }
    LaunchedEffect(initialSection) {
        selectedSection = initialSection
    }
    var advancedExpanded by rememberSaveable { mutableStateOf(false) }
    var showApiKey by rememberSaveable { mutableStateOf(false) }
    var showTavilyKey by rememberSaveable { mutableStateOf(false) }

    val notificationPermissionLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.RequestPermission()
    ) {
        viewModel.generateBriefingNow()
    }

    fun triggerBriefingWithPermission() {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU &&
            !BriefingNotifier.hasNotificationPermission(context)
        ) {
            notificationPermissionLauncher.launch(Manifest.permission.POST_NOTIFICATIONS)
        } else {
            viewModel.generateBriefingNow()
        }
    }

    Column(
        modifier = modifier
            .fillMaxSize()
            .background(ScholarColors.Background)
    ) {
        ScholarTopBar(
            title = "设置",
            subtitle = if (isResearch) "科研模式 · 论文与模型" else "课程模式 · 早报与模型",
            trailing = {
                ModeSwitchPill(
                    currentMode = draft.appMode,
                    onSelect = viewModel::setAppMode
                )
            }
        )

        Column(
            modifier = Modifier
                .fillMaxSize()
                .verticalScroll(rememberScrollState())
                .padding(horizontal = 18.dp, vertical = 8.dp),
            verticalArrangement = Arrangement.spacedBy(14.dp)
        ) {
            DuoSegmentedControl(
                options = listOf("每日早报", "模型配置"),
                selectedIndex = selectedSection,
                onSelect = { selectedSection = it }
            )

            if (selectedSection == 0) {
                MascotSpeechCard(
                    mood = if (uiState.isGeneratingBriefing) MascotMood.THINKING else MascotMood.HAPPY,
                    headline = when {
                        uiState.isGeneratingBriefing -> "糯米正在整理早报…"
                        isResearch -> "arXiv 前沿日报"
                        else -> "每日备考早报"
                    },
                    subtitle = if (isResearch) {
                        "追踪 arXiv 新论文与组会截稿提醒"
                    } else {
                        "汇总作业 DDL、复习闪卡与每日一练"
                    },
                    accentColor = if (isResearch) ScholarColors.LilacSoft else ScholarColors.PeriwinkleSoft,
                    researchMode = isResearch
                )

                DuoCard(cornerRadius = 26.dp, padding = PaddingValues(18.dp)) {
                    if (isResearch) {
                        SoftEditorialField(
                            value = draft.briefingTopics,
                            onValueChange = viewModel::updateBriefingTopics,
                            label = "arXiv 研究方向关键词",
                            placeholder = "World Models, Video Generation, Embodied AI"
                        )
                    }

                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.SpaceBetween
                    ) {
                        Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
                            Text("每日定时推送", style = ScholarType.CaptionBold, color = ScholarColors.Ink)
                            Text(
                                text = "后台定时汇总并发送系统通知",
                                style = ScholarType.FinePrint,
                                color = ScholarColors.InkMuted
                            )
                        }
                        Switch(
                            checked = draft.dailyBriefingEnabled,
                            onCheckedChange = viewModel::toggleDailyBriefing,
                            colors = SwitchDefaults.colors(
                                checkedThumbColor = ScholarColors.OnColor,
                                checkedTrackColor = ScholarColors.Obsidian,
                                uncheckedThumbColor = ScholarColors.Surface,
                                uncheckedTrackColor = ScholarColors.SurfaceSoft,
                                uncheckedBorderColor = Color.Transparent
                            )
                        )
                    }

                    DuoButton(
                        text = if (uiState.isGeneratingBriefing) "生成中…" else if (isResearch) "生成论文日报" else "生成备考早报",
                        iconRes = R.drawable.ic_lucide_bell,
                        loading = uiState.isGeneratingBriefing,
                        onClick = { triggerBriefingWithPermission() },
                        modifier = Modifier.fillMaxWidth()
                    )

                    uiState.briefingBanner?.let { info ->
                        Text(
                            text = info,
                            style = ScholarType.FinePrint,
                            color = ScholarColors.MintDeep
                        )
                    }
                }

                if (uiState.briefings.isNotEmpty()) {
                    Text(
                        text = "历史早报",
                        style = ScholarType.FinePrint,
                        color = ScholarColors.InkMuted,
                        modifier = Modifier.padding(horizontal = 4.dp)
                    )
                    uiState.briefings.forEach { briefing ->
                        BriefingRowCard(
                            briefing = briefing,
                            onClick = { viewModel.openBriefing(briefing) },
                            onDelete = { viewModel.deleteBriefing(briefing.id) }
                        )
                    }
                }
            } else {
                // Symmetric 3-provider pills: DeepSeek / 阿里云百炼 / 硅基流动
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    LlmProviderPreset.entries.forEach { preset ->
                        DuoChip(
                            label = preset.displayName,
                            selected = draft.providerPreset == preset,
                            onClick = { viewModel.selectPreset(preset) },
                            modifier = Modifier.weight(1f)
                        )
                    }
                }

                // Pure white borderless primary API card with soft borderless fields
                DuoCard(cornerRadius = 26.dp, padding = PaddingValues(18.dp)) {
                    Text("基础模型", style = ScholarType.CardTitle, color = ScholarColors.Ink)

                    SoftEditorialField(
                        value = draft.baseUrl,
                        onValueChange = viewModel::updateBaseUrl,
                        label = "Base URL"
                    )

                    SoftEditorialField(
                        value = draft.apiKey,
                        onValueChange = viewModel::updateApiKey,
                        label = "API Key",
                        placeholder = "sk-...",
                        visualTransformation = if (showApiKey) VisualTransformation.None else PasswordVisualTransformation(),
                        trailingIcon = {
                            IconButton(onClick = { showApiKey = !showApiKey }) {
                                Icon(
                                    imageVector = if (showApiKey) Icons.Rounded.VisibilityOff else Icons.Rounded.Visibility,
                                    contentDescription = null,
                                    tint = ScholarColors.InkMuted,
                                    modifier = Modifier.size(18.dp)
                                )
                            }
                        }
                    )

                    SoftEditorialField(
                        value = draft.chatModel,
                        onValueChange = viewModel::updateChatModel,
                        label = "主模型"
                    )

                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        DuoSecondaryButton(
                            text = "保存",
                            enabled = !uiState.isSaving && !uiState.isTestingConnection,
                            onClick = viewModel::saveSettings,
                            modifier = Modifier.weight(1f)
                        )
                        DuoButton(
                            text = if (uiState.isTestingConnection) "测速中…" else "测试连接",
                            iconRes = R.drawable.ic_lucide_refresh_cw,
                            loading = uiState.isTestingConnection,
                            onClick = viewModel::testConnection,
                            modifier = Modifier.weight(1f)
                        )
                    }

                    uiState.savedBannerMessage?.let { msg ->
                        Text(text = msg, style = ScholarType.FinePrint, color = ScholarColors.MintDeep)
                    }

                    uiState.testResult?.let { result ->
                        ConnectionResultStrip(result = result)
                    }
                }

                // Default-collapsed borderless Advanced Settings card
                DuoCard(cornerRadius = 24.dp, padding = PaddingValues(18.dp)) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clickable { advancedExpanded = !advancedExpanded },
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.SpaceBetween
                    ) {
                        Column(
                            modifier = Modifier.weight(1f),
                            verticalArrangement = Arrangement.spacedBy(2.dp)
                        ) {
                            Text("高级设置", style = ScholarType.CaptionBold, color = ScholarColors.Ink)
                            Text(
                                text = buildString {
                                    append(if (draft.visionModel.isNotBlank()) "云端识图" else "本地 OCR")
                                    append(" · ")
                                    append(if (draft.embeddingModel.isNotBlank()) "向量+BM25" else "本地 BM25")
                                    append(" · 自检${draft.maxSelfRagRetries}次")
                                },
                                style = ScholarType.FinePrint,
                                color = ScholarColors.InkMuted,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                        }
                        Icon(
                            imageVector = if (advancedExpanded) Icons.Rounded.ExpandLess else Icons.Rounded.ExpandMore,
                            contentDescription = if (advancedExpanded) "收起" else "展开",
                            tint = ScholarColors.InkSecondary
                        )
                    }

                    AnimatedVisibility(visible = advancedExpanded) {
                        Column(
                            modifier = Modifier.padding(top = 12.dp),
                            verticalArrangement = Arrangement.spacedBy(12.dp)
                        ) {
                            HorizontalDivider(thickness = 1.dp, color = ScholarColors.Border)

                            SoftEditorialField(
                                value = draft.visionModel,
                                onValueChange = viewModel::updateVisionModel,
                                label = "识图模型 (Vision API)",
                                placeholder = "留空自动使用本地 CPU OCR"
                            )

                            SoftEditorialField(
                                value = draft.fastModel,
                                onValueChange = viewModel::updateFastModel,
                                label = "路由 / 自检轻量模型",
                                placeholder = "留空复用主模型"
                            )

                            SoftEditorialField(
                                value = draft.embeddingModel,
                                onValueChange = viewModel::updateEmbeddingModel,
                                label = "Embedding 模型",
                                placeholder = "留空使用本地 BM25"
                            )

                            SoftEditorialField(
                                value = draft.tavilyApiKey,
                                onValueChange = viewModel::updateTavilyApiKey,
                                label = "Tavily 搜索 Key",
                                placeholder = "留空走免费百科 / arXiv",
                                visualTransformation = if (showTavilyKey) VisualTransformation.None else PasswordVisualTransformation(),
                                trailingIcon = {
                                    IconButton(onClick = { showTavilyKey = !showTavilyKey }) {
                                        Icon(
                                            imageVector = if (showTavilyKey) Icons.Rounded.VisibilityOff else Icons.Rounded.Visibility,
                                            contentDescription = null,
                                            tint = ScholarColors.InkMuted,
                                            modifier = Modifier.size(18.dp)
                                        )
                                    }
                                }
                            )

                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.SpaceBetween
                            ) {
                                Text("自检最大重试", style = ScholarType.CaptionBold, color = ScholarColors.Ink)
                                Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                                    listOf(1, 2, 3).forEach { count ->
                                        DuoChip(
                                            label = "${count}次",
                                            selected = draft.maxSelfRagRetries == count,
                                            unselectedBg = ScholarColors.InputWell,
                                            onClick = { viewModel.updateMaxRetries(count) }
                                        )
                                    }
                                }
                            }
                        }
                    }
                }
            }

            Spacer(modifier = Modifier.height(16.dp))
        }
    }

    // Briefing Reader Sheet
    uiState.selectedBriefing?.let { b ->
        ModalBottomSheet(
            onDismissRequest = viewModel::closeBriefing,
            containerColor = ScholarColors.Surface,
            shape = RoundedCornerShape(topStart = ScholarRadius.Xl, topEnd = ScholarRadius.Xl)
        ) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .verticalScroll(rememberScrollState())
                    .padding(horizontal = 22.dp)
                    .padding(bottom = 28.dp),
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                PastelBadge(
                    text = b.topics,
                    bgColor = ScholarColors.PeriwinkleTint,
                    fgColor = ScholarColors.PeriwinkleDeep
                )
                Text(b.title, style = ScholarType.NavTitle, color = ScholarColors.Ink)
                HorizontalDivider(thickness = 1.dp, color = ScholarColors.Border)
                RichMarkdownText(markdown = b.summaryMarkdown)
            }
        }
    }
}

/**
 * Borderless Soft-Filled Editorial Input Field (replaces clunky outlined Material3 grey boxes).
 */
@Composable
private fun SoftEditorialField(
    value: String,
    onValueChange: (String) -> Unit,
    label: String,
    placeholder: String? = null,
    visualTransformation: VisualTransformation = VisualTransformation.None,
    trailingIcon: @Composable (() -> Unit)? = null
) {
    Column(verticalArrangement = Arrangement.spacedBy(5.dp)) {
        Text(
            text = label,
            style = ScholarType.FinePrint,
            color = ScholarColors.InkSecondary,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
            modifier = Modifier.padding(start = 4.dp)
        )
        OutlinedTextField(
            value = value,
            onValueChange = onValueChange,
            placeholder = placeholder?.let {
                { Text(it, style = ScholarType.Caption, color = ScholarColors.InkMuted, maxLines = 1, overflow = TextOverflow.Ellipsis) }
            },
            singleLine = true,
            textStyle = ScholarType.Caption.copy(color = ScholarColors.Ink),
            shape = RoundedCornerShape(16.dp),
            visualTransformation = visualTransformation,
            trailingIcon = trailingIcon,
            colors = OutlinedTextFieldDefaults.colors(
                focusedBorderColor = ScholarColors.PeriwinkleDeep,
                unfocusedBorderColor = Color.Transparent,
                cursorColor = ScholarColors.Obsidian,
                focusedContainerColor = ScholarColors.InputWell,
                unfocusedContainerColor = ScholarColors.InputWell
            ),
            modifier = Modifier.fillMaxWidth()
        )
    }
}

@Composable
private fun BriefingRowCard(
    briefing: LearningBriefing,
    onClick: () -> Unit,
    onDelete: () -> Unit
) {
    val timeText = SimpleDateFormat("MM-dd HH:mm", Locale.getDefault()).format(Date(briefing.createdAt))
    DuoCard(cornerRadius = 22.dp, padding = PaddingValues(14.dp), onClick = onClick) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            Column(
                modifier = Modifier.weight(1f),
                verticalArrangement = Arrangement.spacedBy(3.dp)
            ) {
                Text(
                    text = briefing.title,
                    style = ScholarType.CaptionBold,
                    color = ScholarColors.Ink,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
                Text(
                    text = "$timeText · ${briefing.topics}",
                    style = ScholarType.FinePrint,
                    color = ScholarColors.InkMuted,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
            }
            IconButton(onClick = onDelete, modifier = Modifier.size(32.dp)) {
                Icon(
                    imageVector = Icons.Rounded.DeleteOutline,
                    contentDescription = "删除",
                    tint = ScholarColors.InkMuted,
                    modifier = Modifier.size(17.dp)
                )
            }
        }
    }
}

@Composable
private fun ConnectionResultStrip(result: ConnectionTestResult) {
    Surface(
        color = if (result.success) ScholarColors.MintTint else ScholarColors.CoralTint,
        shape = RoundedCornerShape(16.dp),
        modifier = Modifier.fillMaxWidth()
    ) {
        Column(
            modifier = Modifier.padding(12.dp),
            verticalArrangement = Arrangement.spacedBy(3.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Text(
                    text = if (result.success) "连接成功 · ${result.modelUsed}" else "连接失败",
                    style = ScholarType.FinePrint,
                    color = if (result.success) ScholarColors.MintDeep else ScholarColors.CoralDeep,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.weight(1f)
                )
                Text(
                    text = "${result.latencyMs}ms",
                    style = ScholarType.FinePrint,
                    color = ScholarColors.InkMuted
                )
            }
            Text(
                text = if (result.success) result.replyPreview else result.errorMessage,
                style = ScholarType.FinePrint,
                color = ScholarColors.InkSecondary,
                maxLines = 2,
                overflow = TextOverflow.Ellipsis
            )
        }
    }
}
