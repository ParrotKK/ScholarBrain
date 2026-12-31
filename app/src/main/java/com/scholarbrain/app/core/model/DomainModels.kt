package com.scholarbrain.app.core.model

import kotlinx.serialization.Serializable

data class KnowledgeDocument(
    val id: String,
    val title: String,
    val sourceType: String, // PPTX, PDF, IMG, MD, TXT, SAMPLE
    val pageCount: Int,
    val chunkCount: Int,
    val charCount: Int,
    val hasEmbeddings: Boolean,
    val createdAt: Long,
    val appMode: AppMode = AppMode.COURSE,
    val filePath: String? = null
)

data class DocumentChunk(
    val id: String,
    val docId: String,
    val docTitle: String,
    val pageNumber: Int,
    val chunkIndex: Int,
    val content: String,
    val embedding: FloatArray? = null
) {
    override fun equals(other: Any?): Boolean {
        if (this === other) return true
        if (other !is DocumentChunk) return false
        return id == other.id
    }

    override fun hashCode(): Int = id.hashCode()
}

data class RetrievedChunk(
    val chunk: DocumentChunk,
    val score: Double,
    val bm25Score: Double,
    val vectorScore: Double
)

data class Flashcard(
    val id: String,
    val question: String,
    val answer: String,
    val topic: String,
    val sourceDoc: String,
    val mastered: Boolean = false,
    val createdAt: Long = System.currentTimeMillis(),
    val appMode: AppMode = AppMode.COURSE
)

data class StudyTodo(
    val id: String,
    val title: String,
    val dueDate: String, // e.g. "2026-12-18 23:59"
    val course: String,
    val notes: String,
    val completed: Boolean = false,
    val calendarSynced: Boolean = false,
    val createdAt: Long = System.currentTimeMillis(),
    val appMode: AppMode = AppMode.COURSE
)

data class LearningBriefing(
    val id: String,
    val title: String,
    val summaryMarkdown: String,
    val topics: String,
    val paperCount: Int,
    val createdAt: Long = System.currentTimeMillis()
)

@Serializable
data class AgentTraceStep(
    val id: String,
    val stage: String, // ROUTER, LOCAL_RETRIEVE, GRADER, REWRITE, WEB_SEARCH, GENERATE, TOOL
    val title: String,
    val detail: String,
    val status: String // RUNNING, PASSED, RETRY, FALLBACK, DONE
)

@Serializable
data class CitationItem(
    val index: Int,
    val sourceType: String, // LOCAL or WEB
    val title: String,
    val location: String, // "第 X 页" or URL
    val snippet: String,
    val score: Double = 0.0
)

@Serializable
data class ExtractedFlashcardDraft(
    val question: String,
    val answer: String,
    val topic: String = "课程复习"
)

@Serializable
data class ExtractedTodoDraft(
    val title: String,
    val dueDate: String,
    val course: String = "课程任务",
    val notes: String = ""
)

@Serializable
data class PendingToolAction(
    val type: String, // FLASHCARDS or TODO_DDL
    val summary: String,
    val sourceDoc: String = "",
    val flashcards: List<ExtractedFlashcardDraft> = emptyList(),
    val todos: List<ExtractedTodoDraft> = emptyList(),
    val confirmed: Boolean = false,
    val dismissed: Boolean = false
)
