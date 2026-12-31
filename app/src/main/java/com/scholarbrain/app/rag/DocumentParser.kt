package com.scholarbrain.app.rag

import android.content.Context
import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.pdf.PdfRenderer
import android.net.Uri
import android.provider.OpenableColumns
import com.scholarbrain.app.core.model.LlmSettings
import com.tom_roush.pdfbox.pdmodel.PDDocument
import com.tom_roush.pdfbox.text.PDFTextStripper
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.BufferedReader
import java.io.InputStreamReader

data class ParsedPage(
    val pageNumber: Int,
    val text: String
)

data class ParsedDocument(
    val title: String,
    val sourceType: String, // PDF, PPTX, IMG, MD, TXT, SAMPLE
    val pages: List<ParsedPage>,
    val totalChars: Int,
    val visionNote: String = ""
)

object DocumentChunker {
    data class RawChunk(
        val pageNumber: Int,
        val chunkIndex: Int,
        val content: String
    )

    fun chunkPages(
        pages: List<ParsedPage>,
        maxChunkChars: Int = 420,
        overlapChars: Int = 80
    ): List<RawChunk> {
        val result = mutableListOf<RawChunk>()
        var globalIndex = 0

        for (page in pages) {
            val cleaned = page.text
                .replace("\r\n", "\n")
                .replace(Regex("[ \t]+"), " ")
                .replace(Regex("\n{3,}"), "\n\n")
                .trim()
            if (cleaned.isBlank()) continue

            val paragraphs = cleaned.split(Regex("\n\n+"))
                .map { it.trim() }
                .filter { it.isNotBlank() }

            val buffer = StringBuilder()
            for (para in paragraphs) {
                if (para.length > maxChunkChars) {
                    if (buffer.isNotEmpty()) {
                        result.add(RawChunk(page.pageNumber, globalIndex++, buffer.toString().trim()))
                        buffer.clear()
                    }
                    val sliced = sliceLongText(para, maxChunkChars, overlapChars)
                    for (piece in sliced) {
                        result.add(RawChunk(page.pageNumber, globalIndex++, piece))
                    }
                } else if (buffer.length + para.length + 2 <= maxChunkChars) {
                    if (buffer.isNotEmpty()) buffer.append("\n\n")
                    buffer.append(para)
                } else {
                    if (buffer.isNotEmpty()) {
                        val finalized = buffer.toString().trim()
                        result.add(RawChunk(page.pageNumber, globalIndex++, finalized))
                        val tail = finalized.takeLast(overlapChars.coerceAtMost(finalized.length))
                        buffer.clear()
                        if (tail.length + para.length + 2 <= maxChunkChars) {
                            buffer.append(tail).append("\n\n").append(para)
                        } else {
                            buffer.append(para)
                        }
                    } else {
                        buffer.append(para)
                    }
                }
            }
            if (buffer.isNotEmpty()) {
                result.add(RawChunk(page.pageNumber, globalIndex++, buffer.toString().trim()))
            }
        }
        return result
    }

    private fun sliceLongText(text: String, maxLen: Int, overlap: Int): List<String> {
        val pieces = mutableListOf<String>()
        var start = 0
        val stepMin = (maxLen - overlap).coerceAtLeast(60)
        while (start < text.length) {
            var end = (start + maxLen).coerceAtMost(text.length)
            if (end < text.length) {
                val boundary = findNaturalBoundary(text, start + (maxLen * 0.6).toInt(), end)
                if (boundary > start) end = boundary
            }
            val piece = text.substring(start, end).trim()
            if (piece.isNotBlank()) pieces.add(piece)
            if (end >= text.length) break
            start = (end - overlap).coerceAtLeast(start + stepMin / 2)
        }
        return pieces
    }

    private fun findNaturalBoundary(text: String, minPos: Int, maxPos: Int): Int {
        val delimiters = charArrayOf('。', '！', '？', '\n', '.', '!', '?', '；', ';')
        for (i in maxPos - 1 downTo minPos.coerceAtLeast(0)) {
            if (text[i] in delimiters) return i + 1
        }
        return maxPos
    }
}

