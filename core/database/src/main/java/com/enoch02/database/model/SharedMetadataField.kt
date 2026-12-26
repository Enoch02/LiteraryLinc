package com.enoch02.database.model

/** Shared Book/Document metadata fields that can be protected from automatic sync. */
enum class SharedMetadataField(val bit: Int) {
    TITLE(1 shl 0),
    AUTHOR(1 shl 1),
    SERIES_NAME(1 shl 2),
    SERIES_VOLUME(1 shl 3),
    COVER(1 shl 4)
}

fun Int.hasManualField(field: SharedMetadataField): Boolean =
    this and field.bit != 0

fun Int.withManualField(field: SharedMetadataField, manual: Boolean = true): Int =
    if (manual) this or field.bit else this and field.bit.inv()
