package com.enoch02.resources.documents

import android.content.Context
import android.net.Uri
import com.enoch02.resources.archive.readComicSeriesMetadata
import java.util.Locale

data class DocumentSeriesMetadata(
    val seriesName: String,
    val seriesVolume: Int? = null
)

/** Reads series metadata from the format-specific metadata source. */
internal fun readSeriesMetadata(
    context: Context,
    uri: Uri,
    documentType: String
): DocumentSeriesMetadata? {
    return when (documentType.trim().lowercase(Locale.ROOT)) {
        "cbz" -> readComicSeriesMetadata(context, uri)?.let { metadata ->
            DocumentSeriesMetadata(
                seriesName = metadata.seriesName,
                seriesVolume = metadata.seriesVolume
            )
        }

        "epub" -> readEpubSeriesMetadata(context, uri)
        "pdf" -> readPdfSeriesMetadata(context, uri)
        else -> null
    }
}

internal fun parseSeriesVolume(value: String?): Int? {
    val text = value?.trim().orEmpty()
    if (text.isEmpty()) return null
    val integerPart = text.substringBefore('.').trim()
    return integerPart.toIntOrNull()?.takeIf { it >= 0 }
}
