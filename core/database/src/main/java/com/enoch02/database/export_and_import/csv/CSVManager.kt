package com.enoch02.database.export_and_import.csv

import android.app.Application
import android.graphics.Bitmap
import android.net.Uri
import android.util.Log
import com.enoch02.coverfile.BookCoverRepository
import com.enoch02.database.dao.BookDao
import com.enoch02.database.export_and_import.BackupImportConflictMode
import com.enoch02.database.model.Book
import com.enoch02.database.model.SeriesSource
import com.enoch02.database.model.SharedMetadataField
import com.enoch02.database.util.Base64Functions
import com.enoch02.database.util.formatEpochAsString
import com.enoch02.database.util.getEpochFromString
import com.opencsv.CSVWriter
import com.opencsv.bean.CsvBindByName
import com.opencsv.bean.CsvToBeanBuilder
import com.opencsv.enums.CSVReaderNullFieldIndicator
import kotlinx.coroutines.flow.first
import java.io.BufferedReader
import java.io.InputStreamReader
import java.io.OutputStreamWriter
import kotlin.uuid.Uuid

private const val TAG = "CSVManager"

class CSVManager(
    private val application: Application,
    private val bookDao: BookDao,
    private val bookCoverRepository: BookCoverRepository
) {
    suspend fun export(uri: Uri, onProgress: suspend (Int) -> Unit = {}) {
        val contentResolver = application.contentResolver
        val outputStream = contentResolver.openOutputStream(uri)
        val books = bookDao.getBooksNonFlow()
        val covers = bookCoverRepository.latestCoverPath
        val total = books.size

        onProgress(0)
        outputStream?.use { stream ->
            OutputStreamWriter(stream).use { writer ->
                CSVWriter(writer).use { csvWriter ->
                    val header = arrayOf(
                        "Title",
                        "Author",
                        "Pages Read",
                        "Page Count",
                        "Volumes Read",
                        "Total Volumes",
                        "Chapters Read",
                        "Total Chapters",
                        "Series",
                        "Series Volume",
                        "Date Started",
                        "Date Completed",
                        "Times Reread",
                        "Personal Rating",
                        "ISBN",
                        "Genre",
                        "Type",
                        "Cover Image[Base64]",
                        "Notes",
                        "Status",
                        "Linked file md5",
                        "Series Source",
                        "Manual Fields"
                    )

                    csvWriter.writeNext(header)
                    books.forEachIndexed { index, it ->
                        val coverImagePath = it.coverImageName
                            ?.let { name -> covers.first()[name] }
                            ?.takeIf { path -> path.isNotBlank() && java.io.File(path).isFile }
                        var encodedImage = ""

                        if (coverImagePath != null) {
                            Base64Functions.encode(coverImagePath).onSuccess { encodedStr ->
                                encodedImage = encodedStr
                            }
                        }

                        val row = arrayOf(
                            it.title,
                            it.author,
                            it.pagesRead.toString(),
                            it.pageCount.toString(),
                            it.volumesRead.toString(),
                            it.totalVolumes.toString(),
                            it.chaptersRead.toString(),
                            it.totalChapters.toString(),
                            it.seriesName,
                            it.seriesVolume?.toString() ?: "",
                            formatEpochAsString(it.dateStarted),
                            formatEpochAsString(it.dateCompleted),
                            it.timesReread.toString(),
                            it.personalRating.toString(),
                            it.isbn,
                            it.genre,
                            it.type,
                            encodedImage,
                            it.notes,
                            it.status,
                            it.documentMd5,
                            it.seriesSource,
                            it.manualFields.toString()
                        )

                        csvWriter.writeNext(row)
                        Log.d(TAG, "export: ${it.title} exported")
                        onProgress(percent(index + 1, total))
                    }
                }
            }
        }
    }

    suspend fun excelFriendlyExport(uri: Uri, onProgress: suspend (Int) -> Unit = {}) {
        val contentResolver = application.contentResolver
        val outputStream = contentResolver.openOutputStream(uri)
        val books = bookDao.getBooksNonFlow().sortedBy { it.title }
        val total = books.size

        onProgress(0)
        outputStream?.use { stream ->
            OutputStreamWriter(stream).use { writer ->
                CSVWriter(writer).use { csvWriter ->
                    val header = arrayOf(
                        "Title",
                        "Author",
                        "Pages Read",
                        "Page Count",
                        "Volumes Read",
                        "Total Volumes",
                        "Chapters Read",
                        "Total Chapters",
                        "Series",
                        "Series Volume",
                        "Date Started",
                        "Date Completed",
                        "Times Reread",
                        "Personal Rating",
                        "ISBN",
                        "Genre",
                        "Type",
                        "Notes",
                        "Status"
                    )

                    csvWriter.writeNext(header)
                    books.forEachIndexed { index, it ->
                        val row = arrayOf(
                            it.title,
                            it.author,
                            it.pagesRead.toString(),
                            it.pageCount.toString(),
                            it.volumesRead.toString(),
                            it.totalVolumes.toString(),
                            it.chaptersRead.toString(),
                            it.totalChapters.toString(),
                            it.seriesName,
                            it.seriesVolume?.toString() ?: "",
                            formatEpochAsString(it.dateStarted),
                            formatEpochAsString(it.dateCompleted),
                            it.timesReread.toString(),
                            it.personalRating.toString(),
                            it.isbn,
                            it.genre,
                            it.type,
                            it.notes,
                            it.status
                        )

                        csvWriter.writeNext(row)
                        Log.d(TAG, "export: ${it.title} exported")
                        onProgress(percent(index + 1, total))
                    }
                }
            }
        }
    }

    suspend fun import(
        uri: Uri,
        conflictMode: BackupImportConflictMode = BackupImportConflictMode.SKIP,
        onProgress: suspend (Int) -> Unit = {}
    ): Result<Unit> {
        try {
            val inputStream = application.contentResolver.openInputStream(uri)
            inputStream?.use { stream ->
                val reader = BufferedReader(InputStreamReader(stream))
                val csvBean = CsvToBeanBuilder<CSVRestoreObject>(reader)
                    .withType(CSVRestoreObject::class.java)
                    .withFieldAsNull(CSVReaderNullFieldIndicator.BOTH)
                    .withIgnoreLeadingWhiteSpace(true)
                    .withThrowExceptions(false)
                    .build()
                val rows = csvBean.iterator().asSequence().toList()
                val total = rows.size

                onProgress(0)
                val processedTitles = mutableSetOf<String>()

                rows.forEachIndexed { index, row ->
                    val title = row.title.trim()
                    val comparisonTitle = title.lowercase(java.util.Locale.ROOT)
                    if (!processedTitles.add(comparisonTitle)) {
                        Log.i(TAG, "import: skipping duplicate $title")
                    } else {
                        val existingBook = bookDao.getBookByTitle(title)
                        if (existingBook == null) {
                            processRow(row)
                        } else {
                            when (conflictMode) {
                                BackupImportConflictMode.SKIP ->
                                    Log.i(TAG, "import: skipping $title, title already in db")

                                BackupImportConflictMode.MERGE ->
                                    processRow(row, existingBook)

                                BackupImportConflictMode.OVERWRITE ->
                                    processRow(row, existingBook, overwrite = true)
                            }
                        }
                    }
                    onProgress(percent(index + 1, total))
                }
            }
        } catch (e: Exception) {
            Log.e(TAG, "import: ${e.message}")
            return Result.failure(e)
        }

        return Result.success(Unit)
    }

    private suspend fun processRow(
        restoreObj: CSVRestoreObject,
        existingBook: Book? = null,
        overwrite: Boolean = false
    ) {
        var decodedImage: Bitmap? = null
        Log.d(TAG, "import: Restoring ${restoreObj.title}")

        restoreObj.coverImageMd5?.let {
            Base64Functions.decode(it)
        }?.onSuccess { bitmap ->
            decodedImage = bitmap
        }

        val seriesName = restoreObj.seriesName.trim()
        val hasProvenance = restoreObj.seriesSource.isNotBlank() || restoreObj.manualFields != null
        val seriesSource = when {
            restoreObj.seriesSource.isNotBlank() ->
                SeriesSource.fromName(restoreObj.seriesSource).strName
            hasProvenance -> SeriesSource.NONE.strName
            seriesName.isNotBlank() -> SeriesSource.MANUAL.strName
            else -> SeriesSource.NONE.strName
        }
        val manualFields = restoreObj.manualFields ?: if (!hasProvenance && seriesName.isNotBlank()) {
            SharedMetadataField.SERIES_NAME.bit or SharedMetadataField.SERIES_VOLUME.bit
        } else {
            0
        }

        val restoredBook = Book(
            id = if (overwrite || existingBook != null) existingBook?.id else null,
            title = restoreObj.title,
            author = restoreObj.author,
            pagesRead = restoreObj.pagesRead ?: 0,
            pageCount = restoreObj.pageCount ?: 0,
            dateStarted = getEpochFromString(restoreObj.dateStarted ?: ""),
            dateCompleted = getEpochFromString(restoreObj.dateCompleted ?: ""),
            timesReread = restoreObj.timesReread ?: 0,
            personalRating = restoreObj.personalRating ?: 0,
            isbn = restoreObj.isbn,
            genre = restoreObj.genre,
            type = restoreObj.type,
            coverImageName = decodedImage?.let { bitmap ->
                bookCoverRepository.copyCoverFrom(
                    bitmap = bitmap,
                    name = restoreObj.documentMd5 ?: Uuid.random().toString()
                )
            } ?: existingBook?.coverImageName,
            notes = restoreObj.notes,
            status = restoreObj.status,
            volumesRead = restoreObj.volumesRead ?: 0,
            totalVolumes = restoreObj.totalVolumes ?: 0,
            chaptersRead = restoreObj.chaptersRead ?: 0,
            totalChapters = restoreObj.totalChapters ?: 0,
            documentMd5 = restoreObj.documentMd5,
            seriesName = seriesName,
            seriesVolume = restoreObj.seriesVolume,
            seriesSource = seriesSource,
            manualFields = manualFields
        )

        val mergedBook = if (existingBook != null && !overwrite) {
            existingBook.copy(
                author = restoredBook.author.ifBlank { existingBook.author },
                pagesRead = restoreObj.pagesRead?.let { restoredBook.pagesRead } ?: existingBook.pagesRead,
                pageCount = restoreObj.pageCount?.let { restoredBook.pageCount } ?: existingBook.pageCount,
                dateStarted = restoredBook.dateStarted ?: existingBook.dateStarted,
                dateCompleted = restoredBook.dateCompleted ?: existingBook.dateCompleted,
                timesReread = restoreObj.timesReread?.let { restoredBook.timesReread } ?: existingBook.timesReread,
                personalRating = restoreObj.personalRating?.let { restoredBook.personalRating } ?: existingBook.personalRating,
                isbn = restoredBook.isbn.ifBlank { existingBook.isbn },
                genre = restoredBook.genre.ifBlank { existingBook.genre },
                type = restoredBook.type.ifBlank { existingBook.type },
                coverImageName = restoredBook.coverImageName,
                notes = restoredBook.notes.ifBlank { existingBook.notes },
                status = restoredBook.status.ifBlank { existingBook.status },
                volumesRead = restoreObj.volumesRead?.let { restoredBook.volumesRead } ?: existingBook.volumesRead,
                totalVolumes = restoreObj.totalVolumes?.let { restoredBook.totalVolumes } ?: existingBook.totalVolumes,
                chaptersRead = restoreObj.chaptersRead?.let { restoredBook.chaptersRead } ?: existingBook.chaptersRead,
                totalChapters = restoreObj.totalChapters?.let { restoredBook.totalChapters } ?: existingBook.totalChapters,
                documentMd5 = restoredBook.documentMd5 ?: existingBook.documentMd5,
                seriesName = restoredBook.seriesName.ifBlank { existingBook.seriesName },
                seriesVolume = restoreObj.seriesVolume ?: existingBook.seriesVolume,
                seriesSource = if (restoredBook.seriesName.isNotBlank()) {
                    restoredBook.seriesSource
                } else {
                    existingBook.seriesSource
                },
                manualFields = existingBook.manualFields or restoredBook.manualFields
            )
        } else {
            restoredBook
        }

        if (existingBook != null) {
            bookDao.updateBook(mergedBook)
        } else {
            bookDao.insertBook(mergedBook)
        }
    }

    private fun percent(completed: Int, total: Int): Int =
        if (total == 0) 100 else (completed * 100 / total)
}


