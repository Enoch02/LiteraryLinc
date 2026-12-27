package com.enoch02.database.sync

import android.app.Application
import androidx.room.Room
import androidx.test.core.app.ApplicationProvider
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.enoch02.database.DocumentDatabase
import com.enoch02.database.LiteraryLincDatabase
import com.enoch02.database.dao.BookDao
import com.enoch02.database.dao.DocumentDao
import com.enoch02.database.model.Book
import com.enoch02.database.model.Book.Companion.BookType
import com.enoch02.database.model.LLDocument
import com.enoch02.database.model.SeriesSource
import com.enoch02.database.model.SharedMetadataField
import com.enoch02.database.model.hasManualField
import kotlinx.coroutines.runBlocking
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import java.util.Date

@RunWith(AndroidJUnit4::class)
class BookDocumentDataManagerTest {

    private lateinit var application: Application
    private lateinit var bookDatabase: LiteraryLincDatabase
    private lateinit var documentDatabase: DocumentDatabase
    private lateinit var bookDao: BookDao
    private lateinit var documentDao: DocumentDao
    private lateinit var manager: BookDocumentDataManager

    @Before
    fun setUp() {
        application = ApplicationProvider.getApplicationContext()
        bookDatabase = Room.inMemoryDatabaseBuilder(
            application,
            LiteraryLincDatabase::class.java
        ).allowMainThreadQueries().build()
        documentDatabase = Room.inMemoryDatabaseBuilder(
            application,
            DocumentDatabase::class.java
        ).allowMainThreadQueries().build()
        bookDao = bookDatabase.getBookDao()
        documentDao = documentDatabase.getDocumentDao()
        manager = BookDocumentDataManager(
            bookDatabase,
            bookDao,
            documentDatabase,
            documentDao
        )
    }

    @After
    fun tearDown() {
        bookDatabase.close()
        documentDatabase.close()
    }

    @Test
    fun updateBookFromBooklistPropagatesManualEditsAndIsIdempotent() = runBlocking {
        val book = insertBook(
            book(
                title = "Old Title",
                seriesName = "Old Series",
                seriesEntry = 1,
                documentMd5 = DOC_ID
            )
        )
        documentDao.insertDocument(
            document(title = "Old Title", seriesName = "Old Series", seriesEntry = 1)
        )
        val edited = book.copy(
            title = "New Title",
            seriesName = "New Series",
            seriesEntry = 2,
            status = "Completed"
        )

        val first = manager.updateBookFromBooklist(edited)

        val persistedBook = bookDao.getBookById(book.id!!)
        assertTrue(persistedBook.manualFields.hasManualField(SharedMetadataField.TITLE))
        assertTrue(persistedBook.manualFields.hasManualField(SharedMetadataField.SERIES_NAME))
        assertTrue(persistedBook.manualFields.hasManualField(SharedMetadataField.SERIES_ENTRY))
        assertFalse(persistedBook.manualFields.hasManualField(SharedMetadataField.AUTHOR))
        assertEquals(SeriesSource.MANUAL.strName, persistedBook.seriesSource)
        assertEquals("New Title", persistedBook.title)
        assertEquals("Completed", persistedBook.status)

        val persistedDocument = documentDao.getDocument(DOC_ID)!!
        assertEquals("New Title", persistedDocument.name)
        assertEquals("New Series", persistedDocument.seriesName)
        assertEquals(2, persistedDocument.seriesEntry)
        assertEquals(SeriesSource.MANUAL.strName, persistedDocument.seriesSource)
        assertTrue(persistedDocument.manualFields.hasManualField(SharedMetadataField.TITLE))

        val second = manager.updateBookFromBooklist(first)

        assertEquals(first, second)
        assertEquals(persistedBook, bookDao.getBookById(book.id))
        assertEquals(persistedDocument, documentDao.getDocument(DOC_ID))
    }

