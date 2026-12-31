package com.scholarbrain.app

import com.scholarbrain.app.core.model.AppMode
import com.scholarbrain.app.core.model.LlmProviderPreset
import com.scholarbrain.app.core.model.LlmSettings
import com.scholarbrain.app.data.remote.OpenAiCompatibleClient
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class OpenAiCompatibleClientTest {

    @Test
    fun resolveEndpoint_handlesTrailingSlashAndExistingSuffix() {
        assertEquals(
            "https://api.deepseek.com/v1/chat/completions",
            OpenAiCompatibleClient.resolveEndpoint("https://api.deepseek.com/v1/", "chat/completions")
        )
        assertEquals(
            "https://api.deepseek.com/v1/chat/completions",
            OpenAiCompatibleClient.resolveEndpoint(
                "https://api.deepseek.com/v1/chat/completions",
                "chat/completions"
            )
        )
        assertEquals(
            "https://api.siliconflow.cn/v1/embeddings",
            OpenAiCompatibleClient.resolveEndpoint("https://api.siliconflow.cn/v1", "embeddings")
        )
    }

    @Test
    fun settings_hasOnlyThreeFocusedProvidersAndFastModelFallback() {
        assertEquals(3, LlmProviderPreset.entries.size)

        val empty = LlmSettings()
        assertFalse(empty.isConfigured)

        val configured = LlmSettings(
            providerPreset = LlmProviderPreset.DEEPSEEK,
            apiKey = "sk-test",
            chatModel = "deepseek-chat",
            fastModel = ""
        )
        assertTrue(configured.isConfigured)
        assertEquals("deepseek-chat", configured.effectiveFastModel)
        assertFalse(configured.hasVisionModel)

        val dashscope = LlmSettings(
            providerPreset = LlmProviderPreset.DASHSCOPE,
            baseUrl = LlmProviderPreset.DASHSCOPE.baseUrl,
            apiKey = "sk-qwen",
            chatModel = LlmProviderPreset.DASHSCOPE.defaultChatModel,
            visionModel = LlmProviderPreset.DASHSCOPE.defaultVisionModel
        )
        assertTrue(dashscope.hasVisionModel)
    }

    @Test
    fun appMode_defaultsToCourseAndParsesSafely() {
        assertEquals(AppMode.COURSE, LlmSettings().appMode)
        assertEquals(AppMode.COURSE, AppMode.fromName(null))
        assertEquals(AppMode.COURSE, AppMode.fromName("UNKNOWN"))
        assertEquals(AppMode.RESEARCH, AppMode.fromName("RESEARCH"))
        assertEquals(AppMode.COURSE, AppMode.fromName("COURSE"))
    }
}
