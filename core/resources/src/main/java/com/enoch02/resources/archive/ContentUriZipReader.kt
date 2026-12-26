package com.enoch02.resources.archive

import android.content.Context
import android.net.Uri
import android.os.ParcelFileDescriptor
import android.os.StatFs
import android.provider.OpenableColumns
import android.util.Log
import org.apache.commons.compress.archivers.zip.ZipFile
import java.io.ByteArrayOutputStream
import java.io.File
import java.io.InputStream
import java.nio.channels.FileChannel
import java.nio.file.StandardOpenOption

private const val TAG = "ContentUriZipReader"

internal fun readStreamBytesWithLimit(input: InputStream, limit: Long): ByteArray? {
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

/**
 * Opens a zip-backed content URI and runs [block] while the archive is available.
 *
 * Returns null when the URI cannot be opened or the non-seekable fallback copy cannot be made.
 */
internal fun <T> readWithZipFromUri(
    context: Context,
    uri: Uri,
    block: (ZipFile) -> T
): T? {
    return try {
        val parcelFileDescriptor = context.contentResolver.openFileDescriptor(uri, "r")
            ?: return null

        if (parcelFileDescriptor.statSize < 0) {
            parcelFileDescriptor.close()
            return readWithZipFromTempCopy(context, uri, block)
        }

        val input = ParcelFileDescriptor.AutoCloseInputStream(parcelFileDescriptor)
        try {
            val channel = input.channel
            try {
                openZipFile(channel).use(block)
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
        Log.w(TAG, "Could not read zip from $uri", e)
        null
    }
}

private fun <T> readWithZipFromTempCopy(
    context: Context,
    uri: Uri,
    block: (ZipFile) -> T
): T? {
    val knownSize = queryContentUriSize(context, uri)?.takeIf { it > 0 }
    val limit = fallbackCopyLimit(knownSize, availableCacheBytes(context)) ?: return null

    val tempFile = try {
        File.createTempFile("zip-content-", ".tmp", context.cacheDir)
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
            openZipFile(channel).use(block)
        } finally {
            try {
                channel.close()
            } catch (_: Exception) {
            }
        }
    } catch (e: Exception) {
        Log.w(TAG, "Could not read zip from temporary copy of $uri", e)
        null
    } finally {
        tempFile.delete()
    }
}

internal fun queryContentUriSize(context: Context, uri: Uri): Long? {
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
