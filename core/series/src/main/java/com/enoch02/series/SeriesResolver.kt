package com.enoch02.series

import com.enoch02.database.model.DOCUMENT_TYPE_IMAGE_FOLDER
import com.enoch02.database.model.LLDocument
import com.enoch02.database.model.SeriesSource
import com.enoch02.database.model.SharedMetadataField
import com.enoch02.database.model.hasManualField
import java.util.Locale

data class SeriesResolutionInput(
    val id: String,
    val name: String,
    val documentType: String,
    val sourceFolder: String = "",
    val scanRootUri: String = "",
    val metadataSeriesName: String = "",
    val metadataSeriesVolume: Int? = null,
    val currentSeriesName: String = "",
    val currentSeriesVolume: Int? = null,
    val currentSeriesSource: String = SeriesSource.NONE.strName,
    val manualFields: Int = 0
)

data class ResolvedSeries(
    val name: String = "",
    val volume: Int? = null,
    val source: SeriesSource = SeriesSource.NONE
)

private val imageFolderType = normalizeSeriesName(DOCUMENT_TYPE_IMAGE_FOLDER)
private val trailingBracketGroupsPattern = Regex("""(?:\s*[(\[][^)\]]*[\)\]])+\s*$""")
private val bracketGroupPattern = Regex("""[(\[]([^)\]]*)[)\]]""")
private val parentheticalVolumePattern = Regex(
    """^(?:(\d{1,3})|(?:(?:vol(?:ume)?|book|part|chapter|issue|v)\.?\s*|#\s*)(\d{1,3})(?:\s+.*)?)$""",
    RegexOption.IGNORE_CASE
)
private val volumeFolderPattern = Regex(
    """^(?:(?:vol(?:ume)?|book|part|chapter|issue)\.?\s*|v\s*|#\s*)?(\d{1,3})$""",
    RegexOption.IGNORE_CASE
)
private val trailingMarkerVolumePattern = Regex(
    """(?:^|[\s_\-])(?:vol(?:ume)?|book|part|chapter|issue|v|#)\.?\s*(\d{1,3})$""",
    RegexOption.IGNORE_CASE
)
private val trailingBareVolumePattern = Regex("""^(.*?)[\s_\-]+(\d{1,3})$""")

/**
 * Resolves and persists series metadata from a single authoritative source.
 *
 * Precedence is manual override → document metadata → agreeing sibling metadata →
 * folder hierarchy. Filename fallback is handled separately by [FilenameSeriesGrouper].
 */
object SeriesResolver {
    fun resolve(inputs: List<SeriesResolutionInput>): Map<String, ResolvedSeries> {
        val inheritedMetadata = inheritedMetadataByDirectory(inputs)
        val resolved = linkedMapOf<String, ResolvedSeries>()
        val unresolved = mutableListOf<SeriesResolutionInput>()

        inputs.forEach { input ->
            val result = resolveWithoutFilename(input, inheritedMetadata)
            if (result != null) {
                resolved[input.id] = result
            } else if (!input.isImageFolder()) {
                unresolved += input
            }
        }

        val filenameResults = FilenameSeriesGrouper.group(unresolved)
        return inputs.associate { input ->
            input.id to (resolved[input.id] ?: filenameResults[input.id] ?: ResolvedSeries())
        }
    }

    private fun resolveWithoutFilename(
        input: SeriesResolutionInput,
        inheritedMetadata: Map<String, String>
    ): ResolvedSeries? {
        if (input.isManual()) {
            return ResolvedSeries(
                name = input.currentSeriesName.trim(),
                volume = input.currentSeriesVolume,
                source = if (input.currentSeriesName.isNotBlank()) {
                    SeriesSource.MANUAL
                } else {
                    SeriesSource.NONE
                }
            )
        }

        val metadataName = input.effectiveMetadataSeriesName()
        if (metadataName.isNotBlank()) {
            return ResolvedSeries(
                name = metadataName,
                volume = input.effectiveMetadataSeriesVolume(),
                source = SeriesSource.METADATA
            )
        }

        inheritedMetadata[input.directoryKey()]?.let { inheritedName ->
            return ResolvedSeries(
                name = inheritedName,
                volume = null,
                source = SeriesSource.METADATA
            )
        }

        return resolveFromFolder(input)
    }

    private fun inheritedMetadataByDirectory(
        inputs: List<SeriesResolutionInput>
    ): Map<String, String> {
        val metadataNamesByDirectory = linkedMapOf<String, MutableList<String>>()

        inputs.forEach { input ->
            if (input.isManual() || input.isImageFolder()) return@forEach
            val metadataName = input.effectiveMetadataSeriesName()
            if (metadataName.isBlank()) return@forEach

            val key = input.directoryKey()
            metadataNamesByDirectory.getOrPut(key) { mutableListOf() }
                .add(metadataName)
        }

        return metadataNamesByDirectory.mapNotNull { (directory, names) ->
            val canonicalKeys = names.map(::normalizeSeriesName).filter { it.isNotEmpty() }.toSet()
            if (canonicalKeys.size == 1) {
                directory to chooseDeterministicName(names)
            } else {
                null
            }
        }.toMap()
    }

    private fun resolveFromFolder(input: SeriesResolutionInput): ResolvedSeries? {
        val folders = relativeFolderSegments(input.sourceFolder)
        if (folders.isEmpty()) return null

        return if (input.isImageFolder()) {
            resolveImageFolder(input, folders)
        } else {
            resolveFileFolder(folders)
        }
    }

