package com.enoch02.resources.archive.convert

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder
import java.io.File

class CbrTempCleanerTest {

    @get:Rule
    val tempFolder = TemporaryFolder()

    private val now = 2_000_000_000_000L

    private fun createFile(
        name: String,
        sizeBytes: Int = 1,
        lastModifiedMillis: Long = now - CBR_TEMP_STALE_AGE_MILLIS - 1_000L
    ): File {
        val file = tempFolder.newFile(name)
        file.writeBytes(ByteArray(sizeBytes))
        assertTrue(file.setLastModified(lastModifiedMillis))
        return file
    }

    @Test
    fun matchesOnlyAppTempNames() {
        assertTrue(isCbrCacheTempName("cbr-convert-123.cbr"))
        assertTrue(isCbrCacheTempName("cbr-convert-abc.CBR"))
        assertFalse(isCbrCacheTempName("comic.cbr"))
        assertFalse(isCbrCacheTempName("cbr-convert-123.tmp"))
        assertFalse(isCbrCacheTempName(null))

        assertTrue(isCbrStagedTempName("comic.cbr-convert.tmp"))
        assertTrue(isCbrStagedTempName("Comic.CBR-CONVERT.TMP"))
        assertTrue(isCbrStagedTempName("comic.cbr-convert (1).tmp"))
        assertTrue(isCbrStagedTempName("Comic.CBR-CONVERT (12).TMP"))
        assertFalse(isCbrStagedTempName("comic.cbz"))
        assertFalse(isCbrStagedTempName("comic.cbr-convert.tmp.bak"))
        assertFalse(isCbrStagedTempName("comic.cbr-convert ().tmp"))
        assertFalse(isCbrStagedTempName("comic.cbr-convert (a).tmp"))
        assertFalse(isCbrStagedTempName(null))
    }

    @Test
    fun deletesOnlyStaleCacheTempFiles() {
        val stale = createFile("cbr-convert-1.cbr", sizeBytes = 10)
        val recent = createFile(
            name = "cbr-convert-2.cbr",
            lastModifiedMillis = now - CBR_TEMP_STALE_AGE_MILLIS + 1_000L
        )
        val unrelated = createFile("comic.cbr")

        val reclaimed = cleanStaleCbrCacheFiles(tempFolder.root, now)

        assertEquals(10L, reclaimed)
        assertFalse(stale.exists())
        assertTrue(recent.exists())
        assertTrue(unrelated.exists())
    }

    @Test
    fun stagedTempFilesRequireKnownTimestampAndMatchingName() {
        assertTrue(
            isStaleCbrStagedTemp(
                name = "comic.cbr-convert.tmp",
                lastModifiedMillis = now - CBR_TEMP_STALE_AGE_MILLIS - 1L,
                nowMillis = now
            )
        )
        assertFalse(
            isStaleCbrStagedTemp(
                name = "comic.cbr-convert.tmp",
                lastModifiedMillis = now - CBR_TEMP_STALE_AGE_MILLIS + 1_000L,
                nowMillis = now
            )
        )
        assertFalse(
            isStaleCbrStagedTemp(
                name = "comic.cbr-convert.tmp",
                lastModifiedMillis = 0L,
                nowMillis = now
            )
        )
        assertFalse(
            isStaleCbrStagedTemp(
                name = "comic.cbz",
                lastModifiedMillis = now - CBR_TEMP_STALE_AGE_MILLIS - 1L,
                nowMillis = now
            )
        )
    }
}
