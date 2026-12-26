package com.enoch02.resources.workers.file_scan.util.convert

import com.enoch02.resources.workers.MAX_REPORTED_CBR_CONVERSION_FAILURES
import com.enoch02.resources.workers.file_scan.util.MAX_FALLBACK_COPY_BYTES
import com.enoch02.resources.workers.file_scan.util.MIN_FREE_CACHE_BYTES
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.ByteArrayInputStream
import java.io.ByteArrayOutputStream
import java.io.IOException
import java.nio.file.AccessDeniedException
import java.nio.file.FileSystemException

class CbrConversionManagerTest {

    @Test
    fun computesCaseInsensitiveCbzTargetNames() {
        assertEquals("comic.cbz", targetCbzName("comic.cbr"))
        assertEquals("Comic.cbz", targetCbzName("Comic.CBR"))
        assertEquals("my.volume.cbz", targetCbzName("my.volume.cbr"))
        assertEquals("comic.cbz", targetCbzName("comic.cbr"))
    }

    @Test
    fun usesTemporaryNamesThatAreNotCbzFiles() {
        val tempName = temporaryCbzName("comic.cbz")

        assertEquals("comic.cbr-convert.tmp", tempName)
        assertFalse(tempName.endsWith(".cbz", ignoreCase = true))
    }

    @Test
    fun rejectsNonCbrAndInvalidSourceNames() {
        assertNull(targetCbzName(null))
        assertNull(targetCbzName(""))
        assertNull(targetCbzName("   "))
        assertNull(targetCbzName(".cbr"))
        assertNull(targetCbzName("comic"))
        assertNull(targetCbzName("comic.cbr.txt"))
        assertNull(targetCbzName("comic.cbr."))
    }

    @Test
    fun detectsCaseInsensitiveNameCollisions() {
        assertTrue(hasNameCollision(listOf("Comic.CBZ"), "comic.cbz"))
        assertTrue(hasNameCollision(listOf("other.cbz", "comic.Cbz"), "comic.cbz"))
        assertFalse(hasNameCollision(listOf("comic.cbr", "other.cbz"), "comic.cbz"))
        assertFalse(hasNameCollision(listOf(null, ""), "comic.cbz"))
    }

    @Test
    fun checksCacheSpaceForKnownAndUnknownSourceSizes() {
        assertEquals(MAX_FALLBACK_COPY_BYTES, cacheCopyLimit(null))
        assertEquals(0L, cacheCopyLimit(MIN_FREE_CACHE_BYTES))
        assertEquals(0L, cacheCopyLimit(MIN_FREE_CACHE_BYTES - 1L))
        assertEquals(1_000L, cacheCopyLimit(MIN_FREE_CACHE_BYTES + 1_000L))
        assertEquals(MAX_FALLBACK_COPY_BYTES, cacheCopyLimit(Long.MAX_VALUE))

        assertFalse(canCopySourceToCache(null, 0L))
        assertFalse(canCopySourceToCache(0L, 0L))
        assertFalse(canCopySourceToCache(null, MIN_FREE_CACHE_BYTES))
        assertTrue(canCopySourceToCache(null, MIN_FREE_CACHE_BYTES + 1_000L))
        assertTrue(canCopySourceToCache(100L, null))
        assertTrue(canCopySourceToCache(1_000L, MIN_FREE_CACHE_BYTES + 1_000L))
        assertFalse(canCopySourceToCache(1_001L, MIN_FREE_CACHE_BYTES + 1_000L))
        assertFalse(canCopySourceToCache(MAX_FALLBACK_COPY_BYTES + 1L, null))
    }

    @Test
    fun enforcesRuntimeCopyLimitForUnknownSizeStreams() {
        val exactOutput = ByteArrayOutputStream()
        assertTrue(
            copySourceWithLimit(
                input = ByteArrayInputStream(ByteArray(10)),
                output = exactOutput,
                copyLimit = 10L
            )
        )
        assertEquals(10, exactOutput.size())

        val limitedOutput = ByteArrayOutputStream()
        assertFalse(
            copySourceWithLimit(
                input = ByteArrayInputStream(ByteArray(11)),
                output = limitedOutput,
                copyLimit = 10L
            )
        )
        assertTrue(limitedOutput.size() <= 10)

        val emptyOutput = ByteArrayOutputStream()
        assertTrue(
            copySourceWithLimit(
                input = ByteArrayInputStream(ByteArray(0)),
                output = emptyOutput,
                copyLimit = 0L
            )
        )
    }

