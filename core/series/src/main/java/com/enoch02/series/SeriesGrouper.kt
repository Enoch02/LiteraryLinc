package com.enoch02.series

import com.enoch02.database.model.Book
import com.enoch02.database.model.LLDocument

/**
 * Pure series-grouping operations shared by the booklist and reader.
 *
 * The operations in this object do not access storage, so they can be tested directly and reused
 * by [SeriesRepository].
 */
object SeriesGrouper {
    /** Groups [books] by persisted series values. */
    fun groupBooks(books: List<Book>): SeriesGrouping<Book> =
        groupSeriesItems(books, BookSeriesAdapter)

    /** Groups [documents] by persisted series values. */
    fun groupDocuments(documents: List<LLDocument>): SeriesGrouping<LLDocument> =
        groupSeriesItems(documents, DocumentSeriesAdapter)

    /**
     * Resolves the book series group identified by [seriesKey].
     *
     * [seriesKey] is the normalized series name used by [SeriesGroup.normalizedName].
     */
    fun bookSeriesDetail(
        books: List<Book>,
        seriesKey: String
    ): SeriesGroup<Book>? {
        val matchingBooks = books.filter { book ->
            normalizeSeriesName(book.seriesName) == seriesKey
        }

        return groupBooks(matchingBooks).groups.firstOrNull()
    }
}
