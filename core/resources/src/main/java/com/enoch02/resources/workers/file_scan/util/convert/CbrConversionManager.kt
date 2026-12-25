package com.enoch02.resources.workers.file_scan.util.convert

import android.content.Context
import android.os.StatFs
import android.util.Log
import androidx.documentfile.provider.DocumentFile
import com.enoch02.resources.workers.MAX_REPORTED_CBR_CONVERSION_FAILURES
import com.enoch02.resources.workers.file_scan.util.MAX_FALLBACK_COPY_BYTES
import com.enoch02.resources.workers.file_scan.util.MIN_FREE_CACHE_BYTES
import java.io.File
import java.io.IOException
import java.io.InputStream
import java.io.OutputStream
import java.nio.file.AccessDeniedException
import java.nio.file.FileSystemException
import java.util.Locale
import java.util.concurrent.CancellationException

private const val COPY_BUFFER_BYTES = 64 * 1024
private const val TEMP_SOURCE_PREFIX = "cbr-convert-"
private const val TEMP_SOURCE_SUFFIX = ".cbr"
private const val CBZ_MIME_TYPE = "application/vnd.comicbook+zip"
private const val TEMP_MIME_TYPE = "application/octet-stream"
private const val FAILURE_DELIMITER = '|'
private const val TAG = "CbrConversion"

private val permissionFailureMarkers = listOf(
    "eacces",
    "eperm",
    "permission denied",
    "operation not permitted"
)

enum class CbrConversionReason {
    INSUFFICIENT_STORAGE,
    ENCRYPTED_OR_UNSUPPORTED_ARCHIVE,
    CORRUPT_ARCHIVE,
    NO_IMAGES,
    TARGET_EXISTS,
    WRITE_PERMISSION_DENIED,
    SOURCE_DELETE_FAILED,
    IO_FAILURE
}

data class CbrConversionFailure(
    val fileName: String,
    val reason: CbrConversionReason
)

internal sealed interface CbrConversionOutcome {
    data class Converted(val targetFile: DocumentFile) : CbrConversionOutcome
    data class Failed(val failures: List<CbrConversionFailure>) : CbrConversionOutcome
}

internal fun CbrConversionFailureReason.toConversionReason(): CbrConversionReason =
    when (this) {
        CbrConversionFailureReason.INSUFFICIENT_STORAGE ->
            CbrConversionReason.INSUFFICIENT_STORAGE

        CbrConversionFailureReason.ENCRYPTED_OR_UNSUPPORTED_ARCHIVE ->
            CbrConversionReason.ENCRYPTED_OR_UNSUPPORTED_ARCHIVE

        CbrConversionFailureReason.CORRUPT_ARCHIVE,
        CbrConversionFailureReason.INVALID_ENTRY_PATH,
        CbrConversionFailureReason.DUPLICATE_ENTRY ->
            CbrConversionReason.CORRUPT_ARCHIVE

        CbrConversionFailureReason.NO_IMAGES -> CbrConversionReason.NO_IMAGES
        CbrConversionFailureReason.IO_FAILURE -> CbrConversionReason.IO_FAILURE
    }

internal fun targetCbzName(sourceName: String?): String? {
    if (sourceName.isNullOrBlank()) return null

    val dotIndex = sourceName.lastIndexOf('.')
    if (dotIndex <= 0 || dotIndex == sourceName.lastIndex) return null

    val extension = sourceName.substring(dotIndex + 1)
    if (!extension.equals("cbr", ignoreCase = true)) return null

    val baseName = sourceName.substring(0, dotIndex)
    if (baseName.isBlank()) return null

    return "$baseName.cbz"
}

internal fun temporaryCbzName(targetName: String): String =
    "${targetName.removeSuffix(".cbz")}.cbr-convert.tmp"

internal fun hasNameCollision(existingNames: Iterable<String?>, targetName: String): Boolean =
    existingNames.any { existing -> existing?.equals(targetName, ignoreCase = true) == true }

internal fun cacheCopyLimit(availableCacheBytes: Long?): Long {
    if (availableCacheBytes == null) return MAX_FALLBACK_COPY_BYTES

    val availableAfterCopy = availableCacheBytes - MIN_FREE_CACHE_BYTES
    if (availableAfterCopy <= 0L) return 0L
    return minOf(MAX_FALLBACK_COPY_BYTES, availableAfterCopy)
}

internal fun canCopySourceToCache(sourceLength: Long?, availableCacheBytes: Long?): Boolean {
    val limit = cacheCopyLimit(availableCacheBytes)
    if (limit <= 0L) return false
    if (sourceLength == null || sourceLength <= 0L) return true
    return sourceLength <= limit
}

