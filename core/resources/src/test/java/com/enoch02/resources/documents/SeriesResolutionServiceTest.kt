package com.enoch02.resources.documents

import com.enoch02.database.model.LLDocument
import com.enoch02.database.model.SeriesSource
import com.enoch02.database.model.SharedMetadataField
import java.util.Date
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class SeriesResolutionServiceTest {

    @Test
    fun resolvesFolderSeriesAndVolumeForDocuments() {
        val document = document(
            id = "1",
            sourceFolder = "Root/Series/Volume 1",
            type = "PDF"
        )

        val updates = resolveDocumentSeries(listOf(document), emptyMap())

        assertEquals(1, updates.size)
        val (_, resolved) = updates.single()
        assertEquals("Series", resolved.name)
        assertEquals(1, resolved.volume)
        assertEquals(SeriesSource.FOLDER, resolved.source)
    }

    @Test
    fun metadataHintTakesPrecedenceOverFolder() {
        val document = document(
            id = "1",
            sourceFolder = "Root/Folder Series",
            type = "EPUB"
        )

        val updates = resolveDocumentSeries(
            listOf(document),
            mapOf("1" to DocumentSeriesMetadata("Metadata Series", 4))
        )

        val (_, resolved) = updates.single()
        assertEquals("Metadata Series", resolved.name)
        assertEquals(4, resolved.volume)
        assertEquals(SeriesSource.METADATA, resolved.source)
    }

    @Test
    fun manualSeriesDocumentIsNotUpdated() {
        val document = document(
            id = "1",
            sourceFolder = "Root/Folder Series",
            type = "CBZ",
            seriesName = "Manual Series",
            manualFields = SharedMetadataField.SERIES_NAME.bit
        ).copy(seriesSource = SeriesSource.MANUAL.strName)

        val updates = resolveDocumentSeries(
            listOf(document),
            mapOf("1" to DocumentSeriesMetadata("Metadata Series", 1))
        )

        assertTrue(updates.isEmpty())
    }

    @Test
    fun unchangedResolutionProducesNoUpdate() {
        val document = document(
            id = "1",
            sourceFolder = "Root/Folder Series",
            type = "PDF",
            seriesName = "Folder Series"
        ).copy(seriesSource = SeriesSource.FOLDER.strName)

        val updates = resolveDocumentSeries(listOf(document), emptyMap())

        assertTrue(updates.isEmpty())
    }

    private fun document(
        id: String,
        sourceFolder: String,
        type: String,
        seriesName: String = "",
        manualFields: Int = 0
    ) = LLDocument(
        id = id,
        contentUri = null,
        name = id,
        seriesName = seriesName,
        sourceFolder = sourceFolder,
        scanRootUri = "content://tree/root",
        manualFields = manualFields,
        lastRead = Date(),
        type = type
    )
}
