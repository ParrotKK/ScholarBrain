package com.scholarbrain.app.ui.knowledge

import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.net.Uri
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.annotation.DrawableRes
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectTransformGestures
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.KeyboardArrowLeft
import androidx.compose.material.icons.automirrored.rounded.KeyboardArrowRight
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.DeleteOutline
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.scholarbrain.app.R
import com.scholarbrain.app.core.model.AppMode
import com.scholarbrain.app.core.model.KnowledgeDocument
import com.scholarbrain.app.core.model.RetrievedChunk
import com.scholarbrain.app.tools.OriginalFileHelper
import com.scholarbrain.app.tools.PptxSlideVisual
import com.scholarbrain.app.ui.components.DuoButton
import com.scholarbrain.app.ui.components.DuoCard
import com.scholarbrain.app.ui.components.DuoChip
import com.scholarbrain.app.ui.components.DuoPillInput
import com.scholarbrain.app.ui.components.DuoSegmentedControl
import com.scholarbrain.app.ui.components.DuoTextAction
import com.scholarbrain.app.ui.components.MascotMood
import com.scholarbrain.app.ui.components.ModeSwitchPill
import com.scholarbrain.app.ui.components.PastelBadge
import com.scholarbrain.app.ui.components.RichMarkdownText
import com.scholarbrain.app.ui.components.ScholarMascot
import com.scholarbrain.app.ui.components.ScholarTopBar
import com.scholarbrain.app.ui.theme.ScholarColors
import com.scholarbrain.app.ui.theme.ScholarRadius
import com.scholarbrain.app.ui.theme.ScholarType
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.util.Locale

private val SUPPORTED_MIME_TYPES = arrayOf(
    "application/vnd.openxmlformats-officedocument.presentationml.presentation",
    "application/pdf",
    "image/*",
    "text/markdown",
    "text/plain",
    "*/*"
)

private enum class DocCategoryFilter {
    ALL,
    PDF,
    PPTX,
    IMG,
    NOTE;

    fun label(isResearch: Boolean): String = when (this) {
        ALL -> "全部"
        PDF -> if (isResearch) "PDF 论文" else "PDF 讲义"
        PPTX -> if (isResearch) "组会 PPT" else "PPT 课件"
        IMG -> if (isResearch) "图表识图" else "图片识图"
        NOTE -> if (isResearch) "精读笔记" else "笔记"
    }

