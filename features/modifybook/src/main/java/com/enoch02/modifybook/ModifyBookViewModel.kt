package com.enoch02.modifybook

import android.net.Uri
import androidx.lifecycle.ViewModel
import com.enoch02.coverfile.BookCoverRepository
import com.enoch02.database.dao.BookDao
import com.enoch02.database.dao.DocumentDao
import com.enoch02.database.model.Book
import com.enoch02.database.model.SeriesSource
import com.enoch02.database.model.SharedMetadataField
import com.enoch02.database.sync.BookDocumentDataManager
import com.enoch02.database.sync.ManualSeriesAssignment
import com.enoch02.resources.library.LibraryDeletionRepository
import com.enoch02.series.BookTitleSeriesGenerator
import com.enoch02.series.SeriesGenerationAnchor
import com.enoch02.series.SeriesGenerationProposal
import com.enoch02.series.SeriesTypeConflict
import com.enoch02.series.SeriesTypeConflictDetector
import com.enoch02.series.normalizeSeriesName
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.withContext
import javax.inject.Inject

@HiltViewModel
class ModifyBookViewModel @Inject constructor(
    private val bookDao: BookDao,
    private val documentDao: DocumentDao,
    private val bookDocumentDataManager: BookDocumentDataManager,
    private val bookCoverRepository: BookCoverRepository,
    private val libraryDeletionRepository: LibraryDeletionRepository
) : ViewModel() {
    private val covers = bookCoverRepository.latestCoverPath

    suspend fun getBook(id: Int): Book {
        return withContext(Dispatchers.IO) {
            bookDao.getBookById(id)
        }
    }

    suspend fun getCover(coverName: String): String? = covers.first()[coverName]

    suspend fun generateSeriesPreview(
        bookId: Int,
        title: String,
        author: String,
        seriesName: String,
        seriesEntry: Int?,
        bookType: String = ""
    ): SeriesGenerationProposal? = withContext(Dispatchers.IO) {
        generateSeriesProposal(
            anchor = SeriesGenerationAnchor(
                bookId = bookId,
                title = title,
                author = author,
                seriesName = seriesName,
                seriesEntry = seriesEntry,
                bookType = bookType
            ),
            loadBooks = { bookDao.getBooksNonFlow() },
            loadLinkedDocumentIds = { documentDao.getDocumentIds() }
        )
    }

    suspend fun applyGeneratedSeries(
        assignments: List<ManualSeriesAssignment>
    ): Result<Unit> = withContext(Dispatchers.IO) {
        runCatching { bookDocumentDataManager.assignSeriesManually(assignments) }
    }

    suspend fun findSeriesTypeConflict(
        bookId: Int,
        originalSeriesName: String,
        originalBookType: String,
        seriesName: String,
        bookType: String
    ): SeriesTypeConflict? = withContext(Dispatchers.IO) {
        val seriesChanged =
            normalizeSeriesName(seriesName) != normalizeSeriesName(originalSeriesName)
        if (bookType == originalBookType && !seriesChanged) {
            return@withContext null
        }

        SeriesTypeConflictDetector.find(
            targetBookId = bookId,
            seriesName = seriesName,
            bookType = bookType,
            allBooks = bookDao.getBooksNonFlow()
        )
    }

    suspend fun applyBookTypeToSeries(
        seriesName: String,
        bookType: String
    ): Result<Unit> = withContext(Dispatchers.IO) {
        runCatching {
            val seriesKey = normalizeSeriesName(seriesName)
            val targetType = bookType.trim()
            if (seriesKey.isEmpty() || targetType.isEmpty()) return@runCatching

            bookDao.getBooksNonFlow()
                .filter { book ->
                    normalizeSeriesName(book.seriesName) == seriesKey &&
                            book.type != targetType
                }
                .forEach { book ->
                    bookDocumentDataManager.updateBookFromBooklist(
                        book.copy(type = targetType)
                    )
                }
        }
    }

    suspend fun addBook(
        title: String,
        author: String,
        pagesRead: String,
        pageCount: String,
        dateStarted: Long?,
        dateCompleted: Long?,
        timesReread: String,
        personalRating: String,
        isbn: String,
        genre: String,
        type: String,
        coverImageUri: Uri?,
        notes: String,
        status: String,
        volumesRead: String,
        totalVolumes: String,
        seriesName: String = "",
        seriesEntry: String = "",
        chaptersRead: String = "0",
        totalChapters: String = "0"
    ): Result<Unit> {
        try {
            val fileName = coverImageUri?.let { bookCoverRepository.copyCover(it) }
            val newBook = Book.createBook(
                title = title,
                author = author,
                pagesRead = pagesRead,
                pageCount = pageCount,
                dateStarted = dateStarted,
                dateCompleted = dateCompleted,
                timesReread = timesReread,
                personalRating = personalRating,
                isbn = isbn,
                genre = genre,
                type = type,
                coverImageName = fileName,
                notes = notes,
                status = status,
                volumesRead = volumesRead,
                totalVolumes = totalVolumes,
                seriesName = seriesName,
                seriesEntry = seriesEntry,
                chaptersRead = chaptersRead,
                totalChapters = totalChapters,
                seriesSource = if (seriesName.isNotBlank()) {
                    SeriesSource.MANUAL.strName
                } else {
                    SeriesSource.NONE.strName
                },
                manualFields = if (seriesName.isNotBlank()) {
                    SharedMetadataField.SERIES_NAME.bit or
                            SharedMetadataField.SERIES_ENTRY.bit
                } else {
                    0
                }
            )

            bookDao.insertBook(newBook)
        } catch (e: Exception) {
            return Result.failure(e)
        }

        return Result.success(Unit)
    }

    suspend fun updateBook(
        id: Int,
        title: String,
        author: String,
        pagesRead: String,
        pageCount: String,
        dateStarted: Long?,
        dateCompleted: Long?,
        timesReread: String,
        personalRating: String,
        isbn: String,
        genre: String,
        type: String,
        coverImageUri: Uri?,
        coverImageName: String?,
        notes: String,
        status: String,
        volumesRead: String,
        totalVolumes: String,
        documentMd5: String?,
        seriesName: String = "",
        seriesEntry: String = "",
        chaptersRead: String = "0",
        totalChapters: String = "0"
    ): Result<Unit> {
        try {
            val existingBook = bookDao.getBookById(id)
            val fileName = coverImageUri?.let { bookCoverRepository.copyCover(it) }
            val book = Book.createBook(
                id = id,
                title = title,
                author = author,
                pagesRead = pagesRead,
                pageCount = pageCount,
                dateStarted = dateStarted,
                dateCompleted = dateCompleted,
                timesReread = timesReread,
                personalRating = personalRating,
                isbn = isbn,
                genre = genre,
                type = type,
                coverImageName = if (coverImageUri == null) coverImageName else fileName,
                notes = notes,
                status = status,
                volumesRead = volumesRead,
                totalVolumes = totalVolumes,
                documentMd5 = documentMd5,
                seriesName = seriesName,
                seriesEntry = seriesEntry,
                chaptersRead = chaptersRead,
                totalChapters = totalChapters,
                seriesSource = existingBook.seriesSource,
                manualFields = existingBook.manualFields
            )

            bookDocumentDataManager.updateBookFromBooklist(book)
            if (!coverImageName.isNullOrBlank() && coverImageName != book.coverImageName) {
                libraryDeletionRepository.deleteCoverIfUnused(coverImageName)
            }
        } catch (e: Exception) {
            return Result.failure(e)
        }

        return Result.success(Unit)
    }
}

internal suspend fun generateSeriesProposal(
    anchor: SeriesGenerationAnchor,
    loadBooks: suspend () -> List<Book>,
    loadLinkedDocumentIds: suspend () -> List<String>
): SeriesGenerationProposal? = BookTitleSeriesGenerator.generateForBook(
    anchor = anchor,
    allBooks = loadBooks(),
    linkedDocumentIds = loadLinkedDocumentIds().toSet()
)