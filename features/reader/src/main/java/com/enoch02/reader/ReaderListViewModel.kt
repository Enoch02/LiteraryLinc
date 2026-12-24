package com.enoch02.reader

import android.content.Context
import android.os.SystemClock
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.enoch02.coverfile.BookCoverRepository
import com.enoch02.database.dao.BookDao
import com.enoch02.database.dao.DocumentDao
import com.enoch02.database.model.Book
import com.enoch02.database.model.Book.Companion.BookStatus
import com.enoch02.database.model.LLDocument
import com.enoch02.database.model.ReaderFilter
import com.enoch02.database.model.ReaderSorting
import com.enoch02.database.model.SeriesGrouping
import com.enoch02.database.model.deleteDocument
import com.enoch02.database.model.existsAsFile
import com.enoch02.database.model.groupSeriesItems
import com.enoch02.database.model.toSeriesMetadata
import com.enoch02.database.model.toSeriesProgressItem
import com.enoch02.database.util.currentDateEpochMillis
import com.enoch02.resources.extensions.naturalCompare
import com.enoch02.resources.library.LibraryDeletionRepository
import com.enoch02.settings.SettingsRepository
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.FlowPreview
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.debounce
import kotlinx.coroutines.flow.emitAll
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.flatMapLatest
import kotlinx.coroutines.flow.flow
import kotlinx.coroutines.flow.flowOn
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.flow.transformLatest
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import java.util.concurrent.ConcurrentHashMap
import javax.inject.Inject


