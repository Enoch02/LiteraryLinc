package com.enoch02.more.backup_restore

import android.net.Uri
import androidx.lifecycle.ViewModel
import androidx.lifecycle.asFlow
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map
import com.enoch02.resources.workers.backup_restore.BackupRestoreRepository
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

    fun restoreCSVBackup(uri: Uri) {
        backupRestoreRepository.restoreBackup(uri)
    }

    val backupWorkInfo: Flow<Boolean?> = backupRestoreRepository
        .observeBackupWork(backupRestoreRepository.getBackupWorkId())
        .asFlow()
        .map { workInfo ->
            when (workInfo?.state) {
                androidx.work.WorkInfo.State.SUCCEEDED -> true
                androidx.work.WorkInfo.State.FAILED,
                androidx.work.WorkInfo.State.CANCELLED -> false
                else -> null
            }
        }

    val restoreWorkInfo: Flow<Boolean?> = backupRestoreRepository
        .observeRestoreWork(backupRestoreRepository.getRestoreWorkId())
        .asFlow()
        .map { workInfo ->
            when (workInfo?.state) {
                androidx.work.WorkInfo.State.SUCCEEDED -> true
                androidx.work.WorkInfo.State.FAILED,
                androidx.work.WorkInfo.State.CANCELLED -> false
                else -> null
            }
        }
}