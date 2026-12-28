package com.enoch02.booklist

import androidx.compose.foundation.background
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.WindowInsetsSides
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.only
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.pager.HorizontalPager
import androidx.compose.foundation.pager.PagerState
import androidx.compose.foundation.pager.rememberPagerState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.CollectionsBookmark
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.PrimaryScrollableTabRow
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Tab
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.dp
import androidx.hilt.lifecycle.viewmodel.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.enoch02.booklist.components.AssignSeriesDialog
import com.enoch02.booklist.components.BookGridView
import com.enoch02.booklist.components.BookListSortOptionsAlert
import com.enoch02.booklist.components.BookListTopAppBar
import com.enoch02.booklist.components.BookListView
import com.enoch02.booklist.components.BookViewMode
import com.enoch02.booklist.components.BooklistBottomSheet
import com.enoch02.booklist.components.GroupedBookListView
import com.enoch02.database.model.Book
import com.enoch02.series.SeriesGrouping
import com.enoch02.database.model.Sorting
import com.enoch02.database.model.StatusFilter
import com.enoch02.resources.LLString
import com.enoch02.resources.composables.ListSelectionTopRow
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.launch

@Composable
fun BookListScreen(
    modifier: Modifier,
    onItemClick: (Int) -> Unit,
    onItemEdit: (Int) -> Unit,
    onSeriesClick: (String) -> Unit,
    viewModel: BookListViewModel = hiltViewModel()
) {
    val covers = viewModel.getCovers()
        .collectAsState(initial = emptyMap()).value
    val sorting by viewModel.sorting.collectAsStateWithLifecycle()
    val listViewMode by viewModel.viewMode.collectAsStateWithLifecycle()
    val groupBySeries by viewModel.groupBySeries.collectAsStateWithLifecycle()
    val statusFilter by viewModel.statusFilter.collectAsStateWithLifecycle()
    val selectedBookTypes by viewModel.selectedBookTypes.collectAsStateWithLifecycle()
    val snackbarHostState = remember { SnackbarHostState() }
    val assignSeriesFailedMessage = stringResource(LLString.assignSeriesFailed)
    val tabLabels = Book.Companion.BookType.entries.map { it.strName }
    val pagerState = rememberPagerState(initialPage = 0, pageCount = { tabLabels.size })
    var showBookListSortOptions by rememberSaveable { mutableStateOf(false) }
    var isSearching by rememberSaveable { mutableStateOf(false) }
    var showAssignSeriesDialog by rememberSaveable { mutableStateOf(false) }

    LaunchedEffect(Unit) {
        viewModel.events.collect { event ->
            when (event) {
                BookListEvent.AssignSeriesFailed -> {
                    snackbarHostState.showSnackbar(assignSeriesFailedMessage)
                }
            }
        }
    }

    val onBookClick: (Int) -> Unit = { id ->
        val selectedBooks = viewModel.selectedBooks
        if (selectedBooks.isNotEmpty() && !viewModel.isBookSelected(id)) { // in item selection mode
            viewModel.addToSelectedBooks(id)
        } else {
            if (viewModel.isBookSelected(id)) {
                viewModel.removeFromSelectedBooks(id)
            } else {
                onItemClick(id)
            }
        }
    }

    Scaffold(
        modifier = modifier,
        snackbarHost = { SnackbarHost(hostState = snackbarHostState) },
        topBar = {
            if (statusFilter != null) {
                BookListTopAppBar(
                    bookViewMode = listViewMode,
                    groupBySeries = groupBySeries,
                    onChangeBookListMode = viewModel::updateViewMode,
                    onToggleGroupBySeries = { viewModel.updateGroupBySeries(!groupBySeries) },
                    onShowSortOption = { showBookListSortOptions = true },
                    onSearch = { isSearching = true }
                )
            }
        },
        contentWindowInsets = WindowInsets.safeDrawing.only(WindowInsetsSides.Horizontal),
        content = { paddingValues ->
            val currentStatusFilter = statusFilter
            if (currentStatusFilter == null) {
                Box(
                    modifier = Modifier
                        .fillMaxSize()
                        .padding(paddingValues),
                    contentAlignment = Alignment.Center
                ) {
                    CircularProgressIndicator()
                }
            } else {
                ScreenContent(
                    modifier = Modifier.padding(paddingValues),
                    statusFilter = currentStatusFilter,
                    sorting = sorting,
                    listViewMode = listViewMode,
                    groupBySeries = groupBySeries,
                    tabLabels = tabLabels,
                    pagerState = pagerState,
                    selectedBooks = viewModel.selectedBooks,
                    covers = covers,
                    isSearching = isSearching,
                    onFilterSelected = viewModel::changeBookStatusFilter,
                    onItemClick = onItemClick,
                    onBookClick = onBookClick,
                    onItemLongClick = viewModel::addToSelectedBooks,
                    onItemDelete = viewModel::deleteBook,
                    onItemEdit = onItemEdit,
                    onClearSelection = viewModel::clearSelectedBooks,
                    onSelectAll = viewModel::selectAllBooks,
                    onInvertSelection = viewModel::invertSelection,
                    onDeleteSelected = viewModel::deleteSelectedBooks,
                    onAssignSeries = { showAssignSeriesDialog = true },
                    onSearch = viewModel::searchFor,
                    getBooks = viewModel::getBooks,
                    getBookGroups = viewModel::getBookGroups,
                    onSeriesClick = onSeriesClick,
                    onDismissSearch = { isSearching = false }
                )
            }
        }
    )

    BookListSortOptionsAlert(
        showBookListSortOptions = showBookListSortOptions,
        currentBookListSorting = sorting,
        onDismiss = { showBookListSortOptions = false },
        onSortingClicked = { picked ->
            showBookListSortOptions = false
            viewModel.updateSorting(picked)
        }
    )

    if (showAssignSeriesDialog) {
        AssignSeriesDialog(
            selectedBookTypes = selectedBookTypes,
            onDismiss = { showAssignSeriesDialog = false },
            onConfirm = { seriesName, sequential, startingEntry, bookType ->
                viewModel.assignSeriesToSelectedBooks(
                    seriesName = seriesName,
                    sequential = sequential,
                    startingEntry = startingEntry,
                    bookType = bookType
                )
                showAssignSeriesDialog = false
            }
        )
    }
}