    @Test
    fun updateBookFromBooklistWithoutSharedChangesLeavesDocumentUntouched() = runBlocking {
        val book = insertBook(
            book(
                title = "Book Title",
                seriesName = "Saga",
                seriesEntry = 1,
                documentMd5 = DOC_ID
            ).copy(seriesSource = SeriesSource.FOLDER.strName)
        )
        val originalDocument = document(
            title = "Book Title",
            seriesName = "Saga",
            seriesEntry = 1
        )
        documentDao.insertDocument(originalDocument)

        val result = manager.updateBookFromBooklist(
            book.copy(status = "Reading")
        )

        assertEquals("Reading", result.status)
        assertEquals(SeriesSource.FOLDER.strName, result.seriesSource)
        assertEquals(0, result.manualFields)
        assertEquals(originalDocument, documentDao.getDocument(DOC_ID))
    }

    @Test
    fun assignSeriesManuallyUpdatesBookAndLinkedDocument() = runBlocking {
        val book = insertBook(
            book(
                title = "Book Title",
                documentMd5 = DOC_ID
            )
        )
        documentDao.insertDocument(document(title = "Book Title"))

        manager.assignSeriesManually(book.id!!, "Saga", 3)
        val firstBook = bookDao.getBookById(book.id)
        val firstDocument = documentDao.getDocument(DOC_ID)!!
        manager.assignSeriesManually(book.id, "Saga", 3)

        val persistedBook = bookDao.getBookById(book.id)
        assertEquals(firstBook, persistedBook)
        assertEquals("Saga", persistedBook.seriesName)
        assertEquals(3, persistedBook.seriesEntry)
        assertEquals(SeriesSource.MANUAL.strName, persistedBook.seriesSource)
        assertTrue(persistedBook.manualFields.hasManualField(SharedMetadataField.SERIES_NAME))
        assertTrue(persistedBook.manualFields.hasManualField(SharedMetadataField.SERIES_ENTRY))

        val persistedDocument = documentDao.getDocument(DOC_ID)!!
        assertEquals(firstDocument, persistedDocument)
        assertEquals("Saga", persistedDocument.seriesName)
        assertEquals(3, persistedDocument.seriesEntry)
        assertEquals(SeriesSource.MANUAL.strName, persistedDocument.seriesSource)
        assertTrue(persistedDocument.manualFields.hasManualField(SharedMetadataField.SERIES_NAME))
        assertTrue(persistedDocument.manualFields.hasManualField(SharedMetadataField.SERIES_ENTRY))
    }

