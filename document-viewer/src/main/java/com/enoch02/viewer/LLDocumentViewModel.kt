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
import com.enoch02.database.dao.BookDao
import com.enoch02.database.dao.DocumentDao
import com.enoch02.database.model.Book.Companion.BookStatus
import com.enoch02.database.model.LLDocument
import com.enoch02.resources.mupdf.ContentInputStream
import com.enoch02.resources.mupdf.model.Item
import com.enoch02.resources.mupdf.model.LinkItem
import com.enoch02.resources.mupdf.model.SearchResult
import com.enoch02.settings.ReadingProgressManager
import com.enoch02.settings.SettingsRepository
import com.enoch02.viewer.model.ContentState
import com.enoch02.viewer.rendering.MuPdfPageTileRenderer
import com.enoch02.viewer.rendering.PagePixelSize
import com.enoch02.viewer.rendering.PageTile
import com.enoch02.viewer.rendering.PageTileBitmapCache
import com.enoch02.viewer.rendering.PageTileKey
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import java.io.IOException
import java.time.Instant
import java.util.Calendar
import java.util.Date
import javax.inject.Inject

private const val TAG = "LLDocumentView"
private const val PAGE_TILE_SIZE = 512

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
    val readingProgressManager: ReadingProgressManager
) : ViewModel() {
    var contentState by mutableStateOf(ContentState.LOADING)
    private var document by mutableStateOf<Document?>(null)
    var currentPage by mutableIntStateOf(0)
    val pages = mutableStateListOf<Page>()
    var hasOutline by mutableStateOf(false)
    val flatOutline = mutableStateListOf<Item>()
    var searchQuery by mutableStateOf("")
    var searchResults by mutableStateOf(emptyList<SearchResult>())
    var showSearchResults by mutableStateOf(false)
    var searchInProgress by mutableStateOf(false)
    var documentLinks by mutableStateOf(emptyList<LinkItem>())
    var showLinks by mutableStateOf(false)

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

    private var docTitle by mutableStateOf("")
    private var docKey = ""
    private var size: Long = -1

    private var documentPageCount = 0
    private var documentId: String? = null

    private val pageLock = Any()
    private val pageTileRenderers = mutableMapOf<Int, MuPdfPageTileRenderer>()
    private val pageTileCache = PageTileBitmapCache()
    private val updateJobMutex = Mutex()
    private val documentAccessLock = Any()

    private var deviceWidth = 0

    val dynamicColor = getPreference(key = SettingsRepository.BooleanPreferenceType.DYNAMIC_COLOR)
    var showBarsInit = false

    fun initDocument(context: Context, uri: Uri, mimeType: String?, id: String?) {
        var cursor: Cursor? = null

        docKey = uri.toString()
        documentId = id
        deviceWidth = context.resources.displayMetrics.widthPixels
        viewModelScope.launch(Dispatchers.IO) {
            showBarsInit =
                getPreference(key = SettingsRepository.BooleanPreferenceType.SHOW_DOC_VIEWER_BARS).first()
        }

        try {
            cursor = context.contentResolver.query(uri, null, null, null, null)
            if (cursor != null && cursor.moveToFirst()) {
                var idx = cursor.getColumnIndex(OpenableColumns.DISPLAY_NAME)
                if (idx >= 0 && cursor.getType(idx) == Cursor.FIELD_TYPE_STRING)
                    docTitle = cursor.getString(idx)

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

    private fun openDocument(context: Context, uri: Uri, size: Long, mimetype: String) {
        viewModelScope.launch(Dispatchers.IO) {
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

                // Replace, rather than leave, any previously opened document.
                releasePageTileResources()
                document?.destroy()
                document = openedDocument

                if (openedDocument.needsPassword()) {
                    requiresPassword = true
                } else {
                    documentPageCount = openedDocument.countPages()
                    getCurrentPage()
                    loadOutline()
                    loadPages()
                    getDocumentLinks()
                    _documentInfo.value = DocumentInfo(
                        openedDocument.getMetaData(Document.META_INFO_TITLE),
                        openedDocument.getMetaData(Document.META_INFO_AUTHOR),
                        openedDocument.getMetaData(Document.META_INFO_SUBJECT),
                        openedDocument.getMetaData(Document.META_INFO_CREATIONDATE),
                        openedDocument.getMetaData(Document.META_INFO_MODIFICATIONDATE),
                        openedDocument.getMetaData(Document.META_INFO_CREATOR),
                        openedDocument.getMetaData(Document.META_INFO_PRODUCER),
                        openedDocument.getMetaData(Document.META_INFO_KEYWORDS),
                        openedDocument.getMetaData(Document.META_ENCRYPTION),
                    )
                    contentState = ContentState.NOT_LOADING

                    hasBookBeenCompleted()
                }
            } catch (e: Exception) {
                releasePageTileResources()
                document?.destroy()
                document = null
                // catch exception that occurs when user closes the viewer before a document loads
                contentState = ContentState.DOCUMENT_CANT_BE_OPENED
                Log.e(TAG, "openDocument: ${e.message}")
            }
        }
    }

    private fun loadPages() {
        try {
            if (document != null) {
                for (i in 0..<documentPageCount) {
                    val page = document!!.loadPage(i)
                    pages.add(page)
                }
            }
        } catch (e: Exception) {
            Log.e(TAG, "loadPages: ${e.message}")
        }
    }

    suspend fun renderPageTiles(
        index: Int,
        scale: Int,
        visibleRegion: PageTileRegion? = null,
    ): PageTileFrame? = withContext(Dispatchers.IO) {
        require(scale in 1..3) { "scale must be between 1 and 3" }
        val coroutineContext = currentCoroutineContext()

        synchronized(pageLock) {
            val page = pages.getOrNull(index) ?: return@synchronized null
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

    private suspend fun getCurrentPage() {
        val doc = documentId?.let { documentDao.getDocument(it) }
        val book = documentId?.let { bookDao.getBookByMd5(it) }

        currentPage = doc?.currentPage ?: book?.pagesRead ?: 0

        // synchronize currentPage with zero indexing expected by the pager
        if (currentPage > 0) {
            currentPage--
        } else {
            // Ensure currentPage is never negative
            currentPage = 0
        }
    }

    private suspend fun loadOutline() {
        withContext(Dispatchers.IO) {
            try {
                val outline = document?.loadOutline()

                if (outline == null) {
                    throw Exception()
                } else {
                    flattenOutlineNodes(outline, "")
                    hasOutline = true
                }

                flatOutline.sortBy { it.page }
            } catch (e: Exception) {
                Log.e(TAG, "loadOutline: $docTitle has no outline")
            }
        }
    }

    private fun flattenOutlineNodes(
        list: Array<Outline>,
        indent: String
    ) {
        if (document != null) {
            for (node in list) {
                if (node.title != null) {
                    val page = document!!.pageNumberFromLocation(document!!.resolveLink(node))
                    flatOutline.add(Item(indent + node.title, page, node.uri))
                }
                if (node.down != null) flattenOutlineNodes(node.down, "$indent    ")
            }
        }
    }

    fun getDocumentTitle(): String {
        var title: String

        synchronized(documentAccessLock) {
            title = document?.getMetaData(Document.META_INFO_TITLE)
                ?: docTitle
        }

        return title
    }

    fun authenticate(context: Context) {
        if (document?.authenticatePassword(password) == true) {
            viewModelScope.launch(Dispatchers.IO) {
                documentPageCount = document!!.countPages()
                getCurrentPage()
                loadOutline()
                loadPages()
                getDocumentLinks()

                contentState = ContentState.NOT_LOADING

                hasBookBeenCompleted()
            }

            requiresPassword = false
        } else {
            Toast.makeText(context, "Incorrect password", Toast.LENGTH_SHORT).show()
        }
    }

    /**
     * Update stored document info
     */
    suspend fun updateDocumentData() {
        updateJobMutex.withLock {
            val doc = documentId?.let { documentDao.getDocument(it) }
            if (doc != null) {
                val lastRead =
                    if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
                        Date.from(Instant.now())
                    } else {
                        Calendar.getInstance().time
                    }

                // adding 1 because the pager and lib are zero indexed
                val modifiedDocument = doc.copy(
                    pages = documentPageCount,
                    currentPage = currentPage + 1,
                    lastRead = lastRead,
                    isRead = (currentPage + 1) == documentPageCount
                )

                documentDao.updateDocument(modifiedDocument)

                if (doc.autoTrackable) {
                    updateBookListEntry(modifiedDocument)
                }
            }
        }
    }

    /**
     * Update an item in the book list with updated progress whenever
     * a document is closed
     *
     * @param document the md5 of the document
     * */
    private suspend fun updateBookListEntry(document: LLDocument) {
        val book = bookDao.getBookByMd5(document.id)
        val isComplete = document.currentPage == document.pages
        val completionDate = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            Instant.now().toEpochMilli()
        } else {
            Calendar.getInstance().time.time
        }

        book?.let { theBook ->
            if (theBook.pagesRead <= document.currentPage) {
                //                  check if book has not been completed in the past
                if (isComplete && theBook.dateCompleted == null) {
                    readingProgressManager.incrementReadingGoalProgress()

                    if (theBook.personalRating == 0) {
                        _askForRating.value = true
                    }
                }

                bookDao.updateBook(
                    theBook.copy(
                        pageCount = document.pages,
                        pagesRead = document.currentPage,
                        coverImageName = if (theBook.coverImageName.isNullOrEmpty()) document.cover else theBook.coverImageName,
                        status = if (document.pages == document.currentPage) BookStatus.COMPLETED.strName else theBook.status,
                        dateCompleted = if (isComplete && theBook.dateCompleted == null) {
                            completionDate
                        } else {
                            theBook.dateCompleted
                        },
                        timesReread = if (isComplete && theBook.status == BookStatus.RE_READING.strName) theBook.timesReread + 1 else theBook.timesReread
                    )
                )
            }
        }
    }

    /**
     * Initiate searching the document for a query text
     *
     * @param noResultAction what to do when no query match is found
     * */
    fun startSearch(noResultAction: () -> Unit) {
        val results = mutableListOf<SearchResult>()
        searchResults = emptyList()
        searchInProgress = true

        viewModelScope.launch(Dispatchers.IO) {
            pages.forEachIndexed { pageNum, page ->
                val hits = page.search(searchQuery)

                hits.forEach { quads ->
                    results.add(
                        SearchResult(
                            pageNumber = pageNum,
                            text = searchQuery,
                            quads = quads
                        )
                    )
                }
            }

            if (results.isNotEmpty()) {
                showSearchResults = true
            } else {
                withContext(Dispatchers.Main) {
                    noResultAction()
                }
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
        val page = pages[index]

        return Pair(page.bounds.x1.toInt(), page.bounds.y1.toInt())
    }

    private fun getDocumentLinks() {
        val result = mutableListOf<LinkItem>()

        viewModelScope.launch(Dispatchers.IO) {
            try {
                pages.forEachIndexed { pageNum, page ->
                    result.add(
                        LinkItem(
                            page = pageNum,
                            links = page.links
                        )
                    )
                }

                if (result.isNotEmpty()) {
                    documentLinks = result
                }
            } catch (e: Exception) {
                e.printStackTrace()
                Log.e(TAG, "getDocumentLinks: ${e.message}")
            }
        }
    }

    fun toggleShowLinks() {
        showLinks = !showLinks
    }

    fun getPageIndexFromLink(link: Link): Int? {
        try {
            synchronized(documentAccessLock) {
                return document!!.pageNumberFromLocation(document!!.resolveLink(link))
            }
        } catch (e: Exception) {
            Log.e(TAG, "navigateTo: ${e.message}")
            return null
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
        viewModelScope.launch(Dispatchers.IO) {
            val book = documentId?.let { bookDao.getBookByMd5(it) }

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
        book?.let { theBook ->
            bookDao.updateBook(
                theBook.copy(
                    status = BookStatus.RE_READING.strName,
                    pagesRead = 0
                )
            )
            currentPage = 0

            _showRereadDialog.value = false
        }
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

    private fun releasePageTileResources() {
        synchronized(pageLock) {
            pageTileRenderers.values.forEach { runCatching { it.close() } }
            pageTileRenderers.clear()
            pageTileCache.clear()
            pages.clear()
        }
    }

    override fun onCleared() {
        releasePageTileResources()
        document?.destroy()
    }
}

class EmptyHistoryException : Exception()

data class DocumentInfo(
    val title: String = "",
    val author: String = "",
    val subject: String = "",
    val creationDate: String = "",
    val modDate: String = "",
    val creator: String = "",
    val producer: String = "",
    val keywords: String = "",
    val encryption: String = "",
)
