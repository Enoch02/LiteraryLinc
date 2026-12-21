package com.enoch02.more.navigation

import kotlinx.serialization.Serializable

sealed interface MoreScreenDestination {
    @Serializable
    data object Graph : MoreScreenDestination

    @Serializable
    data object More : MoreScreenDestination

    @Serializable
    data object Settings : MoreScreenDestination

    @Serializable
    data object BackupRestore : MoreScreenDestination

    @Serializable
    data object About : MoreScreenDestination

    @Serializable
    data object FileScan : MoreScreenDestination

    @Serializable
    data object Licenses : MoreScreenDestination
}