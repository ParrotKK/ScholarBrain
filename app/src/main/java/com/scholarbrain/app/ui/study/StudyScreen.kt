package com.scholarbrain.app.ui.study

import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.animateContentSize
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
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
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.KeyboardArrowLeft
import androidx.compose.material.icons.automirrored.rounded.KeyboardArrowRight
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.CheckCircle
import androidx.compose.material.icons.rounded.DeleteOutline
import androidx.compose.material.icons.rounded.Flip
import androidx.compose.material.icons.rounded.RadioButtonUnchecked
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextDecoration
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.scholarbrain.app.R
import com.scholarbrain.app.core.model.AppMode
import com.scholarbrain.app.core.model.Flashcard
import com.scholarbrain.app.core.model.StudyTodo
import com.scholarbrain.app.data.repository.ChatSessionSummary
import com.scholarbrain.app.tools.CalendarDateUtils
import com.scholarbrain.app.tools.CalendarDayCell
import com.scholarbrain.app.tools.CalendarTool
import com.scholarbrain.app.ui.components.DuoButton
import com.scholarbrain.app.ui.components.DuoCard
import com.scholarbrain.app.ui.components.DuoChip
import com.scholarbrain.app.ui.components.DuoSecondaryButton
import com.scholarbrain.app.ui.components.DuoSegmentedControl
import com.scholarbrain.app.ui.components.DuoTextAction
import com.scholarbrain.app.ui.components.ModeSwitchPill
import com.scholarbrain.app.ui.components.PastelBadge
import com.scholarbrain.app.ui.components.ScholarTopBar
import com.scholarbrain.app.ui.theme.ScholarColors
import com.scholarbrain.app.ui.theme.ScholarRadius
import com.scholarbrain.app.ui.theme.ScholarType

private enum class StudyAddDialogMode {
    NONE,
    FLASHCARD,
    TODO
}

