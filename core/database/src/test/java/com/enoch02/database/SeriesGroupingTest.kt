package com.enoch02.database

import com.enoch02.database.model.Book
import com.enoch02.database.model.SeriesItemMetadata
import com.enoch02.database.model.SeriesProgressItem
import com.enoch02.database.model.calculateSeriesProgress
import com.enoch02.database.model.groupSeriesItems
import com.enoch02.database.model.normalizeSeriesName
import com.enoch02.database.model.suggestSeriesGroups
import com.enoch02.database.model.toSeriesProgressItem
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class SeriesGroupingTest {

    @Test
    fun normalizesSeriesNames() {
        assertEquals("saga deluxe", normalizeSeriesName("  Saga   DELUXE  "))
        assertEquals("", normalizeSeriesName("   "))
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
        assertEquals(150, group.progress.pagesRead)
        assertEquals(200, group.progress.pageCount)
        assertEquals(1, group.progress.completedItems)
        assertEquals(2, group.progress.totalItems)
        assertEquals(0.75f, group.progress.fraction, 0.001f)
        assertEquals(listOf("3"), result.ungrouped.map { it.id })
    }

    @Test
    fun keepsSingleExplicitSeriesEntryGrouped() {
        val items = listOf(item("1", "Saga", seriesName = "Saga", seriesVolume = 1))

        val result = groupSeriesItems(items, TestItem::metadata, TestItem::progress)

        assertEquals(1, result.groups.size)
        assertEquals("Saga", result.groups.single().name)
        assertTrue(result.ungrouped.isEmpty())
    }

    @Test
    fun progressFallsBackToCompletedItemsWhenPageCountsAreMissing() {
        val progress = calculateSeriesProgress(
            listOf(
                SeriesProgressItem(pagesRead = 0, pageCount = 0, isCompleted = true),
                SeriesProgressItem(pagesRead = 0, pageCount = 0, isCompleted = false)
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
        assertEquals(0, progress.pagesRead)
    }

    @Test
    fun clampsPageProgressToOne() {
        val progress = calculateSeriesProgress(
            listOf(SeriesProgressItem(pagesRead = 150, pageCount = 100, isCompleted = true))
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
    fun suggestsFolderGroupForComicFormatsOnly() {
        val items = listOf(
            item("1", "001", sourceFolder = "Comics/Saga", itemType = "CBZ"),
            item("2", "002", sourceFolder = "Comics/Saga", itemType = "CBZ"),
            item("3", "001", sourceFolder = "Comics/Saga", itemType = "PDF"),
            item("4", "002", sourceFolder = "Comics/Saga", itemType = "PDF")
        )

        val suggestions = suggestSeriesGroups(items, TestItem::metadata)

        assertEquals(1, suggestions.size)
        assertEquals("Saga", suggestions.single().name)
        assertEquals(setOf("1", "2"), suggestions.single().items.map { it.item.id }.toSet())
    }

    @Test
    fun folderSuggestionRequiresAtLeastTwoItems() {
        val items = listOf(
            item("1", "001", sourceFolder = "Comics/Saga", itemType = "CBZ")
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
    fun includeFallbackSuggestionsGroupsUngroupedItems() {
        val items = listOf(
            item("1", "Saga Vol. 1", itemType = "CBZ"),
            item("2", "Saga Vol. 2", itemType = "CBZ"),
            item("3", "Other", seriesName = "Other", seriesVolume = 1, itemType = "CBZ"),
            item("4", "Loose Item", itemType = "PDF")
        )

        val result = groupSeriesItems(
            items = items,
            metadata = TestItem::metadata,
            progress = TestItem::progress,
            includeFallbackSuggestions = true
        )

        assertEquals(2, result.groups.size)
        assertEquals(setOf("Saga", "Other"), result.groups.map { it.name }.toSet())
        assertEquals(listOf("4"), result.ungrouped.map { it.id })
    }

    @Test
    fun bookMapperUsesStatusForCompletion() {
        val completed = Book(title = "Complete", status = Book.Companion.BookStatus.COMPLETED.strName)
        val progress = completed.toSeriesProgressItem()

        assertTrue(progress.isCompleted)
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
        pagesRead = read,
        pageCount = total,
        isCompleted = done
    )
}
