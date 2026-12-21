package com.enoch02.resources.workers.backup_restore

import android.net.Uri

import androidx.lifecycle.LiveData
import androidx.work.WorkInfo
import com.enoch02.database.export_and_import.csv.CsvImportConflictMode
import java.util.UUID

interface BackupRestoreRepository {
    fun createBackup(backupUri: Uri, excelFriendly: Boolean = false)

    fun restoreBackup(backupUri: Uri, conflictMode: CsvImportConflictMode)

    fun getBackupWorkId(): UUID

    fun getRestoreWorkId(): UUID

    fun observeBackupWork(workId: UUID): LiveData<WorkInfo?>

    fun observeRestoreWork(workId: UUID): LiveData<WorkInfo?>
}