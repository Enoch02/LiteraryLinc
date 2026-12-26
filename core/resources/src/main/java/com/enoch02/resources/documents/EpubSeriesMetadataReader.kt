package com.enoch02.resources.documents

import android.content.Context
import android.net.Uri
import com.enoch02.resources.archive.readStreamBytesWithLimit
import com.enoch02.resources.archive.readWithZipFromUri
import com.enoch02.resources.xml.SecureXml
import com.enoch02.resources.xml.XmlNode
import org.apache.commons.compress.archivers.zip.ZipArchiveEntry
import org.apache.commons.compress.archivers.zip.ZipFile
import java.util.Locale

private const val MAX_OPF_BYTES = 1024L * 1024

internal fun parseEpubSeriesMetadata(opfXml: String?): DocumentSeriesMetadata? =
    SecureXml.parse(opfXml)?.let(::parseEpubSeriesMetadataDocument)

internal fun parseEpubSeriesMetadataBytes(opfBytes: ByteArray?): DocumentSeriesMetadata? =
    SecureXml.parse(opfBytes)?.let(::parseEpubSeriesMetadataDocument)

private fun parseEpubSeriesMetadataDocument(root: XmlNode): DocumentSeriesMetadata? {
    val metaNodes = root.descendants().filter { it.localName == "meta" }

    val refinedById = mutableMapOf<String, MutableMap<String, String>>()
    metaNodes.forEach { meta ->
        val refines = meta.attr("refines").trim().removePrefix("#")
        val property = meta.attr("property").trim().lowercase(Locale.ROOT)
        val value = meta.text.trim()
        if (refines.isNotEmpty() && property.isNotEmpty() && value.isNotEmpty()) {
            refinedById.getOrPut(refines) { mutableMapOf() }[property] = value
        }
    }

    val collection = metaNodes
        .filter { meta ->
            meta.attr("property").trim()
                .equals("belongs-to-collection", ignoreCase = true)
        }
        .firstOrNull { meta ->
            val collectionId = meta.attr("id").trim()
            val collectionType = refinedById[collectionId]?.get("collection-type")
            collectionType.isNullOrBlank() ||
                    collectionType.equals("series", ignoreCase = true)
        }

    if (collection != null) {
        val seriesName = collection.text.trim()
        if (seriesName.isNotBlank()) {
            val collectionId = collection.attr("id").trim()
            val volume = parseSeriesVolume(
                refinedById[collectionId]?.get("group-position")
            )
            return DocumentSeriesMetadata(seriesName = seriesName, seriesVolume = volume)
        }
    }

    val calibreSeries = metaNodes
        .firstOrNull { meta ->
            meta.attr("name").trim().equals("calibre:series", ignoreCase = true)
        }
        ?.attr("content")
        ?.trim()
        .orEmpty()
    if (calibreSeries.isBlank()) return null

    val calibreVolume = metaNodes
        .firstOrNull { meta ->
            meta.attr("name").trim()
                .equals("calibre:series_index", ignoreCase = true)
        }
        ?.attr("content")

    return DocumentSeriesMetadata(
        seriesName = calibreSeries,
        seriesVolume = parseSeriesVolume(calibreVolume)
    )
}

internal fun readEpubSeriesMetadata(
    context: Context,
    uri: Uri
): DocumentSeriesMetadata? =
    readWithZipFromUri(context, uri) { zip -> readEpubSeriesMetadata(zip) }

internal fun readEpubSeriesMetadata(zip: ZipFile): DocumentSeriesMetadata? {
    val containerBytes = findEntry(zip, "META-INF/container.xml")
        ?.let { readEntryBytes(zip, it) }
    val opfPath = containerBytes
        ?.let { SecureXml.parse(it) }
        ?.let(::parseContainerOpfPath)

    val selectedOpf = opfPath?.let { findEntry(zip, it) }
    val opfBytes = selectedOpf?.let { readEntryBytes(zip, it) }
        ?: findFallbackOpfEntry(zip)?.let { readEntryBytes(zip, it) }
        ?: return null
    return parseEpubSeriesMetadataBytes(opfBytes)
}

private fun parseContainerOpfPath(root: XmlNode): String? {
    val candidates = root.descendants()
        .filter { it.localName == "rootfile" }
        .mapNotNull { element ->
            val path = element.attr("full-path").trim()
            if (path.isEmpty()) null else path to element.attr("media-type").trim()
        }

    return candidates.firstOrNull { (_, mediaType) ->
        mediaType.equals("application/oebps-package+xml", ignoreCase = true)
    }?.first ?: candidates.firstOrNull()?.first
}

private fun findEntry(zip: ZipFile, name: String): ZipArchiveEntry? =
    zip.entries.asSequence().firstOrNull { entry ->
        !entry.isDirectory &&
                entry.name.replace('\\', '/').equals(name.replace('\\', '/'), ignoreCase = true) &&
                zip.canReadEntryData(entry)
    }

private fun findFallbackOpfEntry(zip: ZipFile): ZipArchiveEntry? =
    zip.entries.asSequence()
        .filter { entry ->
            val segments = entry.name.replace('\\', '/').split('/')
            !entry.isDirectory &&
                    segments.none { it.startsWith(".") || it == "__MACOSX" } &&
                    entry.name.endsWith(".opf", ignoreCase = true) &&
                    zip.canReadEntryData(entry)
        }
        .minWithOrNull(
            compareBy<ZipArchiveEntry> { it.name.count { char -> char == '/' } }
                .thenBy { it.name }
        )

private fun readEntryBytes(zip: ZipFile, entry: ZipArchiveEntry): ByteArray? {
    if (entry.size > MAX_OPF_BYTES) return null
    return try {
        zip.getInputStream(entry).use { stream ->
            readStreamBytesWithLimit(stream, MAX_OPF_BYTES)
        }
    } catch (_: Exception) {
        null
    }
}
