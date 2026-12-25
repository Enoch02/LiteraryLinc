package com.enoch02.resources.workers.file_scan.util.convert

import com.enoch02.resources.workers.file_scan.util.isComicInfoEntry
import com.enoch02.resources.workers.file_scan.util.isImageEntry
import com.github.junrar.Archive
import com.github.junrar.ArchiveOptions
import com.github.junrar.RarFormat
import com.github.junrar.exception.InitDeciphererFailedException
import com.github.junrar.exception.MissingNextVolumeException
import com.github.junrar.exception.MissingPreviousVolumeException
import com.github.junrar.exception.RarException
import com.github.junrar.exception.UnsafeLinkException
import com.github.junrar.exception.UnsupportedDictionarySizeException
import com.github.junrar.exception.UnsupportedRarEncryptedException
import com.github.junrar.exception.UnsupportedRarMethodException
import com.github.junrar.exception.UnsupportedRarVersionException
import com.github.junrar.exception.WrongPasswordException
import com.github.junrar.rarfile.FileHeader
import com.github.junrar.rarfile.MainHeader
import com.github.junrar.rarfile.rar5.Rar5MainHeader
import com.github.junrar.volume.FileVolume
import com.github.junrar.volume.Volume
import com.github.junrar.volume.VolumeManager
import org.apache.commons.compress.archivers.zip.ZipArchiveEntry
import org.apache.commons.compress.archivers.zip.ZipArchiveOutputStream
import org.apache.commons.compress.archivers.zip.ZipMethod
import java.io.BufferedOutputStream
import java.io.File
import java.io.FilterOutputStream
import java.io.IOException
import java.io.OutputStream
import java.nio.file.FileSystemException
import java.util.Locale
import java.util.concurrent.CancellationException
import java.util.zip.CRC32

internal enum class CbrConversionFailureReason {
    INSUFFICIENT_STORAGE,
    ENCRYPTED_OR_UNSUPPORTED_ARCHIVE,
    CORRUPT_ARCHIVE,
    NO_IMAGES,
    INVALID_ENTRY_PATH,
    DUPLICATE_ENTRY,
    IO_FAILURE
}

internal sealed interface CbrToCbzResult {
    data class Success(val imageCount: Int, val bytesWritten: Long) : CbrToCbzResult
    data class Failure(val reason: CbrConversionFailureReason) : CbrToCbzResult
}

private const val SAFETY_MARGIN_BYTES = 1024L * 1024
private const val SAFETY_MARGIN_DIVISOR = 10L
private const val ZIP_ENTRY_OVERHEAD_BYTES = 512L
private const val COPY_BUFFER_BYTES = 64 * 1024
private const val MAX_ARCHIVE_ENTRIES = 20_000
private const val MAX_ENTRY_BYTES = 512L * 1024 * 1024
private const val MAX_TOTAL_BYTES = 4L * 1024 * 1024 * 1024
private const val MAX_DICTIONARY_SIZE = 128L * 1024 * 1024
private const val ERRNO_ENOSPC = 28
private const val ERRNO_EDQUOT = 122

private val storageFailureMarkers = listOf(
    "enospc",
    "edquot",
    "no space left",
    "disk full",
    "quota",
    "not enough space",
    "out of space",
    "insufficient storage",
    "storage full",
    "filesystem full"
)

internal fun estimatedCbzSize(uncompressedEntryBytes: Long, entryCount: Int = 0): Long? {
    if (uncompressedEntryBytes < 0 || entryCount < 0) {
        return null
    }

    val margin = uncompressedEntryBytes / SAFETY_MARGIN_DIVISOR

    return runCatching {
        val overhead = Math.multiplyExact(entryCount.toLong(), ZIP_ENTRY_OVERHEAD_BYTES)
        var total = Math.addExact(uncompressedEntryBytes, margin)
        total = Math.addExact(total, overhead)
        Math.addExact(total, SAFETY_MARGIN_BYTES)
    }.getOrNull()
}