@Composable
fun StudyScreen(
    viewModel: StudyViewModel,
    onOpenChatSession: (ChatSessionSummary) -> Unit = {},
    modifier: Modifier = Modifier
) {
    val uiState by viewModel.uiState.collectAsStateWithLifecycle()
    val isResearch = uiState.appMode == AppMode.RESEARCH
    val context = LocalContext.current
    var selectedSegment by rememberSaveable { mutableIntStateOf(0) }
    var addDialogMode by rememberSaveable { mutableStateOf(StudyAddDialogMode.NONE) }

    val exportMarkdownLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.CreateDocument("text/markdown")
    ) { uri ->
        if (uri != null) {
            val md = viewModel.buildExportMarkdown()
            runCatching {
                context.contentResolver.openOutputStream(uri)?.use { out ->
                    out.write(md.toByteArray(Charsets.UTF_8))
                }
            }.onSuccess {
                viewModel.showStatus("已导出 Markdown 复习闪卡")
            }.onFailure {
                viewModel.showStatus("导出失败")
            }
        }
    }

    val masteredCount = uiState.flashcards.count { it.mastered }
    val pendingFlashcardCount = uiState.flashcards.size - masteredCount
    val pendingTodoCount = uiState.todos.count { !it.completed }
    val completedTodoCount = uiState.todos.size - pendingTodoCount
    val dayMarkers = uiState.dayMarkers
    val selectedDayTimeline = uiState.selectedDayTimeline

    Column(
        modifier = modifier
            .fillMaxSize()
            .background(ScholarColors.Background)
    ) {
        ScholarTopBar(
            title = if (isResearch) "科研进度" else "学习打卡",
            subtitle = if (isResearch) "精读卡 · 截稿日程 · 科研日历" else "复习闪卡 · 作业 DDL · 学习日历",
            trailing = {
                Box(
                    modifier = Modifier
                        .size(36.dp)
                        .clip(CircleShape)
                        .background(ScholarColors.Obsidian)
                        .clickable {
                            addDialogMode = if (selectedSegment == 0) {
                                StudyAddDialogMode.FLASHCARD
                            } else {
                                StudyAddDialogMode.TODO
                            }
                        },
                    contentAlignment = Alignment.Center
                ) {
                    Icon(
                        imageVector = Icons.Rounded.Add,
                        contentDescription = "新增",
                        tint = ScholarColors.OnColor,
                        modifier = Modifier.size(19.dp)
                    )
                }
                ModeSwitchPill(
                    currentMode = uiState.appMode,
                    onSelect = viewModel::setAppMode
                )
            }
        )

        // Sticky Top 3-Way Tab Switcher (Zero scrolling needed to reach Flashcards, DDL, or Calendar!)
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 18.dp, vertical = 6.dp)
        ) {
            DuoSegmentedControl(
                options = if (isResearch) {
                    listOf("论文精读", "截稿待办", "科研日历")
                } else {
                    listOf("复习闪卡", "作业 DDL", "学习日历")
                },
                selectedIndex = selectedSegment,
                activeColor = ScholarColors.Obsidian,
                activeTextColor = ScholarColors.OnColor,
                onSelect = { selectedSegment = it }
            )
        }

        uiState.statusMessage?.let { msg ->
            Surface(
                color = ScholarColors.MintTint,
                shape = RoundedCornerShape(16.dp),
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 18.dp, vertical = 4.dp)
            ) {
                Row(
                    modifier = Modifier.padding(horizontal = 14.dp, vertical = 9.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(
                        text = msg,
                        style = ScholarType.FinePrint,
                        color = ScholarColors.MintDeep,
                        modifier = Modifier.weight(1f)
                    )
                    DuoTextAction(text = "好的", color = ScholarColors.MintDeep, onClick = viewModel::clearStatus)
                }
            }
        }

        LazyColumn(
            modifier = Modifier
                .fillMaxSize()
                .padding(horizontal = 18.dp),
            contentPadding = PaddingValues(top = 8.dp, bottom = 24.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            when (selectedSegment) {
                // =============================================================
                // TAB 0: FLASHCARDS (Immediately visible above the fold!)
                // =============================================================
                0 -> {
                    item {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.SpaceBetween
                        ) {
                            Row(
                                modifier = Modifier
                                    .weight(1f)
                                    .horizontalScroll(rememberScrollState()),
                                horizontalArrangement = Arrangement.spacedBy(8.dp)
                            ) {
                                FlashcardFilter.entries.forEach { filter ->
                                    val count = when (filter) {
                                        FlashcardFilter.ALL -> uiState.flashcards.size
                                        FlashcardFilter.PENDING -> pendingFlashcardCount
                                        FlashcardFilter.MASTERED -> masteredCount
                                    }
                                    DuoChip(
                                        label = "${filter.label} $count",
                                        selected = uiState.flashcardFilter == filter,
                                        onClick = { viewModel.setFlashcardFilter(filter) }
                                    )
                                }
                            }
                            if (uiState.flashcards.isNotEmpty()) {
                                DuoTextAction(
                                    text = "导出 MD",
                                    iconRes = R.drawable.ic_lucide_copy,
                                    color = ScholarColors.PeriwinkleDeep,
                                    onClick = { exportMarkdownLauncher.launch("${context.getString(R.string.app_name)}_闪卡.md") }
                                )
                            }
                        }
                    }

                    val cardsToShow = when (uiState.flashcardFilter) {
                        FlashcardFilter.ALL -> uiState.flashcards
                        FlashcardFilter.PENDING -> uiState.flashcards.filterNot { it.mastered }
                        FlashcardFilter.MASTERED -> uiState.flashcards.filter { it.mastered }
                    }
                    if (cardsToShow.isEmpty()) {
                        item {
                            DuoCard(padding = PaddingValues(20.dp)) {
                                Text(
                                    text = if (isResearch) "还没有论文精读卡" else "还没有复习闪卡",
                                    style = ScholarType.CardTitle,
                                    color = ScholarColors.Ink
                                )
                                Text(
                                    text = if (isResearch) "和糯米精读论文总结要点，或点右上角 + 新增。" else "和糯米对话总结考点，或点右上角 + 新增。",
                                    style = ScholarType.Caption,
                                    color = ScholarColors.InkSecondary
                                )
                            }
                        }
                    } else {
                        itemsIndexed(cardsToShow, key = { _, it -> it.id }) { idx, card ->
                            EditorialFlipFlashcard(
                                card = card,
                                index = idx,
                                onToggleMastered = { viewModel.toggleFlashcardMastered(card) },
                                onDelete = { viewModel.deleteFlashcard(card.id) }
                            )
                        }
                    }
                }

                // =============================================================
                // TAB 1: TODOS / DDL (Immediately visible above the fold!)
                // =============================================================
                1 -> {
                    item {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.SpaceBetween
                        ) {
                            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                PastelBadge(
                                    text = "待完成 $pendingTodoCount",
                                    bgColor = ScholarColors.ApricotTint,
                                    fgColor = ScholarColors.ApricotDeep
                                )
                                PastelBadge(
                                    text = "已完成 $completedTodoCount",
                                    bgColor = ScholarColors.MintTint,
                                    fgColor = ScholarColors.MintDeep
                                )
                            }
                            Surface(
                                color = ScholarColors.Obsidian,
                                shape = CircleShape,
                                modifier = Modifier
                                    .clip(CircleShape)
                                    .clickable { addDialogMode = StudyAddDialogMode.TODO }
                            ) {
                                Text(
                                    text = "+ 新增日程",
                                    style = ScholarType.FinePrint,
                                    color = ScholarColors.OnColor,
                                    maxLines = 1,
                                    softWrap = false,
                                    modifier = Modifier.padding(horizontal = 12.dp, vertical = 6.dp)
                                )
                            }
                        }
                    }

                    if (uiState.todos.isEmpty()) {
                        item {
                            DuoCard(padding = PaddingValues(20.dp)) {
                                Text(
                                    text = if (isResearch) "暂无组会与截稿日程" else "暂无作业 DDL",
                                    style = ScholarType.CardTitle,
                                    color = ScholarColors.Ink
                                )
                                Text(
                                    text = "让糯米从资料里提取截止时间，或点击右上角新增日程并一键写入系统日历。",
                                    style = ScholarType.Caption,
                                    color = ScholarColors.InkSecondary
                                )
                            }
                        }
                    } else {
                        itemsIndexed(uiState.todos, key = { _, it -> it.id }) { _, todo ->
                            EditorialTodoCard(
                                todo = todo,
                                onToggleCompleted = { viewModel.toggleTodoCompleted(todo) },
                                onAddToCalendar = {
                                    if (CalendarTool.openInsertCalendarEvent(context, todo)) {
                                        viewModel.markCalendarSynced(todo.id)
                                    } else {
                                        viewModel.showStatus("未找到系统日历应用")
                                    }
                                },
                                onDelete = { viewModel.deleteTodo(todo.id) }
                            )
                        }
                    }
                }

                // =============================================================
                // TAB 2: INTERACTIVE CALENDAR + SELECTED DAY TIMELINE
                // =============================================================
                else -> {
                    item {
                        InteractiveStudyCalendarCard(
                            todayDateKey = uiState.todayDateKey,
                            selectedDateKey = uiState.selectedDateKey,
                            displayAnchorKey = uiState.displayAnchorKey,
                            isMonthExpanded = uiState.isMonthExpanded,
                            dayMarkers = dayMarkers,
                            onSelectDate = viewModel::selectDate,
                            onJumpToToday = viewModel::jumpToToday,
                            onStep = viewModel::stepCalendar,
                            onToggleMonthExpanded = viewModel::toggleMonthExpanded
                        )
                    }

                    item {
                        SelectedDayTimelineCard(
                            selectedDateKey = uiState.selectedDateKey,
                            todayDateKey = uiState.todayDateKey,
                            isResearch = isResearch,
                            entries = selectedDayTimeline,
                            onAddTodoForDay = { addDialogMode = StudyAddDialogMode.TODO },
                            onToggleTodo = viewModel::toggleTodoCompleted,
                            onSyncTodoCalendar = { todo ->
                                if (CalendarTool.openInsertCalendarEvent(context, todo)) {
                                    viewModel.markCalendarSynced(todo.id)
                                } else {
                                    viewModel.showStatus("未找到系统日历应用")
                                }
                            },
                            onTapFlashcard = { selectedSegment = 0 },
                            onTapChatSession = onOpenChatSession
                        )
                    }
                }
            }
        }
    }

    when (addDialogMode) {
        StudyAddDialogMode.FLASHCARD -> {
            AddFlashcardDialog(
                targetDateLabel = CalendarDateUtils.formatCompactMonthDay(uiState.selectedDateKey),
                isResearch = isResearch,
                onDismiss = { addDialogMode = StudyAddDialogMode.NONE },
                onConfirm = { q, a, topic ->
                    viewModel.addManualFlashcard(q, a, topic)
                    addDialogMode = StudyAddDialogMode.NONE
                }
            )
        }
        StudyAddDialogMode.TODO -> {
            AddTodoDialog(
                initialDateKey = uiState.selectedDateKey,
                isResearch = isResearch,
                onDismiss = { addDialogMode = StudyAddDialogMode.NONE },
                onConfirm = { title, due, course, notes ->
                    viewModel.addManualTodo(title, due, course, notes)
                    addDialogMode = StudyAddDialogMode.NONE
                }
            )
        }
        StudyAddDialogMode.NONE -> Unit
    }
}

