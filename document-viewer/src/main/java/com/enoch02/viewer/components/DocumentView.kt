package com.enoch02.viewer.components

import android.content.Intent
import android.net.Uri
import android.os.FileUriExposedException
import android.view.KeyEvent
import android.widget.Toast
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.AnimatedContent
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Warning
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.DrawerValue
import androidx.compose.material3.Icon
import androidx.compose.material3.ListItem
import androidx.compose.material3.ListItemDefaults
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalDrawerSheet
import androidx.compose.material3.ModalNavigationDrawer
import androidx.compose.material3.Slider
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.rememberDrawerState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshotFlow
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.platform.LocalWindowInfo
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.unit.dp
import androidx.core.net.toUri
import androidx.core.view.ViewCompat
import com.artifex.mupdf.fitz.Link
import com.composables.core.ScrollArea
import com.composables.core.Thumb
import com.composables.core.VerticalScrollbar
import com.composables.core.rememberScrollAreaState
import com.enoch02.resources.mupdf.model.Item
import com.enoch02.resources.mupdf.model.LinkItem
import com.enoch02.resources.mupdf.model.SearchResult
import com.enoch02.settings.PageScaleMode
import com.enoch02.settings.ReadingDirection
import com.enoch02.settings.ReadingMode
import com.enoch02.settings.SettingsRepository
import com.enoch02.viewer.LLDocumentActivity
import com.enoch02.viewer.LLDocumentViewModel
import com.enoch02.viewer.R
import com.enoch02.viewer.model.ComicInfoLoadState
import com.enoch02.viewer.model.ContentState
import com.enoch02.viewer.model.NextEntryPromptPolicy
import com.enoch02.viewer.model.PageImageExport
import com.enoch02.viewer.model.effectiveReadingMode
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.launch
import me.saket.telephoto.zoomable.ZoomSpec
import me.saket.telephoto.zoomable.rememberZoomableState
import me.saket.telephoto.zoomable.zoomable
import kotlin.math.roundToInt

