package com.enoch02.viewer.model

object DocumentProgress {
    fun toPagerIndex(storedPage: Int, pageCount: Int): Int {
        if (pageCount <= 0) return 0
        val zeroBased = if (storedPage > 0) storedPage - 1 else 0
        return zeroBased.coerceIn(0, pageCount - 1)
    }

    fun toStoredPage(pagerIndex: Int, pageCount: Int): Int {
        if (pageCount <= 0) return 0
        return pagerIndex.coerceIn(0, pageCount - 1) + 1
    }

    fun isComplete(pagerIndex: Int, pageCount: Int): Boolean =
        pageCount > 0 && pagerIndex == pageCount - 1

    fun nextIsRead(previousIsRead: Boolean, pagerIndex: Int, pageCount: Int): Boolean =
        pageCount > 0 && (previousIsRead || isComplete(pagerIndex, pageCount))

    fun normalizeStoredPage(storedPage: Int, pageCount: Int): Int =
        toStoredPage(toPagerIndex(storedPage, pageCount), pageCount)
}
