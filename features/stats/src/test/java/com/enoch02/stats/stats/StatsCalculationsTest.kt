package com.enoch02.stats.stats

import com.enoch02.database.model.Book
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import java.util.Calendar
import java.util.TimeZone
import java.util.concurrent.TimeUnit

class StatsCalculationsTest {
    private lateinit var originalTimeZone: TimeZone

    @Before
    fun setUp() {
        originalTimeZone = TimeZone.getDefault()
    }

    @After
    fun tearDown() {
        TimeZone.setDefault(originalTimeZone)
    }

    @Test
    fun totalHoursIgnoreMissingAndInvalidDates() {
        val day = TimeUnit.DAYS.toMillis(1)
        val books = listOf(
            book(title = "Two days", start = 0L, end = 2 * day),
            book(title = "Missing end", start = 0L, end = null),
            book(title = "Missing start", start = null, end = day),
            book(title = "Negative", start = 2 * day, end = day),
            book(title = "One day", start = day, end = 2 * day)
        )

        assertEquals(72, calculateTotalHoursRead(books))
    }

    @Test
    fun fastestCompletedBookSkipsIncompleteAndInvalidBooks() {
        val day = TimeUnit.DAYS.toMillis(1)
        val books = listOf(
            book(
                title = "Incomplete",
                start = 0L,
                end = day,
                status = Book.Companion.BookStatus.READING.strName
            ),
            book(
                title = "Missing dates",
                start = null,
                end = null,
                status = Book.Companion.BookStatus.COMPLETED.strName
            ),
            book(
                title = "Invalid dates",
                start = 2 * day,
                end = day,
                status = Book.Companion.BookStatus.COMPLETED.strName
            ),
            book(
                title = "Three days",
                start = 0L,
                end = 3 * day,
                status = Book.Companion.BookStatus.COMPLETED.strName
            ),
            book(
                title = "One day",
                start = 0L,
                end = day,
                status = Book.Companion.BookStatus.COMPLETED.strName
            )
        )

        assertEquals("One day", findFastestCompletedBookTitle(books))
    }

    @Test
    fun yearChecksUseUtcRegardlessOfSystemTimeZone() {
        TimeZone.setDefault(TimeZone.getTimeZone("Pacific/Kiritimati"))
        val endOf2026 = utcMillis(2026, Calendar.DECEMBER, 31, 23, 30)
        assertTrue(isTimestampInYear(endOf2026, 2026))
        assertFalse(isTimestampInYear(endOf2026, 2027))

        TimeZone.setDefault(TimeZone.getTimeZone("America/Los_Angeles"))
        val startOf2027 = utcMillis(2027, Calendar.JANUARY, 1, 0, 30)
        assertTrue(isTimestampInYear(startOf2027, 2027))
        assertFalse(isTimestampInYear(startOf2027, 2026))
        assertFalse(isTimestampInYear(null, 2026))
    }

    @Test
    fun currentYearIsReadInUtc() {
        val endOf2026 = utcMillis(2026, Calendar.DECEMBER, 31, 23, 30)
        TimeZone.setDefault(TimeZone.getTimeZone("Pacific/Kiritimati"))

        assertEquals(2026, currentYearUtc(endOf2026))
    }

    private fun book(
        title: String,
        start: Long?,
        end: Long?,
        status: String = Book.Companion.BookStatus.COMPLETED.strName
    ): Book {
        return Book(
            title = title,
            dateStarted = start,
            dateCompleted = end,
            status = status
        )
    }

    private fun utcMillis(year: Int, month: Int, day: Int, hour: Int, minute: Int): Long {
        return Calendar.getInstance(TimeZone.getTimeZone("UTC")).apply {
            clear()
            set(year, month, day, hour, minute)
        }.timeInMillis
    }
}
