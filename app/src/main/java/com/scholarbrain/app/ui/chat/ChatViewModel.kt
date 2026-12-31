package com.scholarbrain.app.ui.chat

import android.content.Context
import android.net.Uri
import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.viewModelScope
import com.scholarbrain.app.agent.AgentProgressEvent
import com.scholarbrain.app.agent.AgenticRagEngine
import com.scholarbrain.app.core.model.AgentTraceStep
import com.scholarbrain.app.core.model.AppMode
import com.scholarbrain.app.core.model.ChatMessageDto
import com.scholarbrain.app.core.model.CitationItem
import com.scholarbrain.app.core.model.KnowledgeDocument
import com.scholarbrain.app.core.model.LlmSettings
import com.scholarbrain.app.core.model.PendingToolAction
import com.scholarbrain.app.core.model.StudyTodo
import com.scholarbrain.app.data.preferences.SettingsRepository
import com.scholarbrain.app.data.repository.ChatHistoryRepository
import com.scholarbrain.app.data.repository.ChatSessionSummary
import com.scholarbrain.app.data.repository.KnowledgeRepository
import com.scholarbrain.app.data.repository.StoredChatMessage
import com.scholarbrain.app.data.repository.StudyRepository
import com.scholarbrain.app.rag.VisionImageAnalyzer
import kotlinx.coroutines.Job
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import java.util.UUID

data class ChatUiMessage(
    val id: String = UUID.randomUUID().toString(),
    val isUser: Boolean,
    val content: String,
    val imagePath: String? = null,
    val traces: List<AgentTraceStep> = emptyList(),
    val citations: List<CitationItem> = emptyList(),
    val pendingAction: PendingToolAction? = null,
    val isStreaming: Boolean = false,
    val isError: Boolean = false,
    val createdAt: Long = System.currentTimeMillis()
)

data class ChatUiState(
    val settings: LlmSettings = LlmSettings(),
    val localDocs: List<KnowledgeDocument> = emptyList(),
    val activeSessionId: String? = null,
    val activeSessionTitle: String = "",
    val sessions: List<ChatSessionSummary> = emptyList(),
    val showHistorySheet: Boolean = false,
    val inputText: String = "",
    val pendingImagePath: String? = null,
    val messages: List<ChatUiMessage> = emptyList(),
    val isGenerating: Boolean = false,
    val selectedCitation: CitationItem? = null,
    val toastBanner: String? = null
) {
    val localDocCount: Int get() = localDocs.size
}

