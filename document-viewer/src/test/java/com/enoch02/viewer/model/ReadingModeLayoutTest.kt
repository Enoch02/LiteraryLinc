package com.enoch02.viewer.model

import com.enoch02.settings.ReadingDirection
import com.enoch02.settings.ReadingMode
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class ReadingModeLayoutTest {

    @Test
    fun `single page and vertical layouts have one page per position`() {
        val single = ReadingModeLayout.build(
            pageCount = 4,
            mode = ReadingMode.SINGLE_PAGE,
        )
        val vertical = ReadingModeLayout.build(
            pageCount = 4,
            mode = ReadingMode.VERTICAL_SCROLL,
        )

        assertEquals(4, single.positionCount)
        assertEquals(listOf(0, 1, 2, 3), single.groups.map { it.leadingPage })
        assertEquals(4, vertical.positionCount)
        assertEquals(listOf(0, 1, 2, 3), vertical.groups.map { it.leadingPage })
        (0..3).forEach { page ->
            assertEquals(page, single.positionForPage(page))
            assertEquals(page, vertical.positionForPage(page))
            assertEquals(page, single.leadingPageAt(page))
            assertEquals(page, vertical.leadingPageAt(page))
        }
    }

    @Test
    fun `empty documents have no positions`() {
        ReadingMode.entries.forEach { mode ->
            val layout = ReadingModeLayout.build(pageCount = 0, mode = mode)

            assertEquals(0, layout.positionCount)
            assertEquals(0, layout.positionForPage(5))
            assertEquals(0, layout.leadingPageAt(3))
            assertNull(layout.groupAt(0))
            assertEquals(emptyList<Int>(), layout.visualPagesAt(0))
        }
    }

    @Test
    fun `spread with cover single groups cover alone then consecutive pairs`() {
        val layout = ReadingModeLayout.build(
            pageCount = 6,
            mode = ReadingMode.DOUBLE_PAGE,
            keepCoverSingle = true,
        )

        assertEquals(
            listOf(listOf(0), listOf(1, 2), listOf(3, 4), listOf(5)),
            layout.groups.map { it.pages },
        )
        assertEquals(4, layout.positionCount)
        assertEquals(0, layout.positionForPage(0))
        assertEquals(1, layout.positionForPage(1))
        assertEquals(1, layout.positionForPage(2))
        assertEquals(2, layout.positionForPage(3))
        assertEquals(2, layout.positionForPage(4))
        assertEquals(3, layout.positionForPage(5))
        assertEquals(0, layout.leadingPageAt(0))
        assertEquals(1, layout.leadingPageAt(1))
        assertEquals(3, layout.leadingPageAt(2))
        assertEquals(5, layout.leadingPageAt(3))
    }

    @Test
    fun `spread without cover single starts with the first pair`() {
        val layout = ReadingModeLayout.build(
            pageCount = 5,
            mode = ReadingMode.DOUBLE_PAGE,
            keepCoverSingle = false,
        )

        assertEquals(
            listOf(listOf(0, 1), listOf(2, 3), listOf(4)),
            layout.groups.map { it.pages },
        )
        assertEquals(0, layout.positionForPage(0))
        assertEquals(0, layout.positionForPage(1))
        assertEquals(1, layout.positionForPage(2))
        assertEquals(1, layout.positionForPage(3))
        assertEquals(2, layout.positionForPage(4))
        assertEquals(4, layout.leadingPageAt(2))
    }

    @Test
    fun `cover single spread with one or two pages handles final pages`() {
        val onePage = ReadingModeLayout.build(
            pageCount = 1,
            mode = ReadingMode.DOUBLE_PAGE,
            keepCoverSingle = true,
        )
        val twoPages = ReadingModeLayout.build(
            pageCount = 2,
            mode = ReadingMode.DOUBLE_PAGE,
            keepCoverSingle = true,
        )

        assertEquals(listOf(listOf(0)), onePage.groups.map { it.pages })
        assertEquals(listOf(listOf(0), listOf(1)), twoPages.groups.map { it.pages })
    }

    @Test
    fun `out of range pages and positions are clamped`() {
        val layout = ReadingModeLayout.build(
            pageCount = 5,
            mode = ReadingMode.DOUBLE_PAGE,
            keepCoverSingle = true,
        )

        assertEquals(0, layout.positionForPage(-3))
        assertEquals(2, layout.positionForPage(99))
        assertEquals(0, layout.leadingPageAt(-1))
        assertEquals(3, layout.leadingPageAt(99))
        assertEquals(listOf(3, 4), layout.visualPagesAt(2))
    }

    @Test
    fun `right to left spreads reverse visual page order`() {
        val rtl = ReadingModeLayout.build(
            pageCount = 6,
            mode = ReadingMode.DOUBLE_PAGE,
            direction = ReadingDirection.RIGHT_TO_LEFT,
            keepCoverSingle = true,
        )
        val ltr = ReadingModeLayout.build(
            pageCount = 6,
            mode = ReadingMode.DOUBLE_PAGE,
            direction = ReadingDirection.LEFT_TO_RIGHT,
            keepCoverSingle = true,
        )

        assertEquals(listOf(1, 2), ltr.visualPagesAt(1))
        assertEquals(listOf(2, 1), rtl.visualPagesAt(1))
        assertEquals(listOf(5), rtl.visualPagesAt(3))
        assertEquals(listOf(0), rtl.visualPagesAt(0))
    }

    @Test
    fun `mode switching keeps a logical page addressable`() {
        val single = ReadingModeLayout.build(
            pageCount = 6,
            mode = ReadingMode.SINGLE_PAGE,
        )
        val spread = ReadingModeLayout.build(
            pageCount = 6,
            mode = ReadingMode.DOUBLE_PAGE,
            keepCoverSingle = true,
        )
        val vertical = ReadingModeLayout.build(
            pageCount = 6,
            mode = ReadingMode.VERTICAL_SCROLL,
        )

        val currentPage = 2
        val singlePosition = single.positionForPage(currentPage)
        val spreadPosition = spread.positionForPage(currentPage)
        val verticalPosition = vertical.positionForPage(currentPage)

        assertEquals(2, singlePosition)
        assertEquals(listOf(1, 2), spread.visualPagesAt(spreadPosition))
        assertEquals(2, verticalPosition)
        assertEquals(2, vertical.leadingPageAt(verticalPosition))
    }

    @Test
    fun `direction does not change logical position mapping`() {
        ReadingMode.entries.forEach { mode ->
            val ltr = ReadingModeLayout.build(
                pageCount = 7,
                mode = mode,
                direction = ReadingDirection.LEFT_TO_RIGHT,
                keepCoverSingle = true,
            )
            val rtl = ReadingModeLayout.build(
                pageCount = 7,
                mode = mode,
                direction = ReadingDirection.RIGHT_TO_LEFT,
                keepCoverSingle = true,
            )

            (0..6).forEach { page ->
                assertEquals(ltr.positionForPage(page), rtl.positionForPage(page))
                assertEquals(ltr.leadingPageAt(ltr.positionForPage(page)), rtl.leadingPageAt(rtl.positionForPage(page)))
            }
        }
    }
}