    private fun resolveImageFolder(
        input: SeriesResolutionInput,
        folders: List<String>
    ): ResolvedSeries? {
        val ownFolder = folders.last()
        val ancestorFolders = folders.dropLast(1)
        if (ancestorFolders.isEmpty()) return null

        var volume = parseVolumeFromName(ownFolder)
        var seriesName: String? = null

        for (segment in ancestorFolders.asReversed()) {
            val folderVolume = parsePureVolumeFolder(segment)
            if (folderVolume != null) {
                if (volume == null) volume = folderVolume
            } else {
                seriesName = segment
                break
            }
        }

        val name = seriesName?.trim().takeUnless { it.isNullOrBlank() } ?: return null
        return ResolvedSeries(
            name = name,
            volume = volume,
            source = SeriesSource.FOLDER
        )
    }

    private fun resolveFileFolder(folders: List<String>): ResolvedSeries? {
        var volume: Int? = null

        for (segment in folders.asReversed()) {
            val folderVolume = parsePureVolumeFolder(segment)
            if (folderVolume != null) {
                if (volume == null) volume = folderVolume
            } else {
                return ResolvedSeries(
                    name = segment.trim(),
                    volume = volume,
                    source = SeriesSource.FOLDER
                )
            }
        }

        return null
    }

    private fun SeriesResolutionInput.isManual(): Boolean =
        manualFields.hasManualField(SharedMetadataField.SERIES_NAME) ||
                manualFields.hasManualField(SharedMetadataField.SERIES_VOLUME) ||
                SeriesSource.fromName(currentSeriesSource) == SeriesSource.MANUAL

    private fun SeriesResolutionInput.isImageFolder(): Boolean =
        normalizeSeriesName(documentType) == imageFolderType

    private fun SeriesResolutionInput.effectiveMetadataSeriesName(): String {
        val explicit = metadataSeriesName.trim()
        if (explicit.isNotBlank()) return explicit
        return if (SeriesSource.fromName(currentSeriesSource) == SeriesSource.METADATA) {
            currentSeriesName.trim()
        } else {
            ""
        }
    }

    private fun SeriesResolutionInput.effectiveMetadataSeriesVolume(): Int? =
        metadataSeriesVolume ?: if (
            SeriesSource.fromName(currentSeriesSource) == SeriesSource.METADATA
        ) {
            currentSeriesVolume
        } else {
            null
        }

    private fun SeriesResolutionInput.directoryKey(): String {
        val relativeFolders = if (isImageFolder()) {
            relativeFolderSegments(sourceFolder).dropLast(1)
        } else {
            relativeFolderSegments(sourceFolder)
        }
        return "$scanRootUri|${relativeFolders.joinToString("/")}"
    }
}

internal fun relativeFolderSegments(sourceFolder: String): List<String> =
    sourceFolder
        .trim()
        .trim('/')
        .split('/')
        .map { it.trim() }
        .filter { it.isNotBlank() }
        .drop(1)

internal fun parsePureVolumeFolder(folderName: String): Int? =
    volumeFolderPattern.matchEntire(folderName.trim())?.groupValues?.get(1)?.toIntOrNull()

internal fun stripTrailingReleaseTags(name: String): String {
    val trimmed = name.trim()
    val groupsMatch = trailingBracketGroupsPattern.find(trimmed) ?: return trimmed
    val prefix = trimmed.substring(0, groupsMatch.range.first).trimEnd()
    val keptGroups = bracketGroupPattern.findAll(groupsMatch.value)
        .filter { parseParentheticalVolumeContent(it.groupValues[1]) != null }
        .map { it.value }
        .toList()
    return if (keptGroups.isEmpty()) {
        prefix
    } else {
        "$prefix ${keptGroups.joinToString(" ")}".trim()
    }
}

private fun parseTrailingParentheticalVolume(name: String): Int? {
    val groupsMatch = trailingBracketGroupsPattern.find(name.trim()) ?: return null
    return bracketGroupPattern.findAll(groupsMatch.value)
        .mapNotNull { parseParentheticalVolumeContent(it.groupValues[1]) }
        .firstOrNull()
}

private fun parseParentheticalVolumeContent(content: String): Int? {
    val match = parentheticalVolumePattern.matchEntire(content.trim()) ?: return null
    return match.groupValues[1].ifBlank { match.groupValues[2] }.toIntOrNull()
}

internal fun parseVolumeFromName(name: String): Int? {
    val withoutReleaseTags = stripTrailingReleaseTags(name)
    parseTrailingParentheticalVolume(withoutReleaseTags)?.let { volume ->
        return volume
    }
    trailingMarkerVolumePattern.find(withoutReleaseTags)?.let { match ->
        return match.groupValues[1].toIntOrNull()
    }
    return trailingBareVolumePattern.matchEntire(withoutReleaseTags)
        ?.groupValues
        ?.get(2)
        ?.toIntOrNull()
}

internal fun chooseDeterministicName(names: List<String>): String =
    names
        .map { it.trim() }
        .filter { it.isNotEmpty() }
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

fun LLDocument.toSeriesResolutionInput(
    metadataSeriesName: String = "",
    metadataSeriesVolume: Int? = null
): SeriesResolutionInput = SeriesResolutionInput(
    id = id,
    name = name,
    documentType = type,
    sourceFolder = sourceFolder,
    scanRootUri = scanRootUri,
    metadataSeriesName = metadataSeriesName,
    metadataSeriesVolume = metadataSeriesVolume,
    currentSeriesName = seriesName,
    currentSeriesVolume = seriesVolume,
    currentSeriesSource = seriesSource,
    manualFields = manualFields
)