@Composable
fun DocumentView(
    viewModel: LLDocumentViewModel,
    uri: Uri,
    mimeType: String?,
    documentId: String?,
    closeViewAction: () -> Unit,
    onBarsVisibilityChanged: (Boolean) -> Unit = {},
) {
    val context = LocalContext.current
    val coroutineScope = rememberCoroutineScope()
    val exportPageSuccess = stringResource(R.string.export_page_success)
    val exportPageFailed = stringResource(R.string.export_page_failed)
    val applyToSeriesSuccess = stringResource(R.string.apply_to_series_success)
    val volumePaging by viewModel.getPreference(SettingsRepository.BooleanPreferenceType.VOLUME_BTN_PAGING)
        .collectAsState(initial = false)
    val readerPreferences by viewModel.readerPreferences.collectAsState()
    var showReaderSettings by remember { mutableStateOf(false) }
    var showDocumentInfo by remember { mutableStateOf(false) }
    LaunchedEffect(showDocumentInfo) {
        if (showDocumentInfo) {
            viewModel.loadComicInfoIfNeeded()
        }
    }
    var exportPageIndex by remember { mutableStateOf(0) }
    val exportPageLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.CreateDocument(PageImageExport.PNG_MIME_TYPE),
        onResult = { uri ->
            if (uri != null) {
                coroutineScope.launch {
                    val exported = viewModel.exportPageAsImage(
                        index = exportPageIndex,
                        uri = uri,
                        contentResolver = context.contentResolver,
                    )
                    Toast.makeText(
                        context,
                        if (exported) exportPageSuccess else exportPageFailed,
                        Toast.LENGTH_SHORT
                    ).show()
                }
            }
        }
    )

    LaunchedEffect(Unit) {
        viewModel.initDocument(
            context = context,
            uri = uri,
            mimeType = mimeType,
            id = documentId
        )
    }

    AnimatedContent(
        targetState = viewModel.contentState,
        label = ""
    ) { state ->
        when (state) {
            ContentState.LOADING -> {
                Box(
                    modifier = Modifier
                        .fillMaxSize(),
                    contentAlignment = Alignment.Center,
                    content = {
                        CircularProgressIndicator()
                    }
                )
            }

            ContentState.NOT_LOADING -> {
                var showBars by rememberSaveable {
                    mutableStateOf(viewModel.showBarsInit)
                }

                LaunchedEffect(showBars) {
                    onBarsVisibilityChanged(showBars)
                }

                val pageCount = viewModel.pageCount
                val viewportWidthDp = LocalWindowInfo.current.containerDpSize.width.value
                    .roundToInt()
                val readingMode = effectiveReadingMode(
                    capabilities = viewModel.documentFormatCapabilities,
                    requested = readerPreferences.readingMode,
                    viewportWidthDp = viewportWidthDp,
                )
                val readingDirection = readerPreferences.readingDirection
                val useVerticalScroll = readingMode == ReadingMode.VERTICAL_SCROLL
                val pagerHost = if (!useVerticalScroll) {
                    rememberReaderPagerHostState(
                        pageCount = pageCount,
                        mode = readingMode,
                        direction = readingDirection,
                        keepCoverSingle = readerPreferences.keepCoverSingle,
                        initialPage = viewModel.currentPage,
                    )
                } else {
                    null
                }
                val verticalHost = if (useVerticalScroll) {
                    rememberReaderVerticalHostState(
                        pageCount = pageCount,
                        initialPage = viewModel.currentPage,
                    )
                } else {
                    null
                }
                val currentReaderPage = verticalHost?.currentPage
                    ?: pagerHost?.currentPage
                    ?: 0
                var visibleReaderPages by remember(useVerticalScroll, pagerHost, verticalHost) {
                    mutableStateOf(
                        verticalHost?.let { host -> listOf(host.currentPage) }
                            ?: pagerHost?.currentGroup?.pages.orEmpty()
                    )
                }
                val navigateToPage: suspend (Int) -> Unit = { page ->
                    if (verticalHost != null) {
                        verticalHost.scrollToPage(page)
                    } else {
                        pagerHost?.scrollToPage(page)
                    }
                }
                val navigateAdjacent: suspend (Boolean) -> Unit = { forward ->
                    if (verticalHost != null) {
                        verticalHost.scrollToAdjacentPage(forward)
                    } else {
                        pagerHost?.scrollToAdjacentPage(forward)
                    }
                }
                val openNextSeriesEntry: () -> Unit = {
                    coroutineScope.launch {
                        val next = viewModel.prepareNextSeriesDocument()
                            ?: return@launch
                        val uri = next.contentUri ?: return@launch
                        val intent = Intent(
                            context,
                            LLDocumentActivity::class.java
                        ).apply {
                            action = Intent.ACTION_VIEW
                            data = uri
                            putExtra("id", next.id)
                        }
                        context.startActivity(intent)
                        closeViewAction()
                    }
                }
                val drawerState = rememberDrawerState(initialValue = DrawerValue.Closed)
                val searchResults = viewModel.searchResults
                val links = viewModel.documentLinks
                val onLinkClick: (Link) -> Unit = { link ->
                    if (link.isExternal) {
                        val intent = Intent(Intent.ACTION_VIEW, link.uri.toUri())
                        try {
                            context.startActivity(intent)
                        } catch (x: FileUriExposedException) {
                            Toast.makeText(
                                context,
                                "Android does not allow following file:// link: " + link.uri,
                                Toast.LENGTH_LONG
                            ).show()
                        } catch (x: Throwable) {
                            Toast.makeText(
                                context,
                                x.message,
                                Toast.LENGTH_LONG
                            ).show()
                        }
                    } else {
                        viewModel.pushToHistory(viewModel.currentPage)
                        coroutineScope.launch {
                            viewModel.getPageIndexFromLink(link)?.let { page ->
                                navigateToPage(page)
                            }
                        }
                    }
                }

                val nextSeriesDocument = viewModel.nextSeriesDocument
                var lastNextSeriesDocumentName by remember { mutableStateOf("") }
                LaunchedEffect(nextSeriesDocument) {
                    if (nextSeriesDocument != null) {
                        lastNextSeriesDocumentName = nextSeriesDocument.name
                    }
                }
                val showNextSeriesEntry = NextEntryPromptPolicy.shouldShow(
                    pageCount = pageCount,
                    visiblePages = visibleReaderPages,
                    hasNextDocument = nextSeriesDocument != null,
                    ratingPromptVisible = viewModel.askForRating,
                )
                val nextSeriesDocumentName =
                    nextSeriesDocument?.name ?: lastNextSeriesDocumentName

                val keepCoverSingle = readerPreferences.keepCoverSingle
                LaunchedEffect(
                    useVerticalScroll,
                    pagerHost,
                    verticalHost,
                    pageCount,
                    readingMode,
                    readingDirection,
                    keepCoverSingle,
                ) {
                    snapshotFlow {
                        val currentPage = verticalHost?.currentPage
                            ?: pagerHost?.currentPage
                            ?: 0
                        val visiblePages = if (verticalHost != null) {
                            verticalHost.visiblePages()
                        } else {
                            pagerHost?.currentGroup?.pages.orEmpty()
                        }
                        currentPage to visiblePages
                    }
                        .distinctUntilChanged()
                        .collect { (currentPage, visiblePages) ->
                            visibleReaderPages = visiblePages
                            viewModel.currentPage = currentPage
                            viewModel.updateVisiblePages(
                                visiblePages = visiblePages,
                                mode = readingMode,
                                direction = readingDirection,
                                keepCoverSingle = keepCoverSingle,
                            )
                            viewModel.updateDocumentData(
                                atEnd = NextEntryPromptPolicy.isLastPageVisible(
                                    pageCount,
                                    visiblePages,
                                ),
                            )
                        }
                }

                if (volumePaging) {
                    val volumeUpForwards = readingDirection == ReadingDirection.LEFT_TO_RIGHT
                    VolumeButtonDetector(
                        onVolumeUp = {
                            coroutineScope.launch {
                                navigateAdjacent(volumeUpForwards)
                            }
                        },
                        onVolumeDown = {
                            coroutineScope.launch {
                                navigateAdjacent(!volumeUpForwards)
                            }
                        }
                    )
                }

                ModalNavigationDrawer(
                    drawerState = drawerState,
                    gesturesEnabled = viewModel.hasOutline,
                    drawerContent = {
                        TableOfContentSheet(
                            chapterPage = currentReaderPage,
                            outline = viewModel.flatOutline,
                            onItemSelected = { page ->
                                coroutineScope.launch {
                                    navigateToPage(page)
                                    drawerState.close()
                                }
                            }
                        )
                    }
                ) {
                    Box(
                        modifier = Modifier
                            .background(Color.Black)
                            .fillMaxSize(),
                        contentAlignment = Alignment.Center
                    ) {
                        if (verticalHost != null) {
                            ReaderVerticalHost(
                                state = verticalHost,
                                modifier = Modifier.fillMaxSize(),
                            ) { pageIndex ->
                                key(pageIndex) {
                                    VerticalReaderPage(
                                        viewModel = viewModel,
                                        pageIndex = pageIndex,
                                        searchResults = searchResults,
                                        links = links,
                                        onToggleBars = { showBars = !showBars },
                                        onLinkClick = onLinkClick,
                                    )
                                }
                            }
                        } else if (pagerHost != null) {
                            ReaderPagerHost(
                                state = pagerHost,
                                beyondViewportPageCount = 1,
                                pageSpacing = 8.dp,
                                reverseLayout = readingDirection == ReadingDirection.RIGHT_TO_LEFT,
                            ) { _, group ->
                                Row(modifier = Modifier.fillMaxSize()) {
                                    group.visualPages(readingDirection).forEach { pageIndex ->
                                        key(pageIndex) {
                                            ReaderPage(
                                                viewModel = viewModel,
                                                pageIndex = pageIndex,
                                                searchResults = searchResults,
                                                links = links,
                                                onToggleBars = { showBars = !showBars },
                                                onLinkClick = onLinkClick,
                                                pageScaleMode = readerPreferences.pageScaleMode,
                                                modifier = Modifier
                                                    .weight(1f)
                                                    .fillMaxHeight(),
                                            )
                                        }
                                    }
                                }
                            }
                        }

                        ViewerTopBar(
                            modifier = Modifier.align(Alignment.TopCenter),
                            visible = showBars,
                            documentTitle = viewModel.getDocumentTitle(),
                            showLinks = viewModel.showLinks,
                            onLink = {
                                viewModel.toggleShowLinks()
                            },
                            searchQuery = viewModel.searchQuery,
                            onSearch = {
                                viewModel.startSearch(
                                    noResultAction = {
                                        Toast.makeText(
                                            context,
                                            "No match has been found",
                                            Toast.LENGTH_SHORT
                                        ).show()
                                    }
                                )
                            },
                            onSearchQueryChange = { newQuery ->
                                viewModel.searchQuery = newQuery
                            },
                            onPreviousSearchResult = {
                                coroutineScope.launch {
                                    viewModel.moveToPreviousSearchResult()
                                        ?.let { navigateToPage(it) }
                                }
                            },
                            onNextSearchResult = {
                                coroutineScope.launch {
                                    viewModel.moveToNextSearchResult()
                                        ?.let { navigateToPage(it) }
                                }
                            },
                            onHideResults = {
                                viewModel.showSearchResults = false
                            },
                            searchInProgress = viewModel.searchInProgress,
                            hasOutline = viewModel.hasOutline,
                            onOutline = {
                                coroutineScope.launch {
                                    drawerState.open()
                                }
                            },
                            onExportPage = {
                                exportPageIndex = viewModel.currentPage
                                exportPageLauncher.launch(
                                    PageImageExport.buildFileName(
                                        title = viewModel.getDocumentTitle(),
                                        pageNumber = viewModel.currentPage + 1,
                                    )
                                )
                            },
                            onViewDocInfo = {
                                showDocumentInfo = true
                            },
                            onSettings = {
                                showReaderSettings = true
                            }
                        )

                        if (pageCount > 0) {
                            ViewerBottomBar(
                                modifier = Modifier.align(Alignment.BottomCenter),
                                visible = showBars,
                                currentPage = viewModel.currentPage,
                                pageCount = pageCount,
                                onPageChange = { newPageIndex ->
                                    coroutineScope.launch {
                                        navigateToPage(newPageIndex)
                                    }
                                },
                                visitedPages = viewModel.visitedPages,
                                onPageJump = { pageIndex ->
                                    viewModel.pushToHistory(pageIndex)
                                },
                                onPopFromHistory = {
                                    viewModel.popFromHistory()
                                }
                            )
                        }

                        NextSeriesEntryOverlay(
                            visible = showNextSeriesEntry,
                            nextDocumentName = nextSeriesDocumentName,
                            onOpenNext = openNextSeriesEntry,
                            onDismiss = {
                                viewModel.dismissNextSeriesEntryPrompt()
                            },
                            modifier = Modifier
                                .align(Alignment.BottomCenter)
                                .navigationBarsPadding()
                                .padding(
                                    start = 16.dp,
                                    end = 16.dp,
                                    bottom = if (showBars) 136.dp else 16.dp,
                                ),
                        )
                    }
                }

                if (showReaderSettings) {
                    ReaderSettingsSheet(
                        preferences = readerPreferences,
                        capabilities = viewModel.documentFormatCapabilities,
                        viewportWidthDp = viewportWidthDp,
                        onReadingDirectionChange = { direction ->
                            viewModel.updateDocumentReaderPreferences { current ->
                                current.copy(readingDirection = direction)
                            }
                        },
                        onReadingModeChange = { mode ->
                            viewModel.updateDocumentReaderPreferences { current ->
                                current.copy(readingMode = mode)
                            }
                        },
                        onPageScaleModeChange = { scaleMode ->
                            viewModel.updateDocumentReaderPreferences { current ->
                                current.copy(pageScaleMode = scaleMode)
                            }
                        },
                        onKeepCoverSingleChange = { keepCoverSingle ->
                            viewModel.updateDocumentReaderPreferences { current ->
                                current.copy(keepCoverSingle = keepCoverSingle)
                            }
                        },
                        onApplyToSeries = if (viewModel.readerSeriesName != null) {
                            {
                                viewModel.applyReaderPreferencesToSeries()
                                Toast.makeText(
                                    context,
                                    applyToSeriesSuccess,
                                    Toast.LENGTH_SHORT
                                ).show()
                            }
                        } else {
                            null
                        },
                        onDismissRequest = { showReaderSettings = false },
                    )
                }

                if (viewModel.showRereadDialog) {
                    AlertDialog(
                        title = {
                            Text(stringResource(R.string.info))
                        },
                        text = {
                            Text(
                                stringResource(R.string.reread_book_msg),
                                textAlign = TextAlign.Justify
                            )
                        },
                        confirmButton = {
                            TextButton(
                                onClick = {
                                    coroutineScope.launch {
                                        viewModel.rereadBook()
                                        navigateToPage(viewModel.currentPage)
                                    }
                                },
                                content = {
                                    Text("Yes")
                                }
                            )
                        },
                        dismissButton = {
                            TextButton(
                                onClick = {
                                    viewModel.closeRereadDialog()
                                },
                                content = {
                                    Text("No")
                                }
                            )
                        },
                        onDismissRequest = {
                            viewModel.closeRereadDialog()
                        }
                    )
                }

                if (viewModel.askForRating) {
                    var rating by remember { mutableIntStateOf(5) }

                    AlertDialog(
                        onDismissRequest = {
                            viewModel.closeRatingDialog()
                        },
                        confirmButton = {
                            TextButton(
                                onClick = {
                                    coroutineScope.launch {
                                        viewModel.setBookRating(rating)
                                    }
                                },
                                content = {
                                    Text(stringResource(R.string.yes))
                                }
                            )
                        },
                        dismissButton = {
                            TextButton(
                                onClick = {
                                    viewModel.closeRatingDialog()
                                },
                                content = {
                                    Text(stringResource(R.string.no))
                                }
                            )
                        },
                        title = {
                            Text(stringResource(R.string.rate_book_question))
                        },
                        text = {
                            Column {
                                Text(text = "$rating", style = MaterialTheme.typography.labelMedium)

                                Slider(
                                    value = rating.toFloat(),
                                    onValueChange = { newValue ->
                                        rating = newValue.toInt()
                                    },
                                    valueRange = 1f..10f,
                                    steps = 8
                                )
                            }
                        }
                    )
                }

            }

            ContentState.DOCUMENT_CANT_BE_OPENED -> {
                AlertDialog(
                    onDismissRequest = {},
                    icon = {
                        Icon(Icons.Default.Warning, contentDescription = "Warning")
                    },
                    title = {
                        Text(text = stringResource(R.string.missing_doc_title))
                    },
                    text = {
                        Text(
                            stringResource(R.string.cant_open_doc_msg),
                            textAlign = TextAlign.Center
                        )
                    },
                    confirmButton = {
                        TextButton(onClick = { closeViewAction() }) {
                            Text("Close")
                        }
                    }
                )
            }
        }
    }

    DocumentInfoDialog(
        info = viewModel.documentInfo,
        visible = showDocumentInfo,
        isLoading = viewModel.comicInfoLoadState == ComicInfoLoadState.LOADING,
        onDismiss = { showDocumentInfo = false }
    )
}