@Composable
private fun ScreenContent(
    statusFilter: StatusFilter,
    sorting: Sorting,
    listViewMode: BookViewMode,
    groupBySeries: Boolean,
    tabLabels: List<String>,
    pagerState: PagerState,
    selectedBooks: List<Int>,
    covers: Map<String, String?>,
    isSearching: Boolean,
    onFilterSelected: (StatusFilter) -> Unit,
    onItemClick: (Int) -> Unit,
    onBookClick: (Int) -> Unit,
    onItemLongClick: (Int) -> Unit,
    onItemDelete: (Int) -> Unit,
    onItemEdit: (Int) -> Unit,
    onClearSelection: () -> Unit,
    onSelectAll: (currentType: Int) -> Unit,
    onInvertSelection: (currentType: Int) -> Unit,
    onDeleteSelected: () -> Unit,
    onAssignSeries: () -> Unit,
    onSearch: (text: String, currentType: Int, statusFilter: StatusFilter) -> Flow<List<Book>>,
    getBooks: (filter: Int, sorting: Sorting, status: StatusFilter) -> Flow<List<Book>>,
    getBookGroups: (filter: Int, sorting: Sorting, status: StatusFilter) -> Flow<SeriesGrouping<Book>>,
    onSeriesClick: (String) -> Unit,
    onDismissSearch: () -> Unit,
    modifier: Modifier = Modifier
) {
    val scope = rememberCoroutineScope()

    LaunchedEffect(pagerState.currentPage, statusFilter) {
        onClearSelection()
    }

    Column(
        modifier = modifier.fillMaxSize(),
        content = {
            ListSelectionTopRow(
                visible = selectedBooks.isNotEmpty(),
                selectionCount = selectedBooks.size,
                onClearSelection = onClearSelection,
                onSelectAll = { onSelectAll(pagerState.currentPage) },
                onInvertSelection = { onInvertSelection(pagerState.currentPage) },
                onDelete = onDeleteSelected,
                additionalIcons = {
                    IconButton(onClick = onAssignSeries) {
                        Icon(
                            imageVector = Icons.Rounded.CollectionsBookmark,
                            contentDescription = stringResource(LLString.assignSeries)
                        )
                    }
                }
            )

            PrimaryScrollableTabRow(
                selectedTabIndex = pagerState.currentPage,
                tabs = {
                    tabLabels.forEachIndexed { index, type ->
                        Tab(
                            selected = index == pagerState.currentPage,
                            onClick = {
                                scope.launch { pagerState.scrollToPage(index) }
                            },
                            content = {
                                Text(
                                    text = type,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis,
                                    modifier = Modifier.padding(16.dp)
                                )
                            }
                        )
                    }
                }
            )

            BookListStatusFilterRow(
                selectedFilter = statusFilter,
                onFilterSelected = onFilterSelected
            )

            HorizontalPager(
                state = pagerState,
                pageContent = { tabIndex ->
                    if (groupBySeries) {
                        val groupsFlow by remember(tabIndex, sorting, statusFilter) {
                            derivedStateOf {
                                getBookGroups(tabIndex, sorting, statusFilter)
                            }
                        }
                        val grouping by groupsFlow.collectAsState(
                            initial = SeriesGrouping(emptyList(), emptyList())
                        )

                        GroupedBookListView(
                            grouping = grouping,
                            selectedBookIds = selectedBooks,
                            covers = covers,
                            onSeriesClick = onSeriesClick,
                            onBookClick = onBookClick,
                            onBookLongClick = onItemLongClick,
                            onBookDelete = onItemDelete,
                            onBookEdit = onItemEdit
                        )
                    } else {
                        val booksFlow by remember(tabIndex, sorting, statusFilter) {
                            derivedStateOf {
                                getBooks(tabIndex, sorting, statusFilter)
                            }
                        }
                        val books by booksFlow.collectAsState(emptyList())

                        when (listViewMode) {
                            BookViewMode.LIST_VIEW -> {
                                BookListView(
                                    books = books,
                                    selectedBookIds = selectedBooks,
                                    covers = covers,
                                    onItemClick = onBookClick,
                                    onItemLongClick = onItemLongClick,
                                    onItemDelete = onItemDelete,
                                    onItemEdit = onItemEdit,
                                    modifier = Modifier
                                )
                            }

                            BookViewMode.GRID_VIEW -> {
                                BookGridView(
                                    books = books,
                                    selectedBookIds = selectedBooks,
                                    covers = covers,
                                    onItemClick = onBookClick,
                                    onItemLongClick = onItemLongClick,
                                    modifier = Modifier.padding(4.dp)
                                )
                            }
                        }
                    }
                }
            )
        }
    )

    BooklistBottomSheet(
        visible = isSearching,
        onDismissSearchSheet = onDismissSearch,
        onSearch = { query ->
            onSearch(query, pagerState.currentPage, statusFilter)
        },
        covers = covers,
        onDeleteBook = onItemDelete,
        onItemClick = onItemClick,
        onEditBook = onItemEdit
    )
}

