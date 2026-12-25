package com.enoch02.series

import com.enoch02.database.dao.BookDao
import com.enoch02.database.dao.DocumentDao
import com.enoch02.database.model.Book
import com.enoch02.database.model.LLDocument
import javax.inject.Inject
import javax.inject.Singleton
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.map

/**
 * Central entry point for series grouping across the booklist and reader.
 *
 * Feature view models provide their filtered/sorted item flows and choose a [SeriesGroupingPolicy].
 * All grouping rules, suggestion generation, and book series writes stay in this module.
 */
@Singleton
class SeriesRepository @Inject constructor(
    private val bookDao: BookDao,
    private val documentDao: DocumentDao
) {
    /** Groups [books] by series using [policy]. */
    fun groupBooks(
        books: List<Book>,
        policy: SeriesGroupingPolicy
    ): SeriesGrouping<Book> = SeriesGrouper.groupBooks(books, policy)

    /** Groups [documents] by series using [policy]. */
    fun groupDocuments(
        documents: List<LLDocument>,
        policy: SeriesGroupingPolicy
    ): SeriesGrouping<LLDocument> = SeriesGrouper.groupDocuments(documents, policy)

    /** Maps [books] to grouped series using [policy]. */
    fun observeGroupedBooks(
        books: Flow<List<Book>>,
        policy: SeriesGroupingPolicy
    ): Flow<SeriesGrouping<Book>> = books.map { items ->
        groupBooks(items, policy)
    }

    /** Maps [documents] to grouped series using [policy]. */
    fun observeGroupedDocuments(
        documents: Flow<List<LLDocument>>,
        policy: SeriesGroupingPolicy
    ): Flow<SeriesGrouping<LLDocument>> = documents.map { items ->
        groupDocuments(items, policy)
    }

    /**
     * Emits series suggestions for [books] without a series name.
     *
     * Document source folders are joined by the book's linked document id.
     */
    fun observeBookSuggestions(
        books: Flow<List<Book>>
    ): Flow<List<SeriesSuggestion<Book>>> =
        combine(books, documentDao.getDocuments()) { filteredBooks, documents ->
            SeriesGrouper.suggestBooks(filteredBooks, documents)
        }

    /** Emits the books from [books] that have no explicit series. */
    fun observeUngroupedBooks(books: Flow<List<Book>>): Flow<List<Book>> =
        books.map(SeriesGrouper::ungroupedBooks)

    /** Emits the book series group for the normalized [seriesKey]. */
    fun observeBookSeriesDetail(seriesKey: String): Flow<SeriesGroup<Book>?> =
        bookDao.getBooks().map { books ->
            SeriesGrouper.bookSeriesDetail(books, seriesKey)
        }

    /**
     * Writes [seriesName] and optional volume numbers to the selected [assignments].
     *
     * Assignments map a book id to its series volume. Blank names and empty maps are ignored.
     */
    suspend fun applyBookSeriesAssignments(
        seriesName: String,
        assignments: Map<Int, Int?>
    ) {
        val trimmedName = seriesName.trim()
        if (trimmedName.isEmpty() || assignments.isEmpty()) return

        assignments.forEach { (bookId, volume) ->
            bookDao.updateBookSeries(bookId, trimmedName, volume)
        }
    }
}
