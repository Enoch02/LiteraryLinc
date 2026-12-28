package com.enoch02.settings

import android.content.Context
import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.MutablePreferences
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.booleanPreferencesKey
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.floatPreferencesKey
import androidx.datastore.preferences.core.stringPreferencesKey
import androidx.datastore.preferences.preferencesDataStore
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map
import java.util.Base64

private val Context.readerPreferencesDataStore: DataStore<Preferences> by
    preferencesDataStore(name = "reader_preferences")

fun readerDocumentKey(documentId: String?, uri: String?): String? {
    documentId?.trim()?.takeIf { it.isNotEmpty() }?.let { return "id:$it" }
    uri?.trim()?.takeIf { it.isNotEmpty() }?.let { return "uri:$it" }

    return null
}

class ReaderPreferencesRepository internal constructor(
    private val dataStore: DataStore<Preferences>,
) {
    constructor(context: Context) : this(context.readerPreferencesDataStore)

    val globalPreferences: Flow<ReaderPreferences> =
        dataStore.data.map(::preferencesToReaderPreferences)

    fun documentOverrides(documentKey: String): Flow<ReaderPreferenceOverrides> =
        dataStore.data.map { preferences ->
            preferencesToOverrides(
                preferences,
                OverridePreferenceKeys(DOCUMENT_OVERRIDE_PREFIX, documentKey),
            )
        }

    fun seriesOverrides(seriesKey: String): Flow<ReaderPreferenceOverrides> =
        dataStore.data.map { preferences ->
            preferencesToOverrides(
                preferences,
                OverridePreferenceKeys(SERIES_OVERRIDE_PREFIX, seriesKey),
            )
        }

    suspend fun updateGlobalPreferences(
        transform: (ReaderPreferences) -> ReaderPreferences,
    ): ReaderPreferences {
        var result = ReaderPreferences()
        dataStore.edit { preferences ->
            result = transform(preferencesToReaderPreferences(preferences))
            writeGlobalPreferences(preferences, result)
        }

        return result
    }

    suspend fun updateDocumentOverrides(
        documentKey: String,
        transform: (ReaderPreferenceOverrides) -> ReaderPreferenceOverrides,
    ): ReaderPreferenceOverrides = updateOverrides(
        prefix = DOCUMENT_OVERRIDE_PREFIX,
        key = documentKey,
        transform = transform,
    )

    suspend fun updateSeriesOverrides(
        seriesKey: String,
        transform: (ReaderPreferenceOverrides) -> ReaderPreferenceOverrides,
    ): ReaderPreferenceOverrides = updateOverrides(
        prefix = SERIES_OVERRIDE_PREFIX,
        key = seriesKey,
        transform = transform,
    )

    private suspend fun updateOverrides(
        prefix: String,
        key: String,
        transform: (ReaderPreferenceOverrides) -> ReaderPreferenceOverrides,
    ): ReaderPreferenceOverrides {
        val preferenceKeys = OverridePreferenceKeys(prefix, key)
        var result = ReaderPreferenceOverrides()
        dataStore.edit { preferences ->
            result = transform(preferencesToOverrides(preferences, preferenceKeys))
            writeOverrides(preferences, preferenceKeys, result)
        }
        return result
    }

    suspend fun clearDocumentOverrides(documentKey: String) {
        val keys = OverridePreferenceKeys(DOCUMENT_OVERRIDE_PREFIX, documentKey)
        dataStore.edit { preferences ->
            keys.removeFrom(preferences)
        }
    }

    suspend fun clearDocumentOverrides(documentId: String?, uri: String?) {
        val keys = listOfNotNull(
            readerDocumentKey(documentId, uri),
            readerDocumentKey(null, uri),
        ).distinct()
        if (keys.isEmpty()) return

        dataStore.edit { preferences ->
            keys.forEach { key ->
                OverridePreferenceKeys(DOCUMENT_OVERRIDE_PREFIX, key).removeFrom(preferences)
            }
        }
    }

    suspend fun clearSeriesOverrides(seriesKey: String) {
        val keys = OverridePreferenceKeys(SERIES_OVERRIDE_PREFIX, seriesKey)
        dataStore.edit { preferences ->
            keys.removeFrom(preferences)
        }
    }

    suspend fun clearAllDocumentOverrides() {
        dataStore.edit { preferences ->
            val documentKeys = preferences.asMap().keys
                .filter { key -> key.name.startsWith(DOCUMENT_OVERRIDE_PREFIX) }
            documentKeys.forEach { key -> preferences.remove(key) }
        }
    }
}

