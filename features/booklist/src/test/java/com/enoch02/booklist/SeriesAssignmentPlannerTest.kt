package com.enoch02.booklist

import com.enoch02.database.model.Book
import org.junit.Assert.assertEquals
import org.junit.Assert.assertThrows
import org.junit.Assert.assertTrue
import org.junit.Test

class SeriesAssignmentPlannerTest {

    @Test
    fun ordersNaturallyAndPreservesExistingVolumes() {
        val books = listOf(
            book(id = 3, title = "Saga Vol 10", seriesVolume = 10),
            book(id = 1, title = "Saga Vol 2", seriesVolume = 7),
            book(id = 2, title = "Saga Vol 1", seriesVolume = null)
        )

        val assignments = SeriesAssignmentPlanner.plan(
            books = books,
            seriesName = "  Saga  ",
            sequential = false
        )

        assertEquals(listOf(2, 1, 3), assignments.map { it.bookId })
        assertEquals(listOf("Saga", "Saga", "Saga"), assignments.map { it.seriesName })
        assertEquals(listOf(null, 7, 10), assignments.map { it.seriesVolume })
    }

    @Test
    fun numbersVolumesSequentiallyInNaturalTitleOrder() {
        val books = listOf(
            book(id = 3, title = "Saga Vol 10"),
            book(id = 1, title = "Saga Vol 2"),
            book(id = 2, title = "Saga Vol 1")
        )

        val assignments = SeriesAssignmentPlanner.plan(
            books = books,
            seriesName = "Saga",
            sequential = true,
            startingVolume = 1
        )

        assertEquals(listOf(2, 1, 3), assignments.map { it.bookId })
        assertEquals(listOf(1, 2, 3), assignments.map { it.seriesVolume })
    }

    @Test
    fun supportsCustomSequentialStartingVolume() {
        val books = listOf(
            book(id = 1, title = "Saga Vol 1"),
            book(id = 2, title = "Saga Vol 2")
        )

        val assignments = SeriesAssignmentPlanner.plan(
            books = books,
            seriesName = "Saga",
            sequential = true,
            startingVolume = 5
        )

        assertEquals(listOf(5, 6), assignments.map { it.seriesVolume })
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
    fun rejectsNegativeStartingVolumeWhenNumberingSequentially() {
        assertThrows(IllegalArgumentException::class.java) {
            SeriesAssignmentPlanner.plan(
                books = listOf(book(id = 1, title = "Saga Vol 1")),
                seriesName = "Saga",
                sequential = true,
                startingVolume = -1
            )
        }
    }

    @Test
    fun blankSeriesNameClearsVolumes() {
        val books = listOf(
            book(id = 1, title = "Saga Vol 1", seriesVolume = 3),
            book(id = 2, title = "Saga Vol 2", seriesVolume = null)
        )

        val assignments = SeriesAssignmentPlanner.plan(
            books = books,
            seriesName = "   ",
            sequential = true,
            startingVolume = 1
        )

        assertEquals(listOf("", ""), assignments.map { it.seriesName })
        assertTrue(assignments.all { it.seriesVolume == null })
    }

    @Test
    fun returnsEmptyListWhenNoBooksAreSelected() {
        val assignments = SeriesAssignmentPlanner.plan(
            books = emptyList(),
            seriesName = "Saga",
            sequential = true,
            startingVolume = 1
        )

        assertTrue(assignments.isEmpty())
    }

    private fun book(
        id: Int,
        title: String,
        seriesVolume: Int? = null
    ) = Book(
        id = id,
        title = title,
        seriesVolume = seriesVolume
    )
}
