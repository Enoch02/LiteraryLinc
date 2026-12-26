package com.enoch02.resources.workers.backup_restore

import android.content.Context
import android.util.Log
import androidx.core.net.toUri
import androidx.work.CoroutineWorker
import androidx.work.WorkerParameters
import androidx.work.workDataOf
import com.enoch02.database.export_and_import.csv.CSVManager
import com.enoch02.database.export_and_import.zipjson.ZipJsonBackupManager
import com.enoch02.resources.createProgressNotification
import com.enoch02.resources.createProgressNotificationChannel
import com.enoch02.resources.makeStatusNotification
import com.enoch02.resources.workers.BACKUP_FILE_URI_KEY
import com.enoch02.resources.workers.BACKUP_FORMAT_KEY
import com.enoch02.resources.BACKUP_NOTIFICATION_ID
import com.enoch02.resources.backup.BackupFormat
import com.enoch02.resources.workers.EXCEL_FRIENDLY_KEY
import com.enoch02.resources.workers.PROGRESS_KEY
import dagger.assisted.Assisted
import dagger.assisted.AssistedInject
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

private const val TAG = "BackupWorker"

class BackupWorker @AssistedInject constructor(
    @Assisted ctx: Context,
    @Assisted parameters: WorkerParameters,
    private val csvManager: CSVManager,
    private val zipJsonBackupManager: ZipJsonBackupManager
) : CoroutineWorker(ctx, parameters) {
    override suspend fun doWork(): Result {
        val backupUri = inputData.getString(BACKUP_FILE_URI_KEY)
        val friendly = inputData.getBoolean(EXCEL_FRIENDLY_KEY, false)
        val format = inputData.getString(BACKUP_FORMAT_KEY)
            ?.let { value -> runCatching { BackupFormat.valueOf(value) }.getOrNull() }
            ?: BackupFormat.CSV

        createProgressNotificationChannel(applicationContext)
        createProgressNotification(
            context = applicationContext,
            title = "Creating Backup",
            progress = null,
            id = BACKUP_NOTIFICATION_ID
        )

        return withContext(Dispatchers.IO) {
            require(!backupUri.isNullOrBlank()) {
                val errorMessage = "Invalid Input"
                Log.e(TAG, errorMessage)
                errorMessage
            }

            val onProgress: suspend (Int) -> Unit = { progress ->
                setProgress(workDataOf(PROGRESS_KEY to progress))
                createProgressNotification(
                    context = applicationContext,
                    title = "Creating Backup",
                    progress = progress,
                    id = BACKUP_NOTIFICATION_ID
                )
            }

            try {
                val uri = backupUri.toUri()

                when (format) {
                    BackupFormat.CSV -> if (friendly) {
                        csvManager.excelFriendlyExport(uri, onProgress)
                    } else {
                        csvManager.export(uri, onProgress)
                    }

                    BackupFormat.ZIP_JSON -> zipJsonBackupManager.export(uri, onProgress)
                }

                withContext(Dispatchers.Main) {
                    makeStatusNotification(
                        "Backup Complete!",
                        applicationContext,
                        BACKUP_NOTIFICATION_ID
                    )
                }

                Result.success()
            } catch (e: Exception) {
                Log.e(TAG, "doWork: $e")

                withContext(Dispatchers.Main) {
                    makeStatusNotification(
                        "Backup Failed",
                        applicationContext,
                        BACKUP_NOTIFICATION_ID
                    )
                }

                Result.failure()
            }
        }
    }
}
