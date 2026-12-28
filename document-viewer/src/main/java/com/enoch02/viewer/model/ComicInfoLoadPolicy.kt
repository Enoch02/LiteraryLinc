package com.enoch02.viewer.model

import java.util.Locale

enum class ComicInfoLoadState {
    IDLE,
    LOADING,
    LOADED,
}

private val comicMimeTypes = setOf(
    "application/x-cbz",
    "application/vnd.comicbook+zip",
    "application/comicbook+zip",
)

fun isComicDocumentForMetadata(
    documentType: String?,
    mimeType: String?,
    uri: String?,
    displayName: String?,
): Boolean {
    if (documentType?.trim()?.lowercase(Locale.ROOT) == "cbz") return true

    val normalizedMime = mimeType?.substringBefore(';')?.trim()?.lowercase(Locale.ROOT)
    if (normalizedMime in comicMimeTypes) return true

    return listOfNotNull(uri, displayName).any { value ->
        value.substringBefore('?').endsWith(".cbz", ignoreCase = true)
    }
}

fun shouldLoadComicInfo(
    isComicDocument: Boolean,
    state: ComicInfoLoadState,
): Boolean = isComicDocument && state == ComicInfoLoadState.IDLE
