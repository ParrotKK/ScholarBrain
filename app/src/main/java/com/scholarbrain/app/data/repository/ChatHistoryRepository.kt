package com.scholarbrain.app.data.repository

import android.content.ContentValues
import com.scholarbrain.app.core.model.AgentTraceStep
import com.scholarbrain.app.core.model.AppMode
import com.scholarbrain.app.core.model.CitationItem
import com.scholarbrain.app.core.model.PendingToolAction
import com.scholarbrain.app.data.local.ScholarBrainDbHelper
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.withContext
import kotlinx.serialization.encodeToString
import kotlinx.serialization.json.Json

data class ChatSessionSummary(
    val id: String,
    val title: String,
    val appMode: AppMode,
    val preview: String,
    val messageCount: Int,
    val updatedAt: Long
)

data class StoredChatMessage(
    val id: String,
    val sessionId: String,
    val isUser: Boolean,
    val content: String,
    val imagePath: String? = null,
    val traces: List<AgentTraceStep> = emptyList(),
    val citations: List<CitationItem> = emptyList(),
    val pendingAction: PendingToolAction? = null,
    val isError: Boolean = false,
    val createdAt: Long = System.currentTimeMillis()
)

class ChatHistoryRepository(
    private val dbHelper: ScholarBrainDbHelper,
    private val json: Json = Json { ignoreUnknownKeys = true; isLenient = true }
) {
    private val _allSessions = MutableStateFlow<List<ChatSessionSummary>>(emptyList())
    val allSessions: StateFlow<List<ChatSessionSummary>> = _allSessions.asStateFlow()

    suspend fun refreshAllSessions() = withContext(Dispatchers.IO) {
        _allSessions.value = queryAllSessions()
    }

    suspend fun listSessions(mode: AppMode): List<ChatSessionSummary> = withContext(Dispatchers.IO) {
        val all = queryAllSessions()
        _allSessions.value = all
        all.filter { it.appMode == mode }
    }

    private fun queryAllSessions(): List<ChatSessionSummary> {
        val list = mutableListOf<ChatSessionSummary>()
        dbHelper.readableDatabase.query(
            "chat_sessions",
            null,
            null,
            null,
            null,
            null,
            "updated_at DESC"
        ).use { c ->
            while (c.moveToNext()) {
                list.add(
                    ChatSessionSummary(
                        id = c.getString(c.getColumnIndexOrThrow("id")),
                        title = c.getString(c.getColumnIndexOrThrow("title")),
                        appMode = AppMode.fromName(c.getString(c.getColumnIndexOrThrow("app_mode"))),
                        preview = c.getString(c.getColumnIndexOrThrow("preview")),
                        messageCount = c.getInt(c.getColumnIndexOrThrow("message_count")),
                        updatedAt = c.getLong(c.getColumnIndexOrThrow("updated_at"))
                    )
                )
            }
        }
        return list
    }

    suspend fun loadMessages(sessionId: String): List<StoredChatMessage> = withContext(Dispatchers.IO) {
        val list = mutableListOf<StoredChatMessage>()
        dbHelper.readableDatabase.query(
            "chat_messages",
            null,
            "session_id = ?",
            arrayOf(sessionId),
            null,
            null,
            "created_at ASC"
        ).use { c ->
            val sidIdx = c.getColumnIndex("session_id")
            val imgIdx = c.getColumnIndex("image_path")
            while (c.moveToNext()) {
                val tracesJson = c.getString(c.getColumnIndexOrThrow("traces_json"))
                val citationsJson = c.getString(c.getColumnIndexOrThrow("citations_json"))
                val actionIdx = c.getColumnIndexOrThrow("pending_action_json")
                val actionJson = if (c.isNull(actionIdx)) null else c.getString(actionIdx)
                val imgPath = if (imgIdx >= 0 && !c.isNull(imgIdx)) c.getString(imgIdx) else null

                val traces = runCatching {
                    json.decodeFromString<List<AgentTraceStep>>(tracesJson)
                }.getOrDefault(emptyList())
                val citations = runCatching {
                    json.decodeFromString<List<CitationItem>>(citationsJson)
                }.getOrDefault(emptyList())
                val action = actionJson?.let {
                    runCatching { json.decodeFromString<PendingToolAction>(it) }.getOrNull()
                }

                list.add(
                    StoredChatMessage(
                        id = c.getString(c.getColumnIndexOrThrow("id")),
                        sessionId = if (sidIdx >= 0) c.getString(sidIdx) else sessionId,
                        isUser = c.getInt(c.getColumnIndexOrThrow("is_user")) == 1,
                        content = c.getString(c.getColumnIndexOrThrow("content")),
                        imagePath = imgPath,
                        traces = traces,
                        citations = citations,
                        pendingAction = action,
                        isError = c.getInt(c.getColumnIndexOrThrow("is_error")) == 1,
                        createdAt = c.getLong(c.getColumnIndexOrThrow("created_at"))
                    )
                )
            }
        }
        list
    }

    suspend fun upsertSession(summary: ChatSessionSummary) = withContext(Dispatchers.IO) {
        val cv = ContentValues().apply {
            put("id", summary.id)
            put("title", summary.title)
            put("app_mode", summary.appMode.name)
            put("preview", summary.preview)
            put("message_count", summary.messageCount)
            put("updated_at", summary.updatedAt)
        }
        dbHelper.writableDatabase.insertWithOnConflict(
            "chat_sessions",
            null,
            cv,
            android.database.sqlite.SQLiteDatabase.CONFLICT_REPLACE
        )
        _allSessions.value = queryAllSessions()
    }

    suspend fun upsertMessage(message: StoredChatMessage) = withContext(Dispatchers.IO) {
        val cv = ContentValues().apply {
            put("id", message.id)
            put("session_id", message.sessionId)
            put("is_user", if (message.isUser) 1 else 0)
            put("content", message.content)
            if (message.imagePath != null) {
                put("image_path", message.imagePath)
            } else {
                putNull("image_path")
            }
            put("traces_json", json.encodeToString(message.traces))
            put("citations_json", json.encodeToString(message.citations))
            if (message.pendingAction != null) {
                put("pending_action_json", json.encodeToString(message.pendingAction))
            } else {
                putNull("pending_action_json")
            }
            put("is_error", if (message.isError) 1 else 0)
            put("created_at", message.createdAt)
        }
        dbHelper.writableDatabase.insertWithOnConflict(
            "chat_messages",
            null,
            cv,
            android.database.sqlite.SQLiteDatabase.CONFLICT_REPLACE
        )
    }

    suspend fun deleteSession(sessionId: String) = withContext(Dispatchers.IO) {
        val db = dbHelper.writableDatabase
        db.delete("chat_messages", "session_id = ?", arrayOf(sessionId))
        db.delete("chat_sessions", "id = ?", arrayOf(sessionId))
        _allSessions.value = queryAllSessions()
    }
}
