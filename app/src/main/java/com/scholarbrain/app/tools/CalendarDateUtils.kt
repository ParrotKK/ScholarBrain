package com.scholarbrain.app.tools

import java.text.SimpleDateFormat
import java.util.Calendar
import java.util.Date
import java.util.Locale

data class CalendarDayCell(
    val dateKey: String,        // "yyyy-MM-dd"
    val dayOfMonth: Int,
    val dayOfWeekLabel: String, // "日", "一", ...
    val inCurrentMonth: Boolean,
    val isToday: Boolean
)

/**
 * Pure JVM & Android date utility for Study Calendar selection, week/month grid building,
 * and mapping Todos / Flashcards / Chat sessions / Briefings to local calendar days & HH:mm times.
 */
object CalendarDateUtils {

    val WEEKDAY_LABELS: List<String> = listOf("日", "一", "二", "三", "四", "五", "六")

    private val DATE_KEY_REGEX = Regex("""(\d{4})[-/](\d{1,2})[-/](\d{1,2})""")
    private val TIME_HHMM_REGEX = Regex("""(\d{1,2}):(\d{2})""")

    fun todayDateKey(nowMillis: Long = System.currentTimeMillis()): String =
        toDateKey(nowMillis)

    fun toDateKey(millis: Long): String {
        val cal = Calendar.getInstance().apply { timeInMillis = millis }
        return formatDateKey(
            cal.get(Calendar.YEAR),
            cal.get(Calendar.MONTH) + 1,
            cal.get(Calendar.DAY_OF_MONTH)
        )
    }

    fun formatDateKey(year: Int, monthOneBased: Int, dayOfMonth: Int): String =
        String.format(Locale.US, "%04d-%02d-%02d", year, monthOneBased, dayOfMonth)

    /**
     * Extracts canonical `"yyyy-MM-dd"` from strings like `"2026-12-18 23:59"`, `"2026/12/5"`, etc.
     */
    fun parseDueDateKey(dueDate: String): String? {
        val m = DATE_KEY_REGEX.find(dueDate.trim()) ?: return null
        val y = m.groupValues[1].toIntOrNull() ?: return null
        val mo = m.groupValues[2].toIntOrNull() ?: return null
        val d = m.groupValues[3].toIntOrNull() ?: return null
        if (mo !in 1..12 || d !in 1..31) return null
        return formatDateKey(y, mo, d)
    }

    /**
     * Extracts `"HH:mm"` from a dueDate string, or returns `"全天"` if date-only.
     */
    fun extractTimeLabel(dueDate: String): String {
        val m = TIME_HHMM_REGEX.find(dueDate.trim()) ?: return "全天"
        val h = m.groupValues[1].toIntOrNull()?.coerceIn(0, 23) ?: return "全天"
        val min = m.groupValues[2].toIntOrNull()?.coerceIn(0, 59) ?: return "全天"
        return String.format(Locale.US, "%02d:%02d", h, min)
    }

    /**
     * Returns a sortable minute-of-day (0..1439) for chronological sorting within a day.
     */
    fun extractMinutesOfDay(dueDate: String): Int {
        val m = TIME_HHMM_REGEX.find(dueDate.trim()) ?: return 24 * 60
        val h = m.groupValues[1].toIntOrNull()?.coerceIn(0, 23) ?: 23
        val min = m.groupValues[2].toIntOrNull()?.coerceIn(0, 59) ?: 59
        return h * 60 + min
    }

    fun formatTimeOfDay(millis: Long): String =
        SimpleDateFormat("HH:mm", Locale.US).format(Date(millis))

    fun formatShortMonthDayTime(millis: Long): String =
        SimpleDateFormat("MM-dd HH:mm", Locale.US).format(Date(millis))

    fun minutesOfDay(millis: Long): Int {
        val cal = Calendar.getInstance().apply { timeInMillis = millis }
        return cal.get(Calendar.HOUR_OF_DAY) * 60 + cal.get(Calendar.MINUTE)
    }

    fun parseToCalendar(dateKey: String): Calendar {
        val cal = Calendar.getInstance()
        val m = DATE_KEY_REGEX.find(dateKey)
        if (m != null) {
            val y = m.groupValues[1].toInt()
            val mo = m.groupValues[2].toInt() - 1
            val d = m.groupValues[3].toInt()
            cal.set(y, mo, d, 12, 0, 0)
            cal.set(Calendar.MILLISECOND, 0)
        }
        return cal
    }

