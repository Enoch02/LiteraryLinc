package com.enoch02.resources.documents

import android.content.Context
import android.database.Cursor
import android.net.Uri
import android.provider.OpenableColumns
import android.util.Log
import com.artifex.mupdf.fitz.SeekableInputStream
import com.enoch02.resources.mupdf.ContentInputStream
import com.enoch02.resources.mupdf.MuPDFCore
import kotlin.math.max
import kotlin.math.roundToInt

private const val TAG = "DocumentMetadata"

data class DocumentMetadata(
    val author: String,
    val title: String,
    val sizeInMb: Double,
    val pages: Int,
    val currentPage: Int
)

/**
 * Obtains document metadata using [MuPDFCore]
 *
 * @param context The context for accessing the content resolver.
 * @param uri The Uri of the document file.
 * @param format The detected document format.
 * @return [DocumentMetadata] if data is available or null
 */
internal fun getDocumentMetadata(
    context: Context,
    uri: Uri,
    format: DocumentFormat
): DocumentMetadata? {
    var cursor: Cursor? = null
    val mimeType = format.mimeTypes.first()
    var fileSize = 0L
    fun roundToTwoDecimalPlaces(number: Double): Double {
        return (number * 100).roundToInt() / 100.0
    }

    try {
        cursor = context.contentResolver.query(uri, null, null, null, null)

        if (cursor != null && cursor.moveToFirst()) {
            val idx = cursor.getColumnIndex(OpenableColumns.SIZE)
            if (idx >= 0) {
                fileSize = when (cursor.getType(idx)) {
                    Cursor.FIELD_TYPE_INTEGER,
                    Cursor.FIELD_TYPE_FLOAT,
                    Cursor.FIELD_TYPE_STRING -> cursor.getString(idx)?.toLongOrNull() ?: 0L

                    else -> 0L
                }
            }
        }
    } catch (_: Exception) {
        // Ignore any exception and depend on default values for title
        // and size unless one was decoded
    } finally {
        cursor?.close()
    }

    val contentStream = try {
        ContentInputStream(context.contentResolver, uri, fileSize)
    } catch (e: Exception) {
        Log.e(TAG, "Could not open document stream: ${e.message}")
        null
    } ?: return null

    val core = openStream(contentStream, mimeType)
    val fileSizeInMb = if (fileSize > 0L) fileSize.toDouble() / (1024 * 1024) else 0.0

    if (core == null) {
        try {
            contentStream.close()
        } catch (e: Exception) {
            Log.e(TAG, "Could not close document stream: ${e.message}")
        }
        return null
    }

    try {
        return DocumentMetadata(
            author = core.author,
            title = core.title,
            sizeInMb = roundToTwoDecimalPlaces(fileSizeInMb),
            pages = core.countPages(),
            currentPage = max(core.currentPage, 0)
        )
    } catch (e: Exception) {
        Log.e(TAG, "Error reading document metadata: $e")
        return null
    } finally {
        core.onDestroy()
        try {
            contentStream.close()
        } catch (e: Exception) {
            Log.e(TAG, "Could not close document stream: ${e.message}")
        }
    }
}

private fun openStream(stm: SeekableInputStream, magic: String): MuPDFCore? {
    val core: MuPDFCore?

    try {
        core = MuPDFCore(stm, magic)
    } catch (e: Exception) {
        Log.e(TAG, "Error opening document stream: $e")
        return null
    }
    return core
}
