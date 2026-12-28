package com.enoch02.database

import com.enoch02.database.model.Book
import com.enoch02.database.model.Book.Companion.BookType
import com.enoch02.database.model.LLDocument
import com.enoch02.database.model.SeriesSource
import com.enoch02.database.model.SharedMetadataField
import com.enoch02.database.model.hasManualField
import com.enoch02.database.sync.BookDocumentSync
import java.util.Date
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class BookDocumentSyncTest {

    @Test
    fun bookEditMarksChangedFieldsManualAndUpdatesDocument() {
        val existingBook = book(seriesName = "Old Series", seriesEntry = 1)
        val editedBook = existingBook.copy(
            title = "New Title",
            seriesName = "New Series",
            seriesEntry = 2
        )

        val (book, changed) = BookDocumentSync.bookEdited(existingBook, editedBook)
        val document = BookDocumentSync.applyBookEditToDocument(
            editedBook = book,
            document = document(seriesName = "Old Series", seriesEntry = 1),
            changedFields = changed
        )

        assertTrue(book.manualFields.hasManualField(SharedMetadataField.TITLE))
        assertTrue(book.manualFields.hasManualField(SharedMetadataField.SERIES_NAME))
        assertTrue(book.manualFields.hasManualField(SharedMetadataField.SERIES_ENTRY))
        assertFalse(book.manualFields.hasManualField(SharedMetadataField.AUTHOR))
        assertEquals(SeriesSource.MANUAL.strName, book.seriesSource)
        assertEquals("New Title", document.name)
        assertEquals("New Series", document.seriesName)
        assertEquals(2, document.seriesEntry)
        assertEquals(SeriesSource.MANUAL.strName, document.seriesSource)
        assertTrue(document.manualFields.hasManualField(SharedMetadataField.TITLE))
    }

    @Test
    fun automaticDocumentUpdatePreservesManualFields() {
        val existing = document(
            title = "Edited Title",
            seriesName = "Manual Series",
            seriesEntry = 3,
            manualFields = SharedMetadataField.TITLE.bit or
                    SharedMetadataField.SERIES_NAME.bit or
                    SharedMetadataField.SERIES_ENTRY.bit
        ).copy(seriesSource = SeriesSource.MANUAL.strName)
        val incoming = document(
            title = "Scan Title",
            author = "New Author",
            seriesName = "Metadata Series",
            seriesEntry = 9
        ).copy(seriesSource = SeriesSource.METADATA.strName)

        val merged = BookDocumentSync.mergeAutomaticDocumentUpdate(existing, incoming)

        assertEquals("Edited Title", merged.name)
        assertEquals("New Author", merged.author)
        assertEquals("Manual Series", merged.seriesName)
        assertEquals(3, merged.seriesEntry)
        assertEquals(SeriesSource.MANUAL.strName, merged.seriesSource)
    }

    @Test
    fun syncingDocumentToBookPreservesManualBookFields() {
        val book = book(
            title = "My Title",
            seriesName = "My Series",
            seriesEntry = 1,
            manualFields = SharedMetadataField.TITLE.bit or
                    SharedMetadataField.SERIES_NAME.bit or
                    SharedMetadataField.SERIES_ENTRY.bit
        ).copy(seriesSource = SeriesSource.MANUAL.strName)
        val document = document(
            title = "Document Title",
            author = "Document Author",
            seriesName = "Document Series",
            seriesEntry = 5
        ).copy(seriesSource = SeriesSource.METADATA.strName)

        val synced = BookDocumentSync.syncDocumentToBook(document, book)

        assertEquals("My Title", synced.title)
        assertEquals("Document Author", synced.author)
        assertEquals("My Series", synced.seriesName)
        assertEquals(1, synced.seriesEntry)
        assertEquals(SeriesSource.MANUAL.strName, synced.seriesSource)
    }

    @Test
    fun bookEditWithoutSeriesChangePreservesSeriesSource() {
        val existingBook = book(seriesName = "Saga")
            .copy(seriesSource = SeriesSource.FOLDER.strName)
        val editedBook = existingBook.copy(status = "Completed")

        val (book, changed) = BookDocumentSync.bookEdited(existingBook, editedBook)

        assertTrue(changed.isEmpty())
        assertEquals(SeriesSource.FOLDER.strName, book.seriesSource)
    }

    @Test
    fun automaticDocumentUpdateKeepsExistingValuesWhenIncomingIsBlank() {
        val existing = document(
            title = "Existing Title",
            author = "Existing Author",
            cover = "existing-cover.jpg"
        )
        val incoming = document(
            title = "",
            author = "",
            cover = ""
        )

        val merged = BookDocumentSync.mergeAutomaticDocumentUpdate(existing, incoming)

        assertEquals("Existing Title", merged.name)
        assertEquals("Existing Author", merged.author)
        assertEquals("existing-cover.jpg", merged.cover)
    }

    @Test
    fun syncingDocumentToBookUpdatesNonManualFieldsAndGuardsBlankMetadata() {
        val book = book(
            title = "Existing Title",
            author = "Existing Author",
            seriesName = "",
            seriesEntry = null
        )
        val document = document(
            title = "",
            author = "",
            seriesName = "Document Series",
            seriesEntry = 4,
            cover = "doc-cover.jpg"
        ).copy(seriesSource = SeriesSource.METADATA.strName)

        val synced = BookDocumentSync.syncDocumentToBook(document, book)

        assertEquals("Existing Title", synced.title)
        assertEquals("Existing Author", synced.author)
        assertEquals("Document Series", synced.seriesName)
        assertEquals(4, synced.seriesEntry)
        assertEquals("doc-cover.jpg", synced.coverImageName)
        assertEquals(SeriesSource.METADATA.strName, synced.seriesSource)
    }

    @Test
    fun manualSeriesAssignmentForcesSeriesBitsEvenWhenValuesMatch() {
        val book = book(seriesName = "Saga", seriesEntry = 1)
        val assigned = BookDocumentSync.applyManualSeriesAssignment(book, "Saga", 1)

        assertEquals("Saga", assigned.seriesName)
        assertEquals(1, assigned.seriesEntry)
        assertEquals(SeriesSource.MANUAL.strName, assigned.seriesSource)
        assertTrue(assigned.manualFields.hasManualField(SharedMetadataField.SERIES_NAME))
        assertTrue(assigned.manualFields.hasManualField(SharedMetadataField.SERIES_ENTRY))
    }

    @Test
    fun manualSeriesAssignmentTrimsNameAndClearsVolumeWhenBlank() {
        val assigned = BookDocumentSync.applyManualSeriesAssignment(
            book(seriesName = "Old Series", seriesEntry = 4),
            "  Saga  ",
            2
        )

        assertEquals("Saga", assigned.seriesName)
        assertEquals(2, assigned.seriesEntry)

        val clearedBook = BookDocumentSync.applyManualSeriesAssignment(assigned, "   ", 9)
        assertEquals("", clearedBook.seriesName)
        assertNull(clearedBook.seriesEntry)
        assertEquals(SeriesSource.MANUAL.strName, clearedBook.seriesSource)
        assertTrue(clearedBook.manualFields.hasManualField(SharedMetadataField.SERIES_NAME))
        assertTrue(clearedBook.manualFields.hasManualField(SharedMetadataField.SERIES_ENTRY))

        val clearedDocument = BookDocumentSync.applyManualSeriesAssignment(
            document(seriesName = "Old Series", seriesEntry = 4),
            "   ",
            9
        )
        assertEquals("", clearedDocument.seriesName)
        assertNull(clearedDocument.seriesEntry)
        assertEquals(SeriesSource.MANUAL.strName, clearedDocument.seriesSource)
        assertTrue(clearedDocument.manualFields.hasManualField(SharedMetadataField.SERIES_NAME))
        assertTrue(clearedDocument.manualFields.hasManualField(SharedMetadataField.SERIES_ENTRY))
    }

    @Test
    fun manualSeriesAssignmentAppliesBookTypeOnlyWhenSeriesRemainsNonBlank() {
        val assigned = BookDocumentSync.applyManualSeriesAssignment(
            book = book(seriesName = "Old Series", seriesEntry = 4),
            seriesName = "  Saga  ",
            seriesEntry = 2,
            bookType = BookType.MANGA.strName
        )

        assertEquals(BookType.MANGA.strName, assigned.type)

        val clearedBook = BookDocumentSync.applyManualSeriesAssignment(
            book = assigned,
            seriesName = "   ",
            seriesEntry = 9,
            bookType = BookType.NOVEL.strName
        )
        assertEquals(BookType.MANGA.strName, clearedBook.type)
    }

    @Test
    fun manualFieldsToSyncDetectsDocumentMismatchForRetry() {
        val book = book(seriesName = "Saga", manualFields = SharedMetadataField.SERIES_NAME.bit)
        val document = document(seriesName = "Old")

        val fields = BookDocumentSync.manualFieldsToSyncFromBook(book, document)

        assertEquals(setOf(SharedMetadataField.SERIES_NAME), fields)
    }

    @Test
    fun reconcileProtectsNonBlankBookValuesButLeavesBlanksOpen() {
        val book = book(
            title = "Book Title",
            seriesName = "",
            seriesEntry = null
        )
        val document = document(
            title = "Document Title",
            seriesName = "Document Series",
            seriesEntry = 2
        )

        val reconciled = BookDocumentSync.reconcileExistingLink(book, document)

        assertTrue(reconciled.manualFields.hasManualField(SharedMetadataField.TITLE))
        assertFalse(reconciled.manualFields.hasManualField(SharedMetadataField.SERIES_NAME))
        assertFalse(reconciled.manualFields.hasManualField(SharedMetadataField.SERIES_ENTRY))
    }

    @Test
    fun reconcileLinkPropagatesProtectedBookValuesAndFillsBlanksFromDocument() {
        val book = book(
            title = "Book Title",
            author = "",
            seriesName = "Book Series",
            seriesEntry = null
        )
        val document = document(
            title = "Document Title",
            author = "Document Author",
            seriesName = "Document Series",
            seriesEntry = 2
        )

        val reconciled = BookDocumentSync.reconcileLink(book, document)

        assertEquals("Book Title", reconciled.book.title)
        assertEquals("Document Author", reconciled.book.author)
        assertEquals("Book Series", reconciled.book.seriesName)
        assertEquals(2, reconciled.book.seriesEntry)
        assertEquals("Book Title", reconciled.document.name)
        assertEquals("Book Series", reconciled.document.seriesName)
        assertTrue(
            reconciled.document.manualFields.hasManualField(SharedMetadataField.TITLE)
        )
        assertTrue(
            reconciled.document.manualFields.hasManualField(SharedMetadataField.SERIES_NAME)
        )
    }

    private fun book(
        title: String = "Book",
        author: String = "",
        seriesName: String = "",
        seriesEntry: Int? = null,
        manualFields: Int = 0
    ) = Book(
        id = 1,
        title = title,
        author = author,
        seriesName = seriesName,
        seriesEntry = seriesEntry,
        manualFields = manualFields,
        documentMd5 = "doc-1"
    )

    private fun document(
        title: String = "Document",
        author: String = "",
        seriesName: String = "",
        seriesEntry: Int? = null,
        cover: String = "",
        manualFields: Int = 0
    ) = LLDocument(
        id = "doc-1",
        contentUri = null,
        name = title,
        author = author,
        seriesName = seriesName,
        seriesEntry = seriesEntry,
        cover = cover,
        manualFields = manualFields,
        lastRead = Date(),
        type = "CBZ"
    )
}
