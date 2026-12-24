package com.enoch02.more.file_scan

import android.content.Context
import android.content.Intent
import android.net.Uri
import android.util.Log
import android.widget.Toast
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import androidx.work.WorkInfo
import androidx.work.WorkManager
import com.enoch02.database.dao.DocumentDao
import com.enoch02.resources.LLString
import com.enoch02.resources.workers.APP_PREFS_KEY
import com.enoch02.resources.workers.DOCUMENT_DIR_KEY
import com.enoch02.resources.workers.file_scan.DocumentScanRepository
import com.enoch02.settings.SettingsRepository
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.flow.launchIn
import kotlinx.coroutines.flow.onEach
import kotlinx.coroutines.launch
import java.net.URLDecoder
import java.nio.charset.StandardCharsets
import java.util.UUID
import javax.inject.Inject
import androidx.core.net.toUri

const val TAG = "FileScan"

data class ScanDirectory(
    val name: String,
    val uri: Uri
)

@HiltViewModel
class FileScanViewModel @Inject constructor(
    private val documentScanRepository: DocumentScanRepository,
    private val settingsRepository: SettingsRepository,
    private val workManager: WorkManager,
    documentDao: DocumentDao
) : ViewModel() {
    var documentDirectory: Uri? by mutableStateOf(null)
    var totalDocuments = documentDao.getDocumentCount()
    var scanDirectories by mutableStateOf(emptyList<ScanDirectory>())

    private var coverScanCollectionJob: Job? = null
    private var fileScanWorkCollectionJob: Job? = null

    val fileScanWorkInfo = MutableStateFlow<WorkInfo?>(null)
    val coverScanWorkInfo = MutableStateFlow<WorkInfo?>(null)

    fun collectWorks() {
        val ids = documentScanRepository.getIds()
        val fileScanWorkId = ids.first
        val coverScanWorkId = ids.second

        collectFileScanWork(fileScanWorkId)
        collectCoverScanWork(coverScanWorkId)
    }

    private fun collectFileScanWork(fileScanWorkId: UUID) {
        if (fileScanWorkCollectionJob == null) {
            fileScanWorkCollectionJob = workManager.getWorkInfoByIdFlow(fileScanWorkId)
                .onEach { fileScanWorkInfo.value = it }
                .catch { exception ->
                    Log.e(TAG, "Error collecting file scan work info", exception)
                }
                .launchIn(viewModelScope)
        } else {
            Log.d(TAG, "collectFileScanWork: A job is running!")
        }
    }

    private fun collectCoverScanWork(coverScanWorkId: UUID) {
        if (coverScanCollectionJob == null) {
            coverScanCollectionJob = viewModelScope.launch {
                workManager.getWorkInfoByIdFlow(coverScanWorkId)
                    .onEach { coverScanWorkInfo.value = it }
                    .catch { exception ->
                        Log.e(TAG, "Error collecting cover scan work info", exception)
                    }
                    .launchIn(viewModelScope)
            }
        } else {
            Log.d(TAG, "collectCoverScanWork: A job is running!")
        }
    }

    fun isScanningFiles(fileScanInfo: WorkInfo?): Boolean {
        if (fileScanInfo == null || fileScanInfo.state.isFinished) {
            if (fileScanInfo?.state?.isFinished == true) {
                clearStoredFileScanId()
                fileScanWorkCollectionJob?.cancel()
                fileScanWorkCollectionJob = null
            }
            return false
        }
        return true
    }

    fun isScanningCovers(coverScanInfo: WorkInfo?): Boolean {
        if (coverScanInfo == null || coverScanInfo.state.isFinished) {
            if (coverScanInfo?.state?.isFinished == true) {
                clearStoredCoverScanId()
                coverScanCollectionJob?.cancel()
                coverScanCollectionJob = null
            }
            return false
        }
        return true
    }

    private fun clearStoredFileScanId() {
        documentScanRepository.clearStoredFileScanId()
    }

    private fun clearStoredCoverScanId() {
        documentScanRepository.clearStoredCoverScanId()
    }

    fun loadDocuments(context: Context, isScanningFiles: Boolean, isScanningCovers: Boolean) {
        if (documentDirectory == null && scanDirectories.isEmpty()) {
            Toast.makeText(
                context,
                context.getString(LLString.selectAppDir),
                Toast.LENGTH_SHORT
            )
                .show()
        } else if (isScanningFiles || isScanningCovers) {
            Toast.makeText(
                context,
                "A scan is in progress",
                Toast.LENGTH_SHORT
            )
                .show()
        } else {
            documentScanRepository.scanFiles()
            collectWorks()
        }
    }

    fun rescanCovers(context: Context, isScanningFiles: Boolean, isScanningCovers: Boolean) {
        if (documentDirectory == null && scanDirectories.isEmpty()) {
            Toast.makeText(
                context,
                context.getString(LLString.selectAppDir),
                Toast.LENGTH_SHORT
            )
                .show()
        } else if (isScanningFiles || isScanningCovers) {
            Toast.makeText(
                context,
                "A scan is in progress",
                Toast.LENGTH_SHORT
            )
                .show()
        } else {
            documentScanRepository.rescanCovers()
            collectWorks()
        }
    }

    fun togglePeriodicScans(frequency: Int) {
        documentScanRepository.periodicBackgroundScan(frequency)
    }

    fun cancelPeriodicScan() {
        documentScanRepository.cancelPeriodicScan()
    }

    fun selectAppDirectory(context: Context, uri: Uri) {
        val previousDirectory = documentDirectory
        takePersistedAccess(context, uri)
        if (previousDirectory != null && previousDirectory != uri) {
            releasePersistedAccess(context, previousDirectory)
        }
        documentDirectory = uri
        savePickedDirectoryUri(context, uri)
        refreshDirectories(context)
    }

    fun addOtherDirectory(context: Context, uri: Uri) {
        if (uri == documentDirectory) return
        takePersistedAccess(context, uri)
        refreshDirectories(context)
    }

    private fun savePickedDirectoryUri(context: Context, uri: Uri) {
        val sharedPreferences = context.getSharedPreferences(APP_PREFS_KEY, Context.MODE_PRIVATE)
        with(sharedPreferences.edit()) {
            putString(DOCUMENT_DIR_KEY, uri.toString())
            apply()
        }
    }

    private fun clearPickedDirectoryUri(context: Context) {
        val sharedPreferences = context.getSharedPreferences(APP_PREFS_KEY, Context.MODE_PRIVATE)
        with(sharedPreferences.edit()) {
            remove(DOCUMENT_DIR_KEY)
            apply()
        }
    }

    private fun getPickedDirectoryUri(context: Context): Uri? {
        val sharedPreferences = context.getSharedPreferences(APP_PREFS_KEY, Context.MODE_PRIVATE)
        return sharedPreferences.getString(DOCUMENT_DIR_KEY, null)?.toUri()
    }

    /**
     * Refreshes the selected scan directories from the persisted URI permissions.
     *
     * The app directory is tracked separately from the additional scan directories so it
     * cannot appear in (or be removed from) the "other directories" list.
     */
    fun refreshDirectories(context: Context) {
        val persistedUris = context.contentResolver.persistedUriPermissions
            .filter { it.isReadPermission }
            .map { it.uri }
            .distinct()

        val savedUri = getPickedDirectoryUri(context)
        val appDirectory = when {
            documentDirectory != null && documentDirectory in persistedUris -> documentDirectory
            savedUri != null && savedUri in persistedUris -> savedUri
            else -> null
        }

        when {
            appDirectory == null -> clearPickedDirectoryUri(context)
            appDirectory != savedUri -> savePickedDirectoryUri(context, appDirectory)
        }
        documentDirectory = appDirectory

        scanDirectories = persistedUris
            .filterNot { it == appDirectory }
            .map { uri -> ScanDirectory(name = extractFolderName(uri), uri = uri) }
    }

    private fun extractFolderName(uri: Uri): String {
        val lastSegment = uri.lastPathSegment ?: return uri.toString()
        val decodedSegment = URLDecoder.decode(lastSegment, StandardCharsets.UTF_8.name())
        return decodedSegment
            .substringAfter(':', missingDelimiterValue = decodedSegment)
            .substringAfterLast('/')
            .ifBlank { uri.toString() }
    }

    private fun takePersistedAccess(context: Context, uri: Uri) {
        try {
            context.contentResolver.takePersistableUriPermission(
                uri,
                Intent.FLAG_GRANT_READ_URI_PERMISSION or Intent.FLAG_GRANT_WRITE_URI_PERMISSION
            )
        } catch (e: SecurityException) {
            Log.e(TAG, "Could not persist access for $uri", e)
        }
    }

    private fun releasePersistedAccess(context: Context, uri: Uri) {
        try {
            context.contentResolver.releasePersistableUriPermission(
                uri,
                Intent.FLAG_GRANT_READ_URI_PERMISSION or Intent.FLAG_GRANT_WRITE_URI_PERMISSION
            )
        } catch (e: SecurityException) {
            Log.w(TAG, "Could not release access for $uri", e)
        }
    }

    /**
     * Removes persistent access to a folder or document.
     *
     * @param context The context to access the content resolver.
     * @param uri The Uri of the folder or document for which to revoke access.
     */
    fun removePersistedFolderAccess(context: Context, uri: Uri) {
        releasePersistedAccess(context, uri)
        if (documentDirectory == uri) {
            documentDirectory = null
            clearPickedDirectoryUri(context)
        }
        refreshDirectories(context)
    }

    fun switchPreference(key: SettingsRepository.BooleanPreferenceType, newValue: Boolean) {
        viewModelScope.launch(Dispatchers.IO) {
            settingsRepository.switchPreference(key, newValue)
        }
    }

    fun getPreference(key: SettingsRepository.BooleanPreferenceType): Flow<Boolean> {
        return settingsRepository.getPreference(key)
    }

    fun switchPreference(key: SettingsRepository.IntPreferenceType, newValue: Int) {
        viewModelScope.launch(Dispatchers.IO) {
            settingsRepository.switchPreference(key, newValue)
        }
    }

    fun getPreference(key: SettingsRepository.IntPreferenceType): Flow<Int> {
        return settingsRepository.getPreference(key)
    }
}