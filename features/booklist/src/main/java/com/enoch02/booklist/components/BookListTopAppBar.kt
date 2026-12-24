package com.enoch02.booklist.components

import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.Sort
import androidx.compose.material.icons.automirrored.rounded.ViewList
import androidx.compose.material.icons.rounded.GridView
import androidx.compose.material.icons.rounded.Menu
import androidx.compose.material.icons.rounded.Search
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.ui.res.stringResource
import com.enoch02.database.model.StatusFilter
import com.enoch02.resources.LLString

@Composable
fun BookListTopAppBar(
    statusFilter: StatusFilter,
    bookViewMode: BookViewMode,
    onChangeBookListMode: (mode: BookViewMode) -> Unit,
    onShowSortOption: (show: Boolean) -> Unit,
    onChangeDrawerState: () -> Unit,
    onSearch: () -> Unit,
) {
    TopAppBar(
        title = {
            Text(
                text = when (statusFilter) {
                    StatusFilter.ALL -> {
                        stringResource(id = LLString.yourLibrary)
                    }

                    StatusFilter.READING -> {
                        StatusFilter.READING.stringify()
                    }

                    StatusFilter.COMPLETED -> {
                        StatusFilter.COMPLETED.stringify()
                    }

                    StatusFilter.ON_HOLD -> {
                        StatusFilter.ON_HOLD.stringify()
                    }

                    StatusFilter.PLANNING -> {
                        StatusFilter.PLANNING.stringify()
                    }

                    StatusFilter.REREADING -> {
                        StatusFilter.REREADING.stringify()
                    }
                }
            )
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

            IconButton(
                onClick = { onShowSortOption(true) },
                content = {
                    Icon(
                        imageVector = Icons.AutoMirrored.Rounded.Sort,
                        contentDescription = stringResource(LLString.sort)
                    )
                }
            )
        },
        navigationIcon = {
            IconButton(
                onClick = {
                    onChangeDrawerState()
                },
                content = {
                    Icon(
                        imageVector = Icons.Rounded.Menu,
                        contentDescription = stringResource(LLString.statusFilterDesc)
                    )
                }
            )
        }
    )
}