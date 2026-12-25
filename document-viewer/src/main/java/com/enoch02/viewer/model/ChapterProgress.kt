package com.enoch02.viewer.model

import com.enoch02.resources.mupdf.model.Item

data class ChapterProgressUpdate(
    val chaptersRead: Int,
    val totalChapters: Int,
)

object ChapterProgress {
    private val archiveExtensions = setOf("cbz", "cbr", "cb7", "cbt", "image_folder")

    fun isArchiveType(documentType: String?): Boolean {
        val normalized = documentType
            ?.trim()
            ?.removePrefix(".")
            ?.lowercase()
            ?: return false
        return normalized in archiveExtensions
    }

    fun chapterStartsForDocument(
        documentType: String?,
        topLevelItems: List<Item>,
        pageCount: Int,
    ): List<Int> {
        if (pageCount <= 0) return emptyList()
        if (isArchiveType(documentType)) return listOf(0)
        return chapterStartPages(topLevelItems, pageCount)
    }

    fun chapterStartPages(topLevelItems: List<Item>, pageCount: Int): List<Int> {
        if (pageCount <= 0) return emptyList()
        return topLevelItems
            .map { it.page }
            .filter { it in 0 until pageCount }
            .sorted()
            .distinct()
    }

    fun chaptersRead(
        chapterStartPages: List<Int>,
        pagerIndex: Int,
        pageCount: Int,
    ): Int {
        if (pageCount <= 0) return 0
        val chapters = chapterStartPages
            .filter { it in 0 until pageCount }
            .sorted()
            .distinct()
        if (chapters.isEmpty()) return 0

        val currentPage = pagerIndex.coerceIn(0, pageCount - 1)
        val startedChapters = chapters.dropLast(1).count { it <= currentPage }
        val lastChapterRead = if (currentPage == pageCount - 1) 1 else 0
        return startedChapters + lastChapterRead
    }

    fun merge(
        existingChaptersRead: Int,
        existingTotalChapters: Int,
        detectedChapters: Int,
        derivedChaptersRead: Int,
    ): ChapterProgressUpdate {
        if (detectedChapters <= 0) {
            return ChapterProgressUpdate(existingChaptersRead, existingTotalChapters)
        }

        val totalChapters = if (existingTotalChapters > 0) {
            existingTotalChapters
        } else {
            detectedChapters
        }
        val cappedDerived = derivedChaptersRead.coerceIn(0, totalChapters)
        return ChapterProgressUpdate(
            chaptersRead = maxOf(existingChaptersRead, cappedDerived),
            totalChapters = totalChapters,
        )
    }
}
