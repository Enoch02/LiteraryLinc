package com.enoch02.resources

import com.enoch02.resources.workers.file_scan.util.isSupportedDocument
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
    fun unsupportedMimeAndExtensionAreRejected() {
        assertFalse(isSupportedDocument("application/octet-stream", "notes.txt"))
        assertFalse(isSupportedDocument(null, null))
    }
}
