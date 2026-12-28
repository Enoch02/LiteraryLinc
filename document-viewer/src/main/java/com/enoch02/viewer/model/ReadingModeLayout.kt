package com.enoch02.viewer.model

import com.enoch02.settings.ReadingDirection
import com.enoch02.settings.ReadingMode

data class ReadingPageGroup(
    val pages: List<Int>,
) {
    val leadingPage: Int
        get() = pages.firstOrNull() ?: 0

    val trailingPage: Int
        get() = pages.lastOrNull() ?: leadingPage

    fun visualPages(direction: ReadingDirection): List<Int> =
        if (direction == ReadingDirection.RIGHT_TO_LEFT && pages.size > 1) {
            pages.reversed()
        } else {
            pages
        }
}

data class ReadingLayout(
    val mode: ReadingMode,
    val direction: ReadingDirection,
    val keepCoverSingle: Boolean,
    val groups: List<ReadingPageGroup>,
) {
    val positionCount: Int
        get() = groups.size

    fun positionForPage(page: Int): Int {
        if (groups.isEmpty()) return 0
        val target = page.coerceIn(0, groups.last().trailingPage)
        return groups.indexOfFirst { target in it.pages }.coerceAtLeast(0)
    }

    fun groupAt(position: Int): ReadingPageGroup? {
        if (groups.isEmpty()) return null
        return groups[position.coerceIn(0, groups.lastIndex)]
    }

    fun leadingPageAt(position: Int): Int =
        groupAt(position)?.leadingPage ?: 0

    fun visualPagesAt(position: Int): List<Int> =
        groupAt(position)?.visualPages(direction).orEmpty()
}

object ReadingModeLayout {
    fun build(
        pageCount: Int,
        mode: ReadingMode,
        direction: ReadingDirection = ReadingDirection.LEFT_TO_RIGHT,
        keepCoverSingle: Boolean = true,
    ): ReadingLayout {
        val count = pageCount.coerceAtLeast(0)
        val groups = when (mode) {
            ReadingMode.SINGLE_PAGE,
            ReadingMode.VERTICAL_SCROLL,
            -> (0 until count).map { page -> ReadingPageGroup(listOf(page)) }

            ReadingMode.DOUBLE_PAGE -> spreadGroups(count, keepCoverSingle)
        }
        return ReadingLayout(
            mode = mode,
            direction = direction,
            keepCoverSingle = keepCoverSingle,
            groups = groups,
        )
    }

    private fun spreadGroups(pageCount: Int, keepCoverSingle: Boolean): List<ReadingPageGroup> {
        if (pageCount == 0) return emptyList()

        val groups = mutableListOf<ReadingPageGroup>()
        var nextPage = 0
        if (keepCoverSingle) {
            groups += ReadingPageGroup(listOf(0))
            nextPage = 1
        }
        while (nextPage < pageCount) {
            val endExclusive = minOf(nextPage + 2, pageCount)
            groups += ReadingPageGroup((nextPage until endExclusive).toList())
            nextPage = endExclusive
        }
        return groups
    }
}