/**
 * Interactive Week / Month Editorial Calendar Card:
 * - Tap any day to inspect that day's timestamped DDL & study records
 * - Step weeks or months with < / > arrows, jump back to Today in one tap
 * - Expand into a full month grid to select any date across months
 * - Displays crisp event dots (Apricot = DDL, Periwinkle = Study/Chat/Briefing records)
 */
@Composable
private fun InteractiveStudyCalendarCard(
    todayDateKey: String,
    selectedDateKey: String,
    displayAnchorKey: String,
    isMonthExpanded: Boolean,
    dayMarkers: Map<String, DayMarkerSummary>,
    onSelectDate: (String) -> Unit,
    onJumpToToday: () -> Unit,
    onStep: (Int) -> Unit,
    onToggleMonthExpanded: () -> Unit
) {
    val cells = remember(displayAnchorKey, todayDateKey, isMonthExpanded) {
        if (isMonthExpanded) {
            CalendarDateUtils.buildMonthCells(displayAnchorKey, todayDateKey)
        } else {
            CalendarDateUtils.buildWeekCells(displayAnchorKey, todayDateKey)
        }
    }
    val yearMonthTitle = remember(displayAnchorKey) {
        CalendarDateUtils.formatYearMonthTitle(displayAnchorKey)
    }
    val showTodayJump = selectedDateKey != todayDateKey ||
        displayAnchorKey.take(7) != todayDateKey.take(7)

    DuoCard(
        cornerRadius = 26.dp,
        padding = PaddingValues(horizontal = 16.dp, vertical = 14.dp),
        modifier = Modifier.animateContentSize()
    ) {
        // Header: Year-Month + Today pill + < > + Week/Month switcher
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween
        ) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                Text(
                    text = yearMonthTitle,
                    style = ScholarType.CardTitle,
                    color = ScholarColors.Ink,
                    maxLines = 1,
                    softWrap = false
                )
                if (showTodayJump) {
                    Surface(
                        color = ScholarColors.PeriwinkleTint,
                        shape = CircleShape,
                        modifier = Modifier
                            .clip(CircleShape)
                            .clickable(onClick = onJumpToToday)
                    ) {
                        Text(
                            text = "回今天",
                            style = ScholarType.FinePrint,
                            color = ScholarColors.PeriwinkleDeep,
                            maxLines = 1,
                            softWrap = false,
                            modifier = Modifier.padding(horizontal = 9.dp, vertical = 4.dp)
                        )
                    }
                }
            }

            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                CalendarIconButton(
                    icon = Icons.AutoMirrored.Rounded.KeyboardArrowLeft,
                    contentDescription = if (isMonthExpanded) "上个月" else "上一周",
                    onClick = { onStep(-1) }
                )
                CalendarIconButton(
                    icon = Icons.AutoMirrored.Rounded.KeyboardArrowRight,
                    contentDescription = if (isMonthExpanded) "下个月" else "下一周",
                    onClick = { onStep(1) }
                )
                Surface(
                    color = ScholarColors.Background,
                    shape = CircleShape,
                    modifier = Modifier
                        .clip(CircleShape)
                        .clickable(onClick = onToggleMonthExpanded)
                ) {
                    Text(
                        text = if (isMonthExpanded) "周视图" else "月视图",
                        style = ScholarType.FinePrint,
                        color = ScholarColors.Ink,
                        maxLines = 1,
                        softWrap = false,
                        modifier = Modifier.padding(horizontal = 10.dp, vertical = 5.dp)
                    )
                }
            }
        }

        // Weekday Labels Row
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween
        ) {
            CalendarDateUtils.WEEKDAY_LABELS.forEach { label ->
                Text(
                    text = label,
                    style = ScholarType.FinePrint,
                    color = ScholarColors.InkMuted,
                    textAlign = TextAlign.Center,
                    modifier = Modifier.weight(1f)
                )
            }
        }

        // Day Rows (1 row in Week View, 5-6 rows in Month View)
        val rows = cells.chunked(7)
        Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
            rows.forEach { weekRow ->
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    weekRow.forEach { cell ->
                        CalendarDayCellItem(
                            cell = cell,
                            selected = cell.dateKey == selectedDateKey,
                            isMonthExpanded = isMonthExpanded,
                            marker = dayMarkers[cell.dateKey],
                            onClick = { onSelectDate(cell.dateKey) },
                            modifier = Modifier.weight(1f)
                        )
                    }
                }
            }
        }

        // Subtle Legend Row
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(top = 2.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween
        ) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                CalendarLegendDot(color = ScholarColors.ApricotDeep, label = "日程/DDL")
                CalendarLegendDot(color = ScholarColors.PeriwinkleDeep, label = "学习记录")
            }
            val selectedMarker = dayMarkers[selectedDateKey]
            val summaryLabel = when {
                selectedMarker == null -> "当日无记录"
                selectedMarker.hasTodos && selectedMarker.hasRecords ->
                    "${selectedMarker.todoCount} 项日程 · ${selectedMarker.recordCount} 条记录"
                selectedMarker.hasTodos -> "${selectedMarker.todoCount} 项日程"
                else -> "${selectedMarker.recordCount} 条记录"
            }
            Text(
                text = summaryLabel,
                style = ScholarType.FinePrint,
                color = ScholarColors.InkMuted,
                maxLines = 1,
                softWrap = false
            )
        }
    }
}