    @Test
    fun assignSeriesManuallyBatchUpdatesBooksAndClearsBlankAssignments() = runBlocking {
        val linkedBook = insertBook(
            book(
                title = "Linked Book",
                documentMd5 = DOC_ID
            )
        )
        val unlinkedBook = insertBook(
            book(
                title = "Unlinked Book",
                seriesName = "Old Series",
                seriesEntry = 5
            )
        )
        documentDao.insertDocument(document(title = "Linked Book"))

        manager.assignSeriesManually(
            listOf(
                ManualSeriesAssignment(
                    linkedBook.id!!,
                    "  Saga  ",
                    2,
                    BookType.MANGA.strName
                ),
                ManualSeriesAssignment(unlinkedBook.id!!, "Saga", 1, BookType.MANGA.strName),
                ManualSeriesAssignment(9_999, "Saga", 3)
            )
        )

        val persistedLinkedBook = bookDao.getBookById(linkedBook.id)
        assertEquals("Saga", persistedLinkedBook.seriesName)
        assertEquals(2, persistedLinkedBook.seriesEntry)
        assertEquals(BookType.MANGA.strName, persistedLinkedBook.type)
        assertEquals(SeriesSource.MANUAL.strName, persistedLinkedBook.seriesSource)
        assertTrue(persistedLinkedBook.manualFields.hasManualField(SharedMetadataField.SERIES_NAME))
        assertTrue(persistedLinkedBook.manualFields.hasManualField(SharedMetadataField.SERIES_ENTRY))

        val persistedDocument = documentDao.getDocument(DOC_ID)!!
        assertEquals("Saga", persistedDocument.seriesName)
        assertEquals(2, persistedDocument.seriesEntry)
        assertEquals("CBZ", persistedDocument.type)
        assertEquals(SeriesSource.MANUAL.strName, persistedDocument.seriesSource)
        assertTrue(persistedDocument.manualFields.hasManualField(SharedMetadataField.SERIES_NAME))
        assertTrue(persistedDocument.manualFields.hasManualField(SharedMetadataField.SERIES_ENTRY))

        val persistedUnlinkedBook = bookDao.getBookById(unlinkedBook.id)
        assertEquals("Saga", persistedUnlinkedBook.seriesName)
        assertEquals(1, persistedUnlinkedBook.seriesEntry)
        assertEquals(BookType.MANGA.strName, persistedUnlinkedBook.type)
        assertEquals(SeriesSource.MANUAL.strName, persistedUnlinkedBook.seriesSource)
        assertTrue(persistedUnlinkedBook.manualFields.hasManualField(SharedMetadataField.SERIES_NAME))
        assertTrue(persistedUnlinkedBook.manualFields.hasManualField(SharedMetadataField.SERIES_ENTRY))

        manager.assignSeriesManually(
            listOf(
                ManualSeriesAssignment(
                    unlinkedBook.id,
                    "   ",
                    7,
                    BookType.NOVEL.strName
                )
            )
        )

        val clearedBook = bookDao.getBookById(unlinkedBook.id)
        assertEquals("", clearedBook.seriesName)
        assertNull(clearedBook.seriesEntry)
        assertEquals(BookType.MANGA.strName, clearedBook.type)
        assertEquals(SeriesSource.MANUAL.strName, clearedBook.seriesSource)
        assertTrue(clearedBook.manualFields.hasManualField(SharedMetadataField.SERIES_NAME))
        assertTrue(clearedBook.manualFields.hasManualField(SharedMetadataField.SERIES_ENTRY))
    }

    @Test
    fun assignSeriesManuallyRollsBackBooksWhenAnAssignmentFails() = runBlocking {
        val first = insertBook(book(title = "First Book"))
        val second = insertBook(book(title = "Second Book"))
        bookDatabase.openHelper.writableDatabase.execSQL(
            """
            CREATE TRIGGER fail_series_update
            BEFORE UPDATE ON books
            WHEN NEW.title = 'Second Book'
            BEGIN
                SELECT RAISE(ABORT, 'forced series update failure');
            END
            """.trimIndent()
        )

        val failure = runCatching {
            manager.assignSeriesManually(
                listOf(
                    ManualSeriesAssignment(first.id!!, "Saga", 1),
                    ManualSeriesAssignment(second.id!!, "Saga", 2)
                )
            )
        }.exceptionOrNull()

        assertTrue(failure is IllegalStateException)
        assertTrue(failure?.message.orEmpty().contains("book ${second.id}"))
        val persistedFirst = bookDao.getBookById(first.id!!)
        assertEquals("", persistedFirst.seriesName)
        assertNull(persistedFirst.seriesEntry)
        val persistedSecond = bookDao.getBookById(second.id!!)
        assertEquals("", persistedSecond.seriesName)
        assertNull(persistedSecond.seriesEntry)
    }

    @Test
    fun saveDocumentAfterAutomaticUpdateInsertsDocumentAndSyncsBook() = runBlocking {
        val book = insertBook(
            book(
                title = "Book Title",
                manualFields = SharedMetadataField.TITLE.bit,
                documentMd5 = DOC_ID
            )
        )

        manager.saveDocumentAfterAutomaticUpdate(
            document(
                title = "Document Title",
                author = "Document Author",
                seriesName = "Document Series",
                seriesEntry = 4
            ).copy(seriesSource = SeriesSource.METADATA.strName)
        )

        val persistedDocument = documentDao.getDocument(DOC_ID)!!
        assertEquals("Document Title", persistedDocument.name)
        assertEquals(SeriesSource.METADATA.strName, persistedDocument.seriesSource)

        val persistedBook = bookDao.getBookById(book.id!!)
        assertEquals("Book Title", persistedBook.title)
        assertEquals("Document Author", persistedBook.author)
        assertEquals("Document Series", persistedBook.seriesName)
        assertEquals(4, persistedBook.seriesEntry)
        assertEquals(SeriesSource.METADATA.strName, persistedBook.seriesSource)
    }

