package com.enoch02.resources.documents

import android.content.Context
import android.net.Uri
import android.util.Log
import com.artifex.mupdf.fitz.Document
import com.artifex.mupdf.fitz.PDFDocument
import com.artifex.mupdf.fitz.PDFObject
import com.enoch02.resources.archive.queryContentUriSize
import com.enoch02.resources.archive.readStreamBytesWithLimit
import com.enoch02.resources.mupdf.ContentInputStream
import com.enoch02.resources.xml.SecureXml
import com.enoch02.resources.xml.XmlNode
import java.io.ByteArrayInputStream
import java.util.Locale
import java.util.zip.InflaterInputStream

private const val TAG = "PdfSeriesMetadataReader"
private const val MAX_XMP_BYTES = 1024 * 1024

/** Parses series metadata from PDF XMP using PRISM first and Calibre fields as fallback. */
internal fun parsePdfXmpSeries(xml: String?): DocumentSeriesMetadata? =
    SecureXml.parse(xml)?.let(::parsePdfXmpSeriesDocument)

internal fun parsePdfXmpSeriesBytes(bytes: ByteArray?): DocumentSeriesMetadata? =
    SecureXml.parse(bytes)?.let(::parsePdfXmpSeriesDocument)

private fun parsePdfXmpSeriesDocument(root: XmlNode): DocumentSeriesMetadata? {
    var prismName: String? = null
    var prismVolume: String? = null
    var calibreName: String? = null
    var calibreVolume: String? = null

    fun consider(
        localNameRaw: String,
        prefixRaw: String,
        namespaceUri: String?,
        valueRaw: String?
    ) {
        val value = valueRaw?.trim().orEmpty()
        if (value.isEmpty()) return

        val localName = localNameRaw.trim().lowercase(Locale.ROOT)
        val prefix = prefixRaw.trim().lowercase(Locale.ROOT)
        val namespace = namespaceUri.orEmpty().lowercase(Locale.ROOT)
        val isPrism = prefix == "prism" || namespace.contains("prismstandard.org")
        val isCalibre = prefix == "calibre" || namespace.contains("calibre")

        when {
            isPrism && localName == "seriestitle" && prismName == null ->
                prismName = value
            isPrism && localName == "volume" && prismVolume == null ->
                prismVolume = value
            isCalibre && (localName == "series" || localName == "seriesname") &&
                calibreName == null -> calibreName = value
            isCalibre && (localName == "series_index" || localName == "seriesindex") &&
                calibreVolume == null -> calibreVolume = value
        }
    }

    root.descendants().forEach { node ->
        node.attributes.forEach { attribute ->
            consider(
                localNameRaw = attribute.localName,
                prefixRaw = attribute.prefix,
                namespaceUri = attribute.namespace,
                valueRaw = attribute.value
            )
        }
        consider(
            localNameRaw = node.localName,
            prefixRaw = node.prefix,
            namespaceUri = node.namespace,
            valueRaw = node.text
        )
    }

    val seriesName = prismName?.takeIf { it.isNotBlank() }
        ?: calibreName?.takeIf { it.isNotBlank() }
        ?: return null
    val volumeValue = if (prismName != null) prismVolume else calibreVolume

    return DocumentSeriesMetadata(
        seriesName = seriesName,
        seriesVolume = parseSeriesVolume(volumeValue)
    )
}

internal fun readPdfSeriesMetadata(pdf: PDFDocument): DocumentSeriesMetadata? {
    val xmpBytes = readPdfXmpBytes(pdf) ?: return null
    return parsePdfXmpSeriesBytes(xmpBytes)
}

internal fun readPdfSeriesMetadata(document: Document): DocumentSeriesMetadata? {
    val pdf = document as? PDFDocument ?: return null
    return readPdfSeriesMetadata(pdf)
}

