package com.enoch02.reader

import android.content.Context
import androidx.compose.runtime.mutableStateListOf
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
import com.enoch02.database.model.deleteDocument
import com.enoch02.database.model.existsAsFile
import com.enoch02.database.util.currentDateEpochMillis
import com.enoch02.resources.extensions.naturalCompare
import com.enoch02.resources.extensions.uniqueAddAll
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.flatMapLatest
import kotlinx.coroutines.flow.flow
import kotlinx.coroutines.flow.flowOn
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import javax.inject.Inject


@HiltViewModel
class ReaderListViewModel @Inject constructor(
    private val applicationContext: Context,
    private val documentDao: DocumentDao,
    private val bookDao: BookDao,
    bookCoverRepository: BookCoverRepository
) :
    ViewModel() {
    val covers = bookCoverRepository.latestCoverPath
    private val documents = documentDao.getDocuments()
    private val _sorting = MutableStateFlow(ReaderSorting.LAST_READ)
    private val _filter = MutableStateFlow(ReaderFilter.ALL)
    private val _selectedDocuments = mutableStateListOf<String>()

    val selectedDocuments: List<String> = _selectedDocuments

    val trackedDocumentIds: StateFlow<Set<String>> = bookDao.getTrackedDocumentMd5s()
        .map { ids -> ids.toSet() }
        .stateIn(
            scope = viewModelScope,
            started = SharingStarted.WhileSubscribed(5000),
            initialValue = emptySet(),
        )

    @OptIn(ExperimentalCoroutinesApi::class)
    val documentsState: StateFlow<DocumentsState> = combine(_sorting, _filter) { sorting, filter ->
        getDocuments(sorting, filter)
    }.flatMapLatest { it }
        .stateIn(
            scope = viewModelScope,
            started = SharingStarted.WhileSubscribed(5000), // 5 second timeout
            initialValue = DocumentsState.Loading
        )


    /**
     * Retrieve (if any) documents from the database
     *
     * @param sorting how should the documents be sorted?
     * @param filter  what type of documents should be returned?
     * @return a list of the documents in a flow
     * */
    private fun getDocuments(sorting: ReaderSorting, filter: ReaderFilter): Flow<DocumentsState> {
        return flow {
            emit(DocumentsState.Loading)
            documents.collect { documents ->
                emit(
                    DocumentsState.Loaded(
                        documents
                            .filter { filterPredicate(applicationContext, filter, it) }
                            .sortedWith(sortingComparator(sorting))
                    )
                )
            }
        }.flowOn(Dispatchers.IO)
    }

    fun updateSorting(sorting: ReaderSorting) {
        _sorting.value = sorting
    }

    fun updateFilter(filter: ReaderFilter) {
        _filter.value = filter
        _selectedDocuments.clear()
    }

    private fun filterPredicate(
        context: Context,
        filter: ReaderFilter,
        document: LLDocument
    ): Boolean {
        return when (filter) {
            ReaderFilter.READING -> document.currentPage > 0 && document.currentPage < document.pages && !document.isRead && document.existsAsFile(
                context
            )

            ReaderFilter.FAVORITES -> document.isFavorite
            ReaderFilter.COMPLETED -> document.isRead
            ReaderFilter.ALL -> true
            ReaderFilter.NO_FILE -> !document.existsAsFile(context)
        }
    }

    private fun sortingComparator(sorting: ReaderSorting): Comparator<LLDocument> {
        return when (sorting) {
            ReaderSorting.NAME -> Comparator { a, b -> a.name.naturalCompare(b.name) }
            ReaderSorting.LAST_READ -> compareByDescending(LLDocument::lastRead)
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
                    pagesRead = pagesRead,
                    pageCount = document.pages,
                    dateStarted = now,
                    documentMd5 = document.id,
                    coverImageName = document.cover,
                    status = Book.Companion.BookStatus.READING.strName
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
            if (bookDao.doesBookExistByMd5(documentId)) {
                bookDao.deleteBookWith(documentId)
            }
        }
    }

    fun toggleDocumentAutoTracking(document: LLDocument) {
        viewModelScope.launch(Dispatchers.IO) {
            documentDao.updateDocument(document.copy(autoTrackable = !document.autoTrackable))
        }
    }

    suspend fun deleteDocument(document: LLDocument): Result<Unit> {
        if (document.deleteDocument(applicationContext)) {
            documentDao.deleteDocument(document.contentUri.toString())
            return Result.success(Unit)
        } else {
            return Result.failure(Exception("Document may have been moved or deleted"))
        }
    }

    suspend fun deleteDocumentEntry(document: LLDocument) {
        documentDao.deleteDocument(document.contentUri.toString())
    }

    fun isDocumentSelected(id: String): Boolean = _selectedDocuments.contains(id)

    fun addToSelectedDocs(id: String) {
        if (!_selectedDocuments.contains(id)) {
            _selectedDocuments.add(id)
        }
    }

    fun removeFromSelectedBooks(id: String) {
        _selectedDocuments.remove(id)
    }

    fun deleteSelectedDocs() {
        viewModelScope.launch(Dispatchers.IO) {
            val docs = documents.first()

            for (id in _selectedDocuments) {
                val docToDelete = docs.find { it.id == id }
                if (docToDelete != null) {
                    deleteDocument(docToDelete)
                }
            }
            _selectedDocuments.clear()
        }
    }

    fun clearSelectedDocs() {
        _selectedDocuments.clear()
    }

    fun selectAllDocuments() {
        viewModelScope.launch(Dispatchers.IO) {
            when (val docsState = documentsState.value) {
                is DocumentsState.Loaded -> {
                    val ids = docsState.documents.map { it.id }
                    _selectedDocuments.uniqueAddAll(ids)
                }

                DocumentsState.Loading -> {}
            }
        }
    }

    fun invertSelection() {
        viewModelScope.launch(Dispatchers.IO) {
            when (val docsState = documentsState.value) {
                is DocumentsState.Loaded -> {
                    val unSelectedDocs = docsState.documents
                        .filterNot { document -> _selectedDocuments.contains(document.id) }
                        .map { it.id }

                    _selectedDocuments.clear()
                    _selectedDocuments.uniqueAddAll(unSelectedDocs)
                }

                DocumentsState.Loading -> {}
            }
        }
    }

    fun searchFor(text: String): Flow<List<LLDocument>> {
        return flow {
            when (val docsState = documentsState.value) {
                is DocumentsState.Loaded -> {
                    if (text.isEmpty()) {
                        emit(emptyList())
                    } else {
                        emit(
                            docsState.documents.filter {
                                it.name.contains(text, ignoreCase = true) || it.author.contains(
                                    text,
                                    ignoreCase = true
                                )
                            }
                        )
                    }

                }

                DocumentsState.Loading -> {
                    emit(emptyList())
                }
            }
        }
    }
}

sealed class DocumentsState {
    data object Loading : DocumentsState()
    data class Loaded(val documents: List<LLDocument>) : DocumentsState()
}
