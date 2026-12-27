package com.enoch02.booklist

import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.snapshotFlow
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.enoch02.booklist.components.BookViewMode
import com.enoch02.coverfile.BookCoverRepository
import com.enoch02.database.dao.BookDao
import com.enoch02.database.model.Book
import com.enoch02.database.model.Sorting
import com.enoch02.database.model.StatusFilter
import com.enoch02.database.sync.BookDocumentDataManager
import com.enoch02.resources.extensions.naturalCompare
import com.enoch02.resources.extensions.uniqueAdd
import com.enoch02.resources.extensions.uniqueAddAll
import com.enoch02.resources.library.LibraryDeletionRepository
import com.enoch02.series.SeriesGrouping
import com.enoch02.series.SeriesRepository
import com.enoch02.settings.SettingsRepository
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.channels.Channel
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.receiveAsFlow
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import javax.inject.Inject

sealed interface BookListEvent {
    data object AssignSeriesFailed : BookListEvent
}

@HiltViewModel
class BookListViewModel @Inject constructor(
    private val bookDao: BookDao,
    private val bookDocumentDataManager: BookDocumentDataManager,
    private val seriesRepository: SeriesRepository,
    bookCoverRepository: BookCoverRepository,
    private val settingsRepository: SettingsRepository,
    private val libraryDeletionRepository: LibraryDeletionRepository,
) : ViewModel() {
    private val books = bookDao.getBooks()
    private val covers = bookCoverRepository.latestCoverPath
    private val _events = Channel<BookListEvent>(Channel.BUFFERED)
    val events: Flow<BookListEvent> = _events.receiveAsFlow()

    private val _selectedBooks = mutableStateListOf<Int>()
    val selectedBooks: List<Int> = _selectedBooks

    val selectedBookTypes: StateFlow<List<String>> = combine(
        books,
        snapshotFlow { _selectedBooks.toList() }
    ) { allBooks, selectedIds ->
        val typesById = allBooks.mapNotNull { book ->
            book.id?.let { id -> id to book.type }
        }.toMap()
        selectedIds.mapNotNull { id -> typesById[id] }
    }.stateIn(
        scope = viewModelScope,
        started = SharingStarted.WhileSubscribed(5000),
        initialValue = emptyList()
    )

    private val _sorting = MutableStateFlow(Sorting.ALPHABETICAL)
    val sorting: StateFlow<Sorting> = _sorting

    private val _viewMode = MutableStateFlow(BookViewMode.LIST_VIEW)
    val viewMode: StateFlow<BookViewMode> = _viewMode

    val statusFilter: StateFlow<StatusFilter?> = settingsRepository.getPreference(
        SettingsRepository.IntPreferenceType.CURRENT_BOOKLIST_STATUS_FILTER
    ).map<Int, StatusFilter?> { ordinal ->
        StatusFilter.entries.getOrNull(ordinal) ?: StatusFilter.ALL
    }.stateIn(
        scope = viewModelScope,
        started = SharingStarted.WhileSubscribed(5000),
        initialValue = null
    )

    val groupBySeries: StateFlow<Boolean> = settingsRepository.getPreference(
        SettingsRepository.BooleanPreferenceType.BOOKLIST_GROUP_BY_SERIES
    ).stateIn(
        scope = viewModelScope,
        started = SharingStarted.WhileSubscribed(5000),
        initialValue = false
    )

    fun getBooks(filter: Int, sorting: Sorting, status: StatusFilter): Flow<List<Book>> {
        val filteredBooks = filterBooks(filter)
        val sortedBooks = sortBooks(sorting = sorting, filteredBooks = filteredBooks)
        val final = filterStatus(status = status, sortedBooks = sortedBooks)

        return final
    }

    fun getBookGroups(
        filter: Int,
        sorting: Sorting,
        status: StatusFilter
    ): Flow<SeriesGrouping<Book>> = seriesRepository.observeGroupedBooks(
        books = getBooks(filter, sorting, status)
    )

    private fun filterBooks(filter: Int): Flow<List<Book>> {
        return if (filter == 0) {
            books
        } else {
            books.map { books ->
                books.filter { book ->
                    book.type == Book.Companion.BookType.entries[filter].strName
                }
            }
        }
    }

    private fun sortBooks(sorting: Sorting, filteredBooks: Flow<List<Book>>): Flow<List<Book>> {
        return when (sorting) {
            Sorting.ALPHABETICAL -> {
                filteredBooks.map { books ->
                    books.sortedWith(
                        Comparator { a, b ->
                            a.title.naturalCompare(b.title)
                        }
                    )
                }
            }

            Sorting.ALPHABETICAL_REVERSE -> {
                filteredBooks.map { books ->
                    books.sortedWith(
                        Comparator { a, b ->
                            a.title.naturalCompare(b.title)
                        }
                    )
                        .asReversed()
                }
            }

            Sorting.DATE_STARTED -> {
                filteredBooks.map { books -> books.sortedBy { it.dateStarted } }
            }

            Sorting.DATE_STARTED_REVERSE -> {
                filteredBooks.map { books -> books.sortedByDescending { it.dateStarted } }
            }
        }
    }

    private fun filterStatus(
        status: StatusFilter,
        sortedBooks: Flow<List<Book>>
    ): Flow<List<Book>> {
        return if (status == StatusFilter.ALL) {
            sortedBooks
        } else {
            sortedBooks.map { books ->
                books.filter { book -> book.status == status.stringify() }
            }
        }
    }

    fun getCovers() = covers

    fun updateSorting(newSorting: Sorting) {
        _sorting.value = newSorting
    }

    fun updateViewMode(mode: BookViewMode) {
        _viewMode.value = mode
    }

    fun updateGroupBySeries(enabled: Boolean) {
        viewModelScope.launch(Dispatchers.IO) {
            settingsRepository.switchPreference(
                SettingsRepository.BooleanPreferenceType.BOOKLIST_GROUP_BY_SERIES,
                enabled
            )
        }
    }

    fun changeBookStatusFilter(newValue: StatusFilter) {
        viewModelScope.launch(Dispatchers.IO) {
            settingsRepository.switchPreference(
                SettingsRepository.IntPreferenceType.CURRENT_BOOKLIST_STATUS_FILTER,
                newValue.ordinal
            )
        }
    }

    fun deleteBook(id: Int) {
        viewModelScope.launch(Dispatchers.IO) {
            libraryDeletionRepository.deleteBook(id)
        }
    }

    fun isBookSelected(id: Int): Boolean = _selectedBooks.contains(id)

    fun addToSelectedBooks(id: Int) {
        _selectedBooks.uniqueAdd(id)
    }

    fun removeFromSelectedBooks(id: Int) {
        _selectedBooks.remove(id)
    }

    fun deleteSelectedBooks() {
        viewModelScope.launch(Dispatchers.IO) {
            val selectedIds = _selectedBooks.toList()
            if (selectedIds.isEmpty()) return@launch

            libraryDeletionRepository.deleteBooks(selectedIds)
            _selectedBooks.removeAll(selectedIds.toSet())
        }
    }

    fun assignSeriesToSelectedBooks(
        seriesName: String,
        sequential: Boolean = false,
        startingEntry: Int = 1,
        bookType: String? = null
    ) {
        viewModelScope.launch(Dispatchers.IO) {
            val selectedIds = _selectedBooks.toList()
            if (selectedIds.isEmpty()) return@launch

            val selectedIdSet = selectedIds.toSet()
            val result = runBooklistSeriesAssignment {
                val books = bookDao.getBooks().first()
                val assignments = SeriesAssignmentPlanner.plan(
                    books = books.filter { it.id in selectedIdSet },
                    seriesName = seriesName,
                    sequential = sequential,
                    startingEntry = startingEntry,
                    bookType = bookType
                )
                bookDocumentDataManager.assignSeriesManually(assignments)
            }
            if (result.isSuccess) {
                _selectedBooks.removeAll(selectedIdSet)
            } else {
                _events.send(BookListEvent.AssignSeriesFailed)
            }
        }
    }

    fun clearSelectedBooks() {
        _selectedBooks.clear()
    }

    fun selectAllBooks(currentType: Int) {
        viewModelScope.launch(Dispatchers.IO) {
            val books = filterBooks(currentType).first()
            val ids = books.mapNotNull { it.id }

            _selectedBooks.uniqueAddAll(ids)
        }
    }

    fun invertSelection(currentType: Int) {
        viewModelScope.launch(Dispatchers.IO) {
            val books = filterBooks(currentType).first()
            val unSelectedBooks = books
                .filterNot { book -> _selectedBooks.contains(book.id) }
                .map { it.id!! }

            _selectedBooks.clear()
            _selectedBooks.addAll(unSelectedBooks)
        }
    }

    fun searchFor(text: String, currentType: Int, statusFilter: StatusFilter): Flow<List<Book>> {
        val booksFilteredByType = filterBooks(currentType)
        val booksFilteredByStatus =
            filterStatus(status = statusFilter, sortedBooks = booksFilteredByType)

        return booksFilteredByStatus.map { documents ->
            if (text.isBlank()) {
                emptyList()
            } else {
                documents.filter {
                    it.title.contains(text, ignoreCase = true) ||
                            it.author.contains(text, ignoreCase = true)
                }
            }
        }
    }
}

internal suspend fun runBooklistSeriesAssignment(
    block: suspend () -> Unit
): Result<Unit> = try {
    block()
    Result.success(Unit)
} catch (e: CancellationException) {
    throw e
} catch (e: Exception) {
    Result.failure(e)
}