package com.enoch02.series

import com.enoch02.database.model.SeriesSource
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class FilenameSeriesGrouperTest {

    @Test
    fun groupsScottPilgrimFilesByCommonNameAndVolumes() {
        val inputs = listOf(
            input(
                "1",
                "Scott Pilgrim v05 - ... vs. The Universe (2014) (Color-Edition) (Digital-Empire).cbz"
            ),
            input(
                "2",
                "Scott Pilgrim v06 - ... In His Finest Hour (2015) (Color-Edition) (digital).cbz"
            ),
            input(
                "3",
                "Scott Pilgrim Vol. 02 - Scott Pilgrim vs. the World (2012, Color Edition) (digital) (Minutemen-Slayer).cbz"
            ),
            input(
                "4",
                "Scott Pilgrim Vol. 4 (of 6) Scott Pilgrim Gets It Together (2013) - Color Edition (Digital) (jk-Empire).cbz"
            )
        )

        val grouped = FilenameSeriesGrouper.group(inputs)

        assertEquals(setOf("1", "2", "3", "4"), grouped.keys)
        grouped.values.forEach { resolved ->
            assertEquals("Scott Pilgrim", resolved.name)
            assertEquals(SeriesSource.FILENAME, resolved.source)
        }
        assertEquals(mapOf("1" to 5, "2" to 6, "3" to 2, "4" to 4), grouped.mapValues { it.value.volume })
    }

    @Test
    fun groupsWonderWomanVolumeFiles() {
        val inputs = listOf(
            input("1", "Wonder Woman Vol 1.cbz"),
            input("2", "Wonder Woman Vol 2.cbz"),
            input("3", "Wonder Woman Vol 3.cbz")
        )

        val grouped = FilenameSeriesGrouper.group(inputs)

        assertEquals(3, grouped.size)
        grouped.values.forEach { resolved ->
            assertEquals("Wonder Woman", resolved.name)
            assertEquals(SeriesSource.FILENAME, resolved.source)
        }
        assertEquals(mapOf("1" to 1, "2" to 2, "3" to 3), grouped.mapValues { it.value.volume })
    }

    @Test
    fun requiresAtLeastTwoFiles() {
        val grouped = FilenameSeriesGrouper.group(
            listOf(input("1", "Wonder Woman Vol 1.cbz"))
        )

        assertTrue(grouped.isEmpty())
    }

    @Test
    fun doesNotGroupAcrossDirectories() {
        val inputs = listOf(
            input("1", "Wonder Woman Vol 1.cbz", sourceFolder = "Root/Comics/A"),
            input("2", "Wonder Woman Vol 2.cbz", sourceFolder = "Root/Comics/B")
        )

        assertTrue(FilenameSeriesGrouper.group(inputs).isEmpty())
    }

    @Test
    fun doesNotGroupFilesDirectlyInScanRoot() {
        val inputs = listOf(
            input("1", "Wonder Woman Vol 1.cbz", sourceFolder = "Root"),
            input("2", "Wonder Woman Vol 2.cbz", sourceFolder = "Root")
        )

        assertTrue(FilenameSeriesGrouper.group(inputs).isEmpty())
    }

    @Test
    fun groupsMultipleSeriesInSameDirectorySeparately() {
        val inputs = listOf(
            input("1", "Album A 1.cbz"),
            input("2", "Album A 2.cbz"),
            input("3", "Album B 1.cbz"),
            input("4", "Album B 2.cbz")
        )

        val grouped = FilenameSeriesGrouper.group(inputs)

        assertEquals("Album A", grouped.getValue("1").name)
        assertEquals("Album A", grouped.getValue("2").name)
        assertEquals("Album B", grouped.getValue("3").name)
        assertEquals("Album B", grouped.getValue("4").name)
    }

    @Test
    fun ignoresNamesWithoutParseableVolume() {
        val inputs = listOf(
            input("1", "Wonder Woman Special.cbz"),
            input("2", "Wonder Woman Special Edition.cbz")
        )

        assertTrue(FilenameSeriesGrouper.group(inputs).isEmpty())
    }

    @Test
    fun groupsParentheticalVolumesAndStripsReleaseTags() {
        val inputs = listOf(
            input("1", "Saga (2).cbz"),
            input("2", "Saga (3) (Digital).cbz"),
            input("3", "Saga (8) (Book 1 of the Chronicles Series).cbz"),
            input("4", "Saga (2024) (Digital).cbz")
        )

        val grouped = FilenameSeriesGrouper.group(inputs)

        assertEquals(setOf("1", "2", "3"), grouped.keys)
        grouped.values.forEach { resolved ->
            assertEquals("Saga", resolved.name)
            assertEquals(SeriesSource.FILENAME, resolved.source)
        }
        assertEquals(
            mapOf("1" to 2, "2" to 3, "3" to 8),
            grouped.mapValues { it.value.volume }
        )
    }

    private fun input(
        id: String,
        name: String,
        sourceFolder: String = "Root/Comics",
        scanRootUri: String = "content://tree/root"
    ) = SeriesResolutionInput(
        id = id,
        name = name,
        documentType = "CBZ",
        sourceFolder = sourceFolder,
        scanRootUri = scanRootUri
    )
}
