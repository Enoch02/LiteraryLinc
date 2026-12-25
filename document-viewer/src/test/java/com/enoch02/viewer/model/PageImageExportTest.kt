package com.enoch02.viewer.model

import com.enoch02.viewer.rendering.PagePixelSize
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class PageImageExportTest {
    @Test
    fun `file name uses title without extension and one-based page number`() {
        assertEquals("My Book_page_3.png", PageImageExport.buildFileName("My Book.pdf", 3))
        assertEquals("Novel_page_1.png", PageImageExport.buildFileName("Novel", 1))
    }

    @Test
    fun `file name sanitizes invalid characters and falls back for empty titles`() {
        assertEquals("A_B_C_D_page_2.png", PageImageExport.buildFileName("A/B:C*D.epub", 2))
        assertEquals("document_page_1.png", PageImageExport.buildFileName("", 0))
        assertEquals("document_page_4.png", PageImageExport.buildFileName(".hidden", 4))
    }

    @Test
    fun `target size scales the longer side to the max dimension`() {
        assertEquals(
            PagePixelSize(2400, 1200),
            PageImageExport.targetPixelSize(600f, 300f, 2400)
        )
        assertEquals(
            PagePixelSize(1200, 2400),
            PageImageExport.targetPixelSize(300f, 600f, 2400)
        )
    }

    @Test
    fun `invalid page dimensions or max dimension return null`() {
        assertNull(PageImageExport.targetPixelSize(0f, 100f, 2400))
        assertNull(PageImageExport.targetPixelSize(100f, -1f, 2400))
        assertNull(PageImageExport.targetPixelSize(100f, 100f, 0))
    }
}