    @Test
    fun saveDocumentAfterAutomaticUpdatePreservesManualDocumentFieldsAndIsIdempotent() = runBlocking {
        val book = insertBook(
            book(
                title = "Linked Book",
                seriesName = "Manual Series",
                seriesEntry = 3,
                manualFields = SharedMetadataField.TITLE.bit or
                        SharedMetadataField.SERIES_NAME.bit or
                        SharedMetadataField.SERIES_ENTRY.bit,
                documentMd5 = DOC_ID
            ).copy(seriesSource = SeriesSource.MANUAL.strName)
        )
        documentDao.insertDocument(
            document(
                title = "Edited Title",
                seriesName = "Manual Series",
                seriesEntry = 3,
                manualFields = SharedMetadataField.TITLE.bit or
                        SharedMetadataField.SERIES_NAME.bit or
                        SharedMetadataField.SERIES_ENTRY.bit
            ).copy(seriesSource = SeriesSource.MANUAL.strName)
        )
        val incoming = document(
            title = "Scan Title",
            author = "New Author",
            seriesName = "Metadata Series",
            seriesEntry = 9
        ).copy(seriesSource = SeriesSource.METADATA.strName)

        val first = manager.saveDocumentAfterAutomaticUpdate(incoming)
        val bookAfterFirst = bookDao.getBookById(book.id!!)
        val second = manager.saveDocumentAfterAutomaticUpdate(incoming)

        assertEquals("Edited Title", first.name)
        assertEquals("New Author", first.author)
        assertEquals("Manual Series", first.seriesName)
        assertEquals(3, first.seriesEntry)
        assertEquals(SeriesSource.MANUAL.strName, first.seriesSource)
        assertEquals(first, second)
        assertEquals(first, documentDao.getDocument(DOC_ID))

        val persistedBook = bookDao.getBookById(book.id)
        assertEquals(bookAfterFirst, persistedBook)
        assertEquals("Linked Book", persistedBook.title)
        assertEquals("Manual Series", persistedBook.seriesName)
        assertEquals(3, persistedBook.seriesEntry)
        assertEquals(SeriesSource.MANUAL.strName, persistedBook.seriesSource)
        assertEquals(
            SharedMetadataField.TITLE.bit or
                    SharedMetadataField.SERIES_NAME.bit or
                    SharedMetadataField.SERIES_ENTRY.bit,
            persistedBook.manualFields
        )
    }

    @Test
    fun reconcileExistingLinkProtectsBookValuesAndBackfillsBlankFields() = runBlocking {
        val book = insertBook(
            book(
                title = "Book Title",
                author = "",
                seriesName = "Book Series",
                seriesEntry = null,
                documentMd5 = DOC_ID
            )
        )
        documentDao.insertDocument(
            document(
                title = "Document Title",
                author = "Document Author",
                seriesName = "Document Series",
                seriesEntry = 2
            )
        )

        val reconciled = manager.reconcileExistingLink(book)

        assertEquals("Book Title", reconciled.title)
        assertEquals("Document Author", reconciled.author)
        assertEquals("Book Series", reconciled.seriesName)
        assertEquals(2, reconciled.seriesEntry)
        assertEquals(SeriesSource.MANUAL.strName, reconciled.seriesSource)
        assertTrue(reconciled.manualFields.hasManualField(SharedMetadataField.TITLE))
        assertTrue(reconciled.manualFields.hasManualField(SharedMetadataField.SERIES_NAME))
        assertFalse(reconciled.manualFields.hasManualField(SharedMetadataField.AUTHOR))

        val persistedBook = bookDao.getBookById(book.id!!)
        assertEquals(reconciled, persistedBook)

        val persistedDocument = documentDao.getDocument(DOC_ID)!!
        assertEquals("Book Title", persistedDocument.name)
        assertEquals("Book Series", persistedDocument.seriesName)
        assertEquals(2, persistedDocument.seriesEntry)
        assertTrue(persistedDocument.manualFields.hasManualField(SharedMetadataField.TITLE))
        assertTrue(persistedDocument.manualFields.hasManualField(SharedMetadataField.SERIES_NAME))
        assertEquals(SeriesSource.MANUAL.strName, persistedDocument.seriesSource)

        val retried = manager.reconcileExistingLink(book)

        assertEquals(reconciled, retried)
        assertEquals(persistedBook, bookDao.getBookById(book.id))
        assertEquals(persistedDocument, documentDao.getDocument(DOC_ID))
    }

