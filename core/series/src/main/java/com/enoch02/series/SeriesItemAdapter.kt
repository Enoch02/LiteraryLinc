package com.enoch02.series

import com.enoch02.database.model.Book
import com.enoch02.database.model.LLDocument

/**
 * Maps a library item into the metadata and progress values used for series grouping.
 *
 * [sourceFolder] lets callers provide folder context for items that do not store it themselves,
 * such as books linked to a document.
 */
interface SeriesItemAdapter<T> {
    /** Returns the series metadata for [item]. */
    fun metadata(item: T, sourceFolder: String = ""): SeriesItemMetadata

    /** Returns reading progress for [item]. */
    fun progress(item: T): SeriesProgressItem
}

/** Adapts [Book] entries for shared series grouping. */
object BookSeriesAdapter : SeriesItemAdapter<Book> {
    override fun metadata(item: Book, sourceFolder: String): SeriesItemMetadata =
        item.toSeriesMetadata(sourceFolder = sourceFolder)

    override fun progress(item: Book): SeriesProgressItem = item.toSeriesProgressItem()
}

/** Adapts [LLDocument] entries for shared series grouping. */
object DocumentSeriesAdapter : SeriesItemAdapter<LLDocument> {
    override fun metadata(item: LLDocument, sourceFolder: String): SeriesItemMetadata =
        item.toSeriesMetadata()

    override fun progress(item: LLDocument): SeriesProgressItem = item.toSeriesProgressItem()
}

/**
 * Groups [items] by series using [adapter].
 *
 * When [includeFallbackSuggestions] is true, ungrouped items are also grouped using title and
 * folder heuristics.
 */
fun <T> groupSeriesItems(
    items: List<T>,
    adapter: SeriesItemAdapter<T>,
    includeFallbackSuggestions: Boolean = false
): SeriesGrouping<T> = groupSeriesItems(
    items = items,
    metadata = adapter::metadata,
    progress = adapter::progress,
    includeFallbackSuggestions = includeFallbackSuggestions
)

/** Finds series suggestions for ungrouped [items] using [adapter]. */
fun <T> suggestSeriesGroups(
    items: List<T>,
    adapter: SeriesItemAdapter<T>
): List<SeriesSuggestion<T>> = suggestSeriesGroups(items, adapter::metadata)
