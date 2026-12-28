package com.enoch02.reader

import android.content.Intent
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.WindowInsetsSides
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.only
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.wrapContentWidth
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyListState
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.FilterChip
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.SnackbarResult
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.State
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateMapOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshotFlow
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.dp
import androidx.hilt.lifecycle.viewmodel.compose.hiltViewModel
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.composables.core.Thumb
import com.composables.core.ThumbVisibility
import com.composables.core.VerticalScrollbar
import com.composeunstyled.UnstyledScrollArea
import com.composeunstyled.rememberScrollAreaState
import com.enoch02.database.model.LLDocument
import com.enoch02.database.model.ReaderFilter
import com.enoch02.reader.components.NoDocumentView
import com.enoch02.reader.components.ReaderListItem
import com.enoch02.reader.components.ReaderListSortOptionsAlert
import com.enoch02.reader.components.ReaderSearchBottomSheet
import com.enoch02.reader.components.ReaderSeriesHeader
import com.enoch02.reader.components.ReaderTopAppBar
import com.enoch02.resources.LLString
import com.enoch02.resources.composables.ListSelectionTopRow
import com.enoch02.series.toSeriesProgressItem
import com.enoch02.viewer.LLDocumentActivity
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.drop
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import kotlin.time.Duration.Companion.seconds

