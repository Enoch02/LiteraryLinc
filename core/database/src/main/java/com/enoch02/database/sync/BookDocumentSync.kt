package com.enoch02.database.sync

import com.enoch02.database.model.Book
import com.enoch02.database.model.LLDocument
import com.enoch02.database.model.SeriesSource
import com.enoch02.database.model.SharedMetadataField
import com.enoch02.database.model.hasManualField
import com.enoch02.database.model.withManualField

data class SharedMetadata(
    val title: String,
    val author: String,
    val seriesName: String,
    val seriesEntry: Int?,
    val cover: String
)

fun Book.toSharedMetadata(): SharedMetadata = SharedMetadata(
    title = title,
    author = author,
    seriesName = seriesName,
    seriesEntry = seriesEntry,
    cover = coverImageName.orEmpty()
)

fun LLDocument.toSharedMetadata(): SharedMetadata = SharedMetadata(
    title = name,
    author = author,
    seriesName = seriesName,
    seriesEntry = seriesEntry,
    cover = cover
)

fun changedSharedFields(old: SharedMetadata, new: SharedMetadata): Set<SharedMetadataField> =
    buildSet {
        if (old.title != new.title) add(SharedMetadataField.TITLE)
        if (old.author != new.author) add(SharedMetadataField.AUTHOR)
        if (old.seriesName != new.seriesName) add(SharedMetadataField.SERIES_NAME)
        if (old.seriesEntry != new.seriesEntry) add(SharedMetadataField.SERIES_ENTRY)
        if (old.cover != new.cover) add(SharedMetadataField.COVER)
    }

fun Set<SharedMetadataField>.containsSeriesField(): Boolean =
    SharedMetadataField.SERIES_NAME in this || SharedMetadataField.SERIES_ENTRY in this

object BookDocumentSync {
    fun bookEdited(existing: Book, edited: Book): Pair<Book, Set<SharedMetadataField>> {
        val changedFields = changedSharedFields(
            existing.toSharedMetadata(),
            edited.toSharedMetadata()
        )
        val manualFields = changedFields.fold(existing.manualFields) { mask, field ->
            mask.withManualField(field)
        }
        val updated = edited.copy(
            manualFields = manualFields,
            seriesSource = if (changedFields.containsSeriesField()) {
                SeriesSource.MANUAL.strName
            } else {
                existing.seriesSource
            }
        )
        return updated to changedFields
    }

    fun applyBookEditToDocument(
        editedBook: Book,
        document: LLDocument,
        changedFields: Set<SharedMetadataField>
    ): LLDocument {
        var manualFields = document.manualFields
        var title = document.name
        var author = document.author
        var seriesName = document.seriesName
        var seriesEntry = document.seriesEntry
        var cover = document.cover

        changedFields.forEach { field ->
            manualFields = manualFields.withManualField(field)
            when (field) {
                SharedMetadataField.TITLE -> title = editedBook.title
                SharedMetadataField.AUTHOR -> author = editedBook.author
                SharedMetadataField.SERIES_NAME -> seriesName = editedBook.seriesName
                SharedMetadataField.SERIES_ENTRY -> seriesEntry = editedBook.seriesEntry
                SharedMetadataField.COVER -> cover = editedBook.coverImageName.orEmpty()
            }
        }

        return document.copy(
            name = title,
            author = author,
            seriesName = seriesName,
            seriesEntry = seriesEntry,
            cover = cover,
            manualFields = manualFields,
            seriesSource = if (changedFields.containsSeriesField()) {
                SeriesSource.MANUAL.strName
            } else {
                document.seriesSource
            }
        )
    }

    fun mergeAutomaticDocumentUpdate(
        existing: LLDocument,
        incoming: LLDocument
    ): LLDocument {
        val manualFields = existing.manualFields
        val seriesManual = manualFields.hasManualField(SharedMetadataField.SERIES_NAME) ||
                manualFields.hasManualField(SharedMetadataField.SERIES_ENTRY)

        return incoming.copy(
            name = if (manualFields.hasManualField(SharedMetadataField.TITLE)) {
                existing.name
            } else {
                incoming.name.ifBlank { existing.name }
            },
            author = if (manualFields.hasManualField(SharedMetadataField.AUTHOR)) {
                existing.author
            } else {
                incoming.author.ifBlank { existing.author }
            },
            seriesName = if (manualFields.hasManualField(SharedMetadataField.SERIES_NAME)) {
                existing.seriesName
            } else {
                incoming.seriesName
            },
            seriesEntry = if (manualFields.hasManualField(SharedMetadataField.SERIES_ENTRY)) {
                existing.seriesEntry
            } else {
                incoming.seriesEntry
            },
            cover = if (manualFields.hasManualField(SharedMetadataField.COVER)) {
                existing.cover
            } else {
                incoming.cover.ifBlank { existing.cover }
            },
            seriesSource = if (seriesManual) existing.seriesSource else incoming.seriesSource,
            manualFields = manualFields
        )
    }

