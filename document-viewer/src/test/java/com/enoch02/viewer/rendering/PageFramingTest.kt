package com.enoch02.viewer.rendering

import com.enoch02.settings.PageScaleMode
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class PageFramingTest {

    @Test
    fun `fit screen centers the page and preserves aspect ratio`() {
        val placement = computePagePlacement(
            pageWidth = 1000,
            pageHeight = 1500,
            viewportWidth = 1200f,
            viewportHeight = 800f,
            scaleMode = PageScaleMode.FIT_SCREEN,
        )!!

        assertEquals(800f / 1500f, placement.width / 1000f, 0.0001f)
        assertEquals(800f, placement.height, 0.0001f)
        assertEquals((1200f - placement.width) / 2f, placement.left, 0.0001f)
        assertEquals(0f, placement.top, 0.0001f)
    }

    @Test
    fun `fit width fills the viewport and starts at the top`() {
        val placement = computePagePlacement(
            pageWidth = 1000,
            pageHeight = 1500,
            viewportWidth = 600f,
            viewportHeight = 800f,
            scaleMode = PageScaleMode.FIT_WIDTH,
        )!!

        assertEquals(600f, placement.width, 0.0001f)
        assertEquals(900f, placement.height, 0.0001f)
        assertEquals(0f, placement.left, 0.0001f)
        assertEquals(0f, placement.top, 0.0001f)
    }

    @Test
    fun `fit width centers pages that are shorter than the viewport`() {
        val placement = computePagePlacement(
            pageWidth = 1000,
            pageHeight = 500,
            viewportWidth = 600f,
            viewportHeight = 800f,
            scaleMode = PageScaleMode.FIT_WIDTH,
        )!!

        assertEquals(600f, placement.width, 0.0001f)
        assertEquals(300f, placement.height, 0.0001f)
        assertEquals(0f, placement.left, 0.0001f)
        assertEquals(250f, placement.top, 0.0001f)
    }

    @Test
    fun `fit height fills the viewport height and centers wide pages horizontally`() {
        val placement = computePagePlacement(
            pageWidth = 1500,
            pageHeight = 1000,
            viewportWidth = 600f,
            viewportHeight = 800f,
            scaleMode = PageScaleMode.FIT_HEIGHT,
        )!!

        assertEquals(800f, placement.height, 0.0001f)
        assertEquals(1200f, placement.width, 0.0001f)
        assertEquals(-300f, placement.left, 0.0001f)
        assertEquals(0f, placement.top, 0.0001f)
    }

    @Test
    fun `invalid dimensions return no placement`() {
        assertNull(computePagePlacement(0, 100, 100f, 100f, PageScaleMode.FIT_SCREEN))
        assertNull(computePagePlacement(100, 0, 100f, 100f, PageScaleMode.FIT_SCREEN))
        assertNull(computePagePlacement(100, 100, 0f, 100f, PageScaleMode.FIT_SCREEN))
        assertNull(computePagePlacement(100, 100, 100f, 0f, PageScaleMode.FIT_SCREEN))
    }
}
