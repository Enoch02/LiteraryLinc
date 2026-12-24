package com.enoch02.more.backup_restore

import android.net.Uri
import androidx.lifecycle.viewModelScope
import androidx.lifecycle.ViewModel
import androidx.lifecycle.asFlow
import androidx.work.WorkInfo
import com.enoch02.settings.SettingsRepository
import com.enoch02.settings.SettingsRepository.BooleanPreferenceType
import com.enoch02.settings.SettingsRepository.IntPreferenceType
import com.enoch02.resources.workers.backup_restore.BackupFrequency
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch
import kotlinx.coroutines.flow.Flow
import com.enoch02.database.export_and_import.BackupImportConflictMode
import com.enoch02.resources.workers.backup_restore.BackupRestoreRepository
import com.enoch02.resources.workers.backup_restore.BackupFormat
import dagger.hilt.android.lifecycle.HiltViewModel
import javax.inject.Inject

@HiltViewModel
class BackupRestoreViewModel @Inject constructor(
    private val backupRestoreRepository: BackupRestoreRepository,
    private val settingsRepository: SettingsRepository
) : ViewModel() {
    val automaticBackupEnabled = settingsRepository.getPreference(BooleanPreferenceType.AUTOMATIC_BACKUP_ENABLED)
    val automaticBackupFrequency = settingsRepository.getPreference(IntPreferenceType.AUTOMATIC_BACKUP_FREQUENCY)
    val automaticBackupDirectory = settingsRepository.getAutomaticBackupDirectory()

    fun setAutomaticBackupDirectory(uri: Uri) {
        viewModelScope.launch(Dispatchers.IO) {
            settingsRepository.setAutomaticBackupDirectory(uri.toString())
            if (settingsRepository.getPreference(BooleanPreferenceType.AUTOMATIC_BACKUP_ENABLED).first()) {
                scheduleAutomaticBackup(uri)
            }
        }
    }

    fun setAutomaticBackupEnabled(enabled: Boolean) {
        viewModelScope.launch(Dispatchers.IO) {
            settingsRepository.switchPreference(BooleanPreferenceType.AUTOMATIC_BACKUP_ENABLED, enabled)
            val directory = settingsRepository.getAutomaticBackupDirectory().first()?.let(Uri::parse)
            if (enabled && directory != null) {
                scheduleAutomaticBackup(directory)
            } else {
                backupRestoreRepository.cancelAutomaticBackup()
            }
        }
    }

    fun setAutomaticBackupFrequency(index: Int) {
        viewModelScope.launch(Dispatchers.IO) {
            settingsRepository.switchPreference(IntPreferenceType.AUTOMATIC_BACKUP_FREQUENCY, index)
            if (settingsRepository.getPreference(BooleanPreferenceType.AUTOMATIC_BACKUP_ENABLED).first()) {
                settingsRepository.getAutomaticBackupDirectory().first()?.let { scheduleAutomaticBackup(Uri.parse(it)) }
            }
        }
    }

    private suspend fun scheduleAutomaticBackup(directory: Uri) {
        val savedIndex = settingsRepository.getPreference(IntPreferenceType.AUTOMATIC_BACKUP_FREQUENCY).first()
        val frequency = BackupFrequency.entries.getOrNull(savedIndex) ?: BackupFrequency.WEEKLY
        backupRestoreRepository.scheduleAutomaticBackup(directory, frequency)
    }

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
