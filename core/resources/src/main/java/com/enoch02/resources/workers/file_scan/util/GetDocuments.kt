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
import com.enoch02.database.model.DOCUMENT_TYPE_IMAGE_FOLDER
import com.enoch02.database.model.LLDocument
import com.enoch02.resources.archive.readComicSeriesMetadata
import com.enoch02.resources.documents.isFolderImageName
import com.enoch02.resources.mupdf.ContentInputStream
import com.enoch02.resources.mupdf.MuPDFCore
import com.enoch02.resources.workers.file_scan.util.convert.CbrConversionFailure
import com.enoch02.resources.workers.file_scan.util.convert.CbrConversionManager
import com.enoch02.resources.workers.file_scan.util.convert.CbrConversionOutcome
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.Semaphore
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.sync.withPermit
import java.io.InputStream
import java.security.MessageDigest
import java.util.Locale
import kotlin.math.max
import kotlin.math.roundToInt

private const val TAG = "GetDocuments"

internal enum class DocumentFormat(
    val extension: String,
    val mimeTypes: Set<String>,
    val autoTrackable: Boolean = true
) {
    PDF("pdf", setOf("application/pdf")),
    EPUB("epub", setOf("application/epub+zip")),
    CBZ("cbz", setOf("application/x-cbz", "application/vnd.comicbook+zip")),
    IMAGE_FOLDER("", emptySet())
}

internal enum class DetectionSource {
    MIME_TYPE,
    FILE_EXTENSION
}

internal data class DetectedDocumentFormat(
    val format: DocumentFormat,
    val source: DetectionSource
)

private val genericMimeTypes = setOf(
    "application/octet-stream",
    "application/zip",
    "application/x-zip-compressed"
)

private val cbrMimeTypes = setOf(
    "application/x-cbr",
    "application/vnd.comicbook-rar"
)

private val rarMimeTypes = setOf(
    "application/x-rar-compressed",
    "application/vnd.rar",
    "application/x-rar"
)

private val formatByMimeType: Map<String, DocumentFormat> =
    DocumentFormat.entries.flatMap { format ->
        format.mimeTypes.map { mimeType -> mimeType to format }
    }.toMap()

private val formatByExtension: Map<String, DocumentFormat> =
    DocumentFormat.entries
        .filter { it.extension.isNotEmpty() }
        .associateBy { it.extension }

internal fun documentNameWithoutExtension(fileName: String?): String {
    val name = fileName?.trim().orEmpty()
    if (name.isEmpty() || name == ".") return "Unknown"

    val nameWithoutExtension = name.substringBeforeLast('.', missingDelimiterValue = name)
    return nameWithoutExtension.trim().ifEmpty { "Unknown" }
}

private fun normalizedMimeType(mimeType: String?): String? =
    mimeType
        ?.substringBefore(';')
        ?.trim()
        ?.lowercase(Locale.ROOT)
        ?.takeIf { it.isNotEmpty() }

private fun normalizedExtension(fileName: String?): String {
    val name = fileName?.trim().orEmpty()
    if (name.isEmpty()) return ""
    return name.substringAfterLast('.', missingDelimiterValue = "")
        .trim()
        .lowercase(Locale.ROOT)
}

internal fun detectDocumentFormat(mimeType: String?, fileName: String?): DetectedDocumentFormat? {
    val normalizedMime = normalizedMimeType(mimeType)
    if (normalizedMime != null) {
        val mimeFormat = formatByMimeType[normalizedMime]
        if (mimeFormat != null) {
            return DetectedDocumentFormat(format = mimeFormat, source = DetectionSource.MIME_TYPE)
        }
        if (normalizedMime !in genericMimeTypes) return null
    }

    val extension = normalizedExtension(fileName)
    val format = formatByExtension[extension] ?: return null
    return DetectedDocumentFormat(format = format, source = DetectionSource.FILE_EXTENSION)
}

internal fun isSupportedDocument(mimeType: String?, fileName: String?): Boolean =
    detectDocumentFormat(mimeType, fileName) != null

internal fun isCbrConversionCandidate(mimeType: String?, fileName: String?): Boolean {
    val normalizedMime = normalizedMimeType(mimeType)
    if (normalizedMime in cbrMimeTypes) return true
    if (normalizedExtension(fileName) != "cbr") return false
    return normalizedMime == null || normalizedMime in genericMimeTypes || normalizedMime in rarMimeTypes
}

internal fun isHiddenName(name: String?): Boolean = name?.startsWith(".") == true

internal fun hasHiddenFolderSegment(sourceFolder: String): Boolean =
    sourceFolder.split('/').any { isHiddenName(it.trim()) }

internal fun childFolderPath(parentPath: String, childName: String?): String {
    val parent = parentPath.trim().trim('/')
    val child = childName?.trim()?.trim('/').orEmpty()

    return when {
        parent.isEmpty() -> child
        child.isEmpty() -> parent
        else -> "$parent/$child"
    }
}

