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
    /** Groups [books] by series according to [policy]. */
    fun groupBooks(
        books: List<Book>,
        policy: SeriesGroupingPolicy = SeriesGroupingPolicy.EXACT_ONLY
    ): SeriesGrouping<Book> = groupSeriesItems(
        items = books,
        adapter = BookSeriesAdapter,
        includeFallbackSuggestions = policy.includeFallbackSuggestions
    )

    /** Groups [documents] by series according to [policy]. */
    fun groupDocuments(
        documents: List<LLDocument>,
        policy: SeriesGroupingPolicy = SeriesGroupingPolicy.AUTO_FALLBACK
    ): SeriesGrouping<LLDocument> = groupSeriesItems(
        items = documents,
        adapter = DocumentSeriesAdapter,
        includeFallbackSuggestions = policy.includeFallbackSuggestions
    )

    /**
     * Builds grouping suggestions for [books] that have no explicit series.
     *
     * Linked [documents] supply the source folder for each book when one is available.
     */
    fun suggestBooks(
        books: List<Book>,
        documents: List<LLDocument>
    ): List<SeriesSuggestion<Book>> {
        val folderByDocumentId = documents.associate { it.id to it.sourceFolder }
        val ungroupedBooks = ungroupedBooks(books)

        return suggestSeriesGroups(ungroupedBooks) { book ->
            val sourceFolder = book.documentMd5
                ?.let(folderByDocumentId::get)
                .orEmpty()
            BookSeriesAdapter.metadata(book, sourceFolder = sourceFolder)
        }
    }

    /** Returns the [books] that do not have an explicit series name. */
    fun ungroupedBooks(books: List<Book>): List<Book> =
        books.filter { it.seriesName.isBlank() }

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