@Composable
private fun VerticalReaderPage(
    viewModel: LLDocumentViewModel,
    pageIndex: Int,
    searchResults: List<SearchResult>,
    links: List<LinkItem>,
    onToggleBars: () -> Unit,
    onLinkClick: (Link) -> Unit,
) {
    var bounds by remember(pageIndex) {
        mutableStateOf(viewModel.getPageBounds(pageIndex).takeIf { it.second > 0 })
    }
    LaunchedEffect(pageIndex) {
        val loaded = viewModel.getOrLoadPageBounds(pageIndex)
        if (loaded.first > 0 && loaded.second > 0) {
            bounds = loaded
        }
    }
    val aspectRatio = bounds
        ?.takeIf { it.first > 0 && it.second > 0 }
        ?.let { it.first.toFloat() / it.second.toFloat() }
        ?: 1f

    ReaderPage(
        viewModel = viewModel,
        pageIndex = pageIndex,
        searchResults = searchResults,
        links = links,
        onToggleBars = onToggleBars,
        onLinkClick = onLinkClick,
        pageScaleMode = PageScaleMode.FIT_WIDTH,
        modifier = Modifier
            .fillMaxWidth()
            .aspectRatio(aspectRatio),
    )
}

@Composable
private fun ReaderPage(
    viewModel: LLDocumentViewModel,
    pageIndex: Int,
    searchResults: List<SearchResult>,
    links: List<LinkItem>,
    onToggleBars: () -> Unit,
    onLinkClick: (Link) -> Unit,
    modifier: Modifier = Modifier,
    pageScaleMode: PageScaleMode = PageScaleMode.FIT_SCREEN,
) {
    val zoomState = rememberZoomableState(
        zoomSpec = ZoomSpec(maxZoomFactor = 3f)
    )
    var pageContainerSize by remember {
        mutableStateOf(IntSize.Zero)
    }
    var pageReady by remember(pageIndex) {
        mutableStateOf(false)
    }

    Box(
        modifier = modifier
            .clipToBounds()
            .zoomable(
                state = zoomState,
                onClick = { onToggleBars() },
            )
            .onGloballyPositioned { coordinates ->
                pageContainerSize = coordinates.size
            },
        contentAlignment = Alignment.Center
    ) {
        PageTileCanvas(
            viewModel = viewModel,
            pageIndex = pageIndex,
            zoomState = zoomState,
            modifier = Modifier.fillMaxSize(),
            scaleMode = pageScaleMode,
            onPageReady = { pageReady = it },
        )

        if (pageReady) {
            val pageBounds = viewModel.getPageBounds(pageIndex)

            if (viewModel.showSearchResults) {
                pageContainerSize.let { size ->
                    val pageSize = IntSize(
                        width = pageBounds.first,
                        height = pageBounds.second
                    )

                    SearchHighlights(
                        searchResults = searchResults.filter { it.pageNumber == pageIndex },
                        originalPageSize = pageSize,
                        containerSize = size,
                        highlightColor = Color.Yellow.copy(
                            alpha = 0.7f
                        )
                    )
                }
            }

            if (viewModel.showLinks) {
                val pageLinks = links.find { it.page == pageIndex }

                pageContainerSize.let { size ->
                    pageLinks?.links?.let { linkArray ->
                        DocumentLinkOverlay(
                            links = linkArray,
                            originalPageSize = IntSize(
                                width = pageBounds.first,
                                height = pageBounds.second
                            ),
                            containerSize = size,
                            onLinkClick = onLinkClick,
                            onNonLinkClick = onToggleBars,
                        )
                    }
                }
            }
        } else {
            CircularProgressIndicator()
        }
    }
}

