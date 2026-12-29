package com.enoch02.series

import com.enoch02.database.model.Book

data class SeriesTypeConflict(
    val seriesName: String,
    val bookType: String,
    val conflictingBookIds: List<Int>
)

/**
 * Finds books in the same series that need the edited concrete book type applied.
 * Unspecified siblings (ANY or blank) conflict with a concrete target type so they receive it too.
 */
object SeriesTypeConflictDetector {
    fun find(
        targetBookId: Int,
        seriesName: String,
        bookType: String,
        allBooks: List<Book>
    ): SeriesTypeConflict? {
        val seriesKey = normalizeSeriesName(seriesName)
        if (seriesKey.isEmpty()) return null
        val targetType = SeriesTypeNormalizer.normalizeType(bookType) ?: return null

        val conflictingIds = allBooks.mapNotNull { book ->
            val id = book.id ?: return@mapNotNull null
            if (id == targetBookId) return@mapNotNull null
            if (normalizeSeriesName(book.seriesName) != seriesKey) return@mapNotNull null

            val siblingType = SeriesTypeNormalizer.normalizeType(book.type)
            if (siblingType != targetType) id else null
        }

        if (conflictingIds.isEmpty()) return null

        return SeriesTypeConflict(
            seriesName = seriesName.trim(),
            bookType = bookType.trim(),
            conflictingBookIds = conflictingIds
        )
    }
}