@HiltViewModel
class ReaderListViewModel @Inject constructor(
    private val applicationContext: Context,
    private val documentDao: DocumentDao,
    private val bookDao: BookDao,
    private val settingsRepository: SettingsRepository,
    bookCoverRepository: BookCoverRepository,
    private val libraryDeletionRepository: LibraryDeletionRepository
) :
    ViewModel() {
    val covers = bookCoverRepository.latestCoverPath
    private val documents = documentDao.getDocuments()
    private val _query = MutableStateFlow(ReaderQuery())
    private val _filter = MutableStateFlow(ReaderFilter.ALL)
    private val _searchQuery = MutableStateFlow("")
    private val _selectedDocuments = MutableStateFlow<Set<String>>(emptySet())
    private val fileExistenceCache = ConcurrentHashMap<String, FileExistenceEntry>()
    private var hasUserSelectedFilter = false

    val filter: StateFlow<ReaderFilter> = _filter
    val selectedDocuments: StateFlow<Set<String>> = _selectedDocuments
    val sorting: StateFlow<ReaderSorting> = _query
        .map { it.sorting }
        .stateIn(
            scope = viewModelScope,
            started = SharingStarted.WhileSubscribed(5000),
            initialValue = ReaderSorting.LAST_READ
        )

    val groupBySeries: StateFlow<Boolean> = settingsRepository.getPreference(
        SettingsRepository.BooleanPreferenceType.READER_GROUP_BY_SERIES
    ).stateIn(
        scope = viewModelScope,
        started = SharingStarted.WhileSubscribed(5000),
        initialValue = false
    )

    init {
        viewModelScope.launch {
            val savedOrdinal = settingsRepository.getPreference(
                SettingsRepository.IntPreferenceType.CURRENT_READER_FILTER
            ).first()

            if (!hasUserSelectedFilter) {
                val saved = ReaderFilter.entries.getOrNull(savedOrdinal) ?: ReaderFilter.ALL
                _filter.value = saved
                _query.update { it.copy(filter = saved) }
            }
        }
    }

    val trackedDocumentIds: StateFlow<Set<String>> = bookDao.getTrackedDocumentMd5s()
        .map { ids -> ids.toSet() }
        .stateIn(
            scope = viewModelScope,
            started = SharingStarted.WhileSubscribed(5000),
            initialValue = emptySet(),
        )

    @OptIn(ExperimentalCoroutinesApi::class)
    val documentsState: StateFlow<DocumentsState> = _query
        .flatMapLatest { query ->
            flow {
                emit(DocumentsState.Loading)
                emitAll(
                    documents.transformLatest { docs ->
                        emit(
                            DocumentsState.Loaded(
                                filterAndSortDocuments(docs, query)
                            )
                        )
                    }
                )
            }
        }
        .flowOn(Dispatchers.IO)
        .stateIn(
            scope = viewModelScope,
            started = SharingStarted.WhileSubscribed(5000), // 5 second timeout
            initialValue = DocumentsState.Loading
        )

    val groupedDocumentsState: StateFlow<GroupedDocumentsState> = documentsState
        .map { state ->
            when (state) {
                DocumentsState.Loading -> GroupedDocumentsState.Loading

                is DocumentsState.Loaded -> GroupedDocumentsState.Loaded(
                    groupSeriesItems(
                        items = state.documents,
                        metadata = { it.toSeriesMetadata() },
                        progress = { it.toSeriesProgressItem() },
                        includeFallbackSuggestions = true
                    )
                )
            }
        }
        .flowOn(Dispatchers.Default)
        .stateIn(
            scope = viewModelScope,
            started = SharingStarted.WhileSubscribed(5000),
            initialValue = GroupedDocumentsState.Loading
        )

    @OptIn(FlowPreview::class)
    val searchResults: StateFlow<List<LLDocument>> = _searchQuery
        .debounce { query -> if (query.isEmpty()) 0L else SEARCH_DEBOUNCE_MS }
        .combine(documentsState) { query, state ->
            if (query.isEmpty() || state !is DocumentsState.Loaded) {
                emptyList()
            } else {
                state.documents.filter {
                    it.name.contains(query, ignoreCase = true) || it.author.contains(
                        query,
                        ignoreCase = true
                    )
                }
            }
        }
        .flowOn(Dispatchers.Default)
        .stateIn(
            scope = viewModelScope,
            started = SharingStarted.WhileSubscribed(5000),
            initialValue = emptyList(),
        )

    fun updateSearchQuery(text: String) {
        _searchQuery.value = text
    }

    fun updateSorting(newSorting: ReaderSorting) {
        _query.update { it.copy(sorting = newSorting) }
    }

    fun updateGroupBySeries(enabled: Boolean) {
        viewModelScope.launch(Dispatchers.IO) {
            settingsRepository.switchPreference(
                SettingsRepository.BooleanPreferenceType.READER_GROUP_BY_SERIES,
                enabled
            )
        }
    }

    fun changeFilter(newFilter: ReaderFilter) {
        if (_filter.value == newFilter) return
        hasUserSelectedFilter = true
        _filter.value = newFilter
        _query.update { it.copy(filter = newFilter) }
        _selectedDocuments.value = emptySet()

        viewModelScope.launch(Dispatchers.IO) {
            settingsRepository.switchPreference(
                SettingsRepository.IntPreferenceType.CURRENT_READER_FILTER,
                newFilter.ordinal
            )
        }
    }

    private suspend fun filterAndSortDocuments(
        docs: List<LLDocument>,
        query: ReaderQuery
    ): List<LLDocument> {
        val filtered = buildList {
            for (document in docs) {
                currentCoroutineContext().ensureActive()
                if (filterPredicate(query.filter, document)) {
                    add(document)
                }
            }
        }

        currentCoroutineContext().ensureActive()
        return filtered.sortedWith(sortingComparator(query.sorting))
    }

    private fun filterPredicate(
        filter: ReaderFilter,
        document: LLDocument
    ): Boolean {
        return when (filter) {
            ReaderFilter.READING -> document.currentPage > 0 && document.currentPage < document.pages && !document.isRead && existsAsFile(
                document
            )

            ReaderFilter.FAVORITES -> document.isFavorite
            ReaderFilter.COMPLETED -> document.isRead
            ReaderFilter.ALL -> true
            ReaderFilter.NO_FILE -> !existsAsFile(document)
        }
    }

    private fun existsAsFile(document: LLDocument): Boolean {
        val key = "${document.id}|${document.contentUri}"
        val now = SystemClock.elapsedRealtime()
        val cached = fileExistenceCache[key]
        if (cached != null && now - cached.checkedAt < FILE_EXISTENCE_CACHE_TTL_MS) {
            return cached.exists
        }

        val exists = document.existsAsFile(applicationContext)
        fileExistenceCache[key] = FileExistenceEntry(exists, now)
        return exists
    }

    private fun sortingComparator(sorting: ReaderSorting): Comparator<LLDocument> {
        return when (sorting) {
            ReaderSorting.NAME -> Comparator { a, b -> a.name.naturalCompare(b.name) }
            ReaderSorting.LAST_READ -> compareByDescending<LLDocument> { it.lastRead }
                .thenComparator { a, b -> a.name.naturalCompare(b.name) }
                .thenBy { it.id }

            ReaderSorting.SIZE -> compareByDescending(LLDocument::sizeInMb)
            ReaderSorting.FORMAT -> compareBy(LLDocument::type)
        }
    }

    /**
     * Mark document as read or unread
     *
     * @param document document to change its read status
     * */
    fun toggleDocumentReadStatus(document: LLDocument) {
        viewModelScope.launch(Dispatchers.IO) {
            val markingRead = !document.isRead
            documentDao.updateDocument(
                document.copy(
                    isRead = markingRead,
                    currentPage = if (markingRead) document.pages else 0,
                )
            )

            if (bookDao.doesBookExistByMd5(document.id)) {
                val temp = bookDao.getBookByMd5(document.id)
                temp?.let { theBook ->
                    if (markingRead) {
                        val wasRereading = theBook.status == BookStatus.RE_READING.strName

                        bookDao.updateBook(
                            theBook.copy(
                                dateCompleted = theBook.dateCompleted ?: currentDateEpochMillis(),
                                pagesRead = document.pages,
                                pageCount = document.pages,
                                status = BookStatus.COMPLETED.strName,
                                timesReread = if (wasRereading) theBook.timesReread + 1 else theBook.timesReread,
                            )
                        )
                    } else {
                        bookDao.updateBook(
                            theBook.copy(
                                dateCompleted = null,
                                pagesRead = 0,
                                pageCount = document.pages,
                                status = BookStatus.READING.strName,
                            )
                        )
                    }
                }
            }
        }
    }

    /**
     * Add or remove a document from favorites
     *
     * @param document document to change its favorite status
     * */
    fun toggleFavoriteStatus(document: LLDocument) {
        viewModelScope.launch(Dispatchers.IO) {
            documentDao.updateDocument(document.copy(isFavorite = !document.isFavorite))
        }
    }

    /**
     * Add a new document to the book list for `tracking`
     *
     * @param document The document to add to the book list database
     */
    fun createBookListEntry(document: LLDocument) {
        viewModelScope.launch(Dispatchers.IO) {
            if (!bookDao.doesBookExistByMd5(document.id) && document.autoTrackable) {
                val now = currentDateEpochMillis()
                val pagesRead = if (document.currentPage < 0) {
                    0
                } else {
                    document.currentPage
                }

                val newBook = Book(
                    title = document.name,
                    author = document.author,
                    seriesName = document.seriesName,
                    seriesVolume = document.seriesVolume,
                    pagesRead = pagesRead,
                    pageCount = document.pages,
                    dateStarted = now,
                    documentMd5 = document.id,
                    coverImageName = document.cover,
                    status = BookStatus.READING.strName
                )

                bookDao.insertBook(newBook)
            }
        }
    }

    /**
     * Remove a document from the book list database
     *
     * @param documentId the md5 of the document
     * */
    fun removeBookListEntry(documentId: String) {
        viewModelScope.launch(Dispatchers.IO) {
            libraryDeletionRepository.deleteBookByDocumentMd5(documentId)
        }
    }

    fun toggleDocumentAutoTracking(document: LLDocument) {
        viewModelScope.launch(Dispatchers.IO) {
            documentDao.updateDocument(document.copy(autoTrackable = !document.autoTrackable))
        }
    }

    suspend fun deleteDocument(document: LLDocument): Result<Unit> {
        if (document.deleteDocument(applicationContext)) {
            libraryDeletionRepository.deleteDocument(document)
            return Result.success(Unit)
        } else {
            return Result.failure(Exception("Document may have been moved or deleted"))
        }
    }

    suspend fun deleteDocumentEntry(document: LLDocument) {
        libraryDeletionRepository.deleteDocument(document)
    }

    fun isDocumentSelected(id: String): Boolean = id in _selectedDocuments.value

    fun hasSelectedDocuments(): Boolean = _selectedDocuments.value.isNotEmpty()

    fun addToSelectedDocs(id: String) {
        _selectedDocuments.update { it + id }
    }

    fun removeFromSelectedBooks(id: String) {
        _selectedDocuments.update { it - id }
    }

    fun deleteSelectedDocs() {
        viewModelScope.launch(Dispatchers.IO) {
            val selectedIds = _selectedDocuments.value
            val docsById = documents.first().associateBy { it.id }

            for (id in selectedIds) {
                docsById[id]?.let { deleteDocument(it) }
            }
            _selectedDocuments.update { it - selectedIds }
        }
    }

    fun clearSelectedDocs() {
        _selectedDocuments.value = emptySet()
    }

    fun selectAllDocuments() {
        viewModelScope.launch(Dispatchers.IO) {
            when (val docsState = documentsState.value) {
                is DocumentsState.Loaded -> {
                    val ids = docsState.documents.map { it.id }.toSet()
                    _selectedDocuments.update { it + ids }
                }

                DocumentsState.Loading -> {}
            }
        }
    }

    fun invertSelection() {
        viewModelScope.launch(Dispatchers.IO) {
            when (val docsState = documentsState.value) {
                is DocumentsState.Loaded -> {
                    val allIds = docsState.documents.map { it.id }.toSet()
                    _selectedDocuments.update { selected -> allIds - selected }
                }

                DocumentsState.Loading -> {}
            }
        }
    }

}

private data class ReaderQuery(
    val sorting: ReaderSorting = ReaderSorting.LAST_READ,
    val filter: ReaderFilter = ReaderFilter.ALL,
)

private data class FileExistenceEntry(
    val exists: Boolean,
    val checkedAt: Long,
)

private const val FILE_EXISTENCE_CACHE_TTL_MS = 5_000L
private const val SEARCH_DEBOUNCE_MS = 300L

sealed class DocumentsState {
    data object Loading : DocumentsState()
    data class Loaded(val documents: List<LLDocument>) : DocumentsState()
}

sealed class GroupedDocumentsState {
    data object Loading : GroupedDocumentsState()
    data class Loaded(val grouping: SeriesGrouping<LLDocument>) : GroupedDocumentsState()
}
