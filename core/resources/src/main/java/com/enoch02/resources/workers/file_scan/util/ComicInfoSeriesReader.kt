package com.enoch02.resources.workers.file_scan.util

import android.content.Context
import android.net.Uri
import android.os.ParcelFileDescriptor
import android.os.StatFs
import android.provider.OpenableColumns
import android.util.Log
import com.enoch02.resources.extensions.naturalCompare
import org.apache.commons.compress.archivers.zip.ZipArchiveEntry
import org.apache.commons.compress.archivers.zip.ZipFile
import org.w3c.dom.Element
import org.w3c.dom.Node
import org.xml.sax.InputSource
import java.io.ByteArrayOutputStream
import java.io.File
import java.io.InputStream
import java.io.StringReader
import java.nio.channels.FileChannel
import java.nio.file.StandardOpenOption
import java.util.Locale
import javax.xml.parsers.DocumentBuilderFactory

private const val TAG = "ComicInfoSeriesReader"
private const val MAX_COMIC_INFO_BYTES = 1024L * 1024

data class ComicSeriesMetadata(
    val seriesName: String,
    val seriesVolume: Int? = null
)

internal fun parseComicInfoSeries(xml: String?): ComicSeriesMetadata? {
    if (xml.isNullOrBlank()) return null

    return try {
        val factory = DocumentBuilderFactory.newInstance().apply {
            isNamespaceAware = false
            isValidating = false
            isExpandEntityReferences = false
            try {
                setFeature("http://apache.org/xml/features/disallow-doctype-decl", true)
            } catch (_: Exception) {
            }
            try {
                setFeature("http://xml.org/sax/features/external-general-entities", false)
            } catch (_: Exception) {
            }
            try {
                setFeature("http://xml.org/sax/features/external-parameter-entities", false)
            } catch (_: Exception) {
            }
        }

        val document = factory.newDocumentBuilder().parse(InputSource(StringReader(xml)))
        val root = document.documentElement ?: return null
        val rootName = root.localElementName()
        if (rootName != "comicinfo") return null

        val values = mutableMapOf<String, String>()
        val children = root.childNodes
        for (index in 0 until children.length) {
            val node = children.item(index)
            if (node.nodeType != Node.ELEMENT_NODE) continue

            val element = node as Element
            val name = element.localElementName()
            val value = element.textContent?.trim().orEmpty()
            if (name.isNotEmpty() && value.isNotEmpty()) {
                values.putIfAbsent(name, value)
            }
        }

        val seriesName = values["series"].orEmpty()
        if (seriesName.isBlank()) return null

        val seriesVolume = parseVolume(values["volume"]) ?: parseVolume(values["number"])
        ComicSeriesMetadata(seriesName = seriesName, seriesVolume = seriesVolume)
    } catch (_: Exception) {
        null
    }
}

private fun Element.localElementName(): String =
    (localName ?: nodeName.substringAfter(':'))
        .trim()
        .lowercase(Locale.ROOT)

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

    val bytes = zip.getInputStream(entry).use { stream ->
        readBytesWithLimit(stream, MAX_COMIC_INFO_BYTES)
    } ?: return null

    return parseComicInfoSeries(bytes.toString(Charsets.UTF_8))
}

private fun readBytesWithLimit(input: InputStream, limit: Long): ByteArray? {
    val output = ByteArrayOutputStream()
    val buffer = ByteArray(8192)
    var total = 0L

    while (true) {
        val read = input.read(buffer)
        if (read == -1) return output.toByteArray()
        total += read
        if (total > limit) return null
        output.write(buffer, 0, read)
    }
}

internal fun readComicSeriesMetadata(context: Context, uri: Uri): ComicSeriesMetadata? {
    return try {
        val parcelFileDescriptor = context.contentResolver.openFileDescriptor(uri, "r")
            ?: return null

        if (parcelFileDescriptor.statSize < 0) {
            parcelFileDescriptor.close()
            return readComicSeriesMetadataFromTempCopy(context, uri)
        }

        val input = ParcelFileDescriptor.AutoCloseInputStream(parcelFileDescriptor)
        try {
            val channel = input.channel
            try {
                openZipFile(channel).use { zip -> return readComicSeriesMetadata(zip) }
            } finally {
                try {
                    channel.close()
                } catch (_: Exception) {
                }
            }
        } finally {
            try {
                input.close()
            } catch (_: Exception) {
            }
        }
    } catch (e: Exception) {
        Log.w(TAG, "Could not read ComicInfo.xml from $uri", e)
        null
    }
}

private fun readComicSeriesMetadataFromTempCopy(
    context: Context,
    uri: Uri
): ComicSeriesMetadata? {
    val knownSize = queryFileSize(context, uri)?.takeIf { it > 0 }
    val limit = fallbackCopyLimit(knownSize, availableCacheBytes(context)) ?: return null

    val tempFile = try {
        File.createTempFile("cbz-comicinfo-", ".tmp", context.cacheDir)
    } catch (e: Exception) {
        Log.e(TAG, "Could not create temp file for $uri", e)
        return null
    }

    return try {
        val copied = context.contentResolver.openInputStream(uri)?.use { input ->
            tempFile.outputStream().use { output ->
                copyWithLimit(input, output, limit)
            }
        } ?: return null

        if (!copied) return null

        val channel = FileChannel.open(tempFile.toPath(), StandardOpenOption.READ)
        try {
            openZipFile(channel).use { zip -> readComicSeriesMetadata(zip) }
        } finally {
            try {
                channel.close()
            } catch (_: Exception) {
            }
        }
    } catch (e: Exception) {
        Log.w(TAG, "Could not read ComicInfo.xml from temporary copy of $uri", e)
        null
    } finally {
        tempFile.delete()
    }
}

private fun queryFileSize(context: Context, uri: Uri): Long? {
    return try {
        context.contentResolver
            .query(uri, arrayOf(OpenableColumns.SIZE), null, null, null)
            ?.use { cursor ->
                if (!cursor.moveToFirst()) return@use null
                val index = cursor.getColumnIndex(OpenableColumns.SIZE)
                if (index < 0 || cursor.isNull(index)) null else cursor.getLong(index)
            }
    } catch (_: Exception) {
        null
    }
}

private fun availableCacheBytes(context: Context): Long {
    return try {
        StatFs(context.cacheDir.path).availableBytes
    } catch (_: Exception) {
        0L
    }
}