internal fun normalizeArchiveEntryPath(path: String): String? {
    val normalized = path.replace('\\', '/')

    if (normalized.startsWith('/') || hasAsciiDrivePrefix(normalized)) {
        return null
    }

    val segments = normalized.split('/')
    if (segments.any { it.isEmpty() || it == ".." }) {
        return null
    }

    val cleanedSegments = segments.filterNot { it == "." }
    if (cleanedSegments.isEmpty()) {
        return null
    }

    return cleanedSegments.joinToString("/")
}

private fun hasAsciiDrivePrefix(path: String): Boolean =
    path.length >= 2 &&
        ((path[0] in 'A'..'Z') || (path[0] in 'a'..'z')) &&
        path[1] == ':'

internal fun isIncludedCbrEntry(path: String): Boolean =
    isImageEntry(path) || isComicInfoEntry(path)

internal fun isInsufficientStorageFailure(error: Throwable): Boolean {
    return error.causeChain().any { cause ->
        when {
            cause is FileSystemException && isStorageFailureText(cause.reason) -> true
            androidErrno(cause) in setOf(ERRNO_ENOSPC, ERRNO_EDQUOT) -> true
            else -> isStorageFailureText(cause.message)
        }
    }
}

private fun isStorageFailureText(text: String?): Boolean {
    val normalized = text?.lowercase(Locale.ROOT) ?: return false
    return storageFailureMarkers.any { normalized.contains(it) }
}

private fun androidErrno(cause: Throwable): Int? {
    if (!cause.javaClass.name.endsWith(".ErrnoException")) {
        return null
    }

    return runCatching {
        cause.javaClass.getMethod("getErrno").invoke(cause) as? Int
    }.getOrNull()
}

private fun Throwable.causeChain(): Sequence<Throwable> =
    generateSequence(this) { current -> current.cause?.takeIf { it !== current } }

private fun Throwable.findCancellation(): CancellationException? =
    causeChain().filterIsInstance<CancellationException>().firstOrNull()

private fun Throwable.rethrowIfCancellation() {
    findCancellation()?.let { throw it }
}

private fun Throwable.isUnsupportedOrEncryptedArchiveFailure(): Boolean =
    this is UnsupportedRarVersionException ||
        this is UnsupportedRarEncryptedException ||
        this is WrongPasswordException ||
        this is InitDeciphererFailedException ||
        this is MissingNextVolumeException ||
        this is MissingPreviousVolumeException ||
        this is UnsupportedDictionarySizeException ||
        this is UnsupportedRarMethodException ||
        this is UnsafeLinkException

private fun classifyFailure(error: Throwable): CbrConversionFailureReason {
    val causes = error.causeChain().toList()

    if (isInsufficientStorageFailure(error)) {
        return CbrConversionFailureReason.INSUFFICIENT_STORAGE
    }
    if (causes.any { it.isUnsupportedOrEncryptedArchiveFailure() }) {
        return CbrConversionFailureReason.ENCRYPTED_OR_UNSUPPORTED_ARCHIVE
    }
    if (causes.any { it is RarException }) {
        return CbrConversionFailureReason.CORRUPT_ARCHIVE
    }
    if (causes.any { it is IOException }) {
        return CbrConversionFailureReason.IO_FAILURE
    }
    return CbrConversionFailureReason.CORRUPT_ARCHIVE
}

private class ConversionFailureException(
    val reason: CbrConversionFailureReason
) : Exception()

private class FlushOnCloseOutputStream(output: OutputStream) : FilterOutputStream(output) {
    override fun write(b: ByteArray, off: Int, len: Int) {
        out.write(b, off, len)
    }

    override fun close() = flush()
}

private class SingleFileVolumeManager(private val source: File) : VolumeManager {
    override fun nextVolume(archive: Archive, lastVolume: Volume?): Volume? {
        if (lastVolume != null) {
            return null
        }
        return FileVolume(archive, source)
    }
}

private data class CbrEntry(
    val header: FileHeader,
    val path: String,
    val declaredSize: Long?,
    val crcAvailable: Boolean
)

