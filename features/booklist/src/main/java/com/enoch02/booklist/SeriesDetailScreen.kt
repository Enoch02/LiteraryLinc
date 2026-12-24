package com.enoch02.booklist

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.dp
import androidx.hilt.lifecycle.viewmodel.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.enoch02.booklist.components.BookListItem
import com.enoch02.database.model.Book
import com.enoch02.database.model.SeriesGroup
import com.enoch02.database.model.SeriesProgress
import com.enoch02.resources.LLString

@Composable
fun SeriesDetailScreen(
    seriesName: String,
    onBack: () -> Unit,
    onBookClick: (Int) -> Unit,
    onBookEdit: (Int) -> Unit,
    viewModel: SeriesDetailViewModel = hiltViewModel()
) {
    val groupFlow = remember(seriesName) { viewModel.getSeriesGroup(seriesName) }
    val group by groupFlow.collectAsStateWithLifecycle(initialValue = null)
    val covers by viewModel.covers.collectAsStateWithLifecycle(initialValue = emptyMap())

    Scaffold(
        topBar = {
            TopAppBar(
                title = {
                    Text(text = group?.name ?: stringResource(LLString.series))
                },
                navigationIcon = {
                    IconButton(
                        onClick = onBack,
                        content = {
                            Icon(
                                imageVector = Icons.AutoMirrored.Rounded.ArrowBack,
                                contentDescription = stringResource(LLString.navigateBack)
                            )
                        }
                    )
                }
            )
        },
        content = { paddingValues ->
            ScreenContent(
                group = group,
                covers = covers,
                onBookClick = onBookClick,
                onBookEdit = onBookEdit,
                onBookDelete = { id -> viewModel.deleteBook(id) },
                modifier = Modifier.padding(paddingValues)
            )
        }
    )
}

@Composable
private fun ScreenContent(
    group: SeriesGroup<Book>?,
    covers: Map<String, String?>,
    onBookClick: (Int) -> Unit,
    onBookEdit: (Int) -> Unit,
    onBookDelete: (Int) -> Unit,
    modifier: Modifier = Modifier
) {
    if (group == null) {
        Box(
            modifier = modifier.fillMaxSize(),
            contentAlignment = Alignment.Center
        ) {
            CircularProgressIndicator()
        }
    } else {
        LazyColumn(
            modifier = modifier.fillMaxSize(),
            content = {
                item {
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(16.dp)
                    ) {
                        LinearProgressIndicator(
                            progress = { group.progress.fraction },
                            modifier = Modifier.fillMaxWidth()
                        )
                        Spacer(modifier = Modifier.height(8.dp))
                        Text(
                            text = stringResource(
                                LLString.seriesProgressPages,
                                group.progress.pagesRead,
                                group.progress.pageCount
                            ),
                            style = MaterialTheme.typography.bodyMedium
                        )
                        Text(
                            text = stringResource(
                                LLString.seriesCompletedCount,
                                group.progress.completedItems,
                                group.progress.totalItems
                            ),
                            style = MaterialTheme.typography.bodyMedium
                        )
                    }
                }

                items(
                    items = group.items,
                    key = { book -> book.id ?: book.title }
                ) { book ->
                    BookListItem(
                        modifier = Modifier.clickable {
                            book.id?.let(onBookClick)
                        },
                        book = book,
                        coverPath = covers[book.coverImageName],
                        onDelete = { book.id?.let(onBookDelete) },
                        onEdit = { book.id?.let(onBookEdit) }
                    )
                }
            }
        )
    }
}

@Preview(showBackground = true, showSystemUi = true)
@Composable
private fun SeriesDetailContentPreview() {
    val books = listOf(
        Book(
            id = 1,
            title = "Saga Vol. 1",
            author = "Brian K. Vaughan",
            pagesRead = 160,
            pageCount = 160,
            status = Book.Companion.BookStatus.COMPLETED.strName
        ),
        Book(
            id = 2,
            title = "Saga Vol. 2",
            author = "Brian K. Vaughan",
            pagesRead = 60,
            pageCount = 160,
            status = Book.Companion.BookStatus.READING.strName
        )
    )
    val group = SeriesGroup(
        normalizedName = "saga",
        name = "Saga",
        items = books,
        progress = SeriesProgress(
            pagesRead = 220,
            pageCount = 320,
            completedItems = 1,
            totalItems = 2,
            fraction = 220f / 320f
        )
    )

    Scaffold { paddingValues ->
        ScreenContent(
            group = group,
            covers = emptyMap(),
            onBookClick = {},
            onBookEdit = {},
            onBookDelete = {},
            modifier = Modifier.padding(paddingValues)
        )
    }
}
