package com.scholarbrain.app.ui.settings

import android.content.Context
import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.viewModelScope
import com.scholarbrain.app.core.model.AppMode
import com.scholarbrain.app.core.model.ConnectionTestResult
import com.scholarbrain.app.core.model.LearningBriefing
import com.scholarbrain.app.core.model.LlmProviderPreset
import com.scholarbrain.app.core.model.LlmSettings
import com.scholarbrain.app.data.preferences.SettingsRepository
import com.scholarbrain.app.data.remote.OpenAiCompatibleClient
import com.scholarbrain.app.data.repository.BriefingRepository
import com.scholarbrain.app.tools.BriefingGenerator
import com.scholarbrain.app.tools.BriefingScheduler
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

data class SettingsUiState(
    val draft: LlmSettings = LlmSettings(),
    val isLoaded: Boolean = false,
    val isSaving: Boolean = false,
    val savedBannerMessage: String? = null,
    val isTestingConnection: Boolean = false,
    val testResult: ConnectionTestResult? = null,
    val briefings: List<LearningBriefing> = emptyList(),
    val isGeneratingBriefing: Boolean = false,
    val briefingBanner: String? = null,
    val selectedBriefing: LearningBriefing? = null
)

class SettingsViewModel(
    private val appContext: Context,
    private val settingsRepository: SettingsRepository,
    private val llmClient: OpenAiCompatibleClient,
    private val briefingRepository: BriefingRepository,
    private val briefingGenerator: BriefingGenerator
) : ViewModel() {

    private val _uiState = MutableStateFlow(SettingsUiState())
    val uiState: StateFlow<SettingsUiState> = _uiState.asStateFlow()

    init {
        viewModelScope.launch {
            settingsRepository.settingsFlow.collect { stored ->
                _uiState.update { current ->
                    if (!current.isLoaded) {
                        current.copy(draft = stored, isLoaded = true)
                    } else {
                        current.copy(draft = current.draft.copy(appMode = stored.appMode))
                    }
                }
            }
        }
        viewModelScope.launch {
            briefingRepository.refreshBriefings()
            briefingRepository.briefings.collect { list ->
                _uiState.update { it.copy(briefings = list) }
            }
        }
    }

    fun selectPreset(preset: LlmProviderPreset) {
        _uiState.update { state ->
            state.copy(
                draft = state.draft.copy(
                    providerPreset = preset,
                    baseUrl = preset.baseUrl,
                    chatModel = preset.defaultChatModel,
                    fastModel = preset.defaultFastModel,
                    visionModel = preset.defaultVisionModel,
                    embeddingModel = preset.defaultEmbeddingModel
                ),
                savedBannerMessage = null,
                testResult = null
            )
        }
    }

    fun updateBaseUrl(value: String) = updateDraft { it.copy(baseUrl = value) }
    fun updateApiKey(value: String) = updateDraft { it.copy(apiKey = value) }
    fun updateChatModel(value: String) = updateDraft { it.copy(chatModel = value) }
    fun updateFastModel(value: String) = updateDraft { it.copy(fastModel = value) }
    fun updateVisionModel(value: String) = updateDraft { it.copy(visionModel = value) }
    fun updateEmbeddingModel(value: String) = updateDraft { it.copy(embeddingModel = value) }
    fun updateTavilyApiKey(value: String) = updateDraft { it.copy(tavilyApiKey = value) }
    fun updateMaxRetries(value: Int) = updateDraft { it.copy(maxSelfRagRetries = value.coerceIn(1, 3)) }
    fun updateBriefingTopics(value: String) = updateDraft { it.copy(briefingTopics = value) }

    fun setAppMode(mode: AppMode) {
        _uiState.update { it.copy(draft = it.draft.copy(appMode = mode), briefingBanner = null) }
        viewModelScope.launch {
            settingsRepository.setAppMode(mode)
        }
    }

    fun toggleDailyBriefing(enabled: Boolean) {
        val updated = _uiState.value.draft.copy(dailyBriefingEnabled = enabled)
        _uiState.update { it.copy(draft = updated) }
        viewModelScope.launch {
            settingsRepository.saveSettings(updated)
            BriefingScheduler.setDailyScheduleEnabled(appContext, enabled)
            _uiState.update {
                it.copy(
                    briefingBanner = if (enabled) {
                        "已开启 WorkManager 每日定时后台简报（联网时每 24 小时自动推送）"
                    } else {
                        "已关闭每日定时简报任务"
                    }
                )
            }
        }
    }

    fun generateBriefingNow() {
        if (_uiState.value.isGeneratingBriefing) return
        val currentDraft = _uiState.value.draft
        val isResearch = currentDraft.appMode == AppMode.RESEARCH
        viewModelScope.launch {
            _uiState.update {
                it.copy(
                    isGeneratingBriefing = true,
                    briefingBanner = if (isResearch) {
                        "正在汇总组会待办并抓取 arXiv 前沿论文…"
                    } else {
                        "正在汇总课程 DDL、待复习闪卡与每日一练…"
                    }
                )
            }
            settingsRepository.saveSettings(currentDraft)
            val result = briefingGenerator.generateAndNotify(currentDraft)
            result.fold(
                onSuccess = { gen ->
                    val notifText = if (gen.notificationPosted) {
                        "已推送至安卓系统通知栏"
                    } else {
                        "已保存到下方列表（如需顶部通知请允许通知权限）"
                    }
                    val countDesc = if (isResearch) {
                        "抓取 ${gen.briefing.paperCount} 篇 arXiv 论文"
                    } else {
                        "关联 ${gen.briefing.paperCount} 份课程资料"
                    }
                    _uiState.update {
                        it.copy(
                            isGeneratingBriefing = false,
                            briefingBanner = "早报生成完成（$countDesc）· $notifText",
                            selectedBriefing = gen.briefing
                        )
                    }
                },
                onFailure = { err ->
                    _uiState.update {
                        it.copy(
                            isGeneratingBriefing = false,
                            briefingBanner = "生成简报失败：${err.message ?: "请检查网络"}"
                        )
                    }
                }
            )
        }
    }

    fun openBriefing(briefing: LearningBriefing) {
        _uiState.update { it.copy(selectedBriefing = briefing) }
    }

    fun closeBriefing() {
        _uiState.update { it.copy(selectedBriefing = null) }
    }

    fun deleteBriefing(id: String) {
        viewModelScope.launch {
            briefingRepository.deleteBriefing(id)
            _uiState.update {
                it.copy(selectedBriefing = if (it.selectedBriefing?.id == id) null else it.selectedBriefing)
            }
        }
    }

    private fun updateDraft(transform: (LlmSettings) -> LlmSettings) {
        _uiState.update { state ->
            state.copy(
                draft = transform(state.draft),
                savedBannerMessage = null
            )
        }
    }

    fun saveSettings() {
        val toSave = _uiState.value.draft
        viewModelScope.launch {
            _uiState.update { it.copy(isSaving = true, savedBannerMessage = null) }
            settingsRepository.saveSettings(toSave)
            _uiState.update {
                it.copy(
                    isSaving = false,
                    savedBannerMessage = "配置已保存到本地 DataStore"
                )
            }
        }
    }

    fun testConnection() {
        val currentDraft = _uiState.value.draft
        viewModelScope.launch {
            _uiState.update {
                it.copy(
                    isTestingConnection = true,
                    testResult = null,
                    savedBannerMessage = null
                )
            }
            settingsRepository.saveSettings(currentDraft)
            val result = llmClient.testConnection(currentDraft)
            _uiState.update {
                it.copy(
                    isTestingConnection = false,
                    testResult = result
                )
            }
        }
    }

    companion object {
        fun factory(
            appContext: Context,
            settingsRepository: SettingsRepository,
            llmClient: OpenAiCompatibleClient,
            briefingRepository: BriefingRepository,
            briefingGenerator: BriefingGenerator
        ): ViewModelProvider.Factory = object : ViewModelProvider.Factory {
            @Suppress("UNCHECKED_CAST")
            override fun <T : ViewModel> create(modelClass: Class<T>): T {
                return SettingsViewModel(
                    appContext = appContext,
                    settingsRepository = settingsRepository,
                    llmClient = llmClient,
                    briefingRepository = briefingRepository,
                    briefingGenerator = briefingGenerator
                ) as T
            }
        }
    }
}