@Composable
private fun CalendarIconButton(
    icon: androidx.compose.ui.graphics.vector.ImageVector,
    contentDescription: String,
    onClick: () -> Unit
) {
    Box(
        modifier = Modifier
            .size(28.dp)
            .clip(CircleShape)
            .background(ScholarColors.Background)
            .clickable(onClick = onClick),
        contentAlignment = Alignment.Center
    ) {
        Icon(
            imageVector = icon,
            contentDescription = contentDescription,
            tint = ScholarColors.Ink,
            modifier = Modifier.size(17.dp)
        )
    }
}

@Composable
private fun CalendarDayCellItem(
    cell: CalendarDayCell,
    selected: Boolean,
    isMonthExpanded: Boolean,
    marker: DayMarkerSummary?,
    onClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    val bgColor = when {
        selected -> ScholarColors.ObsidianCard
        cell.isToday -> ScholarColors.PeriwinkleTint
        else -> Color.Transparent
    }
    val textColor = when {
        selected -> ScholarColors.OnColor
        cell.isToday -> ScholarColors.PeriwinkleDeep
        isMonthExpanded && !cell.inCurrentMonth -> ScholarColors.InkMuted.copy(alpha = 0.42f)
        else -> ScholarColors.Ink
    }

    Column(
        modifier = modifier
            .clip(RoundedCornerShape(14.dp))
            .clickable(onClick = onClick)
            .padding(vertical = 3.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(3.dp)
    ) {
        Box(
            modifier = Modifier
                .size(34.dp)
                .clip(CircleShape)
                .background(bgColor),
            contentAlignment = Alignment.Center
        ) {
            Text(
                text = cell.dayOfMonth.toString(),
                style = if (selected || cell.isToday) ScholarType.CaptionBold else ScholarType.Caption,
                color = textColor,
                maxLines = 1,
                softWrap = false
            )
        }

        // Fixed-height dot indicator slot keeps rows cleanly aligned
        Row(
            modifier = Modifier.height(6.dp),
            horizontalArrangement = Arrangement.spacedBy(3.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            if (marker?.hasTodos == true) {
                Box(
                    modifier = Modifier
                        .size(4.5.dp)
                        .clip(CircleShape)
                        .background(ScholarColors.ApricotDeep)
                )
            }
            if (marker?.hasRecords == true) {
                Box(
                    modifier = Modifier
                        .size(4.5.dp)
                        .clip(CircleShape)
                        .background(ScholarColors.PeriwinkleDeep)
                )
            }
        }
    }
}

@Composable
private fun CalendarLegendDot(color: Color, label: String) {
    Row(
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(5.dp)
    ) {
        Box(
            modifier = Modifier
                .size(6.dp)
                .clip(CircleShape)
                .background(color)
        )
        Text(
            text = label,
            style = ScholarType.FinePrint,
            color = ScholarColors.InkMuted
        )
    }
}

/**
 * Chronological Timeline for the Currently Selected Calendar Date.
 */
@Composable
private fun SelectedDayTimelineCard(
    selectedDateKey: String,
    todayDateKey: String,
    isResearch: Boolean,
    entries: List<DayTimelineEntry>,
    onAddTodoForDay: () -> Unit,
    onToggleTodo: (StudyTodo) -> Unit,
    onSyncTodoCalendar: (StudyTodo) -> Unit,
    onTapFlashcard: () -> Unit,
    onTapChatSession: (ChatSessionSummary) -> Unit
) {
    val dayHeader = remember(selectedDateKey, todayDateKey) {
        CalendarDateUtils.formatChineseDayHeader(selectedDateKey, todayDateKey)
    }

    DuoCard(
        cornerRadius = 24.dp,
        padding = PaddingValues(16.dp)
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween
        ) {
            Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
                Text(
                    text = dayHeader,
                    style = ScholarType.CardTitle,
                    color = ScholarColors.Ink,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
                Text(
                    text = if (entries.isEmpty()) {
                        "当日暂无安排或学习记录"
                    } else {
                        "共 ${entries.size} 条对应时间的日程与记录"
                    },
                    style = ScholarType.FinePrint,
                    color = ScholarColors.InkMuted
                )
            }

            Surface(
                color = ScholarColors.Obsidian,
                shape = CircleShape,
                modifier = Modifier
                    .clip(CircleShape)
                    .clickable(onClick = onAddTodoForDay)
            ) {
                Text(
                    text = "+ 添日程",
                    style = ScholarType.FinePrint,
                    color = ScholarColors.OnColor,
                    maxLines = 1,
                    softWrap = false,
                    modifier = Modifier.padding(horizontal = 11.dp, vertical = 6.dp)
                )
            }
        }

        if (entries.isEmpty()) {
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(16.dp))
                    .background(ScholarColors.Background)
                    .padding(horizontal = 14.dp, vertical = 12.dp)
            ) {
                Text(
                    text = if (isResearch) {
                        "这一天还没有截稿日程、精读卡或问答记录。点右上角「+ 添日程」可安排组会或投稿提醒。"
                    } else {
                        "这一天还没有作业 DDL、复习闪卡或问答记录。点右上角「+ 添日程」可安排复习计划。"
                    },
                    style = ScholarType.FinePrint,
                    color = ScholarColors.InkSecondary
                )
            }
        } else {
            HorizontalDivider(thickness = 1.dp, color = ScholarColors.Border)
            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                entries.forEach { entry ->
                    DayTimelineRow(
                        entry = entry,
                        onToggleTodo = onToggleTodo,
                        onSyncTodoCalendar = onSyncTodoCalendar,
                        onTapFlashcard = onTapFlashcard,
                        onTapChatSession = onTapChatSession
                    )
                }
            }
        }
    }
}