private fun readPdfXmpBytes(pdf: PDFDocument): ByteArray? {
    var trailer: PDFObject? = null
    var rootRef: PDFObject? = null
    var root: PDFObject? = null
    var metadataRef: PDFObject? = null
    var metadata: PDFObject? = null
    var lengthRef: PDFObject? = null
    var lengthObject: PDFObject? = null
    var filterRef: PDFObject? = null
    var filterObject: PDFObject? = null
    var decodeParmsRef: PDFObject? = null
    var decodeParmsObject: PDFObject? = null

    try {
        trailer = pdf.getTrailer()
        rootRef = trailer?.get("Root")
        root = rootRef?.resolve()
        metadataRef = root?.get("Metadata")
        metadata = metadataRef?.resolve()
        if (metadata == null || !metadata.isStream) return null

        lengthRef = metadata.get("Length")
        lengthObject = lengthRef?.resolve()
        if (lengthObject != null && lengthObject.isNumber &&
            lengthObject.asInteger() > MAX_XMP_BYTES
        ) {
            return null
        }

        filterRef = metadata.get("Filter")
        filterObject = filterRef?.resolve()
        val filters = readPdfFilterNames(filterObject) ?: return null
        decodeParmsRef = metadata.get("DecodeParms")
        decodeParmsObject = decodeParmsRef?.resolve()

        val bytes = when {
            filters.isEmpty() -> metadata.readStream()
            filters.size == 1 && filters.single().equals("FlateDecode", ignoreCase = true) -> {
                if (decodeParmsObject != null && !decodeParmsObject.isNull) return null
                val rawBytes = metadata.readRawStream() ?: return null
                if (rawBytes.size > MAX_XMP_BYTES) return null
                InflaterInputStream(ByteArrayInputStream(rawBytes)).use { stream ->
                    readStreamBytesWithLimit(stream, MAX_XMP_BYTES.toLong())
                }
            }

            else -> return null
        } ?: return null

        return if (bytes.size > MAX_XMP_BYTES) null else bytes
    } catch (_: Exception) {
        return null
    } finally {
        decodeParmsObject.destroyQuietly()
        decodeParmsRef.destroyQuietly()
        filterObject.destroyQuietly()
        filterRef.destroyQuietly()
        lengthObject.destroyQuietly()
        lengthRef.destroyQuietly()
        metadata.destroyQuietly()
        metadataRef.destroyQuietly()
        root.destroyQuietly()
        rootRef.destroyQuietly()
        trailer.destroyQuietly()
    }
}

/** Returns null when the filter shape is unknown and must not be treated as unfiltered. */
private fun readPdfFilterNames(filterObject: PDFObject?): List<String>? {
    if (filterObject == null || filterObject.isNull) return emptyList()
    if (filterObject.isName) return listOf(filterObject.asName())

    if (!filterObject.isArray) return null
    val names = mutableListOf<String>()
    for (index in 0 until filterObject.size()) {
        val itemRef = filterObject.get(index)
        var item: PDFObject? = null
        try {
            item = itemRef?.resolve()
            if (item == null || item.isNull || !item.isName) return null
            names += item.asName()
        } finally {
            item.destroyQuietly()
            itemRef.destroyQuietly()
        }
    }
    return names
}

private fun PDFObject?.destroyQuietly() {
    val value = this ?: return
    if (value.isNull) return
    try {
        value.destroy()
    } catch (_: Exception) {
    }
}

internal fun readPdfSeriesMetadata(
    context: Context,
    uri: Uri
): DocumentSeriesMetadata? {
    return try {
        val size = queryContentUriSize(context, uri)?.takeIf { it > 0 } ?: -1L
        val stream = ContentInputStream(context.contentResolver, uri, size)
        try {
            val document = Document.openDocument(stream, "application/pdf") ?: return null
            try {
                return readPdfSeriesMetadata(document)
            } finally {
                document.destroy()
            }
        } finally {
            try {
                stream.close()
            } catch (_: Exception) {
            }
        }
    } catch (e: Exception) {
        Log.w(TAG, "Could not read PDF series metadata from $uri", e)
        null
    }
}