internal fun isCbzDocument(mimeType: String?, fileName: String?): Boolean =
    detectDocumentFormat(mimeType, fileName)?.format == DocumentFormat.CBZ

internal fun isAutoTrackable(mimeType: String?, fileName: String?): Boolean =
    detectDocumentFormat(mimeType, fileName)?.format?.autoTrackable == true

private data class PendingDocument(
    val documentFile: DocumentFile,
    val sourceFolder: String,
    val format: DocumentFormat,
    val folderImages: List<DocumentFile> = emptyList()
)

private data class PendingCbr(
    val documentFile: DocumentFile,
    val parentFolder: DocumentFile,
    val sourceFolder: String
)

internal data class CbrConversionSummary(
    val convertedCount: Int = 0,
    val failedCount: Int = 0,
    val failures: List<CbrConversionFailure> = emptyList()
)

/**
 * Get files from the specified directories and add them to the database.
 *
 * @param context The context for accessing the content resolver.
 * @param directoryUris The Uris of the directories to scan.
 * @param convertCbrToCbz Whether discovered CBR files should be converted to CBZ.
 * @param onProgress Called with completion percentages from 0 to 100.
 */
internal suspend fun addDocumentsToDb(
    context: Context,
    directoryUris: List<Uri>,
    scanned: List<Uri?>,
    dao: DocumentDao,
    convertCbrToCbz: Boolean = false,
    onProgress: suspend (Int) -> Unit = {}
): CbrConversionSummary {
    currentCoroutineContext().ensureActive()

    val pendingDocuments = mutableListOf<PendingDocument>()
    val cbrCandidates = mutableListOf<PendingCbr>()
    directoryUris.forEach { directoryUri ->
        val documentFile = DocumentFile.fromTreeUri(context, directoryUri)
        if (documentFile == null || !documentFile.isDirectory) {
            Log.e("DocumentFile", "Invalid directory URI or not a directory.")
            return@forEach
        }

        collectDocuments(
            documentFile = documentFile,
            scanned = scanned,
            sourceFolder = childFolderPath("", documentFile.name),
            convertCbrToCbz = convertCbrToCbz,
            cbrCandidates = cbrCandidates,
            destination = pendingDocuments
        )
    }

    if (pendingDocuments.isEmpty() && cbrCandidates.isEmpty()) {
        return CbrConversionSummary()
    }

    val totalUnits = pendingDocuments.size + cbrCandidates.size * 2
    var completedUnits = 0
    var lastReportedProgress = 0

    suspend fun reportConversionProgress() {
        val progress = ((completedUnits.toDouble() / totalUnits) * 100).toInt()
        if (progress > lastReportedProgress) {
            lastReportedProgress = progress
            onProgress(progress)
        }
    }

    onProgress(0)

    val conversionManager = CbrConversionManager(context)
    val failures = mutableListOf<CbrConversionFailure>()
    var convertedCount = 0
    var failedCount = 0
    val coroutineContext = currentCoroutineContext()
    val checkActive = { coroutineContext.ensureActive() }

    for ((documentFile, parentFolder, sourceFolder) in cbrCandidates) {
        currentCoroutineContext().ensureActive()
        when (
            val outcome = conversionManager.convert(
                sourceFile = documentFile,
                parentFolder = parentFolder,
                checkActive = checkActive
            )
        ) {
            is CbrConversionOutcome.Converted -> {
                convertedCount++
                completedUnits++
                pendingDocuments += PendingDocument(
                    documentFile = outcome.targetFile,
                    sourceFolder = sourceFolder,
                    format = DocumentFormat.CBZ
                )
                reportConversionProgress()
            }

            is CbrConversionOutcome.Failed -> {
                failedCount++
                failures += outcome.failures
                completedUnits += 2
                reportConversionProgress()
            }
        }
    }

    if (cbrCandidates.isNotEmpty()) {
        Log.i(
            TAG,
            "CBR conversion summary: $convertedCount converted, $failedCount failed"
        )
    }

    if (pendingDocuments.isEmpty()) {
        return CbrConversionSummary(
            convertedCount = convertedCount,
            failedCount = failedCount,
            failures = failures
        )
    }

    val semaphore = Semaphore(permits = 10)
    val progressMutex = Mutex()

    coroutineScope {
        for ((documentFile, sourceFolder, format, folderImages) in pendingDocuments) {
            launch(Dispatchers.IO) {
                currentCoroutineContext().ensureActive()
                semaphore.withPermit {
                    addDocumentToDb(
                        context = context,
                        documentFile = documentFile,
                        sourceFolder = sourceFolder,
                        format = format,
                        folderImages = folderImages,
                        dao = dao
                    )
                }

                progressMutex.withLock {
                    completedUnits++
                    val progress = ((completedUnits.toDouble() / totalUnits) * 100).toInt()
                    if (progress > lastReportedProgress) {
                        lastReportedProgress = progress
                        onProgress(progress)
                    }
                }
            }
        }
    }

    return CbrConversionSummary(
        convertedCount = convertedCount,
        failedCount = failedCount,
        failures = failures
    )
}

