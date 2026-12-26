package com.enoch02.series

import com.enoch02.database.model.DOCUMENT_TYPE_IMAGE_FOLDER
import com.enoch02.database.model.SeriesSource
import com.enoch02.database.model.SharedMetadataField
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class SeriesResolverTest {

    @Test
    fun metadataTakesPrecedenceOverFolder() {
        val resolved = SeriesResolver.resolve(
            listOf(
                input(
                    id = "1",
                    sourceFolder = "Root/Folder Series/Volume 2",
                    metadataSeriesName = "Metadata Series",
                    metadataSeriesVolume = 4
                )
            )
        ).getValue("1")

        assertEquals("Metadata Series", resolved.name)
        assertEquals(4, resolved.volume)
        assertEquals(SeriesSource.METADATA, resolved.source)
    }

    @Test
    fun resolvesSeriesAndVolumeFromNestedFolder() {
        val resolved = SeriesResolver.resolve(
            listOf(
                input(
                    id = "1",
                    documentType = "PDF",
                    sourceFolder = "Root/Series/Volume 1"
                )
            )
        ).getValue("1")

        assertEquals("Series", resolved.name)
        assertEquals(1, resolved.volume)
        assertEquals(SeriesSource.FOLDER, resolved.source)
    }

    @Test
    fun resolvesSeriesFromParentFolderForImageFolder() {
        val resolved = SeriesResolver.resolve(
            listOf(
                input(
                    id = "1",
                    documentType = DOCUMENT_TYPE_IMAGE_FOLDER,
                    sourceFolder = "Root/Absolute Wonder Woman/Absolute Wonder Woman 001 (2024) (Digital) (Pyrate-DCP)"
                )
            )
        ).getValue("1")

        assertEquals("Absolute Wonder Woman", resolved.name)
        assertEquals(1, resolved.volume)
        assertEquals(SeriesSource.FOLDER, resolved.source)
    }

    @Test
    fun imageFolderDirectlyInRootHasNoSeries() {
        val resolved = SeriesResolver.resolve(
            listOf(
                input(
                    id = "1",
                    documentType = DOCUMENT_TYPE_IMAGE_FOLDER,
                    sourceFolder = "Root/Absolute Wonder Woman 001"
                )
            )
        ).getValue("1")

        assertEquals("", resolved.name)
        assertEquals(SeriesSource.NONE, resolved.source)
    }

    @Test
    fun fileDirectlyInRootHasNoFolderSeries() {
        val resolved = SeriesResolver.resolve(
            listOf(
                input(
                    id = "1",
                    sourceFolder = "Root"
                )
            )
        ).getValue("1")

        assertEquals("", resolved.name)
        assertEquals(SeriesSource.NONE, resolved.source)
    }

    @Test
    fun allVolumeFoldersWithoutSeriesFolderReturnsNoResolution() {
        val resolved = SeriesResolver.resolve(
            listOf(
                input(
                    id = "1",
                    sourceFolder = "Root/Volume 1"
                )
            )
        ).getValue("1")

        assertEquals("", resolved.name)
        assertEquals(SeriesSource.NONE, resolved.source)
    }

    @Test
    fun filenameFallbackAppliesInsideVolumeOnlySubfolder() {
        val results = SeriesResolver.resolve(
            listOf(
                input(
                    id = "1",
                    name = "Wonder Woman Vol 1.cbz",
                    sourceFolder = "Root/Volume 1"
                ),
                input(
                    id = "2",
                    name = "Wonder Woman Vol 2.cbz",
                    sourceFolder = "Root/Volume 1"
                )
            )
        )

        assertEquals("Wonder Woman", results.getValue("1").name)
        assertEquals(1, results.getValue("1").volume)
        assertEquals(SeriesSource.FILENAME, results.getValue("1").source)
        assertEquals(2, results.getValue("2").volume)
    }

    @Test
    fun filenameFallbackDoesNotApplyDirectlyInRoot() {
        val results = SeriesResolver.resolve(
            listOf(
                input(
                    id = "1",
                    name = "Wonder Woman Vol 1.cbz",
                    sourceFolder = "Root"
                ),
                input(
                    id = "2",
                    name = "Wonder Woman Vol 2.cbz",
                    sourceFolder = "Root"
                )
            )
        )

        assertEquals("", results.getValue("1").name)
        assertEquals(SeriesSource.NONE, results.getValue("1").source)
        assertEquals("", results.getValue("2").name)
    }

    @Test
    fun inheritsAgreeingMetadataSeriesInSameDirectory() {
        val results = SeriesResolver.resolve(
            listOf(
                input(
                    id = "1",
                    sourceFolder = "Root/Folder Series",
                    metadataSeriesName = "Metadata Series",
                    metadataSeriesVolume = 1
                ),
                input(
                    id = "2",
                    sourceFolder = "Root/Folder Series"
                )
            )
        )

        assertEquals("Metadata Series", results.getValue("1").name)
        assertEquals("Metadata Series", results.getValue("2").name)
        assertEquals(SeriesSource.METADATA, results.getValue("2").source)
    }

    @Test
    fun doesNotInheritMetadataWhenSiblingMetadataDisagrees() {
        val results = SeriesResolver.resolve(
            listOf(
                input(
                    id = "1",
                    sourceFolder = "Root/Folder Series",
                    metadataSeriesName = "Series A"
                ),
                input(
                    id = "2",
                    sourceFolder = "Root/Folder Series",
                    metadataSeriesName = "Series B"
                ),
                input(
                    id = "3",
                    sourceFolder = "Root/Folder Series"
                )
            )
        )

        assertEquals("Series A", results.getValue("1").name)
        assertEquals("Series B", results.getValue("2").name)
        assertEquals("Folder Series", results.getValue("3").name)
        assertEquals(SeriesSource.FOLDER, results.getValue("3").source)
    }

    @Test
    fun manualSeriesOverrideIsPreserved() {
        val resolved = SeriesResolver.resolve(
            listOf(
                input(
                    id = "1",
                    sourceFolder = "Root/Folder Series",
                    metadataSeriesName = "Metadata Series",
                    currentSeriesName = "Manual Series",
                    currentSeriesVolume = 7,
                    currentSeriesSource = SeriesSource.MANUAL.strName,
                    manualFields = SharedMetadataField.SERIES_NAME.bit
                )
            )
        ).getValue("1")

        assertEquals("Manual Series", resolved.name)
        assertEquals(7, resolved.volume)
        assertEquals(SeriesSource.MANUAL, resolved.source)
    }

    @Test
    fun existingMetadataSourceIsKeptWhenExplicitMetadataIsBlank() {
        val resolved = SeriesResolver.resolve(
            listOf(
                input(
                    id = "1",
                    sourceFolder = "Root/Folder Series",
                    currentSeriesName = "Existing Metadata",
                    currentSeriesSource = SeriesSource.METADATA.strName
                )
            )
        ).getValue("1")

        assertEquals("Existing Metadata", resolved.name)
        assertEquals(SeriesSource.METADATA, resolved.source)
    }

    @Test
    fun parsesVolumeFolderAndNameFormats() {
        assertEquals(1, parsePureVolumeFolder("Volume 1"))
        assertEquals(2, parsePureVolumeFolder("Vol. 2"))
        assertEquals(3, parsePureVolumeFolder("v3"))
        assertEquals(4, parsePureVolumeFolder("#4"))
        assertEquals(5, parsePureVolumeFolder("005"))
        assertEquals(null, parsePureVolumeFolder("Absolute Wonder Woman 001"))
        assertEquals(
            1,
            parseVolumeFromName("Absolute Wonder Woman 001 (2024) (Digital) (Pyrate-DCP)")
        )
    }

    @Test
    fun parsesParentheticalVolumeFormatsAndStripsReleaseTags() {
        assertEquals(2, parseVolumeFromName("Saga (2)"))
        assertEquals(4, parseVolumeFromName("Saga (Book 4 of the Trilogy Series)"))
        assertEquals(8, parseVolumeFromName("Saga (8) (Book 1 of the Chronicles Series)"))
        assertEquals(2, parseVolumeFromName("Saga (2) (Digital)"))
        assertNull(parseVolumeFromName("Saga (2024) (Digital)"))
    }

    private fun input(
        id: String,
        name: String = id,
        documentType: String = "CBZ",
        sourceFolder: String = "",
        scanRootUri: String = "content://tree/root",
        metadataSeriesName: String = "",
        metadataSeriesVolume: Int? = null,
        currentSeriesName: String = "",
        currentSeriesVolume: Int? = null,
        currentSeriesSource: String = SeriesSource.NONE.strName,
        manualFields: Int = 0
    ) = SeriesResolutionInput(
        id = id,
        name = name,
        documentType = documentType,
        sourceFolder = sourceFolder,
        scanRootUri = scanRootUri,
        metadataSeriesName = metadataSeriesName,
        metadataSeriesVolume = metadataSeriesVolume,
        currentSeriesName = currentSeriesName,
        currentSeriesVolume = currentSeriesVolume,
        currentSeriesSource = currentSeriesSource,
        manualFields = manualFields
    )
}
