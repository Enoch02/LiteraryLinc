package com.enoch02.stats.stats

import com.enoch02.database.model.Book
import com.enoch02.database.model.LLDocument
import java.util.Calendar
import java.util.Locale
import java.util.TimeZone
import java.util.concurrent.TimeUnit

private val UTC_TIME_ZONE: TimeZone = TimeZone.getTimeZone("UTC")

data class LibraryBreakdowns(
    val bookTypes: Map<String, Int> = emptyMap(),
    val genres: Map<String, Int> = emptyMap(),
    val fileFormats: Map<String, Int> = emptyMap()
)

data class YearReviewSummary(
    val completedBooks: Int = 0,
    val pagesRead: Long = 0L,
    val averageRating: Double? = null,
    val bookTypes: Map<String, Int> = emptyMap(),
    val genres: Map<String, Int> = emptyMap()
)

internal fun calculateYearReviewSummary(books: List<Book>, year: Int): YearReviewSummary {
    val completedBooks = books.filter { book ->
        book.status == Book.Companion.BookStatus.COMPLETED.strName &&
                isTimestampInYear(book.dateCompleted, year)
    }
    val ratings = completedBooks.map { it.personalRating }.filter { it > 0 }

    return YearReviewSummary(
        completedBooks = completedBooks.size,
        pagesRead = completedBooks.sumOf { it.pagesRead.toLong() },
        averageRating = ratings.takeIf { it.isNotEmpty() }?.average(),
        bookTypes = completedBooks.rankedCounts { it.type.trim().ifBlank { "Unknown" } },
        genres = completedBooks.mapNotNull { book ->
            book.genre.trim().takeIf { it.isNotEmpty() }
        }.groupingBy { it }.eachCount().ranked()
    )
}

internal fun calculateLibraryBreakdowns(
    books: List<Book>,
    documents: List<LLDocument>
): LibraryBreakdowns {
    val linkedFormats = documents.associate {
        it.id to it.type.trim().uppercase(Locale.ROOT)
    }
    return LibraryBreakdowns(
        bookTypes = books.rankedCounts { it.type.trim().ifBlank { "Unknown" } },
        genres = books.mapNotNull { book -> book.genre.trim().takeIf { it.isNotEmpty() } }
            .groupingBy { it }
            .eachCount()
            .ranked(),
        fileFormats = books.mapNotNull { book ->
            book.documentMd5?.let(linkedFormats::get)?.takeIf { it.isNotEmpty() }
        }.groupingBy { it }.eachCount().ranked()
    )
}

private fun List<Book>.rankedCounts(category: (Book) -> String): Map<String, Int> =
    groupingBy(category).eachCount().ranked()

private fun Map<String, Int>.ranked(): Map<String, Int> =
    entries
        .sortedWith(compareByDescending<Map.Entry<String, Int>> { it.value }.thenBy { it.key })
        .associate { it.key to it.value }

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

internal fun shouldShowYearReviewCard(now: Long = System.currentTimeMillis()): Boolean {
    val calendar = Calendar.getInstance().apply { timeInMillis = now }
    return calendar.get(Calendar.MONTH) == Calendar.DECEMBER &&
            calendar.get(Calendar.DAY_OF_MONTH) in 10 until 31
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

internal fun completedBooksByMonth(books: List<Book>, year: Int): Map<Int, Int> {
    val counts = books.asSequence()
        .filter { it.status == Book.Companion.BookStatus.COMPLETED.strName }
        .mapNotNull { book ->
            book.dateCompleted?.let { timestamp ->
                Calendar.getInstance(UTC_TIME_ZONE).apply { timeInMillis = timestamp }
            }
        }
        .filter { it.get(Calendar.YEAR) == year }
        .groupingBy { it.get(Calendar.MONTH) + 1 }
        .eachCount()

    return (1..12).associateWith { month -> counts[month] ?: 0 }
}

private fun completedDurationMillis(book: Book): Long? {
    val start = book.dateStarted ?: return null
    val end = book.dateCompleted ?: return null
    if (end < start) {
        return null
    }
    return end - start
}
