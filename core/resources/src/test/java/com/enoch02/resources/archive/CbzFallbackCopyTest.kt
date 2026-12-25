package com.enoch02.resources.archive

import com.enoch02.resources.workers.file_scan.util.MAX_FALLBACK_COPY_BYTES
import com.enoch02.resources.workers.file_scan.util.MIN_FREE_CACHE_BYTES
import com.enoch02.resources.workers.file_scan.util.copyWithLimit
import com.enoch02.resources.workers.file_scan.util.fallbackCopyLimit
import org.junit.Assert.assertArrayEquals
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.ByteArrayInputStream
import java.io.ByteArrayOutputStream

class CbzFallbackCopyTest {

    @Test
    fun rejectsCopyWhenFreeSpaceIsBelowHeadroom() {
        assertNull(fallbackCopyLimit(null, MIN_FREE_CACHE_BYTES))
        assertNull(fallbackCopyLimit(null, MIN_FREE_CACHE_BYTES - 1))
    }

    @Test
    fun rejectsKnownSizeAboveLimit() {
        val available = MIN_FREE_CACHE_BYTES + MAX_FALLBACK_COPY_BYTES + 10
        assertNull(fallbackCopyLimit(MAX_FALLBACK_COPY_BYTES + 1, available))
    }

    @Test
    fun capsUnknownSizeByFreeSpace() {
        val available = MIN_FREE_CACHE_BYTES + 1_000
        assertEquals(1_000L, fallbackCopyLimit(null, available))
    }

    @Test
    fun allowsKnownSizeWithinLimit() {
        val available = MIN_FREE_CACHE_BYTES + MAX_FALLBACK_COPY_BYTES
        assertEquals(MAX_FALLBACK_COPY_BYTES, fallbackCopyLimit(42L, available))
    }

    @Test
    fun copiesInputUpToExactLimit() {
        val output = ByteArrayOutputStream()
        val copied = copyWithLimit("abc".byteInputStream(), output, 3)
        assertTrue(copied)
        assertArrayEquals("abc".toByteArray(), output.toByteArray())
    }

    @Test
    fun failsWhenInputExceedsLimit() {
        val output = ByteArrayOutputStream()
        val copied = copyWithLimit(ByteArrayInputStream("abcdef".toByteArray()), output, 3)
        assertFalse(copied)
        assertTrue(output.size() <= 3)
    }
}
