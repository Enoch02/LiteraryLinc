package com.enoch02.database.model

enum class StatusFilter(val value: String) {
    ALL("Books"),
    READING("Reading"),
    COMPLETED("Completed"),
    ON_HOLD("On Hold"),
    PLANNING("Planning"),
    REREADING("Rereading");

    fun stringify(): String {
        return value
    }
}
