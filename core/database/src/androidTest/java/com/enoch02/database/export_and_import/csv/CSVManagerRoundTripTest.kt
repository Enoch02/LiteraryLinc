package com.enoch02.database.export_and_import.csv

import android.app.Application
import android.graphics.Bitmap
import android.net.Uri
import androidx.room.Room
import androidx.test.core.app.ApplicationProvider
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.enoch02.coverfile.BookCoverRepository
import com.enoch02.database.LiteraryLincDatabase
import com.enoch02.database.dao.BookDao
import com.enoch02.database.export_and_import.BackupImportConflictMode
import com.enoch02.database.model.Book
import com.enoch02.database.model.SeriesSource
import com.enoch02.database.model.SharedMetadataField
import java.io.File
import kotlinx.coroutines.runBlocking
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith

@RunWith(AndroidJUnit4::class)
class CSVManagerRoundTripTest {

    private lateinit var application: Application
    private lateinit var sourceDatabase: LiteraryLincDatabase
    private lateinit var targetDatabase: LiteraryLincDatabase
    private lateinit var sourceDao: BookDao
    private lateinit var targetDao: BookDao
    private lateinit var coverRepository: BookCoverRepository
    private val tempFiles = mutableListOf<File>()
    private val createdCovers = mutableListOf<String>()

    @Before
    fun setUp() {
        application = ApplicationProvider.getApplicationContext()
        sourceDatabase = Room.inMemoryDatabaseBuilder(
            application,
            LiteraryLincDatabase::class.java
        ).allowMainThreadQueries().build()
        targetDatabase = Room.inMemoryDatabaseBuilder(
            application,
            LiteraryLincDatabase::class.java
        ).allowMainThreadQueries().build()
        sourceDao = sourceDatabase.getBookDao()
        targetDao = targetDatabase.getBookDao()
        coverRepository = BookCoverRepository(application)
    }

    @After
    fun tearDown() {
        runBlocking { createdCovers.forEach { coverRepository.deleteCover(it) } }
        sourceDatabase.close()
        targetDatabase.close()
        tempFiles.forEach { it.delete() }
    }

    @Test
    fun roundTripPreservesSeriesProvenance() = runBlocking {
        val manualFields = SharedMetadataField.TITLE.bit or
                SharedMetadataField.SERIES_NAME.bit or
                SharedMetadataField.SERIES_VOLUME.bit
        sourceDao.insertBook(
            book(
                title = "Manual Series Book",
                seriesName = "Manual Series",
                seriesVolume = 2,
                seriesSource = SeriesSource.MANUAL.strName,
                manualFields = manualFields
            )
        )
        sourceDao.insertBook(
            book(
                title = "Automatic Series Book",
                seriesName = "Automatic Series",
                seriesVolume = 1,
                seriesSource = SeriesSource.FOLDER.strName
            )
        )
        val backupFile = tempFile("backup-roundtrip.csv")

        CSVManager(application, sourceDao, coverRepository)
            .export(Uri.fromFile(backupFile))

        val result = CSVManager(application, targetDao, coverRepository)
            .import(Uri.fromFile(backupFile), BackupImportConflictMode.SKIP)

        assertTrue(result.isSuccess)
        val manual = targetDao.getBookByTitle("Manual Series Book")
        assertNotNull(manual)
        assertEquals("Manual Series", manual?.seriesName)
        assertEquals(2, manual?.seriesVolume)
        assertEquals(SeriesSource.MANUAL.strName, manual?.seriesSource)
        assertEquals(manualFields, manual?.manualFields)
        val automatic = targetDao.getBookByTitle("Automatic Series Book")
        assertEquals(SeriesSource.FOLDER.strName, automatic?.seriesSource)
        assertEquals(0, automatic?.manualFields)
    }

    @Test
    fun legacyCsvBackfillsSeriesProvenance() = runBlocking {
        val backupFile = tempFile("legacy.csv")
        backupFile.writeText(
            """
            Title,Series,Series Volume
            Legacy Manual,Legacy Series,1
            Legacy Plain,,
            """.trimIndent()
        )

        val result = CSVManager(application, targetDao, coverRepository)
            .import(Uri.fromFile(backupFile), BackupImportConflictMode.SKIP)

        assertTrue(result.isSuccess)
        val manual = targetDao.getBookByTitle("Legacy Manual")
        assertEquals(SeriesSource.MANUAL.strName, manual?.seriesSource)
        assertEquals(
            SharedMetadataField.SERIES_NAME.bit or SharedMetadataField.SERIES_VOLUME.bit,
            manual?.manualFields
        )
        val plain = targetDao.getBookByTitle("Legacy Plain")
        assertEquals(SeriesSource.NONE.strName, plain?.seriesSource)
        assertEquals(0, plain?.manualFields)
    }