    companion object {
        fun forMode(isResearch: Boolean): List<DocCategoryFilter> = if (isResearch) {
            listOf(ALL, PDF, PPTX, IMG, NOTE)
        } else {
            listOf(ALL, PPTX, PDF, IMG, NOTE)
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun KnowledgeScreen(
    viewModel: KnowledgeViewModel,
    modifier: Modifier = Modifier
) {
    val uiState by viewModel.uiState.collectAsStateWithLifecycle()
    val isResearch = uiState.appMode == AppMode.RESEARCH
    val context = LocalContext.current
    var selectedCategory by rememberSaveable { mutableStateOf(DocCategoryFilter.ALL) }
    var pendingImageUri by remember { mutableStateOf<Uri?>(null) }
    var customImagePrompt by rememberSaveable { mutableStateOf("") }
    val listState = rememberLazyListState()

    LaunchedEffect(uiState.appMode, uiState.documents.isEmpty()) {
        selectedCategory = DocCategoryFilter.ALL
        listState.scrollToItem(0)
    }

    val filePickerLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.OpenDocument()
    ) { uri ->
        if (uri != null) viewModel.importDocument(uri)
    }

    val imagePickerLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.GetContent()
    ) { uri ->
        if (uri != null) {
            customImagePrompt = ""
            pendingImageUri = uri
        }
    }

    val visibleDocs = uiState.documents.filter { doc ->
        when (selectedCategory) {
            DocCategoryFilter.ALL -> true
            DocCategoryFilter.PPTX -> doc.sourceType == "PPTX"
            DocCategoryFilter.PDF -> doc.sourceType == "PDF"
            DocCategoryFilter.IMG -> doc.sourceType == "IMG"
            DocCategoryFilter.NOTE -> doc.sourceType !in setOf("PPTX", "PDF", "IMG")
        }
    }

    Column(
        modifier = modifier
            .fillMaxSize()
            .background(ScholarColors.Background)
    ) {
        ScholarTopBar(
            title = if (isResearch) "论文库" else "知识库",
            subtitle = if (isResearch) "PDF 论文 · 组会 PPT · 图表识图" else "PPTX · PDF · 识图 · Markdown",
            trailing = {
                ModeSwitchPill(
                    currentMode = uiState.appMode,
                    onSelect = viewModel::setAppMode
                )
            }
        )

        LazyColumn(
            state = listState,
            modifier = Modifier.fillMaxSize(),
            contentPadding = PaddingValues(horizontal = 18.dp, vertical = 10.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            if (uiState.documents.isNotEmpty()) {
                // Ref 2 Screen 2 Featured Periwinkle Hero Banner with solid black CTA pill
                item {
                    val totalChunks = uiState.documents.sumOf { it.chunkCount }
                    Box(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clip(RoundedCornerShape(26.dp))
                            .background(
                                Brush.linearGradient(
                                    if (isResearch) listOf(Color(0xFF93A6E8), Color(0xFFC8BFF0))
                                    else listOf(ScholarColors.Periwinkle, ScholarColors.PeriwinkleLight)
                                )
                            )
                            .padding(18.dp)
                    ) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(12.dp)
                        ) {
                            Column(
                                modifier = Modifier.weight(1f),
                                verticalArrangement = Arrangement.spacedBy(6.dp)
                            ) {
                                Text(
                                    text = if (uiState.isImporting) {
                                        "正在解析新资料…"
                                    } else if (isResearch) {
                                        "已收录 ${uiState.documents.size} 篇文献"
                                    } else {
                                        "已收藏 ${uiState.documents.size} 份课件"
                                    },
                                    style = ScholarType.Heading2,
                                    color = ScholarColors.Obsidian,
                                    maxLines = 1
                                )
                                Text(
                                    text = "共 $totalChunks 个可溯源切片 · 支持图文识图",
                                    style = ScholarType.FinePrint,
                                    color = ScholarColors.Obsidian.copy(alpha = 0.72f),
                                    maxLines = 1
                                )
                                Row(
                                    modifier = Modifier.padding(top = 4.dp),
                                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                                ) {
                                    Surface(
                                        color = ScholarColors.Obsidian,
                                        shape = CircleShape,
                                        modifier = Modifier
                                            .clip(CircleShape)
                                            .clickable(enabled = !uiState.isImporting) {
                                                filePickerLauncher.launch(SUPPORTED_MIME_TYPES)
                                            }
                                    ) {
                                        Text(
                                            text = "导入文件",
                                            style = ScholarType.FinePrint,
                                            color = ScholarColors.OnColor,
                                            modifier = Modifier.padding(horizontal = 14.dp, vertical = 7.dp)
                                        )
                                    }
                                    Surface(
                                        color = Color.White.copy(alpha = 0.55f),
                                        shape = CircleShape,
                                        modifier = Modifier
                                            .clip(CircleShape)
                                            .clickable(enabled = !uiState.isImporting) {
                                                imagePickerLauncher.launch("image/*")
                                            }
                                    ) {
                                        Text(
                                            text = "拍照识图",
                                            style = ScholarType.FinePrint,
                                            color = ScholarColors.Obsidian,
                                            modifier = Modifier.padding(horizontal = 14.dp, vertical = 7.dp)
                                        )
                                    }
                                }
                            }

                            Box(
                                modifier = Modifier
                                    .size(64.dp)
                                    .clip(CircleShape)
                                    .background(Color.White.copy(alpha = 0.38f)),
                                contentAlignment = Alignment.Center
                            ) {
                                ScholarMascot(
                                    mood = if (uiState.isImporting) MascotMood.THINKING else MascotMood.IDLE,
                                    size = 54.dp,
                                    showParticles = false,
                                    researchMode = isResearch
                                )
                            }
                        }
                    }
                }

                // Pure white borderless search bar (Ref 1 Screen 2)
                item {
                    DuoPillInput(
                        value = uiState.debugQuery,
                        onValueChange = { q ->
                            viewModel.updateDebugQuery(q)
                            if (q.isBlank()) viewModel.clearDebugSearch()
                        },
                        placeholder = if (isResearch) "搜索论文关键词…" else "搜索课件关键词…",
                        leadingIcon = R.drawable.ic_lucide_search,
                        trailingContent = {
                            if (uiState.debugQuery.isNotBlank()) {
                                Row(
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(4.dp)
                                ) {
                                    DuoTextAction(
                                        text = "搜索",
                                        color = ScholarColors.Obsidian,
                                        onClick = viewModel::runDebugSearch
                                    )
                                    Icon(
                                        imageVector = Icons.Rounded.Close,
                                        contentDescription = "清除",
                                        tint = ScholarColors.InkMuted,
                                        modifier = Modifier
                                            .size(16.dp)
                                            .clickable(onClick = viewModel::clearDebugSearch)
                                    )
                                }
                            }
                        },
                        modifier = Modifier.fillMaxWidth()
                    )
                }

                // Disciplined Gallery Monochrome Category Pills (Obsidian active + Crisp White)
                item {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .horizontalScroll(rememberScrollState()),
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        DocCategoryFilter.forMode(isResearch).forEach { cat ->
                            DuoChip(
                                label = cat.label(isResearch),
                                selected = selectedCategory == cat,
                                unselectedBg = ScholarColors.Surface,
                                onClick = { selectedCategory = cat }
                            )
                        }
                    }
                }
            }

            if (uiState.isImporting || uiState.statusBanner != null) {
                item {
                    Surface(
                        color = if (uiState.isErrorBanner) ScholarColors.CoralTint else ScholarColors.MintTint,
                        shape = RoundedCornerShape(18.dp),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Row(
                            modifier = Modifier.padding(horizontal = 14.dp, vertical = 11.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            if (uiState.isImporting) {
                                CircularProgressIndicator(
                                    modifier = Modifier.size(15.dp),
                                    strokeWidth = 2.dp,
                                    color = ScholarColors.Obsidian
                                )
                            }
                            Text(
                                text = uiState.statusBanner.orEmpty(),
                                style = ScholarType.FinePrint,
                                color = if (uiState.isErrorBanner) ScholarColors.CoralDeep else ScholarColors.MintDeep,
                                maxLines = 2,
                                overflow = TextOverflow.Ellipsis
                            )
                        }
                    }
                }
            }

            if (uiState.hasSearched) {
                if (uiState.isSearching) {
                    item { Text("正在检索…", style = ScholarType.FinePrint, color = ScholarColors.InkMuted) }
                } else if (uiState.searchResults.isEmpty()) {
                    item { Text("未命中相关内容", style = ScholarType.FinePrint, color = ScholarColors.InkMuted) }
                } else {
                    items(uiState.searchResults, key = { "hit_${it.chunk.id}" }) { hit ->
                        SearchHitCard(hit = hit)
                    }
                }
            }

            if (uiState.documents.isEmpty()) {
                item {
                    Spacer(modifier = Modifier.height(16.dp))
                    DuoCard(padding = PaddingValues(24.dp)) {
                        Column(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalAlignment = Alignment.CenterHorizontally,
                            verticalArrangement = Arrangement.spacedBy(10.dp)
                        ) {
                            ScholarMascot(
                                mood = if (uiState.isImporting) MascotMood.THINKING else MascotMood.CURIOUS,
                                size = 92.dp,
                                researchMode = isResearch
                            )
                            Text(
                                text = if (isResearch) "导入论文与组会资料" else "导入你的课程课件",
                                style = ScholarType.Heading2,
                                color = ScholarColors.Ink
                            )
                            Text(
                                text = "支持 PPTX、PDF、图片拍照与 Markdown",
                                style = ScholarType.Caption,
                                color = ScholarColors.InkSecondary
                            )
                            Spacer(modifier = Modifier.height(4.dp))
                            DuoButton(
                                text = if (isResearch) "导入论文或图片" else "导入课件或图片",
                                iconRes = R.drawable.ic_lucide_upload,
                                loading = uiState.isImporting,
                                onClick = { filePickerLauncher.launch(SUPPORTED_MIME_TYPES) },
                                modifier = Modifier.fillMaxWidth(0.8f)
                            )
                            DuoTextAction(
                                text = if (isResearch) "载入内置示例论文库" else "载入内置示例课件库",
                                color = ScholarColors.PeriwinkleDeep,
                                onClick = viewModel::loadSampleLibrary
                            )
                        }
                    }
                }
            } else if (visibleDocs.isEmpty()) {
                item {
                    DuoCard(padding = PaddingValues(20.dp)) {
                        Text(
                            text = "当前分类暂无资料",
                            style = ScholarType.CaptionBold,
                            color = ScholarColors.Ink
                        )
                        Text(
                            text = "点击右上角导入对应格式的课件、论文或截图。",
                            style = ScholarType.FinePrint,
                            color = ScholarColors.InkSecondary
                        )
                    }
                }
            } else {
                items(visibleDocs, key = { it.id }) { doc ->
                    DocumentRowCard(
                        doc = doc,
                        index = visibleDocs.indexOf(doc),
                        onClick = { viewModel.inspectDocument(doc) },
                        onDelete = { viewModel.deleteDocument(doc.id) }
                    )
                }
            }

            item { Spacer(modifier = Modifier.height(16.dp)) }
        }
    }

