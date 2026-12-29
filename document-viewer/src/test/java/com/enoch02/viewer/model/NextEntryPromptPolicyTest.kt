package com.enoch02.viewer.model

import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class NextEntryPromptPolicyTest {
    @Test
    fun `last page is visible when present in the visible page group`() {
        assertTrue(
            NextEntryPromptPolicy.isLastPageVisible(
                pageCount = 6,
                visiblePages = listOf(4, 5),
            )
        )
        assertFalse(
            NextEntryPromptPolicy.isLastPageVisible(
                pageCount = 6,
                visiblePages = listOf(3, 4),
            )
        )
    }

    @Test
    fun `empty documents never reach the last page`() {
        assertFalse(
            NextEntryPromptPolicy.isLastPageVisible(
                pageCount = 0,
                visiblePages = listOf(0),
            )
        )
    }

    @Test
    fun `prompt shows only with a next document on the last page`() {
        assertTrue(
            NextEntryPromptPolicy.shouldShow(
                pageCount = 6,
                visiblePages = listOf(4, 5),
                hasNextDocument = true,
                ratingPromptVisible = false,
            )
        )
        assertFalse(
            NextEntryPromptPolicy.shouldShow(
                pageCount = 6,
                visiblePages = listOf(4, 5),
                hasNextDocument = false,
                ratingPromptVisible = false,
            )
        )
        assertFalse(
            NextEntryPromptPolicy.shouldShow(
                pageCount = 6,
                visiblePages = listOf(4, 5),
                hasNextDocument = true,
                ratingPromptVisible = true,
            )
        )
        assertFalse(
            NextEntryPromptPolicy.shouldShow(
                pageCount = 6,
                visiblePages = listOf(3, 4),
                hasNextDocument = true,
                ratingPromptVisible = false,
            )
        )
    }
}
