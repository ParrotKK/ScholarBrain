package com.scholarbrain.app.rag

import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.net.Uri
import android.util.Base64
import com.google.mlkit.vision.common.InputImage
import com.google.mlkit.vision.text.TextRecognition
import com.google.mlkit.vision.text.chinese.ChineseTextRecognizerOptions
import com.scholarbrain.app.core.model.LlmSettings
import com.scholarbrain.app.data.remote.OpenAiCompatibleClient
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.tasks.await
import kotlinx.coroutines.withContext
import java.io.ByteArrayOutputStream
import java.io.File
import java.io.FileOutputStream
import java.util.UUID
import kotlin.math.max
import kotlin.math.roundToInt

data class VisionExtractionResult(
    val text: String,
    val engineLabel: String // "多模态 API (...)" or "本地 CPU OCR"
)

class VisionImageAnalyzer(
    private val llmClient: OpenAiCompatibleClient
) {
    private val localRecognizer by lazy {
        TextRecognition.getClient(ChineseTextRecognizerOptions.Builder().build())
    }

    /**
     * Hybrid image understanding pipeline:
     * 1. Preferred: Zero-download Multimodal Vision API with optional custom user prompt.
     * 2. Automatic Fallback: Bundled ML Kit Chinese+English on-device CPU OCR.
     */
    suspend fun extractFromBitmap(
        bitmap: Bitmap,
        settings: LlmSettings,
        contextHint: String = "课程课件图片",
        customPrompt: String? = null
    ): VisionExtractionResult = withContext(Dispatchers.Default) {
        val scaled = scaleBitmapIfNeeded(bitmap, maxDim = 1536)

        // Engine 1: Cloud Multimodal Vision API (understands diagrams, formulas, tables, custom prompts!)
        if (settings.hasVisionModel) {
            val base64Jpeg = encodeBitmapToBase64Jpeg(scaled, quality = 82)
            val userInstruction = customPrompt?.trim().orEmpty()
            val prompt = if (userInstruction.isNotBlank()) {
                """
                这是一张$contextHint。请优先严格按照用户的以下指令分析这张图片，并同时提取图片中与指令相关的关键文字、公式、数据或图表结构（直接输出结构化中文结果，不要寒暄）：
                【用户指令】$userInstruction
                """.trimIndent()
            } else {
                """
                这是一张$contextHint。请精准提取其中所有可用于学习复习和知识检索的信息：
                1. 完整转录图片中的中文/英文标题、要点文字、表格与公式；
                2. 若包含架构图、流程图、曲线图或示意图，请用简洁中文准确描述其核心结构与数据结论。
                直接输出干净的纯文本/要点，不要加寒暄。
                """.trimIndent()
            }

            val apiResult = llmClient.analyzeImageWithVision(
                settings = settings,
                imageBase64Jpeg = base64Jpeg,
                prompt = prompt
            )
            val extracted = apiResult.getOrNull()
            if (!extracted.isNullOrBlank()) {
                return@withContext VisionExtractionResult(
                    text = extracted.trim(),
                    engineLabel = "多模态 API (${settings.visionModel})"
                )
            }
        }

        // Engine 2: Local On-Device CPU OCR fallback (ML Kit Chinese + Latin)
        val ocrText = runCatching {
            val inputImage = InputImage.fromBitmap(scaled, 0)
            localRecognizer.process(inputImage).await().text.trim()
        }.getOrDefault("")

        VisionExtractionResult(
            text = ocrText,
            engineLabel = if (settings.hasVisionModel) "本地 CPU OCR（视觉接口降级）" else "本地 CPU OCR"
        )
    }

    suspend fun extractFromImageBytes(
        bytes: ByteArray,
        settings: LlmSettings,
        contextHint: String = "PPT 内嵌图片",
        customPrompt: String? = null
    ): VisionExtractionResult? = withContext(Dispatchers.Default) {
        val bitmap = decodeScaledBitmap(bytes, maxDim = 1536) ?: return@withContext null
        try {
            val result = extractFromBitmap(bitmap, settings, contextHint, customPrompt)
            result.takeIf { it.text.isNotBlank() }
        } finally {
            bitmap.recycle()
        }
    }

    companion object {
        /**
         * Persists a scaled JPEG copy of a picked gallery image inside app-private storage
         * so chat bubbles and history remain viewable across restarts.
         */
        suspend fun saveChatImageCopy(context: Context, uri: Uri): String? = withContext(Dispatchers.IO) {
            runCatching {
                val bytes = context.contentResolver.openInputStream(uri)?.use { it.readBytes() }
                    ?: return@runCatching null
                val bmp = decodeScaledBitmap(bytes, maxDim = 1280) ?: return@runCatching null
                try {
                    val dir = File(context.filesDir, "chat_images").apply { mkdirs() }
                    val file = File(dir, "${UUID.randomUUID()}.jpg")
                    FileOutputStream(file).use { fos ->
                        bmp.compress(Bitmap.CompressFormat.JPEG, 86, fos)
                    }
                    file.absolutePath
                } finally {
                    bmp.recycle()
                }
            }.getOrNull()
        }

        fun decodeScaledBitmap(bytes: ByteArray, maxDim: Int = 1536): Bitmap? {
            val bounds = BitmapFactory.Options().apply { inJustDecodeBounds = true }
            BitmapFactory.decodeByteArray(bytes, 0, bytes.size, bounds)
            if (bounds.outWidth <= 0 || bounds.outHeight <= 0) return null

            var sampleSize = 1
            val longest = max(bounds.outWidth, bounds.outHeight)
            while (longest / sampleSize > maxDim * 2) {
                sampleSize *= 2
            }
            val opts = BitmapFactory.Options().apply { inSampleSize = sampleSize }
            val raw = BitmapFactory.decodeByteArray(bytes, 0, bytes.size, opts) ?: return null
            val scaled = scaleBitmapIfNeeded(raw, maxDim)
            if (scaled !== raw) raw.recycle()
            return scaled
        }

        fun scaleBitmapIfNeeded(source: Bitmap, maxDim: Int): Bitmap {
            val w = source.width
            val h = source.height
            val longest = max(w, h)
            if (longest <= maxDim) return source
            val ratio = maxDim.toFloat() / longest.toFloat()
            val targetW = (w * ratio).roundToInt().coerceAtLeast(1)
            val targetH = (h * ratio).roundToInt().coerceAtLeast(1)
            return Bitmap.createScaledBitmap(source, targetW, targetH, true)
        }

        private fun encodeBitmapToBase64Jpeg(bitmap: Bitmap, quality: Int): String {
            val baos = ByteArrayOutputStream()
            bitmap.compress(Bitmap.CompressFormat.JPEG, quality, baos)
            return Base64.encodeToString(baos.toByteArray(), Base64.NO_WRAP)
        }
    }
}
