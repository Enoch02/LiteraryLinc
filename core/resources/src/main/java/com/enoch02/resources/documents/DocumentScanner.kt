package com.enoch02.resources.documents

import android.content.Context
import androidx.core.app.NotificationManagerCompat
import com.enoch02.database.dao.DocumentDao
import com.enoch02.resources.createProgressNotification
import com.enoch02.resources.createProgressNotificationChannel

internal suspend fun scanDocuments(
    context: Context,
    documentDao: DocumentDao,
    notificationId: Int,
    convertCbrToCbz: Boolean,
    reportProgress: suspend (Int) -> Unit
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
            }
        )
    } finally {
        notificationManager.cancel(notificationId)
    }
    return summary
}