    @Test
    fun reconcileExistingLinksProcessesAllLinkedBooks() = runBlocking {
        val first = insertBook(
            book(
                title = "First Book",
                seriesName = "",
                seriesEntry = null,
                documentMd5 = "doc-1"
            )
        )
        val second = insertBook(
            book(
                title = "",
                seriesName = "",
                seriesEntry = null,
                documentMd5 = "doc-2"
            )
        )
        insertBook(book(title = "Unlinked Book"))
        documentDao.insertDocument(
            document(
                title = "First Document",
                seriesName = "First Series",
                seriesEntry = 1,
                id = "doc-1"
            )
        )
        documentDao.insertDocument(
            document(
                title = "Second Document",
                seriesName = "Second Series",
                seriesEntry = 2,
                id = "doc-2"
            )
        )

        manager.reconcileExistingLinks()

        val persistedFirst = bookDao.getBookById(first.id!!)
        assertEquals("First Book", persistedFirst.title)
        assertEquals("First Series", persistedFirst.seriesName)
        assertEquals(1, persistedFirst.seriesEntry)
        assertTrue(persistedFirst.manualFields.hasManualField(SharedMetadataField.TITLE))

        val persistedSecond = bookDao.getBookById(second.id!!)
        assertEquals("Second Document", persistedSecond.title)
        assertEquals("Second Series", persistedSecond.seriesName)
        assertEquals(2, persistedSecond.seriesEntry)
        assertFalse(persistedSecond.manualFields.hasManualField(SharedMetadataField.TITLE))

        val unlinked = bookDao.getBookByTitle("Unlinked Book")!!
        assertEquals(0, unlinked.manualFields)
        assertNull(unlinked.documentMd5)
    }

    @Test
    fun reconcileExistingLinkWithoutDocumentReturnsBookUnchanged() = runBlocking {
        val persisted = insertBook(book(title = "Unlinked Book", documentMd5 = null))

        val result = manager.reconcileExistingLink(persisted)

        assertEquals(persisted, result)
        assertEquals(persisted, bookDao.getBookById(persisted.id!!))
    }

    private suspend fun insertBook(book: Book): Book {
        bookDao.insertBook(book)
        return bookDao.getBookByTitle(book.title)!!
    }

    private fun book(
        title: String = "Book",
        author: String = "",
        seriesName: String = "",
        seriesEntry: Int? = null,
        manualFields: Int = 0,
        documentMd5: String? = null
    ) = Book(
        title = title,
        author = author,
        seriesName = seriesName,
        seriesEntry = seriesEntry,
        manualFields = manualFields,
        documentMd5 = documentMd5
    )

    private fun document(
        title: String = "Document",
        author: String = "",
        seriesName: String = "",
        seriesEntry: Int? = null,
        cover: String = "",
        manualFields: Int = 0,
        id: String = DOC_ID
    ) = LLDocument(
        id = id,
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

    private companion object {
        const val DOC_ID = "doc-1"
    }
}