    @Test
    fun legacyCsvWithOnlySeriesSourceBackfillsManualFields() = runBlocking {
        val backupFile = tempFile("partial-source.csv")
        backupFile.writeText(
            """
            Title,Series,Series Volume,Series Source
            Only Source,Legacy Series,1,manual
            """.trimIndent()
        )

        val result = CSVManager(application, targetDao, coverRepository)
            .import(Uri.fromFile(backupFile), BackupImportConflictMode.SKIP)

        assertTrue(result.isSuccess)
        val restored = targetDao.getBookByTitle("Only Source")
        assertEquals(SeriesSource.MANUAL.strName, restored?.seriesSource)
        assertEquals(
            SharedMetadataField.SERIES_NAME.bit or SharedMetadataField.SERIES_VOLUME.bit,
            restored?.manualFields
        )
    }

    @Test
    fun legacyCsvWithOnlyManualFieldsBackfillsSeriesSource() = runBlocking {
        val backupFile = tempFile("partial-mask.csv")
        backupFile.writeText(
            """
            Title,Series,Series Volume,Manual Fields
            Only Mask,Legacy Series,1,12
            """.trimIndent()
        )

        val result = CSVManager(application, targetDao, coverRepository)
            .import(Uri.fromFile(backupFile), BackupImportConflictMode.SKIP)

        assertTrue(result.isSuccess)
        val restored = targetDao.getBookByTitle("Only Mask")
        assertEquals(SeriesSource.MANUAL.strName, restored?.seriesSource)
        assertEquals(
            SharedMetadataField.SERIES_NAME.bit or SharedMetadataField.SERIES_VOLUME.bit,
            restored?.manualFields
        )
    }

    @Test
    fun mergeCombinesManualFieldsAndKeepsIncomingSeriesSource() = runBlocking {
        targetDao.insertBook(
            book(
                title = "Shared Title",
                seriesName = "Old Series",
                seriesVolume = 1,
                seriesSource = SeriesSource.FOLDER.strName,
                manualFields = SharedMetadataField.TITLE.bit
            )
        )
        sourceDao.insertBook(
            book(
                title = "Shared Title",
                author = "New Author",
                seriesName = "New Series",
                seriesVolume = 2,
                seriesSource = SeriesSource.MANUAL.strName,
                manualFields = SharedMetadataField.SERIES_NAME.bit
            )
        )
        val backupFile = tempFile("backup-merge.csv")
        CSVManager(application, sourceDao, coverRepository)
            .export(Uri.fromFile(backupFile))

        val result = CSVManager(application, targetDao, coverRepository)
            .import(Uri.fromFile(backupFile), BackupImportConflictMode.MERGE)

        assertTrue(result.isSuccess)
        val merged = targetDao.getBookByTitle("Shared Title")
        assertEquals("New Author", merged?.author)
        assertEquals("New Series", merged?.seriesName)
        assertEquals(2, merged?.seriesVolume)
        assertEquals(SeriesSource.MANUAL.strName, merged?.seriesSource)
        assertEquals(
            SharedMetadataField.TITLE.bit or SharedMetadataField.SERIES_NAME.bit,
            merged?.manualFields
        )
    }

    @Test
    fun mergeWithBlankIncomingSeriesKeepsExistingSeriesAndSource() = runBlocking {
        targetDao.insertBook(
            book(
                title = "Shared Title",
                seriesName = "Kept Series",
                seriesVolume = 2,
                seriesSource = SeriesSource.MANUAL.strName,
                manualFields = SharedMetadataField.SERIES_NAME.bit or
                        SharedMetadataField.SERIES_VOLUME.bit
            )
        )
        sourceDao.insertBook(
            book(
                title = "Shared Title",
                author = "New Author",
                seriesName = "",
                seriesSource = SeriesSource.NONE.strName,
                manualFields = SharedMetadataField.TITLE.bit
            )
        )
        val backupFile = tempFile("backup-merge-blank-series.csv")
        CSVManager(application, sourceDao, coverRepository)
            .export(Uri.fromFile(backupFile))

        val result = CSVManager(application, targetDao, coverRepository)
            .import(Uri.fromFile(backupFile), BackupImportConflictMode.MERGE)

        assertTrue(result.isSuccess)
        val merged = targetDao.getBookByTitle("Shared Title")
        assertEquals("New Author", merged?.author)
        assertEquals("Kept Series", merged?.seriesName)
        assertEquals(2, merged?.seriesVolume)
        assertEquals(SeriesSource.MANUAL.strName, merged?.seriesSource)
        assertEquals(
            SharedMetadataField.SERIES_NAME.bit or
                    SharedMetadataField.SERIES_VOLUME.bit or
                    SharedMetadataField.TITLE.bit,
            merged?.manualFields
        )
    }

