package com.scholarbrain.app.ui.study

import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.viewModelScope
import com.scholarbrain.app.core.model.AppMode
import com.scholarbrain.app.core.model.ExtractedFlashcardDraft
import com.scholarbrain.app.core.model.ExtractedTodoDraft
import com.scholarbrain.app.core.model.Flashcard
import com.scholarbrain.app.core.model.LearningBriefing
import com.scholarbrain.app.core.model.StudyTodo
import com.scholarbrain.app.data.preferences.SettingsRepository
import com.scholarbrain.app.data.repository.BriefingRepository
import com.scholarbrain.app.data.repository.ChatHistoryRepository
import com.scholarbrain.app.data.repository.ChatSessionSummary
import com.scholarbrain.app.data.repository.StudyRepository
import com.scholarbrain.app.tools.CalendarDateUtils
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import java.util.Calendar

enum class FlashcardFilter(val label: String) {
    ALL("全部"),
    PENDING("待复习"),
    MASTERED("已掌握")
}

data class DayMarkerSummary(
    val todoCount: Int = 0,
    val recordCount: Int = 0
) {
    val hasTodos: Boolean get() = todoCount > 0
    val hasRecords: Boolean get() = recordCount > 0
}

sealed interface DayTimelineEntry {
    val id: String
    val timeLabel: String
    val sortMinutes: Int

    data class TodoItem(
        override val id: String,
        override val timeLabel: String,
        override val sortMinutes: Int,
        val todo: StudyTodo
    ) : DayTimelineEntry

    data class FlashcardItem(
        override val id: String,
        override val timeLabel: String,
        override val sortMinutes: Int,
        val card: Flashcard
    ) : DayTimelineEntry

    data class ChatItem(
        override val id: String,
        override val timeLabel: String,
        override val sortMinutes: Int,
        val session: ChatSessionSummary
    ) : DayTimelineEntry

    data class BriefingItem(
        override val id: String,
        override val timeLabel: String,
        override val sortMinutes: Int,
        val briefing: LearningBriefing
    ) : DayTimelineEntry
}

data class StudyUiState(
    val appMode: AppMode = AppMode.COURSE,
    val flashcards: List<Flashcard> = emptyList(),
    val todos: List<StudyTodo> = emptyList(),
    val chatSessions: List<ChatSessionSummary> = emptyList(),
    val briefings: List<LearningBriefing> = emptyList(),
    val flashcardFilter: FlashcardFilter = FlashcardFilter.ALL,
    val todayDateKey: String = CalendarDateUtils.todayDateKey(),
    val selectedDateKey: String = CalendarDateUtils.todayDateKey(),
    val displayAnchorKey: String = CalendarDateUtils.todayDateKey(),
    val isMonthExpanded: Boolean = false,
    val filterListsByDate: Boolean = false,
    val statusMessage: String? = null
) {
    val dayMarkers: Map<String, DayMarkerSummary>
        get() {
            val map = linkedMapOf<String, DayMarkerSummary>()
            todos.forEach { todo ->
                val key = CalendarDateUtils.parseDueDateKey(todo.dueDate) ?: return@forEach
                val prev = map[key] ?: DayMarkerSummary()
                map[key] = prev.copy(todoCount = prev.todoCount + 1)
            }
            flashcards.forEach { card ->
                val key = CalendarDateUtils.toDateKey(card.createdAt)
                val prev = map[key] ?: DayMarkerSummary()
                map[key] = prev.copy(recordCount = prev.recordCount + 1)
            }
            chatSessions.forEach { session ->
                val key = CalendarDateUtils.toDateKey(session.updatedAt)
                val prev = map[key] ?: DayMarkerSummary()
                map[key] = prev.copy(recordCount = prev.recordCount + 1)
            }
            briefings.forEach { b ->
                val key = CalendarDateUtils.toDateKey(b.createdAt)
                val prev = map[key] ?: DayMarkerSummary()
                map[key] = prev.copy(recordCount = prev.recordCount + 1)
            }
            return map
        }

    val selectedDayTimeline: List<DayTimelineEntry>
        get() {
            val entries = mutableListOf<DayTimelineEntry>()
            todos.forEach { todo ->
                if (CalendarDateUtils.parseDueDateKey(todo.dueDate) == selectedDateKey) {
                    entries.add(
                        DayTimelineEntry.TodoItem(
                            id = "tl_todo_${todo.id}",
                            timeLabel = CalendarDateUtils.extractTimeLabel(todo.dueDate),
                            sortMinutes = CalendarDateUtils.extractMinutesOfDay(todo.dueDate),
                            todo = todo
                        )
                    )
                }
            }
            flashcards.forEach { card ->
                if (CalendarDateUtils.toDateKey(card.createdAt) == selectedDateKey) {
                    entries.add(
                        DayTimelineEntry.FlashcardItem(
                            id = "tl_fc_${card.id}",
                            timeLabel = CalendarDateUtils.formatTimeOfDay(card.createdAt),
                            sortMinutes = CalendarDateUtils.minutesOfDay(card.createdAt),
                            card = card
                        )
                    )
                }
            }
            chatSessions.forEach { session ->
                if (CalendarDateUtils.toDateKey(session.updatedAt) == selectedDateKey) {
                    entries.add(
                        DayTimelineEntry.ChatItem(
                            id = "tl_chat_${session.id}",
                            timeLabel = CalendarDateUtils.formatTimeOfDay(session.updatedAt),
                            sortMinutes = CalendarDateUtils.minutesOfDay(session.updatedAt),
                            session = session
                        )
                    )
                }
            }
            briefings.forEach { briefing ->
                if (CalendarDateUtils.toDateKey(briefing.createdAt) == selectedDateKey) {
                    entries.add(
                        DayTimelineEntry.BriefingItem(
                            id = "tl_brief_${briefing.id}",
                            timeLabel = CalendarDateUtils.formatTimeOfDay(briefing.createdAt),
                            sortMinutes = CalendarDateUtils.minutesOfDay(briefing.createdAt),
                            briefing = briefing
                        )
                    )
                }
            }
            return entries.sortedBy { it.sortMinutes }
        }

    val filteredFlashcards: List<Flashcard>
        get() {
            val byStatus = when (flashcardFilter) {
                FlashcardFilter.ALL -> flashcards
                FlashcardFilter.PENDING -> flashcards.filterNot { it.mastered }
                FlashcardFilter.MASTERED -> flashcards.filter { it.mastered }
            }
            return if (filterListsByDate) {
                byStatus.filter { CalendarDateUtils.toDateKey(it.createdAt) == selectedDateKey }
            } else {
                byStatus
            }
        }

    val filteredTodos: List<StudyTodo>
        get() = if (filterListsByDate) {
            todos.filter { CalendarDateUtils.parseDueDateKey(it.dueDate) == selectedDateKey }
        } else {
            todos
        }
}

