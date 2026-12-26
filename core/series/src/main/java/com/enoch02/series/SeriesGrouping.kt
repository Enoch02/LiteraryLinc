package com.enoch02.series

import com.enoch02.database.model.Book
import com.enoch02.database.model.DOCUMENT_TYPE_IMAGE_FOLDER
import com.enoch02.database.model.LLDocument
import com.enoch02.database.model.primaryProgress
import java.text.Normalizer
import java.util.Collections
import java.util.IdentityHashMap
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

data class SuggestedSeriesItem<T>(
    val item: T,
    val seriesName: String,
    val seriesVolume: Int?
)

data class SeriesSuggestion<T>(
    val normalizedName: String,
    val name: String,
    val items: List<SuggestedSeriesItem<T>>
)

private val whitespacePattern = Regex("\\s+")
private val combiningMarksPattern = Regex("\\p{M}+")
private val apostrophePattern = Regex("['’]")
private val nonAlphanumericPattern = Regex("[^\\p{L}\\p{N}]+")

private val titleVolumePatterns = listOf(
    Regex("""^(.*?)[\s_\-]*#\s*(\d+)\s*$"""),
    Regex("""^(.*?)[\s_\-]+vol(?:ume)?\.?\s*(\d+)\s*$""", RegexOption.IGNORE_CASE),
    Regex("""^(.*?)[\s_\-]+book\s*(\d+)\s*$""", RegexOption.IGNORE_CASE),
    Regex("""^(.*?)[\s_\-]+v\s*(\d+)\s*$""", RegexOption.IGNORE_CASE)
)

private val issueNumberPattern = Regex("""^(.*?)[\s_\-]+(\d{1,3})\s*$""")
private val trailingReleaseTagsPattern = Regex("""(?:\s*[(\[][^)\]]*[\)\]])+\s*$""")

private val imageFolderType = normalizeSeriesName(DOCUMENT_TYPE_IMAGE_FOLDER)

private val folderGroupableTypes = setOf(
    "cbz",
    "pdf",
    "comic",
    "manga",
    "light novel",
    "ln",
    "epub",
    imageFolderType
)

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

private fun displaySeriesName(name: String): String {
    return name.trim().replace(whitespacePattern, " ")
}

private fun extractSeriesFromTitle(
    title: String,
    allowBareIssueNumber: Boolean = true
): Pair<String, Int>? {
    val trimmed = title.trim()
    extractWithPatterns(trimmed, titleVolumePatterns)?.let { return it }
    if (!allowBareIssueNumber) return null

    val withoutReleaseTags = trimmed.replace(trailingReleaseTagsPattern, "").trim()
    return extractWithPatterns(withoutReleaseTags, listOf(issueNumberPattern))
}

private fun extractWithPatterns(
    title: String,
    patterns: List<Regex>
): Pair<String, Int>? {
    for (pattern in patterns) {
        val match = pattern.matchEntire(title) ?: continue
        val series = match.groupValues[1].trim()
        val volume = match.groupValues[2].toIntOrNull() ?: continue
        if (series.isNotBlank() && volume >= 0) {
            return series to volume
        }
    }
    return null
}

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

fun <T> groupSeriesItems(
    items: List<T>,
    metadata: (T) -> SeriesItemMetadata,
    progress: (T) -> SeriesProgressItem,
    includeFallbackSuggestions: Boolean = false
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

    val groups = groupedItems.map { (normalizedName, entries) ->
        val sortedEntries = entries.sortedWith(seriesItemComparator())
        val displayName = sortedEntries
            .firstNotNullOfOrNull { (_, itemMetadata) ->
                itemMetadata.seriesName.takeIf { it.isNotBlank() }
            }
            ?.let(::displaySeriesName)
            ?: normalizedName

        SeriesGroup(
            normalizedName = normalizedName,
            name = displayName,
            items = sortedEntries.map { it.first },
            progress = calculateSeriesProgress(sortedEntries.map { progress(it.first) })
        )
    }.toMutableList()

    if (includeFallbackSuggestions && ungrouped.isNotEmpty()) {
        val suggestions = suggestSeriesGroups(ungrouped, metadata)
        val suggestedItems = Collections.newSetFromMap(IdentityHashMap<T, Boolean>())

        suggestions.forEach { suggestion ->
            val entries = suggestion.items.sortedWith(
                compareBy<SuggestedSeriesItem<T>> { it.seriesVolume ?: Int.MAX_VALUE }
                    .thenBy { metadata(it.item).title.lowercase(Locale.ROOT) }
            )
            val suggestionItems = entries.map { it.item }
            suggestionItems.forEach { suggestedItems.add(it) }

            groups += SeriesGroup(
                normalizedName = suggestion.normalizedName,
                name = suggestion.name,
                items = suggestionItems,
                progress = calculateSeriesProgress(suggestionItems.map(progress))
            )
        }

        if (suggestedItems.isNotEmpty()) {
            ungrouped.removeAll { it in suggestedItems }
        }
    }

    groups.sortBy { it.name.lowercase(Locale.ROOT) }

    return SeriesGrouping(groups = groups, ungrouped = ungrouped)
}

