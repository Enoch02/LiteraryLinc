package com.enoch02.literarylinc.navigation

import androidx.compose.animation.core.tween
import androidx.compose.animation.slideInHorizontally
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.navigation.NavHostController
import androidx.navigation.compose.NavHost
import androidx.navigation.compose.composable
import androidx.navigation.compose.rememberNavController
import androidx.navigation.toRoute
import com.enoch02.bookdetail.BookDetailScreen
import com.enoch02.booklist.SeriesDetailScreen
import com.enoch02.literarylinc.R
import com.enoch02.literarylinc.ui.LiteraryLincApp
import com.enoch02.modifybook.AddBookScreen
import com.enoch02.modifybook.EditBookScreen
import com.enoch02.more.navigation.moreGraph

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

            composable<Screen.SeriesDetail> { entry ->
                val route = entry.toRoute<Screen.SeriesDetail>()
                SeriesDetailScreen(
                    seriesName = route.seriesName,
                    onBack = { navController.popBackStack() },
                    onBookClick = { id ->
                        navController.navigate(Screen.BookDetail(id = id))
                    },
                    onBookEdit = { id ->
                        navController.navigate(Screen.EditBook(id = id))
                    }
                )
            }

            // nested destinations from MoreScreen
            moreGraph(
                navController = navController,
                licensesRes = R.raw.aboutlibraries
            )
        }
    )
}