@Composable
private fun DayTimelineRow(
    entry: DayTimelineEntry,
    onToggleTodo: (StudyTodo) -> Unit,
    onSyncTodoCalendar: (StudyTodo) -> Unit,
    onTapFlashcard: () -> Unit,
    onTapChatSession: (ChatSessionSummary) -> Unit
) {
    val dotColor = when (entry) {
        is DayTimelineEntry.TodoItem -> if (entry.todo.completed) ScholarColors.MintDeep else ScholarColors.ApricotDeep
        is DayTimelineEntry.FlashcardItem -> ScholarColors.PeriwinkleDeep
        is DayTimelineEntry.ChatItem -> ScholarColors.LilacDeep
        is DayTimelineEntry.BriefingItem -> ScholarColors.DeepTeal
    }

    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(16.dp))
            .background(ScholarColors.Background)
            .clickable {
                when (entry) {
                    is DayTimelineEntry.TodoItem -> onToggleTodo(entry.todo)
                    is DayTimelineEntry.FlashcardItem -> onTapFlashcard()
                    is DayTimelineEntry.ChatItem -> onTapChatSession(entry.session)
                    is DayTimelineEntry.BriefingItem -> Unit
                }
            }
            .padding(horizontal = 12.dp, vertical = 10.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(10.dp)
    ) {
        // Exact HH:mm Timestamp Pill
        Column(
            modifier = Modifier.width(42.dp),
            horizontalAlignment = Alignment.CenterHorizontally
        ) {
            Text(
                text = entry.timeLabel,
                style = ScholarType.FinePrint.copy(fontWeight = FontWeight.SemiBold),
                color = ScholarColors.Ink,
                maxLines = 1,
                softWrap = false
            )
        }

        Box(
            modifier = Modifier
                .size(8.dp)
                .clip(CircleShape)
                .background(dotColor)
        )

        when (entry) {
            is DayTimelineEntry.TodoItem -> {
                val todo = entry.todo
                Column(
                    modifier = Modifier.weight(1f),
                    verticalArrangement = Arrangement.spacedBy(3.dp)
                ) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        PastelBadge(
                            text = "日程 · ${todo.course}",
                            bgColor = ScholarColors.ApricotTint,
                            fgColor = ScholarColors.ApricotDeep
                        )
                        if (todo.completed) {
                            PastelBadge(
                                text = "已完成",
                                bgColor = ScholarColors.MintTint,
                                fgColor = ScholarColors.MintDeep
                            )
                        }
                    }
                    Text(
                        text = todo.title,
                        style = ScholarType.CaptionBold,
                        color = if (todo.completed) ScholarColors.InkMuted else ScholarColors.Ink,
                        textDecoration = if (todo.completed) TextDecoration.LineThrough else TextDecoration.None,
                        maxLines = 2,
                        overflow = TextOverflow.Ellipsis
                    )
                }
                DuoTextAction(
                    text = "写日历",
                    color = ScholarColors.DeepTeal,
                    onClick = { onSyncTodoCalendar(todo) }
                )
            }

            is DayTimelineEntry.FlashcardItem -> {
                val card = entry.card
                Column(
                    modifier = Modifier.weight(1f),
                    verticalArrangement = Arrangement.spacedBy(3.dp)
                ) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        PastelBadge(
                            text = "闪卡 · ${card.topic}",
                            bgColor = ScholarColors.PeriwinkleTint,
                            fgColor = ScholarColors.PeriwinkleDeep
                        )
                        if (card.mastered) {
                            PastelBadge(
                                text = "已掌握",
                                bgColor = ScholarColors.MintTint,
                                fgColor = ScholarColors.MintDeep
                            )
                        }
                    }
                    Text(
                        text = card.question,
                        style = ScholarType.Caption,
                        color = ScholarColors.Ink,
                        maxLines = 2,
                        overflow = TextOverflow.Ellipsis
                    )
                }
            }

            is DayTimelineEntry.ChatItem -> {
                val session = entry.session
                Column(
                    modifier = Modifier.weight(1f),
                    verticalArrangement = Arrangement.spacedBy(3.dp)
                ) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        PastelBadge(
                            text = "糯米问答",
                            bgColor = ScholarColors.LilacTint,
                            fgColor = ScholarColors.LilacDeep
                        )
                        Text(
                            text = "${session.messageCount} 条消息 · 点击续聊",
                            style = ScholarType.FinePrint,
                            color = ScholarColors.InkMuted,
                            maxLines = 1
                        )
                    }
                    Text(
                        text = session.title,
                        style = ScholarType.CaptionBold,
                        color = ScholarColors.Ink,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }
            }

            is DayTimelineEntry.BriefingItem -> {
                val briefing = entry.briefing
                Column(
                    modifier = Modifier.weight(1f),
                    verticalArrangement = Arrangement.spacedBy(3.dp)
                ) {
                    PastelBadge(
                        text = "每日早报",
                        bgColor = ScholarColors.MintTint,
                        fgColor = ScholarColors.MintDeep
                    )
                    Text(
                        text = briefing.title,
                        style = ScholarType.CaptionBold,
                        color = ScholarColors.Ink,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }
            }
        }
    }
}

