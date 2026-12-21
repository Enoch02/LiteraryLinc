package com.enoch02.literarylinc.navigation

import kotlinx.serialization.Serializable

sealed interface TopLevelDestination {
    @Serializable
    data object BookList : TopLevelDestination

    @Serializable
    data object Reader : TopLevelDestination

    @Serializable
    data object Stats : TopLevelDestination

    @Serializable
    data object More : TopLevelDestination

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
}