@Composable
private fun SearchHighlights(
    searchResults: List<SearchResult>,
    originalPageSize: IntSize,
    containerSize: IntSize,
    highlightColor: Color = Color.Yellow.copy(alpha = 0.3f)
) {
    Canvas(
        modifier = Modifier.fillMaxSize(),
        onDraw = {
            // Calculate scale to match the rendered PDF size
            val containerAspect = containerSize.width.toFloat() / containerSize.height
            val pageAspect = originalPageSize.width.toFloat() / originalPageSize.height

            val (renderWidth, renderHeight, xOffset, yOffset) = if (containerAspect > pageAspect) {
                // Height constrained
                val height = containerSize.height.toFloat()
                val width = height * pageAspect
                val xOffset = (containerSize.width - width) / 2f
                listOf(width, height, xOffset, 0f)
            } else {
                // Width constrained
                val width = containerSize.width.toFloat()
                val height = width / pageAspect
                val yOffset = (containerSize.height - height) / 2f
                listOf(width, height, 0f, yOffset)
            }

            val scaleX = renderWidth / originalPageSize.width
            val scaleY = renderHeight / originalPageSize.height

            searchResults.forEach { result ->
                result.quads.forEach { quad ->
                    val path = Path().apply {
                        moveTo(
                            quad.ul_x * scaleX + xOffset,
                            quad.ul_y * scaleY + yOffset
                        )
                        lineTo(
                            quad.ur_x * scaleX + xOffset,
                            quad.ur_y * scaleY + yOffset
                        )
                        lineTo(
                            quad.lr_x * scaleX + xOffset,
                            quad.lr_y * scaleY + yOffset
                        )
                        lineTo(
                            quad.ll_x * scaleX + xOffset,
                            quad.ll_y * scaleY + yOffset
                        )
                        close()
                    }
                    drawPath(
                        path = path,
                        color = highlightColor
                    )
                }
            }
        }
    )
}

