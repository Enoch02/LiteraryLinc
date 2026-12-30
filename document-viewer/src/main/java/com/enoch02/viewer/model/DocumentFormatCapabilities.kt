package com.enoch02.viewer.model

import com.enoch02.settings.ReadingMode
import java.util.Locale

enum class ReaderDocumentFormat {
    PDF,
    EPUB,
    CBZ,
    IMAGE_FOLDER,
    UNKNOWN,
}

data class DocumentFormatCapabilities(
    val format: ReaderDocumentFormat,
    val supportedReadingModes: Set<ReadingMode>,
    val supportsSmartCrop: Boolean,
    val supportsPageAppearance: Boolean,
    val supportsComicInfoDefaults: Boolean,
) {
    val supportsSpread: Boolean
        get() = ReadingMode.DOUBLE_PAGE in supportedReadingModes

    val supportsVerticalScroll: Boolean
        get() = ReadingMode.VERTICAL_SCROLL in supportedReadingModes

    fun supports(mode: ReadingMode): Boolean = mode in supportedReadingModes
}

private val baseReadingModes = setOf(
    ReadingMode.SINGLE_PAGE,
    ReadingMode.VERTICAL_SCROLL,
)

private val pagedReadingModes = baseReadingModes + ReadingMode.DOUBLE_PAGE

private val genericMimeTypes = setOf(
    "application/octet-stream",
    "application/zip",
    "application/x-zip-compressed",
)

private val formatByDocumentType = mapOf(
    "pdf" to ReaderDocumentFormat.PDF,
    "epub" to ReaderDocumentFormat.EPUB,
    "cbz" to ReaderDocumentFormat.CBZ,
    "image_folder" to ReaderDocumentFormat.IMAGE_FOLDER,
)

private val formatByMimeType = mapOf(
    "application/pdf" to ReaderDocumentFormat.PDF,
    "application/epub+zip" to ReaderDocumentFormat.EPUB,
    "application/x-cbz" to ReaderDocumentFormat.CBZ,
    "application/vnd.comicbook+zip" to ReaderDocumentFormat.CBZ,
    "application/comicbook+zip" to ReaderDocumentFormat.CBZ,
)

private val formatByExtension = mapOf(
    "pdf" to ReaderDocumentFormat.PDF,
    "epub" to ReaderDocumentFormat.EPUB,
    "cbz" to ReaderDocumentFormat.CBZ,
)

const val SPREAD_MIN_WIDTH_DP = 600

fun effectiveReadingMode(
    capabilities: DocumentFormatCapabilities,
    requested: ReadingMode,
    viewportWidthDp: Int,
): ReadingMode = when {
    !capabilities.supports(requested) -> ReadingMode.SINGLE_PAGE
    requested == ReadingMode.DOUBLE_PAGE && viewportWidthDp < SPREAD_MIN_WIDTH_DP ->
        ReadingMode.SINGLE_PAGE
    else -> requested
}

fun resolveDocumentFormatCapabilities(
    documentType: String?,
    mimeType: String?,
    uri: String? = null,
    displayName: String? = null,
): DocumentFormatCapabilities = capabilitiesFor(
    resolveReaderDocumentFormat(
        documentType = documentType,
        mimeType = mimeType,
        uri = uri,
        displayName = displayName,
    )
)

fun resolveReaderDocumentFormat(
    documentType: String?,
    mimeType: String?,
    uri: String? = null,
    displayName: String? = null,
): ReaderDocumentFormat {
    normalizedDocumentType(documentType)?.let { type ->
        formatByDocumentType[type]?.let { return it }
    }

    val normalizedMime = normalizedMimeType(mimeType)
    if (normalizedMime != null) {
        formatByMimeType[normalizedMime]?.let { return it }
        if (normalizedMime !in genericMimeTypes) return ReaderDocumentFormat.UNKNOWN
    }

    return listOfNotNull(displayName, uri)
        .firstNotNullOfOrNull { value -> formatByExtension[extensionOf(value)] }
        ?: ReaderDocumentFormat.UNKNOWN
}

private fun capabilitiesFor(format: ReaderDocumentFormat): DocumentFormatCapabilities =
    when (format) {
        ReaderDocumentFormat.PDF -> DocumentFormatCapabilities(
            format = format,
            supportedReadingModes = pagedReadingModes,
            supportsSmartCrop = true,
            supportsPageAppearance = true,
            supportsComicInfoDefaults = false,
        )

        ReaderDocumentFormat.CBZ -> DocumentFormatCapabilities(
            format = format,
            supportedReadingModes = pagedReadingModes,
            supportsSmartCrop = true,
            supportsPageAppearance = false,
            supportsComicInfoDefaults = true,
        )

        ReaderDocumentFormat.IMAGE_FOLDER -> DocumentFormatCapabilities(
            format = format,
            supportedReadingModes = pagedReadingModes,
            supportsSmartCrop = true,
            supportsPageAppearance = true,
            supportsComicInfoDefaults = false,
        )

        ReaderDocumentFormat.EPUB -> DocumentFormatCapabilities(
            format = format,
            supportedReadingModes = baseReadingModes,
            supportsSmartCrop = false,
            supportsPageAppearance = true,
            supportsComicInfoDefaults = false,
        )

        ReaderDocumentFormat.UNKNOWN -> DocumentFormatCapabilities(
            format = format,
            supportedReadingModes = baseReadingModes,
            supportsSmartCrop = false,
            supportsPageAppearance = false,
            supportsComicInfoDefaults = false,
        )
    }

private fun normalizedDocumentType(value: String?): String? =
    value?.trim()?.lowercase(Locale.ROOT)?.takeIf { it.isNotEmpty() }

private fun normalizedMimeType(value: String?): String? =
    value?.substringBefore(';')
        ?.trim()
        ?.lowercase(Locale.ROOT)
        ?.takeIf { it.contains('/') }

private fun extensionOf(value: String?): String {
    val path = value
        ?.trim()
        ?.substringBefore('?')
        ?.substringBefore('#')
        ?.substringAfterLast('/')
        ?.trim()
        .orEmpty()
    if (path.isEmpty() || !path.contains('.')) return ""
    return path.substringAfterLast('.').lowercase(Locale.ROOT)
}