internal class CbrToCbzConverter {
    /**
     * Finishes the ZIP data but leaves [output] open for its caller. On [CbrToCbzResult.Failure]
     * or an exception, [output] may contain partial archive data that the caller must discard.
     */
    fun convert(
        source: File,
        output: OutputStream,
        availableBytes: Long? = null,
        checkActive: () -> Unit = {}
    ): CbrToCbzResult {
        val archive = try {
            checkActive()
            openArchive(source)
        } catch (error: Exception) {
            error.rethrowIfCancellation()
            return failureFor(error)
        }

        try {
            checkActive()
            if (archive.hasBrokenHeaders()) {
                return CbrToCbzResult.Failure(CbrConversionFailureReason.CORRUPT_ARCHIVE)
            }
            if (archive.headers.size > MAX_ARCHIVE_ENTRIES) {
                return CbrToCbzResult.Failure(
                    CbrConversionFailureReason.ENCRYPTED_OR_UNSUPPORTED_ARCHIVE
                )
            }
            if (isMultiVolumeArchive(archive) || archive.isEncrypted) {
                return CbrToCbzResult.Failure(
                    CbrConversionFailureReason.ENCRYPTED_OR_UNSUPPORTED_ARCHIVE
                )
            }

            val format = archive.format
            val entries = mutableListOf<CbrEntry>()
            val names = mutableSetOf<String>()
            var estimatedBytes = 0L

            for (header in archive.fileHeaders) {
                checkActive()
                if (header.isEncrypted) {
                    return CbrToCbzResult.Failure(
                        CbrConversionFailureReason.ENCRYPTED_OR_UNSUPPORTED_ARCHIVE
                    )
                }
                if (header.isSplitBefore || header.isSplitAfter) {
                    return CbrToCbzResult.Failure(
                        CbrConversionFailureReason.ENCRYPTED_OR_UNSUPPORTED_ARCHIVE
                    )
                }
                if (header.isDirectory) {
                    continue
                }
                if (!isIncludedCbrEntry(header.fileName)) {
                    continue
                }

                val path = normalizeArchiveEntryPath(header.fileName)
                    ?: return CbrToCbzResult.Failure(CbrConversionFailureReason.INVALID_ENTRY_PATH)

                if (!names.add(path.lowercase(Locale.ROOT))) {
                    return CbrToCbzResult.Failure(CbrConversionFailureReason.DUPLICATE_ENTRY)
                }

                val unpackSize = header.fullUnpackSize
                val sizeKnown = !header.isUnpSizeUnknown &&
                    unpackSize >= 0 &&
                    unpackSize != Long.MAX_VALUE
                val declaredSize = if (sizeKnown) {
                    if (unpackSize > MAX_ENTRY_BYTES ||
                        estimatedBytes > MAX_TOTAL_BYTES - unpackSize
                    ) {
                        return CbrToCbzResult.Failure(
                            CbrConversionFailureReason.ENCRYPTED_OR_UNSUPPORTED_ARCHIVE
                        )
                    }
                    estimatedBytes += unpackSize
                    unpackSize
                } else {
                    null
                }

                entries += CbrEntry(
                    header = header,
                    path = path,
                    declaredSize = declaredSize,
                    crcAvailable = header.hasFileCrc() && format != RarFormat.RAR14
                )
                if (entries.size > MAX_ARCHIVE_ENTRIES) {
                    return CbrToCbzResult.Failure(
                        CbrConversionFailureReason.ENCRYPTED_OR_UNSUPPORTED_ARCHIVE
                    )
                }
            }

            val imageCount = entries.count { isImageEntry(it.path) }
            if (imageCount == 0) {
                return CbrToCbzResult.Failure(CbrConversionFailureReason.NO_IMAGES)
            }

            val requiredBytes = estimatedCbzSize(estimatedBytes, entries.size)
                ?: return CbrToCbzResult.Failure(CbrConversionFailureReason.CORRUPT_ARCHIVE)
            if (availableBytes != null && requiredBytes > availableBytes) {
                return CbrToCbzResult.Failure(CbrConversionFailureReason.INSUFFICIENT_STORAGE)
            }

            val bytesWritten = writeCbz(archive, entries, output, checkActive)
            return CbrToCbzResult.Success(imageCount, bytesWritten)
        } catch (error: Exception) {
            error.rethrowIfCancellation()
            return failureFor(error)
        } finally {
            runCatching { archive.close() }
        }
    }

