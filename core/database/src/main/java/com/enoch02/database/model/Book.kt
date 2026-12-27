package com.enoch02.database.model

import androidx.room.ColumnInfo
import androidx.room.Entity
import androidx.room.PrimaryKey
import com.enoch02.database.util.normalizeDateToUtcStartOfDay

@Entity(tableName = "books")
data class Book(
    @PrimaryKey(autoGenerate = true)
    val id: Int? = null,
    val title: String = "",
    val author: String = "",
    @ColumnInfo(defaultValue = "''")
    val seriesName: String = "",
    @ColumnInfo(name = "seriesVolume")
    val seriesEntry: Int? = null,
    @ColumnInfo(defaultValue = "'none'")
    val seriesSource: String = SeriesSource.NONE.strName,
    @ColumnInfo(defaultValue = "0")
    val manualFields: Int = 0,
    val pagesRead: Int = 0,
    val pageCount: Int = 0,
    val dateStarted: Long? = null,
    val dateCompleted: Long? = null,
    val timesReread: Int = 0,
    val personalRating: Int = 0,
    val isbn: String = "",
    val genre: String = "",
    val type: String = BookType.ANY.strName,
    val coverImageName: String? = null,
    val notes: String = "",
    val status: String = BookStatus.PLANNING.strName,
    val volumesRead: Int = 0,
    val totalVolumes: Int = 0,
    @ColumnInfo(defaultValue = "0")
    val chaptersRead: Int = 0,
    @ColumnInfo(defaultValue = "0")
    val totalChapters: Int = 0,
    val documentMd5: String? = null
) {
    companion object {
        enum class BookType(val strName: String) {
            ANY("Any"),
            NON_FICTION("Non-Fiction"),
            LN("Light Novel"),
            NOVEL("Novel"),
            COMIC("Comic"),
            MANGA("Manga")
        }

        enum class BookStatus(val strName: String) {
            READING("Reading"),
            COMPLETED("Completed"),
            ON_HOLD("On Hold"),
            PLANNING("Planning"),
            RE_READING("Rereading")
        }
        //val status = listOf("Reading", "Completed", "On Hold", "Planning", "Rereading")

        fun createBook(
            id: Int? = null,
            title: String,
            author: String,
            pagesRead: String,
            pageCount: String,
            dateStarted: Long?,
            dateCompleted: Long?,
            timesReread: String,
            personalRating: String,
            isbn: String,
            genre: String,
            type: String,
            coverImageName: String?,
            notes: String,
            status: String,
            volumesRead: String,
            totalVolumes: String,
            documentMd5: String? = null,
            seriesName: String = "",
            seriesEntry: String = "",
            chaptersRead: String = "0",
            totalChapters: String = "0",
            seriesSource: String = SeriesSource.NONE.strName,
            manualFields: Int = 0
        ): Book {
            val normalizedDateStarted = dateStarted?.let(::normalizeDateToUtcStartOfDay)
            val normalizedDateCompleted = dateCompleted?.let(::normalizeDateToUtcStartOfDay)

            when {
                title.isEmpty() -> {
                    throw IllegalArgumentException("Please enter a Title")
                }

                pagesRead.isEmpty() -> {
                    throw IllegalArgumentException("Please enter the Pages Read")
                }

                pageCount.isEmpty() -> {
                    throw IllegalArgumentException("Please enter the Page Count")
                }

                timesReread.isEmpty() -> {
                    throw IllegalArgumentException("Please enter the Times Reread")
                }

                personalRating.isEmpty() -> {
                    throw IllegalArgumentException("Please enter the Personal Rating")
                }

                volumesRead.isEmpty() -> {
                    throw IllegalArgumentException("Please enter the Volumes Read")
                }

                totalVolumes.isEmpty() -> {
                    throw IllegalArgumentException("Please enter the Total Volumes")
                }

                chaptersRead.isEmpty() -> {
                    throw IllegalArgumentException("Please enter the Chapters Read")
                }

                totalChapters.isEmpty() -> {
                    throw IllegalArgumentException("Please enter the Total Chapters")
                }

                (normalizedDateStarted != null && normalizedDateCompleted != null) -> {
                    if (normalizedDateCompleted < normalizedDateStarted) {
                        throw IllegalArgumentException("Completion date can not come before start date")
                    }
                }
            }

            val parsedPagesRead = pagesRead.toIntOrNull()
                ?: throw IllegalArgumentException("Pages Read must be a whole number")
            val parsedPageCount = pageCount.toIntOrNull()
                ?: throw IllegalArgumentException("Page Count must be a whole number")
            val parsedTimesReread = timesReread.toIntOrNull()
                ?: throw IllegalArgumentException("Times Reread must be a whole number")
            val parsedPersonalRating = personalRating.toIntOrNull()
                ?: throw IllegalArgumentException("Personal Rating must be a whole number")
            val parsedVolumesRead = volumesRead.toIntOrNull()
                ?: throw IllegalArgumentException("Volumes Read must be a whole number")
            val parsedTotalVolumes = totalVolumes.toIntOrNull()
                ?: throw IllegalArgumentException("Total Volumes must be a whole number")
            val parsedChaptersRead = chaptersRead.toIntOrNull()
                ?: throw IllegalArgumentException("Chapters Read must be a whole number")
            val parsedTotalChapters = totalChapters.toIntOrNull()
                ?: throw IllegalArgumentException("Total Chapters must be a whole number")
            val parsedSeriesEntry = if (seriesEntry.isBlank()) {
                null
            } else {
                seriesEntry.trim().toIntOrNull()
                    ?: throw IllegalArgumentException("Series Entry must be a whole number")
            }

            if (parsedPagesRead < 0) {
                throw IllegalArgumentException("Pages Read can not be negative")
            }
            if (parsedPageCount < 0) {
                throw IllegalArgumentException("Page Count can not be negative")
            }
            if (parsedVolumesRead < 0) {
                throw IllegalArgumentException("Volumes Read can not be negative")
            }
            if (parsedTotalVolumes < 0) {
                throw IllegalArgumentException("Total Volumes can not be negative")
            }
            if (parsedChaptersRead < 0) {
                throw IllegalArgumentException("Chapters Read can not be negative")
            }
            if (parsedTotalChapters < 0) {
                throw IllegalArgumentException("Total Chapters can not be negative")
            }
            if (parsedTimesReread < 0) {
                throw IllegalArgumentException("Times Reread can not be negative")
            }
            if (parsedPersonalRating < 0) {
                throw IllegalArgumentException("Personal Rating can not be negative")
            }
            if (parsedSeriesEntry != null && parsedSeriesEntry < 0) {
                throw IllegalArgumentException("Series Entry can not be negative")
            }
            if (parsedPagesRead > parsedPageCount) {
                throw IllegalArgumentException("Pages read can not be greater than the page count")
            }
            if (parsedTotalVolumes > 0 && parsedVolumesRead > parsedTotalVolumes) {
                throw IllegalArgumentException("Volumes read can not be greater than the total volumes")
            }
            if (parsedTotalChapters > 0 && parsedChaptersRead > parsedTotalChapters) {
                throw IllegalArgumentException("Chapters read can not be greater than the total chapters")
            }

            return Book(
                id = id,
                title = title,
                author = author,
                seriesName = seriesName.trim(),
                seriesEntry = parsedSeriesEntry,
                seriesSource = seriesSource,
                manualFields = manualFields,
                pagesRead = parsedPagesRead,
                pageCount = parsedPageCount,
                dateStarted = normalizedDateStarted,
                dateCompleted = normalizedDateCompleted,
                timesReread = parsedTimesReread,
                personalRating = parsedPersonalRating,
                isbn = isbn,
                genre = genre,
                type = type,
                coverImageName = coverImageName,
                notes = notes,
                status = status,
                volumesRead = parsedVolumesRead,
                totalVolumes = parsedTotalVolumes,
                chaptersRead = parsedChaptersRead,
                totalChapters = parsedTotalChapters,
                documentMd5 = documentMd5
            )
        }
    }
}
