package com.enoch02.resources.workers.backup_restore

import android.net.Uri

import androidx.lifecycle.LiveData
import androidx.work.WorkInfo
import com.enoch02.database.export_and_import.BackupImportConflictMode
import java.util.UUID
import java.util.concurrent.TimeUnit

enum class BackupFormat {
    CSV,
    ZIP_JSON
}

enum class BackupFrequency(val interval: Long, val unit: TimeUnit) {
    DAILY(1, TimeUnit.DAYS),
    WEEKLY(7, TimeUnit.DAYS),
    MONTHLY(30, TimeUnit.DAYS)
}

interface BackupRestoreRepository {
    fun createBackup(
        backupUri: Uri,
        excelFriendly: Boolean = false,
        format: BackupFormat = BackupFormat.CSV
    )

    fun restoreBackup(
        backupUri: Uri,
        conflictMode: BackupImportConflictMode,
        format: BackupFormat = BackupFormat.CSV
    )

    fun scheduleAutomaticBackup(directoryUri: Uri, frequency: BackupFrequency)

    fun cancelAutomaticBackup()

    fun getBackupWorkId(): UUID

    fun getRestoreWorkId(): UUID

    fun observeBackupWork(workId: UUID): LiveData<WorkInfo?>

    fun observeRestoreWork(workId: UUID): LiveData<WorkInfo?>
}
