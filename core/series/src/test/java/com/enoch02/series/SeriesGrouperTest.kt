package com.enoch02.series

import com.enoch02.database.model.Book
import com.enoch02.database.model.LLDocument
import java.util.Date
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Test

class SeriesGrouperTest {

    @Test
    fun groupsOnlyPersistedSeries() {
        val books = listOf(
            Book(id = 1, title = "Fallback Vol. 1"),
            Book(id = 2, title = "Fallback Vol. 2")
        )

        val grouping = SeriesGrouper.groupBooks(books)

        assertTrue(grouping.groups.isEmpty())
        assertEquals(listOf(1, 2), grouping.ungrouped.map { it.id })
    }

    @Test
    fun groupsBooksByPersistedSeriesFields() {
        val books = listOf(
            Book(id = 1, title = "Saga 2", seriesName = "Saga", seriesVolume = 2),
            Book(id = 2, title = "Saga 1", seriesName = "Saga", seriesVolume = 1)
        )

        val grouping = SeriesGrouper.groupBooks(books)

        assertEquals(1, grouping.groups.size)
        assertEquals("Saga", grouping.groups.single().name)
        assertEquals(listOf(2, 1), grouping.groups.single().items.map { it.id })
        assertTrue(grouping.ungrouped.isEmpty())
    }

    @Test
    fun singlePersistedSeriesItemStaysUngrouped() {
        val books = listOf(
            Book(id = 1, title = "Solo", seriesName = "Solo", seriesVolume = 1)
        )

        val grouping = SeriesGrouper.groupBooks(books)

        assertTrue(grouping.groups.isEmpty())
        assertEquals(listOf(1), grouping.ungrouped.map { it.id })
    }

    @Test
    fun groupsDocumentsByPersistedSeriesFields() {
        val documents = listOf(
            document("1", "002", seriesName = "Saga", seriesVolume = 2),
            document("2", "001", seriesName = "Saga", seriesVolume = 1)
        )

        val grouping = SeriesGrouper.groupDocuments(documents)

        assertEquals(1, grouping.groups.size)
        assertEquals("Saga", grouping.groups.single().name)
        assertEquals(listOf("2", "1"), grouping.groups.single().items.map { it.id })
    }

    @Test
    fun bookSuggestionsUseLinkedDocumentSourceFolder() {
        val books = listOf(
            Book(id = 1, title = "001", type = "Comic", documentMd5 = "doc-1"),
            Book(id = 2, title = "002", type = "Comic", documentMd5 = "doc-2")
        )
        val documents = listOf(
            document("doc-1", "001", sourceFolder = "Comics/Saga", type = "CBZ"),
            document("doc-2", "002", sourceFolder = "Comics/Saga", type = "CBZ")
        )

        val suggestion = SeriesGrouper.suggestBooks(books, documents).single()

        assertEquals("Saga", suggestion.name)
        assertEquals(listOf(1, 2), suggestion.items.map { it.item.id })
    }

    @Test
    fun bookSuggestionsUseLinkedImageFolderMetadata() {
        val books = listOf(
            Book(
                id = 1,
                title = "Absolute Wonder Woman 001 (2024) (Digital) (Pyrate-DCP)",
                type = "Any",
                documentMd5 = "doc-1"
            ),
            Book(
                id = 2,
                title = "Absolute Wonder Woman 002 (2025) (Digital) (Pyrate-DCP)",
                type = "Any",
                documentMd5 = "doc-2"
            )
        )
        val documents = listOf(
            document(
                id = "doc-1",
                name = "Absolute Wonder Woman 001 (2024) (Digital) (Pyrate-DCP)",
                sourceFolder = "LiteraryLinc/Absolute Wonder Woman/Absolute Wonder Woman 001 (2024) (Digital) (Pyrate-DCP)",
                type = "IMAGE_FOLDER"
            ),
            document(
                id = "doc-2",
                name = "Absolute Wonder Woman 002 (2025) (Digital) (Pyrate-DCP)",
                sourceFolder = "LiteraryLinc/Absolute Wonder Woman/Absolute Wonder Woman 002 (2025) (Digital) (Pyrate-DCP)",
                type = "IMAGE_FOLDER"
            )
        )

        val suggestion = SeriesGrouper.suggestBooks(books, documents).single()

        assertEquals("Absolute Wonder Woman", suggestion.name)
        assertEquals(listOf(1, 2), suggestion.items.map { it.item.id })
    }

    @Test
    fun bookSeriesDetailMatchesNormalizedSeriesName() {
        val books = listOf(
            Book(id = 1, title = "Saga 2", seriesName = "  SAGA  ", seriesVolume = 2),
            Book(id = 2, title = "Saga 1", seriesName = "Saga", seriesVolume = 1),
            Book(id = 3, title = "Other", seriesName = "Other", seriesVolume = 1)
        )

        val group = SeriesGrouper.bookSeriesDetail(books, "saga")

        assertNotNull(group)
        assertEquals(listOf(2, 1), group!!.items.map { it.id })
    }

    private fun document(
        id: String,
        name: String,
        seriesName: String = "",
        seriesVolume: Int? = null,
        sourceFolder: String = "",
        type: String = "CBZ"
    ) = LLDocument(
        id = id,
        contentUri = null,
        name = name,
        seriesName = seriesName,
        seriesVolume = seriesVolume,
        sourceFolder = sourceFolder,
        lastRead = Date(),
        type = type
    )
}
