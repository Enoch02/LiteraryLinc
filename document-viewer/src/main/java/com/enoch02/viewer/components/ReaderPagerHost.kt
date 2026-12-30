package com.enoch02.viewer.components

import androidx.compose.foundation.pager.HorizontalPager
import androidx.compose.foundation.pager.PagerState
import androidx.compose.foundation.pager.rememberPagerState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.Stable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.enoch02.settings.ReadingDirection
import com.enoch02.settings.ReadingMode
import com.enoch02.viewer.model.ReadingLayout
import com.enoch02.viewer.model.ReadingModeLayout
import com.enoch02.viewer.model.ReadingPageGroup

@Stable
class ReaderPagerHostState internal constructor(
    val layout: ReadingLayout,
    val pagerState: PagerState,
) {
    val currentPosition: Int
        get() = pagerState.currentPage

    val currentPage: Int
        get() = layout.leadingPageAt(currentPosition)

    val currentGroup: ReadingPageGroup?
        get() = layout.groupAt(currentPosition)

    suspend fun scrollToPage(page: Int) {
        pagerState.scrollToPage(targetPositionForPage(layout, page))
    }

    suspend fun animateScrollToPage(page: Int) {
        pagerState.animateScrollToPage(targetPositionForPage(layout, page))
    }

    suspend fun scrollToAdjacentPage(forward: Boolean): Boolean {
        val target = adjacentPage(
            currentPage = currentPage,
            forward = forward,
            pageCount = layout.groups.sumOf { it.pages.size },
        ) ?: return false
        animateScrollToPage(target)
        return true
    }
}

@Composable
fun rememberReaderPagerHostState(
    pageCount: Int,
    mode: ReadingMode,
    direction: ReadingDirection,
    keepCoverSingle: Boolean,
    initialPage: Int,
): ReaderPagerHostState {
    val layout = remember(pageCount, mode, direction, keepCoverSingle) {
        ReadingModeLayout.build(
            pageCount = pageCount,
            mode = mode,
            direction = direction,
            keepCoverSingle = keepCoverSingle,
        )
    }
    val initialPosition = remember {
        targetPositionForPage(layout, initialPage)
    }
    val pagerState = rememberPagerState(
        initialPage = initialPosition,
        pageCount = { layout.positionCount },
    )
    val currentLogicalPage by rememberUpdatedState(initialPage)
    LaunchedEffect(layout) {
        val target = targetPositionForPage(layout, currentLogicalPage)
        if (pagerState.currentPage != target) {
            pagerState.scrollToPage(target)
        }
    }
    return remember(layout, pagerState) {
        ReaderPagerHostState(
            layout = layout,
            pagerState = pagerState,
        )
    }
}

@Composable
fun ReaderPagerHost(
    state: ReaderPagerHostState,
    modifier: Modifier = Modifier,
    pageSpacing: Dp = 8.dp,
    beyondViewportPageCount: Int = 1,
    reverseLayout: Boolean = false,
    content: @Composable (position: Int, group: ReadingPageGroup) -> Unit,
) {
    HorizontalPager(
        state = state.pagerState,
        modifier = modifier,
        beyondViewportPageCount = beyondViewportPageCount,
        pageSpacing = pageSpacing,
        reverseLayout = reverseLayout,
    ) { position ->
        val group = state.layout.groupAt(position) ?: return@HorizontalPager
        content(position, group)
    }
}

internal fun targetPositionForPage(layout: ReadingLayout, page: Int): Int =
    layout.positionForPage(page)

internal fun adjacentPage(
    currentPage: Int,
    forward: Boolean,
    pageCount: Int,
): Int? {
    if (pageCount <= 0) return null
    val target = currentPage + if (forward) 1 else -1
    return target.takeIf { it in 0 until pageCount }
}
