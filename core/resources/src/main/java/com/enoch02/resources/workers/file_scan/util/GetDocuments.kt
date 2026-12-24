package com.enoch02.resources.workers.file_scan.util

import android.content.ContentResolver
import android.content.Context
import android.database.Cursor
import android.net.Uri
import android.provider.OpenableColumns
import android.util.Log
import androidx.documentfile.provider.DocumentFile
import com.artifex.mupdf.fitz.SeekableInputStream
import com.enoch02.database.dao.DocumentDao
import com.enoch02.database.model.LLDocument
import com.enoch02.resources.mupdf.ContentInputStream
import com.enoch02.resources.mupdf.MuPDFCore
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Semaphore
import kotlinx.coroutines.sync.withPermit
import java.io.InputStream
import java.security.MessageDigest
import kotlin.math.max
import kotlin.math.roundToInt

private const val TAG = "GetDocuments"

private val allowedTypes = setOf(
    "application/pdf",
    "application/epub+zip",
    "application/x-cbz",
    "application/vnd.comicbook+zip"
)

private val allowedExtensions = setOf("pdf", "epub", "cbz")

internal fun documentNameWithoutExtension(fileName: String?): String {
    val name = fileName?.trim().orEmpty()
    if (name.isEmpty() || name == ".") return "Unknown"

    val nameWithoutExtension = name.substringBeforeLast('.', missingDelimiterValue = name)
    return nameWithoutExtension.trim().ifEmpty { "Unknown" }
}

private fun normalizedExtension(fileName: String?): String =
    fileName
        ?.substringAfterLast('.', missingDelimiterValue = "")
        ?.lowercase()
        ?: ""

internal fun isSupportedDocument(mimeType: String?, fileName: String?): Boolean {
    val extension = normalizedExtension(fileName)
    return mimeType in allowedTypes || extension in allowedExtensions
}

private fun DocumentFile.isSupportedDocument(): Boolean =
    isSupportedDocument(type, name)

internal fun childFolderPath(parentPath: String, childName: String?): String {
    val parent = parentPath.trim().trim('/')
    val child = childName?.trim()?.trim('/').orEmpty()

    return when {
        parent.isEmpty() -> child
        child.isEmpty() -> parent
        else -> "$parent/$child"
    }
}

private val cbzMimeTypes = setOf("application/x-cbz", "application/vnd.comicbook+zip")

internal fun isCbzDocument(mimeType: String?, fileName: String?): Boolean {
    return mimeType in cbzMimeTypes || normalizedExtension(fileName) == "cbz"
}

internal fun isAutoTrackable(mimeType: String?, fileName: String?): Boolean {
    return isSupportedDocument(mimeType, fileName)
}

/**
 * Get files from specified app directory
 *
 * @param context The context for accessing the content resolver.
 * @param directoryUri The Uri of the directory to scan.
 * @return a list of [LLDocument]
 */
suspend fun addDocumentsToDb(
    context: Context,
    directoryUri: Uri,
    scanned: List<Uri?>,
    dao: DocumentDao
) {
    currentCoroutineContext().ensureActive()

    val documentFile = DocumentFile.fromTreeUri(context, directoryUri)
    if (documentFile == null || !documentFile.isDirectory) {
        Log.e("DocumentFile", "Invalid directory URI or not a directory.")
        return
    }

    val files = documentFile
        .listFiles()
        .filterNot { df -> scanned.contains(df.uri) && df.exists() }

    if (files.isEmpty()) {
        return
    }
    val semaphore = Semaphore(permits = 10)

    addDocumentsToDb(
        context = context,
        documentFile = documentFile,
        scanned = scanned,
        dao = dao,
        semaphore = semaphore,
        sourceFolder = childFolderPath("", documentFile.name)
    )
}

private suspend fun addDocumentsToDb(
    context: Context,
    documentFile: DocumentFile,
    scanned: List<Uri?>,
    dao: DocumentDao,
    semaphore: Semaphore,
    sourceFolder: String
) {
    currentCoroutineContext().ensureActive()

    if (!documentFile.isDirectory) return

    val files = documentFile
        .listFiles()
        .filterNot { df -> scanned.contains(df.uri) && df.exists() }

    coroutineScope {
        for (file in files) {
            currentCoroutineContext().ensureActive()
            if (file.isFile && file.isSupportedDocument()) {
                launch(Dispatchers.IO) {
                    semaphore.withPermit {
                        val fileUri = file.uri
                        val fileName = file.name
                        val nameWithoutExtension = documentNameWithoutExtension(fileName)
                        val metadata = getDocumentMetadata(context, fileUri)
                        val documentName = metadata?.title?.takeIf { it.isNotBlank() } ?: nameWithoutExtension

                        val documentId = file.getDocumentFileMd5(context.contentResolver)
                        if (documentId == null) {
                            Log.e(TAG, "Skipping unreadable document: $fileName")
                            return@withPermit
                        }

                        val comicSeries = if (isCbzDocument(file.type, file.name)) {
                            readComicSeriesMetadata(context, fileUri)
                        } else {
                            null
                        }

                        dao.insertDocument(
                            LLDocument(
                                id = documentId,
                                contentUri = fileUri,
                                name = documentName,
                                author = metadata?.author ?: "",
                                seriesName = comicSeries?.seriesName.orEmpty(),
                                seriesVolume = comicSeries?.seriesVolume,
                                sourceFolder = sourceFolder,
                                pages = metadata?.pages ?: 0,
                                currentPage = 0,
                                sizeInMb = metadata?.sizeInMb ?: 0.0,
                                lastRead = null,
                                type = fileName
                                    ?.substringAfterLast('.', missingDelimiterValue = "")
                                    ?.uppercase()
                                    .orEmpty(),
                                autoTrackable = isAutoTrackable(file.type, file.name)
                            )
                        )
                    }
                }
            } else if (file.isDirectory) {
                addDocumentsToDb(
                    context = context,
                    documentFile = file,
                    scanned = scanned,
                    dao = dao,
                    semaphore = semaphore,
                    sourceFolder = childFolderPath(sourceFolder, file.name)
                )
            }
        }
    }
}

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
 * @return [DocumentMetadata] if data is available or null
 */
private fun getDocumentMetadata(context: Context, uri: Uri): DocumentMetadata? {
    var cursor: Cursor? = null
    val mimeType = context.contentResolver.getType(uri).toString()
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

/**
 * Generate document file MD5
 *
 * @param contentResolver The content resolver.
 * @return A [String] of the MD5 or null if no MD5 can be obtained.
 */
fun DocumentFile.getDocumentFileMd5(contentResolver: ContentResolver): String? {
    return try {
        val md = MessageDigest.getInstance("MD5")
        val inputStream: InputStream = contentResolver.openInputStream(this.uri) ?: return null

        inputStream.use { stream ->
            val buffer = ByteArray(1024)
            var bytesRead: Int

            while (stream.read(buffer).also { bytesRead = it } != -1) {
                md.update(buffer, 0, bytesRead)
            }
        }

        md.digest().joinToString("") { "%02x".format(it) }
    } catch (e: Exception) {
        Log.e(TAG, "Could not generate MD5 for ${this.name}: ${e.message}")
        null
    }
}

