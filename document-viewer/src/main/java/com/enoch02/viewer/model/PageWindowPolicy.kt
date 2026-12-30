package com.enoch02.viewer.model

import com.enoch02.settings.ReadingDirection
import com.enoch02.settings.ReadingMode

data class PageWindow(
    val preloadPages: Set<Int>,
    val retainedPages: Set<Int>,
)

fun evictablePages(
    loadedPages: Set<Int>,
    retainedPages: Set<Int>,
): Set<Int> = loadedPages - retainedPages

object PageWindowPolicy {
    const val DEFAULT_PRELOAD_DISTANCE = 1
    const val DEFAULT_RETAIN_DISTANCE = 2

    fun compute(
        pageCount: Int,
        visiblePages: Collection<Int>,
        mode: ReadingMode,
        direction: ReadingDirection = ReadingDirection.LEFT_TO_RIGHT,
        keepCoverSingle: Boolean = true,
        preloadDistance: Int = DEFAULT_PRELOAD_DISTANCE,
        retainDistance: Int = DEFAULT_RETAIN_DISTANCE,
    ): PageWindow {
        if (pageCount <= 0) return PageWindow(emptySet(), emptySet())

        val validVisiblePages = visiblePages.filter { it in 0 until pageCount }
        if (validVisiblePages.isEmpty()) return PageWindow(emptySet(), emptySet())

        val layout = ReadingModeLayout.build(
            pageCount = pageCount,
            mode = mode,
            direction = direction,
            keepCoverSingle = keepCoverSingle,
        )
        val visiblePositions = validVisiblePages
            .map(layout::positionForPage)
            .distinct()
        val firstVisiblePosition = visiblePositions.min()
        val lastVisiblePosition = visiblePositions.max()

        val preloadRadius = preloadDistance.coerceAtLeast(0)
        val retainRadius = maxOf(retainDistance.coerceAtLeast(0), preloadRadius)

        return PageWindow(
            preloadPages = pagesInRange(
                layout = layout,
                firstPosition = firstVisiblePosition,
                lastPosition = lastVisiblePosition,
                radius = preloadRadius,
            ),
            retainedPages = pagesInRange(
                layout = layout,
                firstPosition = firstVisiblePosition,
                lastPosition = lastVisiblePosition,
                radius = retainRadius,
            ),
        )
    }

    private fun pagesInRange(
        layout: ReadingLayout,
        firstPosition: Int,
        lastPosition: Int,
        radius: Int,
    ): Set<Int> {
        val start = (firstPosition - radius).coerceAtLeast(0)
        val end = (lastPosition + radius).coerceAtMost(layout.groups.lastIndex)
        if (start > end) return emptySet()

        return buildSet {
            for (position in start..end) {
                addAll(layout.groupAt(position)?.pages.orEmpty())
            }
        }
    }
}
