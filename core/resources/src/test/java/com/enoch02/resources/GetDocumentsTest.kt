package com.enoch02.resources

import com.enoch02.resources.workers.file_scan.util.childFolderPath
import com.enoch02.resources.workers.file_scan.util.documentNameWithoutExtension
import com.enoch02.resources.workers.file_scan.util.isAutoTrackable
import com.enoch02.resources.workers.file_scan.util.isCbzDocument
import com.enoch02.resources.workers.file_scan.util.isSupportedDocument
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class GetDocumentsTest {
    @Test
    fun supportedMimeTypesAreAccepted() {
        assertTrue(isSupportedDocument("application/pdf", "book.bin"))
        assertTrue(isSupportedDocument("application/epub+zip", "book.bin"))
        assertTrue(isSupportedDocument("application/x-cbz", "comic.bin"))
        assertTrue(isSupportedDocument("application/vnd.comicbook+zip", "comic.bin"))
    }

    @Test
    fun supportedExtensionsAreAcceptedWhenMimeTypeIsGeneric() {
        assertTrue(isSupportedDocument("application/octet-stream", "book.pdf"))
        assertTrue(isSupportedDocument("application/zip", "novel.epub"))
        assertTrue(isSupportedDocument("application/zip", "comic.CBZ"))
    }

    @Test
    fun allSupportedFormatsAreAutoTrackable() {
        assertTrue(isAutoTrackable("application/vnd.comicbook+zip", "comic.cbz"))
        assertTrue(isAutoTrackable("application/x-cbz", "comic.bin"))
        assertTrue(isAutoTrackable("application/zip", "comic.CBZ"))
        assertTrue(isAutoTrackable("application/pdf", "book.pdf"))
        assertTrue(isAutoTrackable("application/epub+zip", "book.epub"))
        assertFalse(isAutoTrackable("application/octet-stream", "notes.txt"))
    }

    @Test
    fun cbzDetectionUsesMimeTypeAndExtensionFallback() {
        assertTrue(isCbzDocument("application/x-cbz", "comic.bin"))
        assertTrue(isCbzDocument("application/vnd.comicbook+zip", "comic.bin"))
        assertTrue(isCbzDocument("application/zip", "comic.CBZ"))
        assertFalse(isCbzDocument("application/pdf", "book.pdf"))
        assertFalse(isCbzDocument(null, "book.epub"))
    }

    @Test
    fun filenameFallbackRemovesExtensionAndHandlesMissingNames() {
        assertEquals("My Book", documentNameWithoutExtension("My Book.pdf"))
        assertEquals("README", documentNameWithoutExtension("README"))
        assertEquals("Unknown", documentNameWithoutExtension(null))
        assertEquals("Unknown", documentNameWithoutExtension(".pdf"))
    }

    @Test
    fun unsupportedMimeAndExtensionAreRejected() {
        assertFalse(isSupportedDocument("application/octet-stream", "notes.txt"))
        assertFalse(isSupportedDocument(null, null))
    }

    @Test
    fun childFolderPathJoinsAndNormalizesSegments() {
        assertEquals("Comics", childFolderPath("", "Comics"))
        assertEquals("Comics/Saga", childFolderPath("Comics", "Saga"))
        assertEquals("Comics/Saga", childFolderPath("Comics/", "/Saga/"))
        assertEquals("", childFolderPath("", null))
        assertEquals("Comics", childFolderPath(" /Comics/ ", " "))
    }
}
