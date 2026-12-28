package com.enoch02.viewer.model

import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class ComicInfoLoadPolicyTest {

    @Test
    fun detectsCbzFromDocumentTypeMimeOrUri() {
        assertTrue(isComicDocumentForMetadata("CBZ", null, null, null))
        assertTrue(isComicDocumentForMetadata(" cbz ", null, null, null))
        assertTrue(isComicDocumentForMetadata(null, "application/x-cbz", null, null))
        assertTrue(isComicDocumentForMetadata(null, "application/vnd.comicbook+zip; name=x", null, null))
        assertTrue(isComicDocumentForMetadata(null, null, "content://docs/123", "Saga.CBZ"))
        assertTrue(isComicDocumentForMetadata(null, null, "file:///tmp/Comic.cbz?foo=bar", null))
    }

    @Test
    fun rejectsNonCbzDocuments() {
        assertFalse(isComicDocumentForMetadata("PDF", "application/pdf", "file:///book.pdf", "book.pdf"))
        assertFalse(isComicDocumentForMetadata("EPUB", null, "content://docs/1", "book.epub"))
        assertFalse(isComicDocumentForMetadata("IMAGE_FOLDER", null, "content://docs/1", "folder"))
        assertFalse(isComicDocumentForMetadata(null, "application/octet-stream", "content://docs/1", "book.cbz.bak"))
    }

    @Test
    fun onlyLoadsOnceWhenIdle() {
        assertTrue(shouldLoadComicInfo(isComicDocument = true, state = ComicInfoLoadState.IDLE))
        assertFalse(shouldLoadComicInfo(isComicDocument = true, state = ComicInfoLoadState.LOADING))
        assertFalse(shouldLoadComicInfo(isComicDocument = true, state = ComicInfoLoadState.LOADED))
        assertFalse(shouldLoadComicInfo(isComicDocument = false, state = ComicInfoLoadState.IDLE))
    }
}
