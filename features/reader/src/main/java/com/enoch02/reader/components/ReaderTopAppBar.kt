package com.enoch02.reader.components

import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.Sort
import androidx.compose.material.icons.rounded.Folder
import androidx.compose.material.icons.rounded.Search
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LocalContentColor
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.ui.res.stringResource
import com.enoch02.resources.LLString

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun ReaderTopAppBar(
    groupBySeries: Boolean,
    onToggleGroupBySeries: () -> Unit,
    onSearch: () -> Unit,
    onShowSorting: () -> Unit
) {
    TopAppBar(
        title = {
            Text(text = stringResource(LLString.yourLibrary))
        },
        actions = {
            IconButton(
                onClick = onSearch,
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

            IconButton(
                onClick = onShowSorting,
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
