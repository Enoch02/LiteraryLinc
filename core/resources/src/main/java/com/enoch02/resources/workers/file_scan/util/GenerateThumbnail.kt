package com.enoch02.resources.workers.file_scan.util

import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.pdf.PdfRenderer
import android.net.Uri
import android.os.ParcelFileDescriptor
import android.os.StatFs
import android.provider.OpenableColumns
import android.util.Log
import androidx.core.graphics.createBitmap
import com.enoch02.coverfile.coverSampleSize
import com.enoch02.database.model.DOCUMENT_TYPE_IMAGE_FOLDER
import com.enoch02.resources.archive.MAX_COVER_ENTRY_BYTES
import com.enoch02.resources.archive.copyWithLimit
import com.enoch02.resources.archive.fallbackCopyLimit
import com.enoch02.resources.archive.openZipFile
import com.enoch02.resources.archive.selectCoverEntry
import com.enoch02.resources.documents.listImageFolderFiles
import nl.siegmann.epublib.epub.EpubReader
import org.apache.commons.compress.archivers.zip.ZipArchiveEntry
import org.apache.commons.compress.archivers.zip.ZipFile
import java.io.File
import java.nio.channels.FileChannel
import java.nio.file.StandardOpenOption
import java.util.Locale

private const val TAG = "GenerateThumbnail"

internal enum class ThumbnailSource {
    IMAGE_FOLDER,
    PDF,
    EPUB,
    CBZ
}

internal fun resolveThumbnailSource(
    documentType: String?,
    fileExtension: String
): ThumbnailSource? {
    if (documentType.equals(DOCUMENT_TYPE_IMAGE_FOLDER, ignoreCase = true)) {
        return ThumbnailSource.IMAGE_FOLDER
    }

    return when (fileExtension.trim().lowercase(Locale.ROOT)) {
        "pdf" -> ThumbnailSource.PDF
        "epub" -> ThumbnailSource.EPUB
        "cbz" -> ThumbnailSource.CBZ
        else -> null
    }
}

/**
 * Generates a thumbnail from the first image in supported file Uri.
 * Supported: PDF, epub, cbz, and image folders
 *
 * @param context The context for accessing the content resolver.
 * @param documentType Optional stored document type for formats that are not files.
 * @return A Bitmap of the first image or null if no image is found.
 */
fun Uri.generateThumbnail(context: Context, documentType: String? = null): Bitmap? {
    return try {
        val source = if (documentType.equals(DOCUMENT_TYPE_IMAGE_FOLDER, ignoreCase = true)) {
            resolveThumbnailSource(documentType, "")
        } else {
            resolveThumbnailSource(documentType, getFileExtension(context, this))
        }
        when (source) {
            ThumbnailSource.IMAGE_FOLDER -> generateImageFolderThumbnail(context, this)
            ThumbnailSource.PDF -> generatePdfThumbnail(context, this)
            ThumbnailSource.EPUB -> generateEpubThumbnail(context, this)
            ThumbnailSource.CBZ -> generateCbzThumbnail(context, this)
            null -> null
        }
    } catch (e: Exception) {
        Log.e(TAG, "generateThumbnail failed for $this", e)
        null
    }
}

private fun generateImageFolderThumbnail(context: Context, uri: Uri): Bitmap? {
    val firstImage = listImageFolderFiles(context, uri).firstOrNull() ?: return null

    return decodeImageUriThumbnail(context, firstImage.uri)
}

private fun decodeImageUriThumbnail(context: Context, uri: Uri): Bitmap? {
    val bounds = BitmapFactory.Options().apply { inJustDecodeBounds = true }

    val boundsStream = context.contentResolver.openInputStream(uri) ?: return null
    boundsStream.use { stream ->
        BitmapFactory.decodeStream(stream, null, bounds)
    }

    if (bounds.outWidth <= 0 || bounds.outHeight <= 0) return null

    val options = BitmapFactory.Options().apply {
        inSampleSize = coverSampleSize(bounds.outWidth, bounds.outHeight)
    }
    return try {
        context.contentResolver.openInputStream(uri)?.use { stream ->
            BitmapFactory.decodeStream(stream, null, options)
        }
    } catch (e: OutOfMemoryError) {
        Log.e(TAG, "Out of memory decoding folder image $uri", e)
        null
    }
}

/**
 * Generates a thumbnail from the first image in a PDF file.
 *
 * @param context The context for accessing the content resolver.
 * @param uri The Uri of the CBZ file.
 * @return A Bitmap of the first image or null if no image is found.
 */
private fun generatePdfThumbnail(context: Context, uri: Uri): Bitmap? {
    val parcelFileDescriptor = context.contentResolver.openFileDescriptor(uri, "r")
    return parcelFileDescriptor?.use { pfd ->
        val pdfRenderer = PdfRenderer(pfd)
        val page = pdfRenderer.openPage(0)

        val width = page.width
        val height = page.height

        val bitmap = createBitmap(width, height)
        val canvas = Canvas(bitmap)

        canvas.drawColor(Color.WHITE)

        // Render the PDF page on top of the white background
        page.render(bitmap, null, null, PdfRenderer.Page.RENDER_MODE_FOR_DISPLAY)
        page.close()

        pdfRenderer.close()
        bitmap
    }
}

