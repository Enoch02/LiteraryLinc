package com.enoch02.series

import com.enoch02.database.model.DOCUMENT_TYPE_IMAGE_FOLDER
import com.enoch02.database.model.SeriesSource
import com.enoch02.database.model.SharedMetadataField
import com.enoch02.database.model.hasManualField
import java.util.Locale

private val extensionPattern = Regex("""\.(?:cbz|pdf|epub|cbr)$""", RegexOption.IGNORE_CASE)
private val tokenPattern = Regex("""\p{L}+|\p{N}+""")
internal val volumeMarkerTokens = setOf(
    "vol",
    "volume",
    "book",
    "part",
    "chapter",
    "issue",
    "v"
)
private val imageFolderType = normalizeSeriesName(DOCUMENT_TYPE_IMAGE_FOLDER)

internal data class NameToken(
    val normalized: String,
    val original: String
)

private data class PairCandidate(
    val baseKey: String,
    val baseSize: Int,
    val baseTokens: List<NameToken>
)

/**
 * Groups ungrouped files in the same directory by a common filename prefix and parsed volumes.
 *
 * Matching is intentionally conservative: files must share a token prefix, both names must
 * yield a volume, and at least two files must remain in the same directory group.
 */
object FilenameSeriesGrouper {
    fun group(inputs: List<SeriesResolutionInput>): Map<String, ResolvedSeries> {
        val eligible = inputs.filter { input ->
            !input.isManual() &&
                    !input.isImageFolder() &&
                    relativeFolderSegments(input.sourceFolder).isNotEmpty()
        }

        return eligible
            .groupBy { input ->
                val folders = relativeFolderSegments(input.sourceFolder)
                "${input.scanRootUri}|${folders.joinToString("/")}"
            }
            .values
            .filter { it.size >= 2 }
            .flatMap { groupDirectory(it).entries }
            .associate { (id, resolved) -> id to resolved }
    }

    private fun groupDirectory(inputs: List<SeriesResolutionInput>): Map<String, ResolvedSeries> {
        val tokenized = inputs.associate { input ->
            input.id to tokenize(input.name)
        }
        val bestCandidate = mutableMapOf<String, PairCandidate>()

        for (firstIndex in inputs.indices) {
            for (secondIndex in firstIndex + 1 until inputs.size) {
                val first = inputs[firstIndex]
                val second = inputs[secondIndex]
                val firstTokens = tokenized.getValue(first.id)
                val secondTokens = tokenized.getValue(second.id)

                val candidate = candidateFor(firstTokens, secondTokens) ?: continue
                updateBestCandidate(bestCandidate, first.id, candidate)
                updateBestCandidate(bestCandidate, second.id, candidate)
            }
        }

        val grouped = linkedMapOf<String, MutableList<Pair<SeriesResolutionInput, PairCandidate>>>()
        inputs.forEach { input ->
            val candidate = bestCandidate[input.id] ?: return@forEach
            grouped.getOrPut(candidate.baseKey) { mutableListOf() }
                .add(input to candidate)
        }

        return buildMap {
            grouped.forEach { (_, members) ->
                if (members.size < 2) return@forEach

                val firstCandidate = members.first().second
                val displayName = chooseDeterministicName(
                    members.map { (_, candidate) ->
                        candidate.baseTokens.joinToString(" ") { it.original }
                    }
                )

                members.forEach { (input, _) ->
                    val tokens = tokenized.getValue(input.id)
                    val volume = parseVolumeFromTokens(tokens.drop(firstCandidate.baseSize))
                        ?: return@forEach
                    put(
                        input.id,
                        ResolvedSeries(
                            name = displayName,
                            volume = volume,
                            source = SeriesSource.FILENAME
                        )
                    )
                }
            }
        }
    }

    private fun candidateFor(
        firstTokens: List<NameToken>,
        secondTokens: List<NameToken>
    ): PairCandidate? {
        val baseTokens = commonBaseTokens(firstTokens, secondTokens) ?: return null

        parseVolumeFromTokens(firstTokens.drop(baseTokens.size)) ?: return null
        parseVolumeFromTokens(secondTokens.drop(baseTokens.size)) ?: return null

        return PairCandidate(
            baseKey = baseTokens.joinToString(" ") { it.normalized },
            baseSize = baseTokens.size,
            baseTokens = baseTokens
        )
    }

    private fun updateBestCandidate(
        bestCandidate: MutableMap<String, PairCandidate>,
        itemId: String,
        candidate: PairCandidate
    ) {
        val current = bestCandidate[itemId]
        val isBetter = current == null ||
                candidate.baseSize > current.baseSize ||
                (candidate.baseSize == current.baseSize && candidate.baseKey < current.baseKey)
        if (isBetter) {
            bestCandidate[itemId] = candidate
        }
    }

    private fun commonPrefixSize(
        first: List<NameToken>,
        second: List<NameToken>
    ): Int {
        val limit = minOf(first.size, second.size)
        var index = 0
        while (index < limit && first[index].normalized == second[index].normalized) {
            index++
        }
        return index
    }

    internal fun commonBaseTokens(
        first: List<NameToken>,
        second: List<NameToken>
    ): List<NameToken>? {
        val sharedPrefixSize = commonPrefixSize(first, second)
        if (sharedPrefixSize == 0) return null

        val baseTokens = trimTrailingVolumeMarkers(first.take(sharedPrefixSize))
        return baseTokens.takeIf { it.isNotEmpty() }
    }

    internal fun trimTrailingVolumeMarkers(tokens: List<NameToken>): List<NameToken> {
        val baseTokens = tokens.toMutableList()
        while (baseTokens.isNotEmpty() && baseTokens.last().normalized in volumeMarkerTokens) {
            baseTokens.removeAt(baseTokens.lastIndex)
        }
        return baseTokens
    }

    internal fun tokenize(name: String): List<NameToken> {
        val withoutExtension = name.trim().replace(extensionPattern, "")
        val withoutTags = stripTrailingReleaseTags(withoutExtension)
        return tokenPattern.findAll(withoutTags).map { match ->
            val original = match.value
            NameToken(
                normalized = original.lowercase(Locale.ROOT),
                original = original
            )
        }.toList()
    }

    internal fun parseVolumeFromTokens(tokens: List<NameToken>): Int? {
        val firstToken = tokens.firstOrNull()?.normalized

        if (firstToken != null && firstToken.isDigitsUpToThree()) {
            val nextToken = tokens.getOrNull(1)?.normalized
            if (nextToken == null || nextToken in volumeMarkerTokens) {
                return firstToken.toIntOrNull()
            }
        }

        tokens.forEachIndexed { index, token ->
            if (token.normalized in volumeMarkerTokens && index + 1 < tokens.size) {
                val valueToken = tokens[index + 1].normalized
                if (valueToken.isDigitsUpToThree()) {
                    return valueToken.toIntOrNull()
                }
            }
        }

        val lastToken = tokens.lastOrNull()?.normalized ?: return null
        return if (lastToken.isDigitsUpToThree()) lastToken.toIntOrNull() else null
    }

    private fun String.isDigitsUpToThree(): Boolean =
        length in 1..3 && all(Char::isDigit)

    private fun SeriesResolutionInput.isManual(): Boolean =
        manualFields.hasManualField(SharedMetadataField.SERIES_NAME) ||
                manualFields.hasManualField(SharedMetadataField.SERIES_VOLUME) ||
                SeriesSource.fromName(currentSeriesSource) == SeriesSource.MANUAL

    private fun SeriesResolutionInput.isImageFolder(): Boolean =
        normalizeSeriesName(documentType) == imageFolderType
}
