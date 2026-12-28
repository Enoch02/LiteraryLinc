package com.enoch02.series

import com.enoch02.database.model.Book
import com.enoch02.database.model.Book.Companion.BookType
import com.enoch02.database.model.LLDocument
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class SeriesGroupingTest {

    @Test
    fun normalizesSeriesNames() {
        assertEquals("saga deluxe", normalizeSeriesName("  Saga   DELUXE  "))
        assertEquals("slam dunk", normalizeSeriesName("  Slam-Dunk!!  "))
        assertEquals("cafe society", normalizeSeriesName("Café Society"))
        assertEquals("the sandman preludes and nocturnes", normalizeSeriesName("The Sandman: Preludes and Nocturnes"))
        assertEquals("", normalizeSeriesName("   "))
    }

    @Test
    fun groupsSimilarExplicitSeriesNames() {
        val items = listOf(
            item("1", "Sandman 1", seriesName = "The Sandman: Preludes and Nocturnes", seriesEntry = 1),
            item("2", "Sandman 2", seriesName = "the sandman - preludes and nocturnes", seriesEntry = 2)
        )

        val group = groupSeriesItems(items, TestItem::metadata, TestItem::progress).groups.single()

        assertEquals("the sandman preludes and nocturnes", group.normalizedName)
        assertEquals(listOf("1", "2"), group.items.map { it.id })
    }

    @Test
    fun keepsSimilarButDistinctExplicitSeriesSeparate() {
        val items = listOf(
            item("1", "Slam Dunk 1", seriesName = "Slam Dunk", seriesEntry = 1),
            item("2", "Slam Dunk 2", seriesName = "Slam Dunk", seriesEntry = 2),
            item("3", "Slam Dunk Deluxe 1", seriesName = "Slam Dunk Deluxe", seriesEntry = 1),
            item("4", "Slam Dunk Deluxe 2", seriesName = "Slam Dunk Deluxe", seriesEntry = 2)
        )

        val result = groupSeriesItems(items, TestItem::metadata, TestItem::progress)

        assertEquals(
            setOf("Slam Dunk", "Slam Dunk Deluxe"),
            result.groups.map { it.name }.toSet()
        )
    }

    @Test
    fun groupsExplicitSeriesAndCombinesProgress() {
        val items = listOf(
            item("1", "Saga 2", seriesName = "Saga", seriesEntry = 2),
            item("2", "Saga 1", seriesName = "  SAGA  ", seriesEntry = 1, done = true),
            item("3", "Standalone")
        )

        val result = groupSeriesItems(items, TestItem::metadata, TestItem::progress)

        assertEquals(1, result.groups.size)
        val group = result.groups.single()
        assertEquals("saga", group.normalizedName)
        assertEquals("SAGA", group.name)
        assertEquals(listOf("2", "1"), group.items.map { it.id })
        assertEquals(1, group.progress.completedItems)
        assertEquals(2, group.progress.totalItems)
        assertEquals(0.5f, group.progress.fraction, 0.001f)
        assertEquals(listOf("3"), result.ungrouped.map { it.id })
    }

    @Test
    fun keepsSinglePersistedSeriesEntryUngrouped() {
        val items = listOf(item("1", "Saga", seriesName = "Saga", seriesEntry = 1))

        val result = groupSeriesItems(items, TestItem::metadata, TestItem::progress)

        assertTrue(result.groups.isEmpty())
        assertEquals(listOf("1"), result.ungrouped.map { it.id })
    }

    @Test
    fun calculatesCompletedEntryFraction() {
        val progress = calculateSeriesProgress(
            listOf(
                SeriesProgressItem(isCompleted = true),
                SeriesProgressItem(isCompleted = false)
            )
        )

        assertEquals(0.5f, progress.fraction, 0.001f)
        assertEquals(1, progress.completedItems)
        assertEquals(2, progress.totalItems)
    }

    @Test
    fun emptyProgressIsZero() {
        val progress = calculateSeriesProgress(emptyList())

        assertEquals(0f, progress.fraction, 0f)
        assertEquals(0, progress.completedItems)
        assertEquals(0, progress.totalItems)
    }

    @Test
    fun allCompletedEntriesProgressIsOne() {
        val progress = calculateSeriesProgress(
            listOf(
                SeriesProgressItem(isCompleted = true),
                SeriesProgressItem(isCompleted = true)
            )
        )

        assertEquals(1f, progress.fraction, 0f)
    }

    @Test
    fun doesNotGroupWithoutPersistedSeriesValues() {
        val items = listOf(
            item("1", "Saga Vol. 1", itemType = "CBZ"),
            item("2", "Saga Vol. 2", itemType = "CBZ"),
            item("3", "Other", seriesName = "Other", seriesEntry = 1, itemType = "CBZ"),
            item("4", "Loose Item", itemType = "PDF")
        )

        val result = groupSeriesItems(
            items = items,
            metadata = TestItem::metadata,
            progress = TestItem::progress
        )

        assertTrue(result.groups.isEmpty())
        assertEquals(setOf("1", "2", "3", "4"), result.ungrouped.map { it.id }.toSet())
    }

    @Test
    fun displayNameIsDeterministicForVariantPersistedNames() {
        val variantA = item("1", "Slam Dunk 1", seriesName = "Slam-Dunk", seriesEntry = 1)
        val variantB = item("2", "Slam Dunk 2", seriesName = "slam dunk", seriesEntry = 2)
        val variantC = item("3", "Slam Dunk 3", seriesName = "Slam-Dunk", seriesEntry = 3)

        val forward = groupSeriesItems(
            listOf(variantA, variantB, variantC),
            TestItem::metadata,
            TestItem::progress
        )
        val reverse = groupSeriesItems(
            listOf(variantC, variantB, variantA),
            TestItem::metadata,
            TestItem::progress
        )

        assertEquals("Slam-Dunk", forward.groups.single().name)
        assertEquals(forward.groups.single().name, reverse.groups.single().name)
    }

    @Test
    fun bookMapperUsesStatusForCompletion() {
        val completed = Book(title = "Complete", status = Book.Companion.BookStatus.COMPLETED.strName)
        val progress = completed.toSeriesProgressItem()

        assertTrue(progress.isCompleted)
    }

    @Test
    fun bookMapperUsesChapterCompletionForManga() {
        val partial = Book(
            title = "Manga",
            type = BookType.MANGA.strName,
            chaptersRead = 3,
            totalChapters = 10,
            pagesRead = 30,
            pageCount = 100
        )
        assertFalse(partial.toSeriesProgressItem().isCompleted)

        val complete = partial.copy(chaptersRead = 10)
        assertTrue(complete.toSeriesProgressItem().isCompleted)
    }

    @Test
    fun bookMapperFallsBackToVolumesThenPagesForCompletion() {
        val volumes = Book(
            title = "Comic",
            type = BookType.COMIC.strName,
            volumesRead = 2,
            totalVolumes = 5,
            pagesRead = 20,
            pageCount = 100
        )
        assertFalse(volumes.toSeriesProgressItem().isCompleted)
        assertTrue(volumes.copy(volumesRead = 5).toSeriesProgressItem().isCompleted)

        val pages = Book(
            title = "Novel",
            type = BookType.NOVEL.strName,
            pagesRead = 40,
            pageCount = 100
        )
        assertFalse(pages.toSeriesProgressItem().isCompleted)
        assertTrue(pages.copy(pagesRead = 100).toSeriesProgressItem().isCompleted)
    }

    @Test
    fun documentMapperUsesReadFlagOrLastPage() {
        val document = LLDocument(
            id = "doc-1",
            contentUri = null,
            name = "Document",
            pages = 100,
            currentPage = 50,
            lastRead = null,
            type = "PDF"
        )
        assertFalse(document.toSeriesProgressItem().isCompleted)
        assertTrue(document.copy(currentPage = 100).toSeriesProgressItem().isCompleted)
        assertTrue(document.copy(currentPage = 0, isRead = true).toSeriesProgressItem().isCompleted)
    }

    @Test
    fun groupedMangaCompletionUsesChapters() {
        val progress = calculateSeriesProgress(
            listOf(
                Book(
                    title = "Manga 1",
                    type = BookType.MANGA.strName,
                    chaptersRead = 5,
                    totalChapters = 10
                ).toSeriesProgressItem(),
                Book(
                    title = "Manga 2",
                    type = BookType.MANGA.strName,
                    chaptersRead = 10,
                    totalChapters = 10
                ).toSeriesProgressItem()
            )
        )

        assertEquals(1, progress.completedItems)
        assertEquals(2, progress.totalItems)
        assertEquals(0.5f, progress.fraction, 0.001f)
    }

    private fun item(
        id: String,
        title: String,
        seriesName: String = "",
        seriesEntry: Int? = null,
        sourceFolder: String = "",
        itemType: String = "CBZ",
        done: Boolean = false
    ) = TestItem(id, title, seriesName, seriesEntry, sourceFolder, itemType, done)
}

private data class TestItem(
    val id: String,
    val title: String,
    val seriesName: String = "",
    val seriesEntry: Int? = null,
    val sourceFolder: String = "",
    val itemType: String = "CBZ",
    val done: Boolean = false
) {
    fun metadata(): SeriesItemMetadata = SeriesItemMetadata(
        title = title,
        seriesName = seriesName,
        seriesEntry = seriesEntry,
        sourceFolder = sourceFolder,
        itemType = itemType
    )

    fun progress(): SeriesProgressItem = SeriesProgressItem(isCompleted = done)
}
