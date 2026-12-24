package com.enoch02.more.components

import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.ui.res.stringResource
import com.enoch02.resources.LLString

@Composable
fun MoreTopAppBar() {
    TopAppBar(
        title = {
            Text(text = stringResource(LLString.more))
        }
    )
}