    fun shiftDays(dateKey: String, deltaDays: Int): String {
        val cal = parseToCalendar(dateKey)
        cal.add(Calendar.DAY_OF_MONTH, deltaDays)
        return formatDateKey(
            cal.get(Calendar.YEAR),
            cal.get(Calendar.MONTH) + 1,
            cal.get(Calendar.DAY_OF_MONTH)
        )
    }

    fun shiftMonths(dateKey: String, deltaMonths: Int): String {
        val cal = parseToCalendar(dateKey)
        cal.set(Calendar.DAY_OF_MONTH, 1)
        cal.add(Calendar.MONTH, deltaMonths)
        return formatDateKey(
            cal.get(Calendar.YEAR),
            cal.get(Calendar.MONTH) + 1,
            1
        )
    }

    fun formatYearMonthTitle(anchorDateKey: String): String {
        val cal = parseToCalendar(anchorDateKey)
        return "${cal.get(Calendar.YEAR)}年${cal.get(Calendar.MONTH) + 1}月"
    }

    fun formatChineseDayHeader(dateKey: String, todayKey: String): String {
        val cal = parseToCalendar(dateKey)
        val month = cal.get(Calendar.MONTH) + 1
        val day = cal.get(Calendar.DAY_OF_MONTH)
        val dow = WEEKDAY_LABELS[cal.get(Calendar.DAY_OF_WEEK) - 1]
        val suffix = when (dateKey) {
            todayKey -> " · 今天"
            shiftDays(todayKey, -1) -> " · 昨天"
            shiftDays(todayKey, 1) -> " · 明天"
            else -> ""
        }
        return "${month}月${day}日 周$dow$suffix"
    }

    fun formatCompactMonthDay(dateKey: String): String {
        val cal = parseToCalendar(dateKey)
        return "${cal.get(Calendar.MONTH) + 1}/${cal.get(Calendar.DAY_OF_MONTH)}"
    }

    /**
     * Builds the 7-day Sunday..Saturday week containing `anchorDateKey`.
     */
    fun buildWeekCells(anchorDateKey: String, todayKey: String): List<CalendarDayCell> {
        val cal = parseToCalendar(anchorDateKey)
        val anchorMonth = cal.get(Calendar.MONTH)
        val offsetToSunday = cal.get(Calendar.DAY_OF_WEEK) - Calendar.SUNDAY
        cal.add(Calendar.DAY_OF_MONTH, -offsetToSunday)
        return (0..6).map {
            val y = cal.get(Calendar.YEAR)
            val m = cal.get(Calendar.MONTH)
            val d = cal.get(Calendar.DAY_OF_MONTH)
            val dow = WEEKDAY_LABELS[cal.get(Calendar.DAY_OF_WEEK) - 1]
            val key = formatDateKey(y, m + 1, d)
            cal.add(Calendar.DAY_OF_MONTH, 1)
            CalendarDayCell(
                dateKey = key,
                dayOfMonth = d,
                dayOfWeekLabel = dow,
                inCurrentMonth = m == anchorMonth,
                isToday = key == todayKey
            )
        }
    }

    /**
     * Builds a full month grid (5 or 6 rows of 7 days, Sunday..Saturday) for the month of `anchorDateKey`.
     */
    fun buildMonthCells(anchorDateKey: String, todayKey: String): List<CalendarDayCell> {
        val firstOfMonth = parseToCalendar(anchorDateKey).apply {
            set(Calendar.DAY_OF_MONTH, 1)
        }
        val targetMonth = firstOfMonth.get(Calendar.MONTH)
        val leadingEmpty = firstOfMonth.get(Calendar.DAY_OF_WEEK) - Calendar.SUNDAY
        val daysInMonth = firstOfMonth.getActualMaximum(Calendar.DAY_OF_MONTH)
        val totalCells = if (leadingEmpty + daysInMonth <= 35) 35 else 42

        val cursor = (firstOfMonth.clone() as Calendar).apply {
            add(Calendar.DAY_OF_MONTH, -leadingEmpty)
        }

        return (0 until totalCells).map {
            val y = cursor.get(Calendar.YEAR)
            val m = cursor.get(Calendar.MONTH)
            val d = cursor.get(Calendar.DAY_OF_MONTH)
            val dow = WEEKDAY_LABELS[cursor.get(Calendar.DAY_OF_WEEK) - 1]
            val key = formatDateKey(y, m + 1, d)
            cursor.add(Calendar.DAY_OF_MONTH, 1)
            CalendarDayCell(
                dateKey = key,
                dayOfMonth = d,
                dayOfWeekLabel = dow,
                inCurrentMonth = m == targetMonth,
                isToday = key == todayKey
            )
        }
    }
}