    // Custom Prompt Sheet before Image Vision Import
    pendingImageUri?.let { uri ->
        val previewBmp = remember(uri) {
            runCatching {
                context.contentResolver.openInputStream(uri)?.use { stream ->
                    BitmapFactory.decodeStream(stream)?.asImageBitmap()
                }
            }.getOrNull()
        }
        val promptPresets = if (isResearch) {
            listOf("解读架构图与模块数据流", "提取实验表格与核心指标", "完整提取公式与英文图注")
        } else {
            listOf("重点提取公式与期末考点", "解读电路/网络拓扑图", "完整转录板书与习题步骤")
        }
        ModalBottomSheet(
            onDismissRequest = { pendingImageUri = null },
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
                Text(
                    text = if (isResearch) "图表识图入库" else "图片识图入库",
                    style = ScholarType.NavTitle,
                    color = ScholarColors.Ink
                )
                if (previewBmp != null) {
                    Image(
                        bitmap = previewBmp,
                        contentDescription = "待识图预览",
                        contentScale = ContentScale.Crop,
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(150.dp)
                            .clip(RoundedCornerShape(20.dp))
                    )
                }
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .horizontalScroll(rememberScrollState()),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    promptPresets.forEach { preset ->
                        DuoChip(
                            label = preset,
                            selected = customImagePrompt == preset,
                            onClick = { customImagePrompt = preset }
                        )
                    }
                }
                DuoPillInput(
                    value = customImagePrompt,
                    onValueChange = { customImagePrompt = it },
                    placeholder = "自定义识图 Prompt（选填，留空则全面提取）",
                    singleLine = false,
                    maxLines = 3,
                    modifier = Modifier.fillMaxWidth()
                )
                DuoButton(
                    text = "开始识图入库",
                    iconRes = R.drawable.ic_lucide_sparkles,
                    onClick = {
                        val promptToUse = customImagePrompt.trim().ifBlank { null }
                        val target = uri
                        pendingImageUri = null
                        viewModel.importDocument(target, promptToUse)
                    },
                    modifier = Modifier.fillMaxWidth()
                )
            }
        }
    }

    // Original File + Chunk Inspector BottomSheet
    uiState.inspectingDoc?.let { doc ->
        val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
        val hasOriginal = !doc.filePath.isNullOrBlank()
        var inspectTab by remember(doc.id) { mutableIntStateOf(if (hasOriginal) 0 else 1) }
        var externalNotice by remember(doc.id) { mutableStateOf<String?>(null) }
        var zoomBitmap by remember(doc.id) { mutableStateOf<Bitmap?>(null) }
        val scope = rememberCoroutineScope()

        ModalBottomSheet(
            onDismissRequest = viewModel::dismissInspector,
            sheetState = sheetState,
            containerColor = ScholarColors.Surface,
            shape = RoundedCornerShape(topStart = ScholarRadius.Xl, topEnd = ScholarRadius.Xl)
        ) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 20.dp)
                    .padding(bottom = 26.dp),
                verticalArrangement = Arrangement.spacedBy(12.dp)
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
                        Text(
                            text = doc.title,
                            style = ScholarType.CardTitle,
                            color = ScholarColors.Ink,
                            maxLines = 2,
                            overflow = TextOverflow.Ellipsis
                        )
                        Text(
                            text = "${formatTypeLabel(doc.sourceType)} · ${doc.pageCount} 页 · ${doc.chunkCount} 块",
                            style = ScholarType.FinePrint,
                            color = ScholarColors.InkMuted
                        )
                    }
                    if (hasOriginal) {
                        Surface(
                            color = ScholarColors.Obsidian,
                            shape = CircleShape,
                            modifier = Modifier
                                .clip(CircleShape)
                                .clickable {
                                    scope.launch {
                                        val ok = OriginalFileHelper.openExternally(
                                            context = context,
                                            filePath = doc.filePath,
                                            sourceType = doc.sourceType
                                        )
                                        externalNotice = if (ok) null else "设备未安装对应外部阅读器，可直接在下方预览"
                                    }
                                }
                        ) {
                            Text(
                                text = "外部打开",
                                style = ScholarType.FinePrint,
                                color = ScholarColors.OnColor,
                                maxLines = 1,
                                softWrap = false,
                                modifier = Modifier.padding(horizontal = 13.dp, vertical = 7.dp)
                            )
                        }
                    }
                }

                if (externalNotice != null) {
                    Surface(
                        color = ScholarColors.PeriwinkleTint,
                        shape = RoundedCornerShape(14.dp),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Text(
                            text = externalNotice.orEmpty(),
                            style = ScholarType.FinePrint,
                            color = ScholarColors.PeriwinkleDeep,
                            modifier = Modifier.padding(horizontal = 12.dp, vertical = 8.dp)
                        )
                    }
                }

                if (hasOriginal) {
                    DuoSegmentedControl(
                        options = listOf("原件预览", "解析切片"),
                        selectedIndex = inspectTab,
                        onSelect = { inspectTab = it }
                    )
                } else {
                    Surface(
                        color = ScholarColors.Background,
                        shape = RoundedCornerShape(14.dp),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Text(
                            text = "此资料为内置轻量化预索引版本（未打包原始大文件）。重新导入本地原件即可原样查看图片、PDF 或 PPT。",
                            style = ScholarType.FinePrint,
                            color = ScholarColors.InkSecondary,
                            modifier = Modifier.padding(horizontal = 12.dp, vertical = 9.dp)
                        )
                    }
                }

                HorizontalDivider(thickness = 1.dp, color = ScholarColors.Border)

                if (hasOriginal && inspectTab == 0) {
                    OriginalDocumentViewer(
                        doc = doc,
                        onRequestZoom = { bmp -> zoomBitmap = bmp }
                    )
                } else {
                    LazyColumn(
                        modifier = Modifier
                            .fillMaxWidth()
                            .heightIn(min = 240.dp, max = 420.dp),
                        verticalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        items(uiState.inspectingChunks, key = { it.id }) { chunk ->
                            Column(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .clip(RoundedCornerShape(18.dp))
                                    .background(ScholarColors.Background)
                                    .padding(14.dp),
                                verticalArrangement = Arrangement.spacedBy(6.dp)
                            ) {
                                PastelBadge(
                                    text = "第 ${chunk.pageNumber} 页 · 切片 ${chunk.chunkIndex + 1}",
                                    bgColor = ScholarColors.PeriwinkleTint,
                                    fgColor = ScholarColors.PeriwinkleDeep
                                )
                                RichMarkdownText(markdown = chunk.content)
                            }
                        }
                    }
                }
            }
        }

        zoomBitmap?.let { bmp ->
            FullScreenZoomDialog(
                bitmap = bmp,
                title = doc.title,
                onDismiss = { zoomBitmap = null }
            )
        }
    }
}

