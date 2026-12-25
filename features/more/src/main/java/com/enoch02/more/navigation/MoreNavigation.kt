package com.enoch02.more.navigation

import androidx.annotation.RawRes
import androidx.compose.ui.Modifier
import androidx.navigation.NavController
import androidx.navigation.NavGraphBuilder
import androidx.navigation.compose.composable
import androidx.navigation.navigation
import com.enoch02.more.MoreScreen
import com.enoch02.more.about.AboutScreen
import com.enoch02.more.backup_restore.BackupRestoreScreen
import com.enoch02.more.file_scan.FileScanScreen
import com.enoch02.more.licenses.LicensesScreen
import com.enoch02.more.settings.SettingsScreen

fun NavGraphBuilder.moreGraph(navController: NavController, @RawRes licensesRes: Int) {
    navigation<MoreScreenDestination.Graph>(startDestination = MoreScreenDestination.More) {
        composable<MoreScreenDestination.More> {
            MoreScreen(navController = navController, modifier = Modifier)
        }

        composable<MoreScreenDestination.Settings> {
            SettingsScreen(navController = navController)
        }

        composable<MoreScreenDestination.BackupRestore> {
            BackupRestoreScreen(navController = navController)
        }

        composable<MoreScreenDestination.About> {
            AboutScreen(navController = navController)
        }

        composable<MoreScreenDestination.FileScan> {
            FileScanScreen(navController = navController)
        }

        composable<MoreScreenDestination.Licenses> {
            LicensesScreen(navController = navController, librariesRes = licensesRes)
        }
    }
}
