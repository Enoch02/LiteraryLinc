package com.enoch02.series

import com.enoch02.database.model.Book
import com.enoch02.database.model.LLDocument

interface SeriesItemAdapter<T> {
    fun metadata(item: T, sourceFolder: String = ""): SeriesItemMetadata
    fun progress(item: T): SeriesProgressItem
}

object BookSeriesAdapter : SeriesItemAdapter<Book> {
    override fun metadata(item: Book, sourceFolder: String): SeriesItemMetadata =
        item.toSeriesMetadata(sourceFolder = sourceFolder)

    override fun progress(item: Book): SeriesProgressItem = item.toSeriesProgressItem()
}

object DocumentSeriesAdapter : SeriesItemAdapter<LLDocument> {
    override fun metadata(item: LLDocument, sourceFolder: String): SeriesItemMetadata =
        item.toSeriesMetadata()

    override fun progress(item: LLDocument): SeriesProgressItem = item.toSeriesProgressItem()
}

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

fun <T> suggestSeriesGroups(
    items: List<T>,
    adapter: SeriesItemAdapter<T>
): List<SeriesSuggestion<T>> = suggestSeriesGroups(items, adapter::metadata)
