package com.enoch02.resources.documents

import java.util.Locale

internal enum class DocumentFormat(
    val extension: String,
    val mimeTypes: Set<String>,
    val autoTrackable: Boolean = true
) {
    PDF("pdf", setOf("application/pdf")),
    EPUB("epub", setOf("application/epub+zip")),
    CBZ("cbz", setOf("application/x-cbz", "application/vnd.comicbook+zip")),
    IMAGE_FOLDER("", emptySet())
}

internal enum class DetectionSource {
    MIME_TYPE,
    FILE_EXTENSION
}

internal data class DetectedDocumentFormat(
    val format: DocumentFormat,
    val source: DetectionSource
)

private val genericMimeTypes = setOf(
    "application/octet-stream",
    "application/zip",
    "application/x-zip-compressed"
)

private val cbrMimeTypes = setOf(
    "application/x-cbr",
    "application/vnd.comicbook-rar"
)

private val rarMimeTypes = setOf(
    "application/x-rar-compressed",
    "application/vnd.rar",
    "application/x-rar"
)

private val formatByMimeType: Map<String, DocumentFormat> =
    DocumentFormat.entries.flatMap { format ->
        format.mimeTypes.map { mimeType -> mimeType to format }
    }.toMap()

private val formatByExtension: Map<String, DocumentFormat> =
    DocumentFormat.entries
        .filter { it.extension.isNotEmpty() }
        .associateBy { it.extension }

internal fun documentNameWithoutExtension(fileName: String?): String {
    val name = fileName?.trim().orEmpty()
    if (name.isEmpty() || name == ".") return "Unknown"

    val nameWithoutExtension = name.substringBeforeLast('.', missingDelimiterValue = name)
    return nameWithoutExtension.trim().ifEmpty { "Unknown" }
}

private fun normalizedMimeType(mimeType: String?): String? =
    mimeType
        ?.substringBefore(';')
        ?.trim()
        ?.lowercase(Locale.ROOT)
        ?.takeIf { it.isNotEmpty() }

private fun normalizedExtension(fileName: String?): String {
    val name = fileName?.trim().orEmpty()
    if (name.isEmpty()) return ""
    return name.substringAfterLast('.', missingDelimiterValue = "")
        .trim()
        .lowercase(Locale.ROOT)
}

internal fun detectDocumentFormat(mimeType: String?, fileName: String?): DetectedDocumentFormat? {
    val normalizedMime = normalizedMimeType(mimeType)
    if (normalizedMime != null) {
        val mimeFormat = formatByMimeType[normalizedMime]
        if (mimeFormat != null) {
            return DetectedDocumentFormat(format = mimeFormat, source = DetectionSource.MIME_TYPE)
        }
        if (normalizedMime !in genericMimeTypes) return null
    }

    val extension = normalizedExtension(fileName)
    val format = formatByExtension[extension] ?: return null
    return DetectedDocumentFormat(format = format, source = DetectionSource.FILE_EXTENSION)
}

internal fun isSupportedDocument(mimeType: String?, fileName: String?): Boolean =
    detectDocumentFormat(mimeType, fileName) != null

internal fun isCbrConversionCandidate(mimeType: String?, fileName: String?): Boolean {
    val normalizedMime = normalizedMimeType(mimeType)
    if (normalizedMime in cbrMimeTypes) return true
    if (normalizedExtension(fileName) != "cbr") return false
    return normalizedMime == null || normalizedMime in genericMimeTypes || normalizedMime in rarMimeTypes
}

internal fun isHiddenName(name: String?): Boolean = name?.startsWith(".") == true

internal fun hasHiddenFolderSegment(sourceFolder: String): Boolean =
    sourceFolder.split('/').any { isHiddenName(it.trim()) }

internal fun childFolderPath(parentPath: String, childName: String?): String {
    val parent = parentPath.trim().trim('/')
    val child = childName?.trim()?.trim('/').orEmpty()

    return when {
        parent.isEmpty() -> child
        child.isEmpty() -> parent
        else -> "$parent/$child"
    }
}

internal fun isCbzDocument(mimeType: String?, fileName: String?): Boolean =
    detectDocumentFormat(mimeType, fileName)?.format == DocumentFormat.CBZ

internal fun isAutoTrackable(mimeType: String?, fileName: String?): Boolean =
    detectDocumentFormat(mimeType, fileName)?.format?.autoTrackable == true
