package com.enoch02.resources.workers.file_scan

import android.content.Context
import androidx.hilt.work.HiltWorker
import androidx.work.CoroutineWorker
import androidx.work.OneTimeWorkRequestBuilder
import androidx.work.WorkManager
import androidx.work.WorkerParameters
import androidx.work.workDataOf
import com.enoch02.database.dao.DocumentDao
import com.enoch02.resources.workers.PERIODIC_FILE_SCAN_NOTIFICATION_ID
import com.enoch02.resources.workers.PROGRESS_KEY
import dagger.assisted.Assisted
import dagger.assisted.AssistedInject
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

@HiltWorker
class PeriodicFileScanWorker @AssistedInject constructor(
    @Assisted ctx: Context,
    @Assisted parameters: WorkerParameters,
    private val documentDao: DocumentDao
) : CoroutineWorker(ctx, parameters) {
    override suspend fun doWork(): Result {
        return withContext(Dispatchers.IO) {
            scanDocuments(
                context = applicationContext,
                documentDao = documentDao,
                notificationId = PERIODIC_FILE_SCAN_NOTIFICATION_ID,
                reportProgress = { progress ->
                    setProgress(workDataOf(PROGRESS_KEY to progress))
                }
            )

            val coverScanRequest = OneTimeWorkRequestBuilder<DocumentMaintenanceWorker>().build()
            WorkManager.getInstance(applicationContext).enqueue(coverScanRequest)

            Result.success()
        }
    }
}
