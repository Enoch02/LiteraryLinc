package com.enoch02.series

import com.enoch02.database.model.Book

data class SeriesTypeConflict(
    val seriesName: String,
    val bookType: String,
    val conflictingBookIds: List<Int>
)

/** Finds books in the same series whose concrete book type differs from the edited value. */
object SeriesTypeConflictDetector {
    fun find(
        targetBookId: Int,
        seriesName: String,
        bookType: String,
        allBooks: List<Book>
    ): SeriesTypeConflict? {
        val seriesKey = normalizeSeriesName(seriesName)
        if (seriesKey.isEmpty()) return null

        val conflictingIds = allBooks.mapNotNull { book ->
            val id = book.id ?: return@mapNotNull null
            if (id == targetBookId) return@mapNotNull null
            if (normalizeSeriesName(book.seriesName) != seriesKey) return@mapNotNull null

            val resolution = SeriesTypeNormalizer.resolve(listOf(bookType, book.type))
            if (resolution.hasConflict) id else null
        }

        if (conflictingIds.isEmpty()) return null

        return SeriesTypeConflict(
            seriesName = seriesName.trim(),
            bookType = bookType.trim(),
            conflictingBookIds = conflictingIds
        )
    }
}
