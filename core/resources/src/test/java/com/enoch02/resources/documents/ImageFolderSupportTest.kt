package com.enoch02.resources.documents

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class ImageFolderSupportTest {
    @Test
    fun acceptsSupportedImageNamesCaseInsensitively() {
        assertTrue(isFolderImageName("page.jpg"))
        assertTrue(isFolderImageName("PAGE.JPEG"))
        assertTrue(isFolderImageName("page.Png"))
        assertTrue(isFolderImageName("page.webp"))
        assertTrue(isFolderImageName("page.AVIF"))
    }

    @Test
    fun rejectsNonImageHiddenAndExtensionlessNames() {
        assertFalse(isFolderImageName(null))
        assertFalse(isFolderImageName(""))
        assertFalse(isFolderImageName("page"))
        assertFalse(isFolderImageName(".hidden.jpg"))
        assertFalse(isFolderImageName("ComicInfo.xml"))
        assertFalse(isFolderImageName("page.gif"))
        assertFalse(isFolderImageName("page.bmp"))
    }

    @Test
    fun sortsImagesNaturallyByName() {
        val sorted = sortByNameNaturally(
            listOf("page_10.jpg", "page_2.jpg", "page_1.jpg", "cover.jpg")
        ) { it }

        assertEquals(
            listOf("cover.jpg", "page_1.jpg", "page_2.jpg", "page_10.jpg"),
            sorted
        )
    }

    @Test
    fun nullableNamesSortWithoutFailing() {
        val sorted = sortByNameNaturally(listOf("b.jpg", null, "a.jpg")) { it }

        assertEquals(listOf(null, "a.jpg", "b.jpg"), sorted)
    }
}
