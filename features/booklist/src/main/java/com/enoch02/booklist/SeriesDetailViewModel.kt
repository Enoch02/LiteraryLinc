package com.enoch02.booklist

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.enoch02.coverfile.BookCoverRepository
import com.enoch02.database.dao.BookDao
import com.enoch02.database.model.Book
import com.enoch02.database.model.SeriesGroup
import com.enoch02.database.model.groupSeriesItems
import com.enoch02.database.model.normalizeSeriesName
import com.enoch02.database.model.toSeriesMetadata
import com.enoch02.database.model.toSeriesProgressItem
import com.enoch02.resources.library.LibraryDeletionRepository
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.launch
import javax.inject.Inject

@HiltViewModel
class SeriesDetailViewModel @Inject constructor(
    private val bookDao: BookDao,
    bookCoverRepository: BookCoverRepository,
    private val libraryDeletionRepository: LibraryDeletionRepository
) : ViewModel() {
    val covers = bookCoverRepository.latestCoverPath

    fun getSeriesGroup(normalizedName: String): Flow<SeriesGroup<Book>?> {
        return bookDao.getBooks().map { books ->
            val matchingBooks = books.filter { book ->
                normalizeSeriesName(book.seriesName) == normalizedName
            }

            groupSeriesItems(
                items = matchingBooks,
                metadata = { it.toSeriesMetadata() },
                progress = { it.toSeriesProgressItem() }
            ).groups.firstOrNull()
        }
    }

    fun deleteBook(id: Int) {
        viewModelScope.launch(Dispatchers.IO) {
            libraryDeletionRepository.deleteBook(id)
        }
    }
}
