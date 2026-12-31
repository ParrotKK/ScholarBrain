package com.scholarbrain.app.rag

import com.scholarbrain.app.core.model.LlmSettings
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.InputStream
import java.util.zip.ZipInputStream

/**
 * Pure-Kotlin zero-bloat PPTX parser:
 * - Extracts text per slide (ppt/slides/slideN.xml) in numeric slide order
 * - Extracts speaker notes (ppt/notesSlides/notesSlideN.xml)
 * - Links embedded slide images (ppt/media) and runs Vision API / CPU OCR
 */
object PptxParser {

    private val SLIDE_REGEX = Regex("^ppt/slides/slide(\\d+)\\.xml$")
    private val NOTES_REGEX = Regex("^ppt/notesSlides/notesSlide(\\d+)\\.xml$")
    private val RELS_REGEX = Regex("^ppt/slides/_rels/slide(\\d+)\\.xml\\.rels$")
    private val SUPPORTED_IMAGE_EXT = setOf("png", "jpg", "jpeg", "webp")

    data class PptxRawArchive(
        val slideXmlByNumber: Map<Int, String>,
        val notesXmlByNumber: Map<Int, String>,
        val relsXmlByNumber: Map<Int, String>,
        val mediaBytesByPath: Map<String, ByteArray>
    )

    suspend fun parsePptxStream(
        inputStream: InputStream,
        title: String,
        settings: LlmSettings,
        visionAnalyzer: VisionImageAnalyzer? = null,
        maxImagesToAnalyze: Int = 12
    ): ParsedDocument = withContext(Dispatchers.IO) {
        val archive = readZipArchive(inputStream)
        val slideNumbers = archive.slideXmlByNumber.keys.sorted()
        require(slideNumbers.isNotEmpty()) { "未在 PPTX 中解析到有效幻灯片内容" }

        val pages = mutableListOf<ParsedPage>()
        var totalChars = 0
        var analyzedImageCount = 0
        val engineLabels = linkedSetOf<String>()

        for (slideNum in slideNumbers) {
            val slideXml = archive.slideXmlByNumber[slideNum].orEmpty()
            val slideText = extractParagraphTextFromXml(slideXml)
            val notesText = archive.notesXmlByNumber[slideNum]?.let { extractParagraphTextFromXml(it) }.orEmpty()

            val imageDescriptions = mutableListOf<String>()
            if (visionAnalyzer != null && analyzedImageCount < maxImagesToAnalyze) {
                val relsXml = archive.relsXmlByNumber[slideNum]
                if (!relsXml.isNullOrBlank()) {
                    val mediaPaths = extractImageTargetsFromRels(relsXml)
                    for (mediaPath in mediaPaths) {
                        if (analyzedImageCount >= maxImagesToAnalyze) break
                        val imgBytes = archive.mediaBytesByPath[mediaPath] ?: continue
                        // Skip tiny decorative icons (< 8 KB) to focus on real slide content / diagrams
                        if (imgBytes.size < 8 * 1024) continue
                        val extracted = visionAnalyzer.extractFromImageBytes(
                            bytes = imgBytes,
                            settings = settings,
                            contextHint = "PPT 第 $slideNum 页插图"
                        )
                        if (extracted != null && extracted.text.isNotBlank()) {
                            imageDescriptions.add(extracted.text)
                            engineLabels.add(extracted.engineLabel)
                            analyzedImageCount++
                        }
                    }
                }
            }

            val combined = buildString {
                if (slideText.isNotBlank()) appendLine(slideText)
                if (notesText.isNotBlank()) {
                    appendLine()
                    appendLine("[演讲备注] $notesText")
                }
                if (imageDescriptions.isNotEmpty()) {
                    appendLine()
                    imageDescriptions.forEachIndexed { idx, desc ->
                        val prefix = if (imageDescriptions.size == 1) "[页面图片识别]" else "[页面图片${idx + 1}识别]"
                        appendLine("$prefix $desc")
                    }
                }
            }.trim()

            if (combined.isNotBlank()) {
                pages.add(ParsedPage(pageNumber = slideNum, text = combined))
                totalChars += combined.length
            }
        }

        require(pages.isNotEmpty()) { "PPTX 幻灯片未包含可提取文本或图片文字" }

        val visionNote = if (analyzedImageCount > 0) {
            "已识别 $analyzedImageCount 张 PPT 图片（${engineLabels.joinToString("/")}）"
        } else {
            ""
        }

        ParsedDocument(
            title = title,
            sourceType = "PPTX",
            pages = pages,
            totalChars = totalChars,
            visionNote = visionNote
        )
    }

