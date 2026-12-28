package com.enoch02.booklist

import com.enoch02.database.model.Book
import com.enoch02.database.sync.ManualSeriesAssignment
import com.enoch02.resources.extensions.naturalCompare

object SeriesAssignmentPlanner {
    fun plan(
        books: List<Book>,
        seriesName: String,
        sequential: Boolean,
        startingEntry: Int = 1,
        bookType: String? = null
    ): List<ManualSeriesAssignment> {
        val normalizedName = seriesName.trim()
        val orderedBooks = books
            .filter { it.id != null }
            .sortedWith(
                Comparator { first, second ->
                    val titleComparison = first.title.naturalCompare(second.title)
                    if (titleComparison != 0) {
                        titleComparison
                    } else {
                        first.id!!.compareTo(second.id!!)
                    }
                }
            )

        if (sequential) {
            require(startingEntry >= 0) { "Starting entry must be non-negative" }
            require(
                orderedBooks.isEmpty() ||
                    startingEntry.toLong() + orderedBooks.lastIndex <= Int.MAX_VALUE
            ) { "Starting entry is too large for the selected books" }
        }

        return orderedBooks.mapIndexed { index, book ->
            val entry = when {
                normalizedName.isBlank() -> null
                sequential -> startingEntry + index
                else -> book.seriesEntry
            }
            ManualSeriesAssignment(
                bookId = book.id!!,
                seriesName = normalizedName,
                seriesEntry = entry,
                bookType = bookType?.takeIf { normalizedName.isNotBlank() && it.isNotBlank() }
            )
        }
    }
}
