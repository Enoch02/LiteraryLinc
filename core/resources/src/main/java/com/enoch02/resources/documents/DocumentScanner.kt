package com.enoch02.resources.documents

import android.content.Context
import android.net.Uri
import android.util.Log
import androidx.core.app.NotificationManagerCompat
import androidx.documentfile.provider.DocumentFile
import com.enoch02.database.dao.DocumentDao
import com.enoch02.database.model.DOCUMENT_TYPE_IMAGE_FOLDER
import com.enoch02.database.model.LLDocument
import com.enoch02.resources.archive.convert.CbrConversionFailure
import com.enoch02.resources.archive.convert.CbrConversionFailureStore
import com.enoch02.resources.archive.convert.CbrConversionManager
import com.enoch02.resources.archive.convert.CbrConversionOutcome
import com.enoch02.resources.archive.convert.cleanStaleCbrCacheFiles
import com.enoch02.resources.archive.convert.deleteStaleCbrStagedTempFile
import com.enoch02.resources.createProgressNotification
import com.enoch02.resources.createProgressNotificationChannel
import com.enoch02.settings.ReaderPreferencesRepository
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Semaphore
import kotlinx.coroutines.sync.withPermit
import kotlin.math.roundToInt

private const val TAG = "DocumentScanner"

private data class PendingDocument(
    val documentFile: DocumentFile,
    val sourceFolder: String,
    val scanRootUri: String,
    val format: DocumentFormat,
    val folderImages: List<DocumentFile> = emptyList()
)

private data class PendingCbr(
    val documentFile: DocumentFile,
    val parentFolder: DocumentFile,
    val sourceFolder: String,
    val scanRootUri: String
)

internal data class CbrConversionSummary(
    val convertedCount: Int = 0,
    val failedCount: Int = 0,
    val failures: List<CbrConversionFailure> = emptyList(),
    val timedOut: Boolean = false
)

internal suspend fun scanDocuments(
    context: Context,
    documentDao: DocumentDao,
    readerPreferencesRepository: ReaderPreferencesRepository,
    notificationId: Int,
    convertCbrToCbz: Boolean,
    reportProgress: suspend (Int) -> Unit,
    deadline: ScanDeadline? = null
): CbrConversionSummary {
    createProgressNotificationChannel(context)
    createProgressNotification(
        context = context,
        title = "Loading Documents",
        progress = null,
        id = notificationId
    )

    val notificationManager = NotificationManagerCompat.from(context)
    var summary: CbrConversionSummary

    try {
        val db = documentDao.getDocumentsNonFlow()
        val (hiddenFolderDocuments, visibleDocuments) = db.partition {
            hasHiddenFolderSegment(it.sourceFolder)
        }
        hiddenFolderDocuments.forEach { document ->
            document.contentUri?.let { uri -> documentDao.deleteDocument(uri.toString()) }
            readerPreferencesRepository.clearDocumentOverrides(
                documentId = document.id,
                uri = document.contentUri?.toString(),
            )
        }

        val persistedUriPermissions = context.contentResolver.persistedUriPermissions
        val uris = persistedUriPermissions.map { it.uri }
        summary = addDocumentsToDb(
            context = context,
            directoryUris = uris,
            scanned = visibleDocuments.map { document -> document.contentUri },
            dao = documentDao,
            convertCbrToCbz = convertCbrToCbz,
            onProgress = { progress ->
                reportProgress(progress)
                createProgressNotification(
                    context = context,
                    title = "Loading Documents",
                    progress = progress,
                    id = notificationId
                )
            },
            deadline = deadline
        )
    } finally {
        notificationManager.cancel(notificationId)
    }
    return summary
}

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
    onProgress: suspend (Int) -> Unit = {},
    deadline: ScanDeadline? = null
): CbrConversionSummary {
    currentCoroutineContext().ensureActive()
    val reclaimedBytes = cleanStaleCbrCacheFiles(context.cacheDir)

    if (reclaimedBytes > 0L) {
        Log.i(TAG, "Removed stale CBR cache files: $reclaimedBytes bytes")
    }

    val pendingDocuments = mutableListOf<PendingDocument>()
    val cbrCandidates = mutableListOf<PendingCbr>()
    val existingRootUpdates = mutableListOf<Pair<Uri, String>>()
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
            scanRootUri = directoryUri.toString(),
            convertCbrToCbz = convertCbrToCbz,
            cbrCandidates = cbrCandidates,
            destination = pendingDocuments,
            existingRootUpdates = existingRootUpdates
        )
    }

    existingRootUpdates.forEach { (uri, scanRootUri) ->
        dao.updateScanRootUri(uri.toString(), scanRootUri)
    }

    if (pendingDocuments.isEmpty() && cbrCandidates.isEmpty()) {
        return CbrConversionSummary()
    }

    val conversionManager = CbrConversionManager(context)
    val failureStore = CbrConversionFailureStore(context)
    val activeCbrCandidates = cbrCandidates.filterNot { candidate ->
        failureStore.isKnownFailure(
            uri = candidate.documentFile.uri.toString(),
            sizeBytes = candidate.documentFile.length(),
            lastModifiedMillis = candidate.documentFile.lastModified()
        )
    }
    val skippedCbrCount = cbrCandidates.size - activeCbrCandidates.size
    if (skippedCbrCount > 0) {
        Log.i(TAG, "Skipped $skippedCbrCount previously failed CBR conversion(s)")
    }

    val coroutineContext = currentCoroutineContext()
    val checkActive = { coroutineContext.ensureActive() }
    val semaphore = Semaphore(permits = 10)

    suspend fun insertDocument(document: PendingDocument) {
        addDocumentToDb(
            context = context,
            documentFile = document.documentFile,
            sourceFolder = document.sourceFolder,
            scanRootUri = document.scanRootUri,
            format = document.format,
            folderImages = document.folderImages,
            dao = dao
        )
    }

    val outcome = runIncrementalScan(
        pendingDocuments = pendingDocuments,
        cbrCandidates = activeCbrCandidates,
        onProgress = onProgress,
        insertPendingDocuments = { documents, onInserted ->
            coroutineScope {
                var launched = 0

                for (document in documents) {
                    if (launched > 0 && deadline?.isExpired() == true) {
                        break
                    }
                    launched++

                    launch(Dispatchers.IO) {
                        currentCoroutineContext().ensureActive()
                        semaphore.withPermit {
                            insertDocument(document)
                        }
                        onInserted()
                    }
                }
                launched == documents.size
            }
        },
        convertCbr = { candidate ->
            currentCoroutineContext().ensureActive()
            val sourceUri = candidate.documentFile.uri.toString()
            val sourceSizeBytes = candidate.documentFile.length()
            val sourceLastModified = candidate.documentFile.lastModified()
            when (
                val result = conversionManager.convert(
                    sourceFile = candidate.documentFile,
                    parentFolder = candidate.parentFolder,
                    checkActive = checkActive
                )
            ) {
                is CbrConversionOutcome.Converted -> {
                    failureStore.clear(sourceUri)
                    ScanConversionResult.Converted(
                        PendingDocument(
                            documentFile = result.targetFile,
                            sourceFolder = candidate.sourceFolder,
                            scanRootUri = candidate.scanRootUri,
                            format = DocumentFormat.CBZ
                        )
                    )
                }

                is CbrConversionOutcome.Failed -> {
                    failureStore.recordFailure(
                        uri = sourceUri,
                        sizeBytes = sourceSizeBytes,
                        lastModifiedMillis = sourceLastModified,
                        reasons = result.failures.map { failure -> failure.reason }
                    )
                    ScanConversionResult.Failed(result.failures)
                }
            }
        },
        insertConvertedDocument = { document, onInserted ->
            insertDocument(document)
            onInserted()
        },
        deadline = deadline
    )

    if (cbrCandidates.isNotEmpty()) {
        Log.i(
            TAG,
            "CBR conversion summary: ${outcome.convertedCount} converted, " +
                "${outcome.failedCount} failed"
        )
    }

    return CbrConversionSummary(
        convertedCount = outcome.convertedCount,
        failedCount = outcome.failedCount,
        failures = outcome.failures,
        timedOut = outcome.timedOut
    )
}