private const val DOCUMENT_OVERRIDE_PREFIX = "reader.document."
private const val SERIES_OVERRIDE_PREFIX = "reader.series."

private object GlobalPreferenceKeys {
    val readingDirection = stringPreferencesKey("reader.reading_direction")
    val readingMode = stringPreferencesKey("reader.reading_mode")
    val pageScaleMode = stringPreferencesKey("reader.page_scale_mode")
    val pageRotation = stringPreferencesKey("reader.page_rotation")
    val smartCropEnabled = booleanPreferencesKey("reader.smart_crop_enabled")
    val keepCoverSingle = booleanPreferencesKey("reader.keep_cover_single")
    val tapZoneLayout = stringPreferencesKey("reader.tap_zone_layout")
    val pageAppearance = stringPreferencesKey("reader.page_appearance")
    val theme = stringPreferencesKey("reader.theme")
    val brightness = floatPreferencesKey("reader.brightness")
}

private class OverridePreferenceKeys(
    overridePrefix: String,
    key: String,
) {
    private val encodedKey = Base64.getUrlEncoder().withoutPadding()
        .encodeToString(key.toByteArray(Charsets.UTF_8))
    private val prefix = "$overridePrefix$encodedKey"

    val readingDirection = stringPreferencesKey("$prefix.reading_direction")
    val readingMode = stringPreferencesKey("$prefix.reading_mode")
    val pageScaleMode = stringPreferencesKey("$prefix.page_scale_mode")
    val pageRotation = stringPreferencesKey("$prefix.page_rotation")
    val smartCropEnabled = booleanPreferencesKey("$prefix.smart_crop_enabled")
    val keepCoverSingle = booleanPreferencesKey("$prefix.keep_cover_single")
    val tapZoneLayout = stringPreferencesKey("$prefix.tap_zone_layout")
    val pageAppearance = stringPreferencesKey("$prefix.page_appearance")
    val theme = stringPreferencesKey("$prefix.theme")
    val brightness = floatPreferencesKey("$prefix.brightness")

    fun removeFrom(preferences: MutablePreferences) {
        preferences.remove(readingDirection)
        preferences.remove(readingMode)
        preferences.remove(pageScaleMode)
        preferences.remove(pageRotation)
        preferences.remove(smartCropEnabled)
        preferences.remove(keepCoverSingle)
        preferences.remove(tapZoneLayout)
        preferences.remove(pageAppearance)
        preferences.remove(theme)
        preferences.remove(brightness)
    }
}

private fun preferencesToReaderPreferences(preferences: Preferences): ReaderPreferences {
    val defaults = ReaderPreferences()
    return ReaderPreferences(
        readingDirection = preferences[GlobalPreferenceKeys.readingDirection]
            .enumOrNull<ReadingDirection>() ?: defaults.readingDirection,
        readingMode = preferences[GlobalPreferenceKeys.readingMode]
            .enumOrNull<ReadingMode>() ?: defaults.readingMode,
        pageScaleMode = preferences[GlobalPreferenceKeys.pageScaleMode]
            .enumOrNull<PageScaleMode>() ?: defaults.pageScaleMode,
        pageRotation = preferences[GlobalPreferenceKeys.pageRotation]
            .enumOrNull<PageRotation>() ?: defaults.pageRotation,
        smartCropEnabled = preferences[GlobalPreferenceKeys.smartCropEnabled]
            ?: defaults.smartCropEnabled,
        keepCoverSingle = preferences[GlobalPreferenceKeys.keepCoverSingle]
            ?: defaults.keepCoverSingle,
        tapZoneLayout = preferences[GlobalPreferenceKeys.tapZoneLayout]
            .enumOrNull<TapZoneLayout>() ?: defaults.tapZoneLayout,
        pageAppearance = preferences[GlobalPreferenceKeys.pageAppearance]
            .enumOrNull<PageAppearance>() ?: defaults.pageAppearance,
        theme = preferences[GlobalPreferenceKeys.theme]
            .enumOrNull<ReaderTheme>() ?: defaults.theme,
        brightness = preferences[GlobalPreferenceKeys.brightness],
    )
}

