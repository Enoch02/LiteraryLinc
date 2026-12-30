package com.enoch02.viewer.components

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyListState
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.Stable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp

@Stable
class ReaderVerticalHostState internal constructor(
    val pageCount: Int,
    internal val listState: LazyListState,
) {
    val currentPage: Int
        get() = verticalLeadingPage(
            firstVisibleItemIndex = listState.firstVisibleItemIndex,
            pageCount = pageCount,
        )

    fun visiblePages(): List<Int> {
        val visible = listState.layoutInfo.visibleItemsInfo.map { it.index }
        return visible.ifEmpty { listOf(currentPage) }
    }

    suspend fun scrollToPage(page: Int) {
        if (pageCount <= 0) return
        listState.scrollToItem(page.coerceIn(0, pageCount - 1))
    }

    suspend fun scrollToAdjacentPage(forward: Boolean): Boolean {
        val target = adjacentPage(
            currentPage = currentPage,
            forward = forward,
            pageCount = pageCount,
        ) ?: return false
        listState.animateScrollToItem(target)
        return true
    }
}

@Composable
fun rememberReaderVerticalHostState(
    pageCount: Int,
    initialPage: Int,
): ReaderVerticalHostState {
    val safeInitialPage = verticalLeadingPage(
        firstVisibleItemIndex = initialPage,
        pageCount = pageCount,
    )
    val listState = rememberLazyListState(
        initialFirstVisibleItemIndex = safeInitialPage,
    )
    var appliedInitialPage by remember { mutableStateOf(false) }
    LaunchedEffect(pageCount) {
        if (!appliedInitialPage && pageCount > 0) {
            val target = verticalLeadingPage(initialPage, pageCount)
            if (listState.firstVisibleItemIndex != target) {
                listState.scrollToItem(target)
            }
            appliedInitialPage = true
        }
    }
    return remember(listState, pageCount) {
        ReaderVerticalHostState(
            pageCount = pageCount,
            listState = listState,
        )
    }
}

@Composable
fun ReaderVerticalHost(
    state: ReaderVerticalHostState,
    modifier: Modifier = Modifier,
    content: @Composable (pageIndex: Int) -> Unit,
) {
    LazyColumn(
        state = state.listState,
        modifier = modifier,
        verticalArrangement = Arrangement.spacedBy(0.dp),
        contentPadding = PaddingValues(0.dp),
    ) {
        items(
            count = state.pageCount,
            key = { pageIndex -> pageIndex },
        ) { pageIndex ->
            content(pageIndex)
        }
    }
}

internal fun verticalLeadingPage(
    firstVisibleItemIndex: Int,
    pageCount: Int,
): Int {
    if (pageCount <= 0) return 0
    return firstVisibleItemIndex.coerceIn(0, pageCount - 1)
}