/**
 * Generates a thumbnail from the first image in an EPUB file.
 *
 * @param context The context for accessing the content resolver.
 * @param uri The Uri of the CBZ file.
 * @return A Bitmap of the first image or null if no image is found.
 */
private fun generateEpubThumbnail(context: Context, uri: Uri): Bitmap? {
    context.contentResolver.openInputStream(uri)?.use { inputStream ->
        val epubReader = EpubReader()
        val book = epubReader.readEpub(inputStream)

        // Try to get the cover image
        val coverImage = book.coverImage
        if (coverImage != null) {
            return BitmapFactory.decodeStream(coverImage.inputStream)
        }

        // If no cover image, try to get the first image from the book
        for (resource in book.contents) {
            if (resource.mediaType.toString().startsWith("image/")) {
                return BitmapFactory.decodeStream(resource.inputStream)
            }
        }
    }
    return null
}

/**
 * Generates a thumbnail from the first image in a CBZ file.
 *
 * @param context The context for accessing the content resolver.
 * @param uri The Uri of the CBZ file.
 * @return A Bitmap of the first image or null if no image is found.
 */
private fun generateCbzThumbnail(context: Context, uri: Uri): Bitmap? {
    val parcelFileDescriptor = context.contentResolver.openFileDescriptor(uri, "r")
        ?: return null

    if (parcelFileDescriptor.statSize < 0) {
        parcelFileDescriptor.close()
        Log.d(TAG, "CBZ stream is not seekable, copying to cache: $uri")
        return readCbzCoverFromTempCopy(context, uri)
    }

    // ZipFile closes the channel it is given, which also closes this descriptor.
    val input = ParcelFileDescriptor.AutoCloseInputStream(parcelFileDescriptor)
    return readCbzCover(openZipFile(input.channel), uri)
}

private fun readCbzCover(zipFile: ZipFile, uri: Uri): Bitmap? {
    return zipFile.use { zip ->
        val entry = selectCoverEntry(zip) ?: return@use null
        if (entry.size !in 1..MAX_COVER_ENTRY_BYTES) {
            Log.d(TAG, "Skipping CBZ entry ${entry.name} with size ${entry.size}: $uri")
            return@use null
        }
        decodeCbzEntry(zip, entry)
    }
}

private fun readCbzCoverFromTempCopy(context: Context, uri: Uri): Bitmap? {
    val knownSize = queryFileSize(context, uri)?.takeIf { it > 0 }
    val limit = fallbackCopyLimit(knownSize, availableCacheBytes(context)) ?: run {
        Log.d(TAG, "Skipping non-seekable CBZ (size=$knownSize): $uri")
        return null
    }

    val tempFile = try {
        File.createTempFile("cbz-cover-", ".tmp", context.cacheDir)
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

        if (!copied) {
            Log.d(TAG, "Non-seekable CBZ exceeds copy limit ($limit bytes): $uri")
            return null
        }

        val channel = FileChannel.open(tempFile.toPath(), StandardOpenOption.READ)
        readCbzCover(openZipFile(channel), uri)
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
    } catch (e: Exception) {
        Log.w(TAG, "Could not query size for $uri", e)
        null
    }
}

private fun availableCacheBytes(context: Context): Long {
    return try {
        StatFs(context.cacheDir.path).availableBytes
    } catch (e: Exception) {
        Log.w(TAG, "Could not read cache free space", e)
        0L
    }
}

private fun decodeCbzEntry(zip: ZipFile, entry: ZipArchiveEntry): Bitmap? {
    val bounds = BitmapFactory.Options().apply { inJustDecodeBounds = true }
    zip.getInputStream(entry).use { stream ->
        BitmapFactory.decodeStream(stream, null, bounds)
    }
    if (bounds.outWidth <= 0 || bounds.outHeight <= 0) return null

    val options = BitmapFactory.Options().apply {
        inSampleSize = coverSampleSize(bounds.outWidth, bounds.outHeight)
    }
    return try {
        zip.getInputStream(entry).use { stream ->
            BitmapFactory.decodeStream(stream, null, options)
        }
    } catch (e: OutOfMemoryError) {
        Log.e(TAG, "Out of memory decoding CBZ entry ${entry.name}", e)
        null
    }
}

private fun getFileExtension(context: Context, uri: Uri): String {
    return resolveFileExtension(
        displayName = queryDisplayName(context, uri) ?: uri.lastPathSegment,
        mimeType = try {
            context.contentResolver.getType(uri)
        } catch (e: Exception) {
            Log.w(TAG, "Could not resolve MIME type for $uri", e)
            null
        }
    )
}

internal fun resolveFileExtension(displayName: String?, mimeType: String?): String =
    detectDocumentFormat(mimeType = mimeType, fileName = displayName)?.format?.extension.orEmpty()

private fun queryDisplayName(context: Context, uri: Uri): String? {
    return try {
        context.contentResolver
            .query(uri, arrayOf(OpenableColumns.DISPLAY_NAME), null, null, null)
            ?.use { cursor ->
                if (!cursor.moveToFirst()) return@use null
                val index = cursor.getColumnIndex(OpenableColumns.DISPLAY_NAME)
                if (index >= 0) cursor.getString(index) else null
            }
    } catch (e: Exception) {
        Log.w(TAG, "Could not query display name for $uri", e)
        null
    }
}
