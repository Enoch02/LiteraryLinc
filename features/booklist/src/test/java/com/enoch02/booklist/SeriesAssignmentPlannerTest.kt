package com.enoch02.booklist

import com.enoch02.database.model.Book
import org.junit.Assert.assertEquals
import org.junit.Assert.assertThrows
import org.junit.Assert.assertTrue
import org.junit.Test

class SeriesAssignmentPlannerTest {

    @Test
    fun ordersNaturallyAndPreservesExistingEntries() {
        val books = listOf(
            book(id = 3, title = "Saga Vol 10", seriesEntry = 10),
            book(id = 1, title = "Saga Vol 2", seriesEntry = 7),
            book(id = 2, title = "Saga Vol 1", seriesEntry = null)
        )

        val assignments = SeriesAssignmentPlanner.plan(
            books = books,
            seriesName = "  Saga  ",
            sequential = false
        )

        assertEquals(listOf(2, 1, 3), assignments.map { it.bookId })
        assertEquals(listOf("Saga", "Saga", "Saga"), assignments.map { it.seriesName })
        assertEquals(listOf(null, 7, 10), assignments.map { it.seriesEntry })
    }

    @Test
    fun numbersEntriesSequentiallyInNaturalTitleOrder() {
        val books = listOf(
            book(id = 3, title = "Saga Vol 10"),
            book(id = 1, title = "Saga Vol 2"),
            book(id = 2, title = "Saga Vol 1")
        )

        val assignments = SeriesAssignmentPlanner.plan(
            books = books,
            seriesName = "Saga",
            sequential = true,
            startingEntry = 1
        )

        assertEquals(listOf(2, 1, 3), assignments.map { it.bookId })
        assertEquals(listOf(1, 2, 3), assignments.map { it.seriesEntry })
    }

    @Test
    fun supportsCustomSequentialStartingEntry() {
        val books = listOf(
            book(id = 1, title = "Saga Vol 1"),
            book(id = 2, title = "Saga Vol 2")
        )

        val assignments = SeriesAssignmentPlanner.plan(
            books = books,
            seriesName = "Saga",
            sequential = true,
            startingEntry = 5
        )

        assertEquals(listOf(5, 6), assignments.map { it.seriesEntry })
    }

    @Test
    fun breaksTitleTiesById() {
        val books = listOf(
            book(id = 9, title = "Same Title"),
            book(id = 4, title = "Same Title")
        )

        val assignments = SeriesAssignmentPlanner.plan(
            books = books,
            seriesName = "Saga",
            sequential = false
        )

        assertEquals(listOf(4, 9), assignments.map { it.bookId })
    }

    @Test
    fun rejectsNegativeStartingEntryWhenNumberingSequentially() {
        assertThrows(IllegalArgumentException::class.java) {
            SeriesAssignmentPlanner.plan(
                books = listOf(book(id = 1, title = "Saga Vol 1")),
                seriesName = "Saga",
                sequential = true,
                startingEntry = -1
            )
        }
    }

    @Test
    fun rejectsSequentialEntryOverflow() {
        val books = listOf(
            book(id = 1, title = "Saga Vol 1"),
            book(id = 2, title = "Saga Vol 2")
        )

        assertThrows(IllegalArgumentException::class.java) {
            SeriesAssignmentPlanner.plan(
                books = books,
                seriesName = "Saga",
                sequential = true,
                startingEntry = Int.MAX_VALUE
            )
        }
    }

    @Test
    fun allowsSequentialEntriesUpToIntMaxBoundary() {
        val books = listOf(
            book(id = 1, title = "Saga Vol 1"),
            book(id = 2, title = "Saga Vol 2")
        )

        val assignments = SeriesAssignmentPlanner.plan(
            books = books,
            seriesName = "Saga",
            sequential = true,
            startingEntry = Int.MAX_VALUE - 1
        )

        assertEquals(
            listOf(Int.MAX_VALUE - 1, Int.MAX_VALUE),
            assignments.map { it.seriesEntry }
        )
    }

    @Test
    fun blankSeriesNameClearsEntries() {
        val books = listOf(
            book(id = 1, title = "Saga Vol 1", seriesEntry = 3),
            book(id = 2, title = "Saga Vol 2", seriesEntry = null)
        )

        val assignments = SeriesAssignmentPlanner.plan(
            books = books,
            seriesName = "   ",
            sequential = true,
            startingEntry = 1
        )

        assertEquals(listOf("", ""), assignments.map { it.seriesName })
        assertTrue(assignments.all { it.seriesEntry == null })
    }

    @Test
    fun appliesSharedBookTypeToAssignmentsForNonBlankSeries() {
        val books = listOf(
            book(id = 1, title = "Saga Vol 1"),
            book(id = 2, title = "Saga Vol 2")
        )

        val assignments = SeriesAssignmentPlanner.plan(
            books = books,
            seriesName = "Saga",
            sequential = false,
            bookType = "Manga"
        )

        assertEquals(listOf("Manga", "Manga"), assignments.map { it.bookType })
    }

    @Test
    fun doesNotAssignBookTypeWhenClearingSeries() {
        val assignments = SeriesAssignmentPlanner.plan(
            books = listOf(book(id = 1, title = "Saga Vol 1")),
            seriesName = "   ",
            sequential = false,
            bookType = "Manga"
        )

        assertEquals(listOf(null), assignments.map { it.bookType })
    }

    @Test
    fun returnsEmptyListWhenNoBooksAreSelected() {
        val assignments = SeriesAssignmentPlanner.plan(
            books = emptyList(),
            seriesName = "Saga",
            sequential = true,
            startingEntry = 1
        )

        assertTrue(assignments.isEmpty())
    }

    private fun book(
        id: Int,
        title: String,
        seriesEntry: Int? = null
    ) = Book(
        id = id,
        title = title,
        seriesEntry = seriesEntry
    )
}