/**
 * Editorial Solid Pastel Flip Flashcard with exact recorded timestamp.
 */
@Composable
private fun EditorialFlipFlashcard(
    card: Flashcard,
    index: Int,
    onToggleMastered: () -> Unit,
    onDelete: () -> Unit
) {
    var flipped by rememberSaveable(card.id) { mutableStateOf(false) }
    val frontBg = if (index % 2 == 0) ScholarColors.LilacSoft else ScholarColors.Surface
    val cardBg = if (flipped) ScholarColors.ObsidianCard else frontBg
    val fg = if (flipped) ScholarColors.OnColor else ScholarColors.Ink
    val mutedFg = if (flipped) Color.White.copy(alpha = 0.72f) else ScholarColors.InkSecondary
    val timeLabel = remember(card.createdAt) { CalendarDateUtils.formatShortMonthDayTime(card.createdAt) }

    DuoCard(
        backgroundColor = cardBg,
        cornerRadius = 26.dp,
        padding = PaddingValues(18.dp),
        onClick = { flipped = !flipped }
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            PastelBadge(
                text = if (flipped) "答案" else "自测卡",
                bgColor = if (flipped) ScholarColors.DeepTealSoft else Color.White.copy(alpha = 0.72f),
                fgColor = if (flipped) ScholarColors.OnColor else ScholarColors.Ink
            )
            Text(
                text = card.topic,
                style = ScholarType.FinePrint,
                color = mutedFg,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
                modifier = Modifier.weight(1f)
            )
            Icon(
                imageVector = Icons.Rounded.Flip,
                contentDescription = "翻转",
                tint = fg.copy(alpha = 0.75f),
                modifier = Modifier.size(16.dp)
            )
        }

        AnimatedContent(targetState = flipped, label = "card_flip") { isBack ->
            if (!isBack) {
                Text(
                    text = card.question,
                    style = ScholarType.Heading2,
                    color = fg,
                    modifier = Modifier.padding(vertical = 4.dp)
                )
            } else {
                Text(
                    text = card.answer,
                    style = ScholarType.Body,
                    color = fg,
                    modifier = Modifier.padding(vertical = 4.dp)
                )
            }
        }

        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween
        ) {
            Text(
                text = "轻点翻面 · $timeLabel",
                style = ScholarType.FinePrint,
                color = mutedFg
            )
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                Surface(
                    color = if (flipped) Color.White.copy(alpha = 0.18f) else ScholarColors.Obsidian,
                    shape = CircleShape,
                    modifier = Modifier
                        .clip(CircleShape)
                        .clickable(onClick = onToggleMastered)
                ) {
                    Text(
                        text = if (card.mastered) "已掌握 ✓" else "标为掌握",
                        style = ScholarType.FinePrint,
                        color = ScholarColors.OnColor,
                        modifier = Modifier.padding(horizontal = 12.dp, vertical = 6.dp)
                    )
                }
                IconButton(onClick = onDelete, modifier = Modifier.size(32.dp)) {
                    Icon(
                        imageVector = Icons.Rounded.DeleteOutline,
                        contentDescription = "删除",
                        tint = mutedFg,
                        modifier = Modifier.size(17.dp)
                    )
                }
            }
        }
    }
}

