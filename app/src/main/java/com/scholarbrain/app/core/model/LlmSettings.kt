package com.scholarbrain.app.core.model

enum class AppMode(
    val displayName: String,
    val shortLabel: String
) {
    COURSE("课程模式", "课程"),
    RESEARCH("科研模式", "科研");

    companion object {
        fun fromName(name: String?): AppMode =
            entries.firstOrNull { it.name == name } ?: COURSE
    }
}

enum class LlmProviderPreset(
    val displayName: String,
    val baseUrl: String,
    val defaultChatModel: String,
    val defaultFastModel: String,
    val defaultVisionModel: String,
    val defaultEmbeddingModel: String
) {
    DEEPSEEK(
        displayName = "DeepSeek",
        baseUrl = "https://api.deepseek.com/v1",
        defaultChatModel = "deepseek-chat",
        defaultFastModel = "deepseek-chat",
        defaultVisionModel = "",
        defaultEmbeddingModel = ""
    ),
    DASHSCOPE(
        displayName = "阿里云百炼",
        baseUrl = "https://dashscope.aliyuncs.com/compatible-mode/v1",
        defaultChatModel = "qwen-plus",
        defaultFastModel = "qwen-turbo",
        defaultVisionModel = "qwen-vl-plus",
        defaultEmbeddingModel = "text-embedding-v3"
    ),
    SILICONFLOW(
        displayName = "硅基流动",
        baseUrl = "https://api.siliconflow.cn/v1",
        defaultChatModel = "Qwen/Qwen2.5-72B-Instruct",
        defaultFastModel = "Qwen/Qwen2.5-7B-Instruct",
        defaultVisionModel = "Qwen/Qwen2.5-VL-7B-Instruct",
        defaultEmbeddingModel = "BAAI/bge-m3"
    );

    companion object {
        fun fromName(name: String?): LlmProviderPreset =
            entries.firstOrNull { it.name == name } ?: DEEPSEEK
    }
}

data class LlmSettings(
    val appMode: AppMode = AppMode.COURSE,
    val providerPreset: LlmProviderPreset = LlmProviderPreset.DEEPSEEK,
    val baseUrl: String = LlmProviderPreset.DEEPSEEK.baseUrl,
    val apiKey: String = "",
    val chatModel: String = LlmProviderPreset.DEEPSEEK.defaultChatModel,
    val fastModel: String = LlmProviderPreset.DEEPSEEK.defaultFastModel,
    val visionModel: String = LlmProviderPreset.DEEPSEEK.defaultVisionModel,
    val embeddingModel: String = LlmProviderPreset.DEEPSEEK.defaultEmbeddingModel,
    val tavilyApiKey: String = "",
    val maxSelfRagRetries: Int = 2,
    val briefingTopics: String = "World Models, Video Generation, Embodied AI",
    val dailyBriefingEnabled: Boolean = false
) {
    val isConfigured: Boolean
        get() = baseUrl.isNotBlank() && chatModel.isNotBlank() && apiKey.isNotBlank()

    val effectiveFastModel: String
        get() = fastModel.ifBlank { chatModel }

    val hasVisionModel: Boolean
        get() = isConfigured && visionModel.isNotBlank()

    val hasEmbeddingModel: Boolean
        get() = embeddingModel.isNotBlank()

    val hasTavilyKey: Boolean
        get() = tavilyApiKey.isNotBlank()
}
