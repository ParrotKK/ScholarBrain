package com.scholarbrain.app.tools

import android.content.Context
import android.content.Intent
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.pdf.PdfRenderer
import android.os.ParcelFileDescriptor
import android.util.Xml
import androidx.core.content.FileProvider
import com.scholarbrain.app.rag.PptxParser
import com.scholarbrain.app.rag.VisionImageAnalyzer
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import org.xmlpull.v1.XmlPullParser
import java.io.ByteArrayInputStream
import java.io.File
import java.io.FileOutputStream
import java.util.zip.ZipFile

data class PptxSlideVisual(
    val slideNumber: Int,
    val title: String,
    val lines: List<String>,
    val notes: String,
    val imageEntryName: String? = null
)

object OriginalFileHelper {

    /**
     * Resolves either an absolute file path or an `asset://...` path into a readable local File.
     */
    suspend fun resolveReadableFile(context: Context, filePath: String?): File? = withContext(Dispatchers.IO) {
        if (filePath.isNullOrBlank()) return@withContext null
        if (filePath.startsWith("asset://")) {
            val assetRelPath = filePath.removePrefix("asset://")
            val fileName = assetRelPath.substringAfterLast('/')
            val cacheDir = File(context.cacheDir, "preview_files").apply { mkdirs() }
            val outFile = File(cacheDir, fileName)
            if (!outFile.exists() || outFile.length() == 0L) {
                runCatching {
                    context.assets.open(assetRelPath).use { input ->
                        FileOutputStream(outFile).use { output ->
                            input.copyTo(output)
                        }
                    }
                }.onFailure { return@withContext null }
            }
            outFile.takeIf { it.exists() }
        } else {
            File(filePath).takeIf { it.exists() }
        }
    }

