package com.scholarbrain.app.ui.knowledge

import android.net.Uri
import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.viewModelScope
import com.scholarbrain.app.core.model.AppMode
import com.scholarbrain.app.core.model.DocumentChunk
import com.scholarbrain.app.core.model.KnowledgeDocument
import com.scholarbrain.app.core.model.RetrievedChunk
import com.scholarbrain.app.data.preferences.SettingsRepository
import com.scholarbrain.app.data.repository.KnowledgeRepository
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

data class KnowledgeUiState(
    val appMode: AppMode = AppMode.COURSE,
    val documents: List<KnowledgeDocument> = emptyList(),
    val isImporting: Boolean = false,
    val statusBanner: String? = null,
    val isErrorBanner: Boolean = false,
    val debugQuery: String = "",
    val isSearching: Boolean = false,
    val searchResults: List<RetrievedChunk> = emptyList(),
    val hasSearched: Boolean = false,
    val inspectingDoc: KnowledgeDocument? = null,
    val inspectingChunks: List<DocumentChunk> = emptyList()
)

class KnowledgeViewModel(
    private val knowledgeRepository: KnowledgeRepository,
    private val settingsRepository: SettingsRepository
) : ViewModel() {

    private val _uiState = MutableStateFlow(KnowledgeUiState())
    val uiState: StateFlow<KnowledgeUiState> = _uiState.asStateFlow()

    init {
        viewModelScope.launch {
            knowledgeRepository.refreshDocuments()
        }
        viewModelScope.launch {
            combine(
                settingsRepository.settingsFlow,
                knowledgeRepository.documents
            ) { s, allDocs ->
                s.appMode to allDocs.filter { it.appMode == s.appMode }
            }.collect { (mode, modeDocs) ->
                _uiState.update { state ->
                    val modeChanged = state.appMode != mode
                    state.copy(
                        appMode = mode,
                        documents = modeDocs,
                        searchResults = if (modeChanged) emptyList() else state.searchResults,
                        hasSearched = if (modeChanged) false else state.hasSearched,
                        debugQuery = if (modeChanged) "" else state.debugQuery
                    )
                }
            }
        }
    }

    fun setAppMode(mode: AppMode) {
        viewModelScope.launch {
            settingsRepository.setAppMode(mode)
        }
    }

    fun importDocument(uri: Uri, customVisionPrompt: String? = null) {
        viewModelScope.launch {
            val importingMsg = if (!customVisionPrompt.isNullOrBlank()) {
                "正在按自定义指令识图并入库..."
            } else if (_uiState.value.appMode == AppMode.RESEARCH) {
                "正在解析并切分论文文献..."
            } else {
                "正在解析并切分课件文档..."
            }
            _uiState.update { it.copy(isImporting = true, statusBanner = importingMsg, isErrorBanner = false) }
            val settings = settingsRepository.getCurrentSettings()
            val result = knowledgeRepository.importFromUri(uri, settings, customVisionPrompt)
            result.fold(
                onSuccess = { report ->
                    _uiState.update {
                        it.copy(
                            isImporting = false,
                            statusBanner = "已导入《${report.document.title}》（${report.document.pageCount}页 / ${report.document.chunkCount}切片）· ${report.embeddingNote}",
                            isErrorBanner = false
                        )
                    }
                },
                onFailure = { error ->
                    _uiState.update {
                        it.copy(
                            isImporting = false,
                            statusBanner = "导入失败：${error.message ?: "未知错误"}",
                            isErrorBanner = true
                        )
                    }
                }
            )
        }
    }

    fun loadSampleLibrary() {
        viewModelScope.launch {
            val mode = _uiState.value.appMode
            val label = if (mode == AppMode.RESEARCH) "内置示例论文库" else "内置示例课件库"
            _uiState.update { it.copy(isImporting = true, statusBanner = "正在恢复$label...", isErrorBanner = false) }
            val result = knowledgeRepository.loadSampleLibrary(mode)
            result.fold(
                onSuccess = { added ->
                    val msg = if (added > 0) {
                        "已恢复 $added 份$label"
                    } else {
                        "内置$label 已完整存在"
                    }
                    _uiState.update { it.copy(isImporting = false, statusBanner = msg, isErrorBanner = false) }
                },
                onFailure = { err ->
                    _uiState.update {
                        it.copy(
                            isImporting = false,
                            statusBanner = "载入失败：${err.message}",
                            isErrorBanner = true
                        )
                    }
                }
            )
        }
    }

    fun deleteDocument(docId: String) {
        viewModelScope.launch {
            knowledgeRepository.deleteDocument(docId)
            _uiState.update {
                it.copy(
                    statusBanner = "已从本地知识库移除该文档",
                    isErrorBanner = false,
                    inspectingDoc = if (it.inspectingDoc?.id == docId) null else it.inspectingDoc
                )
            }
        }
    }

    fun inspectDocument(doc: KnowledgeDocument) {
        viewModelScope.launch {
            val chunks = knowledgeRepository.getChunksForDocument(doc.id)
            _uiState.update { it.copy(inspectingDoc = doc, inspectingChunks = chunks) }
        }
    }

    fun dismissInspector() {
        _uiState.update { it.copy(inspectingDoc = null, inspectingChunks = emptyList()) }
    }

    fun updateDebugQuery(query: String) {
        _uiState.update { it.copy(debugQuery = query) }
    }

    fun runDebugSearch() {
        val q = _uiState.value.debugQuery.trim()
        if (q.isBlank()) return
        viewModelScope.launch {
            _uiState.update { it.copy(isSearching = true, hasSearched = true) }
            val settings = settingsRepository.getCurrentSettings()
            val hits = knowledgeRepository.hybridSearch(q, settings, topK = 5)
            _uiState.update { it.copy(isSearching = false, searchResults = hits) }
        }
    }

    fun clearDebugSearch() {
        _uiState.update { it.copy(debugQuery = "", searchResults = emptyList(), hasSearched = false) }
    }

    companion object {
        fun factory(
            knowledgeRepository: KnowledgeRepository,
            settingsRepository: SettingsRepository
        ): ViewModelProvider.Factory = object : ViewModelProvider.Factory {
            @Suppress("UNCHECKED_CAST")
            override fun <T : ViewModel> create(modelClass: Class<T>): T {
                return KnowledgeViewModel(knowledgeRepository, settingsRepository) as T
            }
        }
    }
}
