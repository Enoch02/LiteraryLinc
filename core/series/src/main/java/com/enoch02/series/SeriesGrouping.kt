package com.enoch02.series

import com.enoch02.database.model.Book
import com.enoch02.database.model.LLDocument
import com.enoch02.database.model.primaryProgress
import java.text.Normalizer
import java.util.Locale

data class SeriesItemMetadata(
    val title: String,
    val seriesName: String = "",
    val seriesVolume: Int? = null,
    val sourceFolder: String = "",
    val itemType: String = ""
)

data class SeriesProgressItem(
    val read: Int,
    val total: Int,
    val isCompleted: Boolean
)

data class SeriesProgress(
    val read: Int,
    val total: Int,
    val completedItems: Int,
    val totalItems: Int,
    val fraction: Float
)

data class SeriesGroup<T>(
    val normalizedName: String,
    val name: String,
    val items: List<T>,
    val progress: SeriesProgress
)

data class SeriesGrouping<T>(
    val groups: List<SeriesGroup<T>>,
    val ungrouped: List<T>
)

private val whitespacePattern = Regex("\\s+")
private val combiningMarksPattern = Regex("\\p{M}+")
private val apostrophePattern = Regex("['’]")
private val nonAlphanumericPattern = Regex("[^\\p{L}\\p{N}]+")

/**
 * Builds the comparison key used to group series names.
 *
 * Case, whitespace, punctuation, and diacritics are ignored so variants such as
 * "The Sandman: Preludes" and "The Sandman - Preludes" share one series key.
 */
fun canonicalSeriesKey(name: String): String {
    val decomposed = Normalizer.normalize(name, Normalizer.Form.NFKD)
    val withoutDiacritics = decomposed.replace(combiningMarksPattern, "")
    val withoutApostrophes = withoutDiacritics.replace(apostrophePattern, "")

    return withoutApostrophes
        .lowercase(Locale.ROOT)
        .replace(nonAlphanumericPattern, " ")
        .trim()
}

fun normalizeSeriesName(name: String): String = canonicalSeriesKey(name)

fun calculateSeriesProgress(items: List<SeriesProgressItem>): SeriesProgress {
    val totalItems = items.size
    val completedItems = items.count { it.isCompleted }
    val read = items.sumOf { it.read.coerceAtLeast(0) }
    val total = items.sumOf { it.total.coerceAtLeast(0) }

    val fraction = when {
        total > 0 -> (read.toFloat() / total.toFloat()).coerceIn(0f, 1f)
        totalItems > 0 -> completedItems.toFloat() / totalItems.toFloat()
        else -> 0f
    }

    return SeriesProgress(
        read = read,
        total = total,
        completedItems = completedItems,
        totalItems = totalItems,
        fraction = fraction
    )
}

/**
 * Groups items using persisted series values only.
 *
 * Single-item series are returned as ungrouped, and display names are selected
 * independently of input order.
 */
fun <T> groupSeriesItems(
    items: List<T>,
    metadata: (T) -> SeriesItemMetadata,
    progress: (T) -> SeriesProgressItem
): SeriesGrouping<T> {
    val groupedItems = linkedMapOf<String, MutableList<Pair<T, SeriesItemMetadata>>>()
    val ungrouped = mutableListOf<T>()

    items.forEach { item ->
        val itemMetadata = metadata(item)
        val normalizedName = normalizeSeriesName(itemMetadata.seriesName)
        if (normalizedName.isEmpty()) {
            ungrouped += item
        } else {
            groupedItems.getOrPut(normalizedName) { mutableListOf() }
                .add(item to itemMetadata)
        }
    }

    val groups = groupedItems.mapNotNull { (normalizedName, entries) ->
        if (entries.size < 2) {
            entries.forEach { (item, _) -> ungrouped += item }
            return@mapNotNull null
        }

        val sortedEntries = entries.sortedWith(seriesItemComparator())
        val displayName = selectDisplayName(sortedEntries, normalizedName)

        SeriesGroup(
            normalizedName = normalizedName,
            name = displayName,
            items = sortedEntries.map { it.first },
            progress = calculateSeriesProgress(sortedEntries.map { progress(it.first) })
        )
    }.sortedWith(
        compareBy<SeriesGroup<T>> { it.name.lowercase(Locale.ROOT) }
            .thenBy { it.normalizedName }
    )

    return SeriesGrouping(groups = groups, ungrouped = ungrouped)
}

private fun <T> selectDisplayName(
    entries: List<Pair<T, SeriesItemMetadata>>,
    normalizedName: String
): String {
    val candidateNames = entries
        .mapNotNull { (_, metadata) ->
            metadata.seriesName.trim().replace(whitespacePattern, " ")
                .takeIf { it.isNotEmpty() }
        }
    if (candidateNames.isEmpty()) return normalizedName

    return candidateNames
        .groupingBy { it }
        .eachCount()
        .entries
        .sortedWith(
            compareByDescending<Map.Entry<String, Int>> { it.value }
                .thenBy { it.key.lowercase(Locale.ROOT) }
                .thenBy { it.key }
        )
        .first()
        .key
}

private fun <T> seriesItemComparator(): Comparator<Pair<T, SeriesItemMetadata>> =
    compareBy<Pair<T, SeriesItemMetadata>> { it.second.seriesVolume ?: Int.MAX_VALUE }
        .thenBy { it.second.title.lowercase(Locale.ROOT) }

fun Book.toSeriesMetadata(sourceFolder: String = ""): SeriesItemMetadata =
    SeriesItemMetadata(
        title = title,
        seriesName = seriesName,
        seriesVolume = seriesVolume,
        sourceFolder = sourceFolder,
        itemType = type
    )

fun Book.toSeriesProgressItem(): SeriesProgressItem {
    val progress = primaryProgress()
    return SeriesProgressItem(
        read = progress.read,
        total = progress.total,
        isCompleted = status == Book.Companion.BookStatus.COMPLETED.strName ||
                progress.isComplete
    )
}

fun LLDocument.toSeriesMetadata(): SeriesItemMetadata =
    SeriesItemMetadata(
        title = name,
        seriesName = seriesName,
        seriesVolume = seriesVolume,
        sourceFolder = sourceFolder,
        itemType = type
    )

fun LLDocument.toSeriesProgressItem(): SeriesProgressItem =
    SeriesProgressItem(
        read = currentPage,
        total = pages,
        isCompleted = isRead || (pages > 0 && currentPage >= pages)
    )