    private fun openArchive(source: File): Archive {
        val options = ArchiveOptions.builder()
            .maxDictionarySize(MAX_DICTIONARY_SIZE)
            .build()
        return Archive(SingleFileVolumeManager(source), options)
    }

    private fun isMultiVolumeArchive(archive: Archive): Boolean {
        val mainHeader: MainHeader? = archive.mainHeader

        return mainHeader?.isMultiVolume == true || archive.headers.any { block ->
            block is Rar5MainHeader && (block.isVolume || block.isNextVolume)
        }
    }

    private fun writeCbz(
        archive: Archive,
        entries: List<CbrEntry>,
        output: OutputStream,
        checkActive: () -> Unit
    ): Long {
        val zip = ZipArchiveOutputStream(
            BufferedOutputStream(FlushOnCloseOutputStream(output), COPY_BUFFER_BYTES)
        )
        try {
            val buffer = ByteArray(COPY_BUFFER_BYTES)
            val crc = CRC32()
            var totalBytesWritten = 0L

            for ((header, path, storeSize, crcAvailable) in entries) {
                checkActive()
                val canStore = isImageEntry(path) &&
                    storeSize != null &&
                        crcAvailable

                val zipEntry = ZipArchiveEntry(path)
                zipEntry.method = if (canStore) {
                    ZipMethod.STORED.code
                } else {
                    ZipMethod.DEFLATED.code
                }
                if (canStore) {
                    zipEntry.size = storeSize
                    zipEntry.crc = Integer.toUnsignedLong(header.fileCRC)
                }

                zip.putArchiveEntry(zipEntry)

                var entryBytesWritten = 0L
                crc.reset()
                val input = archive.getInputStream(header)
                try {
                    while (true) {
                        checkActive()
                        val count = input.read(buffer)
                        if (count < 0) {
                            break
                        }
                        if (count == 0) {
                            continue
                        }

                        entryBytesWritten += count
                        totalBytesWritten += count
                        if (entryBytesWritten > MAX_ENTRY_BYTES ||
                            totalBytesWritten > MAX_TOTAL_BYTES
                        ) {
                            throw ConversionFailureException(
                                CbrConversionFailureReason.ENCRYPTED_OR_UNSUPPORTED_ARCHIVE
                            )
                        }
                        if (storeSize != null && entryBytesWritten > storeSize) {
                            throw ConversionFailureException(
                                CbrConversionFailureReason.CORRUPT_ARCHIVE
                            )
                        }
                        if (crcAvailable) {
                            crc.update(buffer, 0, count)
                        }

                        zip.write(buffer, 0, count)
                    }
                } finally {
                    runCatching { input.close() }
                }

                if (storeSize != null && entryBytesWritten != storeSize) {
                    throw ConversionFailureException(CbrConversionFailureReason.CORRUPT_ARCHIVE)
                }
                if (crcAvailable &&
                    crc.value != Integer.toUnsignedLong(header.fileCRC)
                ) {
                    throw ConversionFailureException(CbrConversionFailureReason.CORRUPT_ARCHIVE)
                }

                zip.closeArchiveEntry()
            }

            checkActive()
            zip.finish()
            zip.flush()
            return totalBytesWritten
        } finally {
            runCatching { zip.close() }
        }
    }

    private fun failureFor(error: Throwable): CbrToCbzResult.Failure {
        val reason = (error as? ConversionFailureException)?.reason
            ?: classifyFailure(error)
        return CbrToCbzResult.Failure(reason)
    }
}
