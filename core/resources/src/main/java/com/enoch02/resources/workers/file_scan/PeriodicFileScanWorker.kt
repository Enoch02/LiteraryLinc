package com.enoch02.resources.workers.file_scan

import android.content.Context
import androidx.hilt.work.HiltWorker
import androidx.work.CoroutineWorker
import androidx.work.OneTimeWorkRequestBuilder
import androidx.work.WorkManager
import androidx.work.WorkerParameters
import androidx.work.workDataOf
import com.enoch02.database.dao.DocumentDao
import com.enoch02.resources.LLString
import com.enoch02.resources.makeStatusNotification
import com.enoch02.resources.PERIODIC_FILE_SCAN_NOTIFICATION_ID
import com.enoch02.resources.documents.scanDocuments
import com.enoch02.resources.workers.PROGRESS_KEY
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
                notificationId = PERIODIC_FILE_SCAN_NOTIFICATION_ID,
                convertCbrToCbz = convertCbrToCbz,
                reportProgress = { progress ->
                    setProgress(workDataOf(PROGRESS_KEY to progress))
                }
            )

            val coverScanRequest = OneTimeWorkRequestBuilder<DocumentMaintenanceWorker>().build()
            WorkManager.getInstance(applicationContext).enqueue(coverScanRequest)

            if (summary.failedCount > 0) {
                makeStatusNotification(
                    message = applicationContext.getString(
                        LLString.cbrConversionNotification,
                        summary.convertedCount,
                        summary.failedCount
                    ),
                    context = applicationContext,
                    id = PERIODIC_FILE_SCAN_NOTIFICATION_ID
                )
            }

            Result.success(summary.toWorkData())
        }
    }
}
