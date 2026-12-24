package com.enoch02.stats.components

import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Edit
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.ui.res.stringResource
import com.enoch02.resources.LLString

@Composable
fun StatsTopAppBar(onEditGoal: () -> Unit) {
    TopAppBar(
        title = { Text(text = stringResource(id = LLString.statistics)) },
        actions = {
            IconButton(
                onClick = onEditGoal,
                content = {
                    Icon(
                        imageVector = Icons.Rounded.Edit,
                        contentDescription = stringResource(LLString.editReadingGoalDesc)
                    )
                }
            )
        }
    )
}