    /**
     * Launches Android's system viewer (WPS / Adobe / Gallery / Office) via FileProvider.
     */
    suspend fun openExternally(context: Context, filePath: String?, sourceType: String): Boolean {
        val file = resolveReadableFile(context, filePath) ?: return false
        val mime = when {
            sourceType == "IMG" || file.extension.lowercase() in setOf("jpg", "jpeg", "png", "webp") -> "image/*"
            sourceType == "PDF" || file.extension.lowercase() == "pdf" -> "application/pdf"
            sourceType == "PPTX" || file.extension.lowercase() == "pptx" ->
                "application/vnd.openxmlformats-officedocument.presentationml.presentation"
            else -> "text/plain"
        }
        return runCatching {
            val uri = FileProvider.getUriForFile(context, "${context.packageName}.fileprovider", file)
            val intent = Intent(Intent.ACTION_VIEW).apply {
                setDataAndType(uri, mime)
                addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION or Intent.FLAG_ACTIVITY_NEW_TASK)
            }
            context.startActivity(Intent.createChooser(intent, "选择应用打开原文件").apply {
                addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            })
            true
        }.getOrDefault(false)
    }

    /**
     * Decodes an image file safely into a screen-friendly Bitmap.
     */
    suspend fun loadImageBitmap(context: Context, filePath: String?): Bitmap? = withContext(Dispatchers.IO) {
        val file = resolveReadableFile(context, filePath) ?: return@withContext null
        runCatching {
            val bytes = file.readBytes()
            VisionImageAnalyzer.decodeScaledBitmap(bytes, maxDim = 1600)
                ?: BitmapFactory.decodeFile(file.absolutePath)
        }.getOrNull()
    }

    /**
     * Renders a single original PDF page natively via Android's built-in PdfRenderer.
     */
    suspend fun renderPdfPage(
        context: Context,
        filePath: String?,
        pageIndex: Int
    ): Pair<Bitmap, Int>? = withContext(Dispatchers.IO) {
        val file = resolveReadableFile(context, filePath) ?: return@withContext null
        runCatching {
            ParcelFileDescriptor.open(file, ParcelFileDescriptor.MODE_READ_ONLY).use { pfd ->
                PdfRenderer(pfd).use { renderer ->
                    val total = renderer.pageCount
                    if (total <= 0) return@runCatching null
                    val safeIdx = pageIndex.coerceIn(0, total - 1)
                    renderer.openPage(safeIdx).use { page ->
                        val scale = (1180f / maxOf(page.width, page.height).coerceAtLeast(1)).coerceIn(1.0f, 2.4f)
                        val w = (page.width * scale).toInt().coerceAtLeast(1)
                        val h = (page.height * scale).toInt().coerceAtLeast(1)
                        val bmp = Bitmap.createBitmap(w, h, Bitmap.Config.ARGB_8888)
                        Canvas(bmp).drawColor(Color.WHITE)
                        page.render(bmp, null, null, PdfRenderer.Page.RENDER_MODE_FOR_DISPLAY)
                        bmp to total
                    }
                }
            }
        }.getOrNull()
    }

    /**
     * Extracts structured 16:9 visual slides (title, bullet lines, speaker notes, and embedded image)
     * directly from a real `.pptx` file for native in-app slide deck viewing.
     */
    suspend fun loadPptxSlides(context: Context, filePath: String?): List<PptxSlideVisual> = withContext(Dispatchers.IO) {
        val file = resolveReadableFile(context, filePath) ?: return@withContext emptyList()
        runCatching {
            ZipFile(file).use { zip ->
                val slideEntries = zip.entries().asSequence()
                    .map { it.name }
                    .filter { Regex("^ppt/slides/slide(\\d+)\\.xml$").matches(it) }
                    .sortedBy { Regex("(\\d+)").find(it)?.groupValues?.get(1)?.toIntOrNull() ?: 0 }
                    .toList()

                slideEntries.mapNotNull { entryName ->
                    val num = Regex("(\\d+)").find(entryName)?.groupValues?.get(1)?.toIntOrNull() ?: return@mapNotNull null
                    val xml = zip.getInputStream(zip.getEntry(entryName)).bufferedReader().use { it.readText() }
                    val paras = extractXmlParagraphs(xml)
                    val notesEntry = zip.getEntry("ppt/notesSlides/notesSlide$num.xml")
                    val notes = notesEntry?.let { e ->
                        val nXml = zip.getInputStream(e).bufferedReader().use { it.readText() }
                        extractXmlParagraphs(nXml).joinToString("\n")
                    }.orEmpty()

                    // Optional first embedded slide image path (decoded lazily for active slide only)
                    var firstImgEntry: String? = null
                    val relsEntry = zip.getEntry("ppt/slides/_rels/slide$num.xml.rels")
                    if (relsEntry != null) {
                        val relsXml = zip.getInputStream(relsEntry).bufferedReader().use { it.readText() }
                        val candidate = PptxParser.extractImageTargetsFromRels(relsXml).firstOrNull()
                        if (candidate != null && zip.getEntry(candidate) != null) {
                            firstImgEntry = candidate
                        }
                    }

                    val title = paras.firstOrNull().orEmpty().ifBlank { "第 $num 页幻灯片" }
                    val bodyLines = if (paras.size > 1) paras.drop(1) else emptyList()
                    PptxSlideVisual(
                        slideNumber = num,
                        title = title,
                        lines = bodyLines,
                        notes = notes,
                        imageEntryName = firstImgEntry
                    )
                }
            }
        }.getOrDefault(emptyList())
    }

    /**
     * Lazily decodes the embedded image for the currently viewed PPTX slide.
     */
    suspend fun loadPptxSlideImage(
        context: Context,
        filePath: String?,
        imageEntryName: String?
    ): Bitmap? = withContext(Dispatchers.IO) {
        if (imageEntryName.isNullOrBlank()) return@withContext null
        val file = resolveReadableFile(context, filePath) ?: return@withContext null
        runCatching {
            ZipFile(file).use { zip ->
                val entry = zip.getEntry(imageEntryName) ?: return@runCatching null
                val bytes = zip.getInputStream(entry).use { it.readBytes() }
                VisionImageAnalyzer.decodeScaledBitmap(bytes, maxDim = 1080)
            }
        }.getOrNull()
    }

    private fun extractXmlParagraphs(xml: String): List<String> {
        val result = mutableListOf<String>()
        val parser = Xml.newPullParser()
        parser.setInput(ByteArrayInputStream(xml.toByteArray(Charsets.UTF_8)), "UTF-8")
        var currentPara = StringBuilder()
        var inText = false
        var event = parser.eventType
        while (event != XmlPullParser.END_DOCUMENT) {
            when (event) {
                XmlPullParser.START_TAG -> {
                    when (parser.name.substringAfter(':')) {
                        "p" -> currentPara = StringBuilder()
                        "t" -> inText = true
                        "br" -> currentPara.append('\n')
                    }
                }
                XmlPullParser.TEXT -> if (inText) currentPara.append(parser.text)
                XmlPullParser.END_TAG -> {
                    when (parser.name.substringAfter(':')) {
                        "t" -> inText = false
                        "p" -> {
                            val line = currentPara.toString().trim()
                            if (line.isNotBlank()) result.add(line)
                        }
                    }
                }
            }
            event = parser.next()
        }
        return result
    }
}
