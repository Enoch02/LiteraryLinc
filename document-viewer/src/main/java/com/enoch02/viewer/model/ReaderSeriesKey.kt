package com.enoch02.viewer.model

import com.enoch02.series.normalizeSeriesName

fun readerSeriesKey(seriesName: String?): String? {
    val normalized = seriesName?.let(::normalizeSeriesName)?.takeIf { it.isNotBlank() }
        ?: return null
    return "series:$normalized"
}
