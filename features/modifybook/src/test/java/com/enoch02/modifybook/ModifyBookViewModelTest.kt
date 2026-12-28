package com.enoch02.modifybook

import com.enoch02.database.model.Book
import com.enoch02.series.SeriesGenerationAnchor
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class ModifyBookViewModelTest {

    @Test
    fun generateSeriesProposalLoadsBooksAndLinkedDocumentIds() = runBlocking {
        val anchorBook = book(id = 1, title = "Saga Vol 2", documentMd5 = "current-doc")
        val allBooks = listOf(
            anchorBook,
            book(id = 2, title = "Saga Vol 1"),
            book(id = 3, title = "Saga Vol 3", documentMd5 = "linked-doc")
        )

        val proposal = generateSeriesProposal(
            anchor = SeriesGenerationAnchor(
                bookId = anchorBook.id!!,
                title = anchorBook.title,
                author = anchorBook.author
            ),
            loadBooks = { allBooks },
            loadLinkedDocumentIds = { listOf("current-doc", "linked-doc") }
        )!!

        assertEquals("Saga", proposal.seriesName)
        assertEquals(listOf(2, 1), proposal.items.map { it.bookId })
        assertEquals(listOf(1, 2), proposal.items.map { it.entry })
    }

    @Test
    fun generateSeriesProposalCarriesBookTypesIntoProposal() = runBlocking {
        val anchorBook = book(
            id = 1,
            title = "Saga Vol 2",
            type = "Manga",
            documentMd5 = "current-doc"
        )
        val allBooks = listOf(
            anchorBook,
            book(id = 2, title = "Saga Vol 1", type = "Novel")
        )

        val proposal = generateSeriesProposal(
            anchor = SeriesGenerationAnchor(
                bookId = anchorBook.id!!,
                title = anchorBook.title,
                author = anchorBook.author,
                bookType = anchorBook.type
            ),
            loadBooks = { allBooks },
            loadLinkedDocumentIds = { listOf("current-doc") }
        )!!

        assertEquals(listOf("Novel", "Manga"), proposal.items.map { it.bookType })
    }

    @Test
    fun generateSeriesProposalPropagatesLoaderFailure() = runBlocking {
        val result = runCatching {
            generateSeriesProposal(
                anchor = SeriesGenerationAnchor(bookId = 1, title = "Saga Vol 1"),
                loadBooks = { error("database unavailable") },
                loadLinkedDocumentIds = { emptyList() }
            )
        }

        assertEquals("database unavailable", result.exceptionOrNull()?.message)
    }

    @Test
    fun generateSeriesProposalReturnsNullWhenNothingMatches() = runBlocking {
        val proposal = generateSeriesProposal(
            anchor = SeriesGenerationAnchor(bookId = 1, title = "Saga Vol 1"),
            loadBooks = { listOf(book(id = 1, title = "Saga Vol 1", documentMd5 = "current-doc")) },
            loadLinkedDocumentIds = { listOf("current-doc") }
        )

        assertNull(proposal)
    }

    private fun book(
        id: Int,
        title: String,
        author: String = "",
        documentMd5: String? = null,
        type: String = ""
    ) = Book(
        id = id,
        title = title,
        author = author,
        documentMd5 = documentMd5,
        type = type
    )
}
