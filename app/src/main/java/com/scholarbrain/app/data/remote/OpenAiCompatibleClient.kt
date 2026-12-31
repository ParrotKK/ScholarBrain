package com.scholarbrain.app.data.remote

import com.scholarbrain.app.core.model.ApiErrorEnvelope
import com.scholarbrain.app.core.model.ChatCompletionChunkResponse
import com.scholarbrain.app.core.model.ChatCompletionRequest
import com.scholarbrain.app.core.model.ChatCompletionResponse
import com.scholarbrain.app.core.model.ChatMessageDto
import com.scholarbrain.app.core.model.ConnectionTestResult
import com.scholarbrain.app.core.model.EmbeddingRequest
import com.scholarbrain.app.core.model.EmbeddingResponse
import com.scholarbrain.app.core.model.LlmSettings
import com.scholarbrain.app.core.model.ResponseFormatDto
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.channels.awaitClose
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.callbackFlow
import kotlinx.coroutines.flow.flowOn
import kotlinx.coroutines.withContext
import kotlinx.serialization.encodeToString
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.buildJsonArray
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.put
import kotlinx.serialization.json.putJsonObject
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.RequestBody.Companion.toRequestBody
import java.io.IOException
import java.net.SocketTimeoutException
import java.net.UnknownHostException
import java.util.concurrent.TimeUnit

