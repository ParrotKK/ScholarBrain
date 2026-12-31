package com.scholarbrain.app.data.repository

import android.content.ContentValues
import com.scholarbrain.app.core.model.LearningBriefing
import com.scholarbrain.app.data.local.ScholarBrainDbHelper
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.withContext

class BriefingRepository(
    private val dbHelper: ScholarBrainDbHelper
) {
    private val _briefings = MutableStateFlow<List<LearningBriefing>>(emptyList())
    val briefings: StateFlow<List<LearningBriefing>> = _briefings.asStateFlow()

    suspend fun refreshBriefings() = withContext(Dispatchers.IO) {
        _briefings.value = queryBriefings()
    }

    suspend fun saveBriefing(briefing: LearningBriefing) = withContext(Dispatchers.IO) {
        val cv = ContentValues().apply {
            put("id", briefing.id)
            put("title", briefing.title)
            put("summary_markdown", briefing.summaryMarkdown)
            put("topics", briefing.topics)
            put("paper_count", briefing.paperCount)
            put("created_at", briefing.createdAt)
        }
        dbHelper.writableDatabase.insertOrThrow("briefings", null, cv)
        _briefings.value = queryBriefings()
    }

    suspend fun deleteBriefing(id: String) = withContext(Dispatchers.IO) {
        dbHelper.writableDatabase.delete("briefings", "id = ?", arrayOf(id))
        _briefings.value = queryBriefings()
    }

    private fun queryBriefings(): List<LearningBriefing> {
        val list = mutableListOf<LearningBriefing>()
        dbHelper.readableDatabase.query(
            "briefings", null, null, null, null, null, "created_at DESC"
        ).use { c ->
            while (c.moveToNext()) {
                list.add(
                    LearningBriefing(
                        id = c.getString(c.getColumnIndexOrThrow("id")),
                        title = c.getString(c.getColumnIndexOrThrow("title")),
                        summaryMarkdown = c.getString(c.getColumnIndexOrThrow("summary_markdown")),
                        topics = c.getString(c.getColumnIndexOrThrow("topics")),
                        paperCount = c.getInt(c.getColumnIndexOrThrow("paper_count")),
                        createdAt = c.getLong(c.getColumnIndexOrThrow("created_at"))
                    )
                )
            }
        }
        return list
    }
}
