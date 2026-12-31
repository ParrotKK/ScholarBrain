package com.scholarbrain.app.data.preferences

import android.content.Context
import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.booleanPreferencesKey
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.emptyPreferences
import androidx.datastore.preferences.core.intPreferencesKey
import androidx.datastore.preferences.core.stringPreferencesKey
import androidx.datastore.preferences.preferencesDataStore
import com.scholarbrain.app.core.model.AppMode
import com.scholarbrain.app.core.model.LlmProviderPreset
import com.scholarbrain.app.core.model.LlmSettings
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.map
import java.io.IOException

private val Context.settingsDataStore: DataStore<Preferences> by preferencesDataStore(
    name = "scholar_brain_settings"
)

class SettingsRepository(private val context: Context) {

    private object Keys {
        val APP_MODE = stringPreferencesKey("app_mode")
        val PROVIDER_PRESET = stringPreferencesKey("provider_preset")
        val BASE_URL = stringPreferencesKey("base_url")
        val API_KEY = stringPreferencesKey("api_key")
        val CHAT_MODEL = stringPreferencesKey("chat_model")
        val FAST_MODEL = stringPreferencesKey("fast_model")
        val VISION_MODEL = stringPreferencesKey("vision_model")
        val EMBEDDING_MODEL = stringPreferencesKey("embedding_model")
        val TAVILY_API_KEY = stringPreferencesKey("tavily_api_key")
        val MAX_SELF_RAG_RETRIES = intPreferencesKey("max_self_rag_retries")
        val BRIEFING_TOPICS = stringPreferencesKey("briefing_topics")
        val DAILY_BRIEFING_ENABLED = booleanPreferencesKey("daily_briefing_enabled")
    }

    val settingsFlow: Flow<LlmSettings> = context.settingsDataStore.data
        .catch { exception ->
            if (exception is IOException) {
                emit(emptyPreferences())
            } else {
                throw exception
            }
        }
        .map { prefs ->
            val preset = LlmProviderPreset.fromName(prefs[Keys.PROVIDER_PRESET])
            LlmSettings(
                appMode = AppMode.fromName(prefs[Keys.APP_MODE]),
                providerPreset = preset,
                baseUrl = prefs[Keys.BASE_URL] ?: preset.baseUrl,
                apiKey = prefs[Keys.API_KEY] ?: "",
                chatModel = prefs[Keys.CHAT_MODEL] ?: preset.defaultChatModel,
                fastModel = prefs[Keys.FAST_MODEL] ?: preset.defaultFastModel,
                visionModel = prefs[Keys.VISION_MODEL] ?: preset.defaultVisionModel,
                embeddingModel = prefs[Keys.EMBEDDING_MODEL] ?: preset.defaultEmbeddingModel,
                tavilyApiKey = prefs[Keys.TAVILY_API_KEY] ?: "",
                maxSelfRagRetries = (prefs[Keys.MAX_SELF_RAG_RETRIES] ?: 2).coerceIn(1, 3),
                briefingTopics = prefs[Keys.BRIEFING_TOPICS]
                    ?.trim()
                    ?.takeIf { raw ->
                        raw.isNotBlank() &&
                            !raw.equals("Agentic RAG, Large Language Models, Retrieval Augmented Generation", ignoreCase = true) &&
                            !raw.equals("Agentic RAG, Large Language Models", ignoreCase = true) &&
                            !raw.equals("Agentic RAG, LLM", ignoreCase = true)
                    }
                    ?: "World Models, Video Generation, Embodied AI",
                dailyBriefingEnabled = prefs[Keys.DAILY_BRIEFING_ENABLED] ?: false
            )
        }

    suspend fun getCurrentSettings(): LlmSettings = settingsFlow.first()

    suspend fun saveSettings(settings: LlmSettings) {
        context.settingsDataStore.edit { prefs ->
            prefs[Keys.APP_MODE] = settings.appMode.name
            prefs[Keys.PROVIDER_PRESET] = settings.providerPreset.name
            prefs[Keys.BASE_URL] = settings.baseUrl.trim()
            prefs[Keys.API_KEY] = settings.apiKey.trim()
            prefs[Keys.CHAT_MODEL] = settings.chatModel.trim()
            prefs[Keys.FAST_MODEL] = settings.fastModel.trim()
            prefs[Keys.VISION_MODEL] = settings.visionModel.trim()
            prefs[Keys.EMBEDDING_MODEL] = settings.embeddingModel.trim()
            prefs[Keys.TAVILY_API_KEY] = settings.tavilyApiKey.trim()
            prefs[Keys.MAX_SELF_RAG_RETRIES] = settings.maxSelfRagRetries.coerceIn(1, 3)
            prefs[Keys.BRIEFING_TOPICS] = settings.briefingTopics.trim()
            prefs[Keys.DAILY_BRIEFING_ENABLED] = settings.dailyBriefingEnabled
        }
    }

    suspend fun setAppMode(mode: AppMode) {
        context.settingsDataStore.edit { prefs ->
            prefs[Keys.APP_MODE] = mode.name
        }
    }
}
