package com.enoch02.database.model

import com.enoch02.database.model.Book.Companion.BookType

enum class ProgressMetric {
    PAGES,
    CHAPTERS,
    VOLUMES,
}

data class BookProgress(
    val metric: ProgressMetric,
    val read: Int,
    val total: Int,
) {
    val fraction: Float
        get() = if (total > 0) (read.toFloat() / total.toFloat()).coerceIn(0f, 1f) else 0f

    val hasProgress: Boolean
        get() = read > 0 || total > 0

    val isComplete: Boolean
        get() = total in 1..read
}

private fun bookTypeOf(type: String): BookType =
    BookType.entries.firstOrNull { it.strName == type } ?: BookType.ANY

fun pagesVisible(type: String): Boolean = when (bookTypeOf(type)) {
    BookType.MANGA, BookType.COMIC, BookType.LN -> false
    BookType.NOVEL, BookType.NON_FICTION, BookType.ANY -> true
}

fun volumesVisible(type: String): Boolean = when (bookTypeOf(type)) {
    BookType.MANGA, BookType.COMIC, BookType.LN, BookType.ANY -> true
    BookType.NOVEL, BookType.NON_FICTION -> false
}

fun chaptersVisible(type: String): Boolean = when (bookTypeOf(type)) {
    BookType.MANGA, BookType.COMIC, BookType.LN, BookType.ANY -> true
    BookType.NOVEL, BookType.NON_FICTION -> false
}

fun chaptersTrackable(type: String): Boolean =
    chaptersVisible(type) || bookTypeOf(type) == BookType.NON_FICTION

fun Book.pagesVisible(): Boolean = pagesVisible(type)

fun Book.volumesVisible(): Boolean = volumesVisible(type)

fun Book.chaptersVisible(): Boolean = chaptersVisible(type)

fun Book.chaptersTrackable(): Boolean = chaptersTrackable(type)

fun primaryProgressFor(
    type: String,
    pagesRead: Int,
    pageCount: Int,
    volumesRead: Int,
    totalVolumes: Int,
    chaptersRead: Int,
    totalChapters: Int,
): BookProgress = when (bookTypeOf(type)) {
    BookType.MANGA, BookType.COMIC, BookType.LN -> when {
        chaptersRead > 0 || totalChapters > 0 ->
            BookProgress(ProgressMetric.CHAPTERS, chaptersRead, totalChapters)

        volumesRead > 0 || totalVolumes > 0 ->
            BookProgress(ProgressMetric.VOLUMES, volumesRead, totalVolumes)

        pagesRead > 0 || pageCount > 0 ->
            BookProgress(ProgressMetric.PAGES, pagesRead, pageCount)

        else -> BookProgress(ProgressMetric.CHAPTERS, 0, 0)
    }

    BookType.NOVEL, BookType.NON_FICTION ->
        BookProgress(ProgressMetric.PAGES, pagesRead, pageCount)

    BookType.ANY -> when {
        pagesRead > 0 || pageCount > 0 ->
            BookProgress(ProgressMetric.PAGES, pagesRead, pageCount)

        chaptersRead > 0 || totalChapters > 0 ->
            BookProgress(ProgressMetric.CHAPTERS, chaptersRead, totalChapters)

        volumesRead > 0 || totalVolumes > 0 ->
            BookProgress(ProgressMetric.VOLUMES, volumesRead, totalVolumes)

        else -> BookProgress(ProgressMetric.PAGES, 0, 0)
    }
}

fun Book.primaryProgress(): BookProgress = primaryProgressFor(
    type = type,
    pagesRead = pagesRead,
    pageCount = pageCount,
    volumesRead = volumesRead,
    totalVolumes = totalVolumes,
    chaptersRead = chaptersRead,
    totalChapters = totalChapters,
)
