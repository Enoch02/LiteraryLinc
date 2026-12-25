package com.enoch02.booklist

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.enoch02.coverfile.BookCoverRepository
import com.enoch02.database.model.Book
import com.enoch02.resources.library.LibraryDeletionRepository
import com.enoch02.series.SeriesGroup
import com.enoch02.series.SeriesRepository
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.launch
import javax.inject.Inject

@HiltViewModel
class SeriesDetailViewModel @Inject constructor(
    private val seriesRepository: SeriesRepository,
    bookCoverRepository: BookCoverRepository,
    private val libraryDeletionRepository: LibraryDeletionRepository
) : ViewModel() {
    val covers = bookCoverRepository.latestCoverPath

    fun getSeriesGroup(normalizedName: String): Flow<SeriesGroup<Book>?> =
        seriesRepository.observeBookSeriesDetail(normalizedName)

    fun deleteBook(id: Int) {
        viewModelScope.launch(Dispatchers.IO) {
            libraryDeletionRepository.deleteBook(id)
        }
    }
}
