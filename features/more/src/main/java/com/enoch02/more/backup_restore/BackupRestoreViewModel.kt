package com.enoch02.more.backup_restore

import android.net.Uri
import androidx.lifecycle.ViewModel
import androidx.lifecycle.asFlow
import androidx.work.WorkInfo
import kotlinx.coroutines.flow.Flow
import com.enoch02.database.export_and_import.BackupImportConflictMode
import com.enoch02.resources.workers.backup_restore.BackupRestoreRepository
import com.enoch02.resources.workers.backup_restore.BackupFormat
import dagger.hilt.android.lifecycle.HiltViewModel
import javax.inject.Inject

@HiltViewModel
class BackupRestoreViewModel @Inject constructor(
    private val backupRestoreRepository: BackupRestoreRepository
) : ViewModel() {
    fun createCSVBackup(uri: Uri) {
        backupRestoreRepository.createBackup(uri)
    }

    fun createExcelFriendlyBackup(uri: Uri) {
        backupRestoreRepository.createBackup(uri, excelFriendly = true)
    }

    fun createZipJsonBackup(uri: Uri) {
        backupRestoreRepository.createBackup(uri, format = BackupFormat.ZIP_JSON)
    }

    fun restoreCSVBackup(uri: Uri, conflictMode: BackupImportConflictMode) {
        backupRestoreRepository.restoreBackup(uri, conflictMode)
    }

    fun restoreZipJsonBackup(uri: Uri, conflictMode: BackupImportConflictMode) {
        backupRestoreRepository.restoreBackup(uri, conflictMode, BackupFormat.ZIP_JSON)
    }

    val backupWorkInfo: Flow<WorkInfo?> = backupRestoreRepository
        .observeBackupWork(backupRestoreRepository.getBackupWorkId())
        .asFlow()

    val restoreWorkInfo: Flow<WorkInfo?> = backupRestoreRepository
        .observeRestoreWork(backupRestoreRepository.getRestoreWorkId())
        .asFlow()
}
