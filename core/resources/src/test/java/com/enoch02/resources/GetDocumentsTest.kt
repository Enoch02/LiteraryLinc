package com.enoch02.resources

import com.enoch02.resources.workers.file_scan.util.DetectedDocumentFormat
import com.enoch02.resources.workers.file_scan.util.DetectionSource
import com.enoch02.resources.workers.file_scan.util.DocumentFormat
import com.enoch02.resources.workers.file_scan.util.childFolderPath
import com.enoch02.resources.workers.file_scan.util.detectDocumentFormat
import com.enoch02.resources.workers.file_scan.util.documentNameWithoutExtension
import com.enoch02.resources.workers.file_scan.util.isAutoTrackable
import com.enoch02.resources.workers.file_scan.util.isCbzDocument
import com.enoch02.resources.workers.file_scan.util.hasHiddenFolderSegment
import com.enoch02.resources.workers.file_scan.util.isCbrConversionCandidate
import com.enoch02.resources.workers.file_scan.util.isHiddenName
import com.enoch02.resources.workers.file_scan.util.isSupportedDocument
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class GetDocumentsTest {
    @Test
    fun cbrConversionCandidatesUseExtensionAndCbrMimeAliases() {
        assertTrue(isCbrConversionCandidate(null, "comic.cbr"))
        assertTrue(isCbrConversionCandidate("application/octet-stream", "comic.CBR"))
        assertTrue(isCbrConversionCandidate("application/x-rar-compressed", "comic.cbr"))
        assertTrue(isCbrConversionCandidate("application/x-cbr", "comic.bin"))
        assertTrue(isCbrConversionCandidate("application/vnd.comicbook-rar", null))
    }

    @Test
    fun cbrConversionDetectionRejectsConflictingMimeAndBareRar() {
        assertFalse(isCbrConversionCandidate("text/plain", "comic.cbr"))
        assertFalse(isCbrConversionCandidate("application/pdf", "comic.cbr"))
        assertFalse(isCbrConversionCandidate("application/x-rar-compressed", "archive.rar"))
        assertFalse(isCbrConversionCandidate(null, "comic.cbz"))
    }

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
        assertTrue(isSupportedDocument("application/x-zip-compressed", "novel.EPUB"))
        assertTrue(isSupportedDocument("application/zip", "comic.CBZ"))
    }

    @Test
    fun unsupportedExtensionsAreRejectedForGenericAndRarMimeTypes() {
        assertFalse(isSupportedDocument("application/zip", "archive.zip"))
        assertFalse(isSupportedDocument("application/x-rar-compressed", "archive.rar"))
        assertFalse(isSupportedDocument("application/x-rar-compressed", "comic.CBZ"))
        assertFalse(isSupportedDocument("application/x-rar-compressed", "book.pdf"))
        assertTrue(isCbrConversionCandidate("application/x-rar-compressed", "comic.cbr"))
    }

    @Test
    fun mimeTypesAreNormalizedAndAliasesAreAccepted() {
        assertTrue(isSupportedDocument(" Application/PDF ; charset=binary ", null))
        assertTrue(isSupportedDocument("\tapplication/epub+zip\n", "download"))
        assertTrue(isCbzDocument("Application/X-CBZ", "download"))
        assertTrue(isCbzDocument("Application/Vnd.ComicBook+Zip ; name=comic", "comic.bin"))
    }

    @Test
    fun mimeOnlyMatchesResolveWithoutFileExtensions() {
        assertEquals(
            DetectedDocumentFormat(DocumentFormat.PDF, DetectionSource.MIME_TYPE),
            detectDocumentFormat("application/pdf", null)
        )
        assertEquals(
            DetectedDocumentFormat(DocumentFormat.EPUB, DetectionSource.MIME_TYPE),
            detectDocumentFormat("application/epub+zip", "download")
        )
        assertEquals(
            DetectedDocumentFormat(DocumentFormat.CBZ, DetectionSource.MIME_TYPE),
            detectDocumentFormat("application/x-cbz", "comic.bin")
        )
        assertTrue(isSupportedDocument("application/pdf", "download"))
    }

    @Test
    fun specificMimeTypeIsAuthoritativeOverConflictingExtension() {
        assertEquals(
            DetectedDocumentFormat(DocumentFormat.PDF, DetectionSource.MIME_TYPE),
            detectDocumentFormat("application/pdf", "comic.cbz")
        )
        assertEquals(
            DetectedDocumentFormat(DocumentFormat.EPUB, DetectionSource.MIME_TYPE),
            detectDocumentFormat("application/epub+zip", "book.cbz")
        )
        assertFalse(isCbzDocument("application/pdf", "comic.cbz"))
        assertFalse(isCbzDocument("application/epub+zip", "comic.cbz"))
    }

    @Test
    fun specificUnsupportedMimeTypeDoesNotFallBackToExtension() {
        assertFalse(isSupportedDocument("text/plain", "book.pdf"))
        assertFalse(isCbzDocument("image/png", "comic.cbz"))
        assertNull(detectDocumentFormat("text/plain", "book.pdf"))
    }

    @Test
    fun extensionFallbackRecordsFileExtensionSource() {
        assertEquals(
            DetectedDocumentFormat(DocumentFormat.CBZ, DetectionSource.FILE_EXTENSION),
            detectDocumentFormat("application/zip", "comic.CBZ")
        )
        assertEquals(
            DetectedDocumentFormat(DocumentFormat.PDF, DetectionSource.FILE_EXTENSION),
            detectDocumentFormat(null, "book.Pdf")
        )
        assertNull(detectDocumentFormat(null, null))
    }

    @Test
    fun mimeOnlyMatchesResolveCanonicalStorageType() {
        assertEquals("CBZ", detectDocumentFormat("application/x-cbz", "comic.bin")?.format?.name)
        assertEquals("PDF", detectDocumentFormat("application/octet-stream", "book.PDF")?.format?.name)
        assertEquals(
            "EPUB",
            detectDocumentFormat("application/epub+zip", "download")?.format?.name
        )
    }

    @Test
    fun imageFolderFormatIsNeverDetectedFromFiles() {
        assertEquals("IMAGE_FOLDER", DocumentFormat.IMAGE_FOLDER.name)
        assertNull(detectDocumentFormat(null, "download"))
        assertNull(detectDocumentFormat("application/octet-stream", "folder"))
        assertFalse(isSupportedDocument(null, "folder"))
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
    fun dotPrefixedNamesAreHidden() {
        assertTrue(isHiddenName(".MoonReader"))
        assertTrue(isHiddenName(".Panels"))
        assertFalse(isHiddenName("MoonReader"))
        assertFalse(isHiddenName("file..name"))
        assertFalse(isHiddenName(null))
    }

    @Test
    fun hiddenFolderSegmentsAreDetectedInStoredPaths() {
        assertTrue(hasHiddenFolderSegment("Comics/Invincible/.Panels/thumbnails"))
        assertTrue(hasHiddenFolderSegment("Books/.MoonReader"))
        assertTrue(hasHiddenFolderSegment(".hidden"))
        assertFalse(hasHiddenFolderSegment("Comics/Absolute Wonder Woman/issue-001"))
        assertFalse(hasHiddenFolderSegment(""))
        assertFalse(hasHiddenFolderSegment("Books/my.folder/book.pdf"))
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