@Composable
private fun EditorialTodoCard(
    todo: StudyTodo,
    onToggleCompleted: () -> Unit,
    onAddToCalendar: () -> Unit,
    onDelete: () -> Unit
) {
    DuoCard(cornerRadius = 22.dp, padding = PaddingValues(14.dp)) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            Icon(
                imageVector = if (todo.completed) Icons.Rounded.CheckCircle else Icons.Rounded.RadioButtonUnchecked,
                contentDescription = "完成",
                tint = if (todo.completed) ScholarColors.DeepTeal else ScholarColors.InkMuted,
                modifier = Modifier
                    .size(22.dp)
                    .clickable(onClick = onToggleCompleted)
            )
            Column(
                modifier = Modifier.weight(1f),
                verticalArrangement = Arrangement.spacedBy(3.dp)
            ) {
                Text(
                    text = todo.title,
                    style = ScholarType.CaptionBold,
                    color = if (todo.completed) ScholarColors.InkMuted else ScholarColors.Ink,
                    textDecoration = if (todo.completed) TextDecoration.LineThrough else TextDecoration.None,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
                Row(
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    PastelBadge(
                        text = todo.course,
                        bgColor = ScholarColors.LavenderTint,
                        fgColor = ScholarColors.LavenderDeep
                    )
                    Text(
                        text = todo.dueDate,
                        style = ScholarType.FinePrint,
                        color = ScholarColors.InkMuted,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }
            }
            DuoTextAction(
                text = "写日历",
                color = ScholarColors.DeepTeal,
                onClick = onAddToCalendar
            )
            IconButton(onClick = onDelete, modifier = Modifier.size(30.dp)) {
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
private fun AddFlashcardDialog(
    targetDateLabel: String,
    isResearch: Boolean,
    onDismiss: () -> Unit,
    onConfirm: (String, String, String) -> Unit
) {
    var topic by rememberSaveable { mutableStateOf(if (isResearch) "论文精读" else "课程复习") }
    var question by rememberSaveable { mutableStateOf("") }
    var answer by rememberSaveable { mutableStateOf("") }

    AlertDialog(
        onDismissRequest = onDismiss,
        containerColor = ScholarColors.Surface,
        shape = RoundedCornerShape(ScholarRadius.Lg),
        title = {
            Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
                Text(
                    text = if (isResearch) "新增精读卡" else "新增闪卡",
                    style = ScholarType.NavTitle,
                    color = ScholarColors.Ink
                )
                Text(
                    text = "将归档到 $targetDateLabel 学习记录",
                    style = ScholarType.FinePrint,
                    color = ScholarColors.InkMuted
                )
            }
        },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                OutlinedTextField(value = topic, onValueChange = { topic = it }, label = { Text("主题") }, singleLine = true)
                OutlinedTextField(value = question, onValueChange = { question = it }, label = { Text("问题") })
                OutlinedTextField(value = answer, onValueChange = { answer = it }, label = { Text("答案") }, minLines = 2)
            }
        },
        confirmButton = {
            DuoButton(
                text = "保存",
                enabled = question.isNotBlank() && answer.isNotBlank(),
                onClick = { onConfirm(question, answer, topic) }
            )
        },
        dismissButton = { DuoSecondaryButton(text = "取消", onClick = onDismiss) }
    )
}

@Composable
private fun AddTodoDialog(
    initialDateKey: String,
    isResearch: Boolean,
    onDismiss: () -> Unit,
    onConfirm: (String, String, String, String) -> Unit
) {
    var title by rememberSaveable { mutableStateOf("") }
    var dueDate by rememberSaveable(initialDateKey) { mutableStateOf("$initialDateKey 20:00") }
    var course by rememberSaveable { mutableStateOf(if (isResearch) "科研日程" else "课程任务") }
    var notes by rememberSaveable { mutableStateOf("") }
    val timePresets = listOf("09:00", "14:00", "20:00", "23:59")

    AlertDialog(
        onDismissRequest = onDismiss,
        containerColor = ScholarColors.Surface,
        shape = RoundedCornerShape(ScholarRadius.Lg),
        title = {
            Text(
                text = if (isResearch) "新增科研日程" else "新增待办 DDL",
                style = ScholarType.NavTitle,
                color = ScholarColors.Ink
            )
        },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                OutlinedTextField(value = title, onValueChange = { title = it }, label = { Text("标题") }, singleLine = true)
                OutlinedTextField(value = dueDate, onValueChange = { dueDate = it }, label = { Text("日期与时间") }, singleLine = true)
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .horizontalScroll(rememberScrollState()),
                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    timePresets.forEach { presetTime ->
                        val datePrefix = CalendarDateUtils.parseDueDateKey(dueDate) ?: initialDateKey
                        val candidate = "$datePrefix $presetTime"
                        DuoChip(
                            label = presetTime,
                            selected = dueDate.trim() == candidate,
                            onClick = { dueDate = candidate }
                        )
                    }
                }
                OutlinedTextField(
                    value = course,
                    onValueChange = { course = it },
                    label = { Text(if (isResearch) "项目 / 会议" else "课程") },
                    singleLine = true
                )
                OutlinedTextField(value = notes, onValueChange = { notes = it }, label = { Text("备注") })
            }
        },
        confirmButton = {
            DuoButton(
                text = "保存",
                enabled = title.isNotBlank(),
                onClick = { onConfirm(title, dueDate, course, notes) }
            )
        },
        dismissButton = { DuoSecondaryButton(text = "取消", onClick = onDismiss) }
    )
}
