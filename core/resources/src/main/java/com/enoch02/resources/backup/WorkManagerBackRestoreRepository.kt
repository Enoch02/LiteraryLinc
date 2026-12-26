package com.enoch02.resources.backup

import android.net.Uri
import androidx.work.Data
import androidx.work.ExistingPeriodicWorkPolicy
import androidx.work.ExistingWorkPolicy
import androidx.work.OneTimeWorkRequestBuilder
import androidx.work.PeriodicWorkRequestBuilder
import androidx.lifecycle.LiveData
import androidx.work.WorkInfo
import androidx.work.WorkManager
import java.util.UUID
import com.enoch02.resources.workers.BACKUP_FILE_URI_KEY
import com.enoch02.resources.workers.CREATE_BACKUP_WORKER_ID
import com.enoch02.resources.workers.EXCEL_FRIENDLY_KEY
import com.enoch02.resources.workers.BACKUP_FORMAT_KEY
import com.enoch02.resources.workers.RESTORE_BACKUP_WORKER_ID
import com.enoch02.resources.workers.CSV_IMPORT_CONFLICT_MODE_KEY
import com.enoch02.database.export_and_import.BackupImportConflictMode
import com.enoch02.resources.workers.AUTOMATIC_BACKUP_WORK_NAME
import com.enoch02.resources.workers.AUTOMATIC_BACKUP_DIRECTORY_URI_KEY
import com.enoch02.resources.workers.backup_restore.BackupWorker
import com.enoch02.resources.workers.backup_restore.RestoreWorker
import com.enoch02.resources.workers.backup_restore.ScheduledBackupWorker

class WorkManagerBackRestoreRepository(private val workManager: WorkManager) :
    BackupRestoreRepository {
    override fun createBackup(backupUri: Uri, excelFriendly: Boolean, format: BackupFormat) {
        val data = Data.Builder()
            .putString(BACKUP_FILE_URI_KEY, backupUri.toString())
            .putBoolean(EXCEL_FRIENDLY_KEY, excelFriendly)
            .putString(BACKUP_FORMAT_KEY, format.name)
            .build()
        val createBackup = OneTimeWorkRequestBuilder<BackupWorker>()
            .setInputData(data)
            .setId(CREATE_BACKUP_WORKER_ID)
            .build()

        workManager.enqueueUniqueWork(
            CREATE_BACKUP_WORKER_ID.toString(),
            ExistingWorkPolicy.KEEP,
            createBackup
        )
    }

    override fun restoreBackup(
        backupUri: Uri,
        conflictMode: BackupImportConflictMode,
        format: BackupFormat
    ) {
        val data = Data.Builder()
            .putString(BACKUP_FILE_URI_KEY, backupUri.toString())
            .putString(CSV_IMPORT_CONFLICT_MODE_KEY, conflictMode.name)
            .putString(BACKUP_FORMAT_KEY, format.name)
            .build()
        val restoreBackup = OneTimeWorkRequestBuilder<RestoreWorker>()
            .setInputData(data)
            .setId(RESTORE_BACKUP_WORKER_ID)
            .build()

        workManager.enqueueUniqueWork(
            RESTORE_BACKUP_WORKER_ID.toString(),
            ExistingWorkPolicy.KEEP,
            restoreBackup
        )
    }

    override fun scheduleAutomaticBackup(directoryUri: Uri, frequency: BackupFrequency) {
        val request = PeriodicWorkRequestBuilder<ScheduledBackupWorker>(
            frequency.interval,
            frequency.unit
        )
            .setInputData(
                Data.Builder()
                    .putString(AUTOMATIC_BACKUP_DIRECTORY_URI_KEY, directoryUri.toString())
                    .build()
            )
            .build()

        workManager.enqueueUniquePeriodicWork(
            AUTOMATIC_BACKUP_WORK_NAME,
            ExistingPeriodicWorkPolicy.UPDATE,
            request
        )
    }

    override fun cancelAutomaticBackup() {
        workManager.cancelUniqueWork(AUTOMATIC_BACKUP_WORK_NAME)
    }

    override fun getBackupWorkId(): UUID = CREATE_BACKUP_WORKER_ID

    override fun getRestoreWorkId(): UUID = RESTORE_BACKUP_WORKER_ID

    override fun observeBackupWork(workId: UUID): LiveData<WorkInfo?> =
        workManager.getWorkInfoByIdLiveData(workId)

    override fun observeRestoreWork(workId: UUID): LiveData<WorkInfo?> =
        workManager.getWorkInfoByIdLiveData(workId)
}
