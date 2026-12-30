package com.enoch02.series

import com.enoch02.database.model.Book.Companion.BookType

data class SeriesTypeResolution(
    val defaultType: String,
    val concreteTypes: List<String>,
    val hasConflict: Boolean,
    val hasSingleConcreteType: Boolean
) {
    /** Shows a selector on real conflicts and when no entry has a concrete type yet. */
    val showTypeSelector: Boolean get() = hasConflict || concreteTypes.isEmpty()
}

/**
 * Resolves the shared book type for a manually assigned series.
 *
 * Entry order is only used as a deterministic tie-breaker for the most common concrete type.
 */
object SeriesTypeNormalizer {
    fun resolve(
        types: Iterable<String>,
        preferredType: String? = null
    ): SeriesTypeResolution {
        val normalized = types.map(::normalizeType)
        val concrete = normalized.filterNotNull()
        val concreteTypes = concrete.distinct()
        val preferred = normalizeType(preferredType)

        val defaultType = when (concreteTypes.size) {
            0 -> BookType.ANY.strName
            1 -> concreteTypes.single()
            else -> preferred?.takeIf { it in concreteTypes }
                ?: mostCommonFirst(concrete)
        }

        return SeriesTypeResolution(
            defaultType = defaultType,
            concreteTypes = concreteTypes,
            hasConflict = concreteTypes.size > 1,
            hasSingleConcreteType = concreteTypes.size == 1
        )
    }

    private fun mostCommonFirst(types: List<String>): String {
        val counts = types.groupingBy { it }.eachCount()
        val highestCount = counts.values.maxOrNull() ?: return BookType.ANY.strName
        val candidates = counts.filterValues { it == highestCount }.keys
        return types.first { it in candidates }
    }

    internal fun normalizeType(value: String?): String? {
        val trimmed = value?.trim().orEmpty()
        if (trimmed.isEmpty()) return null
        val known = BookType.entries.firstOrNull {
            it.strName.equals(trimmed, ignoreCase = true)
        }
        return when {
            known == BookType.ANY -> null
            known != null -> known.strName
            else -> trimmed
        }
    }
}