@Composable
private fun OriginalDocumentViewer(
    doc: KnowledgeDocument,
    onRequestZoom: (Bitmap) -> Unit
) {
    val context = LocalContext.current
    when (doc.sourceType) {
        "IMG" -> {
            var bitmap by remember(doc.id, doc.filePath) { mutableStateOf<Bitmap?>(null) }
            var loaded by remember(doc.id, doc.filePath) { mutableStateOf(false) }

            LaunchedEffect(doc.id, doc.filePath) {
                loaded = false
                bitmap = OriginalFileHelper.loadImageBitmap(context, doc.filePath)
                loaded = true
            }

            Column(
                modifier = Modifier.fillMaxWidth(),
                verticalArrangement = Arrangement.spacedBy(10.dp),
                horizontalAlignment = Alignment.CenterHorizontally
            ) {
                if (!loaded) {
                    Box(
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(260.dp),
                        contentAlignment = Alignment.Center
                    ) {
                        CircularProgressIndicator(color = ScholarColors.Obsidian, strokeWidth = 2.5.dp)
                    }
                } else if (bitmap != null) {
                    val bmp = bitmap!!
                    Box(
                        modifier = Modifier
                            .fillMaxWidth()
                            .heightIn(min = 220.dp, max = 390.dp)
                            .clip(RoundedCornerShape(20.dp))
                            .background(ScholarColors.Background)
                            .clickable { onRequestZoom(bmp) }
                            .padding(8.dp),
                        contentAlignment = Alignment.Center
                    ) {
                        Image(
                            bitmap = bmp.asImageBitmap(),
                            contentDescription = doc.title,
                            contentScale = ContentScale.Fit,
                            modifier = Modifier
                                .fillMaxWidth()
                                .clip(RoundedCornerShape(14.dp))
                        )
                    }
                    Text(
                        text = "点击图片全屏查看，支持双指缩放与拖动",
                        style = ScholarType.FinePrint,
                        color = ScholarColors.InkMuted
                    )
                } else {
                    Text(
                        text = "无法读取原始图片，请切换到「解析切片」查看提取内容",
                        style = ScholarType.Caption,
                        color = ScholarColors.InkSecondary
                    )
                }
            }
        }

        "PDF" -> {
            var pageIndex by remember(doc.id) { mutableIntStateOf(0) }
            var totalPages by remember(doc.id) { mutableIntStateOf(doc.pageCount.coerceAtLeast(1)) }
            var pageBitmap by remember(doc.id) { mutableStateOf<Bitmap?>(null) }
            var isRendering by remember(doc.id) { mutableStateOf(true) }

            LaunchedEffect(doc.id, doc.filePath, pageIndex) {
                isRendering = true
                val rendered = OriginalFileHelper.renderPdfPage(context, doc.filePath, pageIndex)
                if (rendered != null) {
                    pageBitmap = rendered.first
                    totalPages = rendered.second
                }
                isRendering = false
            }

            Column(
                modifier = Modifier.fillMaxWidth(),
                verticalArrangement = Arrangement.spacedBy(10.dp),
                horizontalAlignment = Alignment.CenterHorizontally
            ) {
                PageNavigatorBar(
                    currentPage = pageIndex + 1,
                    totalPages = totalPages,
                    onPrev = { if (pageIndex > 0) pageIndex-- },
                    onNext = { if (pageIndex < totalPages - 1) pageIndex++ }
                )

                Surface(
                    color = Color.White,
                    shape = RoundedCornerShape(18.dp),
                    shadowElevation = 2.dp,
                    modifier = Modifier
                        .fillMaxWidth()
                        .heightIn(min = 280.dp, max = 400.dp)
                ) {
                    Box(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clickable(enabled = pageBitmap != null) {
                                pageBitmap?.let(onRequestZoom)
                            }
                            .padding(8.dp),
                        contentAlignment = Alignment.Center
                    ) {
                        if (isRendering && pageBitmap == null) {
                            CircularProgressIndicator(color = ScholarColors.Obsidian, strokeWidth = 2.5.dp)
                        } else if (pageBitmap != null) {
                            Image(
                                bitmap = pageBitmap!!.asImageBitmap(),
                                contentDescription = "${doc.title} 第 ${pageIndex + 1} 页",
                                contentScale = ContentScale.Fit,
                                modifier = Modifier.fillMaxWidth()
                            )
                        } else {
                            Text(
                                text = "PDF 渲染失败，可尝试「外部打开」或查看「解析切片」",
                                style = ScholarType.Caption,
                                color = ScholarColors.InkSecondary
                            )
                        }
                    }
                }

                Text(
                    text = "原生 PDF 逐页渲染 · 点击页面可全屏双指缩放",
                    style = ScholarType.FinePrint,
                    color = ScholarColors.InkMuted
                )
            }
        }

        "PPTX" -> {
            var slides by remember(doc.id, doc.filePath) { mutableStateOf<List<PptxSlideVisual>>(emptyList()) }
            var loaded by remember(doc.id, doc.filePath) { mutableStateOf(false) }
            var slideIdx by remember(doc.id) { mutableIntStateOf(0) }

            LaunchedEffect(doc.id, doc.filePath) {
                loaded = false
                slides = OriginalFileHelper.loadPptxSlides(context, doc.filePath)
                slideIdx = 0
                loaded = true
            }

            Column(
                modifier = Modifier.fillMaxWidth(),
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                if (!loaded) {
                    Box(
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(260.dp),
                        contentAlignment = Alignment.Center
                    ) {
                        CircularProgressIndicator(color = ScholarColors.Obsidian, strokeWidth = 2.5.dp)
                    }
                } else if (slides.isEmpty()) {
                    Text(
                        text = "未解析到幻灯片原件，可点击右上角「外部打开」",
                        style = ScholarType.Caption,
                        color = ScholarColors.InkSecondary
                    )
                } else {
                    val slide = slides[slideIdx.coerceIn(0, slides.lastIndex)]
                    var slideBitmap by remember(doc.id, slide.slideNumber) { mutableStateOf<Bitmap?>(null) }
                    LaunchedEffect(doc.id, doc.filePath, slide.slideNumber, slide.imageEntryName) {
                        slideBitmap = if (slide.imageEntryName != null) {
                            OriginalFileHelper.loadPptxSlideImage(context, doc.filePath, slide.imageEntryName)
                        } else {
                            null
                        }
                    }

                    PageNavigatorBar(
                        currentPage = slideIdx + 1,
                        totalPages = slides.size,
                        labelPrefix = "幻灯片 ",
                        onPrev = { if (slideIdx > 0) slideIdx-- },
                        onNext = { if (slideIdx < slides.lastIndex) slideIdx++ }
                    )

                    // Editorial 16:9 Slide Stage Card
                    Surface(
                        color = Color.White,
                        shape = RoundedCornerShape(20.dp),
                        shadowElevation = 2.dp,
                        modifier = Modifier
                            .fillMaxWidth()
                            .heightIn(min = 230.dp, max = 350.dp)
                    ) {
                        Column(modifier = Modifier.fillMaxWidth()) {
                            Box(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .height(5.dp)
                                    .background(
                                        Brush.horizontalGradient(
                                            listOf(ScholarColors.PeriwinkleDeep, ScholarColors.PeriwinkleLight)
                                        )
                                    )
                            )
                            Column(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .verticalScroll(rememberScrollState())
                                    .padding(16.dp),
                                verticalArrangement = Arrangement.spacedBy(10.dp)
                            ) {
                                Row(
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                                ) {
                                    PastelBadge(
                                        text = "SLIDE ${slide.slideNumber.toString().padStart(2, '0')}",
                                        bgColor = ScholarColors.PeriwinkleTint,
                                        fgColor = ScholarColors.PeriwinkleDeep
                                    )
                                }
                                Text(
                                    text = slide.title,
                                    style = ScholarType.Heading2,
                                    color = ScholarColors.Obsidian
                                )
                                slideBitmap?.let { img ->
                                    Image(
                                        bitmap = img.asImageBitmap(),
                                        contentDescription = "幻灯片插图",
                                        contentScale = ContentScale.Fit,
                                        modifier = Modifier
                                            .fillMaxWidth()
                                            .heightIn(max = 170.dp)
                                            .clip(RoundedCornerShape(14.dp))
                                            .background(ScholarColors.Background)
                                            .clickable { onRequestZoom(img) }
                                    )
                                }
                                slide.lines.forEach { line ->
                                    Row(
                                        modifier = Modifier.fillMaxWidth(),
                                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                                        verticalAlignment = Alignment.Top
                                    ) {
                                        Box(
                                            modifier = Modifier
                                                .padding(top = 7.dp)
                                                .size(6.dp)
                                                .clip(CircleShape)
                                                .background(ScholarColors.PeriwinkleDeep)
                                        )
                                        Text(
                                            text = line,
                                            style = ScholarType.Body,
                                            color = ScholarColors.Ink,
                                            modifier = Modifier.weight(1f)
                                        )
                                    }
                                }
                            }
                        }
                    }

                    if (slide.notes.isNotBlank()) {
                        Column(
                            modifier = Modifier
                                .fillMaxWidth()
                                .clip(RoundedCornerShape(16.dp))
                                .background(ScholarColors.LilacTint)
                                .padding(horizontal = 14.dp, vertical = 10.dp),
                            verticalArrangement = Arrangement.spacedBy(4.dp)
                        ) {
                            Text(
                                text = "演讲备注",
                                style = ScholarType.FinePrint,
                                color = ScholarColors.LilacDeep
                            )
                            Text(
                                text = slide.notes,
                                style = ScholarType.Caption,
                                color = ScholarColors.Ink
                            )
                        }
                    }
                }
            }
        }

        else -> {
            var rawText by remember(doc.id, doc.filePath) { mutableStateOf<String?>(null) }
            LaunchedEffect(doc.id, doc.filePath) {
                rawText = withContext(Dispatchers.IO) {
                    val file = OriginalFileHelper.resolveReadableFile(context, doc.filePath)
                    runCatching { file?.readText() }.getOrNull()
                }
            }
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .heightIn(min = 200.dp, max = 380.dp)
                    .clip(RoundedCornerShape(18.dp))
                    .background(ScholarColors.Background)
                    .verticalScroll(rememberScrollState())
                    .padding(14.dp)
            ) {
                if (rawText == null) {
                    Text("正在读取原文件…", style = ScholarType.FinePrint, color = ScholarColors.InkMuted)
                } else {
                    RichMarkdownText(markdown = rawText.orEmpty())
                }
            }
        }
    }
}

