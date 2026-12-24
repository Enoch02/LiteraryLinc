package com.enoch02.resources.workers.backup_restore

import android.content.Context
import androidx.core.net.toUri
import androidx.documentfile.provider.DocumentFile
import androidx.work.CoroutineWorker
import androidx.work.WorkerParameters
import com.enoch02.database.export_and_import.zipjson.ZipJsonBackupManager
import com.enoch02.resources.workers.AUTOMATIC_BACKUP_DIRECTORY_URI_KEY
import dagger.assisted.Assisted
import dagger.assisted.AssistedInject
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

class ScheduledBackupWorker @AssistedInject constructor(
    @Assisted context: Context,
    @Assisted parameters: WorkerParameters,
    private val zipJsonBackupManager: ZipJsonBackupManager
) : CoroutineWorker(context, parameters) {
    override suspend fun doWork(): Result {
        val directoryUri = inputData.getString(AUTOMATIC_BACKUP_DIRECTORY_URI_KEY)
            ?.toUri()
            ?: return Result.failure()
        val directory = DocumentFile.fromTreeUri(applicationContext, directoryUri)
            ?.takeIf { it.isDirectory && it.canWrite() }
            ?: return Result.failure()
        val timestamp = SimpleDateFormat("yyyyMMdd-HHmmss", Locale.ROOT).format(Date())
        val backupFile = directory.createFile(
            "application/zip",
            "literarylinc-backup-$timestamp.zip"
        ) ?: return Result.retry()

        return runCatching {
            zipJsonBackupManager.export(backupFile.uri)
            Result.success()
        }.getOrElse {
            backupFile.delete()
            Result.retry()
        }
    }
}
