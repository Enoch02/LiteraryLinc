package com.enoch02.booklist.components

import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.clickable
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Card
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import coil.compose.AsyncImage
import com.enoch02.booklist.R
import com.enoch02.database.model.Book
import com.enoch02.database.model.SeriesGroup
import com.enoch02.database.model.SeriesGrouping
import com.enoch02.resources.LLString
import com.enoch02.resources.composables.SelectionOverlay

@OptIn(ExperimentalFoundationApi::class)
@Composable
fun GroupedBookListView(
    grouping: SeriesGrouping<Book>,
    selectedBookIds: List<Int>,
    covers: Map<String, String?>,
    onSeriesClick: (String) -> Unit,
    onBookClick: (Int) -> Unit,
    onBookLongClick: (Int) -> Unit,
    onBookDelete: (Int) -> Unit,
    onBookEdit: (Int) -> Unit,
    modifier: Modifier = Modifier
) {
    if (grouping.groups.isEmpty() && grouping.ungrouped.isEmpty()) {
        Box(
            modifier = modifier.fillMaxSize(),
            contentAlignment = Alignment.Center,
            content = {
                Text(
                    text = stringResource(LLString.emptyBooklistMsg),
                    textAlign = TextAlign.Center
                )
            }
        )
        return
    }

    LazyColumn(
        modifier = modifier.fillMaxSize(),
        content = {
            items(
                items = grouping.groups,
                key = { group -> "series-${group.normalizedName}" }
            ) { group ->
                SeriesGroupCard(
                    group = group,
                    coverPath = covers[group.items.firstOrNull()?.coverImageName],
                    onClick = { onSeriesClick(group.normalizedName) },
                    modifier = Modifier
                        .padding(horizontal = 8.dp, vertical = 4.dp)
                        .animateItem()
                )
            }

            if (grouping.ungrouped.isNotEmpty()) {
                item(key = "ungrouped-header") {
                    Text(
                        text = stringResource(LLString.ungroupedBooks),
                        style = MaterialTheme.typography.titleMedium,
                        modifier = Modifier.padding(horizontal = 12.dp, vertical = 8.dp)
                    )
                }

                items(
                    items = grouping.ungrouped,
                    key = { book -> "book-${book.id}" }
                ) { book ->
                    SelectionOverlay(
                        selected = selectedBookIds.contains(book.id),
                        content = {
                            BookListItem(
                                modifier = Modifier.combinedClickable(
                                    onClick = { book.id?.let(onBookClick) },
                                    onLongClick = { book.id?.let(onBookLongClick) }
                                ),
                                book = book,
                                coverPath = covers[book.coverImageName],
                                onDelete = { book.id?.let(onBookDelete) },
                                onEdit = { book.id?.let(onBookEdit) }
                            )
                        },
                        modifier = Modifier.padding(1.dp)
                    )
                }
            }
        }
    )
}

@Composable
private fun SeriesGroupCard(
    group: SeriesGroup<Book>,
    coverPath: String?,
    onClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    Card(
        modifier = modifier
            .fillMaxWidth()
            .clickable(onClick = onClick)
    ) {
        Row(
            modifier = Modifier.padding(8.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            AsyncImage(
                model = coverPath ?: R.drawable.placeholder_image,
                contentDescription = null,
                contentScale = ContentScale.FillBounds,
                modifier = Modifier
                    .size(width = 50.dp, height = 80.dp)
                    .clip(RoundedCornerShape(4.dp))
            )

            Spacer(modifier = Modifier.width(12.dp))

            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = group.name,
                    style = MaterialTheme.typography.titleMedium,
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis
                )
                Spacer(modifier = Modifier.height(4.dp))
                LinearProgressIndicator(
                    progress = { group.progress.fraction },
                    modifier = Modifier.fillMaxWidth()
                )
                Spacer(modifier = Modifier.height(4.dp))
                Text(
                    text = stringResource(
                        LLString.seriesProgressPages,
                        group.progress.pagesRead,
                        group.progress.pageCount
                    ),
                    style = MaterialTheme.typography.labelSmall
                )
                Text(
                    text = stringResource(
                        LLString.seriesCompletedCount,
                        group.progress.completedItems,
                        group.progress.totalItems
                    ),
                    style = MaterialTheme.typography.labelSmall
                )
            }
        }
    }
}
