package com.enoch02.resources.documents

import android.content.Context
import com.enoch02.database.dao.DocumentDao
import com.enoch02.database.model.LLDocument
import com.enoch02.database.model.SeriesSource
import com.enoch02.database.model.SharedMetadataField
import com.enoch02.database.model.hasManualField
import com.enoch02.database.model.isImageFolderDocument
import com.enoch02.database.sync.BookDocumentDataManager
import com.enoch02.series.ResolvedSeries
import com.enoch02.series.SeriesResolver
import com.enoch02.series.toSeriesResolutionInput
import dagger.hilt.android.qualifiers.ApplicationContext
import javax.inject.Inject
import javax.inject.Singleton
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

@Singleton
class SeriesResolutionService @Inject constructor(
    @ApplicationContext private val context: Context,
    private val documentDao: DocumentDao,
    private val bookDocumentDataManager: BookDocumentDataManager
) {
    /**
     * Recomputes persisted series values for all documents and syncs linked books.
     *
     * [reconcileLinks] should be enabled on maintenance runs to backfill existing links.
     */
    suspend fun resolveAndPersist(reconcileLinks: Boolean = false) {
        withContext(Dispatchers.IO) {
            if (reconcileLinks) {
                bookDocumentDataManager.reconcileExistingLinks()
            }

            val documents = documentDao.getDocumentsNonFlow()
            if (documents.isEmpty()) return@withContext

            val metadataByDocument = documents.associate { document ->
                document.id to if (document.isSeriesManual()) {
                    null
                } else {
                    extractSeriesMetadata(document)
                }
            }

            resolveDocumentSeries(documents, metadataByDocument).forEach { (document, resolved) ->
                bookDocumentDataManager.saveDocumentAfterAutomaticUpdate(
                    document.copy(
                        seriesName = resolved.name,
                        seriesVolume = resolved.volume,
                        seriesSource = resolved.source.strName
                    )
                )
            }
        }
    }

    private fun extractSeriesMetadata(document: LLDocument): DocumentSeriesMetadata? {
        if (document.isImageFolderDocument()) return null
        val uri = document.contentUri ?: return null
        return try {
            readSeriesMetadata(context, uri, document.type)
        } catch (_: Exception) {
            null
        }
    }
}

internal fun resolveDocumentSeries(
    documents: List<LLDocument>,
    metadataByDocumentId: Map<String, DocumentSeriesMetadata?>
): List<Pair<LLDocument, ResolvedSeries>> {
    val inputs = documents.map { document ->
        val metadata = metadataByDocumentId[document.id]
        document.toSeriesResolutionInput(
            metadataSeriesName = metadata?.seriesName.orEmpty(),
            metadataSeriesVolume = metadata?.seriesVolume
        )
    }
    val resolvedById = SeriesResolver.resolve(inputs)

    return documents.mapNotNull { document ->
        if (document.isSeriesManual()) return@mapNotNull null
        val resolved = resolvedById[document.id] ?: return@mapNotNull null
        val changed = document.seriesName != resolved.name ||
                document.seriesVolume != resolved.volume ||
                document.seriesSource != resolved.source.strName
        if (changed) document to resolved else null
    }
}

private fun LLDocument.isSeriesManual(): Boolean =
    manualFields.hasManualField(SharedMetadataField.SERIES_NAME) ||
            manualFields.hasManualField(SharedMetadataField.SERIES_VOLUME) ||
            SeriesSource.fromName(seriesSource) == SeriesSource.MANUAL