internal fun copySourceWithLimit(
    input: InputStream,
    output: OutputStream,
    copyLimit: Long,
    checkActive: () -> Unit = {}
): Boolean {
    val buffer = ByteArray(COPY_BUFFER_BYTES)
    var copiedBytes = 0L
    while (true) {
        checkActive()
        val read = input.read(buffer)
        if (read < 0) return true
        if (read == 0) continue
        if (read > copyLimit - copiedBytes) return false
        copiedBytes += read
        output.write(buffer, 0, read)
    }
}

internal fun isPermissionDeniedFailure(error: Throwable): Boolean =
    error.causeChain().any { cause ->
        cause is SecurityException ||
                cause is AccessDeniedException ||
                (cause is FileSystemException && isPermissionFailureText(cause.reason)) ||
                isPermissionFailureText(cause.message)
    }

private fun isPermissionFailureText(text: String?): Boolean {
    val normalized = text?.lowercase(Locale.ROOT) ?: return false
    return permissionFailureMarkers.any { normalized.contains(it) }
}

internal fun classifyCbrStorageFailure(error: Throwable): CbrConversionReason =
    when {
        isInsufficientStorageFailure(error) -> CbrConversionReason.INSUFFICIENT_STORAGE
        isPermissionDeniedFailure(error) -> CbrConversionReason.WRITE_PERMISSION_DENIED
        else -> CbrConversionReason.IO_FAILURE
    }

internal fun encodeConversionFailure(failure: CbrConversionFailure): String =
    "${failure.reason.name}$FAILURE_DELIMITER${failure.fileName}"

internal fun decodeConversionFailure(encoded: String): CbrConversionFailure? {
    val delimiterIndex = encoded.indexOf(FAILURE_DELIMITER)
    if (delimiterIndex <= 0) return null

    val reasonName = encoded.substring(0, delimiterIndex)
    val reason = CbrConversionReason.entries.firstOrNull { it.name == reasonName }
        ?: return null
    val fileName = encoded.substring(delimiterIndex + 1)
    if (fileName.isBlank()) return null

    return CbrConversionFailure(fileName = fileName, reason = reason)
}

internal fun encodeConversionFailures(
    failures: List<CbrConversionFailure>,
    limit: Int = MAX_REPORTED_CBR_CONVERSION_FAILURES
): Array<String> =
    failures.take(limit.coerceAtLeast(0)).map(::encodeConversionFailure).toTypedArray()

fun decodeConversionFailures(values: List<String>?): List<CbrConversionFailure> =
    values.orEmpty().mapNotNull(::decodeConversionFailure)

private fun Throwable.causeChain(): Sequence<Throwable> =
    generateSequence(this) { current -> current.cause?.takeIf { it !== current } }

private fun Throwable.rethrowIfCancellation() {
    causeChain().filterIsInstance<CancellationException>().firstOrNull()?.let { throw it }
}

