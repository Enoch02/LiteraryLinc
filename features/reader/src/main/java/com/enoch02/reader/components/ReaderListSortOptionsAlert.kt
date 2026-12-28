package com.enoch02.reader.components

import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.ui.res.stringResource
import com.enoch02.database.model.ReaderSorting
import com.enoch02.resources.LLString
import com.enoch02.resources.composables.DialogListCard
import com.enoch02.resources.composables.DialogRadioListItem

@Composable
fun ReaderListSortOptionsAlert(
    showReaderListSortOptions: Boolean,
    currentReaderListSorting: ReaderSorting,
    onDismiss: () -> Unit,
    onSortingClicked: (picked: ReaderSorting) -> Unit
) {
    if (showReaderListSortOptions) {
        AlertDialog(
            title = { Text(text = stringResource(LLString.sortingOptions)) },
            onDismissRequest = onDismiss,
            confirmButton = {},
            dismissButton = {
                TextButton(
                    onClick = onDismiss,
                    content = {
                        Text(text = stringResource(LLString.cancel))
                    }
                )
            },
            text = {
                val options = ReaderSorting.entries

                DialogListCard {
                    itemsIndexed(options) { index, option ->
                        DialogRadioListItem(
                            label = option.value,
                            selected = option == currentReaderListSorting,
                            onClick = { onSortingClicked(option) },
                            showDivider = index != options.lastIndex
                        )
                    }
                }
            }
        )
    }
}
