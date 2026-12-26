package com.enoch02.resources.workers.file_scan.util

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class ThumbnailSourceTest {
    @Test
    fun resolvesFileExtensionsCaseInsensitively() {
        assertEquals(ThumbnailSource.PDF, resolveThumbnailSource(null, "PDF"))
        assertEquals(ThumbnailSource.EPUB, resolveThumbnailSource(null, "epub"))
        assertEquals(ThumbnailSource.CBZ, resolveThumbnailSource(null, " Cbz "))
    }

    @Test
    fun folderDocumentTypeResolvesToImageFolder() {
        assertEquals(
            ThumbnailSource.IMAGE_FOLDER,
            resolveThumbnailSource("IMAGE_FOLDER", "")
        )
        assertEquals(
            ThumbnailSource.IMAGE_FOLDER,
            resolveThumbnailSource("image_folder", "pdf")
        )
    }

    @Test
    fun unknownTypesAndExtensionsReturnNull() {
        assertNull(resolveThumbnailSource(null, ""))
        assertNull(resolveThumbnailSource(null, "txt"))
        assertNull(resolveThumbnailSource("PDF", "txt"))
    }
}
