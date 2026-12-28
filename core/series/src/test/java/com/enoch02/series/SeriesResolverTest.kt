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
                    metadataSeriesEntry = 4
                )
            )
        ).getValue("1")

        assertEquals("Metadata Series", resolved.name)
        assertEquals(4, resolved.entry)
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
        assertEquals(1, resolved.entry)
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
        assertEquals(1, resolved.entry)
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
        assertEquals(1, results.getValue("1").entry)
        assertEquals(SeriesSource.FILENAME, results.getValue("1").source)
        assertEquals(2, results.getValue("2").entry)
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
                    metadataSeriesEntry = 1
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
                    currentSeriesEntry = 7,
                    currentSeriesSource = SeriesSource.MANUAL.strName,
                    manualFields = SharedMetadataField.SERIES_NAME.bit
                )
            )
        ).getValue("1")

        assertEquals("Manual Series", resolved.name)
        assertEquals(7, resolved.entry)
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
        assertEquals(1, parsePureEntryFolder("Volume 1"))
        assertEquals(2, parsePureEntryFolder("Vol. 2"))
        assertEquals(3, parsePureEntryFolder("v3"))
        assertEquals(4, parsePureEntryFolder("#4"))
        assertEquals(5, parsePureEntryFolder("005"))
        assertEquals(null, parsePureEntryFolder("Absolute Wonder Woman 001"))
        assertEquals(
            1,
            parseEntryFromName("Absolute Wonder Woman 001 (2024) (Digital) (Pyrate-DCP)")
        )
    }

    @Test
    fun parsesParentheticalVolumeFormatsAndStripsReleaseTags() {
        assertEquals(2, parseEntryFromName("Saga (2)"))
        assertEquals(4, parseEntryFromName("Saga (Book 4 of the Trilogy Series)"))
        assertEquals(8, parseEntryFromName("Saga (8) (Book 1 of the Chronicles Series)"))
        assertEquals(2, parseEntryFromName("Saga (2) (Digital)"))
        assertNull(parseEntryFromName("Saga (2024) (Digital)"))
    }

    @Test
    fun treatsSquareBracketGroupsAsReleaseTags() {
        assertEquals(3, parseEntryFromName("Saga Vol 3 [v2]"))
        assertEquals(2, parseEntryFromName("Saga (2) [v2]"))
        assertNull(parseEntryFromName("Saga [v2]"))
    }

    private fun input(
        id: String,
        name: String = id,
        documentType: String = "CBZ",
        sourceFolder: String = "",
        scanRootUri: String = "content://tree/root",
        metadataSeriesName: String = "",
        metadataSeriesEntry: Int? = null,
        currentSeriesName: String = "",
        currentSeriesEntry: Int? = null,
        currentSeriesSource: String = SeriesSource.NONE.strName,
        manualFields: Int = 0
    ) = SeriesResolutionInput(
        id = id,
        name = name,
        documentType = documentType,
        sourceFolder = sourceFolder,
        scanRootUri = scanRootUri,
        metadataSeriesName = metadataSeriesName,
        metadataSeriesEntry = metadataSeriesEntry,
        currentSeriesName = currentSeriesName,
        currentSeriesEntry = currentSeriesEntry,
        currentSeriesSource = currentSeriesSource,
        manualFields = manualFields
    )
}
