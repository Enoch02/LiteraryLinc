package com.enoch02.settings

enum class ReadingDirection {
    LEFT_TO_RIGHT,
    RIGHT_TO_LEFT,
}

enum class ReadingMode {
    SINGLE_PAGE,
    DOUBLE_PAGE,
    VERTICAL_SCROLL,
}

enum class PageScaleMode {
    FIT_SCREEN,
    FIT_WIDTH,
    FIT_HEIGHT,
}

enum class PageRotation(val degrees: Int) {
    NONE(0),
    CLOCKWISE_90(90),
    HALF_TURN(180),
    COUNTERCLOCKWISE_90(270),
}

enum class TapZoneLayout {
    LEFT_RIGHT,
    L_SHAPED,
    DISABLED,
}

enum class PageAppearance {
    ORIGINAL,
    SEPIA,
    INVERTED,
}

enum class ReaderTheme {
    DARK,
    LIGHT,
    SEPIA,
    AMOLED,
}

data class ReaderPreferences(
    val readingDirection: ReadingDirection = ReadingDirection.LEFT_TO_RIGHT,
    val readingMode: ReadingMode = ReadingMode.SINGLE_PAGE,
    val pageScaleMode: PageScaleMode = PageScaleMode.FIT_SCREEN,
    val pageRotation: PageRotation = PageRotation.NONE,
    val smartCropEnabled: Boolean = false,
    val keepCoverSingle: Boolean = true,
    val tapZoneLayout: TapZoneLayout = TapZoneLayout.LEFT_RIGHT,
    val pageAppearance: PageAppearance = PageAppearance.ORIGINAL,
    val theme: ReaderTheme = ReaderTheme.DARK,
    val brightness: Float? = null,
)

data class ReaderPreferenceOverrides(
    val readingDirection: ReadingDirection? = null,
    val readingMode: ReadingMode? = null,
    val pageScaleMode: PageScaleMode? = null,
    val pageRotation: PageRotation? = null,
    val smartCropEnabled: Boolean? = null,
    val keepCoverSingle: Boolean? = null,
    val tapZoneLayout: TapZoneLayout? = null,
    val pageAppearance: PageAppearance? = null,
    val theme: ReaderTheme? = null,
    val brightness: Float? = null,
)

data class ReaderFormatDefaults(
    val readingDirection: ReadingDirection? = null,
    val keepCoverSingle: Boolean? = null,
)

fun resolveReaderPreferences(
    global: ReaderPreferences,
    overrides: ReaderPreferenceOverrides = ReaderPreferenceOverrides(),
    formatDefaults: ReaderFormatDefaults = ReaderFormatDefaults(),
): ReaderPreferences = ReaderPreferences(
    readingDirection = overrides.readingDirection
        ?: formatDefaults.readingDirection
        ?: global.readingDirection,
    readingMode = overrides.readingMode ?: global.readingMode,
    pageScaleMode = overrides.pageScaleMode ?: global.pageScaleMode,
    pageRotation = overrides.pageRotation ?: global.pageRotation,
    smartCropEnabled = overrides.smartCropEnabled ?: global.smartCropEnabled,
    keepCoverSingle = overrides.keepCoverSingle
        ?: formatDefaults.keepCoverSingle
        ?: global.keepCoverSingle,
    tapZoneLayout = overrides.tapZoneLayout ?: global.tapZoneLayout,
    pageAppearance = overrides.pageAppearance ?: global.pageAppearance,
    theme = overrides.theme ?: global.theme,
    brightness = normalizeBrightness(overrides.brightness ?: global.brightness),
)

private fun normalizeBrightness(value: Float?): Float? =
    value?.takeUnless { it.isNaN() }?.coerceIn(0f, 1f)
