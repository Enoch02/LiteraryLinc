package com.enoch02.booklist.components

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.ArrowDropDown
import androidx.compose.material.icons.rounded.ArrowDropUp
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.Checkbox
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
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
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import com.enoch02.database.model.Book.Companion.BookType
import com.enoch02.resources.LLString
import com.enoch02.series.SeriesTypeNormalizer
import com.enoch02.series.SeriesTypeResolution

internal data class AssignSeriesTypeSelection(
    val resolution: SeriesTypeResolution,
    val bookType: String?
)

internal fun resolveAssignSeriesTypeSelection(
    selectedBookTypes: List<String>,
    seriesName: String,
    selectedType: String? = null
): AssignSeriesTypeSelection {
    val resolution = SeriesTypeNormalizer.resolve(selectedBookTypes)
    val bookType = when {
        seriesName.isBlank() -> null
        resolution.showTypeSelector -> selectedType ?: resolution.defaultType
        else -> resolution.defaultType
    }
    return AssignSeriesTypeSelection(resolution = resolution, bookType = bookType)
}

@Composable
fun AssignSeriesDialog(
    selectedBookTypes: List<String>,
    onDismiss: () -> Unit,
    onConfirm: (
        seriesName: String,
        sequential: Boolean,
        startingEntry: Int,
        bookType: String?
    ) -> Unit,
    modifier: Modifier = Modifier
) {
    var seriesName by remember { mutableStateOf("") }
    var sequential by remember { mutableStateOf(false) }
    var startingEntry by remember { mutableStateOf("1") }
    var selectedType by remember { mutableStateOf<String?>(null) }
    var errorMessage by remember { mutableStateOf<String?>(null) }

    val invalidEntryMessage = stringResource(LLString.assignSeriesInvalidEntry)
    val seriesNameIsBlank = seriesName.isBlank()
    val typeSelection = resolveAssignSeriesTypeSelection(
        selectedBookTypes = selectedBookTypes,
        seriesName = seriesName,
        selectedType = selectedType
    )

    val confirm = {
        val trimmedName = seriesName.trim()
        val parsedStart = startingEntry.trim().toIntOrNull()
        if (sequential && (parsedStart == null || parsedStart < 0)) {
            errorMessage = invalidEntryMessage
        } else {
            errorMessage = null
            onConfirm(
                trimmedName,
                sequential,
                parsedStart ?: 1,
                typeSelection.bookType
            )
        }
    }

    AlertDialog(
        onDismissRequest = onDismiss,
        modifier = modifier,
        title = { Text(text = stringResource(LLString.assignSeriesTitle)) },
        text = {
            Column(modifier = Modifier.fillMaxWidth()) {
                Text(
                    text = stringResource(LLString.assignSeriesClearHint),
                    style = MaterialTheme.typography.bodySmall
                )
                Spacer(modifier = Modifier.height(12.dp))

                OutlinedTextField(
                    value = seriesName,
                    onValueChange = {
                        seriesName = it
                        errorMessage = null
                    },
                    label = { Text(text = stringResource(LLString.seriesName)) },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth()
                )
                if (!seriesNameIsBlank && typeSelection.resolution.showTypeSelector) {
                    Spacer(modifier = Modifier.height(12.dp))
                    AssignSeriesTypeSpinner(
                        selectedType = typeSelection.bookType ?: BookType.ANY.strName,
                        onSelectionChange = {
                            selectedType = it
                            errorMessage = null
                        }
                    )
                }
                Spacer(modifier = Modifier.height(12.dp))

                Row(verticalAlignment = Alignment.CenterVertically) {
                    Checkbox(
                        checked = sequential,
                        onCheckedChange = {
                            sequential = it
                            errorMessage = null
                        }
                    )
                    Text(text = stringResource(LLString.numberEntriesSequentially))
                }

                if (sequential) {
                    Spacer(modifier = Modifier.height(8.dp))
                    OutlinedTextField(
                        value = startingEntry,
                        onValueChange = { input ->
                            startingEntry = input.filter(Char::isDigit)
                            errorMessage = null
                        },
                        label = { Text(text = stringResource(LLString.startingEntry)) },
                        singleLine = true,
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                        modifier = Modifier.fillMaxWidth()
                    )
                }

                errorMessage?.let { message ->
                    Spacer(modifier = Modifier.height(8.dp))
                    Text(
                        text = message,
                        color = MaterialTheme.colorScheme.error,
                        style = MaterialTheme.typography.bodySmall
                    )
                }
            }
        },
        confirmButton = {
            Button(onClick = confirm) {
                Text(text = stringResource(LLString.confirm))
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) {
                Text(text = stringResource(LLString.cancel))
            }
        }
    )
}

@Composable
private fun AssignSeriesTypeSpinner(
    selectedType: String,
    onSelectionChange: (String) -> Unit,
    modifier: Modifier = Modifier
) {
    var expanded by remember { mutableStateOf(false) }
    val options = BookType.entries.map { it.strName }

    Column(modifier = modifier) {
        Text(
            text = stringResource(LLString.bookType),
            fontWeight = FontWeight.Bold
        )
        Spacer(modifier = Modifier.height(8.dp))
        OutlinedTextField(
            readOnly = true,
            value = selectedType,
            onValueChange = { },
            trailingIcon = {
                IconButton(onClick = { expanded = !expanded }) {
                    Icon(
                        imageVector = if (expanded) {
                            Icons.Rounded.ArrowDropUp
                        } else {
                            Icons.Rounded.ArrowDropDown
                        },
                        contentDescription = null
                    )
                }
            },
            enabled = false,
            colors = OutlinedTextFieldDefaults.colors(
                disabledTextColor = MaterialTheme.colorScheme.onSurface,
                disabledBorderColor = MaterialTheme.colorScheme.outline,
                disabledTrailingIconColor = MaterialTheme.colorScheme.onSurfaceVariant
            ),
            modifier = Modifier
                .fillMaxWidth()
                .clickable { expanded = !expanded }
        )
        DropdownMenu(
            expanded = expanded,
            onDismissRequest = { expanded = false }
        ) {
            options.forEach { option ->
                DropdownMenuItem(
                    text = { Text(text = option) },
                    onClick = {
                        onSelectionChange(option)
                        expanded = false
                    }
                )
            }
        }
    }
}
