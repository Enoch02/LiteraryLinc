package com.enoch02.resources.documents

import com.enoch02.resources.archive.readStreamBytesWithLimit
import java.io.ByteArrayInputStream
import org.junit.Assert.assertArrayEquals
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class SeriesMetadataReaderTest {

    @Test
    fun parsesSeriesVolumeValues() {
        assertEquals(2, parseSeriesVolume("2"))
        assertEquals(2, parseSeriesVolume(" 2.5 "))
        assertEquals(2, parseSeriesVolume("2.0"))
        assertNull(parseSeriesVolume("-1"))
        assertNull(parseSeriesVolume("two"))
        assertNull(parseSeriesVolume(""))
        assertNull(parseSeriesVolume(null))
        assertNull(parseSeriesVolume("999999999999"))
    }

    @Test
    fun boundedStreamReadStopsAtLimit() {
        val bytes = byteArrayOf(1, 2, 3, 4)

        assertArrayEquals(
            bytes,
            readStreamBytesWithLimit(ByteArrayInputStream(bytes), 4)
        )
        assertNull(readStreamBytesWithLimit(ByteArrayInputStream(bytes), 3))
    }
}
