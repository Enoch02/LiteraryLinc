package com.enoch02.viewer.components

import com.enoch02.settings.ReadingMode
import com.enoch02.viewer.model.ReadingModeLayout
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class ReaderPagerHostTest {

    @Test
    fun `target position maps a logical page through the active layout`() {
        val single = ReadingModeLayout.build(
            pageCount = 6,
            mode = ReadingMode.SINGLE_PAGE,
        )
        val spread = ReadingModeLayout.build(
            pageCount = 6,
            mode = ReadingMode.DOUBLE_PAGE,
            keepCoverSingle = true,
        )

        assertEquals(4, targetPositionForPage(single, 4))
        assertEquals(0, targetPositionForPage(spread, 0))
        assertEquals(1, targetPositionForPage(spread, 2))
        assertEquals(3, targetPositionForPage(spread, 5))
        assertEquals(0, targetPositionForPage(spread, -5))
        assertEquals(3, targetPositionForPage(spread, 99))
    }

    @Test
    fun `adjacent page stays within document bounds`() {
        assertEquals(1, adjacentPage(currentPage = 0, forward = true, pageCount = 3))
        assertEquals(2, adjacentPage(currentPage = 1, forward = true, pageCount = 3))
        assertNull(adjacentPage(currentPage = 2, forward = true, pageCount = 3))

        assertNull(adjacentPage(currentPage = 0, forward = false, pageCount = 3))
        assertEquals(0, adjacentPage(currentPage = 1, forward = false, pageCount = 3))
        assertEquals(1, adjacentPage(currentPage = 2, forward = false, pageCount = 3))
    }

    @Test
    fun `empty documents have no adjacent page`() {
        assertNull(adjacentPage(currentPage = 0, forward = true, pageCount = 0))
        assertNull(adjacentPage(currentPage = 0, forward = false, pageCount = 0))
    }
}