@Composable
fun DocumentLinkOverlay(
    links: Array<Link>,
    originalPageSize: IntSize,
    containerSize: IntSize,
    linkColor: Color = Color(0x220000FF),
    onLinkClick: (Link) -> Unit,
    onNonLinkClick: () -> Unit
) {
    // Remember calculated link areas to avoid recalculation on each tap
    val linkAreas = remember(links, containerSize, originalPageSize) {
        calculateLinkAreas(links, originalPageSize, containerSize)
    }

    Canvas(
        modifier = Modifier
            .fillMaxSize()
            .pointerInput(links) {
                detectTapGestures { offset ->
                    // Find which link was clicked
                    linkAreas.forEach { (link, rect) ->
                        if (rect.contains(offset)) {
                            onLinkClick(link)
                            return@detectTapGestures
                        } else {
                            onNonLinkClick()
                        }
                    }
                }
            },
        onDraw = {
            val containerAspect = containerSize.width.toFloat() / containerSize.height
            val pageAspect = originalPageSize.width.toFloat() / originalPageSize.height

            val (renderWidth, renderHeight, xOffset, yOffset) = if (containerAspect > pageAspect) {
                val height = containerSize.height.toFloat()
                val width = height * pageAspect
                val xOffset = (containerSize.width - width) / 2f
                listOf(width, height, xOffset, 0f)
            } else {
                val width = containerSize.width.toFloat()
                val height = width / pageAspect
                val yOffset = (containerSize.height - height) / 2f
                listOf(width, height, 0f, yOffset)
            }

            val scaleX = renderWidth / originalPageSize.width
            val scaleY = renderHeight / originalPageSize.height

            links.forEach { link ->
                val bounds = link.bounds
                val path = Path().apply {
                    moveTo(
                        bounds.x0 * scaleX + xOffset,
                        bounds.y0 * scaleY + yOffset
                    )
                    lineTo(
                        bounds.x1 * scaleX + xOffset,
                        bounds.y0 * scaleY + yOffset
                    )
                    lineTo(
                        bounds.x1 * scaleX + xOffset,
                        bounds.y1 * scaleY + yOffset
                    )
                    lineTo(
                        bounds.x0 * scaleX + xOffset,
                        bounds.y1 * scaleY + yOffset
                    )
                    close()
                }

                drawPath(
                    path = path,
                    color = linkColor,
                    style = Stroke(width = 1.5f)
                )
            }
        }
    )
}

