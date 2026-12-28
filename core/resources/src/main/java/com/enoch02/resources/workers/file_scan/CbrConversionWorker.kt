package com.enoch02.resources.workers.file_scan

import android.content.Context
import androidx.hilt.work.HiltWorker
import androidx.work.CoroutineWorker
import androidx.work.ExistingWorkPolicy
import androidx.work.OneTimeWorkRequestBuilder
import androidx.work.WorkManager
import androidx.work.WorkerParameters
import androidx.work.workDataOf
import com.enoch02.database.dao.DocumentDao
import com.enoch02.resources.CBR_CONVERSION_NOTIFICATION_ID
import com.enoch02.resources.LLString
import com.enoch02.resources.documents.CBR_CONVERSION_UNIQUE_WORK_NAME
import com.enoch02.resources.documents.CBR_CONVERSION_WORKER_ID
import com.enoch02.resources.documents.SCAN_SOFT_DEADLINE_MILLIS
import com.enoch02.resources.documents.ScanDeadline
import com.enoch02.resources.documents.SeriesResolutionService
import com.enoch02.resources.documents.scanDocuments
import com.enoch02.resources.makeStatusNotification
import com.enoch02.resources.workers.PROGRESS_KEY
import com.enoch02.settings.ReaderPreferencesRepository
import com.enoch02.settings.SettingsRepository
import dagger.assisted.Assisted
import dagger.assisted.AssistedInject
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.withContext

@HiltWorker
class CbrConversionWorker @AssistedInject constructor(
    @Assisted ctx: Context,
    @Assisted parameters: WorkerParameters,
    private val documentDao: DocumentDao,
    private val settingsRepository: SettingsRepository,
    private val readerPreferencesRepository: ReaderPreferencesRepository,
    private val seriesResolutionService: SeriesResolutionService
) : CoroutineWorker(ctx, parameters) {
    override suspend fun doWork(): Result {
        return withContext(Dispatchers.IO) {
            val convertCbrToCbz = settingsRepository
                .getPreference(SettingsRepository.BooleanPreferenceType.CONVERT_CBR_TO_CBZ)
                .first()
            if (!convertCbrToCbz) return@withContext Result.success()

            enterScanForeground(
                notificationId = CBR_CONVERSION_NOTIFICATION_ID,
                title = "Converting CBR Files"
            )
            val summary = scanDocuments(
                context = applicationContext,
                documentDao = documentDao,
                readerPreferencesRepository = readerPreferencesRepository,
                notificationId = CBR_CONVERSION_NOTIFICATION_ID,
                convertCbrToCbz = true,
                reportProgress = { progress ->
                    setProgress(workDataOf(PROGRESS_KEY to progress))
                },
                deadline = ScanDeadline.afterMillis(SCAN_SOFT_DEADLINE_MILLIS)
            )
            if (summary.timedOut) return@withContext Result.retry()
            seriesResolutionService.resolveAndPersist()

            if (summary.failedCount > 0) {
                makeStatusNotification(
                    message = applicationContext.getString(
                        LLString.cbrConversionNotification,
                        summary.convertedCount,
                        summary.failedCount
                    ),
                    context = applicationContext,
                    id = CBR_CONVERSION_NOTIFICATION_ID
                )
            }

            Result.success(summary.toWorkData())
        }
    }

    companion object {
        fun enqueue(context: Context) {
            val request = OneTimeWorkRequestBuilder<CbrConversionWorker>()
                .setId(CBR_CONVERSION_WORKER_ID)
                .build()
            WorkManager.getInstance(context).beginUniqueWork(
                CBR_CONVERSION_UNIQUE_WORK_NAME,
                ExistingWorkPolicy.REPLACE,
                request
            ).enqueue()
        }
    }
}