@Composable
private fun PageNavigatorBar(
    currentPage: Int,
    totalPages: Int,
    onPrev: () -> Unit,
    onNext: () -> Unit,
    labelPrefix: String = "第 "
) {
    Row(
        modifier = Modifier.fillMaxWidth(),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.SpaceBetween
    ) {
        val canPrev = currentPage > 1
        val canNext = currentPage < totalPages
        Surface(
            color = if (canPrev) ScholarColors.Background else ScholarColors.Background.copy(alpha = 0.5f),
            shape = CircleShape,
            modifier = Modifier
                .clip(CircleShape)
                .clickable(enabled = canPrev, onClick = onPrev)
        ) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                modifier = Modifier.padding(horizontal = 12.dp, vertical = 7.dp)
            ) {
                Icon(
                    imageVector = Icons.AutoMirrored.Rounded.KeyboardArrowLeft,
                    contentDescription = "上一页",
                    tint = if (canPrev) ScholarColors.Ink else ScholarColors.InkMuted,
                    modifier = Modifier.size(16.dp)
                )
                Text(
                    text = "上一页",
                    style = ScholarType.FinePrint,
                    color = if (canPrev) ScholarColors.Ink else ScholarColors.InkMuted
                )
            }
        }

        PastelBadge(
            text = "$labelPrefix$currentPage / $totalPages 页",
            bgColor = ScholarColors.PeriwinkleTint,
            fgColor = ScholarColors.PeriwinkleDeep
        )

        Surface(
            color = if (canNext) ScholarColors.Background else ScholarColors.Background.copy(alpha = 0.5f),
            shape = CircleShape,
            modifier = Modifier
                .clip(CircleShape)
                .clickable(enabled = canNext, onClick = onNext)
        ) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                modifier = Modifier.padding(horizontal = 12.dp, vertical = 7.dp)
            ) {
                Text(
                    text = "下一页",
                    style = ScholarType.FinePrint,
                    color = if (canNext) ScholarColors.Ink else ScholarColors.InkMuted
                )
                Icon(
                    imageVector = Icons.AutoMirrored.Rounded.KeyboardArrowRight,
                    contentDescription = "下一页",
                    tint = if (canNext) ScholarColors.Ink else ScholarColors.InkMuted,
                    modifier = Modifier.size(16.dp)
                )
            }
        }
    }
}

