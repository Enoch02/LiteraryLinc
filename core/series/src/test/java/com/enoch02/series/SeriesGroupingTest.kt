package com.enoch02.series

import com.enoch02.database.model.Book
import com.enoch02.database.model.Book.Companion.BookType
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
            item("1", "Sandman 1", seriesName = "The Sandman: Preludes and Nocturnes", seriesVolume = 1),
            item("2", "Sandman 2", seriesName = "the sandman - preludes and nocturnes", seriesVolume = 2)
        )

        val group = groupSeriesItems(items, TestItem::metadata, TestItem::progress).groups.single()

        assertEquals("the sandman preludes and nocturnes", group.normalizedName)
        assertEquals(listOf("1", "2"), group.items.map { it.id })
    }

    @Test
    fun keepsSimilarButDistinctExplicitSeriesSeparate() {
        val items = listOf(
            item("1", "Slam Dunk 1", seriesName = "Slam Dunk", seriesVolume = 1),
            item("2", "Slam Dunk 2", seriesName = "Slam Dunk", seriesVolume = 2),
            item("3", "Slam Dunk Deluxe 1", seriesName = "Slam Dunk Deluxe", seriesVolume = 1),
            item("4", "Slam Dunk Deluxe 2", seriesName = "Slam Dunk Deluxe", seriesVolume = 2)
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
            item("1", "Saga 2", seriesName = "Saga", seriesVolume = 2, read = 50, total = 100),
            item("2", "Saga 1", seriesName = "  SAGA  ", seriesVolume = 1, read = 100, total = 100, done = true),
            item("3", "Standalone", read = 10, total = 20)
        )

        val result = groupSeriesItems(items, TestItem::metadata, TestItem::progress)

        assertEquals(1, result.groups.size)
        val group = result.groups.single()
        assertEquals("saga", group.normalizedName)
        assertEquals("SAGA", group.name)
        assertEquals(listOf("2", "1"), group.items.map { it.id })
        assertEquals(150, group.progress.read)
        assertEquals(200, group.progress.total)
        assertEquals(1, group.progress.completedItems)
        assertEquals(2, group.progress.totalItems)
        assertEquals(0.75f, group.progress.fraction, 0.001f)
        assertEquals(listOf("3"), result.ungrouped.map { it.id })
    }

    @Test
    fun keepsSinglePersistedSeriesEntryUngrouped() {
        val items = listOf(item("1", "Saga", seriesName = "Saga", seriesVolume = 1))

        val result = groupSeriesItems(items, TestItem::metadata, TestItem::progress)

        assertTrue(result.groups.isEmpty())
        assertEquals(listOf("1"), result.ungrouped.map { it.id })
    }

    @Test
    fun progressFallsBackToCompletedItemsWhenPageCountsAreMissing() {
        val progress = calculateSeriesProgress(
            listOf(
                SeriesProgressItem(read = 0, total = 0, isCompleted = true),
                SeriesProgressItem(read = 0, total = 0, isCompleted = false)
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
        assertEquals(0, progress.totalItems)
        assertEquals(0, progress.read)
    }

    @Test
    fun clampsPageProgressToOne() {
        val progress = calculateSeriesProgress(
            listOf(SeriesProgressItem(read = 150, total = 100, isCompleted = true))
        )

        assertEquals(1f, progress.fraction, 0f)
    }

    @Test
    fun suggestsSeriesFromTitleVolumeMarkers() {
        val items = listOf(
            item("1", "Saga Vol. 2"),
            item("2", "Saga vol 1"),
            item("3", "Solo Vol. 1"),
            item("4", "Explicit Vol. 2", seriesName = "Explicit"),
            item("5", "Explicit Vol. 1", seriesName = "Explicit")
        )

        val suggestions = suggestSeriesGroups(items, TestItem::metadata)

        assertEquals(1, suggestions.size)
        val suggestion = suggestions.single()
        assertEquals("saga", suggestion.normalizedName)
        assertEquals("Saga", suggestion.name)
        assertEquals(listOf("2", "1"), suggestion.items.map { it.item.id })
        assertEquals(listOf(1, 2), suggestion.items.map { it.seriesVolume })
    }

    @Test
    fun suggestsSeriesFromNumberAndVMarkers() {
        val items = listOf(
            item("1", "Saga #3"),
            item("2", "Saga v4"),
            item("3", "Saga Volume 5")
        )

        val suggestion = suggestSeriesGroups(items, TestItem::metadata).single()

        assertEquals("saga", suggestion.normalizedName)
        assertEquals(listOf(3, 4, 5), suggestion.items.map { it.seriesVolume })
    }

    @Test
    fun suggestsFolderGroupForSupportedFormats() {
        val items = listOf(
            item("1", "001", sourceFolder = "Comics/Saga", itemType = "CBZ"),
            item("2", "002", sourceFolder = "Comics/Saga", itemType = "CBZ"),
            item("3", "001", sourceFolder = "Comics/Saga", itemType = "PDF"),
            item("4", "002", sourceFolder = "Comics/Saga", itemType = "PDF")
        )

        val suggestions = suggestSeriesGroups(items, TestItem::metadata)

        assertEquals(1, suggestions.size)
        assertEquals("Saga", suggestions.single().name)
        assertEquals(
            setOf("1", "2", "3", "4"),
            suggestions.single().items.map { it.item.id }.toSet()
        )
    }

    @Test
    fun folderSuggestionRequiresAtLeastTwoItems() {
        val items = listOf(
            item("1", "001", sourceFolder = "Comics/Saga", itemType = "CBZ")
        )

        assertTrue(suggestSeriesGroups(items, TestItem::metadata).isEmpty())
    }

    @Test
    fun rootFolderItemsAreNotSuggestedAsSeries() {
        val items = listOf(
            item("1", "random_comic", sourceFolder = "Books", itemType = "CBZ"),
            item("2", "book1", sourceFolder = "Books", itemType = "PDF"),
            item("3", "book2", sourceFolder = "Books", itemType = "PDF"),
            item("4", "book3", sourceFolder = "Books", itemType = "EPUB")
        )

        assertTrue(suggestSeriesGroups(items, TestItem::metadata).isEmpty())
    }

    @Test
    fun suggestsSeriesForImageFoldersInNestedSubfolders() {
        val items = listOf(
            item(
                "1",
                "Absolute Wonder Woman 001",
                sourceFolder = "LiteraryLinc/Absolute Wonder Woman/Absolute Wonder Woman 001",
                itemType = "IMAGE_FOLDER"
            ),
            item(
                "2",
                "Absolute Wonder Woman 002",
                sourceFolder = "LiteraryLinc/Absolute Wonder Woman/Absolute Wonder Woman 002",
                itemType = "IMAGE_FOLDER"
            )
        )

        val suggestion = suggestSeriesGroups(items, TestItem::metadata).single()

        assertEquals("Absolute Wonder Woman", suggestion.name)
        assertEquals(setOf("1", "2"), suggestion.items.map { it.item.id }.toSet())
    }

    @Test
    fun imageFoldersInRootFolderAreNotSuggestedAsSeries() {
        val items = listOf(
            item("1", "Issue 1", sourceFolder = "LiteraryLinc/Issue 1", itemType = "IMAGE_FOLDER"),
            item("2", "Issue 2", sourceFolder = "LiteraryLinc/Issue 2", itemType = "IMAGE_FOLDER")
        )

        assertTrue(suggestSeriesGroups(items, TestItem::metadata).isEmpty())
    }

    @Test
    fun imageFolderTypeIsCaseInsensitiveForGrouping() {
        val items = listOf(
            item("1", "Issue 1", sourceFolder = "Root/Saga/Issue 1", itemType = "image_folder"),
            item("2", "Issue 2", sourceFolder = "Root/Saga/Issue 2", itemType = "Image_Folder")
        )

        val suggestion = suggestSeriesGroups(items, TestItem::metadata).single()

        assertEquals("Saga", suggestion.name)
    }

    @Test
    fun suggestsFolderSeriesOnlyForItemsInSubfolders() {
        val items = listOf(
            item("1", "book1", sourceFolder = "Books", itemType = "PDF"),
            item("2", "book2", sourceFolder = "Books", itemType = "PDF"),
            item("3", "Saga 1", sourceFolder = "Books/Saga", itemType = "PDF"),
            item("4", "Saga 2", sourceFolder = "Books/Saga", itemType = "PDF")
        )

        val suggestions = suggestSeriesGroups(items, TestItem::metadata)

        assertEquals(1, suggestions.size)
        assertEquals("Saga", suggestions.single().name)
        assertEquals(setOf("3", "4"), suggestions.single().items.map { it.item.id }.toSet())
    }

    @Test
    fun suggestsSeriesFromBareIssueNumbers() {
        val items = listOf(
            item("1", "Absolute Wonder Woman 001"),
            item("2", "Absolute Wonder Woman 002")
        )

        val suggestion = suggestSeriesGroups(items, TestItem::metadata).single()

        assertEquals("absolute wonder woman", suggestion.normalizedName)
        assertEquals("Absolute Wonder Woman", suggestion.name)
        assertEquals(listOf("1", "2"), suggestion.items.map { it.item.id })
        assertEquals(listOf(1, 2), suggestion.items.map { it.seriesVolume })
    }

    @Test
    fun suggestsSeriesFromBareIssueNumbersWithReleaseTags() {
        val items = listOf(
            item("1", "Absolute Wonder Woman 001 (2024) (Digital) (Pyrate-DCP)"),
            item("2", "Absolute Wonder Woman 002 (2025) (Digital) (Pyrate-DCP)")
        )

        val suggestion = suggestSeriesGroups(items, TestItem::metadata).single()

        assertEquals("absolute wonder woman", suggestion.normalizedName)
        assertEquals("Absolute Wonder Woman", suggestion.name)
        assertEquals(listOf(1, 2), suggestion.items.map { it.seriesVolume })
    }

    @Test
    fun doesNotTreatFourDigitYearAsBareIssueNumber() {
        val items = listOf(
            item("1", "The Sandman 2024"),
            item("2", "The Sandman 2025")
        )

        assertTrue(suggestSeriesGroups(items, TestItem::metadata).isEmpty())
    }

    @Test
    fun mergesTitleAndFolderSuggestionsWithSameNormalizedName() {
        val items = listOf(
            item("1", "Saga Vol. 1", sourceFolder = "Comics/Saga", itemType = "CBZ"),
            item("2", "002", sourceFolder = "Comics/Saga", itemType = "CBZ")
        )

        val suggestion = suggestSeriesGroups(items, TestItem::metadata).single()

        assertEquals("saga", suggestion.normalizedName)
        assertEquals(setOf("1", "2"), suggestion.items.map { it.item.id }.toSet())
    }

    @Test
    fun mergesTitleAndFolderSuggestionsWithSimilarNames() {
        val items = listOf(
            item("1", "Slam-Dunk Vol. 1", sourceFolder = "Comics/Slam Dunk", itemType = "CBZ"),
            item("2", "002", sourceFolder = "Comics/Slam Dunk", itemType = "CBZ")
        )

        val suggestion = suggestSeriesGroups(items, TestItem::metadata).single()

        assertEquals("slam dunk", suggestion.normalizedName)
        assertEquals(setOf("1", "2"), suggestion.items.map { it.item.id }.toSet())
    }

    @Test
    fun doesNotGroupWithoutPersistedSeriesValues() {
        val items = listOf(
            item("1", "Saga Vol. 1", itemType = "CBZ"),
            item("2", "Saga Vol. 2", itemType = "CBZ"),
            item("3", "Other", seriesName = "Other", seriesVolume = 1, itemType = "CBZ"),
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
        val variantA = item("1", "Slam Dunk 1", seriesName = "Slam-Dunk", seriesVolume = 1)
        val variantB = item("2", "Slam Dunk 2", seriesName = "slam dunk", seriesVolume = 2)
        val variantC = item("3", "Slam Dunk 3", seriesName = "Slam-Dunk", seriesVolume = 3)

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
    fun bookMapperUsesChapterProgressForManga() {
        val book = Book(
            title = "Manga",
            type = BookType.MANGA.strName,
            chaptersRead = 3,
            totalChapters = 10,
            pagesRead = 30,
            pageCount = 100
        )

        val progress = book.toSeriesProgressItem()

        assertEquals(3, progress.read)
        assertEquals(10, progress.total)
        assertFalse(progress.isCompleted)
    }

    @Test
    fun bookMapperFallsBackToVolumesThenPages() {
        val volumes = Book(
            title = "Comic",
            type = BookType.COMIC.strName,
            volumesRead = 2,
            totalVolumes = 5,
            pagesRead = 20,
            pageCount = 100
        ).toSeriesProgressItem()
        assertEquals(2, volumes.read)
        assertEquals(5, volumes.total)

        val pages = Book(
            title = "Novel",
            type = BookType.NOVEL.strName,
            pagesRead = 40,
            pageCount = 100
        ).toSeriesProgressItem()
        assertEquals(40, pages.read)
        assertEquals(100, pages.total)
    }

    @Test
    fun groupedMangaProgressUsesChapters() {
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

        assertEquals(15, progress.read)
        assertEquals(20, progress.total)
        assertEquals(0.75f, progress.fraction, 0.001f)
    }

    private fun item(
        id: String,
        title: String,
        seriesName: String = "",
        seriesVolume: Int? = null,
        sourceFolder: String = "",
        itemType: String = "CBZ",
        read: Int = 0,
        total: Int = 0,
        done: Boolean = false
    ) = TestItem(id, title, seriesName, seriesVolume, sourceFolder, itemType, read, total, done)
}

private data class TestItem(
    val id: String,
    val title: String,
    val seriesName: String = "",
    val seriesVolume: Int? = null,
    val sourceFolder: String = "",
    val itemType: String = "CBZ",
    val read: Int = 0,
    val total: Int = 0,
    val done: Boolean = false
) {
    fun metadata(): SeriesItemMetadata = SeriesItemMetadata(
        title = title,
        seriesName = seriesName,
        seriesVolume = seriesVolume,
        sourceFolder = sourceFolder,
        itemType = itemType
    )

    fun progress(): SeriesProgressItem = SeriesProgressItem(
        read = read,
        total = total,
        isCompleted = done
    )
}
