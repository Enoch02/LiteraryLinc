package com.enoch02.viewer.components

import org.junit.Assert.assertEquals
import org.junit.Test

class ReaderVerticalHostTest {

    @Test
    fun `leading visible page tracks the first item and clamps to document bounds`() {
        assertEquals(0, verticalLeadingPage(firstVisibleItemIndex = 0, pageCount = 5))
        assertEquals(3, verticalLeadingPage(firstVisibleItemIndex = 3, pageCount = 5))
        assertEquals(4, verticalLeadingPage(firstVisibleItemIndex = 9, pageCount = 5))
        assertEquals(0, verticalLeadingPage(firstVisibleItemIndex = -2, pageCount = 5))
    }

    @Test
    fun `empty vertical documents report page zero`() {
        assertEquals(0, verticalLeadingPage(firstVisibleItemIndex = 0, pageCount = 0))
        assertEquals(0, verticalLeadingPage(firstVisibleItemIndex = 4, pageCount = 0))
    }
}