class DocumentParser(
    private val context: Context,
    private val visionAnalyzer: VisionImageAnalyzer
) {

    suspend fun parseUri(
        uri: Uri,
        settings: LlmSettings,
        customVisionPrompt: String? = null
    ): Result<ParsedDocument> = withContext(Dispatchers.IO) {
        runCatching {
            val fileName = resolveFileName(uri)
            val mimeType = context.contentResolver.getType(uri).orEmpty().lowercase()
            val ext = fileName.substringAfterLast('.', "").lowercase()

            when {
                ext == "pptx" || mimeType.contains("presentationml") -> {
                    context.contentResolver.openInputStream(uri)?.use { stream ->
                        PptxParser.parsePptxStream(
                            inputStream = stream,
                            title = fileName,
                            settings = settings,
                            visionAnalyzer = visionAnalyzer
                        )
                    } ?: error("无法读取所选 PPTX 文件")
                }
                ext == "ppt" || mimeType == "application/vnd.ms-powerpoint" -> {
                    error("暂不支持旧版 .ppt 格式，请另存为 .pptx 或 .pdf 后导入")
                }
                ext == "pdf" || mimeType.contains("pdf") -> {
                    parsePdfWithVisionFallback(uri, fileName, settings)
                }
                ext in setOf("png", "jpg", "jpeg", "webp") || mimeType.startsWith("image/") -> {
                    parseImageDocument(uri, fileName, settings, customVisionPrompt)
                }
                else -> {
                    val sourceType = if (ext == "md") "MD" else "TXT"
                    parseTextDocument(uri, fileName, sourceType)
                }
            }
        }
    }

    private suspend fun parsePdfWithVisionFallback(
        uri: Uri,
        title: String,
        settings: LlmSettings
    ): ParsedDocument {
        val rawPagesText = mutableListOf<Pair<Int, String>>()
        context.contentResolver.openInputStream(uri)?.use { stream ->
            PDDocument.load(stream).use { doc ->
                val stripper = PDFTextStripper()
                for (page in 1..doc.numberOfPages) {
                    stripper.startPage = page
                    stripper.endPage = page
                    rawPagesText.add(page to stripper.getText(doc).trim())
                }
            }
        } ?: error("无法读取所选 PDF 文件")

        // Identify scanned / image-heavy pages (< 40 selectable chars)
        val imagePageIndices = rawPagesText
            .filter { (_, text) -> text.length < 40 }
            .map { (pageNum, _) -> pageNum }
            .take(15)

        val visionByPage = mutableMapOf<Int, String>()
        val enginesUsed = linkedSetOf<String>()

        if (imagePageIndices.isNotEmpty()) {
            runCatching {
                context.contentResolver.openFileDescriptor(uri, "r")?.use { pfd ->
                    PdfRenderer(pfd).use { renderer ->
                        for (pageNum in imagePageIndices) {
                            val idx = pageNum - 1
                            if (idx !in 0 until renderer.pageCount) continue
                            renderer.openPage(idx).use { pdfPage ->
                                val scale = (1440f / maxOf(pdfPage.width, pdfPage.height).coerceAtLeast(1))
                                    .coerceIn(1.0f, 2.5f)
                                val bmpW = (pdfPage.width * scale).toInt().coerceAtLeast(1)
                                val bmpH = (pdfPage.height * scale).toInt().coerceAtLeast(1)
                                val bitmap = Bitmap.createBitmap(bmpW, bmpH, Bitmap.Config.ARGB_8888)
                                try {
                                    Canvas(bitmap).drawColor(Color.WHITE)
                                    pdfPage.render(bitmap, null, null, PdfRenderer.Page.RENDER_MODE_FOR_DISPLAY)
                                    val res = visionAnalyzer.extractFromBitmap(
                                        bitmap = bitmap,
                                        settings = settings,
                                        contextHint = "PDF 第 $pageNum 页扫描课件"
                                    )
                                    if (res.text.isNotBlank()) {
                                        visionByPage[pageNum] = res.text
                                        enginesUsed.add(res.engineLabel)
                                    }
                                } finally {
                                    bitmap.recycle()
                                }
                            }
                        }
                    }
                }
            }
        }

        val pages = mutableListOf<ParsedPage>()
        var totalChars = 0
        for ((pageNum, selectableText) in rawPagesText) {
            val ocrText = visionByPage[pageNum].orEmpty()
            val merged = when {
                selectableText.isNotBlank() && ocrText.isNotBlank() -> "$selectableText\n\n[图像识别]\n$ocrText"
                selectableText.isNotBlank() -> selectableText
                ocrText.isNotBlank() -> ocrText
                else -> ""
            }
            if (merged.isNotBlank()) {
                pages.add(ParsedPage(pageNumber = pageNum, text = merged))
                totalChars += merged.length
            }
        }

        require(pages.isNotEmpty()) { "PDF 未能识别出文本内容" }
        val visionNote = if (visionByPage.isNotEmpty()) {
            "扫描页识图 ${visionByPage.size} 页（${enginesUsed.joinToString("/")}）"
        } else {
            ""
        }
        return ParsedDocument(
            title = title,
            sourceType = "PDF",
            pages = pages,
            totalChars = totalChars,
            visionNote = visionNote
        )
    }

    private suspend fun parseImageDocument(
        uri: Uri,
        title: String,
        settings: LlmSettings,
        customVisionPrompt: String? = null
    ): ParsedDocument {
        val bytes = context.contentResolver.openInputStream(uri)?.use { it.readBytes() }
            ?: error("无法读取图片文件")
        val extracted = visionAnalyzer.extractFromImageBytes(
            bytes = bytes,
            settings = settings,
            contextHint = "课程拍照/论文图表图片",
            customPrompt = customVisionPrompt
        ) ?: error("图片未能识别出有效文字或图示内容")

        return ParsedDocument(
            title = title,
            sourceType = "IMG",
            pages = listOf(ParsedPage(pageNumber = 1, text = extracted.text)),
            totalChars = extracted.text.length,
            visionNote = "识图方式：${extracted.engineLabel}"
        )
    }

    private fun parseTextDocument(uri: Uri, title: String, sourceType: String): ParsedDocument {
        val fullText = context.contentResolver.openInputStream(uri)?.use { stream ->
            BufferedReader(InputStreamReader(stream, Charsets.UTF_8)).readText()
        } ?: error("无法读取文件内容")

        require(fullText.isNotBlank()) { "文件内容为空" }
        return parseRawMarkdown(title = title, sourceType = sourceType, rawText = fullText)
    }

    companion object {
        fun parseRawMarkdown(title: String, sourceType: String, rawText: String): ParsedDocument {
            val sections = rawText.split(Regex("(?=^#{1,2}\\s)", RegexOption.MULTILINE))
                .map { it.trim() }
                .filter { it.isNotBlank() }

            val pages = if (sections.size >= 2) {
                sections.mapIndexed { idx, content -> ParsedPage(pageNumber = idx + 1, text = content) }
            } else {
                listOf(ParsedPage(pageNumber = 1, text = rawText.trim()))
            }

            return ParsedDocument(
                title = title,
                sourceType = sourceType,
                pages = pages,
                totalChars = rawText.length
            )
        }
    }

    private fun resolveFileName(uri: Uri): String {
        context.contentResolver.query(uri, arrayOf(OpenableColumns.DISPLAY_NAME), null, null, null)
            ?.use { cursor ->
                if (cursor.moveToFirst()) {
                    val idx = cursor.getColumnIndex(OpenableColumns.DISPLAY_NAME)
                    if (idx >= 0) {
                        val name = cursor.getString(idx)
                        if (!name.isNullOrBlank()) return name
                    }
                }
            }
        return uri.lastPathSegment?.substringAfterLast('/') ?: "未命名文档.txt"
    }
}
