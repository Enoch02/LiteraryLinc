package com.enoch02.coverfile

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder
import java.io.File

class CoverCleanupTest {

    @get:Rule
    val tempFolder = TemporaryFolder()

    private val now = 2_000_000_000_000L

    private fun createCoverFile(
        name: String,
        sizeBytes: Int = 1,
        lastModifiedMillis: Long = now - COVER_CLEANUP_GRACE_PERIOD_MILLIS - 1_000L
    ): File {
        val file = tempFolder.newFile(name)
        file.writeBytes(ByteArray(sizeBytes))
        assertTrue(file.setLastModified(lastModifiedMillis))
        return file
    }

    @Test
    fun referencedCoversAreExcluded() {
        val referenced = createCoverFile("book.jpg")
        val unused = createCoverFile("orphan.jpg")

        val result = findUnusedCoverFiles(
            coverFiles = listOf(referenced, unused),
            referencedNames = listOf("book.jpg"),
            nowMillis = now
        )

        assertEquals(listOf(unused), result)
    }

    @Test
    fun namesAreMatchedExactly() {
        val one = createCoverFile("1.jpg")
        val ten = createCoverFile("10.jpg")

        val result = findUnusedCoverFiles(
            coverFiles = listOf(one, ten),
            referencedNames = listOf("10.jpg"),
            nowMillis = now
        )

        assertEquals(listOf(one), result)
    }

    @Test
    fun blankAndNullReferencesAreIgnored() {
        val cover = createCoverFile("cover.jpg")

        val result = findUnusedCoverFiles(
            coverFiles = listOf(cover),
            referencedNames = listOf(null, "", "   "),
            nowMillis = now
        )

        assertEquals(listOf(cover), result)
    }

    @Test
    fun recentFilesAreSkippedDuringGracePeriod() {
        val old = createCoverFile(
            name = "old.jpg",
            lastModifiedMillis = now - COVER_CLEANUP_GRACE_PERIOD_MILLIS - 1_000L
        )
        val recent = createCoverFile(
            name = "recent.jpg",
            lastModifiedMillis = now - COVER_CLEANUP_GRACE_PERIOD_MILLIS + 1_000L
        )

        val result = findUnusedCoverFiles(
            coverFiles = listOf(old, recent),
            referencedNames = emptyList(),
            nowMillis = now
        )

        assertEquals(listOf(old), result)
    }

    @Test
    fun oldTempFilesAreTreatedAsUnused() {
        val tempCover = createCoverFile("cover.jpg.tmp")

        val result = findUnusedCoverFiles(
            coverFiles = listOf(tempCover),
            referencedNames = emptyList(),
            nowMillis = now
        )

        assertEquals(listOf(tempCover), result)
    }

    @Test
    fun summaryCountsFilesAndBytes() {
        val first = createCoverFile("first.jpg", sizeBytes = 3)
        val second = createCoverFile("second.jpg", sizeBytes = 5)
        val referenced = createCoverFile("referenced.jpg", sizeBytes = 10)

        val unused = findUnusedCoverFiles(
            coverFiles = listOf(first, second, referenced),
            referencedNames = listOf("referenced.jpg"),
            nowMillis = now
        )
        val summary = summarizeCoverFiles(unused)

        assertEquals(2, summary.fileCount)
        assertEquals(8L, summary.totalBytes)
        assertEquals(false, summary.isEmpty)
        assertEquals(CoverCleanupSummary.EMPTY, summarizeCoverFiles(emptyList()))
    }
}
