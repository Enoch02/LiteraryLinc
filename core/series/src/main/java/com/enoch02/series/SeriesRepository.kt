package com.enoch02.series

import com.enoch02.database.dao.BookDao
import com.enoch02.database.model.Book
import com.enoch02.database.model.LLDocument
import javax.inject.Inject
import javax.inject.Singleton
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map

/**
 * Central entry point for series grouping across the booklist and reader.
 *
 * Feature view models provide their filtered/sorted item flows. All grouping rules and
 * series detail resolution stay in this module.
 */
@Singleton
class SeriesRepository @Inject constructor(
    private val bookDao: BookDao
) {
    /** Groups [books] by persisted series values. */
    fun groupBooks(books: List<Book>): SeriesGrouping<Book> =
        SeriesGrouper.groupBooks(books)

    /** Groups [documents] by persisted series values. */
    fun groupDocuments(documents: List<LLDocument>): SeriesGrouping<LLDocument> =
        SeriesGrouper.groupDocuments(documents)

    /** Maps [books] to grouped series. */
    fun observeGroupedBooks(
        books: Flow<List<Book>>
    ): Flow<SeriesGrouping<Book>> = books.map { items ->
        groupBooks(items)
    }

    /** Maps [documents] to grouped series. */
    fun observeGroupedDocuments(
        documents: Flow<List<LLDocument>>
    ): Flow<SeriesGrouping<LLDocument>> = documents.map { items ->
        groupDocuments(items)
    }

    /** Emits the book series group for the normalized [seriesKey]. */
    fun observeBookSeriesDetail(seriesKey: String): Flow<SeriesGroup<Book>?> =
        bookDao.getBooks().map { books ->
            SeriesGrouper.bookSeriesDetail(books, seriesKey)
        }
}
