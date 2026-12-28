package com.enoch02.viewer.model

import com.enoch02.settings.ReadingMode
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class DocumentFormatCapabilitiesTest {

    @Test
    fun `canonical document types resolve to their formats`() {
        assertEquals(
            ReaderDocumentFormat.PDF,
            resolveReaderDocumentFormat("PDF", null, null, null),
        )
        assertEquals(
            ReaderDocumentFormat.EPUB,
            resolveReaderDocumentFormat(" epub ", null, null, null),
        )
        assertEquals(
            ReaderDocumentFormat.CBZ,
            resolveReaderDocumentFormat("CBZ", null, null, null),
        )
        assertEquals(
            ReaderDocumentFormat.IMAGE_FOLDER,
            resolveReaderDocumentFormat("IMAGE_FOLDER", null, null, null),
        )
    }

    @Test
    fun `mime types resolve with parameters and ignore case`() {
        assertEquals(
            ReaderDocumentFormat.PDF,
            resolveReaderDocumentFormat(null, "application/pdf; charset=binary"),
        )
        assertEquals(
            ReaderDocumentFormat.EPUB,
            resolveReaderDocumentFormat(null, "Application/EPUB+ZIP"),
        )
        assertEquals(
            ReaderDocumentFormat.CBZ,
            resolveReaderDocumentFormat(null, "application/vnd.comicbook+zip"),
        )
        assertEquals(
            ReaderDocumentFormat.CBZ,
            resolveReaderDocumentFormat(null, "application/comicbook+zip"),
        )
    }

    @Test
    fun `extension fallback applies for missing or generic mime types`() {
        assertEquals(
            ReaderDocumentFormat.EPUB,
            resolveReaderDocumentFormat(
                documentType = null,
                mimeType = null,
                uri = "content://docs/123",
                displayName = "Book.EPUB",
            ),
        )
        assertEquals(
            ReaderDocumentFormat.PDF,
            resolveReaderDocumentFormat(
                documentType = null,
                mimeType = "application/octet-stream",
                uri = "file:///tmp/Book.pdf?foo=bar",
            ),
        )
        assertEquals(
            ReaderDocumentFormat.CBZ,
            resolveReaderDocumentFormat(
                documentType = null,
                mimeType = "application/zip",
                uri = "https://example.com/Comic.cbz#page=1",
            ),
        )
        assertEquals(
            ReaderDocumentFormat.PDF,
            resolveReaderDocumentFormat(
                documentType = null,
                mimeType = "application/octet-stream",
                uri = null,
                displayName = "Folder.With.Dots/Book.pdf",
            ),
        )
    }

    @Test
    fun `non mime values fall back to display name or uri extension`() {
        assertEquals(
            ReaderDocumentFormat.CBZ,
            resolveReaderDocumentFormat(
                documentType = null,
                mimeType = "Comic.cbz",
                uri = "content://docs/123",
                displayName = "Comic.cbz",
            ),
        )
        assertEquals(
            ReaderDocumentFormat.PDF,
            resolveReaderDocumentFormat(
                documentType = null,
                mimeType = "   ",
                uri = null,
                displayName = "Book.pdf",
            ),
        )
    }

    @Test
    fun `specific unknown mime type does not fall back to extension`() {
        assertEquals(
            ReaderDocumentFormat.UNKNOWN,
            resolveReaderDocumentFormat(
                documentType = null,
                mimeType = "image/jpeg",
                uri = "file:///tmp/Book.pdf",
                displayName = "Book.pdf",
            ),
        )
    }

    @Test
    fun `canonical document type wins over conflicting mime and extension`() {
        assertEquals(
            ReaderDocumentFormat.CBZ,
            resolveReaderDocumentFormat(
                documentType = "CBZ",
                mimeType = "application/pdf",
                uri = "file:///tmp/Book.pdf",
                displayName = "Book.pdf",
            ),
        )
        assertEquals(
            ReaderDocumentFormat.IMAGE_FOLDER,
            resolveReaderDocumentFormat(
                documentType = "IMAGE_FOLDER",
                mimeType = "application/zip",
                uri = "content://docs/folder",
                displayName = "folder.cbz",
            ),
        )
    }

    @Test
    fun `unknown or missing inputs resolve to unknown format`() {
        assertEquals(
            ReaderDocumentFormat.UNKNOWN,
            resolveReaderDocumentFormat(null, null, null, null),
        )
        assertEquals(
            ReaderDocumentFormat.UNKNOWN,
            resolveReaderDocumentFormat("CBR", null, "file:///tmp/Book.cbr"),
        )
        assertEquals(
            ReaderDocumentFormat.UNKNOWN,
            resolveReaderDocumentFormat(null, null, null, "book.cbz.bak"),
        )
        assertEquals(
            ReaderDocumentFormat.UNKNOWN,
            resolveReaderDocumentFormat(null, null, "content://docs/123"),
        )
    }

    @Test
    fun `pdf capabilities include spread crop and page appearance`() {
        val capabilities = resolveDocumentFormatCapabilities("PDF", "application/pdf")

        assertEquals(ReaderDocumentFormat.PDF, capabilities.format)
        assertEquals(
            setOf(
                ReadingMode.SINGLE_PAGE,
                ReadingMode.DOUBLE_PAGE,
                ReadingMode.VERTICAL_SCROLL,
            ),
            capabilities.supportedReadingModes,
        )
        assertTrue(capabilities.supportsSpread)
        assertTrue(capabilities.supportsVerticalScroll)
        assertTrue(capabilities.supports(ReadingMode.DOUBLE_PAGE))
        assertTrue(capabilities.supportsSmartCrop)
        assertTrue(capabilities.supportsPageAppearance)
        assertFalse(capabilities.supportsComicInfoDefaults)
    }

    @Test
    fun `cbz capabilities support spreads crop and comic info defaults`() {
        val capabilities = resolveDocumentFormatCapabilities("CBZ", null)

        assertEquals(ReaderDocumentFormat.CBZ, capabilities.format)
        assertTrue(capabilities.supportsSpread)
        assertTrue(capabilities.supportsSmartCrop)
        assertTrue(capabilities.supportsComicInfoDefaults)
        assertFalse(capabilities.supportsPageAppearance)
    }

    @Test
    fun `image folder capabilities match paged raster behavior without comic defaults`() {
        val capabilities = resolveDocumentFormatCapabilities("IMAGE_FOLDER", null)

        assertEquals(ReaderDocumentFormat.IMAGE_FOLDER, capabilities.format)
        assertTrue(capabilities.supportsSpread)
        assertTrue(capabilities.supportsSmartCrop)
        assertFalse(capabilities.supportsComicInfoDefaults)
        assertTrue(capabilities.supportsPageAppearance)
    }

    @Test
    fun `reflowable epub capabilities gate spread and smart crop`() {
        val capabilities = resolveDocumentFormatCapabilities("EPUB", null)

        assertEquals(ReaderDocumentFormat.EPUB, capabilities.format)
        assertEquals(
            setOf(ReadingMode.SINGLE_PAGE, ReadingMode.VERTICAL_SCROLL),
            capabilities.supportedReadingModes,
        )
        assertFalse(capabilities.supportsSpread)
        assertTrue(capabilities.supportsVerticalScroll)
        assertFalse(capabilities.supportsSmartCrop)
        assertTrue(capabilities.supportsPageAppearance)
        assertFalse(capabilities.supportsComicInfoDefaults)
    }

    @Test
    fun `effective reading mode gates spread by width and format capability`() {
        val pdf = resolveDocumentFormatCapabilities("PDF", null)
        val epub = resolveDocumentFormatCapabilities("EPUB", null)

        assertEquals(
            ReadingMode.DOUBLE_PAGE,
            effectiveReadingMode(pdf, ReadingMode.DOUBLE_PAGE, SPREAD_MIN_WIDTH_DP),
        )
        assertEquals(
            ReadingMode.DOUBLE_PAGE,
            effectiveReadingMode(pdf, ReadingMode.DOUBLE_PAGE, SPREAD_MIN_WIDTH_DP + 100),
        )
        assertEquals(
            ReadingMode.SINGLE_PAGE,
            effectiveReadingMode(pdf, ReadingMode.DOUBLE_PAGE, SPREAD_MIN_WIDTH_DP - 1),
        )
        assertEquals(
            ReadingMode.SINGLE_PAGE,
            effectiveReadingMode(epub, ReadingMode.DOUBLE_PAGE, 1200),
        )
        assertEquals(
            ReadingMode.VERTICAL_SCROLL,
            effectiveReadingMode(epub, ReadingMode.VERTICAL_SCROLL, 360),
        )
        assertEquals(
            ReadingMode.SINGLE_PAGE,
            effectiveReadingMode(epub, ReadingMode.SINGLE_PAGE, 360),
        )
    }

    @Test
    fun `unknown format keeps base reading modes and disables format specific features`() {
        val capabilities = resolveDocumentFormatCapabilities(null, null)

        assertEquals(ReaderDocumentFormat.UNKNOWN, capabilities.format)
        assertEquals(
            setOf(ReadingMode.SINGLE_PAGE, ReadingMode.VERTICAL_SCROLL),
            capabilities.supportedReadingModes,
        )
        assertFalse(capabilities.supportsSpread)
        assertTrue(capabilities.supportsVerticalScroll)
        assertFalse(capabilities.supportsSmartCrop)
        assertFalse(capabilities.supportsPageAppearance)
        assertFalse(capabilities.supportsComicInfoDefaults)
    }
}
