package com.enoch02.literarylinc.navigation

import androidx.compose.animation.core.tween
import androidx.compose.animation.slideInHorizontally
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.navigation.NavHostController
import androidx.navigation.compose.NavHost
import androidx.navigation.compose.composable
import androidx.navigation.compose.rememberNavController
import androidx.navigation.navigation
import androidx.navigation.toRoute
import com.enoch02.bookdetail.BookDetailScreen
import com.enoch02.literarylinc.ui.LiteraryLincApp
import com.enoch02.modifybook.AddBookScreen
import com.enoch02.modifybook.EditBookScreen
import com.enoch02.more.MoreScreen
import com.enoch02.more.about.AboutScreen
import com.enoch02.literarylinc.ui.licenses.LicensesScreen
import com.enoch02.more.backup_restore.BackupRestoreScreen
import com.enoch02.more.file_scan.FileScanScreen
import com.enoch02.more.navigation.MoreScreenDestination
import com.enoch02.more.settings.SettingsScreen

@Composable
fun LiteraryLincNavHost(navController: NavHostController = rememberNavController()) {
    NavHost(
        navController = navController,
        startDestination = Screen.LiteraryLincApp,
        enterTransition = {
            slideInHorizontally(
                initialOffsetX = { it },
                animationSpec = tween(400)
            )
        },
        builder = {
            composable<Screen.LiteraryLincApp> {
                LiteraryLincApp(navController = navController)
            }

            composable<Screen.AddBook> {
                AddBookScreen(
                    navController = navController,
                    modifier = Modifier
                )
            }

            composable<Screen.EditBook> { entry ->
                val route = entry.toRoute<Screen.EditBook>()
                EditBookScreen(navController = navController, id = route.id)
            }

            composable<Screen.BookDetail> { entry ->
                val route = entry.toRoute<Screen.BookDetail>()
                BookDetailScreen(
                    navController = navController,
                    id = route.id,
                    onEditClick = {
                        navController.navigate(Screen.EditBook(id = route.id))
                    }
                )
            }

            // nested destinations from MoreScreen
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
                    LicensesScreen(navController = navController)
                }
            }
        }
    )
}
