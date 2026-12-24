package com.enoch02.database

import com.enoch02.database.model.Book
import com.enoch02.database.util.normalizeDateToUtcStartOfDay
import org.junit.Assert.assertEquals
import org.junit.Assert.assertThrows
import org.junit.Test
import java.util.Calendar
import java.util.TimeZone
import java.util.concurrent.TimeUnit

class BookValidationTest {
    private fun createBook(
        pagesRead: String = "0",
        pageCount: String = "100",
        dateStarted: Long? = null,
        dateCompleted: Long? = null,
        timesReread: String = "0",
        personalRating: String = "0",
        volumesRead: String = "0",
        totalVolumes: String = "0",
        seriesName: String = "",
        seriesVolume: String = ""
    ): Book {
        return Book.createBook(
            title = "Test",
            author = "",
            pagesRead = pagesRead,
            pageCount = pageCount,
            dateStarted = dateStarted,
            dateCompleted = dateCompleted,
            timesReread = timesReread,
            personalRating = personalRating,
            isbn = "",
            genre = "",
            type = Book.Companion.BookType.NOVEL.strName,
            coverImageName = null,
            notes = "",
            status = Book.Companion.BookStatus.PLANNING.strName,
            volumesRead = volumesRead,
            totalVolumes = totalVolumes,
            seriesName = seriesName,
            seriesVolume = seriesVolume
        )
    }

    @Test
    fun pagesReadIsValidatedNumerically() {
        val exception = assertThrows(Exception::class.java) {
            createBook(pagesRead = "10", pageCount = "9")
        }

        assertEquals("Pages read can not be greater than the page count", exception.message)
    }

    @Test
    fun equalNumericValuesAreAccepted() {
        val book = createBook(pagesRead = "10", pageCount = "10")

        assertEquals(10, book.pagesRead)
        assertEquals(10, book.pageCount)
    }

    @Test
    fun malformedPageCountsAreRejected() {
        val exception = assertThrows(IllegalArgumentException::class.java) {
            createBook(pagesRead = "abc", pageCount = "100")
        }

        assertEquals("Pages Read must be a whole number", exception.message)
    }

    @Test
    fun negativePageCountsAreRejected() {
        val exception = assertThrows(IllegalArgumentException::class.java) {
            createBook(pagesRead = "-1")
        }

        assertEquals("Pages Read can not be negative", exception.message)
    }

    @Test
    fun volumesReadCannotExceedTotalVolumes() {
        val exception = assertThrows(IllegalArgumentException::class.java) {
            createBook(volumesRead = "11", totalVolumes = "10")
        }

        assertEquals("Volumes read can not be greater than the total volumes", exception.message)
    }

    @Test
    fun emptyOptionalNumericFieldsAreRejected() {
        val rereadException = assertThrows(IllegalArgumentException::class.java) {
            createBook(timesReread = "")
        }
        val ratingException = assertThrows(IllegalArgumentException::class.java) {
            createBook(personalRating = "")
        }

        assertEquals("Please enter the Times Reread", rereadException.message)
        assertEquals("Please enter the Personal Rating", ratingException.message)
    }

    @Test
    fun seriesFieldsAreParsedAndTrimmed() {
        val book = createBook(seriesName = "  Saga  ", seriesVolume = " 12 ")

        assertEquals("Saga", book.seriesName)
        assertEquals(12, book.seriesVolume)
    }

    @Test
    fun blankSeriesFieldsAreAccepted() {
        val book = createBook(seriesName = "", seriesVolume = "")

        assertEquals("", book.seriesName)
        assertEquals(null, book.seriesVolume)
    }

    @Test
    fun malformedSeriesVolumeIsRejected() {
        val exception = assertThrows(IllegalArgumentException::class.java) {
            createBook(seriesVolume = "two")
        }

        assertEquals("Series Volume must be a whole number", exception.message)
    }

    @Test
    fun negativeSeriesVolumeIsRejected() {
        val exception = assertThrows(IllegalArgumentException::class.java) {
            createBook(seriesVolume = "-1")
        }

        assertEquals("Series Volume can not be negative", exception.message)
    }

    @Test
    fun completionDateBeforeStartDateIsRejected() {
        val exception = assertThrows(IllegalArgumentException::class.java) {
            createBook(
                dateStarted = TimeUnit.DAYS.toMillis(2),
                dateCompleted = TimeUnit.DAYS.toMillis(1)
            )
        }

        assertEquals("Completion date can not come before start date", exception.message)
    }

    @Test
    fun sameDayDatesAreAcceptedRegardlessOfTimeOfDay() {
        val start = utcMillis(2026, Calendar.DECEMBER, 21, 18, 0)
        val completed = utcMillis(2026, Calendar.DECEMBER, 21, 9, 0)

        val book = createBook(dateStarted = start, dateCompleted = completed)

        assertEquals(normalizeDateToUtcStartOfDay(start), book.dateStarted)
        assertEquals(normalizeDateToUtcStartOfDay(completed), book.dateCompleted)
    }

    @Test
    fun dateOnlyValuesAreNormalizedToUtcStartOfDay() {
        val timestamp = utcMillis(2026, Calendar.DECEMBER, 21, 15, 30)
        val expected = normalizeDateToUtcStartOfDay(timestamp)

        val book = createBook(dateStarted = timestamp, dateCompleted = timestamp)

        assertEquals(expected, book.dateStarted)
        assertEquals(expected, book.dateCompleted)
    }

    private fun utcMillis(year: Int, month: Int, day: Int, hour: Int, minute: Int): Long {
        return Calendar.getInstance(TimeZone.getTimeZone("UTC")).apply {
            clear()
            set(year, month, day, hour, minute)
        }.timeInMillis
    }
}