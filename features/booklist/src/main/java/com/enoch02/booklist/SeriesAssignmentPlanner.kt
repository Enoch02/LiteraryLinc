package com.enoch02.booklist

import com.enoch02.database.model.Book
import com.enoch02.database.sync.ManualSeriesAssignment
import com.enoch02.resources.extensions.naturalCompare

object SeriesAssignmentPlanner {
    fun plan(
        books: List<Book>,
        seriesName: String,
        sequential: Boolean,
        startingVolume: Int = 1
    ): List<ManualSeriesAssignment> {
        if (sequential) {
            require(startingVolume >= 0) { "Starting volume must be non-negative" }
        }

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

        return orderedBooks.mapIndexed { index, book ->
            val volume = when {
                normalizedName.isBlank() -> null
                sequential -> startingVolume + index
                else -> book.seriesVolume
            }
            ManualSeriesAssignment(
                bookId = book.id!!,
                seriesName = normalizedName,
                seriesVolume = volume
            )
        }
    }
}
