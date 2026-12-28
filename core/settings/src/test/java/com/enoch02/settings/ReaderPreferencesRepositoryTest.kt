package com.enoch02.settings

import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.emptyPreferences
import androidx.datastore.preferences.core.stringPreferencesKey
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class ReaderPreferencesRepositoryTest {
    private class InMemoryDataStore : DataStore<Preferences> {
        private val state = MutableStateFlow(emptyPreferences())

        override val data: Flow<Preferences> = state

        override suspend fun updateData(
            transform: suspend (t: Preferences) -> Preferences,
        ): Preferences {
            val updated = transform(state.value)
            state.value = updated
            return updated
        }
    }

    private val dataStore = InMemoryDataStore()
    private val repository = ReaderPreferencesRepository(dataStore)

    @Test
    fun `empty store returns global defaults and empty document overrides`() = runBlocking {
        assertEquals(ReaderPreferences(), repository.globalPreferences.first())
        assertEquals(ReaderPreferenceOverrides(), repository.documentOverrides("doc-1").first())
    }

    @Test
    fun `global preferences round trip through the store`() = runBlocking {
        val expected = ReaderPreferences(
            readingDirection = ReadingDirection.RIGHT_TO_LEFT,
            readingMode = ReadingMode.VERTICAL_SCROLL,
            pageScaleMode = PageScaleMode.FIT_WIDTH,
            pageRotation = PageRotation.COUNTERCLOCKWISE_90,
            smartCropEnabled = true,
            keepCoverSingle = false,
            tapZoneLayout = TapZoneLayout.L_SHAPED,
            pageAppearance = PageAppearance.INVERTED,
            theme = ReaderTheme.SEPIA,
            brightness = 0.35f,
        )

        repository.updateGlobalPreferences { expected }

        assertEquals(expected, repository.globalPreferences.first())
    }

    @Test
    fun `document overrides are isolated and clearing one keeps others`() = runBlocking {
        val first = ReaderPreferenceOverrides(
            readingDirection = ReadingDirection.RIGHT_TO_LEFT,
            readingMode = ReadingMode.DOUBLE_PAGE,
            pageScaleMode = PageScaleMode.FIT_HEIGHT,
            pageRotation = PageRotation.HALF_TURN,
            smartCropEnabled = true,
            keepCoverSingle = false,
            tapZoneLayout = TapZoneLayout.DISABLED,
            pageAppearance = PageAppearance.SEPIA,
            theme = ReaderTheme.AMOLED,
            brightness = 0.8f,
        )
        val second = ReaderPreferenceOverrides(
            readingMode = ReadingMode.VERTICAL_SCROLL,
            theme = ReaderTheme.LIGHT,
        )
        repository.updateGlobalPreferences {
            ReaderPreferences(theme = ReaderTheme.SEPIA)
        }

        repository.updateDocumentOverrides("doc-1") { first }
        repository.updateDocumentOverrides("doc-2") { second }

        assertEquals(first, repository.documentOverrides("doc-1").first())
        assertEquals(second, repository.documentOverrides("doc-2").first())
        assertEquals(ReaderPreferenceOverrides(), repository.documentOverrides("doc-3").first())

        repository.updateDocumentOverrides("doc-1") {
            it.copy(readingMode = null, brightness = null)
        }
        assertEquals(first.copy(readingMode = null, brightness = null), repository.documentOverrides("doc-1").first())
        assertEquals(second, repository.documentOverrides("doc-2").first())

        repository.clearDocumentOverrides("doc-1")
        assertEquals(ReaderPreferenceOverrides(), repository.documentOverrides("doc-1").first())
        assertEquals(second, repository.documentOverrides("doc-2").first())
        assertEquals(ReaderPreferences(theme = ReaderTheme.SEPIA), repository.globalPreferences.first())
    }

    @Test
    fun `invalid stored enum values fall back without discarding valid fields`() = runBlocking {
        dataStore.updateData { preferences ->
            preferences.toMutablePreferences().apply {
                this[stringPreferencesKey("reader.reading_direction")] = "NOT_A_DIRECTION"
                this[stringPreferencesKey("reader.theme")] = ReaderTheme.LIGHT.name
            }.toPreferences()
        }

        val global = repository.globalPreferences.first()

        assertEquals(ReadingDirection.LEFT_TO_RIGHT, global.readingDirection)
        assertEquals(ReaderTheme.LIGHT, global.theme)
        assertNull(global.brightness)
    }

    @Test
    fun `series overrides are stored separately and apply across keys`() = runBlocking {
        val series = ReaderPreferenceOverrides(
            readingDirection = ReadingDirection.RIGHT_TO_LEFT,
            readingMode = ReadingMode.VERTICAL_SCROLL,
        )
        repository.updateSeriesOverrides("one piece") { series }

        assertEquals(series, repository.seriesOverrides("one piece").first())
        assertEquals(ReaderPreferenceOverrides(), repository.seriesOverrides("naruto").first())
        assertEquals(ReaderPreferenceOverrides(), repository.documentOverrides("one piece").first())

        repository.updateDocumentOverrides("id:vol-1") {
            ReaderPreferenceOverrides(readingMode = ReadingMode.DOUBLE_PAGE)
        }
        assertEquals(series, repository.seriesOverrides("one piece").first())
        assertEquals(
            ReaderPreferenceOverrides(readingMode = ReadingMode.DOUBLE_PAGE),
            repository.documentOverrides("id:vol-1").first(),
        )

        repository.clearSeriesOverrides("one piece")
        assertEquals(ReaderPreferenceOverrides(), repository.seriesOverrides("one piece").first())
        assertEquals(
            ReaderPreferenceOverrides(readingMode = ReadingMode.DOUBLE_PAGE),
            repository.documentOverrides("id:vol-1").first(),
        )
    }

    @Test
    fun `clearing all document overrides keeps series overrides`() = runBlocking {
        repository.updateSeriesOverrides("series-a") {
            ReaderPreferenceOverrides(readingDirection = ReadingDirection.RIGHT_TO_LEFT)
        }
        repository.updateDocumentOverrides("id:doc-1") {
            ReaderPreferenceOverrides(readingMode = ReadingMode.VERTICAL_SCROLL)
        }

        repository.clearAllDocumentOverrides()

        assertEquals(ReaderPreferenceOverrides(), repository.documentOverrides("id:doc-1").first())
        assertEquals(
            ReaderPreferenceOverrides(readingDirection = ReadingDirection.RIGHT_TO_LEFT),
            repository.seriesOverrides("series-a").first(),
        )
    }

    @Test
    fun `clearing a removed document removes id and uri keyed overrides only`() = runBlocking {
        repository.updateGlobalPreferences { ReaderPreferences(theme = ReaderTheme.AMOLED) }
        repository.updateDocumentOverrides("id:doc-1") {
            ReaderPreferenceOverrides(readingMode = ReadingMode.VERTICAL_SCROLL)
        }
        repository.updateDocumentOverrides("uri:content://book-1") {
            ReaderPreferenceOverrides(theme = ReaderTheme.LIGHT)
        }
        repository.updateDocumentOverrides("id:doc-2") {
            ReaderPreferenceOverrides(readingDirection = ReadingDirection.RIGHT_TO_LEFT)
        }

        repository.clearDocumentOverrides("doc-1", "content://book-1")

        assertEquals(ReaderPreferenceOverrides(), repository.documentOverrides("id:doc-1").first())
        assertEquals(
            ReaderPreferenceOverrides(),
            repository.documentOverrides("uri:content://book-1").first(),
        )
        assertEquals(
            ReaderPreferenceOverrides(readingDirection = ReadingDirection.RIGHT_TO_LEFT),
            repository.documentOverrides("id:doc-2").first(),
        )
        assertEquals(ReaderPreferences(theme = ReaderTheme.AMOLED), repository.globalPreferences.first())
    }

    @Test
    fun `clearing all documents keeps global preferences`() = runBlocking {
        repository.updateGlobalPreferences {
            ReaderPreferences(theme = ReaderTheme.SEPIA, brightness = 0.6f)
        }
        repository.updateDocumentOverrides("id:doc-1") {
            ReaderPreferenceOverrides(readingMode = ReadingMode.DOUBLE_PAGE)
        }
        repository.updateDocumentOverrides("uri:content://book-2") {
            ReaderPreferenceOverrides(pageScaleMode = PageScaleMode.FIT_WIDTH)
        }

        repository.clearAllDocumentOverrides()

        assertEquals(ReaderPreferenceOverrides(), repository.documentOverrides("id:doc-1").first())
        assertEquals(
            ReaderPreferenceOverrides(),
            repository.documentOverrides("uri:content://book-2").first(),
        )
        assertEquals(
            ReaderPreferences(theme = ReaderTheme.SEPIA, brightness = 0.6f),
            repository.globalPreferences.first(),
        )
    }

    @Test
    fun `clearing document with missing identifiers is a no-op`() = runBlocking {
        repository.updateDocumentOverrides("id:doc-1") {
            ReaderPreferenceOverrides(readingMode = ReadingMode.DOUBLE_PAGE)
        }

        repository.clearDocumentOverrides(null, "   ")

        assertEquals(
            ReaderPreferenceOverrides(readingMode = ReadingMode.DOUBLE_PAGE),
            repository.documentOverrides("id:doc-1").first(),
        )
    }

    @Test
    fun `document key prefers document id then normalized uri`() {
        assertEquals("id:abc", readerDocumentKey(" abc ", "content://later"))
        assertEquals("uri:content://book", readerDocumentKey("  ", " content://book "))
        assertNull(readerDocumentKey(null, "   "))
        assertNull(readerDocumentKey("", null))
    }
}