private fun calculateLinkAreas(
    links: Array<Link>,
    originalPageSize: IntSize,
    containerSize: IntSize
): List<Pair<Link, Rect>> {
    val containerAspect = containerSize.width.toFloat() / containerSize.height
    val pageAspect = originalPageSize.width.toFloat() / originalPageSize.height

    val (renderWidth, renderHeight, xOffset, yOffset) = if (containerAspect > pageAspect) {
        val height = containerSize.height.toFloat()
        val width = height * pageAspect
        val xOffset = (containerSize.width - width) / 2f
        listOf(width, height, xOffset, 0f)
    } else {
        val width = containerSize.width.toFloat()
        val height = width / pageAspect
        val yOffset = (containerSize.height - height) / 2f
        listOf(width, height, 0f, yOffset)
    }

    val scaleX = renderWidth / originalPageSize.width
    val scaleY = renderHeight / originalPageSize.height

    return links.map { link ->
        val bounds = link.bounds
        val rect = Rect(
            left = bounds.x0 * scaleX + xOffset,
            top = bounds.y0 * scaleY + yOffset,
            right = bounds.x1 * scaleX + xOffset,
            bottom = bounds.y1 * scaleY + yOffset
        )
        link to rect
    }
}

@Composable
fun TableOfContentSheet(chapterPage: Int, outline: List<Item>, onItemSelected: (Int) -> Unit) {
    var selected by remember { mutableIntStateOf(0) }
    selected = outline.indexOfFirst { item -> item.page >= chapterPage }
        .takeIf { it1 -> it1 != -1 } ?: 0 // Default to 0 if not found

    ModalDrawerSheet(
        content = {
            val listState = rememberLazyListState()
            val state = rememberScrollAreaState(listState)

            LaunchedEffect(
                key1 = chapterPage,
                block = {
                    val offset = 5

                    if (selected - offset > 0 && selected < outline.size) {
                        listState.animateScrollToItem(selected - 5)
                    }
                }
            )

            ScrollArea(
                state = state,
                content = {
                    LazyColumn(
                        state = listState,
                        content = {
                            items(
                                count = outline.size,
                                itemContent = { index ->
                                    val item = outline[index]
                                    val backgroundColor = if (index == selected) {
                                        MaterialTheme.colorScheme.primary.copy(alpha = 0.3f) // Tint for selected item
                                    } else {
                                        Color.Transparent // Default background
                                    }

                                    ListItem(
                                        headlineContent = {
                                            Text(
                                                text = item.title,
                                                fontWeight = if (!item.title.startsWith(" ")) FontWeight.Bold else FontWeight.Normal,
                                                modifier = Modifier.align(Alignment.TopStart)
                                            )
                                        },
                                        trailingContent = { Text(text = "${item.page + 1}") },
                                        colors = ListItemDefaults.colors(containerColor = backgroundColor),
                                        modifier = Modifier
                                            .clickable {
                                                onItemSelected(item.page)
                                            }
                                    )
                                }
                            )
                        },
                        modifier = Modifier.fillMaxSize()
                    )

                    VerticalScrollbar(
                        modifier = Modifier
                            .align(Alignment.TopEnd)
                            .fillMaxHeight()
                            .width(8.dp),
                        thumb = {
                            Thumb(
                                modifier = Modifier
                                    .clip(RoundedCornerShape(4.dp))
                                    .background(Color.LightGray)
                            )
                        }
                    )
                }
            )
        }
    )
}

