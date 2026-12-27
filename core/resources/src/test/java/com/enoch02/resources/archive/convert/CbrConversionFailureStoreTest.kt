package com.enoch02.resources.archive.convert

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class CbrConversionFailureStoreTest {

    private val uri = "content://com.android.externalstorage.documents/tree/primary%3AComics/document/primary%3AComics%2Fbroken.cbr"

    @Test
    fun encodesAndDecodesFailureRecords() {
        val record = CbrConversionFailureRecord(
            uri = uri,
            sizeBytes = 123_456L,
            lastModifiedMillis = 2_000_000_000_000L,
            reasons = listOf(
                CbrConversionReason.ENCRYPTED_OR_UNSUPPORTED_ARCHIVE,
                CbrConversionReason.CORRUPT_ARCHIVE
            )
        )

        val encoded = encodeCbrConversionFailureRecord(record)

        assertEquals(record, decodeCbrConversionFailureRecord(uri, encoded))
    }

    @Test
    fun ignoresMalformedFailureRecords() {
        assertNull(decodeCbrConversionFailureRecord("", "1|2|CORRUPT_ARCHIVE"))
        assertNull(decodeCbrConversionFailureRecord(uri, null))
        assertNull(decodeCbrConversionFailureRecord(uri, ""))
        assertNull(decodeCbrConversionFailureRecord(uri, "not-a-record"))
        assertNull(decodeCbrConversionFailureRecord(uri, "1|2"))
        assertNull(decodeCbrConversionFailureRecord(uri, "x|2|CORRUPT_ARCHIVE"))
        assertNull(decodeCbrConversionFailureRecord(uri, "1|x|CORRUPT_ARCHIVE"))
        assertNull(decodeCbrConversionFailureRecord(uri, "1|2|"))
        assertNull(decodeCbrConversionFailureRecord(uri, "1|2|UNKNOWN"))
    }

    @Test
    fun remembersOnlyDeterministicFailures() {
        assertTrue(
            shouldRememberCbrConversionFailure(
                listOf(CbrConversionReason.ENCRYPTED_OR_UNSUPPORTED_ARCHIVE)
            )
        )
        assertTrue(
            shouldRememberCbrConversionFailure(listOf(CbrConversionReason.CORRUPT_ARCHIVE))
        )
        assertTrue(shouldRememberCbrConversionFailure(listOf(CbrConversionReason.NO_IMAGES)))

        assertFalse(shouldRememberCbrConversionFailure(emptyList()))
        assertFalse(
            shouldRememberCbrConversionFailure(
                listOf(CbrConversionReason.INSUFFICIENT_STORAGE)
            )
        )
        assertFalse(
            shouldRememberCbrConversionFailure(listOf(CbrConversionReason.TARGET_EXISTS))
        )
        assertFalse(
            shouldRememberCbrConversionFailure(listOf(CbrConversionReason.IO_FAILURE))
        )
        assertFalse(
            shouldRememberCbrConversionFailure(
                listOf(
                    CbrConversionReason.CORRUPT_ARCHIVE,
                    CbrConversionReason.WRITE_PERMISSION_DENIED
                )
            )
        )
    }

    @Test
    fun matchesOnlyUnchangedFiles() {
        val record = CbrConversionFailureRecord(
            uri = uri,
            sizeBytes = 100L,
            lastModifiedMillis = 200L,
            reasons = listOf(CbrConversionReason.CORRUPT_ARCHIVE)
        )

        assertTrue(isSameCbrFile(record, uri, 100L, 200L))
        assertFalse(isSameCbrFile(record, "$uri.other", 100L, 200L))
        assertFalse(isSameCbrFile(record, uri, 101L, 200L))
        assertFalse(isSameCbrFile(record, uri, 100L, 201L))
    }
}
