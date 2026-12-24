package com.enoch02.resources.workers.file_scan

import android.content.Context
import android.util.Log
import androidx.core.app.NotificationManagerCompat
import androidx.hilt.work.HiltWorker
import androidx.work.CoroutineWorker
import androidx.work.WorkerParameters
import androidx.work.workDataOf
import com.enoch02.coverfile.BookCoverRepository
import com.enoch02.database.dao.BookDao
import com.enoch02.database.dao.DocumentDao
import com.enoch02.database.model.Book
import com.enoch02.database.model.LLDocument
import com.enoch02.database.model.existsAsFile
import com.enoch02.resources.createProgressNotification
import com.enoch02.resources.createProgressNotificationChannel
import com.enoch02.resources.workers.COVER_SCAN_NOTIFICATION_ID
import com.enoch02.resources.workers.PROGRESS_KEY
import com.enoch02.resources.workers.file_scan.util.generateThumbnail
import com.enoch02.resources.workers.file_scan.util.readComicSeriesMetadata
import dagger.assisted.Assisted
import dagger.assisted.AssistedInject

private const val TAG = "DocumentMaintenanceWorker"

@HiltWorker
class DocumentMaintenanceWorker @AssistedInject constructor(
    @Assisted ctx: Context,
    @Assisted parameters: WorkerParameters,
    private val bookCoverRepository: BookCoverRepository,
    private val documentDao: DocumentDao,
    private val bookDao: BookDao
) : CoroutineWorker(ctx, parameters) {
    override suspend fun doWork(): Result {
        createProgressNotificationChannel(applicationContext)
        createProgressNotification(
            context = applicationContext,
            title = "Loading Covers",
            progress = null,
            id = COVER_SCAN_NOTIFICATION_ID
        )

        val notificationManager = NotificationManagerCompat.from(applicationContext)
        try {
            val coversSnapshot = bookCoverRepository.getCoverFolderSnapshot()
            val documents = documentDao.getDocumentsNonFlow()
            val totalDocsCount = documents.size

            var lastReportedProgress = -1
            val reportProgress: suspend (Int) -> Unit = { progress ->
                if (progress > lastReportedProgress) {
                    lastReportedProgress = progress
                    setProgress(workDataOf(PROGRESS_KEY to progress))
                    createProgressNotification(
                        context = applicationContext,
                        title = "Loading Covers",
                        progress = progress,
                        id = COVER_SCAN_NOTIFICATION_ID
                    )
                }
            }

            if (totalDocsCount > 0) {
                reportProgress(0)
            }

            documents.forEachIndexed { index, document ->
                var updatedDocument = document
                if (document.type.equals("CBZ", ignoreCase = true) && document.seriesName.isBlank()) {
                    val comicSeries = document.contentUri?.let {
                        readComicSeriesMetadata(applicationContext, it)
                    }
                    if (comicSeries != null) {
                        updatedDocument = document.copy(
                            seriesName = comicSeries.seriesName,
                            seriesVolume = comicSeries.seriesVolume
                        )
                        documentDao.updateDocument(updatedDocument)
                    }
                }

                if (!coversSnapshot.containsKey(document.cover)) {
                    val bitmap = updatedDocument.contentUri?.generateThumbnail(applicationContext)

                    if (bitmap != null) {
                        try {
                            bookCoverRepository.saveCoverFromBitmap(
                                bitmap = bitmap,
                                name = updatedDocument.id
                            )
                                .onSuccess { name ->
                                    documentDao.updateDocument(updatedDocument.copy(cover = name))
                                    Log.d(TAG, "getCovers: cover created for ${document.name}")
                                }
                                .onFailure { e ->
                                    Log.e(TAG, "getCovers: could not save cover: ${e.message}")
                                }
                        } finally {
                            bitmap.recycle()
                        }
                    } else {
                        Log.d(TAG, "getCovers: cover not created for ${document.name}")
                    }
                } else {
                    Log.d(TAG, "getNewCovers: ${document.name} has a cover")
                }

                if (totalDocsCount > 0) {
                    val progress =
                        (((index + 1).toDouble() / totalDocsCount.toDouble()) * 100).toInt()
                    reportProgress(progress)
                }
            }

            val optimizedCovers = bookCoverRepository.optimizeCachedCovers()
            Log.d(TAG, "doWork: optimized $optimizedCovers cached covers")

            removeMissingEntriesAndDocumentCovers(
                documentDao.getDocumentsNonFlow(),
                applicationContext
            )
            removeMissingBooklistEntriesCovers(
                bookDao.getBooksNonFlow(),
                documentDao.getDocumentsNonFlow()
            )
        } finally {
            notificationManager.cancel(COVER_SCAN_NOTIFICATION_ID)
        }

        return Result.success()
    }

    private suspend fun removeMissingEntriesAndDocumentCovers(
        documents: List<LLDocument>,
        applicationContext: Context
    ) {
        for (document in documents) {
            if (!document.existsAsFile(applicationContext)) {
                bookCoverRepository.deleteCover(document.cover)
                    .onSuccess {
                        documentDao.deleteDocument(document.contentUri.toString())
                    }
                    .onFailure { e ->
                        Log.e(TAG, "removeMissingEntriesAndDocumentCovers: ${e.message}")
                    }
            }
        }
    }

    private suspend fun removeMissingBooklistEntriesCovers(
        books: List<Book>,
        documents: List<LLDocument>
    ) {
        val coverFiles = bookCoverRepository.getCoverFolderSnapshot().keys
        val documentCovers = documents.map { it.cover }
        val bookCovers = books.map { it.coverImageName.toString() }
        val missing = coverFiles
            .filterNot { bookCovers.contains(it) || documentCovers.contains(it) }

        missing.forEach {
            bookCoverRepository.deleteCover(it)
        }
    }
}