private suspend fun collectDocuments(
    documentFile: DocumentFile,
    scanned: List<Uri?>,
    sourceFolder: String,
    convertCbrToCbz: Boolean,
    cbrCandidates: MutableList<PendingCbr>,
    destination: MutableList<PendingDocument>
) {
    currentCoroutineContext().ensureActive()
    if (isHiddenName(documentFile.name)) {
        return
    }

    val files = documentFile.listFiles().filterNot { isHiddenName(it.name) }
    val directFiles = files.filter { it.isFile }
    val directImages = directFiles.filter { isFolderImageName(it.name) }
    val hasDirectSupportedDocument = directFiles.any {
        detectDocumentFormat(it.type, it.name) != null
    }

    if (
        directImages.isNotEmpty() &&
        !hasDirectSupportedDocument &&
        !(scanned.contains(documentFile.uri) && documentFile.exists())
    ) {
        destination += PendingDocument(
            documentFile = documentFile,
            sourceFolder = sourceFolder,
            format = DocumentFormat.IMAGE_FOLDER,
            folderImages = directImages
        )
    }

    for (file in files) {
        if (file.isFile) {
            if (convertCbrToCbz && isCbrConversionCandidate(file.type, file.name)) {
                cbrCandidates += PendingCbr(
                    documentFile = file,
                    parentFolder = documentFile,
                    sourceFolder = sourceFolder
                )
                continue
            }
            if (scanned.contains(file.uri) && file.exists()) continue
            val detectedFormat = detectDocumentFormat(file.type, file.name)
            if (detectedFormat != null) {
                destination += PendingDocument(
                    documentFile = file,
                    sourceFolder = sourceFolder,
                    format = detectedFormat.format
                )
            }
        } else if (file.isDirectory) {
            collectDocuments(
                documentFile = file,
                scanned = scanned,
                sourceFolder = childFolderPath(sourceFolder, file.name),
                convertCbrToCbz = convertCbrToCbz,
                cbrCandidates = cbrCandidates,
                destination = destination
            )
        }
    }
}

private suspend fun addDocumentToDb(
    context: Context,
    documentFile: DocumentFile,
    sourceFolder: String,
    format: DocumentFormat,
    folderImages: List<DocumentFile>,
    dao: DocumentDao
) {
    if (format == DocumentFormat.IMAGE_FOLDER) {
        addImageFolderToDb(
            documentFile = documentFile,
            sourceFolder = sourceFolder,
            folderImages = folderImages,
            dao = dao
        )
        return
    }

    val fileUri = documentFile.uri
    val fileName = documentFile.name
    val nameWithoutExtension = documentNameWithoutExtension(fileName)
    val metadata = getDocumentMetadata(context, fileUri, format)
    val documentName = metadata?.title?.takeIf { it.isNotBlank() } ?: nameWithoutExtension

    val documentId = documentFile.getDocumentFileMd5(context.contentResolver)
    if (documentId == null) {
        Log.e(TAG, "Skipping unreadable document: $fileName")
        return
    }

    val comicSeries = if (format == DocumentFormat.CBZ) {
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
            type = format.name,
            autoTrackable = format.autoTrackable
        )
    )
}

private suspend fun addImageFolderToDb(
    documentFile: DocumentFile,
    sourceFolder: String,
    folderImages: List<DocumentFile>,
    dao: DocumentDao
) {
    val documentId = getDirectoryDocumentMd5(documentFile.uri)
    if (documentId == null) {
        Log.e(TAG, "Skipping unreadable image folder: ${documentFile.name}")
        return
    }

    val folderName = documentFile.name?.trim().orEmpty().ifEmpty { "Unknown" }
    val sizeInMb = folderImages
        .sumOf { it.length().coerceAtLeast(0L) }
        .toDouble() / (1024 * 1024)

    dao.insertDocument(
        LLDocument(
            id = documentId,
            contentUri = documentFile.uri,
            name = folderName,
            sourceFolder = sourceFolder,
            pages = folderImages.size,
            currentPage = 0,
            sizeInMb = (sizeInMb * 100).roundToInt() / 100.0,
            lastRead = null,
            type = DOCUMENT_TYPE_IMAGE_FOLDER,
            autoTrackable = true
        )
    )
}

private fun getDirectoryDocumentMd5(uri: Uri): String? {
    return try {
        val md = MessageDigest.getInstance("MD5")
        md.update(uri.toString().toByteArray(Charsets.UTF_8))
        md.digest().joinToString("") { "%02x".format(it) }
    } catch (e: Exception) {
        Log.e(TAG, "Could not generate MD5 for directory $uri: ${e.message}")
        null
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
 * @param format The detected document format.
 * @return [DocumentMetadata] if data is available or null
 */
private fun getDocumentMetadata(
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

