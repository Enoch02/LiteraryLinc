package com.enoch02.booklist.components

import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.ui.res.stringResource
import com.enoch02.database.model.Sorting
import com.enoch02.resources.LLString
import com.enoch02.resources.composables.DialogListCard
import com.enoch02.resources.composables.DialogRadioListItem

@Composable
fun BookListSortOptionsAlert(
    showBookListSortOptions: Boolean,
    currentBookListSorting: Sorting,
    onDismiss: () -> Unit,
    onSortingClicked: (picked: Sorting) -> Unit
) {
    if (showBookListSortOptions) {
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
                val options = Sorting.entries

                DialogListCard {
                    itemsIndexed(options) { index, option ->
                        DialogRadioListItem(
                            label = option.stringify(),
                            selected = option == currentBookListSorting,
                            onClick = { onSortingClicked(option) },
                            showDivider = index != options.lastIndex
                        )
                    }
                }
            }
        )
    }
}