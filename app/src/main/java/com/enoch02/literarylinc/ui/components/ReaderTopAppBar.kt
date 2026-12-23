package com.enoch02.literarylinc.ui.components

import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Search
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import com.enoch02.literarylinc.R
import com.enoch02.resources.LLString

@Composable
fun ReaderTopAppBar(
    onSearch: () -> Unit,
    onShowSorting: () -> Unit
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
                onClick = { onShowSorting() },
                content = {
                    Icon(
                        painter = painterResource(id = R.drawable.round_sort_24),
                        contentDescription = stringResource(LLString.sort)
                    )
                }
            )
        }
    )
}
