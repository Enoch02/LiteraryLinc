package com.enoch02.resources.workers.file_scan.util

import com.enoch02.resources.extensions.naturalCompare
import org.apache.commons.compress.archivers.zip.ZipArchiveEntry
import org.apache.commons.compress.archivers.zip.ZipFile
import java.nio.channels.SeekableByteChannel
import java.util.Locale

internal const val MAX_COVER_ENTRY_BYTES = 32L * 1024 * 1024

private val imageExtensions = setOf(
    "jpg",
    "jpeg",
    "png",
    "webp",
    "avif",
    "bmp",
    "gif",
    "jfif"
)

internal fun openZipFile(channel: SeekableByteChannel): ZipFile {
    return ZipFile.Builder()
        .setSeekableByteChannel(channel)
        .setIgnoreLocalFileHeader(true)
        .get()
}

internal fun selectCoverEntry(zip: ZipFile): ZipArchiveEntry? {
    return zip.entries.asSequence()
        .filter { entry ->
            !entry.isDirectory &&
                isImageEntry(entry.name) &&
                zip.canReadEntryData(entry)
        }
        .minWithOrNull { first, second ->
            first.name.naturalCompare(second.name)
        }
}

internal fun isImageEntry(name: String): Boolean {
    val normalized = name.replace('\\', '/')
    if (normalized.startsWith("__MACOSX/") || normalized.contains("/__MACOSX/")) return false

    val fileName = normalized.substringAfterLast('/')
    if (fileName.isEmpty() || fileName.startsWith(".")) return false

    val extension = fileName.substringAfterLast('.', "").lowercase(Locale.ROOT)
    return extension in imageExtensions
}
