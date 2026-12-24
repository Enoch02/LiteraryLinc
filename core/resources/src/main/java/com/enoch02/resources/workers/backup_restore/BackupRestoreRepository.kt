package com.enoch02.resources.workers.backup_restore

import android.net.Uri

import androidx.lifecycle.LiveData
import androidx.work.WorkInfo
import com.enoch02.database.export_and_import.BackupImportConflictMode
import java.util.UUID

enum class BackupFormat {
    CSV,
    ZIP_JSON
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

    fun getBackupWorkId(): UUID

    fun getRestoreWorkId(): UUID

    fun observeBackupWork(workId: UUID): LiveData<WorkInfo?>

    fun observeRestoreWork(workId: UUID): LiveData<WorkInfo?>
}