    @Test
    fun overwriteReplacesSeriesProvenance() = runBlocking {
        targetDao.insertBook(
            book(
                title = "Overwritten Title",
                seriesName = "Old Series",
                seriesSource = SeriesSource.MANUAL.strName,
                manualFields = SharedMetadataField.SERIES_NAME.bit
            )
        )
        sourceDao.insertBook(
            book(
                title = "Overwritten Title",
                seriesName = "Automatic Series",
                seriesVolume = 3,
                seriesSource = SeriesSource.METADATA.strName
            )
        )
        val backupFile = tempFile("backup-overwrite.csv")
        CSVManager(application, sourceDao, coverRepository)
            .export(Uri.fromFile(backupFile))

        val result = CSVManager(application, targetDao, coverRepository)
            .import(Uri.fromFile(backupFile), BackupImportConflictMode.OVERWRITE)

        assertTrue(result.isSuccess)
        val overwritten = targetDao.getBookByTitle("Overwritten Title")
        assertEquals("Automatic Series", overwritten?.seriesName)
        assertEquals(3, overwritten?.seriesVolume)
        assertEquals(SeriesSource.METADATA.strName, overwritten?.seriesSource)
        assertEquals(0, overwritten?.manualFields)
    }

    @Test
    fun overwriteClearsCoverWhenBackupHasNoCover() = runBlocking {
        val existingCover = createCover("csv-overwrite-existing")
        targetDao.insertBook(
            book(title = "Covered Title", coverImageName = existingCover)
        )
        sourceDao.insertBook(book(title = "Covered Title"))
        val backupFile = tempFile("backup-overwrite-cover.csv")

        CSVManager(application, sourceDao, coverRepository)
            .export(Uri.fromFile(backupFile))

        val result = CSVManager(application, targetDao, coverRepository)
            .import(Uri.fromFile(backupFile), BackupImportConflictMode.OVERWRITE)

        assertTrue(result.isSuccess)
        val overwritten = targetDao.getBookByTitle("Covered Title")
        assertNull(overwritten?.coverImageName)
    }

    @Test
    fun mergeKeepsExistingCoverWhenBackupHasNoCover() = runBlocking {
        val existingCover = createCover("csv-merge-existing")
        targetDao.insertBook(
            book(title = "Covered Title", coverImageName = existingCover)
        )
        sourceDao.insertBook(book(title = "Covered Title"))
        val backupFile = tempFile("backup-merge-cover.csv")

        CSVManager(application, sourceDao, coverRepository)
            .export(Uri.fromFile(backupFile))

        val result = CSVManager(application, targetDao, coverRepository)
            .import(Uri.fromFile(backupFile), BackupImportConflictMode.MERGE)

        assertTrue(result.isSuccess)
        val merged = targetDao.getBookByTitle("Covered Title")
        assertEquals(existingCover, merged?.coverImageName)
    }

    private suspend fun createCover(name: String): String {
        val bitmap = Bitmap.createBitmap(2, 2, Bitmap.Config.ARGB_8888)
        val coverName = try {
            coverRepository.saveCoverFromBitmap(bitmap, name).getOrThrow()
        } finally {
            bitmap.recycle()
        }
        createdCovers += coverName
        return coverName
    }

    private fun tempFile(name: String): File =
        File.createTempFile("literarylinc-$name-", ".csv", application.cacheDir)
            .also { tempFiles += it }

    private fun book(
        title: String,
        author: String = "",
        seriesName: String = "",
        seriesVolume: Int? = null,
        seriesSource: String = SeriesSource.NONE.strName,
        manualFields: Int = 0,
        coverImageName: String? = null
    ) = Book(
        title = title,
        author = author,
        seriesName = seriesName,
        seriesVolume = seriesVolume,
        seriesSource = seriesSource,
        manualFields = manualFields,
        coverImageName = coverImageName
    )
}
