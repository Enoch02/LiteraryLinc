package com.enoch02.stats.stats

import com.enoch02.database.model.Book
import java.util.Calendar
import java.util.TimeZone
import java.util.concurrent.TimeUnit

private val UTC_TIME_ZONE: TimeZone = TimeZone.getTimeZone("UTC")

internal fun calculateTotalHoursRead(books: List<Book>): Int {
    return books.sumOf { book ->
        val duration = completedDurationMillis(book)
        if (duration == null) {
            0
        } else {
            TimeUnit.MILLISECONDS.toHours(duration).toInt()
        }
    }
}

internal fun findFastestCompletedBookTitle(books: List<Book>): String {
    return books
        .filter { it.status == Book.Companion.BookStatus.COMPLETED.strName }
        .mapNotNull { book ->
            completedDurationMillis(book)?.let { duration -> book.title to duration }
        }
        .minByOrNull { it.second }
        ?.first
        ?: "N/A"
}

internal fun currentYearUtc(now: Long = System.currentTimeMillis()): Int {
    return Calendar.getInstance(UTC_TIME_ZONE).apply {
        timeInMillis = now
    }.get(Calendar.YEAR)
}

internal fun isTimestampInYear(timestamp: Long?, year: Int): Boolean {
    if (timestamp == null) {
        return false
    }

    val calendar = Calendar.getInstance(UTC_TIME_ZONE).apply {
        timeInMillis = timestamp
    }
    return calendar.get(Calendar.YEAR) == year
}

internal fun completedBooksByYear(books: List<Book>): Map<Int, Int> {
    val currentYear = currentYearUtc()
    val counts = books
        .asSequence()
        .filter { it.status == Book.Companion.BookStatus.COMPLETED.strName }
        .mapNotNull { book -> book.dateCompleted?.let { timestamp -> currentYearUtc(timestamp) } }
        .filter { year -> year in (currentYear - 4)..currentYear }
        .groupingBy { it }
        .eachCount()

    return (currentYear downTo currentYear - 4)
        .associateWith { year -> counts[year] ?: 0 }
}

private fun completedDurationMillis(book: Book): Long? {
    val start = book.dateStarted ?: return null
    val end = book.dateCompleted ?: return null
    if (end < start) {
        return null
    }
    return end - start
}
