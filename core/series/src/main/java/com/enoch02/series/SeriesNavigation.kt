package com.enoch02.series

import com.enoch02.database.model.LLDocument

object SeriesNavigation {
    /**
     * Returns the document immediately after [current] in its series.
     *
     * Series membership uses the same normalized series name as grouping, and ordering uses the
     * same series entry and title rules. Returns null when [current] has no series or is last.
     */
    fun nextDocument(
        current: LLDocument,
        documents: List<LLDocument>
    ): LLDocument? {
        val seriesKey = normalizeSeriesName(current.seriesName)
        if (seriesKey.isEmpty()) {
            return null
        }

        val sortedDocuments = documents
            .asSequence()
            .filter { document ->
                document.id != current.id &&
                    normalizeSeriesName(document.seriesName) == seriesKey
            }
            .map { document -> document to document.toSeriesMetadata() }
            .toList()
            .plus(current to current.toSeriesMetadata())
            .sortedWith(seriesItemComparator())

        val currentIndex = sortedDocuments.indexOfFirst { (document, _) ->
            document.id == current.id
        }
        if (currentIndex == -1) return null

        return sortedDocuments.getOrNull(currentIndex + 1)?.first
    }
}
