package com.enoch02.reader

import android.content.Intent
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.wrapContentWidth
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.SnackbarResult
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.State
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import androidx.hilt.navigation.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.composables.core.Thumb
import com.composables.core.ThumbVisibility
import com.composables.core.VerticalScrollbar
import com.composables.core.rememberScrollAreaState
import com.composeunstyled.UnstyledScrollArea
import com.enoch02.database.model.LLDocument
import com.enoch02.database.model.ReaderFilter
import com.enoch02.database.model.ReaderSorting
import com.enoch02.reader.components.NoDocumentView
import com.enoch02.reader.components.ReaderListItem
import com.enoch02.reader.components.ReaderSearchBottomSheet
import com.enoch02.resources.LLString
import com.enoch02.resources.composables.ListSelectionTopRow
import com.enoch02.viewer.LLDocumentActivity
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import kotlin.time.Duration.Companion.seconds

@Composable
fun ReaderListScreen(
    modifier: Modifier,
    viewModel: ReaderListViewModel = hiltViewModel(),
    sorting: ReaderSorting,
    filter: ReaderFilter,
    isSearching: Boolean,
    onScanForDocs: () -> Unit,
    onDismissSearching: () -> Unit,
    snackbarHostState: SnackbarHostState
) {
    val context = LocalContext.current
    val chooserTitle = stringResource(LLString.chooserTitle)
    val dividerColor = MaterialTheme.colorScheme.outlineVariant
    val selectedDocumentsState = viewModel.selectedDocuments.collectAsStateWithLifecycle()
    val arrangedDocs by viewModel.documentsState.collectAsStateWithLifecycle()
    val searchResults by viewModel.searchResults.collectAsStateWithLifecycle()
    val trackedDocumentIds by viewModel.trackedDocumentIds.collectAsStateWithLifecycle()
    val covers by viewModel.covers.collectAsStateWithLifecycle()
    val listState = rememberLazyListState()
    val scrollAreaState = rememberScrollAreaState(listState)
    val coroutineScope = rememberCoroutineScope()
    var scrollToTheTippyTop by rememberSaveable { mutableStateOf(false) }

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

    val listItemClicked = { document: LLDocument ->
        val id = document.id

        if (viewModel.hasSelectedDocuments() && !viewModel.isDocumentSelected(id)) { // in item selection mode
            viewModel.addToSelectedDocs(id)
        } else {
            if (viewModel.isDocumentSelected(id)) {  // remove selection
                viewModel.removeFromSelectedBooks(id)
            } else {
                scrollToTheTippyTop = true
                viewModel.createBookListEntry(document)

                val intent =
                    Intent(context, LLDocumentActivity::class.java)
                        .apply {
                            action = Intent.ACTION_VIEW
                            data = document.contentUri
                            putExtra("id", document.id)
                        }
                context.startActivity(intent)
            }
        }
    }
    val shareDocument = { document: LLDocument ->
        coroutineScope.launch {
            val uri = document.contentUri
            val mimeType = withContext(Dispatchers.IO) {
                uri?.let { context.contentResolver.getType(it) }
            }
            val intent = Intent().apply {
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

    LaunchedEffect(sorting, filter) {
        scrollToTheTippyTop = true
        viewModel.updateQuery(sorting, filter)
    }

    LaunchedEffect(scrollToTheTippyTop) {
        if (scrollToTheTippyTop) {
            listState.scrollToItem(0)
            scrollToTheTippyTop = false
        }
    }

    when (val docList = arrangedDocs) {
        is DocumentsState.Loading -> {
            Box(
                modifier = Modifier.fillMaxSize(),
                contentAlignment = Alignment.Center,
                content = { CircularProgressIndicator() }
            )
        }

        is DocumentsState.Loaded -> {
            if (docList.documents.isEmpty()) {
                NoDocumentView(
                    filter = filter,
                    onScanForDocs = onScanForDocs
                )
            } else {
                UnstyledScrollArea(state = scrollAreaState,
                    modifier = modifier,
                    content = {
                        Column {
                            ReaderSelectionTopRow(
                                selectedDocumentsState = selectedDocumentsState,
                                onClearSelection = { viewModel.clearSelectedDocs() },
                                onSelectAll = { viewModel.selectAllDocuments() },
                                onInvertSelection = { viewModel.invertSelection() },
                                onDelete = { viewModel.deleteSelectedDocs() },
                            )

                            LazyColumn(
                                state = listState,
                                content = {
                                    itemsIndexed(
                                        items = docList.documents,
                                        key = { _, item -> item.id },
                                        contentType = { _, _ -> "document" },
                                        itemContent = { index, document ->
                                            val selected by remember(
                                                document.id,
                                                selectedDocumentsState
                                            ) {
                                                derivedStateOf {
                                                    document.id in selectedDocumentsState.value
                                                }
                                            }

                                            val showDivider =
                                                index != docList.documents.lastIndex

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
                                                onClick = {
                                                    listItemClicked(document)
                                                },
                                                onLongClick = {
                                                    viewModel.addToSelectedDocs(document.id)
                                                },
                                                onAddToFavoritesClicked = {
                                                    viewModel.toggleFavoriteStatus(document)
                                                },
                                                onMarkAsReadClicked = {
                                                    viewModel.toggleDocumentReadStatus(
                                                        document
                                                    )
                                                },
                                                onAddToBookList = {
                                                    viewModel.createBookListEntry(document)
                                                },
                                                onRemoveFromBookList = {
                                                    viewModel.removeBookListEntry(document.id)
                                                },
                                                onToggleAutoTracking = {
                                                    viewModel.toggleDocumentAutoTracking(
                                                        document
                                                    )
                                                },
                                                onShare = {
                                                    shareDocument(document)
                                                },
                                                onDeleteDocument = {
                                                    coroutineScope.launch {
                                                        viewModel.deleteDocument(document)
                                                            .onFailure { error ->
                                                                deletionFailedSnackbar(
                                                                    error.message.toString(),
                                                                    document
                                                                )
                                                            }
                                                    }
                                                }
                                            )
                                        }
                                    )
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
                    })

                ReaderSearchBottomSheet(
                    visible = isSearching,
                    onDismiss = {
                        viewModel.updateSearchQuery("")
                        onDismissSearching()
                    },
                    onQueryChange = { viewModel.updateSearchQuery(it) },
                    searchResults = searchResults,
                    covers = covers,
                    trackedDocumentIds = trackedDocumentIds,
                    onItemClick = {
                        viewModel.updateSearchQuery("")
                        onDismissSearching()
                        listItemClicked(it)
                    },
                    onAddToFavoritesClicked = { viewModel.toggleFavoriteStatus(it) },
                    onMarkAsReadClicked = { viewModel.toggleDocumentReadStatus(it) },
                    onAddToBookList = { viewModel.createBookListEntry(it) },
                    onRemoveFromBookList = { viewModel.removeBookListEntry(it) },
                    onToggleAutoTracking = { viewModel.toggleDocumentAutoTracking(it) },
                    onDeleteDocument = {
                        coroutineScope.launch {
                            viewModel.deleteDocument(it)
                                .onFailure { error ->
                                    deletionFailedSnackbar(error.message.toString(), it)
                                }
                        }
                    },
                    onShare = { shareDocument(it) }
                )
            }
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
