package com.enoch02.resources.archive

import android.content.Context
import android.net.Uri
import com.enoch02.resources.extensions.naturalCompare
import com.enoch02.resources.xml.SecureXml
import com.enoch02.resources.xml.XmlNode
import org.apache.commons.compress.archivers.zip.ZipArchiveEntry
import org.apache.commons.compress.archivers.zip.ZipFile
import java.util.Locale

private const val MAX_COMIC_INFO_BYTES = 1024L * 1024

data class ComicSeriesMetadata(
    val seriesName: String,
    val seriesVolume: Int? = null
)

internal fun parseComicInfoSeries(xml: String?): ComicSeriesMetadata? =
    SecureXml.parse(xml)?.let(::parseComicInfoSeriesDocument)

internal fun parseComicInfoSeriesBytes(bytes: ByteArray?): ComicSeriesMetadata? =
    SecureXml.parse(bytes)?.let(::parseComicInfoSeriesDocument)

private fun parseComicInfoSeriesDocument(root: XmlNode): ComicSeriesMetadata? {
    if (root.localName != "comicinfo") return null

    val values = mutableMapOf<String, String>()
    root.children.forEach { child ->
        val name = child.localName.trim().lowercase(Locale.ROOT)
        val value = child.text.trim()
        if (name.isNotEmpty() && value.isNotEmpty()) {
            values.putIfAbsent(name, value)
        }
    }

    val seriesName = values["series"].orEmpty()
    if (seriesName.isBlank()) return null

    val seriesVolume = parseVolume(values["volume"]) ?: parseVolume(values["number"])
    return ComicSeriesMetadata(seriesName = seriesName, seriesVolume = seriesVolume)
}

private fun parseVolume(value: String?): Int? =
    value?.trim()?.toIntOrNull()?.takeIf { it >= 0 }

internal fun isComicInfoEntry(name: String): Boolean {
    val normalized = name.replace('\\', '/')
    if (normalized.startsWith("__MACOSX/") || normalized.contains("/__MACOSX/")) return false

    val fileName = normalized.substringAfterLast('/')
    return fileName.equals("ComicInfo.xml", ignoreCase = true)
}

internal fun selectComicInfoEntry(zip: ZipFile): ZipArchiveEntry? {
    return zip.entries.asSequence()
        .filter { entry ->
            !entry.isDirectory &&
                isComicInfoEntry(entry.name) &&
                zip.canReadEntryData(entry)
        }
        .minWithOrNull(
            compareBy<ZipArchiveEntry> { entry -> entry.name.count { it == '/' } }
                .thenComparator { first, second -> first.name.naturalCompare(second.name) }
        )
}

internal fun readComicSeriesMetadata(zip: ZipFile): ComicSeriesMetadata? {
    val entry = selectComicInfoEntry(zip) ?: return null
    if (entry.size > MAX_COMIC_INFO_BYTES) return null

    val bytes = try {
        zip.getInputStream(entry).use { stream ->
            readStreamBytesWithLimit(stream, MAX_COMIC_INFO_BYTES)
        }
    } catch (_: Exception) {
        null
    } ?: return null

    return parseComicInfoSeriesBytes(bytes)
}

internal fun readComicSeriesMetadata(context: Context, uri: Uri): ComicSeriesMetadata? =
    readWithZipFromUri(context, uri) { zip -> readComicSeriesMetadata(zip) }