fun <T> suggestSeriesGroups(
    items: List<T>,
    metadata: (T) -> SeriesItemMetadata
): List<SeriesSuggestion<T>> {
    val candidates = linkedMapOf<String, SuggestionCandidate<T>>()
    val suggestedIndices = mutableSetOf<Int>()

    items.forEachIndexed { index, item ->
        val itemMetadata = metadata(item)
        if (itemMetadata.seriesName.isNotBlank()) return@forEachIndexed

        val allowBareIssueNumber =
            normalizeSeriesName(itemMetadata.itemType) != imageFolderType
        val parsed = extractSeriesFromTitle(
            title = itemMetadata.title,
            allowBareIssueNumber = allowBareIssueNumber
        ) ?: return@forEachIndexed
        val normalizedName = normalizeSeriesName(parsed.first)
        if (normalizedName.isEmpty()) return@forEachIndexed

        val candidate = candidates.getOrPut(normalizedName) {
            SuggestionCandidate(normalizedName, displaySeriesName(parsed.first))
        }
        candidate.items += SuggestedSeriesItem(
            item = item,
            seriesName = displaySeriesName(parsed.first),
            seriesVolume = parsed.second
        )
        suggestedIndices += index
    }

    items.forEachIndexed { index, item ->
        if (index in suggestedIndices) return@forEachIndexed

        val itemMetadata = metadata(item)
        if (itemMetadata.seriesName.isNotBlank()) return@forEachIndexed
        if (!isFolderGroupableType(itemMetadata.itemType)) return@forEachIndexed

        val folderName = seriesFolderName(itemMetadata) ?: return@forEachIndexed
        val normalizedName = normalizeSeriesName(folderName)
        if (normalizedName.isEmpty()) return@forEachIndexed

        val candidate = candidates.getOrPut(normalizedName) {
            SuggestionCandidate(normalizedName, displaySeriesName(folderName))
        }
        candidate.items += SuggestedSeriesItem(
            item = item,
            seriesName = displaySeriesName(folderName),
            seriesVolume = null
        )
        suggestedIndices += index
    }

    return candidates.values
        .filter { it.items.size >= 2 }
        .map { candidate ->
            SeriesSuggestion(
                normalizedName = candidate.normalizedName,
                name = candidate.name,
                items = candidate.items.sortedWith(
                    compareBy<SuggestedSeriesItem<T>> { it.seriesVolume ?: Int.MAX_VALUE }
                        .thenBy { metadata(it.item).title.lowercase(Locale.ROOT) }
                )
            )
        }
        .sortedBy { it.name.lowercase(Locale.ROOT) }
}

private data class SuggestionCandidate<T>(
    val normalizedName: String,
    val name: String,
    val items: MutableList<SuggestedSeriesItem<T>> = mutableListOf()
)

private fun isFolderGroupableType(type: String): Boolean =
    normalizeSeriesName(type) in folderGroupableTypes

private fun seriesFolderName(metadata: SeriesItemMetadata): String? {
    val folderSegments = metadata.sourceFolder
        .trim()
        .trim('/')
        .split('/')
        .map { it.trim() }
        .filter { it.isNotBlank() }

    val isImageFolder = normalizeSeriesName(metadata.itemType) == imageFolderType
    // Image-folder documents store their own folder as the last segment, so the
    // series folder is the parent. Files use their containing folder directly.
    val minimumSegments = if (isImageFolder) 3 else 2
    // Items in the selected root folder are not inside a series folder.
    if (folderSegments.size < minimumSegments) return null

    return if (isImageFolder) {
        folderSegments[folderSegments.size - 2]
    } else {
        folderSegments.last()
    }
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
