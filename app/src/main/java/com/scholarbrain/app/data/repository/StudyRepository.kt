package com.scholarbrain.app.data.repository

import android.content.ContentValues
import com.scholarbrain.app.core.model.AppMode
import com.scholarbrain.app.core.model.ExtractedFlashcardDraft
import com.scholarbrain.app.core.model.ExtractedTodoDraft
import com.scholarbrain.app.core.model.Flashcard
import com.scholarbrain.app.core.model.StudyTodo
import com.scholarbrain.app.data.local.ScholarBrainDbHelper
import com.scholarbrain.app.rag.SampleCourseData
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import java.util.UUID

class StudyRepository(
    private val dbHelper: ScholarBrainDbHelper
) {
    private val _flashcards = MutableStateFlow<List<Flashcard>>(emptyList())
    val flashcards: StateFlow<List<Flashcard>> = _flashcards.asStateFlow()

    private val _todos = MutableStateFlow<List<StudyTodo>>(emptyList())
    val todos: StateFlow<List<StudyTodo>> = _todos.asStateFlow()

    private val seedMutex = Mutex()
    private var seededThisProcess = false

    suspend fun ensureSeeded() = withContext(Dispatchers.IO) {
        seedMutex.withLock {
            if (seededThisProcess) return@withLock
            val existingCards = queryFlashcards()
            val existingTodos = queryTodos()
            val db = dbHelper.writableDatabase
            val now = System.currentTimeMillis()

            val hasNewCourseCards = existingCards.any { it.id.startsWith("seed_fc_course_") }
            val hasResearchCards = existingCards.any { it.id.startsWith("seed_fc_research_") }
            val hasCourseTodos = existingTodos.any { it.appMode == AppMode.COURSE }
            val hasResearchTodos = existingTodos.any { it.appMode == AppMode.RESEARCH }

            if (!hasNewCourseCards || !hasResearchCards || !hasCourseTodos || !hasResearchTodos) {
                db.beginTransaction()
                try {
                    if (!hasNewCourseCards) {
                        db.delete(
                            "flashcards",
                            "app_mode = ? AND (topic LIKE ? OR topic LIKE ? OR topic LIKE ? OR topic LIKE ?)",
                            arrayOf(AppMode.COURSE.name, "%Agentic RAG%", "%混合检索%", "%Router%", "%Self-RAG%")
                        )
                        SampleCourseData.courseSeedFlashcards.forEachIndexed { idx, (draft, src) ->
                            insertFlashcardRow(db, "seed_fc_course_$idx", draft, src, AppMode.COURSE, now - idx * 1000L)
                        }
                    }
                    if (!hasResearchCards) {
                        SampleCourseData.researchSeedFlashcards.forEachIndexed { idx, (draft, src) ->
                            insertFlashcardRow(db, "seed_fc_research_$idx", draft, src, AppMode.RESEARCH, now - idx * 1000L)
                        }
                    }
                    if (!hasCourseTodos) {
                        SampleCourseData.courseSeedTodos.forEachIndexed { idx, draft ->
                            insertTodoRow(db, "seed_todo_course_$idx", draft, AppMode.COURSE, now - idx * 1000L)
                        }
                    }
                    if (!hasResearchTodos) {
                        SampleCourseData.researchSeedTodos.forEachIndexed { idx, draft ->
                            insertTodoRow(db, "seed_todo_research_$idx", draft, AppMode.RESEARCH, now - idx * 1000L)
                        }
                    }
                    db.setTransactionSuccessful()
                } finally {
                    db.endTransaction()
                }
            }
            seededThisProcess = true
            _flashcards.value = queryFlashcards()
            _todos.value = queryTodos()
        }
    }

    suspend fun refreshAll() = withContext(Dispatchers.IO) {
        ensureSeeded()
        _flashcards.value = queryFlashcards()
        _todos.value = queryTodos()
    }

    suspend fun addFlashcards(
        drafts: List<ExtractedFlashcardDraft>,
        sourceDoc: String,
        mode: AppMode = AppMode.COURSE,
        createdAtOverride: Long? = null
    ): Int = withContext(Dispatchers.IO) {
        val db = dbHelper.writableDatabase
        val now = createdAtOverride ?: System.currentTimeMillis()
        db.beginTransaction()
        try {
            drafts.forEachIndexed { idx, draft ->
                insertFlashcardRow(
                    db = db,
                    id = UUID.randomUUID().toString(),
                    draft = draft,
                    sourceDoc = sourceDoc,
                    mode = mode,
                    createdAt = now + idx
                )
            }
            db.setTransactionSuccessful()
        } finally {
            db.endTransaction()
        }
        _flashcards.value = queryFlashcards()
        drafts.size
    }

    private fun insertFlashcardRow(
        db: android.database.sqlite.SQLiteDatabase,
        id: String,
        draft: ExtractedFlashcardDraft,
        sourceDoc: String,
        mode: AppMode,
        createdAt: Long
    ) {
        val cv = ContentValues().apply {
            put("id", id)
            put("question", draft.question.trim())
            put("answer", draft.answer.trim())
            put("topic", draft.topic.ifBlank { if (mode == AppMode.RESEARCH) "论文精读" else "课程复习" })
            put("source_doc", sourceDoc.ifBlank { "糯米对话整理" })
            put("mastered", 0)
            put("app_mode", mode.name)
            put("created_at", createdAt)
        }
        db.insertWithOnConflict("flashcards", null, cv, android.database.sqlite.SQLiteDatabase.CONFLICT_IGNORE)
    }

    suspend fun toggleFlashcardMastered(cardId: String, mastered: Boolean) = withContext(Dispatchers.IO) {
        val cv = ContentValues().apply { put("mastered", if (mastered) 1 else 0) }
        dbHelper.writableDatabase.update("flashcards", cv, "id = ?", arrayOf(cardId))
        _flashcards.value = queryFlashcards()
    }

    suspend fun deleteFlashcard(cardId: String) = withContext(Dispatchers.IO) {
        dbHelper.writableDatabase.delete("flashcards", "id = ?", arrayOf(cardId))
        _flashcards.value = queryFlashcards()
    }

    suspend fun addTodos(
        drafts: List<ExtractedTodoDraft>,
        mode: AppMode = AppMode.COURSE
    ): Int = withContext(Dispatchers.IO) {
        val db = dbHelper.writableDatabase
        val now = System.currentTimeMillis()
        db.beginTransaction()
        try {
            drafts.forEachIndexed { idx, draft ->
                insertTodoRow(
                    db = db,
                    id = UUID.randomUUID().toString(),
                    draft = draft,
                    mode = mode,
                    createdAt = now + idx
                )
            }
            db.setTransactionSuccessful()
        } finally {
            db.endTransaction()
        }
        _todos.value = queryTodos()
        drafts.size
    }

    private fun insertTodoRow(
        db: android.database.sqlite.SQLiteDatabase,
        id: String,
        draft: ExtractedTodoDraft,
        mode: AppMode,
        createdAt: Long
    ) {
        val cv = ContentValues().apply {
            put("id", id)
            put("title", draft.title.trim())
            put("due_date", draft.dueDate.ifBlank { "待定" })
            put("course", draft.course.ifBlank { if (mode == AppMode.RESEARCH) "科研日程" else "课程任务" })
            put("notes", draft.notes.trim())
            put("completed", 0)
            put("calendar_synced", 0)
            put("app_mode", mode.name)
            put("created_at", createdAt)
        }
        db.insertWithOnConflict("todos", null, cv, android.database.sqlite.SQLiteDatabase.CONFLICT_IGNORE)
    }

    suspend fun toggleTodoCompleted(todoId: String, completed: Boolean) = withContext(Dispatchers.IO) {
        val cv = ContentValues().apply { put("completed", if (completed) 1 else 0) }
        dbHelper.writableDatabase.update("todos", cv, "id = ?", arrayOf(todoId))
        _todos.value = queryTodos()
    }

    suspend fun markTodoCalendarSynced(todoId: String) = withContext(Dispatchers.IO) {
        val cv = ContentValues().apply { put("calendar_synced", 1) }
        dbHelper.writableDatabase.update("todos", cv, "id = ?", arrayOf(todoId))
        _todos.value = queryTodos()
    }

    suspend fun deleteTodo(todoId: String) = withContext(Dispatchers.IO) {
        dbHelper.writableDatabase.delete("todos", "id = ?", arrayOf(todoId))
        _todos.value = queryTodos()
    }

    fun exportFlashcardsToMarkdown(cards: List<Flashcard>, mode: AppMode = AppMode.COURSE): String {
        val dateStr = SimpleDateFormat("yyyy-MM-dd HH:mm", Locale.getDefault()).format(Date())
        val heading = if (mode == AppMode.RESEARCH) "# 糯米科研 · 论文精读卡片" else "# 糯米伴学 · 课程复习闪卡"
        return buildString {
            appendLine(heading)
            appendLine()
            appendLine("> 导出时间：$dateStr · 共 ${cards.size} 张卡片")
            appendLine()
            val grouped = cards.groupBy { it.topic }
            for ((topic, topicCards) in grouped) {
                appendLine("## $topic")
                appendLine()
                topicCards.forEachIndexed { idx, card ->
                    val status = if (card.mastered) "[已掌握]" else "[待复习]"
                    appendLine("### ${idx + 1}. $status ${card.question}")
                    appendLine()
                    appendLine(card.answer)
                    appendLine()
                    appendLine("- **出处**：`${card.sourceDoc}`")
                    appendLine()
                }
            }
        }
    }

    suspend fun getSnapshotForBriefing(mode: AppMode): Pair<List<Flashcard>, List<StudyTodo>> = withContext(Dispatchers.IO) {
        ensureSeeded()
        val cards = queryFlashcards().filter { it.appMode == mode && !it.mastered }
        val todos = queryTodos().filter { it.appMode == mode && !it.completed }
        cards to todos
    }

    private fun queryFlashcards(): List<Flashcard> {
        val list = mutableListOf<Flashcard>()
        dbHelper.readableDatabase.query(
            "flashcards", null, null, null, null, null, "mastered ASC, created_at DESC"
        ).use { c ->
            val modeIdx = c.getColumnIndex("app_mode")
            while (c.moveToNext()) {
                val modeStr = if (modeIdx >= 0) c.getString(modeIdx) else AppMode.COURSE.name
                list.add(
                    Flashcard(
                        id = c.getString(c.getColumnIndexOrThrow("id")),
                        question = c.getString(c.getColumnIndexOrThrow("question")),
                        answer = c.getString(c.getColumnIndexOrThrow("answer")),
                        topic = c.getString(c.getColumnIndexOrThrow("topic")),
                        sourceDoc = c.getString(c.getColumnIndexOrThrow("source_doc")),
                        mastered = c.getInt(c.getColumnIndexOrThrow("mastered")) == 1,
                        createdAt = c.getLong(c.getColumnIndexOrThrow("created_at")),
                        appMode = AppMode.fromName(modeStr)
                    )
                )
            }
        }
        return list
    }

    private fun queryTodos(): List<StudyTodo> {
        val list = mutableListOf<StudyTodo>()
        dbHelper.readableDatabase.query(
            "todos", null, null, null, null, null, "completed ASC, due_date ASC, created_at DESC"
        ).use { c ->
            val modeIdx = c.getColumnIndex("app_mode")
            while (c.moveToNext()) {
                val modeStr = if (modeIdx >= 0) c.getString(modeIdx) else AppMode.COURSE.name
                list.add(
                    StudyTodo(
                        id = c.getString(c.getColumnIndexOrThrow("id")),
                        title = c.getString(c.getColumnIndexOrThrow("title")),
                        dueDate = c.getString(c.getColumnIndexOrThrow("due_date")),
                        course = c.getString(c.getColumnIndexOrThrow("course")),
                        notes = c.getString(c.getColumnIndexOrThrow("notes")),
                        completed = c.getInt(c.getColumnIndexOrThrow("completed")) == 1,
                        calendarSynced = c.getInt(c.getColumnIndexOrThrow("calendar_synced")) == 1,
                        createdAt = c.getLong(c.getColumnIndexOrThrow("created_at")),
                        appMode = AppMode.fromName(modeStr)
                    )
                )
            }
        }
        return list
    }
}
