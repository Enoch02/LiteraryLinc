package com.enoch02.resources.composables

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyListScope
import androidx.compose.material3.Card
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.ListItem
import androidx.compose.material3.RadioButton
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp

@Composable
fun DialogListCard(
    modifier: Modifier = Modifier,
    maxHeight: Dp = 240.dp,
    content: LazyListScope.() -> Unit
) {
    Card(modifier = modifier) {
        LazyColumn(
            modifier = Modifier
                .fillMaxWidth()
                .heightIn(max = maxHeight),
            content = content
        )
    }
}

@Composable
fun DialogListItem(
    headline: String,
    modifier: Modifier = Modifier,
    supportingText: String? = null,
    leadingContent: (@Composable () -> Unit)? = null,
    trailingContent: (@Composable () -> Unit)? = null,
    onClick: (() -> Unit)? = null,
    showDivider: Boolean = false,
    headlineMaxLines: Int = Int.MAX_VALUE,
) {
    Column(modifier = modifier.fillMaxWidth()) {
        ListItem(
            modifier = Modifier
                .fillMaxWidth()
                .then(
                    if (onClick != null) {
                        Modifier.clickable(onClick = onClick)
                    } else {
                        Modifier
                    }
                ),
            leadingContent = leadingContent,
            supportingContent = supportingText?.let { text ->
                { Text(text = text) }
            },
            trailingContent = trailingContent,
            content = {
                Text(
                    text = headline,
                    maxLines = headlineMaxLines
                )
            }
        )

        if (showDivider) {
            HorizontalDivider()
        }
    }
}

@Composable
fun DialogRadioListItem(
    label: String,
    selected: Boolean,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    showDivider: Boolean = false,
) {
    DialogListItem(
        headline = label,
        modifier = modifier,
        leadingContent = {
            RadioButton(
                selected = selected,
                onClick = onClick
            )
        },
        onClick = onClick,
        showDivider = showDivider,
    )
}

@Preview(showBackground = true)
@Composable
private fun DialogListCardPreview() {
    DialogListCard {
        item {
            DialogRadioListItem(
                label = "Name",
                selected = true,
                onClick = {},
                showDivider = true,
            )
        }
        item {
            DialogRadioListItem(
                label = "Date added",
                selected = false,
                onClick = {},
            )
        }
    }
}
