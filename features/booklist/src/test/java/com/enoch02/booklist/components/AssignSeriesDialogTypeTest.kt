package com.enoch02.booklist.components

import com.enoch02.database.model.Book.Companion.BookType
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class AssignSeriesDialogTypeTest {

    @Test
    fun hidesSelectorAndAppliesSingleConcreteType() {
        val selection = resolveAssignSeriesTypeSelection(
            selectedBookTypes = listOf(BookType.MANGA.strName, BookType.ANY.strName),
            seriesName = "Saga"
        )

        assertFalse(selection.resolution.showTypeSelector)
        assertEquals(BookType.MANGA.strName, selection.bookType)
    }

    @Test
    fun showsSelectorForConflictAndDefaultsToMostCommonOrFirstSelectedType() {
        val selection = resolveAssignSeriesTypeSelection(
            selectedBookTypes = listOf(
                BookType.COMIC.strName,
                BookType.MANGA.strName,
                BookType.MANGA.strName
            ),
            seriesName = "Saga"
        )

        assertTrue(selection.resolution.showTypeSelector)
        assertEquals(BookType.MANGA.strName, selection.bookType)
    }

    @Test
    fun conflictTieUsesFirstSelectedType() {
        val selection = resolveAssignSeriesTypeSelection(
            selectedBookTypes = listOf(BookType.COMIC.strName, BookType.MANGA.strName),
            seriesName = "Saga"
        )

        assertTrue(selection.resolution.showTypeSelector)
        assertEquals(BookType.COMIC.strName, selection.bookType)
    }

    @Test
    fun explicitChoiceOverridesConflictDefault() {
        val selection = resolveAssignSeriesTypeSelection(
            selectedBookTypes = listOf(BookType.COMIC.strName, BookType.MANGA.strName),
            seriesName = "Saga",
            selectedType = BookType.NOVEL.strName
        )

        assertTrue(selection.resolution.showTypeSelector)
        assertEquals(BookType.NOVEL.strName, selection.bookType)
    }

    @Test
    fun allAnyShowsSelectorAndAllowsChoice() {
        val selection = resolveAssignSeriesTypeSelection(
            selectedBookTypes = listOf(BookType.ANY.strName, BookType.ANY.strName),
            seriesName = "Saga",
            selectedType = BookType.NOVEL.strName
        )

        assertTrue(selection.resolution.showTypeSelector)
        assertEquals(BookType.NOVEL.strName, selection.bookType)
    }

    @Test
    fun blankSeriesNameDoesNotAssignABookType() {
        val selection = resolveAssignSeriesTypeSelection(
            selectedBookTypes = listOf(BookType.COMIC.strName, BookType.MANGA.strName),
            seriesName = "   ",
            selectedType = BookType.NOVEL.strName
        )

        assertNull(selection.bookType)
    }
}
