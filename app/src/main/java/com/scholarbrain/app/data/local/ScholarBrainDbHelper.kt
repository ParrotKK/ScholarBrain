package com.scholarbrain.app.data.local

import android.content.Context
import android.database.sqlite.SQLiteDatabase
import android.database.sqlite.SQLiteOpenHelper
import java.nio.ByteBuffer
import java.nio.ByteOrder

class ScholarBrainDbHelper(context: Context) : SQLiteOpenHelper(
    context.applicationContext,
    DATABASE_NAME,
    null,
    DATABASE_VERSION
) {
    override fun onConfigure(db: SQLiteDatabase) {
        super.onConfigure(db)
        db.setForeignKeyConstraintsEnabled(true)
    }

    override fun onCreate(db: SQLiteDatabase) {
        db.execSQL(
            """
            CREATE TABLE documents (
                id TEXT PRIMARY KEY,
                title TEXT NOT NULL,
                source_type TEXT NOT NULL,
                page_count INTEGER NOT NULL,
                chunk_count INTEGER NOT NULL,
                char_count INTEGER NOT NULL,
                has_embeddings INTEGER NOT NULL DEFAULT 0,
                app_mode TEXT NOT NULL DEFAULT 'COURSE',
                file_path TEXT,
                created_at INTEGER NOT NULL
            )
            """.trimIndent()
        )

        db.execSQL(
            """
            CREATE TABLE chunks (
                id TEXT PRIMARY KEY,
                doc_id TEXT NOT NULL,
                doc_title TEXT NOT NULL,
                page_number INTEGER NOT NULL,
                chunk_index INTEGER NOT NULL,
                content TEXT NOT NULL,
                embedding_blob BLOB,
                FOREIGN KEY(doc_id) REFERENCES documents(id) ON DELETE CASCADE
            )
            """.trimIndent()
        )
        db.execSQL("CREATE INDEX idx_chunks_doc_id ON chunks(doc_id)")

        db.execSQL(
            """
            CREATE TABLE flashcards (
                id TEXT PRIMARY KEY,
                question TEXT NOT NULL,
                answer TEXT NOT NULL,
                topic TEXT NOT NULL,
                source_doc TEXT NOT NULL,
                mastered INTEGER NOT NULL DEFAULT 0,
                app_mode TEXT NOT NULL DEFAULT 'COURSE',
                created_at INTEGER NOT NULL
            )
            """.trimIndent()
        )

        db.execSQL(
            """
            CREATE TABLE todos (
                id TEXT PRIMARY KEY,
                title TEXT NOT NULL,
                due_date TEXT NOT NULL,
                course TEXT NOT NULL,
                notes TEXT NOT NULL,
                completed INTEGER NOT NULL DEFAULT 0,
                calendar_synced INTEGER NOT NULL DEFAULT 0,
                app_mode TEXT NOT NULL DEFAULT 'COURSE',
                created_at INTEGER NOT NULL
            )
            """.trimIndent()
        )

        db.execSQL(
            """
            CREATE TABLE briefings (
                id TEXT PRIMARY KEY,
                title TEXT NOT NULL,
                summary_markdown TEXT NOT NULL,
                topics TEXT NOT NULL,
                paper_count INTEGER NOT NULL DEFAULT 0,
                created_at INTEGER NOT NULL
            )
            """.trimIndent()
        )

        db.execSQL(
            """
            CREATE TABLE chat_sessions (
                id TEXT PRIMARY KEY,
                title TEXT NOT NULL,
                app_mode TEXT NOT NULL DEFAULT 'COURSE',
                preview TEXT NOT NULL DEFAULT '',
                message_count INTEGER NOT NULL DEFAULT 0,
                updated_at INTEGER NOT NULL
            )
            """.trimIndent()
        )

        db.execSQL(
            """
            CREATE TABLE chat_messages (
                id TEXT PRIMARY KEY,
                session_id TEXT NOT NULL DEFAULT 'legacy_session',
                is_user INTEGER NOT NULL,
                content TEXT NOT NULL,
                image_path TEXT,
                traces_json TEXT NOT NULL DEFAULT '[]',
                citations_json TEXT NOT NULL DEFAULT '[]',
                pending_action_json TEXT,
                is_error INTEGER NOT NULL DEFAULT 0,
                created_at INTEGER NOT NULL
            )
            """.trimIndent()
        )
        db.execSQL("CREATE INDEX idx_chat_messages_session_id ON chat_messages(session_id)")
    }

    override fun onUpgrade(db: SQLiteDatabase, oldVersion: Int, newVersion: Int) {
        if (oldVersion < 2) {
            runCatching { db.execSQL("ALTER TABLE documents ADD COLUMN app_mode TEXT NOT NULL DEFAULT 'COURSE'") }
            runCatching { db.execSQL("ALTER TABLE flashcards ADD COLUMN app_mode TEXT NOT NULL DEFAULT 'COURSE'") }
            runCatching { db.execSQL("ALTER TABLE todos ADD COLUMN app_mode TEXT NOT NULL DEFAULT 'COURSE'") }
        }
        if (oldVersion < 3) {
            runCatching {
                db.execSQL(
                    """
                    CREATE TABLE IF NOT EXISTS chat_sessions (
                        id TEXT PRIMARY KEY,
                        title TEXT NOT NULL,
                        app_mode TEXT NOT NULL DEFAULT 'COURSE',
                        preview TEXT NOT NULL DEFAULT '',
                        message_count INTEGER NOT NULL DEFAULT 0,
                        updated_at INTEGER NOT NULL
                    )
                    """.trimIndent()
                )
            }
            runCatching { db.execSQL("ALTER TABLE chat_messages ADD COLUMN session_id TEXT NOT NULL DEFAULT 'legacy_session'") }
            runCatching { db.execSQL("CREATE INDEX IF NOT EXISTS idx_chat_messages_session_id ON chat_messages(session_id)") }
            // Preserve any existing v1/v2 chat history as a named saved session
            runCatching {
                db.rawQuery("SELECT COUNT(*), MAX(created_at) FROM chat_messages", null).use { c ->
                    if (c.moveToFirst() && c.getInt(0) > 0) {
                        val count = c.getInt(0)
                        val updatedAt = c.getLong(1)
                        var firstTitle = "历史对话记录"
                        db.rawQuery("SELECT content FROM chat_messages WHERE is_user = 1 ORDER BY created_at ASC LIMIT 1", null).use { tc ->
                            if (tc.moveToFirst()) {
                                firstTitle = tc.getString(0).trim().take(24).ifBlank { "历史对话记录" }
                            }
                        }
                        var preview = ""
                        db.rawQuery("SELECT content FROM chat_messages ORDER BY created_at DESC LIMIT 1", null).use { pc ->
                            if (pc.moveToFirst()) {
                                preview = pc.getString(0).replace("\n", " ").trim().take(60)
                            }
                        }
                        val cv = android.content.ContentValues().apply {
                            put("id", "legacy_session")
                            put("title", firstTitle)
                            put("app_mode", "COURSE")
                            put("preview", preview)
                            put("message_count", count)
                            put("updated_at", updatedAt)
                        }
                        db.insertWithOnConflict("chat_sessions", null, cv, SQLiteDatabase.CONFLICT_IGNORE)
                    }
                }
            }
        }
        if (oldVersion < 4) {
            runCatching { db.execSQL("ALTER TABLE chat_messages ADD COLUMN image_path TEXT") }
        }
        if (oldVersion < 5) {
            runCatching { db.execSQL("ALTER TABLE documents ADD COLUMN file_path TEXT") }
        }
    }

    companion object {
        const val DATABASE_NAME = "scholar_brain.db"
        const val DATABASE_VERSION = 5

        fun floatArrayToBytes(array: FloatArray): ByteArray {
            val buffer = ByteBuffer.allocate(array.size * 4).order(ByteOrder.LITTLE_ENDIAN)
            for (value in array) {
                buffer.putFloat(value)
            }
            return buffer.array()
        }

        fun bytesToFloatArray(bytes: ByteArray?): FloatArray? {
            if (bytes == null || bytes.size < 4 || bytes.size % 4 != 0) return null
            val buffer = ByteBuffer.wrap(bytes).order(ByteOrder.LITTLE_ENDIAN)
            val result = FloatArray(bytes.size / 4)
            for (i in result.indices) {
                result[i] = buffer.float
            }
            return result
        }
    }
}
