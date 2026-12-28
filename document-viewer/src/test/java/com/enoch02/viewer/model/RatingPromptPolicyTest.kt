package com.enoch02.viewer.model

import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class RatingPromptPolicyTest {
    @Test
    fun `shows prompt when enabled and book has no rating`() {
        assertTrue(
            RatingPromptPolicy.shouldShowPrompt(
                askForRatingEnabled = true,
                personalRating = 0,
            )
        )
    }

    @Test
    fun `does not show prompt when setting is disabled`() {
        assertFalse(
            RatingPromptPolicy.shouldShowPrompt(
                askForRatingEnabled = false,
                personalRating = 0,
            )
        )
    }

    @Test
    fun `does not show prompt when book is already rated`() {
        assertFalse(
            RatingPromptPolicy.shouldShowPrompt(
                askForRatingEnabled = true,
                personalRating = 7,
            )
        )
    }
}
