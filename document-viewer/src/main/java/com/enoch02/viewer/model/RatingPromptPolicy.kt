package com.enoch02.viewer.model

object RatingPromptPolicy {
    fun shouldShowPrompt(
        askForRatingEnabled: Boolean,
        personalRating: Int,
    ): Boolean = askForRatingEnabled && personalRating == 0
}
