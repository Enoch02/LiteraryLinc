package com.enoch02.database

import com.enoch02.database.model.Book
import com.enoch02.database.model.Book.Companion.BookType
import com.enoch02.database.model.ProgressMetric
import com.enoch02.database.model.chaptersTrackable
import com.enoch02.database.model.chaptersVisible
import com.enoch02.database.model.pagesVisible
import com.enoch02.database.model.primaryProgress
import com.enoch02.database.model.volumesVisible
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class BookProgressTest {
    private fun book(
        type: BookType,
        pagesRead: Int = 0,
        pageCount: Int = 0,
        volumesRead: Int = 0,
        totalVolumes: Int = 0,
        chaptersRead: Int = 0,
        totalChapters: Int = 0,
    ) = Book(
        title = "Test",
        type = type.strName,
        pagesRead = pagesRead,
        pageCount = pageCount,
        volumesRead = volumesRead,
        totalVolumes = totalVolumes,
        chaptersRead = chaptersRead,
        totalChapters = totalChapters,
    )

    @Test
    fun mangaComicAndLightNovelHidePagesAndShowChaptersAndVolumes() {
        listOf(BookType.MANGA, BookType.COMIC, BookType.LN).forEach { type ->
            assertFalse(pagesVisible(type.strName))
            assertTrue(volumesVisible(type.strName))
            assertTrue(chaptersVisible(type.strName))
        }
    }

    @Test
    fun novelShowsPagesOnlyWhileNonFictionAlsoShowsChapters() {
        assertTrue(pagesVisible(BookType.NOVEL.strName))
        assertFalse(volumesVisible(BookType.NOVEL.strName))
        assertFalse(chaptersVisible(BookType.NOVEL.strName))

        assertTrue(pagesVisible(BookType.NON_FICTION.strName))
        assertFalse(volumesVisible(BookType.NON_FICTION.strName))
        assertTrue(chaptersVisible(BookType.NON_FICTION.strName))
    }

    @Test
    fun nonFictionChaptersAreVisibleAndTrackable() {
        listOf(BookType.MANGA, BookType.COMIC, BookType.LN, BookType.ANY, BookType.NON_FICTION).forEach { type ->
            assertTrue(chaptersTrackable(type.strName))
            assertTrue(chaptersVisible(type.strName))
        }
        assertFalse(chaptersTrackable(BookType.NOVEL.strName))
        assertFalse(chaptersVisible(BookType.NOVEL.strName))
    }

    @Test
    fun anyAndUnknownTypesShowAllFields() {
        listOf(BookType.ANY.strName, "", "Unknown").forEach { type ->
            assertTrue(pagesVisible(type))
            assertTrue(volumesVisible(type))
            assertTrue(chaptersVisible(type))
        }
    }

    @Test
    fun mangaPrefersChapterProgress() {
        val progress = book(
            type = BookType.MANGA,
            pagesRead = 50,
            pageCount = 100,
            volumesRead = 1,
            totalVolumes = 2,
            chaptersRead = 3,
            totalChapters = 10,
        ).primaryProgress()

        assertEquals(ProgressMetric.CHAPTERS, progress.metric)
        assertEquals(3, progress.read)
        assertEquals(10, progress.total)
        assertEquals(0.3f, progress.fraction, 0.001f)
    }

    @Test
    fun mangaFallsBackToVolumesThenPages() {
        val volumeProgress = book(
            type = BookType.COMIC,
            volumesRead = 2,
            totalVolumes = 5,
            pagesRead = 20,
            pageCount = 100,
        ).primaryProgress()

        assertEquals(ProgressMetric.VOLUMES, volumeProgress.metric)
        assertEquals(2, volumeProgress.read)
        assertEquals(5, volumeProgress.total)

        val pageProgress = book(
            type = BookType.LN,
            pagesRead = 40,
            pageCount = 100,
        ).primaryProgress()

        assertEquals(ProgressMetric.PAGES, pageProgress.metric)
        assertEquals(40, pageProgress.read)
        assertEquals(100, pageProgress.total)
    }

    @Test
    fun mangaWithoutProgressDefaultsToChapters() {
        val progress = book(type = BookType.MANGA).primaryProgress()

        assertEquals(ProgressMetric.CHAPTERS, progress.metric)
        assertFalse(progress.hasProgress)
        assertFalse(progress.isComplete)
        assertEquals(0f, progress.fraction, 0f)
    }

    @Test
    fun novelAndNonFictionAlwaysUsePageProgress() {
        listOf(BookType.NOVEL, BookType.NON_FICTION).forEach { type ->
            val progress = book(
                type = type,
                pagesRead = 25,
                pageCount = 100,
                chaptersRead = 9,
                totalChapters = 10,
            ).primaryProgress()

            assertEquals(ProgressMetric.PAGES, progress.metric)
            assertEquals(25, progress.read)
            assertEquals(100, progress.total)
        }
    }

    @Test
    fun anyPrefersPagesThenChaptersThenVolumes() {
        val pageProgress = book(
            type = BookType.ANY,
            pagesRead = 10,
            pageCount = 20,
            chaptersRead = 5,
            totalChapters = 10,
        ).primaryProgress()
        assertEquals(ProgressMetric.PAGES, pageProgress.metric)

        val chapterProgress = book(
            type = BookType.ANY,
            chaptersRead = 5,
            totalChapters = 10,
            volumesRead = 1,
            totalVolumes = 2,
        ).primaryProgress()
        assertEquals(ProgressMetric.CHAPTERS, chapterProgress.metric)

        val volumeProgress = book(
            type = BookType.ANY,
            volumesRead = 1,
            totalVolumes = 2,
        ).primaryProgress()
        assertEquals(ProgressMetric.VOLUMES, volumeProgress.metric)
    }

    @Test
    fun progressCompletionAndClamping() {
        val complete = book(
            type = BookType.MANGA,
            chaptersRead = 10,
            totalChapters = 10,
        ).primaryProgress()
        assertTrue(complete.isComplete)
        assertEquals(1f, complete.fraction, 0f)

        val overRead = book(
            type = BookType.NOVEL,
            pagesRead = 150,
            pageCount = 100,
        ).primaryProgress()
        assertTrue(overRead.isComplete)
        assertEquals(1f, overRead.fraction, 0f)
    }
}