@Composable
fun ReaderListScreen(
    modifier: Modifier,
    viewModel: ReaderListViewModel = hiltViewModel(),
    onScanForDocs: () -> Unit,
    snackbarHostState: SnackbarHostState
) {
    val context = LocalContext.current
    val chooserTitle = stringResource(LLString.chooserTitle)
    val selectedDocumentsState = viewModel.selectedDocuments.collectAsStateWithLifecycle()
    val filter by viewModel.filter.collectAsStateWithLifecycle()
    val sorting by viewModel.sorting.collectAsStateWithLifecycle()
    val groupBySeries by viewModel.groupBySeries.collectAsStateWithLifecycle()
    val arrangedDocs by viewModel.documentsState.collectAsStateWithLifecycle()
    val groupedDocs by viewModel.groupedDocumentsState.collectAsStateWithLifecycle()
    val searchResults by viewModel.searchResults.collectAsStateWithLifecycle()
    val trackedDocumentIds by viewModel.trackedDocumentIds.collectAsStateWithLifecycle()
    val covers by viewModel.covers.collectAsStateWithLifecycle()
    val listState = rememberLazyListState()
    val coroutineScope = rememberCoroutineScope()
    var showReaderListSortOptions by rememberSaveable { mutableStateOf(false) }
    var isSearching by rememberSaveable { mutableStateOf(false) }
    val pendingScrollToTop = rememberSaveable { mutableStateOf(false) }
    val lifeCycleOwner = LocalLifecycleOwner.current

    DisposableEffect(lifeCycleOwner) {
        val observer = LifecycleEventObserver { _, event ->
            if (event == Lifecycle.Event.ON_RESUME && pendingScrollToTop.value) {
                pendingScrollToTop.value = false

                coroutineScope.launch {
                    listState.animateScrollToItem(0)
                }
            }
        }

        lifeCycleOwner.lifecycle.addObserver(observer)

        onDispose {
            lifeCycleOwner.lifecycle.removeObserver(observer)
        }
    }

    val deletionFailedSnackbar: (message: String, document: LLDocument) -> Unit =
        remember(coroutineScope, snackbarHostState, viewModel) {
            { message, document ->
                coroutineScope.launch {
                    val result = snackbarHostState.showSnackbar(
                        message = message,
                        actionLabel = "Remove",
                        withDismissAction = true
                    )

                    when (result) {
                        SnackbarResult.Dismissed -> {}
                        SnackbarResult.ActionPerformed -> {
                            viewModel.deleteDocumentEntry(document)
                        }
                    }
                }
            }
        }

    val openDocument: (LLDocument) -> Unit = { document ->
        viewModel.createBookListEntry(document)
        pendingScrollToTop.value = true

        val intent =
            Intent(context, LLDocumentActivity::class.java)
                .apply {
                    action = Intent.ACTION_VIEW
                    data = document.contentUri
                    putExtra("id", document.id)
                }
        context.startActivity(intent)
    }

    val listItemClicked: (LLDocument) -> Unit = { document ->
        val id = document.id

        if (viewModel.hasSelectedDocuments() && !viewModel.isDocumentSelected(id)) { // in item selection mode
            viewModel.addToSelectedDocs(id)
        } else {
            if (viewModel.isDocumentSelected(id)) {  // remove selection
                viewModel.removeFromSelectedBooks(id)
            } else {
                openDocument(document)
            }
        }
    }
    val shareDocument: (LLDocument) -> Unit = { document ->
        coroutineScope.launch {
            val uri = document.contentUri
            val mimeType = withContext(Dispatchers.IO) {
                uri?.let { context.contentResolver.getType(it) }
            }
            val intent = Intent().addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION).apply {
                action = Intent.ACTION_SEND
                putExtra(Intent.EXTRA_STREAM, uri)
                type = mimeType
            }

            context.startActivity(
                Intent.createChooser(
                    intent,
                    chooserTitle
                )
            )
        }
    }
    val deleteDocument: (LLDocument) -> Unit = { document ->
        coroutineScope.launch {
            viewModel.deleteDocument(document)
                .onFailure { error ->
                    deletionFailedSnackbar(error.message.toString(), document)
                }
        }
    }

    LaunchedEffect(Unit) {
        snapshotFlow { sorting to filter }
            .drop(1)
            .collect {
                listState.animateScrollToItem(0)
            }
    }

    Scaffold(
        modifier = modifier,
        topBar = {
            ReaderTopAppBar(
                groupBySeries = groupBySeries,
                onToggleGroupBySeries = { viewModel.updateGroupBySeries(!groupBySeries) },
                onSearch = { isSearching = true },
                onShowSorting = { showReaderListSortOptions = true }
            )
        },
        contentWindowInsets = WindowInsets.safeDrawing.only(WindowInsetsSides.Horizontal),
        content = { paddingValues ->
            ScreenContent(
                modifier = Modifier.padding(paddingValues),
                documentsState = arrangedDocs,
                groupedDocumentsState = groupedDocs,
                groupBySeries = groupBySeries,
                selectedDocumentsState = selectedDocumentsState,
                searchResults = searchResults,
                trackedDocumentIds = trackedDocumentIds,
                covers = covers,
                filter = filter,
                isSearching = isSearching,
                listState = listState,
                onDocumentClick = listItemClicked,
                onResumeDocument = openDocument,
                onDocumentLongClick = { document ->
                    viewModel.addToSelectedDocs(document.id)
                },
                onClearSelection = { viewModel.clearSelectedDocs() },
                onSelectAll = { viewModel.selectAllDocuments() },
                onInvertSelection = { viewModel.invertSelection() },
                onDeleteSelected = { viewModel.deleteSelectedDocs() },
                onScanForDocs = onScanForDocs,
                onAddToFavoritesClicked = { viewModel.toggleFavoriteStatus(it) },
                onMarkAsReadClicked = { viewModel.toggleDocumentReadStatus(it) },
                onAddToBookList = { viewModel.createBookListEntry(it) },
                onRemoveFromBookList = { viewModel.removeBookListEntry(it) },
                onToggleAutoTracking = { viewModel.toggleDocumentAutoTracking(it) },
                onShare = shareDocument,
                onDeleteDocument = deleteDocument,
                onSearchQueryChange = { viewModel.updateSearchQuery(it) },
                onDismissSearch = {
                    viewModel.updateSearchQuery("")
                    isSearching = false
                },
                onSearchResultClick = { document ->
                    viewModel.updateSearchQuery("")
                    isSearching = false
                    listItemClicked(document)
                },
                onFilterSelected = viewModel::changeFilter
            )
        }
    )

    ReaderListSortOptionsAlert(
        showReaderListSortOptions = showReaderListSortOptions,
        currentReaderListSorting = sorting,
        onDismiss = { showReaderListSortOptions = false },
        onSortingClicked = { picked ->
            showReaderListSortOptions = false
            viewModel.updateSorting(picked)
        }
    )
}

