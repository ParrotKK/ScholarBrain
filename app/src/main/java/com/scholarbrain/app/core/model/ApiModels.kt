package com.scholarbrain.app.core.model

import kotlinx.serialization.SerialName
import kotlinx.serialization.Serializable

@Serializable
data class ChatMessageDto(
    val role: String,
    val content: String
)

@Serializable
data class ResponseFormatDto(
    val type: String = "json_object"
)

@Serializable
data class ChatCompletionRequest(
    val model: String,
    val messages: List<ChatMessageDto>,
    val temperature: Double = 0.3,
    @SerialName("max_tokens")
    val maxTokens: Int? = null,
    val stream: Boolean = false,
    @SerialName("response_format")
    val responseFormat: ResponseFormatDto? = null
)

@Serializable
data class ChatCompletionResponse(
    val id: String? = null,
    val model: String? = null,
    val choices: List<ChatChoiceDto> = emptyList(),
    val usage: UsageDto? = null
)

@Serializable
data class ChatChoiceDto(
    val index: Int = 0,
    val message: ChatMessageDto? = null,
    @SerialName("finish_reason")
    val finishReason: String? = null
)

@Serializable
data class ChatCompletionChunkResponse(
    val id: String? = null,
    val choices: List<ChatChunkChoiceDto> = emptyList()
)

@Serializable
data class ChatChunkChoiceDto(
    val index: Int = 0,
    val delta: ChatDeltaDto? = null,
    @SerialName("finish_reason")
    val finishReason: String? = null
)

@Serializable
data class ChatDeltaDto(
    val role: String? = null,
    val content: String? = null
)

@Serializable
data class UsageDto(
    @SerialName("prompt_tokens")
    val promptTokens: Int = 0,
    @SerialName("completion_tokens")
    val completionTokens: Int = 0,
    @SerialName("total_tokens")
    val totalTokens: Int = 0
)

@Serializable
data class EmbeddingRequest(
    val model: String,
    val input: List<String>
)

@Serializable
data class EmbeddingResponse(
    val data: List<EmbeddingItemDto> = emptyList()
)

@Serializable
data class EmbeddingItemDto(
    val index: Int = 0,
    val embedding: List<Float> = emptyList()
)

@Serializable
data class ApiErrorEnvelope(
    val error: ApiErrorDetail? = null
)

@Serializable
data class ApiErrorDetail(
    val message: String? = null,
    val type: String? = null,
    val code: String? = null
)

data class ConnectionTestResult(
    val success: Boolean,
    val latencyMs: Long,
    val modelUsed: String,
    val replyPreview: String = "",
    val errorMessage: String = ""
)
