package com.enoch02.series

import com.enoch02.database.model.Book
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class BookTitleSeriesGeneratorTest {

    @Test
    fun groupsUnlinkedCandidatesAndExcludesLinkedOnes() {
        val anchorBook = book(
            id = 1,
            title = "Saga Vol 2",
            author = "Fiona Staples",
            documentMd5 = "current-doc"
        )
        val allBooks = listOf(
            anchorBook,
            book(id = 2, title = "Saga Vol 1", author = "Fiona Staples"),
            book(id = 3, title = "Saga Vol 3", documentMd5 = "missing-doc"),
            book(id = 4, title = "Saga Vol 4", documentMd5 = "linked-doc"),
            book(id = 5, title = "Other Vol 1")
        )

        val proposal = BookTitleSeriesGenerator.generateForBook(
            anchor = SeriesGenerationAnchor(
                bookId = 1,
                title = "Saga Vol 2",
                author = "Fiona Staples"
            ),
            allBooks = allBooks,
            linkedDocumentIds = setOf("current-doc", "linked-doc")
        )!!

        assertEquals("Saga", proposal.seriesName)
        assertEquals(listOf(2, 1, 3), proposal.items.map { it.bookId })
        assertEquals(listOf(1, 2, 3), proposal.items.map { it.volume })
        assertTrue(proposal.items.first { it.isCurrentBook }.bookId == 1)
        assertTrue(proposal.items.filterNot { it.isCurrentBook }.none { it.bookId == 4 })
    }

    @Test
    fun hintedSeriesNameMatchesTitlesStartingWithHint() {
        val allBooks = listOf(
            book(
                id = 10,
                title = "Saga: Deluxe Edition",
                author = "Fiona Staples",
                documentMd5 = "current-doc"
            ),
            book(id = 11, title = "Saga Deluxe Vol 1"),
            book(id = 12, title = "saga deluxe vol 3"),
            book(id = 13, title = "Saga Vol 9")
        )

        val proposal = BookTitleSeriesGenerator.generateForBook(
            anchor = SeriesGenerationAnchor(
                bookId = 10,
                title = "Saga: Deluxe Edition",
                author = "Fiona Staples",
                seriesName = "Saga Deluxe",
                seriesVolume = 2
            ),
            allBooks = allBooks,
            linkedDocumentIds = setOf("current-doc")
        )!!

        assertEquals("Saga Deluxe", proposal.seriesName)
        assertEquals(listOf(11, 10, 12), proposal.items.map { it.bookId })
        assertEquals(listOf(1, 2, 3), proposal.items.map { it.volume })
    }

    @Test
    fun inferredMatchingUsesAnchorFormVolumeWhenTitleHasNoVolume() {
        val allBooks = listOf(
            book(id = 1, title = "Saga", documentMd5 = "current-doc"),
            book(id = 2, title = "Saga Vol 1")
        )

        val proposal = BookTitleSeriesGenerator.generateForBook(
            anchor = SeriesGenerationAnchor(
                bookId = 1,
                title = "Saga",
                seriesVolume = 4
            ),
            allBooks = allBooks,
            linkedDocumentIds = setOf("current-doc")
        )!!

        assertEquals("Saga", proposal.seriesName)
        assertEquals(listOf(2, 1), proposal.items.map { it.bookId })
        assertEquals(listOf(1, 4), proposal.items.map { it.volume })
    }

    @Test
    fun prefersLongestCommonBaseOverBroaderShorterBase() {
        val allBooks = listOf(
            book(id = 1, title = "Album A 1"),
            book(id = 2, title = "Album A 2"),
            book(id = 3, title = "Album B 3")
        )

        val proposal = BookTitleSeriesGenerator.generateForBook(
            anchor = SeriesGenerationAnchor(bookId = 1, title = "Album A 1"),
            allBooks = allBooks,
            linkedDocumentIds = emptySet()
        )!!

        assertEquals("Album A", proposal.seriesName)
        assertEquals(listOf(1, 2), proposal.items.map { it.bookId })
        assertEquals(listOf(1, 2), proposal.items.map { it.volume })
    }

    @Test
    fun stripsExtensionsAndReleaseTagsBeforeMatching() {
        val allBooks = listOf(
            book(id = 1, title = "Saga Vol 2.cbz", documentMd5 = "current-doc"),
            book(id = 2, title = "Saga Vol 1 (Digital).cbz"),
            book(id = 3, title = "Saga Vol 3 [v2].epub")
        )

        val proposal = BookTitleSeriesGenerator.generateForBook(
            anchor = SeriesGenerationAnchor(bookId = 1, title = "Saga Vol 2.cbz"),
            allBooks = allBooks,
            linkedDocumentIds = setOf("current-doc")
        )!!

        assertEquals("Saga", proposal.seriesName)
        assertEquals(listOf(2, 1, 3), proposal.items.map { it.bookId })
        assertEquals(listOf(1, 2, 3), proposal.items.map { it.volume })
    }

    @Test
    fun returnsNullWhenNoUnlinkedCandidateMatches() {
        val allBooks = listOf(
            book(id = 1, title = "Saga Vol 1", documentMd5 = "current-doc"),
            book(id = 2, title = "Saga Vol 2", documentMd5 = "linked-doc"),
            book(id = 3, title = "Other Vol 2"),
            book(id = 4, title = "Saga Special")
        )

        val proposal = BookTitleSeriesGenerator.generateForBook(
            anchor = SeriesGenerationAnchor(bookId = 1, title = "Saga Vol 1"),
            allBooks = allBooks,
            linkedDocumentIds = setOf("current-doc", "linked-doc")
        )

        assertNull(proposal)
    }

    private fun book(
        id: Int,
        title: String,
        author: String = "",
        documentMd5: String? = null,
        seriesName: String = "",
        seriesVolume: Int? = null
    ) = Book(
        id = id,
        title = title,
        author = author,
        documentMd5 = documentMd5,
        seriesName = seriesName,
        seriesVolume = seriesVolume
    )
}
