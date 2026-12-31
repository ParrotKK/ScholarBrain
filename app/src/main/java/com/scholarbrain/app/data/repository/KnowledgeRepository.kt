package com.scholarbrain.app.data.repository

import android.content.ContentValues
import android.content.Context
import android.net.Uri
import com.scholarbrain.app.core.model.AppMode
import com.scholarbrain.app.core.model.DocumentChunk
import com.scholarbrain.app.core.model.KnowledgeDocument
import com.scholarbrain.app.core.model.LlmSettings
import com.scholarbrain.app.core.model.RetrievedChunk
import com.scholarbrain.app.data.local.ScholarBrainDbHelper
import com.scholarbrain.app.data.remote.OpenAiCompatibleClient
import com.scholarbrain.app.rag.DocumentChunker
import com.scholarbrain.app.rag.DocumentParser
import com.scholarbrain.app.rag.HybridRetriever
import com.scholarbrain.app.rag.ParsedDocument
import com.scholarbrain.app.rag.SampleCourseData
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import java.io.File
import java.io.FileOutputStream
import java.util.UUID

data class IngestReport(
    val document: KnowledgeDocument,
    val embeddedChunkCount: Int,
    val embeddingNote: String
)

class KnowledgeRepository(
    private val appContext: Context,
    private val dbHelper: ScholarBrainDbHelper,
    private val parser: DocumentParser,
    private val llmClient: OpenAiCompatibleClient
) {
    private val _documents = MutableStateFlow<List<KnowledgeDocument>>(emptyList())
    val documents: StateFlow<List<KnowledgeDocument>> = _documents.asStateFlow()
    private val seedMutex = Mutex()
    private var hasSeededThisProcess = false

    suspend fun ensureSeeded() = withContext(Dispatchers.IO) {
        seedMutex.withLock {
            if (hasSeededThisProcess) return@withLock
            val prefs = appContext.getSharedPreferences("scholar_seed_prefs", Context.MODE_PRIVATE)
            val alreadyMigrated = prefs.getBoolean("seed_v5_all_originals_done", false)
            val existing = queryAllDocuments()
            val existingIds = existing.map { it.id }.toSet()

            if (!alreadyMigrated || existing.isEmpty()) {
                val bundled = SampleCourseData.loadBundledSeedDocuments(appContext)
                if (bundled.isNotEmpty()) {
                    val db = dbHelper.writableDatabase
                    val now = System.currentTimeMillis()
                    db.beginTransaction()
                    try {
                        // Clean up old v1 placeholder sample docs only (keep user-imported files!)
                        existing.filter {
                            it.sourceType == "SAMPLE" || it.title in SampleCourseData.LEGACY_PLACEHOLDER_TITLES
                        }.forEach { legacy ->
                            db.delete("chunks", "doc_id = ?", arrayOf(legacy.id))
                            db.delete("documents", "id = ?", arrayOf(legacy.id))
                        }
                        bundled.forEachIndexed { docIdx, seed ->
                            if (seed.id in existingIds) {
                                if (!seed.filePath.isNullOrBlank()) {
                                    val cv = ContentValues().apply { put("file_path", seed.filePath) }
                                    db.update("documents", cv, "id = ?", arrayOf(seed.id))
                                }
                                return@forEachIndexed
                            }
                            insertBundledSeedDoc(db, seed, now - docIdx * 1000L)
                        }
                        db.setTransactionSuccessful()
                        prefs.edit().putBoolean("seed_v5_all_originals_done", true).apply()
                    } finally {
                        db.endTransaction()
                    }
                }
            }
            hasSeededThisProcess = true
            _documents.value = queryAllDocuments()
        }
    }

    suspend fun refreshDocuments() = withContext(Dispatchers.IO) {
        ensureSeeded()
        _documents.value = queryAllDocuments()
    }

    suspend fun importFromUri(
        uri: Uri,
        settings: LlmSettings,
        customVisionPrompt: String? = null
    ): Result<IngestReport> {
        val parsedResult = parser.parseUri(uri, settings, customVisionPrompt)
        val parsed = parsedResult.getOrElse { return Result.failure(it) }
        val docId = UUID.randomUUID().toString()
        val savedPath = saveOriginalCopy(uri, docId, parsed.sourceType)
        return runCatching { ingestParsedDocument(docId, parsed, settings, savedPath) }
    }

    private suspend fun saveOriginalCopy(
        uri: Uri,
        docId: String,
        sourceType: String
    ): String? = withContext(Dispatchers.IO) {
        runCatching {
            val mime = appContext.contentResolver.getType(uri).orEmpty().lowercase()
            val ext = when (sourceType) {
                "PDF" -> "pdf"
                "PPTX" -> "pptx"
                "IMG" -> when {
                    mime.contains("png") -> "png"
                    mime.contains("webp") -> "webp"
                    else -> "jpg"
                }
                "MD" -> "md"
                else -> "txt"
            }
            val dir = File(appContext.filesDir, "docs").apply { mkdirs() }
            val outFile = File(dir, "$docId.$ext")
            appContext.contentResolver.openInputStream(uri)?.use { input ->
                FileOutputStream(outFile).use { output ->
                    input.copyTo(output)
                }
            } ?: return@runCatching null
            outFile.absolutePath.takeIf { outFile.exists() && outFile.length() > 0L }
        }.getOrNull()
    }

    suspend fun loadSampleLibrary(mode: AppMode): Result<Int> = withContext(Dispatchers.IO) {
        runCatching {
            val bundled = SampleCourseData.loadBundledSeedDocuments(appContext)
                .filter { it.appMode == mode }
            val existingIds = queryAllDocuments().map { it.id }.toSet()
            var addedCount = 0
            val db = dbHelper.writableDatabase
            val now = System.currentTimeMillis()
            db.beginTransaction()
            try {
                bundled.forEachIndexed { idx, seed ->
                    if (seed.id in existingIds) {
                        if (!seed.filePath.isNullOrBlank()) {
                            val cv = ContentValues().apply { put("file_path", seed.filePath) }
                            db.update("documents", cv, "id = ?", arrayOf(seed.id))
                        }
                        return@forEachIndexed
                    }
                    insertBundledSeedDoc(db, seed, now - idx * 1000L)
                    addedCount++
                }
                db.setTransactionSuccessful()
            } finally {
                db.endTransaction()
            }
            _documents.value = queryAllDocuments()
            addedCount
        }
    }

    private fun insertBundledSeedDoc(
        db: android.database.sqlite.SQLiteDatabase,
        seed: SampleCourseData.BundledSeedDoc,
        timestamp: Long
    ) {
        val charCount = seed.chunks.sumOf { it.content.length }
        val docValues = ContentValues().apply {
            put("id", seed.id)
            put("title", seed.title)
            put("source_type", seed.sourceType)
            put("page_count", seed.pageCount)
            put("chunk_count", seed.chunks.size)
            put("char_count", charCount)
            put("has_embeddings", 0)
            put("app_mode", seed.appMode.name)
            if (!seed.filePath.isNullOrBlank()) {
                put("file_path", seed.filePath)
            } else {
                putNull("file_path")
            }
            put("created_at", timestamp)
        }
        db.insertWithOnConflict("documents", null, docValues, android.database.sqlite.SQLiteDatabase.CONFLICT_IGNORE)
        seed.chunks.forEachIndexed { idx, chunk ->
            val chunkValues = ContentValues().apply {
                put("id", "${seed.id}_c$idx")
                put("doc_id", seed.id)
                put("doc_title", seed.title)
                put("page_number", chunk.page)
                put("chunk_index", idx)
                put("content", chunk.content)
                putNull("embedding_blob")
            }
            db.insertWithOnConflict("chunks", null, chunkValues, android.database.sqlite.SQLiteDatabase.CONFLICT_IGNORE)
        }
    }

    private suspend fun ingestParsedDocument(
        docId: String,
        parsed: ParsedDocument,
        settings: LlmSettings,
        filePath: String?
    ): IngestReport = withContext(Dispatchers.IO) {
        val rawChunks = DocumentChunker.chunkPages(parsed.pages)
        require(rawChunks.isNotEmpty()) { "文档切分后无有效文本内容" }

        val now = System.currentTimeMillis()
        val mode = settings.appMode

        var embeddings: List<FloatArray>? = null
        var embeddingNote = "本地 BM25 索引"
        if (settings.isConfigured && settings.hasEmbeddingModel) {
            embeddings = embedDocument(settings.embeddingModel, rawChunks.map { it.content }) { batch ->
                llmClient.createEmbeddings(settings, batch)
            }
            embeddingNote = if (embeddings != null) {
                "向量 + BM25 混合索引"
            } else {
                "Embedding 失败，已降级本地 BM25"
            }
        }

        val hasEmbeddings = embeddings != null
        val db = dbHelper.writableDatabase
        db.beginTransaction()
        try {
            val docValues = ContentValues().apply {
                put("id", docId)
                put("title", parsed.title)
                put("source_type", parsed.sourceType)
                put("page_count", parsed.pages.size)
                put("chunk_count", rawChunks.size)
                put("char_count", parsed.totalChars)
                put("has_embeddings", if (hasEmbeddings) 1 else 0)
                put("app_mode", mode.name)
                if (!filePath.isNullOrBlank()) {
                    put("file_path", filePath)
                } else {
                    putNull("file_path")
                }
                put("created_at", now)
            }
            db.insertOrThrow("documents", null, docValues)

            rawChunks.forEachIndexed { idx, chunk ->
                val chunkValues = ContentValues().apply {
                    put("id", UUID.randomUUID().toString())
                    put("doc_id", docId)
                    put("doc_title", parsed.title)
                    put("page_number", chunk.pageNumber)
                    put("chunk_index", chunk.chunkIndex)
                    put("content", chunk.content)
                    val vec = embeddings?.getOrNull(idx)
                    if (vec != null) {
                        put("embedding_blob", ScholarBrainDbHelper.floatArrayToBytes(vec))
                    } else {
                        putNull("embedding_blob")
                    }
                }
                db.insertOrThrow("chunks", null, chunkValues)
            }
            db.setTransactionSuccessful()
        } finally {
            db.endTransaction()
        }

        val savedDoc = KnowledgeDocument(
            id = docId,
            title = parsed.title,
            sourceType = parsed.sourceType,
            pageCount = parsed.pages.size,
            chunkCount = rawChunks.size,
            charCount = parsed.totalChars,
            hasEmbeddings = hasEmbeddings,
            createdAt = now,
            appMode = mode,
            filePath = filePath
        )
        _documents.value = queryAllDocuments()

        val finalNote = listOf(parsed.visionNote, embeddingNote)
            .filter { it.isNotBlank() }
            .joinToString(" · ")

        IngestReport(
            document = savedDoc,
            embeddedChunkCount = if (hasEmbeddings) rawChunks.size else 0,
            embeddingNote = finalNote
        )
    }

    suspend fun deleteDocument(docId: String) = withContext(Dispatchers.IO) {
        val existingPath = _documents.value.firstOrNull { it.id == docId }?.filePath
        if (!existingPath.isNullOrBlank() && !existingPath.startsWith("asset://")) {
            runCatching { File(existingPath).delete() }
        }
        val db = dbHelper.writableDatabase
        db.delete("chunks", "doc_id = ?", arrayOf(docId))
        db.delete("documents", "id = ?", arrayOf(docId))
        _documents.value = queryAllDocuments()
    }

    suspend fun getChunksForDocument(docId: String): List<DocumentChunk> = withContext(Dispatchers.IO) {
        val db = dbHelper.readableDatabase
        val list = mutableListOf<DocumentChunk>()
        db.query(
            "chunks",
            null,
            "doc_id = ?",
            arrayOf(docId),
            null,
            null,
            "chunk_index ASC"
        ).use { cursor ->
            while (cursor.moveToNext()) {
                list.add(readChunk(cursor))
            }
        }
        list
    }

    suspend fun getAllDocumentTitles(mode: AppMode? = null): List<String> = withContext(Dispatchers.IO) {
        ensureSeeded()
        val docs = queryAllDocuments()
        val filtered = if (mode != null) docs.filter { it.appMode == mode } else docs
        filtered.map { it.title }
    }

    suspend fun hybridSearch(
        query: String,
        settings: LlmSettings,
        topK: Int = 4
    ): List<RetrievedChunk> = withContext(Dispatchers.IO) {
        ensureSeeded()
        val modeChunks = queryChunksByMode(settings.appMode)
        if (modeChunks.isEmpty()) return@withContext emptyList()

        val anyChunkEmbedded = modeChunks.any { it.embedding != null }
        val queryVec: FloatArray? = if (anyChunkEmbedded && settings.isConfigured && settings.hasEmbeddingModel) {
            llmClient.createEmbeddings(settings, listOf(query))
                .getOrNull()
                ?.firstOrNull()
        } else {
            null
        }

        HybridRetriever.rankChunks(
            query = query,
            chunks = modeChunks,
            queryEmbedding = queryVec,
            topK = topK
        )
    }

    private fun queryAllDocuments(): List<KnowledgeDocument> {
        val db = dbHelper.readableDatabase
        val list = mutableListOf<KnowledgeDocument>()
        db.query("documents", null, null, null, null, null, "created_at DESC").use { c ->
            val modeIdx = c.getColumnIndex("app_mode")
            val filePathIdx = c.getColumnIndex("file_path")
            while (c.moveToNext()) {
                val modeStr = if (modeIdx >= 0) c.getString(modeIdx) else AppMode.COURSE.name
                val filePath = if (filePathIdx >= 0 && !c.isNull(filePathIdx)) c.getString(filePathIdx) else null
                list.add(
                    KnowledgeDocument(
                        id = c.getString(c.getColumnIndexOrThrow("id")),
                        title = c.getString(c.getColumnIndexOrThrow("title")),
                        sourceType = c.getString(c.getColumnIndexOrThrow("source_type")),
                        pageCount = c.getInt(c.getColumnIndexOrThrow("page_count")),
                        chunkCount = c.getInt(c.getColumnIndexOrThrow("chunk_count")),
                        charCount = c.getInt(c.getColumnIndexOrThrow("char_count")),
                        hasEmbeddings = c.getInt(c.getColumnIndexOrThrow("has_embeddings")) == 1,
                        createdAt = c.getLong(c.getColumnIndexOrThrow("created_at")),
                        appMode = AppMode.fromName(modeStr),
                        filePath = filePath
                    )
                )
            }
        }
        return list
    }

    private fun queryChunksByMode(mode: AppMode): List<DocumentChunk> {
        val db = dbHelper.readableDatabase
        val list = mutableListOf<DocumentChunk>()
        val sql = """
            SELECT c.id, c.doc_id, c.doc_title, c.page_number, c.chunk_index, c.content, c.embedding_blob
            FROM chunks c
            INNER JOIN documents d ON c.doc_id = d.id
            WHERE d.app_mode = ?
            ORDER BY c.doc_id, c.chunk_index ASC
        """.trimIndent()
        db.rawQuery(sql, arrayOf(mode.name)).use { c ->
            while (c.moveToNext()) {
                list.add(readChunk(c))
            }
        }
        return list
    }

    private fun readChunk(c: android.database.Cursor): DocumentChunk {
        val blobIdx = c.getColumnIndexOrThrow("embedding_blob")
        val blob = if (c.isNull(blobIdx)) null else c.getBlob(blobIdx)
        return DocumentChunk(
            id = c.getString(c.getColumnIndexOrThrow("id")),
            docId = c.getString(c.getColumnIndexOrThrow("doc_id")),
            docTitle = c.getString(c.getColumnIndexOrThrow("doc_title")),
            pageNumber = c.getInt(c.getColumnIndexOrThrow("page_number")),
            chunkIndex = c.getInt(c.getColumnIndexOrThrow("chunk_index")),
            content = c.getString(c.getColumnIndexOrThrow("content")),
            embedding = ScholarBrainDbHelper.bytesToFloatArray(blob)
        )
    }
}