@Composable
private fun BookListStatusFilterRow(
    selectedFilter: StatusFilter,
    onFilterSelected: (StatusFilter) -> Unit
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .background(MaterialTheme.colorScheme.surface)
            .horizontalScroll(rememberScrollState())
            .padding(horizontal = 8.dp, vertical = 4.dp),
        horizontalArrangement = Arrangement.spacedBy(8.dp)
    ) {
        StatusFilter.entries.forEach { filter ->
            FilterChip(
                selected = filter == selectedFilter,
                onClick = { onFilterSelected(filter) },
                label = { Text(text = filter.value) }
            )
        }
    }
}

@Preview(showBackground = true, showSystemUi = true)
@Composable
private fun BookListContentPreview() {
    val tabLabels = Book.Companion.BookType.entries.map { it.strName }
    val pagerState = rememberPagerState(initialPage = 0, pageCount = { tabLabels.size })

    Scaffold { paddingValues ->
        ScreenContent(
            modifier = Modifier.padding(paddingValues),
            statusFilter = StatusFilter.ALL,
            sorting = Sorting.ALPHABETICAL,
            listViewMode = BookViewMode.LIST_VIEW,
            groupBySeries = false,
            tabLabels = tabLabels,
            pagerState = pagerState,
            selectedBooks = emptyList(),
            covers = emptyMap(),
            isSearching = false,
            onFilterSelected = {},
            onItemClick = {},
            onBookClick = {},
            onItemLongClick = {},
            onItemDelete = {},
            onItemEdit = {},
            onClearSelection = {},
            onSelectAll = {},
            onInvertSelection = {},
            onDeleteSelected = {},
            onAssignSeries = {},
            onSearch = { _, _, _ -> flowOf(emptyList()) },
            getBooks = { _, _, _ ->
                flowOf(
                    listOf(
                        Book(
                            title = "Hello World",
                            author = "John Smith",
                            pagesRead = 100,
                            pageCount = 500
                        )
                    )
                )
            },
            getBookGroups = { _, _, _ ->
                flowOf(SeriesGrouping(emptyList(), emptyList()))
            },
            onSeriesClick = {},
            onDismissSearch = {}
        )
    }
}
