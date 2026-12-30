package com.enoch02.viewer.model

import com.enoch02.settings.ReadingDirection
import com.enoch02.settings.ReadingMode
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class PageWindowPolicyTest {
    @Test
    fun `single page preloads and retains adjacent pages`() {
        val window = PageWindowPolicy.compute(
            pageCount = 10,
            visiblePages = listOf(5),
            mode = ReadingMode.SINGLE_PAGE,
        )

        assertEquals(setOf(4, 5, 6), window.preloadPages)
        assertEquals(setOf(3, 4, 5, 6, 7), window.retainedPages)
    }

    @Test
    fun `single page window clamps at document edges`() {
        val first = PageWindowPolicy.compute(
            pageCount = 10,
            visiblePages = listOf(0),
            mode = ReadingMode.SINGLE_PAGE,
        )
        assertEquals(setOf(0, 1), first.preloadPages)
        assertEquals(setOf(0, 1, 2), first.retainedPages)

        val last = PageWindowPolicy.compute(
            pageCount = 10,
            visiblePages = listOf(9),
            mode = ReadingMode.SINGLE_PAGE,
        )
        assertEquals(setOf(8, 9), last.preloadPages)
        assertEquals(setOf(7, 8, 9), last.retainedPages)
    }

    @Test
    fun `spread window includes both pages of adjacent spreads and keeps cover single`() {
        val window = PageWindowPolicy.compute(
            pageCount = 6,
            visiblePages = listOf(2),
            mode = ReadingMode.DOUBLE_PAGE,
            keepCoverSingle = true,
        )

        assertEquals(setOf(0, 1, 2, 3, 4), window.preloadPages)
        assertEquals(setOf(0, 1, 2, 3, 4, 5), window.retainedPages)
    }

    @Test
    fun `spread window handles last single page and cover single at start`() {
        val oddTail = PageWindowPolicy.compute(
            pageCount = 5,
            visiblePages = listOf(4),
            mode = ReadingMode.DOUBLE_PAGE,
            keepCoverSingle = false,
        )
        assertEquals(setOf(2, 3, 4), oddTail.preloadPages)
        assertEquals(setOf(0, 1, 2, 3, 4), oddTail.retainedPages)

        val cover = PageWindowPolicy.compute(
            pageCount = 6,
            visiblePages = listOf(0),
            mode = ReadingMode.DOUBLE_PAGE,
            keepCoverSingle = true,
        )
        assertEquals(setOf(0, 1, 2), cover.preloadPages)
        assertEquals(setOf(0, 1, 2, 3, 4), cover.retainedPages)
    }

    @Test
    fun `right to left spreads use the same logical neighbor groups`() {
        val leftToRight = PageWindowPolicy.compute(
            pageCount = 8,
            visiblePages = listOf(3, 4),
            mode = ReadingMode.DOUBLE_PAGE,
            direction = ReadingDirection.LEFT_TO_RIGHT,
        )
        val rightToLeft = PageWindowPolicy.compute(
            pageCount = 8,
            visiblePages = listOf(3, 4),
            mode = ReadingMode.DOUBLE_PAGE,
            direction = ReadingDirection.RIGHT_TO_LEFT,
        )

        assertEquals(leftToRight, rightToLeft)
        assertEquals(setOf(1, 2, 3, 4, 5, 6), rightToLeft.preloadPages)
        assertEquals(setOf(0, 1, 2, 3, 4, 5, 6, 7), rightToLeft.retainedPages)
    }

    @Test
    fun `vertical scroll with multiple visible pages preloads around the visible range`() {
        val window = PageWindowPolicy.compute(
            pageCount = 12,
            visiblePages = listOf(5, 6),
            mode = ReadingMode.VERTICAL_SCROLL,
        )

        assertEquals(setOf(4, 5, 6, 7), window.preloadPages)
        assertEquals(setOf(3, 4, 5, 6, 7, 8), window.retainedPages)
        assertTrue(window.preloadPages.all { it in window.retainedPages })
    }

    @Test
    fun `invalid visible pages and empty documents return empty windows`() {
        assertEquals(
            PageWindowPolicy.compute(
                pageCount = 0,
                visiblePages = listOf(0),
                mode = ReadingMode.SINGLE_PAGE,
            ),
            PageWindow(emptySet(), emptySet()),
        )
        assertEquals(
            PageWindow(emptySet(), emptySet()),
            PageWindowPolicy.compute(
                pageCount = 5,
                visiblePages = emptyList(),
                mode = ReadingMode.SINGLE_PAGE,
            ),
        )
        assertEquals(
            PageWindowPolicy.compute(
                pageCount = 5,
                visiblePages = listOf(-1, 5),
                mode = ReadingMode.SINGLE_PAGE,
            ),
            PageWindow(emptySet(), emptySet()),
        )
    }

    @Test
    fun `zero preload distance keeps only visible groups while retaining around them`() {
        val window = PageWindowPolicy.compute(
            pageCount = 8,
            visiblePages = listOf(3),
            mode = ReadingMode.DOUBLE_PAGE,
            keepCoverSingle = false,
            preloadDistance = 0,
            retainDistance = 1,
        )

        assertEquals(setOf(2, 3), window.preloadPages)
        assertEquals(setOf(0, 1, 2, 3, 4, 5), window.retainedPages)
    }

    @Test
    fun `evictable pages exclude the retained window`() {
        assertEquals(
            setOf(0, 6, 9),
            evictablePages(
                loadedPages = setOf(0, 4, 5, 6, 9),
                retainedPages = setOf(4, 5),
            ),
        )
        assertEquals(
            emptySet<Int>(),
            evictablePages(
                loadedPages = setOf(4, 5),
                retainedPages = setOf(3, 4, 5, 6),
            ),
        )
    }

    @Test
    fun `retained window always includes preload window`() {
        val window = PageWindowPolicy.compute(
            pageCount = 8,
            visiblePages = listOf(3),
            mode = ReadingMode.SINGLE_PAGE,
            preloadDistance = 2,
            retainDistance = 1,
        )

        assertEquals(setOf(1, 2, 3, 4, 5), window.preloadPages)
        assertEquals(window.preloadPages, window.retainedPages)
    }
}
