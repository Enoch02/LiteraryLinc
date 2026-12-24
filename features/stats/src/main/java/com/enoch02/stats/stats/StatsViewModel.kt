package com.enoch02.stats.stats

import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.enoch02.database.dao.BookDao
import com.enoch02.database.dao.DocumentDao
import com.enoch02.database.model.Book
import com.enoch02.settings.ReadingProgressManager
import com.enoch02.settings.ReadingSessionManager
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch
import java.text.NumberFormat
import java.util.Locale
import javax.inject.Inject
import kotlin.math.roundToInt

@HiltViewModel
class StatsViewModel @Inject constructor(
    bookDao: BookDao,
    documentDao: DocumentDao,
    private val readingProgressManager: ReadingProgressManager,
    readingSessionManager: ReadingSessionManager
) : ViewModel() {
    private val booksFlow = bookDao.getBooks()
    private val documentsFlow = documentDao.getDocuments()
    var totalCount by mutableIntStateOf(0)
    var pagesReadCount by mutableIntStateOf(0)
    var currentlyReadingCount by mutableIntStateOf(0)
    var totalHoursRead by mutableIntStateOf(0)
    var fastestCompletedBook by mutableStateOf("")
    var booksReadThisYear by mutableIntStateOf(0)
    var averageRating by mutableIntStateOf(0)
    var completedBooksByYear by mutableStateOf<Map<Int, Int>>(emptyMap())
    var completionYear by mutableIntStateOf(currentYearUtc())
        private set
    var completedBooksByMonth by mutableStateOf(completedBooksByMonth(emptyList(), completionYear))
        private set
    var libraryBreakdowns by mutableStateOf(LibraryBreakdowns())
    var totalReadingDurationMillis by mutableLongStateOf(0L)
    private var booksSnapshot: List<Book> = emptyList()

    var currentReadingStreak = readingProgressManager.getReadingStreak()
    var longestReadingStreak = readingProgressManager.getLongestReadingStreak()
    val readingGoal = readingProgressManager.getReadingGoal()
    val readingProgress = readingProgressManager.getReadingGoalProgress()

    init {
        collectOtherStats()
        viewModelScope.launch(Dispatchers.IO) {
            readingSessionManager.getTotalDurationMillis().collect { duration ->
                totalReadingDurationMillis = duration
            }
        }
    }

    private fun collectOtherStats() {
        viewModelScope.launch(Dispatchers.IO) {
            combine(booksFlow, documentsFlow) { books, documents -> books to documents }
                .collect { (books, documents) ->
                    totalCount = books.size
                    booksSnapshot = books
                    pagesReadCount = books.sumOf { it.pagesRead }
                    currentlyReadingCount =
                        books.filter { it.status == Book.Companion.BookStatus.READING.strName }.size
                    computeTotalHoursRead(books)
                    computeFastestCompletedBook(books)
                    booksReadThisYear = computeBooksReadThisYear(books)
                    averageRating = computeAverageRating(books)
                    completedBooksByYear = completedBooksByYear(books)
                    completedBooksByMonth = completedBooksByMonth(books, completionYear)
                    libraryBreakdowns = calculateLibraryBreakdowns(books, documents)
                }
        }
    }

    private fun computeTotalHoursRead(books: List<Book>) {
        totalHoursRead = calculateTotalHoursRead(books)
    }

    private fun computeFastestCompletedBook(books: List<Book>) {
        fastestCompletedBook = findFastestCompletedBookTitle(books)
    }

    private fun computeBooksReadThisYear(books: List<Book>): Int {
        return books.filter { isThisYear(it.dateStarted) && it.status == Book.Companion.BookStatus.COMPLETED.strName }.size
    }

    private fun computeAverageRating(books: List<Book>): Int {
        val avg = books.map { it.personalRating }.filter { it > 0 }.average()

        return if (avg.isNaN()) {
            0
        } else {
            avg.roundToInt()
        }
    }

    private fun isThisYear(timestamp: Long?): Boolean {
        return isTimestampInYear(timestamp, currentYearUtc())
    }

    fun selectCompletionYear(year: Int) {
        if (year !in completedBooksByYear.keys) return
        completionYear = year
        completedBooksByMonth = completedBooksByMonth(booksSnapshot, year)
    }

    fun updateReadingStreak() {
        viewModelScope.launch(Dispatchers.IO) {
            readingProgressManager.updateReadingStreak(isBookOpen = false)
        }
    }

    fun updateReadingGoalData(newGoal: Int, newProgress: Int) {
        viewModelScope.launch(Dispatchers.IO) {
            readingProgressManager.setReadingGoal(newGoal)

            // only update if there is a change
            if (readingProgress.first() != newProgress) {
                readingProgressManager.updateReadingGoalProgress(newProgress)
            }
        }
    }
}

fun Int.withCommas(): String = NumberFormat.getNumberInstance(Locale.ROOT).format(this)