    fun syncDocumentToBook(document: LLDocument, book: Book): Book {
        val metadata = document.toSharedMetadata()
        var updated = book

        if (!book.manualFields.hasManualField(SharedMetadataField.TITLE) &&
            metadata.title.isNotBlank()
        ) {
            updated = updated.copy(title = metadata.title)
        }
        if (!book.manualFields.hasManualField(SharedMetadataField.AUTHOR) &&
            metadata.author.isNotBlank()
        ) {
            updated = updated.copy(author = metadata.author)
        }
        if (!book.manualFields.hasManualField(SharedMetadataField.SERIES_NAME)) {
            updated = updated.copy(seriesName = metadata.seriesName)
        }
        if (!book.manualFields.hasManualField(SharedMetadataField.SERIES_ENTRY)) {
            updated = updated.copy(seriesEntry = metadata.seriesEntry)
        }
        if (!book.manualFields.hasManualField(SharedMetadataField.COVER) &&
            metadata.cover.isNotBlank()
        ) {
            updated = updated.copy(coverImageName = metadata.cover)
        }

        val seriesManual = book.manualFields.hasManualField(SharedMetadataField.SERIES_NAME) ||
                book.manualFields.hasManualField(SharedMetadataField.SERIES_ENTRY)
        if (!seriesManual) {
            updated = updated.copy(seriesSource = document.seriesSource)
        }

        return updated
    }

    fun manualFieldsToSyncFromBook(book: Book, document: LLDocument): Set<SharedMetadataField> =
        changedSharedFields(document.toSharedMetadata(), book.toSharedMetadata())
            .filter { book.manualFields.hasManualField(it) }
            .toSet()

    fun applyManualSeriesAssignment(
        book: Book,
        seriesName: String,
        seriesEntry: Int?,
        bookType: String? = null
    ): Book {
        val normalizedName = seriesName.trim()

        return book.copy(
            seriesName = normalizedName,
            seriesEntry = if (normalizedName.isBlank()) null else seriesEntry,
            type = if (normalizedName.isNotBlank() && !bookType.isNullOrBlank()) {
                bookType.trim()
            } else {
                book.type
            },
            manualFields = book.manualFields
                .withManualField(SharedMetadataField.SERIES_NAME)
                .withManualField(SharedMetadataField.SERIES_ENTRY),
            seriesSource = SeriesSource.MANUAL.strName
        )
    }

    fun applyManualSeriesAssignment(
        document: LLDocument,
        seriesName: String,
        seriesEntry: Int?
    ): LLDocument {
        val normalizedName = seriesName.trim()
        return document.copy(
            seriesName = normalizedName,
            seriesEntry = if (normalizedName.isBlank()) null else seriesEntry,
            manualFields = document.manualFields
                .withManualField(SharedMetadataField.SERIES_NAME)
                .withManualField(SharedMetadataField.SERIES_ENTRY),
            seriesSource = SeriesSource.MANUAL.strName
        )
    }

    fun reconcileExistingLink(book: Book, document: LLDocument): Book {
        val bookMetadata = book.toSharedMetadata()
        val documentMetadata = document.toSharedMetadata()
        val differingFields = changedSharedFields(bookMetadata, documentMetadata)
        var manualFields = book.manualFields
        var changedSeries = false

        differingFields.forEach { field ->
            val bookHasValue = when (field) {
                SharedMetadataField.TITLE -> bookMetadata.title.isNotBlank()
                SharedMetadataField.AUTHOR -> bookMetadata.author.isNotBlank()
                SharedMetadataField.SERIES_NAME -> bookMetadata.seriesName.isNotBlank()
                SharedMetadataField.SERIES_ENTRY -> bookMetadata.seriesEntry != null
                SharedMetadataField.COVER -> bookMetadata.cover.isNotBlank()
            }
            if (bookHasValue) {
                manualFields = manualFields.withManualField(field)
                if (field == SharedMetadataField.SERIES_NAME ||
                    field == SharedMetadataField.SERIES_ENTRY
                ) {
                    changedSeries = true
                }
            }
        }

        return book.copy(
            manualFields = manualFields,
            seriesSource = if (changedSeries) {
                SeriesSource.MANUAL.strName
            } else {
                book.seriesSource
            }
        )
    }

    fun reconcileLink(book: Book, document: LLDocument): ReconciledLink {
        val protectedBook = reconcileExistingLink(book, document)
        val fieldsForDocument = manualFieldsToSyncFromBook(protectedBook, document)
        val updatedDocument = if (fieldsForDocument.isEmpty()) {
            document
        } else {
            applyBookEditToDocument(protectedBook, document, fieldsForDocument)
        }
        val syncedBook = syncDocumentToBook(updatedDocument, protectedBook)
        return ReconciledLink(book = syncedBook, document = updatedDocument)
    }
}

data class ReconciledLink(
    val book: Book,
    val document: LLDocument
)

data class ManualSeriesAssignment(
    val bookId: Int,
    val seriesName: String,
    val seriesEntry: Int?,
    val bookType: String? = null
)
