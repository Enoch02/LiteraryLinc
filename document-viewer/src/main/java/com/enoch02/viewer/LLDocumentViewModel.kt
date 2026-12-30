package com.enoch02.viewer

import android.content.ContentResolver
import android.content.Context
import android.database.Cursor
import android.graphics.Bitmap
import android.net.Uri
import android.os.Build
import android.provider.OpenableColumns
import android.util.Log
import android.widget.Toast
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.artifex.mupdf.fitz.Document
import com.artifex.mupdf.fitz.Link
import com.artifex.mupdf.fitz.Outline
import com.artifex.mupdf.fitz.Page
import com.artifex.mupdf.fitz.android.AndroidDrawDevice
import com.enoch02.database.dao.BookDao
import com.enoch02.database.dao.DocumentDao
import com.enoch02.database.model.Book.Companion.BookStatus
import com.enoch02.database.model.LLDocument
import com.enoch02.database.model.chaptersTrackable
import com.enoch02.database.model.isImageFolderDocument
import com.enoch02.database.util.currentDateEpochMillis
import com.enoch02.resources.archive.ComicInfoMetadata
import com.enoch02.resources.archive.readComicInfoMetadata
import com.enoch02.resources.documents.listImageFolderImageUris
import com.enoch02.resources.mupdf.ContentInputStream
import com.enoch02.resources.mupdf.model.Item
import com.enoch02.resources.mupdf.model.LinkItem
import com.enoch02.resources.mupdf.model.SearchResult
import com.enoch02.series.SeriesNavigation
import com.enoch02.settings.ReaderFormatDefaults
import com.enoch02.settings.ReaderPreferenceOverrides
import com.enoch02.settings.ReaderPreferences
import com.enoch02.settings.ReaderPreferencesRepository
import com.enoch02.settings.ReadingDirection
import com.enoch02.settings.ReadingMode
import com.enoch02.settings.ReadingProgressManager
import com.enoch02.settings.SettingsRepository
import com.enoch02.settings.readerDocumentKey
import com.enoch02.settings.resolveReaderPreferences
import com.enoch02.settings.toSeriesOverrides
import com.enoch02.viewer.model.ChapterProgress
import com.enoch02.viewer.model.ComicInfoLoadState
import com.enoch02.viewer.model.ContentState
import com.enoch02.viewer.model.DocumentFormatCapabilities
import com.enoch02.viewer.model.DocumentInfo
import com.enoch02.viewer.model.DocumentInfoField
import com.enoch02.viewer.model.comicInfoDocumentInfo
import com.enoch02.viewer.model.pdfDocumentInfo
import com.enoch02.viewer.model.readerFormatDefaultsFromComicInfo
import com.enoch02.viewer.model.resolveDocumentFormatCapabilities
import com.enoch02.viewer.model.shouldLoadComicInfo
import com.enoch02.viewer.model.DocumentProgress
import com.enoch02.viewer.model.PageImageExport
import com.enoch02.viewer.model.PageWindow
import com.enoch02.viewer.model.PageWindowPolicy
import com.enoch02.viewer.model.RatingPromptPolicy
import com.enoch02.viewer.model.evictablePages
import com.enoch02.viewer.model.readerSeriesKey
import com.enoch02.viewer.rendering.ImageFolderPageRenderer
import com.enoch02.viewer.rendering.MuPdfPageTileRenderer
import com.enoch02.viewer.rendering.PagePixelSize
import com.enoch02.viewer.rendering.PageTile
import com.enoch02.viewer.rendering.PageTileBitmapCache
import com.enoch02.viewer.rendering.PageTileKey
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.Job
import kotlinx.coroutines.NonCancellable
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.flatMapLatest
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import java.io.IOException
import java.time.Instant
import java.util.Calendar
import java.util.Date
import java.util.concurrent.ConcurrentHashMap
import javax.inject.Inject

private const val TAG = "LLDocumentView"
private const val PAGE_TILE_SIZE = 512

private data class OutlineLoadResult(
    val hasOutline: Boolean,
    val items: List<Item>,
    val topLevelItems: List<Item>,
)

private data class LoadedDocumentContent(
    val pageCount: Int,
    val currentPage: Int,
    val outline: List<Item>,
    val hasOutline: Boolean,
    val chapterStartPages: List<Int>,
    val documentInfo: DocumentInfo,
    val capabilities: DocumentFormatCapabilities,
    val formatDefaults: ReaderFormatDefaults,
    val comicMetadata: ComicInfoMetadata?,
)

data class PageTileRegion(
    val left: Int,
    val top: Int,
    val right: Int,
    val bottom: Int,
) {
    fun intersects(tile: PageTile): Boolean =
        tile.left < right && tile.top < bottom &&
                tile.left + tile.width > left && tile.top + tile.height > top
}

data class RenderedPageTile(
    val tile: PageTile,
    val bitmap: Bitmap,
)

data class PageTileFrame(
    val pageSize: PagePixelSize,
    val scale: Int,
    val tiles: List<RenderedPageTile>,
)