private fun writeGlobalPreferences(
    preferences: MutablePreferences,
    value: ReaderPreferences,
) {
    preferences[GlobalPreferenceKeys.readingDirection] = value.readingDirection.name
    preferences[GlobalPreferenceKeys.readingMode] = value.readingMode.name
    preferences[GlobalPreferenceKeys.pageScaleMode] = value.pageScaleMode.name
    preferences[GlobalPreferenceKeys.pageRotation] = value.pageRotation.name
    preferences[GlobalPreferenceKeys.smartCropEnabled] = value.smartCropEnabled
    preferences[GlobalPreferenceKeys.keepCoverSingle] = value.keepCoverSingle
    preferences[GlobalPreferenceKeys.tapZoneLayout] = value.tapZoneLayout.name
    preferences[GlobalPreferenceKeys.pageAppearance] = value.pageAppearance.name
    preferences[GlobalPreferenceKeys.theme] = value.theme.name

    val brightness = value.brightness
    if (brightness == null) {
        preferences.remove(GlobalPreferenceKeys.brightness)
    } else {
        preferences[GlobalPreferenceKeys.brightness] = brightness
    }
}

private fun preferencesToOverrides(
    preferences: Preferences,
    keys: OverridePreferenceKeys,
): ReaderPreferenceOverrides {
    return ReaderPreferenceOverrides(
        readingDirection = preferences[keys.readingDirection]
            .enumOrNull<ReadingDirection>(),
        readingMode = preferences[keys.readingMode].enumOrNull<ReadingMode>(),
        pageScaleMode = preferences[keys.pageScaleMode].enumOrNull<PageScaleMode>(),
        pageRotation = preferences[keys.pageRotation].enumOrNull<PageRotation>(),
        smartCropEnabled = preferences[keys.smartCropEnabled],
        keepCoverSingle = preferences[keys.keepCoverSingle],
        tapZoneLayout = preferences[keys.tapZoneLayout].enumOrNull<TapZoneLayout>(),
        pageAppearance = preferences[keys.pageAppearance].enumOrNull<PageAppearance>(),
        theme = preferences[keys.theme].enumOrNull<ReaderTheme>(),
        brightness = preferences[keys.brightness],
    )
}

private fun writeOverrides(
    preferences: MutablePreferences,
    keys: OverridePreferenceKeys,
    value: ReaderPreferenceOverrides,
) {
    writeOptional(preferences, keys.readingDirection, value.readingDirection?.name)
    writeOptional(preferences, keys.readingMode, value.readingMode?.name)
    writeOptional(preferences, keys.pageScaleMode, value.pageScaleMode?.name)
    writeOptional(preferences, keys.pageRotation, value.pageRotation?.name)
    writeOptional(preferences, keys.smartCropEnabled, value.smartCropEnabled)
    writeOptional(preferences, keys.keepCoverSingle, value.keepCoverSingle)
    writeOptional(preferences, keys.tapZoneLayout, value.tapZoneLayout?.name)
    writeOptional(preferences, keys.pageAppearance, value.pageAppearance?.name)
    writeOptional(preferences, keys.theme, value.theme?.name)
    writeOptional(preferences, keys.brightness, value.brightness)
}

private fun <T> writeOptional(
    preferences: MutablePreferences,
    key: Preferences.Key<T>,
    value: T?,
) {
    if (value == null) {
        preferences.remove(key)
    } else {
        preferences[key] = value
    }
}

private inline fun <reified T : Enum<T>> String?.enumOrNull(): T? =
    this?.let { value -> enumValues<T>().firstOrNull { it.name == value } }
