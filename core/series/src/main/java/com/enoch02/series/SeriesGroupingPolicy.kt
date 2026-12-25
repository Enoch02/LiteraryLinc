package com.enoch02.series

/**
 * Controls how a list uses series grouping.
 */
enum class SeriesGroupingPolicy {
    /** Groups only items that already have a matching explicit series name. */
    EXACT_ONLY,

    /** Groups explicit series and also infers series from titles and folders. */
    AUTO_FALLBACK;

    /** Whether fallback series inference should run for this policy. */
    val includeFallbackSuggestions: Boolean
        get() = this == AUTO_FALLBACK
}
