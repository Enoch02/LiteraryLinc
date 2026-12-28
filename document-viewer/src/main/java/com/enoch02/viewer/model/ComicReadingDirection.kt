package com.enoch02.viewer.model

import com.enoch02.settings.ReadingDirection
import java.util.Locale

fun readingDirectionFromComicInfoManga(manga: String?): ReadingDirection? =
    when (normalizeMangaValue(manga)) {
        "yesandrighttoleft", "yes", "righttoleft" -> ReadingDirection.RIGHT_TO_LEFT
        "no", "lefttoright" -> ReadingDirection.LEFT_TO_RIGHT
        else -> null
    }

private fun normalizeMangaValue(value: String?): String =
    value
        ?.trim()
        ?.lowercase(Locale.ROOT)
        ?.filterNot { it.isWhitespace() || it == '_' || it == '-' }
        .orEmpty()