@Composable
private fun ScreenContent(
    documentsState: DocumentsState,
    groupedDocumentsState: GroupedDocumentsState,
    groupBySeries: Boolean,
    selectedDocumentsState: State<Set<String>>,
    searchResults: List<LLDocument>,
    trackedDocumentIds: Set<String>,
    covers: Map<String, String?>,
    filter: ReaderFilter,
    isSearching: Boolean,
    listState: LazyListState,
    onDocumentClick: (LLDocument) -> Unit,
    onResumeDocument: (LLDocument) -> Unit,
    onDocumentLongClick: (LLDocument) -> Unit,
    onClearSelection: () -> Unit,
    onSelectAll: () -> Unit,
    onInvertSelection: () -> Unit,
    onDeleteSelected: () -> Unit,
    onScanForDocs: () -> Unit,
    onAddToFavoritesClicked: (LLDocument) -> Unit,
    onMarkAsReadClicked: (LLDocument) -> Unit,
    onAddToBookList: (LLDocument) -> Unit,
    onRemoveFromBookList: (String) -> Unit,
    onToggleAutoTracking: (LLDocument) -> Unit,
    onShare: (LLDocument) -> Unit,
    onDeleteDocument: (LLDocument) -> Unit,
    onSearchQueryChange: (String) -> Unit,
    onDismissSearch: () -> Unit,
    onSearchResultClick: (LLDocument) -> Unit,
    onFilterSelected: (ReaderFilter) -> Unit,
    modifier: Modifier = Modifier
) {
    val scrollAreaState = rememberScrollAreaState(listState)
    val expandedSeries = remember { mutableStateMapOf<String, Boolean>() }

    UnstyledScrollArea(
        state = scrollAreaState,
        modifier = modifier,
        content = {
            Column {
                ReaderSelectionTopRow(
                    selectedDocumentsState = selectedDocumentsState,
                    onClearSelection = onClearSelection,
                    onSelectAll = onSelectAll,
                    onInvertSelection = onInvertSelection,
                    onDelete = onDeleteSelected,
                )

                LazyColumn(
                    state = listState,
                    content = {
                        stickyHeader(key = "reader_filter_chips", contentType = "filter") {
                            ReaderFilterChipRow(
                                selectedFilter = filter,
                                onFilterSelected = onFilterSelected
                            )
                        }

                        if (groupBySeries) {
                            when (groupedDocumentsState) {
                                GroupedDocumentsState.Loading -> {
                                    item(key = "loading", contentType = "loading") {
                                        Box(
                                            modifier = Modifier.fillParentMaxSize(),
                                            contentAlignment = Alignment.Center
                                        ) { CircularProgressIndicator() }
                                    }
                                }

                                is GroupedDocumentsState.Loaded -> {
                                    val grouping = groupedDocumentsState.grouping
                                    if (grouping.groups.isEmpty() && grouping.ungrouped.isEmpty()) {
                                        item(key = "no_documents", contentType = "empty") {
                                            NoDocumentView(
                                                filter = filter,
                                                onScanForDocs = onScanForDocs,
                                                modifier = Modifier.fillParentMaxSize()
                                            )
                                        }
                                    } else {
                                        grouping.groups.forEach { group ->
                                            val isExpanded =
                                                expandedSeries[group.normalizedName] == true
                                            val resumeDocument = group.items.firstOrNull {
                                                !it.toSeriesProgressItem().isCompleted
                                            }

                                            item(
                                                key = "series-${group.normalizedName}",
                                                contentType = "series"
                                            ) {
                                                ReaderSeriesHeader(
                                                    group = group,
                                                    coverPath = group.items.firstOrNull()
                                                        ?.cover
                                                        ?.let { covers[it] },
                                                    expanded = isExpanded,
                                                    onToggle = {
                                                        expandedSeries[group.normalizedName] =
                                                            !isExpanded
                                                    },
                                                    onResume = resumeDocument?.let { document ->
                                                        { onResumeDocument(document) }
                                                    },
                                                    modifier = Modifier.padding(
                                                        horizontal = 8.dp,
                                                        vertical = 4.dp
                                                    )
                                                )
                                            }

                                            if (isExpanded) {
                                                items(
                                                    items = group.items,
                                                    key = { document -> document.id },
                                                    contentType = { "document" }
                                                ) { document ->
                                                    ReaderDocumentRow(
                                                        document = document,
                                                        showDivider = true,
                                                        selectedDocumentsState = selectedDocumentsState,
                                                        trackedDocumentIds = trackedDocumentIds,
                                                        covers = covers,
                                                        onDocumentClick = onDocumentClick,
                                                        onDocumentLongClick = onDocumentLongClick,
                                                        onAddToFavoritesClicked = onAddToFavoritesClicked,
                                                        onMarkAsReadClicked = onMarkAsReadClicked,
                                                        onAddToBookList = onAddToBookList,
                                                        onRemoveFromBookList = onRemoveFromBookList,
                                                        onToggleAutoTracking = onToggleAutoTracking,
                                                        onShare = onShare,
                                                        onDeleteDocument = onDeleteDocument
                                                    )
                                                }
                                            }
                                        }

                                        if (grouping.ungrouped.isNotEmpty()) {
                                            item(
                                                key = "ungrouped-header",
                                                contentType = "header"
                                            ) {
                                                Text(
                                                    text = stringResource(LLString.ungroupedBooks),
                                                    style = MaterialTheme.typography.titleMedium,
                                                    modifier = Modifier.padding(
                                                        horizontal = 12.dp,
                                                        vertical = 8.dp
                                                    )
                                                )
                                            }

                                            items(
                                                items = grouping.ungrouped,
                                                key = { document -> document.id },
                                                contentType = { "document" }
                                            ) { document ->
                                                ReaderDocumentRow(
                                                    document = document,
                                                    showDivider = true,
                                                    selectedDocumentsState = selectedDocumentsState,
                                                    trackedDocumentIds = trackedDocumentIds,
                                                    covers = covers,
                                                    onDocumentClick = onDocumentClick,
                                                    onDocumentLongClick = onDocumentLongClick,
                                                    onAddToFavoritesClicked = onAddToFavoritesClicked,
                                                    onMarkAsReadClicked = onMarkAsReadClicked,
                                                    onAddToBookList = onAddToBookList,
                                                    onRemoveFromBookList = onRemoveFromBookList,
                                                    onToggleAutoTracking = onToggleAutoTracking,
                                                    onShare = onShare,
                                                    onDeleteDocument = onDeleteDocument
                                                )
                                            }
                                        }
                                    }
                                }
                            }
                        } else {
                            when (documentsState) {
                                is DocumentsState.Loading -> {
                                    item(key = "loading", contentType = "loading") {
                                        Box(
                                            modifier = Modifier.fillParentMaxSize(),
                                            contentAlignment = Alignment.Center
                                        ) { CircularProgressIndicator() }
                                    }
                                }

                                is DocumentsState.Loaded -> {
                                    if (documentsState.documents.isEmpty()) {
                                        item(key = "no_documents", contentType = "empty") {
                                            NoDocumentView(
                                                filter = filter,
                                                onScanForDocs = onScanForDocs,
                                                modifier = Modifier.fillParentMaxSize()
                                            )
                                        }
                                    } else {
                                        itemsIndexed(
                                            items = documentsState.documents,
                                            key = { _, item -> item.id },
                                            contentType = { _, _ -> "document" },
                                            itemContent = { index, document ->
                                                ReaderDocumentRow(
                                                    document = document,
                                                    showDivider = index != documentsState.documents.lastIndex,
                                                    selectedDocumentsState = selectedDocumentsState,
                                                    trackedDocumentIds = trackedDocumentIds,
                                                    covers = covers,
                                                    onDocumentClick = onDocumentClick,
                                                    onDocumentLongClick = onDocumentLongClick,
                                                    onAddToFavoritesClicked = onAddToFavoritesClicked,
                                                    onMarkAsReadClicked = onMarkAsReadClicked,
                                                    onAddToBookList = onAddToBookList,
                                                    onRemoveFromBookList = onRemoveFromBookList,
                                                    onToggleAutoTracking = onToggleAutoTracking,
                                                    onShare = onShare,
                                                    onDeleteDocument = onDeleteDocument
                                                )
                                            }
                                        )
                                    }
                                }
                            }
                        }
                    },
                    modifier = Modifier.wrapContentWidth()
                )
            }

            VerticalScrollbar(
                modifier = Modifier
                    .align(Alignment.TopEnd)
                    .fillMaxHeight()
                    .width(8.dp),
                thumb = {
                    Thumb(
                        modifier = Modifier
                            .clip(RoundedCornerShape(4.dp))
                            .background(Color.LightGray),
                        thumbVisibility = ThumbVisibility.HideWhileIdle(
                            enter = fadeIn(),
                            exit = fadeOut(),
                            hideDelay = 0.5.seconds
                        )
                    )
                }
            )
        }
    )

    ReaderSearchBottomSheet(
        visible = isSearching,
        onDismiss = onDismissSearch,
        onQueryChange = onSearchQueryChange,
        searchResults = searchResults,
        covers = covers,
        trackedDocumentIds = trackedDocumentIds,
        onItemClick = onSearchResultClick,
        onAddToFavoritesClicked = onAddToFavoritesClicked,
        onMarkAsReadClicked = onMarkAsReadClicked,
        onAddToBookList = onAddToBookList,
        onRemoveFromBookList = onRemoveFromBookList,
        onToggleAutoTracking = onToggleAutoTracking,
        onDeleteDocument = onDeleteDocument,
        onShare = onShare
    )
}

