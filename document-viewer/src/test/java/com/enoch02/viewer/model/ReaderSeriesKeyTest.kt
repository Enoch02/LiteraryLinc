package com.enoch02.viewer.model

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class ReaderSeriesKeyTest {

    @Test
    fun `series names normalize into one reader key`() {
        val expected = "series:the sandman preludes"
        assertEquals(expected, readerSeriesKey("The Sandman: Preludes"))
        assertEquals(expected, readerSeriesKey("the sandman - preludes"))
        assertEquals(expected, readerSeriesKey("  Thé Sandman: Preludes  "))
    }

    @Test
    fun `blank series names have no reader key`() {
        assertNull(readerSeriesKey(null))
        assertNull(readerSeriesKey(""))
        assertNull(readerSeriesKey("   "))
        assertNull(readerSeriesKey("---"))
    }
}
