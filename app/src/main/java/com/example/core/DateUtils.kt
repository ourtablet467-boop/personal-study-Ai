package com.example.core

import com.example.model.DayOfWeekKey
import java.text.SimpleDateFormat
import java.util.Calendar
import java.util.Locale

object DateUtils {
    private fun dateFormat(): SimpleDateFormat =
        SimpleDateFormat("yyyy-MM-dd", Locale.US)

    fun todayDateKey(): String = dateFormat().format(Calendar.getInstance().time)

    fun dateKeyDaysAgo(daysAgo: Int): String {
        val cal = Calendar.getInstance()
        cal.add(Calendar.DAY_OF_YEAR, -daysAgo)
        return dateFormat().format(cal.time)
    }

    /**
     * Returns chronological list of YYYY-MM-DD strings ending today (oldest -> today).
     */
    fun trailingDateKeys(days: Int): List<String> {
        val safeDays = days.coerceAtLeast(1)
        return ((safeDays - 1) downTo 0).map { offset -> dateKeyDaysAgo(offset) }
    }

    fun currentWeekDateKeys(): Map<DayOfWeekKey, String> {
        val cal = Calendar.getInstance()
        cal.firstDayOfWeek = Calendar.MONDAY
        val dayOfWeek = cal.get(Calendar.DAY_OF_WEEK)
        val offsetFromMonday = when (dayOfWeek) {
            Calendar.MONDAY -> 0
            Calendar.TUESDAY -> 1
            Calendar.WEDNESDAY -> 2
            Calendar.THURSDAY -> 3
            Calendar.FRIDAY -> 4
            Calendar.SATURDAY -> 5
            Calendar.SUNDAY -> 6
            else -> 0
        }
        cal.add(Calendar.DAY_OF_YEAR, -offsetFromMonday)
        val fmt = dateFormat()
        return DayOfWeekKey.entries.associateWith {
            val formatted = fmt.format(cal.time)
            cal.add(Calendar.DAY_OF_YEAR, 1)
            formatted
        }
    }

    fun dayOfWeekFromDateKey(dateKey: String): DayOfWeekKey? {
        return try {
            val parsed = dateFormat().parse(dateKey) ?: return null
            val cal = Calendar.getInstance().apply { time = parsed }
            when (cal.get(Calendar.DAY_OF_WEEK)) {
                Calendar.MONDAY -> DayOfWeekKey.MON
                Calendar.TUESDAY -> DayOfWeekKey.TUE
                Calendar.WEDNESDAY -> DayOfWeekKey.WED
                Calendar.THURSDAY -> DayOfWeekKey.THU
                Calendar.FRIDAY -> DayOfWeekKey.FRI
                Calendar.SATURDAY -> DayOfWeekKey.SAT
                Calendar.SUNDAY -> DayOfWeekKey.SUN
                else -> null
            }
        } catch (_: Exception) {
            null
        }
    }

    fun currentHourOfDay(): Int = Calendar.getInstance().get(Calendar.HOUR_OF_DAY)

    fun greetingPrefix(): String {
        val hour = currentHourOfDay()
        return when {
            hour < 12 -> "Good morning"
            hour < 17 -> "Good afternoon"
            else -> "Good evening"
        }
    }

    /**
     * Whole calendar day difference between two YYYY-MM-DD keys (laterKey - earlierKey).
     * Returns 0 if parsing fails or keys are invalid.
     */
    fun daysBetweenDateKeys(earlierKey: String, laterKey: String): Int {
        if (earlierKey.isBlank() || laterKey.isBlank()) return 0
        return try {
            val fmt = dateFormat()
            val earlyDate = fmt.parse(earlierKey) ?: return 0
            val lateDate = fmt.parse(laterKey) ?: return 0
            ((lateDate.time - earlyDate.time) / 86_400_000L).toInt()
        } catch (_: Exception) {
            0
        }
    }

    fun dayEndEpochMsDaysAgo(daysAgo: Int): Long {
        val cal = Calendar.getInstance()
        cal.add(Calendar.DAY_OF_YEAR, -daysAgo.coerceAtLeast(0))
        cal.set(Calendar.HOUR_OF_DAY, 23)
        cal.set(Calendar.MINUTE, 59)
        cal.set(Calendar.SECOND, 59)
        cal.set(Calendar.MILLISECOND, 999)
        return cal.timeInMillis
    }
}
