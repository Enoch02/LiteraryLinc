package com.enoch02.series

import com.enoch02.database.model.LLDocument
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class SeriesNavigationTest {

    @Test
    fun returnsNextDocumentBySeriesEntry() {
        val current = document("2", "Book Two", seriesName = "Saga", seriesEntry = 2)
        val next = document("3", "Book Three", seriesName = "Saga", seriesEntry = 3)
        val previous = document("1", "Book One", seriesName = "Saga", seriesEntry = 1)

        val result = SeriesNavigation.nextDocument(
            current = current,
            documents = listOf(next, current, previous)
        )

        assertEquals(next, result)
    }

    @Test
    fun returnsNullForLastDocumentInSeries() {
        val first = document("1", "Book One", seriesName = "Saga", seriesEntry = 1)
        val last = document("2", "Book Two", seriesName = "Saga", seriesEntry = 2)

        val result = SeriesNavigation.nextDocument(
            current = last,
            documents = listOf(last, first)
        )

        assertNull(result)
    }

    @Test
    fun returnsNullWithoutSeriesName() {
        val current = document("1", "Book One")
        val other = document("2", "Book Two")

        val result = SeriesNavigation.nextDocument(
            current = current,
            documents = listOf(current, other)
        )

        assertNull(result)
    }

    @Test
    fun matchesNormalizedSeriesNameVariants() {
        val current = document(
            "1",
            "Cafe Society One",
            seriesName = "Café Society",
            seriesEntry = 1
        )
        val next = document(
            "2",
            "Cafe Society Two",
            seriesName = "  cafe-society  ",
            seriesEntry = 2
        )

        val result = SeriesNavigation.nextDocument(
            current = current,
            documents = listOf(next, current)
        )

        assertEquals(next, result)
    }

    @Test
    fun putsNullEntriesLastAndTieBreaksByTitle() {
        val first = document("1", "Book One", seriesName = "Saga", seriesEntry = 1)
        val second = document("2", "Book Two", seriesName = "Saga", seriesEntry = 2)
        val alpha = document("3", "Alpha", seriesName = "Saga", seriesEntry = null)
        val zeta = document("4", "Zeta", seriesName = "Saga", seriesEntry = null)
        val documents = listOf(zeta, second, first, alpha)

        assertEquals(
            alpha,
            SeriesNavigation.nextDocument(current = second, documents = documents)
        )
        assertEquals(
            zeta,
            SeriesNavigation.nextDocument(current = alpha, documents = documents)
        )
        assertNull(SeriesNavigation.nextDocument(current = zeta, documents = documents))
    }

    @Test
    fun ignoresDocumentsFromOtherSeries() {
        val current = document("1", "Saga One", seriesName = "Saga", seriesEntry = 1)
        val next = document("2", "Saga Two", seriesName = "Saga", seriesEntry = 2)
        val other = document("3", "Other One", seriesName = "Other", seriesEntry = 1)

        val result = SeriesNavigation.nextDocument(
            current = current,
            documents = listOf(current, other, next)
        )

        assertEquals(next, result)
    }

    @Test
    fun includesCurrentWhenMissingFromDocuments() {
        val current = document("2", "Book Two", seriesName = "Saga", seriesEntry = 2)
        val next = document("3", "Book Three", seriesName = "Saga", seriesEntry = 3)
        val previous = document("1", "Book One", seriesName = "Saga", seriesEntry = 1)

        val result = SeriesNavigation.nextDocument(
            current = current,
            documents = listOf(previous, next)
        )

        assertEquals(next, result)
    }

    @Test
    fun returnsNullWhenCurrentIsOnlySeriesDocument() {
        val current = document("1", "Book One", seriesName = "Saga", seriesEntry = 1)

        val result = SeriesNavigation.nextDocument(
            current = current,
            documents = listOf(current)
        )

        assertNull(result)
    }

    private fun document(
        id: String,
        name: String,
        seriesName: String = "",
        seriesEntry: Int? = null
    ) = LLDocument(
        id = id,
        contentUri = null,
        name = name,
        seriesName = seriesName,
        seriesEntry = seriesEntry,
        lastRead = null,
        type = "EPUB"
    )
}