    internal fun readZipArchive(inputStream: InputStream): PptxRawArchive {
        val slides = mutableMapOf<Int, String>()
        val notes = mutableMapOf<Int, String>()
        val rels = mutableMapOf<Int, String>()
        val media = mutableMapOf<String, ByteArray>()

        ZipInputStream(inputStream).use { zis ->
            var entry = zis.nextEntry
            while (entry != null) {
                val name = entry.name
                if (!entry.isDirectory) {
                    val slideMatch = SLIDE_REGEX.matchEntire(name)
                    val notesMatch = NOTES_REGEX.matchEntire(name)
                    val relsMatch = RELS_REGEX.matchEntire(name)

                    when {
                        slideMatch != null -> {
                            slides[slideMatch.groupValues[1].toInt()] = zis.readBytes().toString(Charsets.UTF_8)
                        }
                        notesMatch != null -> {
                            notes[notesMatch.groupValues[1].toInt()] = zis.readBytes().toString(Charsets.UTF_8)
                        }
                        relsMatch != null -> {
                            rels[relsMatch.groupValues[1].toInt()] = zis.readBytes().toString(Charsets.UTF_8)
                        }
                        name.startsWith("ppt/media/") -> {
                            val ext = name.substringAfterLast('.', "").lowercase()
                            if (ext in SUPPORTED_IMAGE_EXT) {
                                media[name] = zis.readBytes()
                            }
                        }
                    }
                }
                zis.closeEntry()
                entry = zis.nextEntry
            }
        }
        return PptxRawArchive(slides, notes, rels, media)
    }

    /**
     * Pure JVM-safe XML extractor for DrawingML `<a:p>` and `<a:t>` elements (works in unit tests too).
     */
    fun extractParagraphTextFromXml(xml: String): String {
        val paragraphs = mutableListOf<String>()
        val paraRegex = Regex("<a:p\\b[^>]*>(.*?)</a:p>", setOf(RegexOption.DOT_MATCHES_ALL))
        val textRegex = Regex("<a:t\\b[^>]*>(.*?)</a:t>", setOf(RegexOption.DOT_MATCHES_ALL))

        for (paraMatch in paraRegex.findAll(xml)) {
            val body = paraMatch.groupValues[1]
            val line = textRegex.findAll(body)
                .map { unescapeXml(it.groupValues[1]) }
                .joinToString("")
                .trim()
            if (line.isNotBlank()) {
                paragraphs.add(line)
            }
        }
        return paragraphs.joinToString("\n")
    }

    fun extractImageTargetsFromRels(relsXml: String): List<String> {
        val result = mutableListOf<String>()
        val targetRegex = Regex("""Target="([^"]+)"""")
        for (match in targetRegex.findAll(relsXml)) {
            val rawTarget = match.groupValues[1]
            if (!rawTarget.contains("media/", ignoreCase = true)) continue
            val normalized = rawTarget.replace("../", "ppt/").trimStart('/')
            val fullPath = if (normalized.startsWith("ppt/")) normalized else "ppt/$normalized"
            val ext = fullPath.substringAfterLast('.', "").lowercase()
            if (ext in SUPPORTED_IMAGE_EXT) {
                result.add(fullPath)
            }
        }
        return result.distinct()
    }

    private fun unescapeXml(raw: String): String = raw
        .replace("&amp;", "&")
        .replace("&lt;", "<")
        .replace("&gt;", ">")
        .replace("&quot;", "\"")
        .replace("&apos;", "'")
}
