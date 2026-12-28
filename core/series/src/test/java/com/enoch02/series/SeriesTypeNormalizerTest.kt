package com.enoch02.series

import com.enoch02.database.model.Book.Companion.BookType
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class SeriesTypeNormalizerTest {

    @Test
    fun sharedConcreteTypeIsUsedWithoutPrompting() {
        val resolution = SeriesTypeNormalizer.resolve(
            listOf(BookType.MANGA.strName, BookType.MANGA.strName)
        )

        assertEquals(BookType.MANGA.strName, resolution.defaultType)
        assertEquals(listOf(BookType.MANGA.strName), resolution.concreteTypes)
        assertFalse(resolution.hasConflict)
        assertTrue(resolution.hasSingleConcreteType)
        assertFalse(resolution.showTypeSelector)
    }

    @Test
    fun concreteTypeFillsAnyAndBlankEntries() {
        val resolution = SeriesTypeNormalizer.resolve(
            listOf(BookType.ANY.strName, BookType.NOVEL.strName, "")
        )

        assertEquals(BookType.NOVEL.strName, resolution.defaultType)
        assertTrue(resolution.hasSingleConcreteType)
        assertFalse(resolution.showTypeSelector)
    }

    @Test
    fun allAnyOrBlankDefaultsToAnyAndAllowsChoosing() {
        val resolution = SeriesTypeNormalizer.resolve(
            listOf(BookType.ANY.strName, "", "  ")
        )

        assertEquals(BookType.ANY.strName, resolution.defaultType)
        assertTrue(resolution.concreteTypes.isEmpty())
        assertTrue(resolution.showTypeSelector)
    }

    @Test
    fun conflictDefaultsToPreferredAnchorType() {
        val resolution = SeriesTypeNormalizer.resolve(
            types = listOf(BookType.MANGA.strName, BookType.NOVEL.strName),
            preferredType = BookType.NOVEL.strName
        )

        assertEquals(BookType.NOVEL.strName, resolution.defaultType)
        assertTrue(resolution.hasConflict)
        assertTrue(resolution.showTypeSelector)
    }

    @Test
    fun conflictWithoutPreferredUsesMostCommonType() {
        val resolution = SeriesTypeNormalizer.resolve(
            listOf(BookType.MANGA.strName, BookType.NOVEL.strName, BookType.NOVEL.strName)
        )

        assertEquals(BookType.NOVEL.strName, resolution.defaultType)
        assertTrue(resolution.hasConflict)
    }

    @Test
    fun conflictWithAnyPreferredFallsBackToMostCommonType() {
        val resolution = SeriesTypeNormalizer.resolve(
            types = listOf(BookType.MANGA.strName, BookType.COMIC.strName),
            preferredType = BookType.ANY.strName
        )

        assertEquals(BookType.MANGA.strName, resolution.defaultType)
    }

    @Test
    fun mostCommonTieUsesFirstOccurrence() {
        val resolution = SeriesTypeNormalizer.resolve(
            listOf(BookType.COMIC.strName, BookType.MANGA.strName)
        )

        assertEquals(BookType.COMIC.strName, resolution.defaultType)
    }

    @Test
    fun normalizesKnownTypeCaseAndTreatsAnyCaseInsensitively() {
        val resolution = SeriesTypeNormalizer.resolve(
            listOf("manga", "any", "novel")
        )

        assertEquals(BookType.MANGA.strName, resolution.defaultType)
        assertEquals(
            listOf(BookType.MANGA.strName, BookType.NOVEL.strName),
            resolution.concreteTypes
        )
    }
}
