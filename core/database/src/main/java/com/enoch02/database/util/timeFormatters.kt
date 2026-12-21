package com.enoch02.database.util

import java.text.SimpleDateFormat
import java.util.Calendar
import java.util.Date
import java.util.Locale
import java.util.TimeZone

private const val DATE_PATTERN = "dd MMM yyyy"
private val UTC_TIME_ZONE: TimeZone = TimeZone.getTimeZone("UTC")

private fun utcDateFormatter(): SimpleDateFormat {
    return SimpleDateFormat(DATE_PATTERN, Locale.getDefault()).apply {
        timeZone = UTC_TIME_ZONE
        isLenient = false
    }
}

// Book start/completion dates are date-only values. Material3's date picker
// represents them as UTC midnight, so normalize every date-only timestamp to
// the same form to avoid time-of-day and timezone shifts in display and checks.
fun normalizeDateToUtcStartOfDay(date: Long): Long {
    val calendar = Calendar.getInstance(UTC_TIME_ZONE).apply {
        timeInMillis = date
        set(Calendar.HOUR_OF_DAY, 0)
        set(Calendar.MINUTE, 0)
        set(Calendar.SECOND, 0)
        set(Calendar.MILLISECOND, 0)
    }
    return calendar.timeInMillis
}

fun currentDateEpochMillis(now: Long = System.currentTimeMillis()): Long {
    return normalizeDateToUtcStartOfDay(now)
}

fun formatEpochAsString(date: Long?): String {
    return date?.let { utcDateFormatter().format(Date(it)) } ?: ""
}

fun getEpochFromString(dateString: String): Long? {
    if (dateString.isBlank()) {
        return null
    }

    return try {
        val date = utcDateFormatter().parse(dateString) ?: return null
        normalizeDateToUtcStartOfDay(date.time)
    } catch (_: Exception) {
        null
    }
}
