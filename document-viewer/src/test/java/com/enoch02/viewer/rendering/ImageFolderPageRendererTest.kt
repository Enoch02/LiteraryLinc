package com.enoch02.viewer.rendering

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class ImageFolderPageRendererTest {
    @Test
    fun fitWidthSizePreservesAspectRatioAndZoom() {
        assertEquals(PagePixelSize(500, 750), fitWidthPageSize(1000, 1500, 500, 1))
        assertEquals(PagePixelSize(1000, 1500), fitWidthPageSize(1000, 1500, 500, 2))
        assertEquals(PagePixelSize(500, 1), fitWidthPageSize(1000, 1, 500, 1))
    }

    @Test
    fun fitWidthSizeRejectsInvalidDimensions() {
        assertNull(fitWidthPageSize(0, 100, 500, 1))
        assertNull(fitWidthPageSize(100, 0, 500, 1))
        assertNull(fitWidthPageSize(100, 100, 0, 1))
        assertNull(fitWidthPageSize(100, 100, 500, 0))
    }

    @Test
    fun sampleSizeSelectsPowerOfTwoWithoutUndersizing() {
        assertEquals(1, bitmapSampleSize(400, 300, 1080, 810))
        assertEquals(2, bitmapSampleSize(4000, 3000, 1080, 810))
        assertEquals(4, bitmapSampleSize(8000, 6000, 1080, 810))
        assertEquals(1, bitmapSampleSize(2000, 10000, 1080, 5400))
        assertEquals(1, bitmapSampleSize(0, 100, 50, 50))
    }
}