    @Test
    fun classifiesStoragePermissionAndIoFailures() {
        assertEquals(
            CbrConversionReason.INSUFFICIENT_STORAGE,
            classifyCbrStorageFailure(IOException("No space left on device"))
        )
        assertEquals(
            CbrConversionReason.WRITE_PERMISSION_DENIED,
            classifyCbrStorageFailure(SecurityException("denied"))
        )
        assertEquals(
            CbrConversionReason.WRITE_PERMISSION_DENIED,
            classifyCbrStorageFailure(IOException("write failed", SecurityException("denied")))
        )
        assertEquals(
            CbrConversionReason.WRITE_PERMISSION_DENIED,
            classifyCbrStorageFailure(FileSystemException("path", null, "Permission denied"))
        )
        assertEquals(
            CbrConversionReason.WRITE_PERMISSION_DENIED,
            classifyCbrStorageFailure(AccessDeniedException("path"))
        )
        assertEquals(
            CbrConversionReason.IO_FAILURE,
            classifyCbrStorageFailure(IOException("unexpected read failure"))
        )
    }

    @Test
    fun mapsConverterReasonsToReportingReasons() {
        assertEquals(
            CbrConversionReason.INSUFFICIENT_STORAGE,
            CbrConversionFailureReason.INSUFFICIENT_STORAGE.toConversionReason()
        )
        assertEquals(
            CbrConversionReason.ENCRYPTED_OR_UNSUPPORTED_ARCHIVE,
            CbrConversionFailureReason.ENCRYPTED_OR_UNSUPPORTED_ARCHIVE.toConversionReason()
        )
        assertEquals(
            CbrConversionReason.CORRUPT_ARCHIVE,
            CbrConversionFailureReason.INVALID_ENTRY_PATH.toConversionReason()
        )
        assertEquals(
            CbrConversionReason.CORRUPT_ARCHIVE,
            CbrConversionFailureReason.DUPLICATE_ENTRY.toConversionReason()
        )
        assertEquals(
            CbrConversionReason.NO_IMAGES,
            CbrConversionFailureReason.NO_IMAGES.toConversionReason()
        )
        assertEquals(
            CbrConversionReason.IO_FAILURE,
            CbrConversionFailureReason.IO_FAILURE.toConversionReason()
        )
    }

    @Test
    fun encodesAndDecodesFailuresSafely() {
        val failures = listOf(
            CbrConversionFailure("Book|One.cbr", CbrConversionReason.TARGET_EXISTS),
            CbrConversionFailure("line\nbreak.cbr", CbrConversionReason.SOURCE_DELETE_FAILED)
        )
        val encoded = encodeConversionFailures(failures)

        assertEquals(failures, decodeConversionFailures(encoded.toList()))
    }

    @Test
    fun ignoresMalformedEncodedFailures() {
        assertNull(decodeConversionFailure(""))
        assertNull(decodeConversionFailure("|book.cbr"))
        assertNull(decodeConversionFailure("UNKNOWN|book.cbr"))
        assertNull(decodeConversionFailure("IO_FAILURE|"))
        assertNull(decodeConversionFailure("IO_FAILURE"))

        val valid = CbrConversionFailure("book.cbr", CbrConversionReason.NO_IMAGES)
        assertEquals(
            listOf(valid),
            decodeConversionFailures(listOf("garbage", encodeConversionFailure(valid)))
        )
        assertEquals(emptyList<CbrConversionFailure>(), decodeConversionFailures(null))
    }

    @Test
    fun capsEncodedFailureLists() {
        val failures = (1..MAX_REPORTED_CBR_CONVERSION_FAILURES + 5).map { index ->
            CbrConversionFailure("$index.cbr", CbrConversionReason.IO_FAILURE)
        }

        val encoded = encodeConversionFailures(failures)
        assertEquals(MAX_REPORTED_CBR_CONVERSION_FAILURES, encoded.size)
        assertEquals(MAX_REPORTED_CBR_CONVERSION_FAILURES, decodeConversionFailures(encoded.toList()).size)
        assertEquals(0, encodeConversionFailures(failures, limit = 0).size)
        assertEquals(0, encodeConversionFailures(failures, limit = -1).size)
    }
}
