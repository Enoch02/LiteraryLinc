package com.enoch02.settings

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class ReaderPreferencesTest {
    @Test
    fun `defaults are applied when no overrides or format defaults exist`() {
        val resolved = resolveReaderPreferences(global = ReaderPreferences())

        assertEquals(ReadingDirection.LEFT_TO_RIGHT, resolved.readingDirection)
        assertEquals(ReadingMode.SINGLE_PAGE, resolved.readingMode)
        assertEquals(PageScaleMode.FIT_SCREEN, resolved.pageScaleMode)
        assertEquals(PageRotation.NONE, resolved.pageRotation)
        assertEquals(false, resolved.smartCropEnabled)
        assertEquals(true, resolved.keepCoverSingle)
        assertEquals(TapZoneLayout.LEFT_RIGHT, resolved.tapZoneLayout)
        assertEquals(PageAppearance.ORIGINAL, resolved.pageAppearance)
        assertEquals(ReaderTheme.DARK, resolved.theme)
        assertNull(resolved.brightness)
    }

    @Test
    fun `document overrides replace every global preference`() {
        val global = ReaderPreferences()
        val overrides = ReaderPreferenceOverrides(
            readingDirection = ReadingDirection.RIGHT_TO_LEFT,
            readingMode = ReadingMode.DOUBLE_PAGE,
            pageScaleMode = PageScaleMode.FIT_WIDTH,
            pageRotation = PageRotation.CLOCKWISE_90,
            smartCropEnabled = true,
            keepCoverSingle = false,
            tapZoneLayout = TapZoneLayout.L_SHAPED,
            pageAppearance = PageAppearance.SEPIA,
            theme = ReaderTheme.AMOLED,
            brightness = 0.4f,
        )

        val resolved = resolveReaderPreferences(global, overrides)

        assertEquals(ReadingDirection.RIGHT_TO_LEFT, resolved.readingDirection)
        assertEquals(ReadingMode.DOUBLE_PAGE, resolved.readingMode)
        assertEquals(PageScaleMode.FIT_WIDTH, resolved.pageScaleMode)
        assertEquals(PageRotation.CLOCKWISE_90, resolved.pageRotation)
        assertEquals(true, resolved.smartCropEnabled)
        assertEquals(false, resolved.keepCoverSingle)
        assertEquals(TapZoneLayout.L_SHAPED, resolved.tapZoneLayout)
        assertEquals(PageAppearance.SEPIA, resolved.pageAppearance)
        assertEquals(ReaderTheme.AMOLED, resolved.theme)
        assertEquals(0.4f, resolved.brightness)
    }

    @Test
    fun `format defaults apply only when no document override exists`() {
        val formatDefaults = ReaderFormatDefaults(
            readingDirection = ReadingDirection.RIGHT_TO_LEFT,
            keepCoverSingle = true,
        )

        val fromDefaults = resolveReaderPreferences(
            global = ReaderPreferences(keepCoverSingle = false),
            formatDefaults = formatDefaults,
        )

        assertEquals(ReadingDirection.RIGHT_TO_LEFT, fromDefaults.readingDirection)
        assertEquals(true, fromDefaults.keepCoverSingle)

        val fromOverrides = resolveReaderPreferences(
            global = ReaderPreferences(keepCoverSingle = false),
            overrides = ReaderPreferenceOverrides(
                readingDirection = ReadingDirection.LEFT_TO_RIGHT,
                keepCoverSingle = false,
            ),
            formatDefaults = formatDefaults,
        )

        assertEquals(ReadingDirection.LEFT_TO_RIGHT, fromOverrides.readingDirection)
        assertEquals(false, fromOverrides.keepCoverSingle)
    }

    @Test
    fun `global preferences are used when document has no override`() {
        val global = ReaderPreferences(
            readingDirection = ReadingDirection.RIGHT_TO_LEFT,
            readingMode = ReadingMode.VERTICAL_SCROLL,
            pageScaleMode = PageScaleMode.FIT_HEIGHT,
            pageRotation = PageRotation.HALF_TURN,
            smartCropEnabled = true,
            keepCoverSingle = false,
            tapZoneLayout = TapZoneLayout.DISABLED,
            pageAppearance = PageAppearance.INVERTED,
            theme = ReaderTheme.LIGHT,
            brightness = 0.7f,
        )

        val resolved = resolveReaderPreferences(global)

        assertEquals(global, resolved)
    }

    @Test
    fun `series overrides sit between document overrides and format defaults`() {
        val global = ReaderPreferences(
            readingDirection = ReadingDirection.LEFT_TO_RIGHT,
            readingMode = ReadingMode.SINGLE_PAGE,
            keepCoverSingle = false,
            theme = ReaderTheme.LIGHT,
            brightness = 0.6f,
        )
        val formatDefaults = ReaderFormatDefaults(
            readingDirection = ReadingDirection.LEFT_TO_RIGHT,
            keepCoverSingle = true,
        )
        val series = ReaderPreferenceOverrides(
            readingDirection = ReadingDirection.RIGHT_TO_LEFT,
            readingMode = ReadingMode.VERTICAL_SCROLL,
            pageScaleMode = PageScaleMode.FIT_WIDTH,
            pageRotation = PageRotation.CLOCKWISE_90,
            smartCropEnabled = true,
            keepCoverSingle = false,
            tapZoneLayout = TapZoneLayout.L_SHAPED,
            pageAppearance = PageAppearance.SEPIA,
            theme = ReaderTheme.AMOLED,
            brightness = 0.2f,
        )

        val fromSeries = resolveReaderPreferences(
            global = global,
            formatDefaults = formatDefaults,
            seriesOverrides = series,
        )

        assertEquals(ReadingDirection.RIGHT_TO_LEFT, fromSeries.readingDirection)
        assertEquals(ReadingMode.VERTICAL_SCROLL, fromSeries.readingMode)
        assertEquals(PageScaleMode.FIT_WIDTH, fromSeries.pageScaleMode)
        assertEquals(PageRotation.CLOCKWISE_90, fromSeries.pageRotation)
        assertEquals(true, fromSeries.smartCropEnabled)
        assertEquals(false, fromSeries.keepCoverSingle)
        assertEquals(TapZoneLayout.L_SHAPED, fromSeries.tapZoneLayout)
        assertEquals(PageAppearance.SEPIA, fromSeries.pageAppearance)
        assertEquals(ReaderTheme.LIGHT, fromSeries.theme)
        assertEquals(0.6f, fromSeries.brightness)

        val fromDocument = resolveReaderPreferences(
            global = global,
            overrides = ReaderPreferenceOverrides(
                readingMode = ReadingMode.DOUBLE_PAGE,
                keepCoverSingle = true,
            ),
            formatDefaults = formatDefaults,
            seriesOverrides = series,
        )

        assertEquals(ReadingDirection.RIGHT_TO_LEFT, fromDocument.readingDirection)
        assertEquals(ReadingMode.DOUBLE_PAGE, fromDocument.readingMode)
        assertEquals(true, fromDocument.keepCoverSingle)
    }

    @Test
    fun `series overrides exclude theme and brightness`() {
        val preferences = ReaderPreferences(
            readingDirection = ReadingDirection.RIGHT_TO_LEFT,
            readingMode = ReadingMode.DOUBLE_PAGE,
            pageScaleMode = PageScaleMode.FIT_HEIGHT,
            pageRotation = PageRotation.HALF_TURN,
            smartCropEnabled = true,
            keepCoverSingle = false,
            tapZoneLayout = TapZoneLayout.DISABLED,
            pageAppearance = PageAppearance.INVERTED,
            theme = ReaderTheme.SEPIA,
            brightness = 0.4f,
        )

        val overrides = preferences.toSeriesOverrides()

        assertEquals(ReadingDirection.RIGHT_TO_LEFT, overrides.readingDirection)
        assertEquals(ReadingMode.DOUBLE_PAGE, overrides.readingMode)
        assertEquals(PageScaleMode.FIT_HEIGHT, overrides.pageScaleMode)
        assertEquals(PageRotation.HALF_TURN, overrides.pageRotation)
        assertEquals(true, overrides.smartCropEnabled)
        assertEquals(false, overrides.keepCoverSingle)
        assertEquals(TapZoneLayout.DISABLED, overrides.tapZoneLayout)
        assertEquals(PageAppearance.INVERTED, overrides.pageAppearance)
        assertNull(overrides.theme)
        assertNull(overrides.brightness)
    }

    @Test
    fun `brightness is clamped and invalid values follow system brightness`() {
        assertEquals(
            1f,
            resolveReaderPreferences(
                global = ReaderPreferences(brightness = 2f),
            ).brightness,
        )
        assertEquals(
            0f,
            resolveReaderPreferences(
                global = ReaderPreferences(),
                overrides = ReaderPreferenceOverrides(brightness = -0.5f),
            ).brightness,
        )
        assertEquals(
            0.5f,
            resolveReaderPreferences(
                global = ReaderPreferences(brightness = 0.1f),
                overrides = ReaderPreferenceOverrides(brightness = 0.5f),
            ).brightness,
        )
        assertNull(
            resolveReaderPreferences(
                global = ReaderPreferences(),
                overrides = ReaderPreferenceOverrides(brightness = Float.NaN),
            ).brightness,
        )
    }
}