data class CSVRestoreObject(
    @CsvBindByName(column = "Title", required = true)
    val title: String = "",

    @CsvBindByName(column = "Author")
    val author: String = "",

    @CsvBindByName(column = "Pages Read")
    val pagesRead: Int? = null,

    @CsvBindByName(column = "Page Count")
    val pageCount: Int? = null,

    @CsvBindByName(column = "Volumes Read")
    val volumesRead: Int? = null,

    @CsvBindByName(column = "Total Volumes")
    val totalVolumes: Int? = null,

    @CsvBindByName(column = "Chapters Read")
    val chaptersRead: Int? = null,

    @CsvBindByName(column = "Total Chapters")
    val totalChapters: Int? = null,

    @CsvBindByName(column = "Series")
    val seriesName: String = "",

    @CsvBindByName(column = "Series Volume")
    val seriesVolume: Int? = null,

    @CsvBindByName(column = "Date Started")
    val dateStarted: String? = null,

    @CsvBindByName(column = "Date Completed")
    val dateCompleted: String? = null,

    @CsvBindByName(column = "Times Reread")
    val timesReread: Int? = null,

    @CsvBindByName(column = "Personal Rating")
    val personalRating: Int? = null,

    @CsvBindByName(column = "ISBN")
    val isbn: String = "",

    @CsvBindByName(column = "Genre")
    val genre: String = "",

    @CsvBindByName(column = "Type")
    val type: String = "",

    @CsvBindByName(column = "Cover Image[Base64]")
    val coverImageMd5: String? = null,

    @CsvBindByName(column = "Notes")
    val notes: String = "",

    @CsvBindByName(column = "Status")
    val status: String = "",

    @CsvBindByName(column = "Linked file md5")
    val documentMd5: String? = null,

    @CsvBindByName(column = "Series Source")
    val seriesSource: String = "",

    @CsvBindByName(column = "Manual Fields")
    val manualFields: Int? = null
)
