package com.enoch02.coverfile

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class CoverSizeCalculatorTest {

    @Test
    fun smallImagesAreLeftUnchanged() {
        assertEquals(CoverDimensions(300, 400), targetCoverSize(300, 400))
    }

    @Test
    fun imagesWithinBoundsAreLeftUnchanged() {
        assertEquals(CoverDimensions(612, 816), targetCoverSize(612, 816))
    }

    @Test
    fun oversizedPortraitImagesScaleToMaxHeight() {
        assertEquals(CoverDimensions(544, 816), targetCoverSize(2000, 3000))
    }

    @Test
    fun oversizedLandscapeImagesScaleToMaxWidth() {
        assertEquals(CoverDimensions(612, 306), targetCoverSize(2000, 1000))
    }

    @Test
    fun invalidDimensionsAreReturnedUnchanged() {
        assertEquals(CoverDimensions(0, 800), targetCoverSize(0, 800))
        assertEquals(CoverDimensions(800, -1), targetCoverSize(800, -1))
    }

    @Test
    fun sampleSizeStaysOneForSmallImages() {
        assertEquals(1, coverSampleSize(500, 700))
    }

    @Test
    fun sampleSizeReducesOversizedImages() {
        assertEquals(2, coverSampleSize(2000, 3000))
        assertEquals(4, coverSampleSize(4000, 6000))
    }

    @Test
    fun oversizedDimensionsNeedOptimization() {
        assertTrue(coverNeedsOptimization(1000, 1000, 500, isJpeg = true))
        assertTrue(coverNeedsOptimization(600, 1000, 500, isJpeg = true))
    }

    @Test
    fun largeNonJpegImagesWithinBoundsNeedOptimization() {
        assertTrue(coverNeedsOptimization(600, 800, 300_000, isJpeg = false))
    }

    @Test
    fun largeJpegImagesWithinBoundsDoNotNeedOptimization() {
        assertFalse(coverNeedsOptimization(600, 800, 300_000, isJpeg = true))
    }

    @Test
    fun invalidDimensionsAreNotOptimized() {
        assertFalse(coverNeedsOptimization(-1, 400, 1000, isJpeg = false))
        assertFalse(coverNeedsOptimization(400, 0, 1000, isJpeg = false))
    }
}