@Composable
fun VolumeButtonDetector(
    onVolumeUp: () -> Unit = {},
    onVolumeDown: () -> Unit = {}
) {
    val context = LocalContext.current
    val view = LocalView.current

    var volumeUpPressed = false
    var volumeDownPressed = false

    DisposableEffect(context) {
        val keyEventDispatcher = ViewCompat.OnUnhandledKeyEventListenerCompat { _, event ->
            when (event.keyCode) {
                KeyEvent.KEYCODE_VOLUME_UP -> {
                    if (event.action == KeyEvent.ACTION_DOWN && !volumeUpPressed) {
                        onVolumeUp()
                        volumeUpPressed = true
                    } else if (event.action == KeyEvent.ACTION_UP) {
                        volumeUpPressed = false
                    }
                    true
                }

                KeyEvent.KEYCODE_VOLUME_DOWN -> {
                    if (event.action == KeyEvent.ACTION_DOWN && !volumeDownPressed) {
                        onVolumeDown()
                        volumeDownPressed = true
                    } else if (event.action == KeyEvent.ACTION_UP) {
                        volumeDownPressed = false
                    }
                    true
                }

                else -> {
                    false
                }
            }
        }

        ViewCompat.addOnUnhandledKeyEventListener(view, keyEventDispatcher)

        onDispose {
            ViewCompat.removeOnUnhandledKeyEventListener(view, keyEventDispatcher)
        }
    }
}