class ChatViewModel(
    private val appContext: Context,
    private val settingsRepository: SettingsRepository,
    private val knowledgeRepository: KnowledgeRepository,
    private val studyRepository: StudyRepository,
    private val chatHistoryRepository: ChatHistoryRepository,
    private val agentEngine: AgenticRagEngine
) : ViewModel() {

    private val _uiState = MutableStateFlow(ChatUiState())
    val uiState: StateFlow<ChatUiState> = _uiState.asStateFlow()

    private var activeJob: Job? = null

    init {
        viewModelScope.launch {
            knowledgeRepository.refreshDocuments()
        }
        viewModelScope.launch {
            combine(
                settingsRepository.settingsFlow,
                knowledgeRepository.documents
            ) { latest, docs ->
                latest to docs.filter { it.appMode == latest.appMode }
            }.collect { (latest, modeDocs) ->
                val modeChanged = _uiState.value.settings.appMode != latest.appMode
                val modeSessions = chatHistoryRepository.listSessions(latest.appMode)
                _uiState.update { state ->
                    if (modeChanged) {
                        activeJob?.cancel()
                        state.copy(
                            settings = latest,
                            localDocs = modeDocs,
                            sessions = modeSessions,
                            activeSessionId = null,
                            activeSessionTitle = "",
                            messages = emptyList(),
                            isGenerating = false,
                            toastBanner = null
                        )
                    } else {
                        state.copy(
                            settings = latest,
                            localDocs = modeDocs,
                            sessions = modeSessions
                        )
                    }
                }
            }
        }
    }

    fun updateInput(text: String) {
        _uiState.update { it.copy(inputText = text) }
    }

    fun attachImage(uri: Uri) {
        viewModelScope.launch {
            val savedPath = VisionImageAnalyzer.saveChatImageCopy(appContext, uri)
            if (savedPath != null) {
                _uiState.update { it.copy(pendingImagePath = savedPath) }
            }
        }
    }

    fun clearPendingImage() {
        _uiState.update { it.copy(pendingImagePath = null) }
    }

    fun setAppMode(mode: AppMode) {
        viewModelScope.launch {
            settingsRepository.setAppMode(mode)
        }
    }

    /**
     * Returns cleanly to the Editorial AI Home WITHOUT deleting conversation history.
     */
    fun returnToHome() {
        activeJob?.cancel()
        val mode = _uiState.value.settings.appMode
        viewModelScope.launch {
            val modeSessions = chatHistoryRepository.listSessions(mode)
            _uiState.update {
                it.copy(
                    activeSessionId = null,
                    activeSessionTitle = "",
                    messages = emptyList(),
                    isGenerating = false,
                    toastBanner = null,
                    sessions = modeSessions
                )
            }
        }
    }

    fun openHistorySheet() {
        val mode = _uiState.value.settings.appMode
        viewModelScope.launch {
            val modeSessions = chatHistoryRepository.listSessions(mode)
            _uiState.update { it.copy(sessions = modeSessions, showHistorySheet = true) }
        }
    }

    fun closeHistorySheet() {
        _uiState.update { it.copy(showHistorySheet = false) }
    }

    fun openSession(session: ChatSessionSummary) {
        activeJob?.cancel()
        viewModelScope.launch {
            val loaded = chatHistoryRepository.loadMessages(session.id).map { it.toUi() }
            _uiState.update {
                it.copy(
                    activeSessionId = session.id,
                    activeSessionTitle = session.title,
                    messages = loaded,
                    isGenerating = false,
                    showHistorySheet = false,
                    toastBanner = null
                )
            }
        }
    }

    fun deleteSession(sessionId: String) {
        val mode = _uiState.value.settings.appMode
        viewModelScope.launch {
            chatHistoryRepository.deleteSession(sessionId)
            val refreshed = chatHistoryRepository.listSessions(mode)
            _uiState.update { state ->
                if (state.activeSessionId == sessionId) {
                    activeJob?.cancel()
                    state.copy(
                        activeSessionId = null,
                        activeSessionTitle = "",
                        messages = emptyList(),
                        isGenerating = false,
                        sessions = refreshed
                    )
                } else {
                    state.copy(sessions = refreshed)
                }
            }
        }
    }

    fun openCitation(citation: CitationItem) {
        _uiState.update { it.copy(selectedCitation = citation) }
    }

    fun closeCitation() {
        _uiState.update { it.copy(selectedCitation = null) }
    }

    fun dismissToast() {
        _uiState.update { it.copy(toastBanner = null) }
    }

    fun sendMessage(overridePrompt: String? = null) {
        val attachedImage = if (overridePrompt == null) _uiState.value.pendingImagePath else null
        val rawText = (overridePrompt ?: _uiState.value.inputText).trim()
        if ((rawText.isBlank() && attachedImage == null) || _uiState.value.isGenerating) return
        val text = rawText.ifBlank { "请详细解读这张图片中的核心知识点、公式或图表结构" }

        val settings = _uiState.value.settings
        val now = System.currentTimeMillis()
        val sessionId = _uiState.value.activeSessionId ?: UUID.randomUUID().toString()
        val sessionTitle = _uiState.value.activeSessionTitle.ifBlank {
            text.replace("\n", " ").trim().take(22)
        }

        val userMsg = ChatUiMessage(isUser = true, content = text, imagePath = attachedImage, createdAt = now)
        val assistantMsgId = UUID.randomUUID().toString()
        val assistantPlaceholder = ChatUiMessage(
            id = assistantMsgId,
            isUser = false,
            content = "",
            isStreaming = true,
            createdAt = now + 1
        )

        val historyDtos = _uiState.value.messages
            .filterNot { it.isError }
            .takeLast(6)
            .map { msg ->
                ChatMessageDto(
                    role = if (msg.isUser) "user" else "assistant",
                    content = msg.content
                )
            }

        _uiState.update { state ->
            state.copy(
                activeSessionId = sessionId,
                activeSessionTitle = sessionTitle,
                inputText = if (overridePrompt == null) "" else state.inputText,
                pendingImagePath = if (overridePrompt == null) null else state.pendingImagePath,
                messages = state.messages + userMsg + assistantPlaceholder,
                isGenerating = true,
                toastBanner = null
            )
        }

        activeJob = viewModelScope.launch {
            chatHistoryRepository.upsertMessage(userMsg.toStored(sessionId))
            persistSessionHeader(sessionId, sessionTitle, settings.appMode, text)
            val buffer = StringBuilder()

            agentEngine.execute(
                userQuery = text,
                chatHistory = historyDtos,
                settings = settings,
                attachedImagePath = attachedImage
            ).collect { event ->
                handleAgentEvent(sessionId, sessionTitle, settings.appMode, assistantMsgId, buffer, event)
            }
        }
    }

    private suspend fun persistSessionHeader(
        sessionId: String,
        title: String,
        mode: AppMode,
        previewSource: String
    ) {
        val msgCount = _uiState.value.messages.size
        chatHistoryRepository.upsertSession(
            ChatSessionSummary(
                id = sessionId,
                title = title,
                appMode = mode,
                preview = previewSource.replace("\n", " ").replace("#", "").replace("*", "").trim().take(64),
                messageCount = msgCount,
                updatedAt = System.currentTimeMillis()
            )
        )
        val refreshed = chatHistoryRepository.listSessions(mode)
        _uiState.update { it.copy(sessions = refreshed) }
    }

    private suspend fun handleAgentEvent(
        sessionId: String,
        sessionTitle: String,
        mode: AppMode,
        assistantMsgId: String,
        buffer: StringBuilder,
        event: AgentProgressEvent
    ) {
        when (event) {
            is AgentProgressEvent.TraceUpdated -> {
                updateMessage(assistantMsgId) { it.copy(traces = event.steps) }
            }
            is AgentProgressEvent.CitationsUpdated -> {
                updateMessage(assistantMsgId) { it.copy(citations = event.citations) }
            }
            is AgentProgressEvent.AnswerDelta -> {
                buffer.append(event.delta)
                val snapshot = buffer.toString()
                updateMessage(assistantMsgId) { it.copy(content = snapshot) }
            }
            is AgentProgressEvent.ToolActionProposed -> {
                updateMessage(assistantMsgId) { it.copy(pendingAction = event.action) }
            }
            is AgentProgressEvent.Completed -> {
                updateMessage(assistantMsgId) {
                    it.copy(
                        content = event.finalAnswer,
                        traces = event.traces,
                        citations = event.citations,
                        pendingAction = event.pendingAction,
                        isStreaming = false
                    )
                }
                _uiState.update { it.copy(isGenerating = false) }
                _uiState.value.messages.firstOrNull { it.id == assistantMsgId }?.let { finalMsg ->
                    chatHistoryRepository.upsertMessage(finalMsg.toStored(sessionId))
                    persistSessionHeader(sessionId, sessionTitle, mode, finalMsg.content)
                }
            }
            is AgentProgressEvent.Failed -> {
                updateMessage(assistantMsgId) {
                    it.copy(
                        content = "执行失败：${event.errorMessage}",
                        traces = event.traces,
                        isStreaming = false,
                        isError = true
                    )
                }
                _uiState.update { it.copy(isGenerating = false) }
                _uiState.value.messages.firstOrNull { it.id == assistantMsgId }?.let { finalMsg ->
                    chatHistoryRepository.upsertMessage(finalMsg.toStored(sessionId))
                    persistSessionHeader(sessionId, sessionTitle, mode, finalMsg.content)
                }
            }
        }
    }

    fun confirmToolAction(messageId: String) {
        val sessionId = _uiState.value.activeSessionId ?: return
        val msg = _uiState.value.messages.firstOrNull { it.id == messageId } ?: return
        val action = msg.pendingAction ?: return
        if (action.confirmed) return

        viewModelScope.launch {
            val mode = _uiState.value.settings.appMode
            val feedback = when (action.type) {
                "FLASHCARDS" -> {
                    val count = studyRepository.addFlashcards(action.flashcards, action.sourceDoc, mode)
                    if (mode == AppMode.RESEARCH) "已将 $count 张精读卡写入「学习」" else "已将 $count 张复习闪卡写入「学习」"
                }
                "TODO_DDL" -> {
                    val count = studyRepository.addTodos(action.todos, mode)
                    if (mode == AppMode.RESEARCH) "已将 $count 项科研日程写入「学习」" else "已将 $count 项作业 DDL 写入「学习」"
                }
                else -> "操作已完成"
            }
            val updatedAction = action.copy(confirmed = true)
            updateMessage(messageId) { it.copy(pendingAction = updatedAction) }
            _uiState.value.messages.firstOrNull { it.id == messageId }?.let { updated ->
                chatHistoryRepository.upsertMessage(updated.toStored(sessionId))
            }
            _uiState.update { it.copy(toastBanner = feedback) }
        }
    }

    fun dismissToolAction(messageId: String) {
        val sessionId = _uiState.value.activeSessionId ?: return
        val msg = _uiState.value.messages.firstOrNull { it.id == messageId } ?: return
        val action = msg.pendingAction ?: return
        viewModelScope.launch {
            val updatedAction = action.copy(dismissed = true)
            updateMessage(messageId) { it.copy(pendingAction = updatedAction) }
            _uiState.value.messages.firstOrNull { it.id == messageId }?.let { updated ->
                chatHistoryRepository.upsertMessage(updated.toStored(sessionId))
            }
        }
    }

    fun toCalendarTodo(draftIndex: Int, action: PendingToolAction): StudyTodo? {
        val draft = action.todos.getOrNull(draftIndex) ?: return null
        return StudyTodo(
            id = UUID.randomUUID().toString(),
            title = draft.title,
            dueDate = draft.dueDate,
            course = draft.course,
            notes = draft.notes,
            appMode = _uiState.value.settings.appMode
        )
    }

    private fun updateMessage(id: String, transform: (ChatUiMessage) -> ChatUiMessage) {
        _uiState.update { state ->
            state.copy(
                messages = state.messages.map { if (it.id == id) transform(it) else it }
            )
        }
    }

    private fun ChatUiMessage.toStored(sessionId: String) = StoredChatMessage(
        id = id,
        sessionId = sessionId,
        isUser = isUser,
        content = content,
        imagePath = imagePath,
        traces = traces,
        citations = citations,
        pendingAction = pendingAction,
        isError = isError,
        createdAt = createdAt
    )

    private fun StoredChatMessage.toUi() = ChatUiMessage(
        id = id,
        isUser = isUser,
        content = content,
        imagePath = imagePath,
        traces = traces,
        citations = citations,
        pendingAction = pendingAction,
        isStreaming = false,
        isError = isError,
        createdAt = createdAt
    )

    companion object {
        fun factory(
            appContext: Context,
            settingsRepository: SettingsRepository,
            knowledgeRepository: KnowledgeRepository,
            studyRepository: StudyRepository,
            chatHistoryRepository: ChatHistoryRepository,
            agentEngine: AgenticRagEngine
        ): ViewModelProvider.Factory = object : ViewModelProvider.Factory {
            @Suppress("UNCHECKED_CAST")
            override fun <T : ViewModel> create(modelClass: Class<T>): T {
                return ChatViewModel(
                    appContext = appContext,
                    settingsRepository = settingsRepository,
                    knowledgeRepository = knowledgeRepository,
                    studyRepository = studyRepository,
                    chatHistoryRepository = chatHistoryRepository,
                    agentEngine = agentEngine
                ) as T
            }
        }
    }
}
