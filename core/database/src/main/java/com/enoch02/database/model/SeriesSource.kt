package com.enoch02.database.model

/** Identifies how a persisted series value was produced. */
enum class SeriesSource(val strName: String) {
    NONE("none"),
    MANUAL("manual"),
    METADATA("metadata"),
    FOLDER("folder"),
    FILENAME("filename");

    companion object {
        fun fromName(name: String?): SeriesSource =
            entries.firstOrNull { it.strName.equals(name, ignoreCase = true) } ?: NONE
    }
}
