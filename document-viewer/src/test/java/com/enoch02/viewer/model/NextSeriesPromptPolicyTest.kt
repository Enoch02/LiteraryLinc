package com.enoch02.viewer.model

import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class NextSeriesPromptPolicyTest {
    @Test
    fun `last page is visible when present in the visible page group`() {
        assertTrue(
            NextSeriesPromptPolicy.isLastPageVisible(
                pageCount = 6,
                visiblePages = listOf(4, 5),
            )
        )
        assertFalse(
            NextSeriesPromptPolicy.isLastPageVisible(
                pageCount = 6,
                visiblePages = listOf(3, 4),
            )
        )
    }

    @Test
    fun `empty documents never reach the last page`() {
        assertFalse(
            NextSeriesPromptPolicy.isLastPageVisible(
                pageCount = 0,
                visiblePages = listOf(0),
            )
        )
    }

    @Test
    fun `prompt shows only with a next document on the last page`() {
        assertTrue(
            NextSeriesPromptPolicy.shouldShow(
                pageCount = 6,
                visiblePages = listOf(4, 5),
                hasNextDocument = true,
                ratingPromptVisible = false,
            )
        )
        assertFalse(
            NextSeriesPromptPolicy.shouldShow(
                pageCount = 6,
                visiblePages = listOf(4, 5),
                hasNextDocument = false,
                ratingPromptVisible = false,
            )
        )
        assertFalse(
            NextSeriesPromptPolicy.shouldShow(
                pageCount = 6,
                visiblePages = listOf(4, 5),
                hasNextDocument = true,
                ratingPromptVisible = true,
            )
        )
        assertFalse(
            NextSeriesPromptPolicy.shouldShow(
                pageCount = 6,
                visiblePages = listOf(3, 4),
                hasNextDocument = true,
                ratingPromptVisible = false,
            )
        )
    }
}