@Composable
private fun FullScreenZoomDialog(
    bitmap: Bitmap,
    title: String,
    onDismiss: () -> Unit
) {
    var scale by remember { mutableFloatStateOf(1f) }
    var offset by remember { mutableStateOf(Offset.Zero) }

    Dialog(
        onDismissRequest = onDismiss,
        properties = DialogProperties(usePlatformDefaultWidth = false)
    ) {
        Box(
            modifier = Modifier
                .fillMaxSize()
                .background(Color(0xF20D1018))
                .pointerInput(Unit) {
                    detectTransformGestures { _, pan, zoom, _ ->
                        val newScale = (scale * zoom).coerceIn(1f, 4.5f)
                        scale = newScale
                        offset = if (newScale <= 1.01f) {
                            Offset.Zero
                        } else {
                            Offset(
                                x = (offset.x + pan.x).coerceIn(-1200f, 1200f),
                                y = (offset.y + pan.y).coerceIn(-1200f, 1200f)
                            )
                        }
                    }
                }
        ) {
            Image(
                bitmap = bitmap.asImageBitmap(),
                contentDescription = title,
                contentScale = ContentScale.Fit,
                modifier = Modifier
                    .fillMaxSize()
                    .padding(16.dp)
                    .graphicsLayer(
                        scaleX = scale,
                        scaleY = scale,
                        translationX = offset.x,
                        translationY = offset.y
                    )
            )

            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .align(Alignment.TopCenter)
                    .padding(horizontal = 18.dp, vertical = 42.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Surface(
                    color = Color.White.copy(alpha = 0.14f),
                    shape = CircleShape,
                    modifier = Modifier.weight(1f, fill = false)
                ) {
                    Text(
                        text = title,
                        style = ScholarType.FinePrint,
                        color = Color.White,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                        modifier = Modifier.padding(horizontal = 14.dp, vertical = 8.dp)
                    )
                }
                Spacer(modifier = Modifier.width(8.dp))
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    if (scale > 1.05f) {
                        Surface(
                            color = Color.White.copy(alpha = 0.18f),
                            shape = CircleShape,
                            modifier = Modifier
                                .clip(CircleShape)
                                .clickable {
                                    scale = 1f
                                    offset = Offset.Zero
                                }
                        ) {
                            Text(
                                text = "还原",
                                style = ScholarType.FinePrint,
                                color = Color.White,
                                modifier = Modifier.padding(horizontal = 12.dp, vertical = 8.dp)
                            )
                        }
                    }
                    Surface(
                        color = Color.White.copy(alpha = 0.18f),
                        shape = CircleShape,
                        modifier = Modifier
                            .size(38.dp)
                            .clip(CircleShape)
                            .clickable(onClick = onDismiss)
                    ) {
                        Box(contentAlignment = Alignment.Center) {
                            Icon(
                                imageVector = Icons.Rounded.Close,
                                contentDescription = "关闭",
                                tint = Color.White,
                                modifier = Modifier.size(20.dp)
                            )
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun DocumentRowCard(
    doc: KnowledgeDocument,
    index: Int,
    onClick: () -> Unit,
    onDelete: () -> Unit
) {
    val style = docVisualStyle(doc.sourceType, index)
    DuoCard(
        cornerRadius = 22.dp,
        padding = PaddingValues(14.dp),
        onClick = onClick
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            Box(
                modifier = Modifier
                    .size(46.dp)
                    .clip(RoundedCornerShape(16.dp))
                    .background(style.tintBg),
                contentAlignment = Alignment.Center
            ) {
                Icon(
                    painter = painterResource(style.iconRes),
                    contentDescription = null,
                    tint = style.accentColor,
                    modifier = Modifier.size(21.dp)
                )
            }
            Column(
                modifier = Modifier.weight(1f),
                verticalArrangement = Arrangement.spacedBy(4.dp)
            ) {
                Text(
                    text = doc.title,
                    style = ScholarType.CaptionBold,
                    color = ScholarColors.Ink,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
                Row(
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    PastelBadge(
                        text = formatTypeLabel(doc.sourceType),
                        bgColor = style.tintBg,
                        fgColor = style.accentColor
                    )
                    if (!doc.filePath.isNullOrBlank()) {
                        PastelBadge(
                            text = "原件",
                            bgColor = ScholarColors.MintTint,
                            fgColor = ScholarColors.MintDeep
                        )
                    }
                    Text(
                        text = "${doc.pageCount} 页 · ${doc.chunkCount} 块",
                        style = ScholarType.FinePrint,
                        color = ScholarColors.InkMuted,
                        maxLines = 1,
                        softWrap = false
                    )
                }
            }
            IconButton(onClick = onDelete, modifier = Modifier.size(34.dp)) {
                Icon(
                    imageVector = Icons.Rounded.DeleteOutline,
                    contentDescription = "删除",
                    tint = ScholarColors.InkMuted,
                    modifier = Modifier.size(18.dp)
                )
            }
        }
    }
}

@Composable
private fun SearchHitCard(hit: RetrievedChunk) {
    DuoCard(cornerRadius = 20.dp, padding = PaddingValues(14.dp)) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Text(
                text = "${hit.chunk.docTitle} · 第${hit.chunk.pageNumber}页",
                style = ScholarType.FinePrint,
                color = ScholarColors.PeriwinkleDeep,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
                modifier = Modifier.weight(1f)
            )
            PastelBadge(
                text = String.format(Locale.US, "%.2f", hit.score),
                bgColor = ScholarColors.MintTint,
                fgColor = ScholarColors.MintDeep
            )
        }
        Text(
            text = hit.chunk.content,
            style = ScholarType.Caption,
            color = ScholarColors.Ink,
            maxLines = 3,
            overflow = TextOverflow.Ellipsis
        )
    }
}

private data class DocStyle(
    @DrawableRes val iconRes: Int,
    val tintBg: Color,
    val accentColor: Color
)

private fun docVisualStyle(type: String, index: Int): DocStyle = when (type) {
    "PPTX" -> DocStyle(R.drawable.ic_lucide_presentation, ScholarColors.ApricotTint, ScholarColors.ApricotDeep)
    "PDF" -> DocStyle(R.drawable.ic_lucide_file_text, ScholarColors.LilacTint, ScholarColors.LilacDeep)
    "IMG" -> DocStyle(R.drawable.ic_lucide_image, ScholarColors.PeriwinkleTint, ScholarColors.PeriwinkleDeep)
    else -> when (index % 3) {
        0 -> DocStyle(R.drawable.ic_lucide_brain, ScholarColors.LilacTint, ScholarColors.LilacDeep)
        1 -> DocStyle(R.drawable.ic_lucide_book_open, ScholarColors.PeriwinkleTint, ScholarColors.PeriwinkleDeep)
        else -> DocStyle(R.drawable.ic_lucide_sparkles, ScholarColors.SageTint, ScholarColors.SageDeep)
    }
}

private fun formatTypeLabel(type: String): String = when (type) {
    "PPTX" -> "PPTX"
    "PDF" -> "PDF"
    "IMG" -> "识图"
    "SAMPLE" -> "示例"
    else -> type
}
