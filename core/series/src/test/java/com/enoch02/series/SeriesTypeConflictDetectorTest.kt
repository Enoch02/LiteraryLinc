package com.enoch02.series

import com.enoch02.database.model.Book
import com.enoch02.database.model.Book.Companion.BookType
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class SeriesTypeConflictDetectorTest {

    @Test
    fun returnsNullWhenOtherBooksShareTheEditedType() {
        val conflict = SeriesTypeConflictDetector.find(
            targetBookId = 1,
            seriesName = "Saga",
            bookType = BookType.MANGA.strName,
            allBooks = listOf(
                book(1, "Saga", BookType.MANGA.strName),
                book(2, "Saga", BookType.MANGA.strName)
            )
        )

        assertNull(conflict)
    }

    @Test
    fun returnsConflictingBooksFromSameSeriesOnly() {
        val conflict = SeriesTypeConflictDetector.find(
            targetBookId = 1,
            seriesName = "Saga",
            bookType = BookType.NOVEL.strName,
            allBooks = listOf(
                book(1, "Saga", BookType.MANGA.strName),
                book(2, "Saga", BookType.MANGA.strName),
                book(3, "Other", BookType.MANGA.strName),
                book(4, "Saga", BookType.NOVEL.strName)
            )
        )!!

        assertEquals("Saga", conflict.seriesName)
        assertEquals(BookType.NOVEL.strName, conflict.bookType)
        assertEquals(listOf(2), conflict.conflictingBookIds)
    }

    @Test
    fun matchesSeriesNamesByCanonicalKey() {
        val conflict = SeriesTypeConflictDetector.find(
            targetBookId = 1,
            seriesName = "The Sandman: Preludes",
            bookType = BookType.COMIC.strName,
            allBooks = listOf(
                book(1, "The Sandman: Preludes", BookType.COMIC.strName),
                book(2, "the sandman preludes", BookType.MANGA.strName)
            )
        )!!

        assertEquals(listOf(2), conflict.conflictingBookIds)
    }

    @Test
    fun concreteTypeConflictsWithAnyAndBlankSiblings() {
        val conflict = SeriesTypeConflictDetector.find(
            targetBookId = 1,
            seriesName = "Saga",
            bookType = BookType.MANGA.strName,
            allBooks = listOf(
                book(1, "Saga", BookType.MANGA.strName),
                book(2, "Saga", BookType.ANY.strName),
                book(3, "Saga", ""),
                book(4, "Saga", BookType.MANGA.strName),
                book(5, "Other", BookType.ANY.strName)
            )
        )!!

        assertEquals(listOf(2, 3), conflict.conflictingBookIds)
    }

    @Test
    fun treatsAnyAsUnspecifiedAndDoesNotConflict() {
        val conflict = SeriesTypeConflictDetector.find(
            targetBookId = 1,
            seriesName = "Saga",
            bookType = BookType.ANY.strName,
            allBooks = listOf(
                book(1, "Saga", BookType.ANY.strName),
                book(2, "Saga", BookType.MANGA.strName)
            )
        )

        assertNull(conflict)
    }

    @Test
    fun ignoresCaseAndWhitespaceForKnownTypes() {
        val conflict = SeriesTypeConflictDetector.find(
            targetBookId = 1,
            seriesName = "Saga",
            bookType = " manga ",
            allBooks = listOf(
                book(1, "Saga", BookType.MANGA.strName),
                book(2, "Saga", "MANGA")
            )
        )

        assertNull(conflict)
    }

    @Test
    fun returnsNullForBlankSeriesName() {
        val conflict = SeriesTypeConflictDetector.find(
            targetBookId = 1,
            seriesName = "   ",
            bookType = BookType.NOVEL.strName,
            allBooks = listOf(
                book(1, "", BookType.MANGA.strName),
                book(2, "", BookType.NOVEL.strName)
            )
        )

        assertNull(conflict)
    }

    private fun book(id: Int, seriesName: String, type: String) = Book(
        id = id,
        title = "Book $id",
        seriesName = seriesName,
        type = type
    )
}