private suspend fun collectDocuments(
    documentFile: DocumentFile,
    scanned: List<Uri?>,
    sourceFolder: String,
    scanRootUri: String,
    convertCbrToCbz: Boolean,
    cbrCandidates: MutableList<PendingCbr>,
    destination: MutableList<PendingDocument>,
    existingRootUpdates: MutableList<Pair<Uri, String>>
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

    if (directImages.isNotEmpty() && !hasDirectSupportedDocument) {
        if (scanned.contains(documentFile.uri) && documentFile.exists()) {
            existingRootUpdates += documentFile.uri to scanRootUri
        } else {
            destination += PendingDocument(
                documentFile = documentFile,
                sourceFolder = sourceFolder,
                scanRootUri = scanRootUri,
                format = DocumentFormat.IMAGE_FOLDER,
                folderImages = directImages
            )
        }
    }

    for (file in files) {
        if (file.isFile) {
            if (deleteStaleCbrStagedTempFile(file)) {
                continue
            }

            if (convertCbrToCbz && isCbrConversionCandidate(file.type, file.name)) {
                cbrCandidates += PendingCbr(
                    documentFile = file,
                    parentFolder = documentFile,
                    sourceFolder = sourceFolder,
                    scanRootUri = scanRootUri
                )
                continue
            }
            if (scanned.contains(file.uri) && file.exists()) {
                existingRootUpdates += file.uri to scanRootUri
                continue
            }
            val detectedFormat = detectDocumentFormat(file.type, file.name)
            if (detectedFormat != null) {
                destination += PendingDocument(
                    documentFile = file,
                    sourceFolder = sourceFolder,
                    scanRootUri = scanRootUri,
                    format = detectedFormat.format
                )
            }
        } else if (file.isDirectory) {
            collectDocuments(
                documentFile = file,
                scanned = scanned,
                sourceFolder = childFolderPath(sourceFolder, file.name),
                scanRootUri = scanRootUri,
                convertCbrToCbz = convertCbrToCbz,
                cbrCandidates = cbrCandidates,
                destination = destination,
                existingRootUpdates = existingRootUpdates
            )
        }
    }
}

private suspend fun addDocumentToDb(
    context: Context,
    documentFile: DocumentFile,
    sourceFolder: String,
    scanRootUri: String,
    format: DocumentFormat,
    folderImages: List<DocumentFile>,
    dao: DocumentDao
) {
    if (format == DocumentFormat.IMAGE_FOLDER) {
        addImageFolderToDb(
            documentFile = documentFile,
            sourceFolder = sourceFolder,
            scanRootUri = scanRootUri,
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

    dao.insertDocument(
        LLDocument(
            id = documentId,
            contentUri = fileUri,
            name = documentName,
            author = metadata?.author ?: "",
            sourceFolder = sourceFolder,
            scanRootUri = scanRootUri,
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
    scanRootUri: String,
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
            scanRootUri = scanRootUri,
            pages = folderImages.size,
            currentPage = 0,
            sizeInMb = (sizeInMb * 100).roundToInt() / 100.0,
            lastRead = null,
            type = DOCUMENT_TYPE_IMAGE_FOLDER,
            autoTrackable = true
        )
    )
}
