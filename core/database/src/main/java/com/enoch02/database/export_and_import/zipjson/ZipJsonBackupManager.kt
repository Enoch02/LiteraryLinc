package com.enoch02.database.export_and_import.zipjson

import android.app.Application
import android.net.Uri
import com.enoch02.coverfile.BookCoverRepository
import com.enoch02.database.dao.BookDao
import com.enoch02.database.export_and_import.BackupImportConflictMode
import com.enoch02.database.model.Book
import com.enoch02.database.model.SeriesSource
import com.enoch02.database.model.SharedMetadataField
import org.json.JSONArray
import org.json.JSONObject
import java.io.File
import java.util.zip.ZipEntry
import java.util.zip.ZipFile
import java.util.zip.ZipOutputStream

private const val MANIFEST_ENTRY = "manifest.json"
private const val FORMAT_VERSION = 1
private const val MAX_MANIFEST_BYTES = 16 * 1024 * 1024

class ZipJsonBackupManager(
    private val application: Application,
    private val bookDao: BookDao,
    private val bookCoverRepository: BookCoverRepository
) {
    suspend fun export(uri: Uri, onProgress: suspend (Int) -> Unit = {}) {
        val books = bookDao.getBooksNonFlow()
        val manifestBooks = JSONArray()
        val coverEntries = mutableListOf<Pair<String, String>>()
        books.forEachIndexed { index, book ->
            val coverEntry = book.coverImageName?.takeIf { name ->
                bookCoverRepository.latestCoverPath.value[name]?.let(::File)?.isFile == true
            }?.let { "covers/$index" }
            manifestBooks.put(book.toJson(coverEntry))
            if (coverEntry != null) coverEntries += coverEntry to book.coverImageName!!
        }
        val manifest = JSONObject()
            .put("format", "literarylinc-backup")
            .put("version", FORMAT_VERSION)
            .put("createdAt", System.currentTimeMillis())
            .put("books", manifestBooks)

        val output = application.contentResolver.openOutputStream(uri)
            ?: error("Could not open backup destination")
        ZipOutputStream(output.buffered()).use { zip ->
            zip.putNextEntry(ZipEntry(MANIFEST_ENTRY))
            zip.write(manifest.toString().toByteArray(Charsets.UTF_8))
            zip.closeEntry()
            onProgress(0)
            coverEntries.forEachIndexed { index, (entryName, coverName) ->
                zip.putNextEntry(ZipEntry(entryName))
                check(
                    bookCoverRepository.writeCoverTo(
                        coverName,
                        zip
                    )
                ) { "Could not read cover $coverName" }
                zip.closeEntry()
                onProgress(progress(index + 1, coverEntries.size))
            }
        }
        if (coverEntries.isEmpty()) onProgress(100)
    }

    suspend fun import(
        uri: Uri,
        conflictMode: BackupImportConflictMode,
        onProgress: suspend (Int) -> Unit = {}
    ): Result<Unit> = runCatching {
        val source = application.contentResolver.openInputStream(uri)
            ?: error("Could not open backup source")
        val archive = File.createTempFile("literarylinc-restore-", ".zip", application.cacheDir)
        try {
            source.use { input -> archive.outputStream().use { output -> input.copyTo(output) } }
            ZipFile(archive).use { zip -> restoreArchive(zip, conflictMode, onProgress) }
        } finally {
            archive.delete()
        }
    }

    private suspend fun restoreArchive(
        zip: ZipFile,
        conflictMode: BackupImportConflictMode,
        onProgress: suspend (Int) -> Unit
    ) {
        val manifestEntry = zip.getEntry(MANIFEST_ENTRY) ?: error("Backup manifest is missing")
        require(manifestEntry.size in 1L..MAX_MANIFEST_BYTES.toLong()) { "Invalid backup manifest size" }
        val manifestText =
            zip.getInputStream(manifestEntry).bufferedReader(Charsets.UTF_8).use { it.readText() }
        val manifest = JSONObject(manifestText)
        require(manifest.getString("format") == "literarylinc-backup") { "Not a LiteraryLinc backup" }
        require(manifest.getInt("version") == FORMAT_VERSION) { "Unsupported backup version" }
        val books = manifest.getJSONArray("books")
        val bookRecords = (0 until books.length()).map { index ->
            val json = books.getJSONObject(index)
            val book = json.toBook()
            require(book.title.isNotBlank()) { "Book title is required" }
            val coverEntry = json.optString("coverEntry")
            if (coverEntry.isNotEmpty()) {
                val coverName = book.coverImageName
                require(!coverName.isNullOrBlank() && File(coverName).name == coverName) {
                    "Invalid cover file name"
                }
            }
            json to book
        }
        val coverReferences = (0 until books.length()).mapNotNull { index ->
            books.getJSONObject(index).optString("coverEntry").takeIf(String::isNotEmpty)
        }
        require(coverReferences.all { it.matches(Regex("covers/[0-9]+")) }) { "Invalid cover entry path" }
        require(coverReferences.distinct().size == coverReferences.size) { "Duplicate cover entry reference" }
        coverReferences.forEach { path -> require(zip.getEntry(path) != null) { "Missing cover entry: $path" } }

        val processedTitles = mutableSetOf<String>()
        onProgress(0)
        for ((index, record) in bookRecords.withIndex()) {
            val (json, restored) = record
            if (processedTitles.add(restored.title.lowercase())) {
                val existing = bookDao.getBookByTitle(restored.title)
                if (existing == null || conflictMode != BackupImportConflictMode.SKIP) {
                    val coverEntry = json.optString("coverEntry")
                    val restoredCover = if (coverEntry.isNotEmpty()) {
                        val coverName = json.getString("coverImageName")
                        bookCoverRepository.restoreCover(
                            coverName,
                            zip.getInputStream(zip.getEntry(coverEntry))
                        )
                    } else null
                    val book = restored.copy(
                        id = existing?.id,
                        coverImageName = restoredCover
                            ?: if (conflictMode == BackupImportConflictMode.MERGE) existing?.coverImageName else null
                    )
                    when {
                        existing == null -> bookDao.insertBook(book)
                        conflictMode == BackupImportConflictMode.OVERWRITE -> bookDao.updateBook(book)
                        conflictMode == BackupImportConflictMode.MERGE -> bookDao.updateBook(
                            existing.merge(
                                book
                            )
                        )
                    }
                }
            }
            onProgress(progress(index + 1, books.length()))
        }
    }

    private fun Book.toJson(coverEntry: String?): JSONObject = JSONObject()
        .put("id", id)
        .put("title", title)
        .put("author", author)
        .put("seriesName", seriesName)
        .put("seriesVolume", seriesVolume)
        .put("seriesSource", seriesSource)
        .put("manualFields", manualFields)
        .put("pagesRead", pagesRead)
        .put("pageCount", pageCount)
        .put("dateStarted", dateStarted)
        .put("dateCompleted", dateCompleted)
        .put("timesReread", timesReread)
        .put("personalRating", personalRating)
        .put("isbn", isbn)
        .put("genre", genre)
        .put("type", type)
        .put("coverImageName", coverImageName)
        .put("notes", notes)
        .put("status", status)
        .put("volumesRead", volumesRead)
        .put("totalVolumes", totalVolumes)
        .put("chaptersRead", chaptersRead)
        .put("totalChapters", totalChapters)
        .put("documentMd5", documentMd5)
        .put("coverEntry", coverEntry)

    private fun JSONObject.toBook(): Book {
        val seriesName = optString("seriesName")
        val legacySeries = seriesName.isNotBlank()
        val seriesSource = if (has("seriesSource")) {
            SeriesSource.fromName(optString("seriesSource")).strName
        } else if (legacySeries) {
            SeriesSource.MANUAL.strName
        } else {
            SeriesSource.NONE.strName
        }
        val manualFields = if (has("manualFields")) {
            optInt("manualFields")
        } else if (legacySeries) {
            SharedMetadataField.SERIES_NAME.bit or SharedMetadataField.SERIES_VOLUME.bit
        } else {
            0
        }

        return Book(
            title = getString("title"),
            author = optString("author"),
            seriesName = seriesName,
            seriesVolume = nullableInt("seriesVolume"),
            seriesSource = seriesSource,
            manualFields = manualFields,
            pagesRead = optInt("pagesRead"),
            pageCount = optInt("pageCount"),
            dateStarted = nullableLong("dateStarted"),
            dateCompleted = nullableLong("dateCompleted"),
            timesReread = optInt("timesReread"),
            personalRating = optInt("personalRating"),
            isbn = optString("isbn"),
            genre = optString("genre"),
            type = optString("type"),
            coverImageName = optString("coverImageName").takeIf(String::isNotEmpty),
            notes = optString("notes"),
            status = optString("status"),
            volumesRead = optInt("volumesRead"),
            totalVolumes = optInt("totalVolumes"),
            chaptersRead = optInt("chaptersRead"),
            totalChapters = optInt("totalChapters"),
            documentMd5 = optString("documentMd5").takeIf(String::isNotEmpty)
        )
    }

    private fun JSONObject.nullableInt(key: String): Int? = if (isNull(key)) null else getInt(key)
    private fun JSONObject.nullableLong(key: String): Long? =
        if (isNull(key)) null else getLong(key)

    private fun Book.merge(incoming: Book): Book = copy(
        author = incoming.author.ifBlank { author },
        pagesRead = incoming.pagesRead,
        pageCount = incoming.pageCount,
        dateStarted = incoming.dateStarted ?: dateStarted,
        dateCompleted = incoming.dateCompleted ?: dateCompleted,
        timesReread = incoming.timesReread,
        personalRating = incoming.personalRating,
        isbn = incoming.isbn.ifBlank { isbn },
        genre = incoming.genre.ifBlank { genre },
        type = incoming.type.ifBlank { type },
        coverImageName = incoming.coverImageName ?: coverImageName,
        notes = incoming.notes.ifBlank { notes },
        status = incoming.status.ifBlank { status },
        volumesRead = incoming.volumesRead,
        totalVolumes = incoming.totalVolumes,
        chaptersRead = incoming.chaptersRead,
        totalChapters = incoming.totalChapters,
        documentMd5 = incoming.documentMd5 ?: documentMd5,
        seriesName = incoming.seriesName.ifBlank { seriesName },
        seriesVolume = incoming.seriesVolume ?: seriesVolume,
        seriesSource = if (incoming.seriesName.isNotBlank()) {
            incoming.seriesSource
        } else {
            seriesSource
        },
        manualFields = manualFields or incoming.manualFields
    )

    private fun progress(done: Int, total: Int): Int = if (total == 0) 100 else done * 100 / total
}
