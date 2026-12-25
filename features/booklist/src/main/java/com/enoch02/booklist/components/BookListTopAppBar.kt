package com.enoch02.booklist.components

import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.Sort
import androidx.compose.material.icons.automirrored.rounded.ViewList
import androidx.compose.material.icons.rounded.AutoAwesome
import androidx.compose.material.icons.rounded.Folder
import androidx.compose.material.icons.rounded.GridView
import androidx.compose.material.icons.rounded.Search
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LocalContentColor
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.ui.res.stringResource
import com.enoch02.resources.LLString

@Composable
fun BookListTopAppBar(
    bookViewMode: BookViewMode,
    groupBySeries: Boolean,
    onChangeBookListMode: (mode: BookViewMode) -> Unit,
    onToggleGroupBySeries: () -> Unit,
    onShowSeriesSuggestions: () -> Unit,
    onShowSortOption: (show: Boolean) -> Unit,
    onSearch: () -> Unit,
) {
    TopAppBar(
        title = {
            Text(text = stringResource(LLString.yourLibrary))
        },
        actions = {
            IconButton(
                onClick = { onSearch() },
                content = {
                    Icon(
                        imageVector = Icons.Rounded.Search,
                        contentDescription = stringResource(LLString.search)
                    )
                }
            )

            IconButton(
                onClick = onToggleGroupBySeries,
                content = {
                    Icon(
                        imageVector = Icons.Rounded.Folder,
                        contentDescription = stringResource(LLString.toggleGroupBySeriesDesc),
                        tint = if (groupBySeries) {
                            MaterialTheme.colorScheme.primary
                        } else {
                            LocalContentColor.current
                        }
                    )
                }
            )

            if (groupBySeries) {
                IconButton(
                    onClick = onShowSeriesSuggestions,
                    content = {
                        Icon(
                            imageVector = Icons.Rounded.AutoAwesome,
                            contentDescription = stringResource(LLString.previewSeriesSuggestions)
                        )
                    }
                )
            } else {
                IconButton(
                    onClick = {
                        when (bookViewMode) {
                            BookViewMode.LIST_VIEW -> {
                                onChangeBookListMode(BookViewMode.GRID_VIEW)
                            }

                            BookViewMode.GRID_VIEW -> {
                                onChangeBookListMode(BookViewMode.LIST_VIEW)
                            }
                        }
                    },
                    content = {
                        Icon(
                            imageVector = when (bookViewMode) {
                                BookViewMode.LIST_VIEW -> {
                                    Icons.Rounded.GridView
                                }

                                BookViewMode.GRID_VIEW -> {
                                    Icons.AutoMirrored.Rounded.ViewList
                                }
                            },
                            contentDescription = stringResource(LLString.toggleBooklistArrangementDesc)
                        )
                    }
                )
            }

            IconButton(
                onClick = { onShowSortOption(true) },
                content = {
                    Icon(
                        imageVector = Icons.AutoMirrored.Rounded.Sort,
                        contentDescription = stringResource(LLString.sort)
                    )
                }
            )
        }
    )
}
