package com.enoch02.database.sync

import androidx.room.withTransaction
import com.enoch02.database.DocumentDatabase
import com.enoch02.database.LiteraryLincDatabase
import com.enoch02.database.dao.BookDao
import com.enoch02.database.dao.DocumentDao
import com.enoch02.database.model.Book
import com.enoch02.database.model.LLDocument
import javax.inject.Inject
import javax.inject.Singleton
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.flow.first

/**
 * Owns two-way synchronisation for shared Book/Document metadata.
 *
 * The two Room databases cannot share a transaction, so writes are transactional per database
 * and idempotent across databases.
 */
@Singleton
class BookDocumentDataManager @Inject constructor(
    private val bookDatabase: LiteraryLincDatabase,
    private val bookDao: BookDao,
    private val documentDatabase: DocumentDatabase,
    private val documentDao: DocumentDao
) {
    /** Persists a booklist edit and propagates changed fields to the linked document. */
    suspend fun updateBookFromBooklist(updatedBook: Book): Book {
        val id = updatedBook.id ?: return updatedBook
        val existingBook = bookDao.getBookById(id)
        val (bookWithManualFields, _) =
            BookDocumentSync.bookEdited(existingBook, updatedBook)

        bookDao.updateBook(bookWithManualFields)

        val document = bookWithManualFields.documentMd5
            ?.let { documentDao.getDocument(it) }

        if (document != null) {
            val fieldsToPropagate = BookDocumentSync.manualFieldsToSyncFromBook(
                bookWithManualFields,
                document
            )
            if (fieldsToPropagate.isNotEmpty()) {
                documentDao.updateDocument(
                    BookDocumentSync.applyBookEditToDocument(
                        editedBook = bookWithManualFields,
                        document = document,
                        changedFields = fieldsToPropagate
                    )
                )
            }
        }

        return bookWithManualFields
    }

    /** Assigns a series from the booklist and marks the series fields manual. */
    suspend fun assignSeriesManually(
        bookId: Int,
        seriesName: String,
        seriesEntry: Int?,
        bookType: String? = null
    ) = assignSeriesManually(
        listOf(ManualSeriesAssignment(bookId, seriesName, seriesEntry, bookType))
    )

    /** Assigns series values to multiple books and their linked documents. */
    suspend fun assignSeriesManually(assignments: List<ManualSeriesAssignment>) {
        val pendingDocumentUpdates = mutableListOf<PendingDocumentSeriesUpdate>()

        bookDatabase.withTransaction {
            assignments.forEach { assignment ->
                try {
                    val existingBook = bookDao.getBookByIdOrNull(assignment.bookId)
                        ?: return@forEach
                    val assignedBook = BookDocumentSync.applyManualSeriesAssignment(
                        existingBook,
                        seriesName = assignment.seriesName,
                        seriesEntry = assignment.seriesEntry,
                        bookType = assignment.bookType
                    )
                    bookDao.updateBook(assignedBook)
                    assignedBook.documentMd5?.let { documentMd5 ->
                        pendingDocumentUpdates += PendingDocumentSeriesUpdate(
                            documentMd5 = documentMd5,
                            assignment = assignment
                        )
                    }
                } catch (e: CancellationException) {
                    throw e
                } catch (e: Exception) {
                    throw IllegalStateException(
                        "Failed to assign series for book ${assignment.bookId}",
                        e
                    )
                }
            }
        }

        documentDatabase.withTransaction {
            pendingDocumentUpdates.forEach { pending ->
                try {
                    val document = documentDao.getDocument(pending.documentMd5)
                    if (document != null) {
                        documentDao.updateDocument(
                            BookDocumentSync.applyManualSeriesAssignment(
                                document,
                                seriesName = pending.assignment.seriesName,
                                seriesEntry = pending.assignment.seriesEntry
                            )
                        )
                    }
                } catch (e: CancellationException) {
                    throw e
                } catch (e: Exception) {
                    throw IllegalStateException(
                        "Failed to assign series for book ${pending.assignment.bookId}",
                        e
                    )
                }
            }
        }
    }

    /**
     * Persists an automatically produced document update while preserving manual document fields,
     * then propagates the result to the linked book.
     */
    suspend fun saveDocumentAfterAutomaticUpdate(incoming: LLDocument): LLDocument {
        val existing = documentDao.getDocument(incoming.id)
        val document = if (existing == null) {
            incoming
        } else {
            BookDocumentSync.mergeAutomaticDocumentUpdate(existing, incoming)
        }

        if (existing == null) {
            documentDao.insertDocument(document)
        } else {
            documentDao.updateDocument(document)
        }

        syncDocumentToLinkedBook(document)
        return document
    }

    /** Copies non-manual shared metadata from the document to its linked book. */
    suspend fun syncDocumentToLinkedBook(document: LLDocument) {
        val book = bookDao.getBookByMd5(document.id) ?: return
        val syncedBook = BookDocumentSync.syncDocumentToBook(document, book)
        if (syncedBook != book) {
            bookDao.updateBook(syncedBook)
        }
    }

    /**
     * Protects pre-existing differing book metadata after the schema migration.
     * Blank/null book values are left unprotected so document metadata can fill them.
     * Reloads the persisted book so a stale snapshot cannot clear manual-field protection.
     */
    suspend fun reconcileExistingLink(book: Book): Book {
        val currentBook = book.id?.let { bookDao.getBookByIdFlow(it).first() } ?: book
        val document = currentBook.documentMd5?.let { documentDao.getDocument(it) }
            ?: return currentBook
        val reconciled = BookDocumentSync.reconcileLink(currentBook, document)
        if (reconciled.document != document) {
            documentDao.updateDocument(reconciled.document)
        }
        if (reconciled.book != currentBook) {
            bookDao.updateBook(reconciled.book)
        }
        return reconciled.book
    }

    /** Reconciles all currently linked books. Intended for one-time post-upgrade backfill. */
    suspend fun reconcileExistingLinks() {
        bookDao.getBooksNonFlow().forEach { book ->
            reconcileExistingLink(book)
        }
    }
}

private data class PendingDocumentSeriesUpdate(
    val documentMd5: String,
    val assignment: ManualSeriesAssignment
)
