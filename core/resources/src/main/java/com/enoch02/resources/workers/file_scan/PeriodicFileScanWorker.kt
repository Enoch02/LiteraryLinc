package com.enoch02.resources.workers.file_scan

import android.content.Context
import androidx.hilt.work.HiltWorker
import androidx.work.CoroutineWorker
import androidx.work.OneTimeWorkRequestBuilder
import androidx.work.WorkManager
import androidx.work.WorkerParameters
import androidx.work.workDataOf
import com.enoch02.database.dao.DocumentDao
import com.enoch02.resources.PERIODIC_FILE_SCAN_NOTIFICATION_ID
import com.enoch02.resources.documents.SCAN_SOFT_DEADLINE_MILLIS
import com.enoch02.resources.documents.ScanDeadline
import com.enoch02.resources.documents.scanDocuments
import com.enoch02.resources.workers.PROGRESS_KEY
import com.enoch02.settings.ReaderPreferencesRepository
import com.enoch02.settings.SettingsRepository
import dagger.assisted.Assisted
import dagger.assisted.AssistedInject
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.withContext

@HiltWorker
class PeriodicFileScanWorker @AssistedInject constructor(
    @Assisted ctx: Context,
    @Assisted parameters: WorkerParameters,
    private val documentDao: DocumentDao,
    private val settingsRepository: SettingsRepository,
    private val readerPreferencesRepository: ReaderPreferencesRepository
) : CoroutineWorker(ctx, parameters) {
    override suspend fun doWork(): Result {
        return withContext(Dispatchers.IO) {
            enterScanForeground(
                notificationId = PERIODIC_FILE_SCAN_NOTIFICATION_ID,
                title = "Loading Documents"
            )
            val convertCbrToCbz = settingsRepository
                .getPreference(SettingsRepository.BooleanPreferenceType.CONVERT_CBR_TO_CBZ)
                .first()
            val summary = scanDocuments(
                context = applicationContext,
                documentDao = documentDao,
                readerPreferencesRepository = readerPreferencesRepository,
                notificationId = PERIODIC_FILE_SCAN_NOTIFICATION_ID,
                convertCbrToCbz = false,
                reportProgress = { progress ->
                    setProgress(workDataOf(PROGRESS_KEY to progress))
                },
                deadline = ScanDeadline.afterMillis(SCAN_SOFT_DEADLINE_MILLIS)
            )
            if (summary.timedOut) return@withContext Result.retry()
            if (convertCbrToCbz) {
                CbrConversionWorker.enqueue(applicationContext)
            }

            val coverScanRequest = OneTimeWorkRequestBuilder<DocumentMaintenanceWorker>().build()
            WorkManager.getInstance(applicationContext).enqueue(coverScanRequest)

            Result.success(summary.toWorkData())
        }
    }
}
