package com.enoch02.more.settings

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.enoch02.coverfile.CoverCleanupSummary
import com.enoch02.resources.library.LibraryDeletionRepository
import com.enoch02.settings.SettingsRepository
import com.enoch02.settings.SettingsRepository.BooleanPreferenceType
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.channels.Channel
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.receiveAsFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import javax.inject.Inject

data class CoverCleanupUiState(
    val isLoading: Boolean = true,
    val summary: CoverCleanupSummary = CoverCleanupSummary.EMPTY
)

sealed interface SettingsEvent {
    data class CoversCleared(val summary: CoverCleanupSummary) : SettingsEvent
    data object CoverCleanupFailed : SettingsEvent
    data object BooklistCleared : SettingsEvent
    data object ReaderlistCleared : SettingsEvent
}

@HiltViewModel
class SettingViewModel @Inject constructor(
    private val settingsRepository: SettingsRepository,
    private val libraryDeletionRepository: LibraryDeletionRepository
) : ViewModel() {
    val alwaysDark = getPreference(key = BooleanPreferenceType.DARK_MODE)
    val dynamicColors = getPreference(key = BooleanPreferenceType.DYNAMIC_COLOR)
    val volumeButtonPaging = getPreference(key = BooleanPreferenceType.VOLUME_BTN_PAGING)
    val showDocViewerBars = getPreference(key = BooleanPreferenceType.SHOW_DOC_VIEWER_BARS)
    val askForRating = getPreference(key = BooleanPreferenceType.ASK_FOR_RATING)

    private val _coverCleanupState = MutableStateFlow(CoverCleanupUiState())
    val coverCleanupState: StateFlow<CoverCleanupUiState> = _coverCleanupState

    private val _events = Channel<SettingsEvent>(Channel.BUFFERED)
    val events = _events.receiveAsFlow()

    fun switchPreference(key: BooleanPreferenceType, newValue: Boolean) {
        viewModelScope.launch(Dispatchers.IO) {
            settingsRepository.switchPreference(key, newValue)
        }
    }

    private fun getPreference(key: BooleanPreferenceType): Flow<Boolean> {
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

    fun refreshUnusedCovers() {
        viewModelScope.launch(Dispatchers.IO) {
            loadUnusedCoverSummary()
        }
    }

    fun clearUnusedCovers() {
        viewModelScope.launch(Dispatchers.IO) {
            _coverCleanupState.update { it.copy(isLoading = true) }
            val result = libraryDeletionRepository.deleteUnusedCovers()
            loadUnusedCoverSummary()

            _events.send(
                result.fold(
                    onSuccess = { SettingsEvent.CoversCleared(it) },
                    onFailure = { SettingsEvent.CoverCleanupFailed }
                )
            )
        }
    }

    fun resetBooklist() {
        viewModelScope.launch(Dispatchers.IO) {
            libraryDeletionRepository.deleteAllBooks()
            loadUnusedCoverSummary()
            _events.send(SettingsEvent.BooklistCleared)
        }
    }

    fun resetReaderList() {
        viewModelScope.launch(Dispatchers.IO) {
            libraryDeletionRepository.deleteAllDocuments()
            loadUnusedCoverSummary()
            _events.send(SettingsEvent.ReaderlistCleared)
        }
    }

    private suspend fun loadUnusedCoverSummary() {
        _coverCleanupState.update { it.copy(isLoading = true) }
        val summary = libraryDeletionRepository.getUnusedCovers()
        _coverCleanupState.value = CoverCleanupUiState(
            isLoading = false,
            summary = summary
        )
    }
}