@Composable
private fun ReaderDocumentRow(
    document: LLDocument,
    showDivider: Boolean,
    selectedDocumentsState: State<Set<String>>,
    trackedDocumentIds: Set<String>,
    covers: Map<String, String?>,
    onDocumentClick: (LLDocument) -> Unit,
    onDocumentLongClick: (LLDocument) -> Unit,
    onAddToFavoritesClicked: (LLDocument) -> Unit,
    onMarkAsReadClicked: (LLDocument) -> Unit,
    onAddToBookList: (LLDocument) -> Unit,
    onRemoveFromBookList: (String) -> Unit,
    onToggleAutoTracking: (LLDocument) -> Unit,
    onShare: (LLDocument) -> Unit,
    onDeleteDocument: (LLDocument) -> Unit,
) {
    val dividerColor = MaterialTheme.colorScheme.outlineVariant
    val selected by remember(document.id, selectedDocumentsState) {
        derivedStateOf { document.id in selectedDocumentsState.value }
    }

    ReaderListItem(
        document = document,
        documentInBookList = document.id in trackedDocumentIds,
        cover = covers[document.cover],
        modifier = Modifier
            .then(
                if (showDivider) {
                    Modifier.drawBehind {
                        val strokeWidth = 1.dp.toPx()
                        val y = size.height - strokeWidth / 2f
                        drawLine(
                            color = dividerColor,
                            start = Offset(0f, y),
                            end = Offset(size.width, y),
                            strokeWidth = strokeWidth
                        )
                    }
                } else {
                    Modifier
                }
            )
            .padding(1.dp)
            .then(
                if (selected) {
                    Modifier.border(
                        width = 2.dp,
                        color = MaterialTheme.colorScheme.primary,
                        shape = RoundedCornerShape(4.dp)
                    )
                } else {
                    Modifier
                }
            ),
        onClick = { onDocumentClick(document) },
        onLongClick = { onDocumentLongClick(document) },
        onAddToFavoritesClicked = { onAddToFavoritesClicked(document) },
        onMarkAsReadClicked = { onMarkAsReadClicked(document) },
        onAddToBookList = { onAddToBookList(document) },
        onRemoveFromBookList = { onRemoveFromBookList(document.id) },
        onToggleAutoTracking = { onToggleAutoTracking(document) },
        onShare = { onShare(document) },
        onDeleteDocument = { onDeleteDocument(document) }
    )
}