class OpenAiCompatibleClient(
    private val httpClient: OkHttpClient = defaultOkHttpClient(),
    private val json: Json = defaultJson()
) {
    companion object {
        private val JSON_MEDIA_TYPE = "application/json; charset=utf-8".toMediaType()

        fun defaultOkHttpClient(): OkHttpClient = OkHttpClient.Builder()
            .connectTimeout(20, TimeUnit.SECONDS)
            .writeTimeout(30, TimeUnit.SECONDS)
            .readTimeout(90, TimeUnit.SECONDS)
            .build()

        fun defaultJson(): Json = Json {
            ignoreUnknownKeys = true
            isLenient = true
            encodeDefaults = true
            explicitNulls = false
        }

        fun resolveEndpoint(rawBaseUrl: String, pathSuffix: String): String {
            val cleaned = rawBaseUrl.trim().trimEnd('/')
            if (cleaned.endsWith(pathSuffix)) return cleaned
            return "$cleaned/$pathSuffix"
        }
    }

    suspend fun chatCompletion(
        settings: LlmSettings,
        messages: List<ChatMessageDto>,
        useFastModel: Boolean = false,
        temperature: Double = 0.3,
        jsonMode: Boolean = false,
        maxTokens: Int? = null
    ): Result<String> = withContext(Dispatchers.IO) {
        val primaryModel = if (useFastModel) settings.effectiveFastModel else settings.chatModel
        if (settings.baseUrl.isBlank()) {
            return@withContext Result.failure(IllegalArgumentException("请先填写 API Base URL"))
        }
        if (primaryModel.isBlank()) {
            return@withContext Result.failure(IllegalArgumentException("请先填写模型名称"))
        }

        // Attempt 1: requested model + requested jsonMode
        val firstAttempt = executeSingleChatRequest(
            settings = settings,
            model = primaryModel,
            messages = messages,
            temperature = temperature,
            jsonMode = jsonMode,
            maxTokens = maxTokens
        )
        if (firstAttempt.isSuccess) return@withContext firstAttempt

        // Attempt 2: many OpenAI-compatible providers (e.g. DashScope / SiliconFlow) reject
        // response_format={"type":"json_object"} with HTTP 400; retry cleanly without jsonMode.
        if (jsonMode) {
            val plainRetry = executeSingleChatRequest(
                settings = settings,
                model = primaryModel,
                messages = messages,
                temperature = temperature,
                jsonMode = false,
                maxTokens = maxTokens
            )
            if (plainRetry.isSuccess) return@withContext plainRetry
        }

        // Attempt 3: if fastModel (e.g. qwen-turbo) fails or is unauthorized, fallback to main chatModel.
        if (useFastModel && settings.chatModel.isNotBlank() && settings.chatModel != primaryModel) {
            val mainModelRetry = executeSingleChatRequest(
                settings = settings,
                model = settings.chatModel,
                messages = messages,
                temperature = temperature,
                jsonMode = false,
                maxTokens = maxTokens
            )
            if (mainModelRetry.isSuccess) return@withContext mainModelRetry
        }

        firstAttempt
    }

    private fun executeSingleChatRequest(
        settings: LlmSettings,
        model: String,
        messages: List<ChatMessageDto>,
        temperature: Double,
        jsonMode: Boolean,
        maxTokens: Int?
    ): Result<String> = runCatching {
        val requestBodyObj = ChatCompletionRequest(
            model = model,
            messages = messages,
            temperature = temperature,
            maxTokens = maxTokens,
            stream = false,
            responseFormat = if (jsonMode) ResponseFormatDto("json_object") else null
        )
        val payload = json.encodeToString(requestBodyObj)
        val request = buildAuthorizedRequest(
            url = resolveEndpoint(settings.baseUrl, "chat/completions"),
            apiKey = settings.apiKey,
            jsonPayload = payload
        )

        httpClient.newCall(request).execute().use { response ->
            val rawBody = response.body.string()
            if (!response.isSuccessful) {
                throw IOException(formatHttpError(response.code, rawBody))
            }
            val parsed = json.decodeFromString<ChatCompletionResponse>(rawBody)
            val content = parsed.choices.firstOrNull()?.message?.content
            if (content.isNullOrBlank()) {
                throw IOException("模型返回内容为空")
            }
            content
        }
    }

    fun streamChatCompletion(
        settings: LlmSettings,
        messages: List<ChatMessageDto>,
        useFastModel: Boolean = false,
        temperature: Double = 0.4
    ): Flow<String> = callbackFlow {
        val model = if (useFastModel) settings.effectiveFastModel else settings.chatModel
        if (settings.baseUrl.isBlank() || model.isBlank()) {
            close(IllegalArgumentException("请先在设置页配置 Base URL 与模型名称"))
            return@callbackFlow
        }

        val requestBodyObj = ChatCompletionRequest(
            model = model,
            messages = messages,
            temperature = temperature,
            stream = true
        )
        val payload = json.encodeToString(requestBodyObj)
        val request = buildAuthorizedRequest(
            url = resolveEndpoint(settings.baseUrl, "chat/completions"),
            apiKey = settings.apiKey,
            jsonPayload = payload
        ).newBuilder()
            .header("Accept", "text/event-stream")
            .build()

        val call = httpClient.newCall(request)
        try {
            call.execute().use { response ->
                if (!response.isSuccessful) {
                    val errorBody = response.body.string()
                    close(IOException(formatHttpError(response.code, errorBody)))
                    return@callbackFlow
                }
                val source = response.body.source()
                while (!source.exhausted()) {
                    val line = source.readUtf8Line() ?: break
                    val trimmed = line.trim()
                    if (!trimmed.startsWith("data:")) continue
                    val data = trimmed.removePrefix("data:").trim()
                    if (data == "[DONE]") break
                    if (data.isBlank()) continue

                    val chunk = runCatching {
                        json.decodeFromString<ChatCompletionChunkResponse>(data)
                    }.getOrNull()
                    val delta = chunk?.choices?.firstOrNull()?.delta?.content
                    if (!delta.isNullOrEmpty()) {
                        trySend(delta)
                    }
                }
                close()
            }
        } catch (e: Exception) {
            close(IOException(formatNetworkException(e), e))
        }

        awaitClose {
            call.cancel()
        }
    }.flowOn(Dispatchers.IO)

    suspend fun analyzeImageWithVision(
        settings: LlmSettings,
        imageBase64Jpeg: String,
        prompt: String
    ): Result<String> = withContext(Dispatchers.IO) {
        runCatching {
            require(settings.hasVisionModel) { "未配置多模态识图模型" }
            val bodyJson = buildJsonObject {
                put("model", settings.visionModel.trim())
                put("temperature", 0.1)
                put("max_tokens", 800)
                put(
                    "messages",
                    buildJsonArray {
                        add(
                            buildJsonObject {
                                put("role", "user")
                                put(
                                    "content",
                                    buildJsonArray {
                                        add(
                                            buildJsonObject {
                                                put("type", "text")
                                                put("text", prompt)
                                            }
                                        )
                                        add(
                                            buildJsonObject {
                                                put("type", "image_url")
                                                putJsonObject("image_url") {
                                                    put("url", "data:image/jpeg;base64,$imageBase64Jpeg")
                                                }
                                            }
                                        )
                                    }
                                )
                            }
                        )
                    }
                )
            }
            val request = buildAuthorizedRequest(
                url = resolveEndpoint(settings.baseUrl, "chat/completions"),
                apiKey = settings.apiKey,
                jsonPayload = bodyJson.toString()
            )
            httpClient.newCall(request).execute().use { response ->
                val rawBody = response.body.string()
                if (!response.isSuccessful) {
                    throw IOException(formatHttpError(response.code, rawBody))
                }
                val parsed = json.decodeFromString<ChatCompletionResponse>(rawBody)
                parsed.choices.firstOrNull()?.message?.content?.trim()
                    ?.takeIf { it.isNotBlank() }
                    ?: throw IOException("识图模型返回为空")
            }
        }
    }

    suspend fun createEmbeddings(
        settings: LlmSettings,
        inputs: List<String>
    ): Result<List<FloatArray>> = withContext(Dispatchers.IO) {
        runCatching {
            require(settings.hasEmbeddingModel) { "未配置 Embedding 模型" }
            require(inputs.isNotEmpty()) { "Embedding 输入为空" }

            val requestBodyObj = EmbeddingRequest(
                model = settings.embeddingModel,
                input = inputs
            )
            val payload = json.encodeToString(requestBodyObj)
            val request = buildAuthorizedRequest(
                url = resolveEndpoint(settings.baseUrl, "embeddings"),
                apiKey = settings.apiKey,
                jsonPayload = payload
            )

            httpClient.newCall(request).execute().use { response ->
                val rawBody = response.body.string()
                if (!response.isSuccessful) {
                    throw IOException(formatHttpError(response.code, rawBody))
                }
                val parsed = json.decodeFromString<EmbeddingResponse>(rawBody)
                parsed.data
                    .sortedBy { it.index }
                    .map { item -> item.embedding.toFloatArray() }
            }
        }
    }

    suspend fun testConnection(settings: LlmSettings): ConnectionTestResult {
        val startMs = System.currentTimeMillis()
        val modelToTest = settings.chatModel.ifBlank { settings.effectiveFastModel }
        val result = chatCompletion(
            settings = settings,
            messages = listOf(
                ChatMessageDto(
                    role = "system",
                    content = "你是一个连通性测试助手，请用不超过12个字的中文回复确认已连接。"
                ),
                ChatMessageDto(
                    role = "user",
                    content = "你好，测试连通性。"
                )
            ),
            useFastModel = false,
            temperature = 0.0,
            maxTokens = 32
        )
        val latency = (System.currentTimeMillis() - startMs).coerceAtLeast(1L)
        return result.fold(
            onSuccess = { reply ->
                ConnectionTestResult(
                    success = true,
                    latencyMs = latency,
                    modelUsed = modelToTest,
                    replyPreview = reply.trim().take(80)
                )
            },
            onFailure = { throwable ->
                ConnectionTestResult(
                    success = false,
                    latencyMs = latency,
                    modelUsed = modelToTest,
                    errorMessage = formatNetworkException(throwable)
                )
            }
        )
    }

    private fun buildAuthorizedRequest(
        url: String,
        apiKey: String,
        jsonPayload: String
    ): Request {
        val builder = Request.Builder()
            .url(url)
            .header("Content-Type", "application/json")
            .post(jsonPayload.toRequestBody(JSON_MEDIA_TYPE))

        if (apiKey.isNotBlank()) {
            builder.header("Authorization", "Bearer ${apiKey.trim()}")
        }
        return builder.build()
    }

    private fun formatHttpError(code: Int, rawBody: String): String {
        val serverMsg = runCatching {
            json.decodeFromString<ApiErrorEnvelope>(rawBody).error?.message
        }.getOrNull()?.takeIf { it.isNotBlank() }

        val hint = when (code) {
            401 -> "API Key 无效或未填写"
            403 -> "无权访问该模型或区域受限"
            404 -> "Base URL 或模型名称不存在（请检查是否含 /v1）"
            429 -> "请求过于频繁或账户余额不足"
            in 500..599 -> "模型服务端暂时异常，请稍后重试"
            else -> "请求失败"
        }
        return if (serverMsg != null) {
            "HTTP $code ($hint): $serverMsg"
        } else {
            "HTTP $code: $hint"
        }
    }

    private fun formatNetworkException(e: Throwable): String = when (e) {
        is UnknownHostException -> "无法解析服务器域名，请检查网络连接或 Base URL"
        is SocketTimeoutException -> "请求超时，请检查网络连通性或代理环境"
        else -> e.message ?: "未知网络错误"
    }
}