@HiltViewModel
class LLDocumentViewModel @Inject constructor(
    private val bookDao: BookDao,
    private val documentDao: DocumentDao,
    private val settingsRepository: SettingsRepository,
    private val readerPreferencesRepository: ReaderPreferencesRepository,
    val readingProgressManager: ReadingProgressManager
) : ViewModel() {
    var contentState by mutableStateOf(ContentState.LOADING)
    private var document: Document? = null
    var currentPage by mutableIntStateOf(0)
    var pageCount by mutableIntStateOf(0)
        private set
    var hasOutline by mutableStateOf(false)
    val flatOutline = mutableStateListOf<Item>()
    var searchQuery by mutableStateOf("")
    var searchResults by mutableStateOf(emptyList<SearchResult>())
    var showSearchResults by mutableStateOf(false)
    var searchInProgress by mutableStateOf(false)
    var documentLinks by mutableStateOf(emptyList<LinkItem>())
    var showLinks by mutableStateOf(false)
    var comicInfoLoadState by mutableStateOf(ComicInfoLoadState.IDLE)
        private set

    var requiresPassword by mutableStateOf(false)
    var password by mutableStateOf("")
    private val _visitedPages = mutableStateOf<List<Int>>(emptyList()) // Stack as a list
    val visitedPages by _visitedPages
    private var _documentInfo = mutableStateOf(DocumentInfo())
    val documentInfo by _documentInfo
    private var _showRereadDialog = mutableStateOf(false)
    val showRereadDialog by _showRereadDialog
    private var _askForRating = mutableStateOf(false)
    val askForRating by _askForRating
    private var _nextSeriesDocument = mutableStateOf<LLDocument?>(null)
    val nextSeriesDocument by _nextSeriesDocument

    private var cachedDocumentTitle by mutableStateOf("")
    private var docTitle = ""
    private var docKey = ""
    private var size: Long = -1

    private var documentPageCount = 0
    private var documentId: String? = null
    private var chapterStartPages: List<Int> = emptyList()

    private val pageLock = Any()
    private val pageWindowLock = Any()
    private val loadedPages = mutableMapOf<Int, Page>()
    private val cachedPageBounds = ConcurrentHashMap<Int, Pair<Int, Int>>()
    private val pageTileRenderers = mutableMapOf<Int, MuPdfPageTileRenderer>()
    private val imageFolderRenderers = mutableMapOf<Int, ImageFolderPageRenderer>()
    private var currentPageWindow: PageWindow? = null
    private var preloadJob: Job? = null
    private var imageFolderPages: List<Uri> = emptyList()
    private var contentResolver: ContentResolver? = null
    private var appContext: Context? = null
    private var documentUri: Uri? = null
    private var currentMimeType: String? = null
    private var isComicDocument = false
    private val pageTileCache = PageTileBitmapCache()
    private val updateJobMutex = Mutex()
    private var linksLoaded = false
    private var linksLoading = false
    private var linksJob: Job? = null

    private var deviceWidth = 0

    val dynamicColor = getPreference(key = SettingsRepository.BooleanPreferenceType.DYNAMIC_COLOR)
    val alwaysDark = getPreference(key = SettingsRepository.BooleanPreferenceType.DARK_MODE)
    var showBarsInit = false

    private val _readerDocumentKey = MutableStateFlow<String?>(null)
    private val _readerSeriesKey = MutableStateFlow<String?>(null)
    private val _readerFormatDefaults = MutableStateFlow(ReaderFormatDefaults())

    var readerSeriesName by mutableStateOf<String?>(null)
        private set

    var documentFormatCapabilities by mutableStateOf(
        resolveDocumentFormatCapabilities(null, null)
    )
        private set

    @OptIn(ExperimentalCoroutinesApi::class)
    val readerPreferences: StateFlow<ReaderPreferences> = combine(
        readerPreferencesRepository.globalPreferences,
        _readerDocumentKey.flatMapLatest { key ->
            if (key == null) {
                flowOf(ReaderPreferenceOverrides())
            } else {
                readerPreferencesRepository.documentOverrides(key)
            }
        },
        _readerSeriesKey.flatMapLatest { key ->
            if (key == null) {
                flowOf(ReaderPreferenceOverrides())
            } else {
                readerPreferencesRepository.seriesOverrides(key)
            }
        },
        _readerFormatDefaults,
    ) { global, overrides, seriesOverrides, formatDefaults ->
        resolveReaderPreferences(
            global = global,
            overrides = overrides,
            formatDefaults = formatDefaults,
            seriesOverrides = seriesOverrides,
        )
    }.stateIn(
        scope = viewModelScope,
        started = SharingStarted.Eagerly,
        initialValue = ReaderPreferences(),
    )

    fun updateDocumentReaderPreferences(
        transform: (ReaderPreferenceOverrides) -> ReaderPreferenceOverrides,
    ) {
        val key = readerDocumentKey(documentId = documentId, uri = docKey) ?: return
        viewModelScope.launch {
            readerPreferencesRepository.updateDocumentOverrides(key, transform)
        }
    }

    fun applyReaderPreferencesToSeries() {
        val seriesKey = _readerSeriesKey.value ?: return
        val overrides = readerPreferences.value.toSeriesOverrides()
        viewModelScope.launch {
            readerPreferencesRepository.updateSeriesOverrides(seriesKey) { overrides }
        }
    }

    suspend fun initDocument(context: Context, uri: Uri, mimeType: String?, id: String?) {
        clearPageWindow()
        docKey = uri.toString()
        documentId = id
        contentResolver = context.contentResolver
        appContext = context.applicationContext
        documentUri = uri
        currentMimeType = mimeType
        isComicDocument = false
        comicInfoLoadState = ComicInfoLoadState.IDLE
        _readerDocumentKey.value = readerDocumentKey(documentId = id, uri = docKey)
        _readerSeriesKey.value = null
        readerSeriesName = null
        _readerFormatDefaults.value = ReaderFormatDefaults()
        documentFormatCapabilities = resolveDocumentFormatCapabilities(null, null)
        chapterStartPages = emptyList()
        deviceWidth = context.resources.displayMetrics.widthPixels
        linksJob?.cancel()
        linksJob = null
        linksLoaded = false
        linksLoading = false
        documentLinks = emptyList()

        withContext(Dispatchers.IO) {
            val showBars = getPreference(
                key = SettingsRepository.BooleanPreferenceType.SHOW_DOC_VIEWER_BARS
            ).first()
            withContext(Dispatchers.Main.immediate) {
                showBarsInit = showBars
            }

            val storedDocument = id?.let { documentDao.getDocument(it) }
            val storedSeriesName = storedDocument?.seriesName?.takeIf { it.isNotBlank() }
            withContext(Dispatchers.Main.immediate) {
                _readerSeriesKey.value = readerSeriesKey(storedSeriesName)
                readerSeriesName = storedSeriesName
            }
            if (storedDocument?.isImageFolderDocument() == true) {
                loadImageFolder(context, uri, storedDocument)
                return@withContext
            }

            var cursor: Cursor? = null
            try {
                cursor = context.contentResolver.query(uri, null, null, null, null)
                if (cursor != null && cursor.moveToFirst()) {
                    var idx = cursor.getColumnIndex(OpenableColumns.DISPLAY_NAME)
                    if (idx >= 0 && cursor.getType(idx) == Cursor.FIELD_TYPE_STRING)
                        docTitle = cursor.getString(idx) ?: ""

                    idx = cursor.getColumnIndex(OpenableColumns.SIZE)
                    if (idx >= 0 && cursor.getType(idx) == Cursor.FIELD_TYPE_INTEGER)
                        size = cursor.getLong(idx)

                    if (size == 0L) size = -1
                }
            } catch (x: Exception) {
                // Ignore any exception and depend on default values for title
                // and size (unless one was decoded)
            } finally {
                cursor?.close()
            }

            if (mimeType == null || mimeType == "application/octet-stream") {
                openDocument(context, uri, size, context.contentResolver.getType(uri) ?: docTitle)
            } else {
                openDocument(context, uri, size, mimeType)
            }
        }
    }

    private suspend fun loadImageFolder(
        context: Context,
        uri: Uri,
        folderDocument: LLDocument,
    ) {
        val pages = withContext(Dispatchers.IO) {
            listImageFolderImageUris(context, uri)
        }
        if (pages.isEmpty()) {
            Log.e(TAG, "Image folder has no readable images: $uri")
            withContext(Dispatchers.Main.immediate) {
                closeDocumentOnError()
                documentPageCount = 0
                pageCount = 0
                chapterStartPages = emptyList()
                contentState = ContentState.DOCUMENT_CANT_BE_OPENED
            }
            return
        }

        val initialPage = resolveInitialPage(pages.size)
        val chapterStarts = ChapterProgress.chapterStartsForDocument(
            documentType = folderDocument.type,
            topLevelItems = emptyList(),
            pageCount = pages.size,
        )
        val capabilities = resolveDocumentFormatCapabilities(
            documentType = folderDocument.type,
            mimeType = currentMimeType,
            uri = docKey,
            displayName = folderDocument.name,
        )
        val info = DocumentInfo(
            listOf(
                DocumentInfoField("Title", folderDocument.name),
                DocumentInfoField("Author", folderDocument.author),
            )
        )

        withContext(Dispatchers.Main.immediate) {
            synchronized(pageLock) {
                releasePageTileResourcesLocked()
                document?.destroy()
                document = null
                imageFolderPages = pages
            }
            docTitle = folderDocument.name
            documentPageCount = pages.size
            pageCount = pages.size
            currentPage = initialPage
            hasOutline = false
            chapterStartPages = chapterStarts
            flatOutline.clear()
            _documentInfo.value = info
            documentFormatCapabilities = capabilities
            isComicDocument = capabilities.supportsComicInfoDefaults
            comicInfoLoadState = ComicInfoLoadState.IDLE
            _readerFormatDefaults.value = ReaderFormatDefaults()
            cachedDocumentTitle = folderDocument.name
            linksJob?.cancel()
            linksJob = null
            linksLoaded = false
            linksLoading = false
            documentLinks = emptyList()
            contentState = ContentState.NOT_LOADING
        }

        hasBookBeenCompleted()
    }

    private suspend fun openDocument(context: Context, uri: Uri, size: Long, mimetype: String) {
        currentMimeType = mimetype
        try {
            val cr: ContentResolver = context.contentResolver
            var buf: ByteArray? = null

            try {
                val limit = 8 * 1024 * 1024
                // SAF providers may deny access or return no stream, so use the stream only when it exists.
                cr.openInputStream(uri)?.use { inputStream ->
                    if (size in 0..limit) {
                        // InputStream.read() may return only part of a buffer, so keep reading until complete.
                        val bytes = ByteArray(size.toInt())
                        var offset = 0
                        while (offset < bytes.size) {
                            val read = inputStream.read(bytes, offset, bytes.size - offset)
                            if (read < 0) break
                            offset += read
                        }
                        if (offset == bytes.size) buf = bytes
                    } else if (size < 0) {
                        val bytes = ByteArray(limit)
                        var offset = 0
                        while (offset < bytes.size) {
                            val read = inputStream.read(bytes, offset, bytes.size - offset)
                            if (read < 0) break
                            offset += read
                        }
                        if (offset < limit) {
                            buf = bytes.copyOf(offset)
                        }
                    }
                } ?: throw IllegalStateException("Unable to open SAF URI stream")
            } catch (e: OutOfMemoryError) {
                buf = null
            }

            val bufferedDocument = buf
            // A stable local reference avoids smart-cast issues and makes which buffer is opened explicit.
            val openedDocument = if (bufferedDocument != null) {
                Log.i(TAG, "  Opening document from memory buffer of size " + bufferedDocument.size)
                Document.openDocument(bufferedDocument, mimetype)
            } else {
                Log.i(TAG, "  Opening document from stream")
                val stream = try {
                    ContentInputStream(cr, uri, size)
                } catch (e: IOException) {
                    throw IllegalStateException("Unable to open SAF URI stream", e)
                }
                Document.openDocument(stream, mimetype)
            }

            if (openedDocument == null) {
                throw IllegalStateException("Document could not be created")
            }

            replaceDocument(openedDocument)

            if (openedDocument.needsPassword()) {
                withContext(Dispatchers.Main.immediate) {
                    requiresPassword = true
                }
            } else {
                loadDocumentContent(openedDocument)
            }
        } catch (e: Exception) {
            closeDocumentOnError()
            withContext(Dispatchers.Main.immediate) {
                pageCount = 0
                chapterStartPages = emptyList()
                linksJob?.cancel()
                linksJob = null
                linksLoaded = false
                linksLoading = false
                documentLinks = emptyList()
                contentState = ContentState.DOCUMENT_CANT_BE_OPENED
            }
            Log.e(TAG, "openDocument: ${e.message}")
        }
    }

    private fun replaceDocument(newDocument: Document) {
        synchronized(pageLock) {
            releasePageTileResourcesLocked()
            val oldDocument = document
            document = newDocument
            oldDocument?.destroy()
        }
    }

    private fun closeDocumentOnError() {
        synchronized(pageLock) {
            releasePageTileResourcesLocked()
            document?.destroy()
            document = null
        }
    }

    private suspend fun loadDocumentContent(openedDocument: Document) {
        val loaded = withContext(Dispatchers.IO) {
            val pageCount = openedDocument.countPages()
            val initialPage = resolveInitialPage(pageCount)
            val outlineResult = readOutline(openedDocument)
            val documentType = documentId?.let { documentDao.getDocument(it)?.type }
            val chapterStartPages = ChapterProgress.chapterStartsForDocument(
                documentType = documentType,
                topLevelItems = outlineResult.topLevelItems,
                pageCount = pageCount,
            )
            val info = readDocumentInfo(openedDocument)
            val capabilities = resolveDocumentFormatCapabilities(
                documentType = documentType,
                mimeType = currentMimeType,
                uri = docKey,
                displayName = docTitle,
            )
            val comicMetadata = if (capabilities.supportsComicInfoDefaults) {
                val context = appContext
                val uri = documentUri
                if (context != null && uri != null) {
                    readComicInfoMetadataSafely(context, uri)
                } else {
                    null
                }
            } else {
                null
            }
            LoadedDocumentContent(
                pageCount = pageCount,
                currentPage = initialPage,
                outline = outlineResult.items,
                hasOutline = outlineResult.hasOutline,
                chapterStartPages = chapterStartPages,
                documentInfo = info,
                capabilities = capabilities,
                formatDefaults = readerFormatDefaultsFromComicInfo(comicMetadata?.manga),
                comicMetadata = comicMetadata,
            )
        }

        withContext(Dispatchers.Main.immediate) {
            documentPageCount = loaded.pageCount
            pageCount = loaded.pageCount
            currentPage = loaded.currentPage
            hasOutline = loaded.hasOutline
            chapterStartPages = loaded.chapterStartPages
            flatOutline.clear()
            flatOutline.addAll(loaded.outline)
            _documentInfo.value = loaded.comicMetadata
                ?.let(::comicInfoDocumentInfo)
                ?: loaded.documentInfo
            documentFormatCapabilities = loaded.capabilities
            isComicDocument = loaded.capabilities.supportsComicInfoDefaults
            comicInfoLoadState = if (isComicDocument) {
                ComicInfoLoadState.LOADED
            } else {
                ComicInfoLoadState.IDLE
            }
            _readerFormatDefaults.value = loaded.formatDefaults
            cachedDocumentTitle = loaded.documentInfo.fields.firstOrNull { it.label == "Title" }?.value?.ifBlank { docTitle } ?: docTitle
            linksJob?.cancel()
            linksJob = null
            linksLoaded = false
            linksLoading = false
            documentLinks = emptyList()
            contentState = ContentState.NOT_LOADING
        }

        hasBookBeenCompleted()
    }

    private fun readOutline(document: Document): OutlineLoadResult {
        return synchronized(pageLock) {
            try {
                val outline = document.loadOutline() ?: throw Exception()
                val items = mutableListOf<Item>()
                val topLevelItems = mutableListOf<Item>()
                flattenOutlineNodes(document, outline, "", items, topLevelItems)
                items.sortBy { it.page }
                OutlineLoadResult(true, items, topLevelItems)
            } catch (e: Exception) {
                Log.e(TAG, "loadOutline: $docTitle has no outline")
                OutlineLoadResult(false, emptyList(), emptyList())
            }
        }
    }

    private fun flattenOutlineNodes(
        document: Document,
        list: Array<Outline>,
        indent: String,
        items: MutableList<Item>,
        topLevelItems: MutableList<Item>,
    ) {
        for (node in list) {
            if (node.title != null) {
                val page = document.pageNumberFromLocation(document.resolveLink(node))
                val item = Item(indent + node.title, page, node.uri)
                items.add(item)

                if (indent.isEmpty()) {
                    topLevelItems.add(item)
                }
            }
            if (node.down != null) {
                flattenOutlineNodes(document, node.down, "$indent    ", items, topLevelItems)
            }
        }
    }

    fun loadComicInfoIfNeeded() {
        if (!shouldLoadComicInfo(isComicDocument, comicInfoLoadState)) return
        val context = appContext
        val uri = documentUri
        if (context == null || uri == null) {
            comicInfoLoadState = ComicInfoLoadState.LOADED
            return
        }

        comicInfoLoadState = ComicInfoLoadState.LOADING
        viewModelScope.launch {
            val metadata = withContext(Dispatchers.IO) {
                readComicInfoMetadataSafely(context, uri)
            }
            if (metadata != null) {
                _documentInfo.value = comicInfoDocumentInfo(metadata)
                _readerFormatDefaults.value = readerFormatDefaultsFromComicInfo(metadata.manga)
            }
            comicInfoLoadState = ComicInfoLoadState.LOADED
        }
    }

    private fun readComicInfoMetadataSafely(context: Context, uri: Uri): ComicInfoMetadata? {
        return try {
            readComicInfoMetadata(context, uri)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            Log.w(TAG, "readComicInfoMetadata: ${e.message}")
            null
        }
    }

    private fun readDocumentInfo(document: Document): DocumentInfo {
        return synchronized(pageLock) {
            pdfDocumentInfo(
                document.getMetaData(Document.META_INFO_TITLE) ?: "",
                document.getMetaData(Document.META_INFO_AUTHOR) ?: "",
                document.getMetaData(Document.META_INFO_SUBJECT) ?: "",
                document.getMetaData(Document.META_INFO_CREATIONDATE) ?: "",
                document.getMetaData(Document.META_INFO_MODIFICATIONDATE) ?: "",
                document.getMetaData(Document.META_INFO_CREATOR) ?: "",
                document.getMetaData(Document.META_INFO_PRODUCER) ?: "",
                document.getMetaData(Document.META_INFO_KEYWORDS) ?: "",
                document.getMetaData(Document.META_ENCRYPTION) ?: "",
            )
        }
    }

    private suspend fun resolveInitialPage(pageCount: Int): Int {
        if (pageCount <= 0) return 0

        val doc = documentId?.let { documentDao.getDocument(it) }
        val book = documentId?.let { bookDao.getBookByMd5(it) }
        if (doc?.isRead == true) return pageCount - 1

        val storedPage = doc?.currentPage ?: book?.pagesRead ?: 0
        return DocumentProgress.toPagerIndex(storedPage, pageCount)
    }

    fun updateVisiblePages(
        visiblePages: List<Int>,
        mode: ReadingMode,
        direction: ReadingDirection,
        keepCoverSingle: Boolean,
    ) {
        val window = PageWindowPolicy.compute(
            pageCount = pageCount,
            visiblePages = visiblePages,
            mode = mode,
            direction = direction,
            keepCoverSingle = keepCoverSingle,
        )
        synchronized(pageWindowLock) {
            if (window == currentPageWindow) return
            currentPageWindow = window
            preloadJob?.cancel()
            preloadJob = if (window.retainedPages.isEmpty()) {
                null
            } else {
                viewModelScope.launch(Dispatchers.IO) {
                    runPageWindow(window)
                }
            }
        }
    }

    private suspend fun runPageWindow(window: PageWindow) {
        try {
            evictPagesOutsideWindow(window)
            for (pageIndex in window.preloadPages.sorted()) {
                currentCoroutineContext().ensureActive()
                if (!isPageWindowCurrent(window)) return
                try {
                    renderPageTiles(index = pageIndex, scale = 1)
                } catch (e: CancellationException) {
                    throw e
                } catch (e: Exception) {
                    Log.w(TAG, "Preload failed for page $pageIndex: ${e.message}")
                }
            }
        } catch (e: CancellationException) {
            throw e
        }
    }

    private fun evictPagesOutsideWindow(window: PageWindow) {
        val documentKey = synchronized(pageLock) {
            if (!isPageWindowCurrent(window)) return
            val knownPages = buildSet {
                addAll(loadedPages.keys)
                addAll(pageTileRenderers.keys)
                addAll(imageFolderRenderers.keys)
                addAll(cachedPageBounds.keys)
            }
            evictablePages(knownPages, window.retainedPages).forEach { pageIndex ->
                pageTileRenderers.remove(pageIndex)?.let { renderer ->
                    runCatching { renderer.close() }
                }
                imageFolderRenderers.remove(pageIndex)
                loadedPages.remove(pageIndex)?.let { page ->
                    runCatching { page.destroy() }
                }
                cachedPageBounds.remove(pageIndex)
            }
            docKey
        }
        pageTileCache.removePagesOutside(documentKey, window.retainedPages)
    }

    private fun isPageWindowCurrent(window: PageWindow): Boolean =
        synchronized(pageWindowLock) { currentPageWindow == window }

    private fun clearPageWindow() {
        val job = synchronized(pageWindowLock) {
            currentPageWindow = null
            preloadJob.also { preloadJob = null }
        }
        job?.cancel()
    }

    suspend fun renderPageTiles(
        index: Int,
        scale: Int,
        visibleRegion: PageTileRegion? = null,
    ): PageTileFrame? = withContext(Dispatchers.IO) {
        require(scale in 1..3) { "scale must be between 1 and 3" }
        val coroutineContext = currentCoroutineContext()

        synchronized(pageLock) {
            if (imageFolderPages.isNotEmpty()) {
                return@synchronized renderImageFolderTilesLocked(index, scale)
            }
            val page = getOrLoadPageLocked(index) ?: return@synchronized null
            val renderer = pageTileRenderers.getOrPut(index) {
                MuPdfPageTileRenderer(page, deviceWidth)
            }
            val basePageSize = renderer.getPixelSize(1)
            val renderedPageSize = renderer.getPixelSize(scale)
            val scaledRegion = visibleRegion?.let {
                PageTileRegion(
                    left = it.left * scale,
                    top = it.top * scale,
                    right = it.right * scale,
                    bottom = it.bottom * scale,
                )
            }
            val tiles = PageTile.covering(renderedPageSize, PAGE_TILE_SIZE)
                .filter { scaledRegion == null || scaledRegion.intersects(it) }
                .map { tile ->
                    coroutineContext.ensureActive()
                    val key = PageTileKey(
                        documentKey = docKey,
                        pageIndex = index,
                        fitWidth = deviceWidth,
                        scale = scale,
                        left = tile.left,
                        top = tile.top,
                    )
                    val bitmap = pageTileCache.get(key) ?: renderer.renderTile(tile, scale).also {
                        pageTileCache.put(key, it)
                    }
                    RenderedPageTile(tile, bitmap)
                }

            PageTileFrame(basePageSize, scale, tiles)
        }
    }

    private fun renderImageFolderTilesLocked(
        index: Int,
        scale: Int,
    ): PageTileFrame? {
        val pageUri = imageFolderPages.getOrNull(index) ?: return null
        val resolver = contentResolver ?: return null
        val renderer = imageFolderRenderers.getOrPut(index) {
            ImageFolderPageRenderer(resolver, pageUri, deviceWidth)
        }
        val basePageSize = renderer.getPixelSize(1) ?: return null
        cachedPageBounds[index] = Pair(basePageSize.width, basePageSize.height)

        val key = PageTileKey(
            documentKey = docKey,
            pageIndex = index,
            fitWidth = deviceWidth,
            scale = scale,
            left = 0,
            top = 0,
        )
        val bitmap = pageTileCache.get(key)
            ?: renderer.renderPage(scale)?.also { pageTileCache.put(key, it) }
            ?: return null
        val tile = PageTile(left = 0, top = 0, width = bitmap.width, height = bitmap.height)
        return PageTileFrame(
            pageSize = basePageSize,
            scale = scale,
            tiles = listOf(RenderedPageTile(tile, bitmap)),
        )
    }

    suspend fun exportPageAsImage(
        index: Int,
        uri: Uri,
        contentResolver: ContentResolver,
    ): Boolean = withContext(Dispatchers.IO) {
        val bitmap = synchronized(pageLock) {
            renderPageBitmapLocked(index)
        } ?: return@withContext false

        try {
            contentResolver.openOutputStream(uri)?.use { outputStream ->
                bitmap.compress(Bitmap.CompressFormat.PNG, 100, outputStream)
            } ?: false
        } catch (e: Exception) {
            Log.e(TAG, "exportPageAsImage: ${e.message}")
            false
        } finally {
            bitmap.recycle()
        }
    }

    private fun renderPageBitmapLocked(index: Int): Bitmap? {
        if (imageFolderPages.isNotEmpty()) return renderImageFolderPageBitmapLocked(index)

        val page = getOrLoadPageLocked(index) ?: return null
        val bounds = page.bounds
        val targetSize = PageImageExport.targetPixelSize(
            width = bounds.x1 - bounds.x0,
            height = bounds.y1 - bounds.y0,
            maxDimension = PageImageExport.DEFAULT_MAX_DIMENSION,
        ) ?: return null

        return AndroidDrawDevice.drawPage(
            page,
            AndroidDrawDevice.fitPage(page, targetSize.width, targetSize.height),
        )
    }

    private fun renderImageFolderPageBitmapLocked(index: Int): Bitmap? {
        val pageUri = imageFolderPages.getOrNull(index) ?: return null
        val resolver = contentResolver ?: return null
        val renderer = imageFolderRenderers.getOrPut(index) {
            ImageFolderPageRenderer(resolver, pageUri, deviceWidth)
        }
        val sourceSize = renderer.getSourceSize() ?: return null
        val targetSize = PageImageExport.targetPixelSize(
            width = sourceSize.width.toFloat(),
            height = sourceSize.height.toFloat(),
            maxDimension = PageImageExport.DEFAULT_MAX_DIMENSION,
        ) ?: return null
        return renderer.renderToFit(targetSize)
    }

    private fun getOrLoadPageLocked(index: Int): Page? {
        if (index !in 0 until documentPageCount) return null
        loadedPages[index]?.let { return it }

        val currentDocument = document ?: return null
        val page = currentDocument.loadPage(index) ?: return null
        loadedPages[index] = page
        val bounds = page.bounds
        cachedPageBounds[index] = Pair(bounds.x1.toInt(), bounds.y1.toInt())
        return page
    }

    fun getDocumentTitle(): String = cachedDocumentTitle

    fun authenticate(context: Context) {
        val candidatePassword = password

        viewModelScope.launch {
            val authenticated = withContext(Dispatchers.IO) {
                synchronized(pageLock) {
                    document?.authenticatePassword(candidatePassword) == true
                }
            }

            if (!authenticated) {
                Toast.makeText(context, "Incorrect password", Toast.LENGTH_SHORT).show()
                return@launch
            }

            requiresPassword = false
            val authenticatedDocument = synchronized(pageLock) { document }
            if (authenticatedDocument == null) {
                contentState = ContentState.DOCUMENT_CANT_BE_OPENED
                return@launch
            }

            try {
                loadDocumentContent(authenticatedDocument)
            } catch (e: Exception) {
                closeDocumentOnError()
                contentState = ContentState.DOCUMENT_CANT_BE_OPENED
                Log.e(TAG, "authenticate: ${e.message}")
            }
        }
    }

    /**
     * Update stored document info
     */
    suspend fun updateDocumentData(atEnd: Boolean? = null) {
        val pagerIndex = currentPage
        val pageCount = documentPageCount
        if (pageCount <= 0) return
        val progressPage = if (atEnd ?: DocumentProgress.isComplete(pagerIndex, pageCount)) {
            pageCount - 1
        } else {
            pagerIndex
        }

        // Persist even when the caller is cancelled, e.g. when leaving the screen on the last page.
        withContext(NonCancellable) {
            updateJobMutex.withLock {
                val doc = documentId?.let { documentDao.getDocument(it) }
                if (doc != null) {
                    val lastRead =
                        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
                            Date.from(Instant.now())
                        } else {
                            Calendar.getInstance().time
                        }

                    val modifiedDocument = doc.copy(
                        pages = pageCount,
                        currentPage = DocumentProgress.toStoredPage(progressPage, pageCount),
                        lastRead = lastRead,
                        isRead = DocumentProgress.nextIsRead(doc.isRead, progressPage, pageCount),
                    )

                    documentDao.updateDocument(modifiedDocument)

                    if (doc.autoTrackable) {
                        updateBookListEntry(modifiedDocument, progressPage)
                    }

                    if (!doc.isRead && modifiedDocument.isRead) {
                        offerNextSeriesDocument(modifiedDocument)
                    }
                }
            }
        }
    }

    /**
     * Update an item in the book list with updated progress whenever
     * a document is closed
     *
     * @param document the document to sync progress from
     * @param pagerIndex the zero-based current page index
     * */
    private suspend fun updateBookListEntry(document: LLDocument, pagerIndex: Int) {
        val book = bookDao.getBookByMd5(document.id)
        val isComplete = document.pages > 0 && document.currentPage == document.pages
        val completionDate = currentDateEpochMillis()

        book?.let { theBook ->
            val pageUpdatesApply = theBook.pagesRead <= document.currentPage
            val chapterUpdate = if (theBook.chaptersTrackable() && chapterStartPages.isNotEmpty()) {
                ChapterProgress.merge(
                    existingChaptersRead = theBook.chaptersRead,
                    existingTotalChapters = theBook.totalChapters,
                    detectedChapters = chapterStartPages.size,
                    derivedChaptersRead = ChapterProgress.chaptersRead(
                        chapterStartPages = chapterStartPages,
                        pagerIndex = pagerIndex,
                        pageCount = document.pages,
                    ),
                )
            } else null

            val chaptersChanged = chapterUpdate != null && (
                chapterUpdate.chaptersRead != theBook.chaptersRead ||
                    chapterUpdate.totalChapters != theBook.totalChapters
            )

            if (!pageUpdatesApply && !chaptersChanged) return@let

            val pageUpdatedBook = if (pageUpdatesApply) {
                //                  check if book has not been completed in the past
                if (isComplete && theBook.dateCompleted == null) {
                    readingProgressManager.incrementReadingGoalProgress()

                    val askForRatingEnabled = settingsRepository
                        .getPreference(SettingsRepository.BooleanPreferenceType.ASK_FOR_RATING)
                        .first()
                    if (RatingPromptPolicy.shouldShowPrompt(
                            askForRatingEnabled = askForRatingEnabled,
                            personalRating = theBook.personalRating,
                        )
                    ) {
                        _askForRating.value = true
                    }
                }

                theBook.copy(
                    pageCount = document.pages,
                    pagesRead = document.currentPage,
                    coverImageName = if (theBook.coverImageName.isNullOrEmpty()) document.cover else theBook.coverImageName,
                    status = if (isComplete) BookStatus.COMPLETED.strName else theBook.status,
                    dateCompleted = if (isComplete && theBook.dateCompleted == null) {
                        completionDate
                    } else {
                        theBook.dateCompleted
                    },
                    timesReread = if (isComplete && theBook.status == BookStatus.RE_READING.strName) theBook.timesReread + 1 else theBook.timesReread
                )
            } else {
                theBook
            }

            val updatedBook = if (chapterUpdate != null) {
                pageUpdatedBook.copy(
                    chaptersRead = chapterUpdate.chaptersRead,
                    totalChapters = chapterUpdate.totalChapters,
                )
            } else {
                pageUpdatedBook
            }

            bookDao.updateBook(updatedBook)
        }
    }

    /**
     * Initiate searching the document for a query text
     *
     * @param noResultAction what to do when no query match is found
     * */
    fun startSearch(noResultAction: () -> Unit) {
        if (imageFolderPages.isNotEmpty()) {
            noResultAction()
            return
        }
        val query = searchQuery
        val totalPages = pageCount
        searchResults = emptyList()
        searchInProgress = true

        viewModelScope.launch {
            val results = withContext(Dispatchers.IO) {
                val collected = mutableListOf<SearchResult>()
                for (pageNum in 0 until totalPages) {
                    currentCoroutineContext().ensureActive()
                    val hits = synchronized(pageLock) {
                        getOrLoadPageLocked(pageNum)?.search(query)
                    } ?: continue
                    hits.forEach { quads ->
                        collected.add(
                            SearchResult(
                                pageNumber = pageNum,
                                text = query,
                                quads = quads
                            )
                        )
                    }
                }
                collected
            }

            if (results.isNotEmpty()) {
                showSearchResults = true
            } else {
                noResultAction()
            }

            searchResults = results
            searchInProgress = false
        }
    }

    fun moveToNextSearchResult(): Int? {
        try {
            val current = searchResults.first { it.pageNumber > currentPage }

            return current.pageNumber
        } catch (e: Exception) {
            return null
        }
    }

    fun moveToPreviousSearchResult(): Int? {
        try {
            val current = searchResults.last { it.pageNumber < currentPage }

            return current.pageNumber
        } catch (e: Exception) {
            return null
        }
    }

    fun getPreference(key: SettingsRepository.BooleanPreferenceType): Flow<Boolean> {
        return settingsRepository.getPreference(key)
    }

    /**
     * Get the bounds for the page at the specified [index].
     *
     * @return Pair<width, height>
     * */
    fun getPageBounds(index: Int): Pair<Int, Int> {
        return cachedPageBounds[index] ?: Pair(0, 0)
    }

    suspend fun getOrLoadPageBounds(index: Int): Pair<Int, Int> = withContext(Dispatchers.IO) {
        cachedPageBounds[index]?.let { return@withContext it }

        val bounds = synchronized(pageLock) {
            cachedPageBounds[index] ?: run {
                if (index !in 0 until documentPageCount) {
                    null
                } else if (imageFolderPages.isNotEmpty()) {
                    val pageUri = imageFolderPages.getOrNull(index)
                    val resolver = contentResolver
                    if (pageUri != null && resolver != null) {
                        val renderer = imageFolderRenderers.getOrPut(index) {
                            ImageFolderPageRenderer(resolver, pageUri, deviceWidth)
                        }
                        renderer.getPixelSize(1)?.let { size ->
                            Pair(size.width, size.height).also { cachedPageBounds[index] = it }
                        }
                    } else {
                        null
                    }
                } else {
                    getOrLoadPageLocked(index)?.let { page ->
                        val pageBounds = page.bounds
                        Pair(pageBounds.x1.toInt(), pageBounds.y1.toInt()).also {
                            cachedPageBounds[index] = it
                        }
                    }
                }
            }
        }
        bounds ?: Pair(0, 0)
    }

    private fun loadDocumentLinks() {
        if (imageFolderPages.isNotEmpty()) {
            linksLoaded = true
            return
        }
        if (linksLoading || linksLoaded) return

        val totalPages = pageCount
        linksLoading = true
        linksJob = viewModelScope.launch(Dispatchers.IO) {
            try {
                val result = mutableListOf<LinkItem>()
                for (pageNum in 0 until totalPages) {
                    currentCoroutineContext().ensureActive()
                    val links = synchronized(pageLock) {
                        getOrLoadPageLocked(pageNum)?.links
                    } ?: continue
                    result.add(LinkItem(page = pageNum, links = links))
                }

                withContext(Dispatchers.Main.immediate) {
                    if (result.isNotEmpty()) {
                        documentLinks = result
                    }
                    linksLoaded = true
                    linksLoading = false
                    linksJob = null
                }
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                Log.e(TAG, "getDocumentLinks: ${e.message}")
                withContext(Dispatchers.Main.immediate) {
                    linksLoaded = true
                    linksLoading = false
                    linksJob = null
                }
            }
        }
    }

    fun toggleShowLinks() {
        showLinks = !showLinks
        if (showLinks && !linksLoaded) {
            loadDocumentLinks()
        }
    }

    suspend fun getPageIndexFromLink(link: Link): Int? {
        return withContext(Dispatchers.IO) {
            try {
                synchronized(pageLock) {
                    val currentDocument = document ?: return@withContext null
                    currentDocument.pageNumberFromLocation(currentDocument.resolveLink(link))
                }
            } catch (e: Exception) {
                Log.e(TAG, "navigateTo: ${e.message}")
                null
            }
        }
    }

    fun pushToHistory(value: Int) {
        _visitedPages.value += value
    }

    fun popFromHistory(): Result<Int> {
        if (_visitedPages.value.isNotEmpty()) {
            val last = _visitedPages.value.last()
            _visitedPages.value = _visitedPages.value.dropLast(1)

            return Result.success(last)
        }

        return Result.failure(EmptyHistoryException())
    }

    private fun hasBookBeenCompleted() {
        viewModelScope.launch {
            val book = withContext(Dispatchers.IO) {
                documentId?.let { bookDao.getBookByMd5(it) }
            }

            if (book == null) {
                _showRereadDialog.value = false
            } else {
                _showRereadDialog.value = book.status == BookStatus.COMPLETED.strName
            }
        }
    }

    fun closeRereadDialog() {
        _showRereadDialog.value = false
    }

    suspend fun rereadBook() {
        val book = documentId?.let { bookDao.getBookByMd5(it) }
        if (book == null) return

        withContext(NonCancellable) {
            updateJobMutex.withLock {
                documentId?.let { documentDao.getDocument(it) }?.let { doc ->
                    documentDao.updateDocument(
                        doc.copy(
                            currentPage = 0,
                            isRead = false,
                        )
                    )
                }

                bookDao.updateBook(
                    book.copy(
                        status = BookStatus.RE_READING.strName,
                        pagesRead = 0,
                        chaptersRead = 0
                    )
                )
            }
        }
        currentPage = 0
        _showRereadDialog.value = false
    }

    suspend fun setBookRating(rating: Int) {
        val book = documentId?.let { bookDao.getBookByMd5(it) }
        book?.let { theBook ->
            bookDao.updateBook(
                theBook.copy(
                    personalRating = rating
                )
            )
        }

        _askForRating.value = false
    }

    fun closeRatingDialog() {
        _askForRating.value = false
    }

    private suspend fun offerNextSeriesDocument(document: LLDocument) {
        val nextDocument = SeriesNavigation.nextDocument(
            current = document,
            documents = documentDao.getDocumentsNonFlow(),
        )?.takeIf { it.contentUri != null }

        if (nextDocument != null) {
            _nextSeriesDocument.value = nextDocument
        }
    }

    fun dismissNextSeriesEntryPrompt() {
        _nextSeriesDocument.value = null
    }

    suspend fun prepareNextSeriesDocument(): LLDocument? {
        updateDocumentData(atEnd = true)
        val nextDocument = _nextSeriesDocument.value
        _nextSeriesDocument.value = null
        return nextDocument
    }

    private fun releasePageTileResourcesLocked() {
        clearPageWindow()
        pageTileRenderers.values.forEach { runCatching { it.close() } }
        pageTileRenderers.clear()
        imageFolderRenderers.clear()
        imageFolderPages = emptyList()
        pageTileCache.clear()
        loadedPages.clear()
        cachedPageBounds.clear()
    }

    override fun onCleared() {
        synchronized(pageLock) {
            releasePageTileResourcesLocked()
            document?.destroy()
            document = null
        }
    }
}

class EmptyHistoryException : Exception()
