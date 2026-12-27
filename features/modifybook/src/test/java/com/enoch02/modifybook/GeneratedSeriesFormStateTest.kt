package com.enoch02.modifybook

import com.enoch02.database.model.Book
import org.junit.Assert.assertEquals
import org.junit.Assert.assertSame
import org.junit.Test

class GeneratedSeriesFormStateTest {

    @Test
    fun refreshesSeriesAndTypeFromPersistedBook() {
        val persistedBook = Book(
            id = 4,
            title = "Saga Vol 2",
            seriesName = "Saga",
            seriesEntry = 2,
            type = "Manga"
        )

        val state = generatedSeriesFormState(persistedBook)

        assertSame(persistedBook, state.book)
        assertEquals("Saga", state.seriesName)
        assertEquals("2", state.seriesEntry)
        assertEquals("Manga", state.bookType)
    }

    @Test
    fun mapsMissingSeriesEntryToBlankText() {
        val persistedBook = Book(
            id = 5,
            title = "Saga",
            seriesName = "Saga",
            seriesEntry = null,
            type = "Novel"
        )

        val state = generatedSeriesFormState(persistedBook)

        assertEquals("Saga", state.seriesName)
        assertEquals("", state.seriesEntry)
        assertEquals("Novel", state.bookType)
    }
}
