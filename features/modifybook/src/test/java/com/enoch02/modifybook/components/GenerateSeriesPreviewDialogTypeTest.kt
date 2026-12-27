package com.enoch02.modifybook.components

import com.enoch02.database.model.Book.Companion.BookType
import com.enoch02.series.GeneratedSeriesItem
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class GenerateSeriesPreviewDialogTypeTest {

    @Test
    fun hidesSelectorAndAppliesSingleConcreteType() {
        val selection = resolveGeneratedSeriesTypeSelection(
            includedItems = listOf(
                item(1, BookType.MANGA.strName, isCurrentBook = true),
                item(2, BookType.ANY.strName)
            )
        )

        assertFalse(selection.resolution.showTypeSelector)
        assertEquals(BookType.MANGA.strName, selection.bookType)
    }

    @Test
    fun showsSelectorForConflictAndDefaultsToAnchorType() {
        val selection = resolveGeneratedSeriesTypeSelection(
            includedItems = listOf(
                item(1, BookType.NOVEL.strName, isCurrentBook = true),
                item(2, BookType.MANGA.strName)
            )
        )

        assertTrue(selection.resolution.showTypeSelector)
        assertEquals(BookType.NOVEL.strName, selection.bookType)
    }

    @Test
    fun explicitChoiceOverridesConflictDefault() {
        val selection = resolveGeneratedSeriesTypeSelection(
            includedItems = listOf(
                item(1, BookType.NOVEL.strName, isCurrentBook = true),
                item(2, BookType.MANGA.strName)
            ),
            selectedType = BookType.COMIC.strName
        )

        assertTrue(selection.resolution.showTypeSelector)
        assertEquals(BookType.COMIC.strName, selection.bookType)
    }

    @Test
    fun showsSelectorWhenAllIncludedTypesAreAnyAndAllowsChoice() {
        val selection = resolveGeneratedSeriesTypeSelection(
            includedItems = listOf(
                item(1, BookType.ANY.strName, isCurrentBook = true),
                item(2, "")
            ),
            selectedType = BookType.NOVEL.strName
        )

        assertTrue(selection.resolution.showTypeSelector)
        assertEquals(BookType.NOVEL.strName, selection.bookType)
    }

    @Test
    fun ignoresPreviousChoiceOnceIncludedItemsShareOneConcreteType() {
        val selection = resolveGeneratedSeriesTypeSelection(
            includedItems = listOf(
                item(1, BookType.MANGA.strName, isCurrentBook = true)
            ),
            selectedType = BookType.NOVEL.strName
        )

        assertFalse(selection.resolution.showTypeSelector)
        assertEquals(BookType.MANGA.strName, selection.bookType)
    }

    @Test
    fun allAnyDefaultsToAnyWithSelectorVisible() {
        val selection = resolveGeneratedSeriesTypeSelection(
            includedItems = listOf(
                item(1, BookType.ANY.strName, isCurrentBook = true)
            )
        )

        assertTrue(selection.resolution.showTypeSelector)
        assertEquals(BookType.ANY.strName, selection.bookType)
    }

    private fun item(
        bookId: Int,
        bookType: String,
        isCurrentBook: Boolean = false
    ) = GeneratedSeriesItem(
        bookId = bookId,
        title = "Saga Vol $bookId",
        author = "",
        entry = bookId,
        bookType = bookType,
        isCurrentBook = isCurrentBook
    )
}