class StudyViewModel(
    private val studyRepository: StudyRepository,
    private val settingsRepository: SettingsRepository,
    private val chatHistoryRepository: ChatHistoryRepository,
    private val briefingRepository: BriefingRepository
) : ViewModel() {

    private val _uiState = MutableStateFlow(StudyUiState())
    val uiState: StateFlow<StudyUiState> = _uiState.asStateFlow()

    init {
        viewModelScope.launch {
            studyRepository.refreshAll()
            chatHistoryRepository.refreshAllSessions()
            briefingRepository.refreshBriefings()
        }
        viewModelScope.launch {
            combine(
                settingsRepository.settingsFlow,
                studyRepository.flashcards,
                studyRepository.todos,
                chatHistoryRepository.allSessions,
                briefingRepository.briefings
            ) { s, cards, todos, sessions, briefings ->
                StudyDataBundle(
                    mode = s.appMode,
                    flashcards = cards.filter { it.appMode == s.appMode },
                    todos = todos.filter { it.appMode == s.appMode },
                    sessions = sessions.filter { it.appMode == s.appMode },
                    briefings = briefings
                )
            }.collect { bundle ->
                val today = CalendarDateUtils.todayDateKey()
                _uiState.update {
                    it.copy(
                        appMode = bundle.mode,
                        flashcards = bundle.flashcards,
                        todos = bundle.todos,
                        chatSessions = bundle.sessions,
                        briefings = bundle.briefings,
                        todayDateKey = today
                    )
                }
            }
        }
    }

    private data class StudyDataBundle(
        val mode: AppMode,
        val flashcards: List<Flashcard>,
        val todos: List<StudyTodo>,
        val sessions: List<ChatSessionSummary>,
        val briefings: List<LearningBriefing>
    )

    fun setAppMode(mode: AppMode) {
        viewModelScope.launch {
            settingsRepository.setAppMode(mode)
        }
    }

    fun selectDate(dateKey: String) {
        _uiState.update {
            it.copy(
                selectedDateKey = dateKey,
                displayAnchorKey = dateKey
            )
        }
    }

    fun jumpToToday() {
        val today = CalendarDateUtils.todayDateKey()
        _uiState.update {
            it.copy(
                todayDateKey = today,
                selectedDateKey = today,
                displayAnchorKey = today
            )
        }
    }

    fun toggleMonthExpanded() {
        _uiState.update {
            it.copy(
                isMonthExpanded = !it.isMonthExpanded,
                displayAnchorKey = it.selectedDateKey
            )
        }
    }

    fun stepCalendar(direction: Int) {
        _uiState.update { state ->
            val nextAnchor = if (state.isMonthExpanded) {
                CalendarDateUtils.shiftMonths(state.displayAnchorKey, direction)
            } else {
                CalendarDateUtils.shiftDays(state.displayAnchorKey, direction * 7)
            }
            state.copy(displayAnchorKey = nextAnchor)
        }
    }

    fun toggleFilterListsByDate() {
        _uiState.update { it.copy(filterListsByDate = !it.filterListsByDate) }
    }

    fun setFlashcardFilter(filter: FlashcardFilter) {
        _uiState.update { it.copy(flashcardFilter = filter) }
    }

    fun toggleFlashcardMastered(card: Flashcard) {
        viewModelScope.launch {
            studyRepository.toggleFlashcardMastered(card.id, !card.mastered)
        }
    }

    fun deleteFlashcard(cardId: String) {
        viewModelScope.launch {
            studyRepository.deleteFlashcard(cardId)
            _uiState.update { it.copy(statusMessage = "已删除该复习闪卡") }
        }
    }

    fun addManualFlashcard(question: String, answer: String, topic: String) {
        if (question.isBlank() || answer.isBlank()) return
        val state = _uiState.value
        val mode = state.appMode
        val createdAtMillis = if (state.selectedDateKey == state.todayDateKey) {
            System.currentTimeMillis()
        } else {
            val nowCal = Calendar.getInstance()
            CalendarDateUtils.parseToCalendar(state.selectedDateKey).apply {
                set(Calendar.HOUR_OF_DAY, nowCal.get(Calendar.HOUR_OF_DAY))
                set(Calendar.MINUTE, nowCal.get(Calendar.MINUTE))
                set(Calendar.SECOND, nowCal.get(Calendar.SECOND))
            }.timeInMillis
        }
        viewModelScope.launch {
            studyRepository.addFlashcards(
                drafts = listOf(ExtractedFlashcardDraft(question, answer, topic.ifBlank { "手动整理" })),
                sourceDoc = "手动创建",
                mode = mode,
                createdAtOverride = createdAtMillis
            )
            val dateTag = CalendarDateUtils.formatCompactMonthDay(state.selectedDateKey)
            _uiState.update { it.copy(statusMessage = "已添加到 $dateTag 复习闪卡") }
        }
    }

    fun buildExportMarkdown(): String {
        return studyRepository.exportFlashcardsToMarkdown(_uiState.value.flashcards, _uiState.value.appMode)
    }

    fun toggleTodoCompleted(todo: StudyTodo) {
        viewModelScope.launch {
            studyRepository.toggleTodoCompleted(todo.id, !todo.completed)
        }
    }

    fun markCalendarSynced(todoId: String) {
        viewModelScope.launch {
            studyRepository.markTodoCalendarSynced(todoId)
            _uiState.update { it.copy(statusMessage = "已调起手机系统日历写入日程") }
        }
    }

    fun deleteTodo(todoId: String) {
        viewModelScope.launch {
            studyRepository.deleteTodo(todoId)
            _uiState.update { it.copy(statusMessage = "已移除该待办任务") }
        }
    }

    fun addManualTodo(title: String, dueDate: String, course: String, notes: String) {
        if (title.isBlank()) return
        val state = _uiState.value
        val mode = state.appMode
        val finalDue = dueDate.ifBlank { "${state.selectedDateKey} 20:00" }
        viewModelScope.launch {
            studyRepository.addTodos(
                listOf(
                    ExtractedTodoDraft(
                        title = title,
                        dueDate = finalDue,
                        course = course.ifBlank { if (mode == AppMode.RESEARCH) "科研日程" else "课程任务" },
                        notes = notes
                    )
                ),
                mode = mode
            )
            val parsedDate = CalendarDateUtils.parseDueDateKey(finalDue)
            _uiState.update {
                it.copy(
                    selectedDateKey = parsedDate ?: it.selectedDateKey,
                    displayAnchorKey = parsedDate ?: it.displayAnchorKey,
                    statusMessage = "已添加日程（$finalDue）"
                )
            }
        }
    }

    fun showStatus(msg: String) {
        _uiState.update { it.copy(statusMessage = msg) }
    }

    fun clearStatus() {
        _uiState.update { it.copy(statusMessage = null) }
    }

    companion object {
        fun factory(
            studyRepository: StudyRepository,
            settingsRepository: SettingsRepository,
            chatHistoryRepository: ChatHistoryRepository,
            briefingRepository: BriefingRepository
        ): ViewModelProvider.Factory =
            object : ViewModelProvider.Factory {
                @Suppress("UNCHECKED_CAST")
                override fun <T : ViewModel> create(modelClass: Class<T>): T {
                    return StudyViewModel(
                        studyRepository = studyRepository,
                        settingsRepository = settingsRepository,
                        chatHistoryRepository = chatHistoryRepository,
                        briefingRepository = briefingRepository
                    ) as T
                }
            }
    }
}
