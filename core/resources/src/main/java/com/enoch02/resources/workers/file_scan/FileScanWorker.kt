package com.enoch02.resources.workers.file_scan

import android.content.Context
import androidx.core.app.NotificationManagerCompat
import androidx.hilt.work.HiltWorker
import androidx.work.CoroutineWorker
import androidx.work.Data
import androidx.work.WorkerParameters
import androidx.work.workDataOf
import com.enoch02.database.dao.DocumentDao
import com.enoch02.resources.createProgressNotification
import com.enoch02.resources.createProgressNotificationChannel
import com.enoch02.resources.workers.CBR_CONVERSION_CONVERTED_COUNT_KEY
import com.enoch02.resources.workers.CBR_CONVERSION_FAILED_COUNT_KEY
import com.enoch02.resources.workers.CBR_CONVERSION_FAILURES_KEY
import com.enoch02.resources.workers.FILE_SCAN_NOTIFICATION_ID
import com.enoch02.resources.workers.PROGRESS_KEY
import com.enoch02.resources.workers.file_scan.util.CbrConversionSummary
import com.enoch02.resources.workers.file_scan.util.addDocumentsToDb
import com.enoch02.resources.workers.file_scan.util.hasHiddenFolderSegment
import com.enoch02.resources.workers.file_scan.util.convert.encodeConversionFailures
import com.enoch02.settings.SettingsRepository
import dagger.assisted.Assisted
import dagger.assisted.AssistedInject
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.withContext

@HiltWorker
class FileScanWorker @AssistedInject constructor(
    @Assisted ctx: Context,
    @Assisted parameters: WorkerParameters,
    private val documentDao: DocumentDao,
    private val settingsRepository: SettingsRepository
) : CoroutineWorker(ctx, parameters) {
    override suspend fun doWork(): Result {
        return withContext(Dispatchers.IO) {
            val convertCbrToCbz = settingsRepository
                .getPreference(SettingsRepository.BooleanPreferenceType.CONVERT_CBR_TO_CBZ)
                .first()
            val summary = scanDocuments(
                context = applicationContext,
                documentDao = documentDao,
                notificationId = FILE_SCAN_NOTIFICATION_ID,
                convertCbrToCbz = convertCbrToCbz,
                reportProgress = { progress ->
                    setProgress(workDataOf(PROGRESS_KEY to progress))
                }
            )
            Result.success(summary.toWorkData())
        }
    }
}

internal fun CbrConversionSummary.toWorkData(): Data = workDataOf(
    CBR_CONVERSION_CONVERTED_COUNT_KEY to convertedCount,
    CBR_CONVERSION_FAILED_COUNT_KEY to failedCount,
    CBR_CONVERSION_FAILURES_KEY to encodeConversionFailures(failures)
)

internal suspend fun scanDocuments(
    context: Context,
    documentDao: DocumentDao,
    notificationId: Int,
    convertCbrToCbz: Boolean,
    reportProgress: suspend (Int) -> Unit
): CbrConversionSummary {
    createProgressNotificationChannel(context)
    createProgressNotification(
        context = context,
        title = "Loading Documents",
        progress = null,
        id = notificationId
    )

    val notificationManager = NotificationManagerCompat.from(context)
    var summary: CbrConversionSummary

    try {
        val db = documentDao.getDocumentsNonFlow()
        val (hiddenFolderDocuments, visibleDocuments) = db.partition {
            hasHiddenFolderSegment(it.sourceFolder)
        }
        hiddenFolderDocuments.forEach { document ->
            document.contentUri?.let { uri -> documentDao.deleteDocument(uri.toString()) }
        }

        val persistedUriPermissions = context.contentResolver.persistedUriPermissions
        val uris = persistedUriPermissions.map { it.uri }
        summary = addDocumentsToDb(
            context = context,
            directoryUris = uris,
            scanned = visibleDocuments.map { document -> document.contentUri },
            dao = documentDao,
            convertCbrToCbz = convertCbrToCbz,
            onProgress = { progress ->
                reportProgress(progress)
                createProgressNotification(
                    context = context,
                    title = "Loading Documents",
                    progress = progress,
                    id = notificationId
                )
            }
        )
    } finally {
        notificationManager.cancel(notificationId)
    }
    return summary
}
