package com.enoch02.viewer.model

import com.enoch02.resources.mupdf.model.Item
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class ChapterProgressTest {
    private fun item(title: String, page: Int) = Item(title = title, page = page)

    @Test
    fun `archive extensions are recognized regardless of case or leading dot`() {
        assertTrue(ChapterProgress.isArchiveType("CBZ"))
        assertTrue(ChapterProgress.isArchiveType("cbz"))
        assertFalse(ChapterProgress.isArchiveType(".CBR"))
        assertFalse(ChapterProgress.isArchiveType(" cb7 "))
        assertFalse(ChapterProgress.isArchiveType("CBT"))
        assertTrue(ChapterProgress.isArchiveType("IMAGE_FOLDER"))
        assertTrue(ChapterProgress.isArchiveType("image_folder"))
        assertFalse(ChapterProgress.isArchiveType("PDF"))
        assertFalse(ChapterProgress.isArchiveType("EPUB"))
        assertFalse(ChapterProgress.isArchiveType(null))
        assertFalse(ChapterProgress.isArchiveType(""))
    }

    @Test
    fun `chapter starts sort and deduplicate valid outline pages`() {
        val items = listOf(
            item("Chapter 2", 10),
            item("Chapter 1", 0),
            item("Chapter 2 again", 10),
            item("Invalid negative", -1),
            item("Past end", 30),
            item("Chapter 3", 20),
        )

        assertEquals(
            listOf(0, 10, 20),
            ChapterProgress.chapterStartPages(items, pageCount = 30),
        )
    }

    @Test
    fun `chapter starts are empty for invalid page counts or empty outline`() {
        assertEquals(emptyList<Int>(), ChapterProgress.chapterStartPages(listOf(item("Chapter 1", 0)), 0))
        assertEquals(emptyList<Int>(), ChapterProgress.chapterStartPages(emptyList(), 10))
        assertEquals(emptyList<Int>(), ChapterProgress.chapterStartPages(listOf(item("Out of range", 10)), 10))
    }

    @Test
    fun `archive documents use single chapter plan even when outline exists`() {
        assertEquals(
            listOf(0),
            ChapterProgress.chapterStartsForDocument(
                documentType = "CBZ",
                topLevelItems = listOf(item("Chapter 1", 0), item("Chapter 2", 10)),
                pageCount = 20,
            ),
        )
    }

    @Test
    fun `pdf and epub documents use outline chapters or no plan`() {
        assertEquals(
            listOf(0, 10),
            ChapterProgress.chapterStartsForDocument(
                documentType = "EPUB",
                topLevelItems = listOf(item("Chapter 1", 0), item("Chapter 2", 10)),
                pageCount = 20,
            ),
        )
        assertEquals(
            emptyList<Int>(),
            ChapterProgress.chapterStartsForDocument(
                documentType = "PDF",
                topLevelItems = emptyList(),
                pageCount = 20,
            ),
        )
    }

    @Test
    fun `chapter counts at start page except the last chapter counts at last page`() {
        val chapters = listOf(0, 10, 20)
        val pageCount = 30

        assertEquals(1, ChapterProgress.chaptersRead(chapters, pagerIndex = 0, pageCount = pageCount))
        assertEquals(1, ChapterProgress.chaptersRead(chapters, pagerIndex = 9, pageCount = pageCount))
        assertEquals(2, ChapterProgress.chaptersRead(chapters, pagerIndex = 10, pageCount = pageCount))
        assertEquals(2, ChapterProgress.chaptersRead(chapters, pagerIndex = 19, pageCount = pageCount))
        assertEquals(2, ChapterProgress.chaptersRead(chapters, pagerIndex = 20, pageCount = pageCount))
        assertEquals(2, ChapterProgress.chaptersRead(chapters, pagerIndex = 28, pageCount = pageCount))
        assertEquals(3, ChapterProgress.chaptersRead(chapters, pagerIndex = 29, pageCount = pageCount))
    }

    @Test
    fun `pages before the first chapter start count zero chapters`() {
        val chapters = listOf(5, 10)

        assertEquals(0, ChapterProgress.chaptersRead(chapters, pagerIndex = 0, pageCount = 20))
        assertEquals(0, ChapterProgress.chaptersRead(chapters, pagerIndex = 4, pageCount = 20))
        assertEquals(1, ChapterProgress.chaptersRead(chapters, pagerIndex = 5, pageCount = 20))
        assertEquals(1, ChapterProgress.chaptersRead(chapters, pagerIndex = 10, pageCount = 20))
        assertEquals(2, ChapterProgress.chaptersRead(chapters, pagerIndex = 19, pageCount = 20))
    }

    @Test
    fun `single chapter document only completes on the last page`() {
        val chapters = listOf(0)

        assertEquals(0, ChapterProgress.chaptersRead(chapters, pagerIndex = 0, pageCount = 10))
        assertEquals(0, ChapterProgress.chaptersRead(chapters, pagerIndex = 8, pageCount = 10))
        assertEquals(1, ChapterProgress.chaptersRead(chapters, pagerIndex = 9, pageCount = 10))
        assertEquals(1, ChapterProgress.chaptersRead(chapters, pagerIndex = 0, pageCount = 1))
    }

    @Test
    fun `chapter calculation handles empty or invalid input`() {
        assertEquals(0, ChapterProgress.chaptersRead(emptyList(), pagerIndex = 0, pageCount = 10))
        assertEquals(0, ChapterProgress.chaptersRead(listOf(0), pagerIndex = 0, pageCount = 0))
        assertEquals(1, ChapterProgress.chaptersRead(listOf(0, 5), pagerIndex = -5, pageCount = 10))
        assertEquals(2, ChapterProgress.chaptersRead(listOf(0, 5, 5), pagerIndex = 99, pageCount = 10))
    }

    @Test
    fun `merge fills total when missing and preserves existing total`() {
        assertEquals(
            ChapterProgressUpdate(chaptersRead = 3, totalChapters = 10),
            ChapterProgress.merge(
                existingChaptersRead = 0,
                existingTotalChapters = 0,
                detectedChapters = 10,
                derivedChaptersRead = 3,
            ),
        )
        assertEquals(
            ChapterProgressUpdate(chaptersRead = 10, totalChapters = 12),
            ChapterProgress.merge(
                existingChaptersRead = 2,
                existingTotalChapters = 12,
                detectedChapters = 10,
                derivedChaptersRead = 10,
            ),
        )
    }

    @Test
    fun `merge keeps progress monotonic and caps derived value by total`() {
        assertEquals(
            ChapterProgressUpdate(chaptersRead = 8, totalChapters = 10),
            ChapterProgress.merge(
                existingChaptersRead = 8,
                existingTotalChapters = 0,
                detectedChapters = 10,
                derivedChaptersRead = 3,
            ),
        )
        assertEquals(
            ChapterProgressUpdate(chaptersRead = 5, totalChapters = 5),
            ChapterProgress.merge(
                existingChaptersRead = 1,
                existingTotalChapters = 5,
                detectedChapters = 10,
                derivedChaptersRead = 7,
            ),
        )
        assertEquals(
            ChapterProgressUpdate(chaptersRead = 7, totalChapters = 5),
            ChapterProgress.merge(
                existingChaptersRead = 7,
                existingTotalChapters = 5,
                detectedChapters = 10,
                derivedChaptersRead = 3,
            ),
        )
    }

    @Test
    fun `merge leaves values unchanged when no chapters are detected`() {
        assertEquals(
            ChapterProgressUpdate(chaptersRead = 4, totalChapters = 6),
            ChapterProgress.merge(
                existingChaptersRead = 4,
                existingTotalChapters = 6,
                detectedChapters = 0,
                derivedChaptersRead = 5,
            ),
        )
    }
}
