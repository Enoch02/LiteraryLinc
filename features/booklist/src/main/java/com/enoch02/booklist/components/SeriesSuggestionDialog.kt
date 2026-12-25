package com.enoch02.booklist.components

import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.dp
import com.enoch02.database.model.Book
import com.enoch02.database.model.SeriesSuggestion
import com.enoch02.database.model.SuggestedSeriesItem
import com.enoch02.resources.LLString

data class SeriesGroupDraftItem(
    val book: Book,
    val seriesVolume: Int?
)

data class SeriesGroupDraft(
    val name: String,
    val items: List<SeriesGroupDraftItem>
)

@Composable
fun SeriesSuggestionDialog(
    suggestions: List<SeriesSuggestion<Book>>,
    candidates: List<Book>,
    onApply: (seriesName: String, assignments: Map<Int, Int?>) -> Unit,
    onDismiss: () -> Unit
) {
    var drafts by remember(suggestions) {
        mutableStateOf(
            suggestions.map { suggestion ->
                SeriesGroupDraft(
                    name = suggestion.name,
                    items = suggestion.items.map { item ->
                        SeriesGroupDraftItem(item.item, item.seriesVolume)
                    }
                )
            }
        )
    }
    var pickerGroupIndex by remember { mutableStateOf<Int?>(null) }

    val pickerIndex = pickerGroupIndex
    if (pickerIndex != null) {
        val assignedBookIds = drafts
            .flatMap { draft -> draft.items }
            .mapNotNull { item -> item.book.id }
            .toSet()
        val eligibleBooks = candidates.filter { book ->
            book.id != null && book.id !in assignedBookIds
        }

        AlertDialog(
            onDismissRequest = { pickerGroupIndex = null },
            title = { Text(text = stringResource(LLString.addBookToSeries)) },
            text = {
                if (eligibleBooks.isEmpty()) {
                    Text(text = stringResource(LLString.noBooksAvailable))
                } else {
                    LazyColumn(modifier = Modifier.heightIn(max = 300.dp)) {
                        items(items = eligibleBooks, key = { book -> book.id ?: book.title }) { book ->
                            TextButton(
                                onClick = {
                                    if (book.id == null) return@TextButton

                                    drafts = drafts.mapIndexed { index, draft ->
                                        if (index == pickerIndex) {
                                            draft.copy(
                                                items = draft.items + SeriesGroupDraftItem(
                                                    book = book,
                                                    seriesVolume = null
                                                )
                                            )
                                        } else {
                                            draft
                                        }
                                    }
                                    pickerGroupIndex = null
                                },
                                modifier = Modifier.fillMaxWidth()
                            ) {
                                Text(
                                    text = book.title,
                                    modifier = Modifier.fillMaxWidth(),
                                    maxLines = 2,
                                    overflow = TextOverflow.Ellipsis
                                )
                            }
                        }
                    }
                }
            },
            confirmButton = {
                TextButton(
                    onClick = { pickerGroupIndex = null },
                    content = { Text(text = stringResource(LLString.cancel)) }
                )
            }
        )
        return
    }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(text = stringResource(LLString.seriesSuggestions)) },
        text = {
            if (drafts.isEmpty()) {
                Text(text = stringResource(LLString.seriesSuggestionsEmpty))
            } else {
                LazyColumn(modifier = Modifier.heightIn(max = 400.dp)) {
                    items(items = drafts, key = { draft -> draft.name }) { draft ->
                        Column(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(vertical = 8.dp)
                        ) {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Text(
                                    text = draft.name,
                                    style = MaterialTheme.typography.titleMedium,
                                    modifier = Modifier.weight(1f)
                                )
                                TextButton(
                                    onClick = {
                                        pickerGroupIndex = drafts.indexOf(draft)
                                    },
                                    content = {
                                        Text(text = stringResource(LLString.addBookToGroup))
                                    }
                                )
                            }

                            draft.items.forEach { item ->
                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    Text(
                                        text = item.book.title,
                                        modifier = Modifier.weight(1f),
                                        maxLines = 2,
                                        overflow = TextOverflow.Ellipsis
                                    )

                                    item.seriesVolume?.let { volume ->
                                        Text(
                                            text = stringResource(
                                                LLString.seriesVolumeNumber,
                                                volume
                                            ),
                                            style = MaterialTheme.typography.labelSmall
                                        )
                                    }

                                    IconButton(
                                        onClick = {
                                            drafts = drafts.map { entry ->
                                                if (entry.name == draft.name) {
                                                    entry.copy(
                                                        items = entry.items.filterNot {
                                                            it.book.id == item.book.id
                                                        }
                                                    )
                                                } else {
                                                    entry
                                                }
                                            }
                                        },
                                        content = {
                                            Icon(
                                                imageVector = Icons.Rounded.Close,
                                                contentDescription = stringResource(
                                                    LLString.removeFromGroup
                                                )
                                            )
                                        }
                                    )
                                }
                            }
                        }
                    }
                }
            }
        },
        confirmButton = {
            TextButton(
                enabled = drafts.any { it.items.isNotEmpty() },
                onClick = {
                    drafts.forEach { draft ->
                        val assignments = draft.items
                            .mapNotNull { item -> item.book.id?.let { id -> id to item.seriesVolume } }
                            .toMap()
                        onApply(draft.name, assignments)
                    }
                    onDismiss()
                },
                content = { Text(text = stringResource(LLString.apply)) }
            )
        },
        dismissButton = {
            TextButton(
                onClick = onDismiss,
                content = { Text(text = stringResource(LLString.cancel)) }
            )
        }
    )
}

@Preview(showBackground = true)
@Composable
private fun SeriesSuggestionDialogPreview() {
    val suggestions = listOf(
        SeriesSuggestion(
            normalizedName = "saga",
            name = "Saga",
            items = listOf(
                SuggestedSeriesItem(
                    item = Book(
                        id = 1,
                        title = "Saga Vol. 1",
                        author = "Brian K. Vaughan",
                        pagesRead = 160,
                        pageCount = 160,
                        status = Book.Companion.BookStatus.COMPLETED.strName
                    ),
                    seriesName = "Saga",
                    seriesVolume = 1
                ),
                SuggestedSeriesItem(
                    item = Book(
                        id = 2,
                        title = "Saga Vol. 2",
                        author = "Brian K. Vaughan",
                        pagesRead = 60,
                        pageCount = 160,
                        status = Book.Companion.BookStatus.READING.strName
                    ),
                    seriesName = "Saga",
                    seriesVolume = 2
                )
            )
        )
    )
    val candidates = listOf(
        Book(
            id = 3,
            title = "Saga Vol. 3",
            author = "Brian K. Vaughan",
            pagesRead = 0,
            pageCount = 160
        )
    )

    SeriesSuggestionDialog(
        suggestions = suggestions,
        candidates = candidates,
        onApply = { _, _ -> },
        onDismiss = {}
    )
}