internal class CbrConversionManager(
    private val context: Context,
    private val converter: CbrToCbzConverter = CbrToCbzConverter()
) {
    fun convert(
        sourceFile: DocumentFile,
        parentFolder: DocumentFile? = null,
        checkActive: () -> Unit = {}
    ): CbrConversionOutcome {
        val displayName = sourceFile.name?.takeIf { it.isNotBlank() }
            ?: sourceFile.uri.toString()

        fun failed(reason: CbrConversionReason): CbrConversionOutcome.Failed {
            Log.w(TAG, "CBR conversion failed for $displayName: $reason")
            return CbrConversionOutcome.Failed(listOf(CbrConversionFailure(displayName, reason)))
        }

        checkActive()

        val targetName = targetCbzName(sourceFile.name)
            ?: return failed(CbrConversionReason.IO_FAILURE)

        val folder = try {
            resolveParentFolder(sourceFile, parentFolder)
        } catch (error: Exception) {
            error.rethrowIfCancellation()
            return failed(classifyCbrStorageFailure(error))
        } ?: return failed(CbrConversionReason.WRITE_PERMISSION_DENIED)

        if (!folder.isDirectory) return failed(CbrConversionReason.IO_FAILURE)
        if (!folder.canWrite()) return failed(CbrConversionReason.WRITE_PERMISSION_DENIED)

        val existingNames = folder.listFiles().map { it.name }
        if (hasNameCollision(existingNames, targetName)) {
            return failed(CbrConversionReason.TARGET_EXISTS)
        }

        val sourceLength = try {
            sourceFile.length().takeIf { it > 0L }
        } catch (error: Exception) {
            error.rethrowIfCancellation()
            null
        }

        val availableCache = availableCacheBytes()
        val copyLimit = cacheCopyLimit(availableCache)
        if (!canCopySourceToCache(sourceLength, availableCache)) {
            return failed(CbrConversionReason.INSUFFICIENT_STORAGE)
        }

        var sourceTemp: File? = null
        var staged: DocumentFile? = null
        var target: DocumentFile? = null
        var sourceDeleted = false

        try {
            val tempSource = try {
                File.createTempFile(TEMP_SOURCE_PREFIX, TEMP_SOURCE_SUFFIX, context.cacheDir)
            } catch (error: Exception) {
                error.rethrowIfCancellation()
                return failed(classifyCbrStorageFailure(error))
            }
            sourceTemp = tempSource

            try {
                val copied = copySourceToFile(sourceFile, tempSource, copyLimit, checkActive)
                if (!copied) {
                    return failed(CbrConversionReason.INSUFFICIENT_STORAGE)
                }
            } catch (error: Exception) {
                error.rethrowIfCancellation()
                return failed(classifyCbrStorageFailure(error))
            }

            checkActive()

            val tempDocument = try {
                folder.createFile(TEMP_MIME_TYPE, temporaryCbzName(targetName))
            } catch (error: Exception) {
                error.rethrowIfCancellation()
                return failed(classifyCbrStorageFailure(error))
            } ?: return failed(CbrConversionReason.IO_FAILURE)
            staged = tempDocument

            val conversionFailure = convertStaged(
                sourceTemp = tempSource,
                destination = tempDocument,
                folder = folder,
                checkActive = checkActive
            )
            if (conversionFailure != null) {
                return failed(conversionFailure)
            }

            checkActive()

            val currentNames = folder.listFiles().map { it.name }
            if (hasNameCollision(currentNames, targetName)) {
                return failed(CbrConversionReason.TARGET_EXISTS)
            }

            when (
                val commit = commitStagedTarget(
                    folder = folder,
                    staged = tempDocument,
                    targetName = targetName,
                    checkActive = checkActive,
                    onFallbackTargetChanged = { fallbackTarget -> target = fallbackTarget }
                )
            ) {
                is CommitResult.Failed -> {
                    val reasons = buildList {
                        add(commit.reason)
                        if (commit.cleanupFailed) add(CbrConversionReason.IO_FAILURE)
                    }
                    Log.w(
                        TAG,
                        "CBR conversion failed for $displayName: ${reasons.joinToString()}"
                    )
                    return CbrConversionOutcome.Failed(
                        reasons.map { reason -> CbrConversionFailure(displayName, reason) }
                    )
                }
                is CommitResult.Committed -> {
                    staged = null
                    target = commit.target
                }
            }

            val convertedTarget = target ?: return failed(CbrConversionReason.IO_FAILURE)
            checkActive()

            val sourceDeleteSucceeded = try {
                sourceFile.delete()
            } catch (error: Exception) {
                error.rethrowIfCancellation()
                false
            }

            if (!sourceDeleteSucceeded) {
                target = null
                val cleanedUp = deleteDocument(convertedTarget)
                val failures = mutableListOf(
                    CbrConversionFailure(displayName, CbrConversionReason.SOURCE_DELETE_FAILED)
                )
                if (!cleanedUp) {
                    failures += CbrConversionFailure(displayName, CbrConversionReason.IO_FAILURE)
                }
                Log.w(
                    TAG,
                    "CBR conversion failed for $displayName: " +
                        failures.joinToString { it.reason.name }
                )
                return CbrConversionOutcome.Failed(failures)
            }

            sourceDeleted = true
            Log.i(TAG, "Converted $displayName to ${convertedTarget.name}")
            return CbrConversionOutcome.Converted(convertedTarget)
        } catch (error: Exception) {
            error.rethrowIfCancellation()
            return failed(classifyCbrStorageFailure(error))
        } finally {
            if (!sourceDeleted) {
                target?.let { deleteDocument(it) }
                staged?.let { deleteDocument(it) }
            }
            sourceTemp?.let { file ->
                try {
                    file.delete()
                } catch (_: Exception) {
                }
            }
        }
    }

    private fun resolveParentFolder(
        sourceFile: DocumentFile,
        parentFolder: DocumentFile?
    ): DocumentFile? {
        if (parentFolder != null && parentFolder.isDirectory) return parentFolder
        return sourceFile.parentFile?.takeIf { it.isDirectory }
    }

    private fun availableCacheBytes(): Long? =
        try {
            StatFs(context.cacheDir.path).availableBytes
        } catch (_: Exception) {
            null
        }

    private fun availableDestinationBytes(folder: DocumentFile): Long? {
        val uri = folder.uri
        if (uri.scheme != "file") return null
        val path = uri.path ?: return null
        return try {
            StatFs(path).availableBytes
        } catch (_: Exception) {
            null
        }
    }

    private fun copySourceToFile(
        sourceFile: DocumentFile,
        destination: File,
        copyLimit: Long,
        checkActive: () -> Unit
    ): Boolean {
        val input = context.contentResolver.openInputStream(sourceFile.uri)
            ?: throw IOException("Could not open source archive: ${sourceFile.uri}")
        input.use { source ->
            destination.outputStream().use { output ->
                return copySourceWithLimit(source, output, copyLimit, checkActive)
            }
        }
    }

    private fun convertStaged(
        sourceTemp: File,
        destination: DocumentFile,
        folder: DocumentFile,
        checkActive: () -> Unit
    ): CbrConversionReason? {
        val output = try {
            context.contentResolver.openOutputStream(destination.uri, "w")
                ?: throw IOException("Could not open conversion output")
        } catch (error: Exception) {
            error.rethrowIfCancellation()
            return classifyCbrStorageFailure(error)
        }

        var result: CbrToCbzResult? = null
        var failure: Exception? = null
        try {
            result = converter.convert(
                source = sourceTemp,
                output = output,
                availableBytes = availableDestinationBytes(folder),
                checkActive = checkActive
            )
        } catch (error: Exception) {
            failure = error
        } finally {
            try {
                output.close()
            } catch (error: Exception) {
                if (failure == null) failure = error
            }
        }

        failure?.rethrowIfCancellation()

        return when (val conversion = result) {
            is CbrToCbzResult.Success -> failure?.let { classifyCbrStorageFailure(it) }
            is CbrToCbzResult.Failure -> conversion.reason.toConversionReason()
            null -> classifyCbrStorageFailure(failure ?: IOException("CBR conversion failed"))
        }
    }

    private fun commitStagedTarget(
        folder: DocumentFile,
        staged: DocumentFile,
        targetName: String,
        checkActive: () -> Unit,
        onFallbackTargetChanged: (DocumentFile?) -> Unit
    ): CommitResult {
        checkActive()
        val renamed = try {
            staged.renameTo(targetName)
        } catch (error: Exception) {
            error.rethrowIfCancellation()
            false
        }
        if (renamed) {
            return CommitResult.Committed(staged)
        }

        checkActive()
        val target = try {
            folder.createFile(CBZ_MIME_TYPE, targetName)
        } catch (error: Exception) {
            error.rethrowIfCancellation()
            return CommitResult.Failed(classifyCbrStorageFailure(error))
        } ?: return CommitResult.Failed(CbrConversionReason.IO_FAILURE)
        onFallbackTargetChanged(target)

        if (!target.name.equals(targetName, ignoreCase = true)) {
            val cleanedUp = deleteDocument(target)
            if (cleanedUp) onFallbackTargetChanged(null)
            return CommitResult.Failed(
                reason = CbrConversionReason.TARGET_EXISTS,
                cleanupFailed = !cleanedUp
            )
        }

        return try {
            copyDocument(staged, target, checkActive)
            if (!deleteDocument(staged)) {
                val cleanedUp = deleteDocument(target)
                if (cleanedUp) onFallbackTargetChanged(null)
                CommitResult.Failed(
                    reason = CbrConversionReason.IO_FAILURE,
                    cleanupFailed = !cleanedUp
                )
            } else {
                CommitResult.Committed(target)
            }
        } catch (error: Exception) {
            val cleanedUp = deleteDocument(target)
            if (cleanedUp) onFallbackTargetChanged(null)
            error.rethrowIfCancellation()
            CommitResult.Failed(
                reason = classifyCbrStorageFailure(error),
                cleanupFailed = !cleanedUp
            )
        }
    }

    private fun copyDocument(
        source: DocumentFile,
        destination: DocumentFile,
        checkActive: () -> Unit
    ) {
        val input = context.contentResolver.openInputStream(source.uri)
            ?: throw IOException("Could not open staged archive: ${source.uri}")
        input.use { sourceStream ->
            val output = context.contentResolver.openOutputStream(destination.uri, "w")
                ?: throw IOException("Could not open target archive: ${destination.uri}")
            output.use { targetStream ->
                val buffer = ByteArray(COPY_BUFFER_BYTES)
                while (true) {
                    checkActive()
                    val read = sourceStream.read(buffer)
                    if (read < 0) break
                    if (read == 0) continue
                    targetStream.write(buffer, 0, read)
                }
            }
        }
    }

    private fun deleteDocument(document: DocumentFile): Boolean =
        try {
            document.delete()
        } catch (_: Exception) {
            false
        }

    private sealed interface CommitResult {
        data class Committed(val target: DocumentFile) : CommitResult
        data class Failed(
            val reason: CbrConversionReason,
            val cleanupFailed: Boolean = false
        ) : CommitResult
    }
}
