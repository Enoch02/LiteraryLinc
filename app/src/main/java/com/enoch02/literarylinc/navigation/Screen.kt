package com.enoch02.literarylinc.navigation

import androidx.annotation.StringRes
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.InsertDriveFile
import androidx.compose.material.icons.automirrored.rounded.ListAlt
import androidx.compose.material.icons.rounded.Analytics
import androidx.compose.material.icons.rounded.MoreHoriz
import androidx.compose.ui.graphics.vector.ImageVector
import com.enoch02.resources.LLString
import kotlinx.serialization.Serializable

sealed interface TopLevelDestination {
    val icon: ImageVector
    @get:StringRes
    val label: Int

    @Serializable
    data object BookList : TopLevelDestination {
        override val icon: ImageVector
            get() = Icons.AutoMirrored.Rounded.ListAlt
        override val label: Int
            get() = LLString.bookList
    }

    @Serializable
    data object Reader : TopLevelDestination {
        override val icon: ImageVector
            get() = Icons.AutoMirrored.Rounded.InsertDriveFile
        override val label: Int
            get() = LLString.reader
    }

    @Serializable
    data object Stats : TopLevelDestination {
        override val icon: ImageVector
            get() = Icons.Rounded.Analytics
        override val label: Int
            get() = LLString.statistics
    }

    @Serializable
    data object More : TopLevelDestination {
        override val icon: ImageVector
            get() = Icons.Rounded.MoreHoriz
        override val label: Int
            get() = LLString.more
    }

    companion object {
        val entries: List<TopLevelDestination> = listOf(BookList, Reader, Stats, More)
    }
}

sealed interface Screen {
    @Serializable
    data object LiteraryLincApp : Screen

    @Serializable
    data object AddBook : Screen

    @Serializable
    data class EditBook(val id: Int) : Screen

    @Serializable
    data class BookDetail(val id: Int) : Screen

    @Serializable
    data class SeriesDetail(val seriesName: String) : Screen
}
