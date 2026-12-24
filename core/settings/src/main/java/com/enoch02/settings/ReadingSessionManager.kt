package com.enoch02.settings

import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map

class ReadingSessionManager(private val settingsRepository: SettingsRepository) {
    fun getTotalDurationMillis(): Flow<Long> =
        settingsRepository
            .getPreference(SettingsRepository.LongPreferenceType.TOTAL_READING_SESSION_DURATION)
            .map { it ?: 0L }

    suspend fun recordForegroundDuration(durationMillis: Long) {
        settingsRepository.addReadingSessionDuration(durationMillis)
    }
}