@Composable
private fun ReaderFilterChipRow(
    selectedFilter: ReaderFilter,
    onFilterSelected: (ReaderFilter) -> Unit
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .background(MaterialTheme.colorScheme.surface)
            .horizontalScroll(rememberScrollState())
            .padding(horizontal = 8.dp, vertical = 4.dp),
        horizontalArrangement = Arrangement.spacedBy(8.dp)
    ) {
        ReaderFilter.entries.forEach { filter ->
            FilterChip(
                selected = filter == selectedFilter,
                onClick = { onFilterSelected(filter) },
                label = { Text(text = filter.value) }
            )
        }
    }
}

@Composable
private fun ReaderSelectionTopRow(
    selectedDocumentsState: State<Set<String>>,
    onClearSelection: () -> Unit,
    onSelectAll: () -> Unit,
    onInvertSelection: () -> Unit,
    onDelete: () -> Unit,
) {
    val selectionCount = selectedDocumentsState.value.size
    ListSelectionTopRow(
        visible = selectionCount > 0,
        selectionCount = selectionCount,
        onClearSelection = onClearSelection,
        onSelectAll = onSelectAll,
        onInvertSelection = onInvertSelection,
        onDelete = onDelete,
    )
}

@Preview(showBackground = true, showSystemUi = true)
@Composable
private fun ReaderListContentPreview() {
    val listState = rememberLazyListState()
    val selectedDocumentsState = remember { mutableStateOf(emptySet<String>()) }
    val documents = listOf(
        LLDocument(
            id = "doc-1",
            contentUri = null,
            name = "The Colour of Magic",
            cover = "",
            author = "Terry Pratchett",
            pages = 288,
            currentPage = 102,
            sizeInMb = 1.4,
            lastRead = null,
            type = "EPUB",
            isFavorite = true
        ),
        LLDocument(
            id = "doc-2",
            contentUri = null,
            name = "Dune",
            cover = "",
            author = "Frank Herbert",
            pages = 412,
            currentPage = 412,
            sizeInMb = 2.1,
            lastRead = null,
            type = "PDF",
            isRead = true
        )
    )

    Scaffold { paddingValues ->
        ScreenContent(
            modifier = Modifier.padding(paddingValues),
            documentsState = DocumentsState.Loaded(documents),
            groupedDocumentsState = GroupedDocumentsState.Loading,
            groupBySeries = false,
            selectedDocumentsState = selectedDocumentsState,
            searchResults = emptyList(),
            trackedDocumentIds = setOf("doc-1"),
            covers = emptyMap(),
            filter = ReaderFilter.ALL,
            isSearching = false,
            listState = listState,
            onDocumentClick = {},
            onResumeDocument = {},
            onDocumentLongClick = {},
            onClearSelection = {},
            onSelectAll = {},
            onInvertSelection = {},
            onDeleteSelected = {},
            onScanForDocs = {},
            onAddToFavoritesClicked = {},
            onMarkAsReadClicked = {},
            onAddToBookList = {},
            onRemoveFromBookList = {},
            onToggleAutoTracking = {},
            onShare = {},
            onDeleteDocument = {},
            onSearchQueryChange = {},
            onDismissSearch = {},
            onSearchResultClick = {},
            onFilterSelected = {}
        )
    }
}
