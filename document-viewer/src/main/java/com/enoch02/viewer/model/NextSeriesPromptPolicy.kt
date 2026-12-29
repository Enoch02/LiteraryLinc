package com.enoch02.viewer.model

object NextSeriesPromptPolicy {
    fun isLastPageVisible(
        pageCount: Int,
        visiblePages: Collection<Int>,
    ): Boolean = pageCount > 0 && (pageCount - 1) in visiblePages

    fun shouldShow(
        pageCount: Int,
        visiblePages: Collection<Int>,
        hasNextDocument: Boolean,
        ratingPromptVisible: Boolean,
    ): Boolean = hasNextDocument &&
        !ratingPromptVisible &&
        isLastPageVisible(pageCount, visiblePages)
}
