package com.scholarbrain.app.tools

import android.content.Context
import android.content.Intent
import android.provider.CalendarContract
import com.scholarbrain.app.R
import com.scholarbrain.app.core.model.StudyTodo
import java.text.SimpleDateFormat
import java.util.Calendar
import java.util.Locale

object CalendarTool {

    private val DATE_FORMATS = listOf(
        "yyyy-MM-dd HH:mm",
        "yyyy/MM/dd HH:mm",
        "yyyy-MM-dd'T'HH:mm",
        "yyyy-MM-dd",
        "yyyy/MM/dd"
    )

    /**
     * Parses a human or ISO deadline string into (startMillis, endMillis, isAllDay).
     * Falls back cleanly to tomorrow at 18:00 if the string is unparseable.
     */
    fun parseDeadlineWindow(dueDate: String): Triple<Long, Long, Boolean> {
        val cleaned = dueDate.trim()
        for (pattern in DATE_FORMATS) {
            val sdf = SimpleDateFormat(pattern, Locale.US).apply { isLenient = false }
            val parsed = runCatching { sdf.parse(cleaned) }.getOrNull()
            if (parsed != null) {
                val isAllDay = !pattern.contains("HH")
                val startMs = parsed.time
                val endMs = if (isAllDay) {
                    startMs + 24L * 60L * 60L * 1000L
                } else {
                    startMs + 60L * 60L * 1000L
                }
                return Triple(startMs, endMs, isAllDay)
            }
        }
        val cal = Calendar.getInstance().apply {
            add(Calendar.DAY_OF_YEAR, 1)
            set(Calendar.HOUR_OF_DAY, 18)
            set(Calendar.MINUTE, 0)
            set(Calendar.SECOND, 0)
        }
        val start = cal.timeInMillis
        return Triple(start, start + 60L * 60L * 1000L, false)
    }

    /**
     * Opens the native Android Calendar insert UI pre-filled with the extracted DDL.
     * Uses Intent.ACTION_INSERT so it works reliably across all Android OEMs without invasive calendar permissions.
     */
    fun openInsertCalendarEvent(context: Context, todo: StudyTodo): Boolean {
        val (startMs, endMs, isAllDay) = parseDeadlineWindow(todo.dueDate)
        val intent = Intent(Intent.ACTION_INSERT).apply {
            data = CalendarContract.Events.CONTENT_URI
            putExtra(CalendarContract.Events.TITLE, "[${todo.course}] ${todo.title}")
            putExtra(
                CalendarContract.Events.DESCRIPTION,
                buildString {
                    appendLine("由${context.getString(R.string.app_name)}自动提取")
                    appendLine("截止时间：${todo.dueDate}")
                    if (todo.notes.isNotBlank()) {
                        appendLine("备注：${todo.notes}")
                    }
                }.trim()
            )
            putExtra(CalendarContract.EXTRA_EVENT_BEGIN_TIME, startMs)
            putExtra(CalendarContract.EXTRA_EVENT_END_TIME, endMs)
            putExtra(CalendarContract.EXTRA_EVENT_ALL_DAY, isAllDay)
            addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        }
        return runCatching {
            context.startActivity(intent)
            true
        }.getOrDefault(false)
    }
}
