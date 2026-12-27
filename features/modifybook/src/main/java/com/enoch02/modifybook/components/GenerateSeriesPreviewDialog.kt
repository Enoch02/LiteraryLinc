package com.enoch02.modifybook.components

import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.Checkbox
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateMapOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import com.enoch02.components.FormSpinner
import com.enoch02.database.model.Book.Companion.BookType
import com.enoch02.database.sync.ManualSeriesAssignment
import com.enoch02.resources.LLString
import com.enoch02.series.GeneratedSeriesItem
import com.enoch02.series.SeriesGenerationProposal
import com.enoch02.series.SeriesTypeNormalizer
import com.enoch02.series.SeriesTypeResolution

internal data class GeneratedSeriesTypeSelection(
    val resolution: SeriesTypeResolution,
    val bookType: String
)

internal fun resolveGeneratedSeriesTypeSelection(
    includedItems: List<GeneratedSeriesItem>,
    selectedType: String? = null
): GeneratedSeriesTypeSelection {
    val resolution = SeriesTypeNormalizer.resolve(
        types = includedItems.map { it.bookType },
        preferredType = includedItems.firstOrNull { it.isCurrentBook }?.bookType
    )
    val bookType = if (resolution.showTypeSelector) {
        selectedType ?: resolution.defaultType
    } else {
        resolution.defaultType
    }

    return GeneratedSeriesTypeSelection(resolution = resolution, bookType = bookType)
}

@Composable
fun GenerateSeriesPreviewDialog(
    proposal: SeriesGenerationProposal,
    isApplying: Boolean,
    onDismiss: () -> Unit,
    onConfirm: (seriesName: String, assignments: List<ManualSeriesAssignment>) -> Unit,
    modifier: Modifier = Modifier
) {
    val included = remember(proposal) {
        mutableStateMapOf<Int, Boolean>().apply {
            proposal.items.forEach { item -> put(item.bookId, true) }
        }
    }
    val entries = remember(proposal) {
        mutableStateMapOf<Int, String>().apply {
            proposal.items.forEach { item ->
                put(item.bookId, item.entry?.toString().orEmpty())
            }
        }
    }
    var sharedSeriesName by remember(proposal) {
        mutableStateOf(proposal.seriesName)
    }
    var errorMessage by remember(proposal) {
        mutableStateOf<String?>(null)
    }
    var selectedType by remember(proposal) {
        mutableStateOf<String?>(null)
    }

    val nameRequiredMessage = stringResource(LLString.generateSeriesSeriesNameRequired)
    val invalidEntryMessage = stringResource(LLString.generateSeriesInvalidEntry)
    val confirmNote = stringResource(LLString.generateSeriesConfirmNote)
    val currentBookLabel = stringResource(LLString.generateSeriesCurrentBook)
    val seriesNameLabel = stringResource(LLString.seriesName)
    val entryLabel = stringResource(LLString.entry)
    val bookTypeLabel = stringResource(LLString.bookType)

    val includedItems = proposal.items.filter { item -> included[item.bookId] == true }
    val typeSelection = resolveGeneratedSeriesTypeSelection(includedItems, selectedType)

    val confirm = {
        val trimmedName = sharedSeriesName.trim()
        val includedOnConfirm = proposal.items.filter { item -> included[item.bookId] == true }
        val hasInvalidEntry = includedOnConfirm.any { item ->
            val text = entries[item.bookId].orEmpty().trim()
            text.isNotEmpty() && (text.toIntOrNull()?.takeIf { it >= 0 } == null)
        }

        when {
            trimmedName.isBlank() -> errorMessage = nameRequiredMessage
            hasInvalidEntry -> errorMessage = invalidEntryMessage
            else -> {
                errorMessage = null
                val bookType = resolveGeneratedSeriesTypeSelection(
                    includedItems = includedOnConfirm,
                    selectedType = selectedType
                ).bookType
                val assignments = includedOnConfirm.map { item ->
                    val entryText = entries[item.bookId].orEmpty().trim()
                    ManualSeriesAssignment(
                        bookId = item.bookId,
                        seriesName = trimmedName,
                        seriesEntry = entryText.toIntOrNull(),
                        bookType = bookType
                    )
                }
                onConfirm(trimmedName, assignments)
            }
        }
    }

    AlertDialog(
        onDismissRequest = { if (!isApplying) onDismiss() },
        modifier = modifier,
        title = { Text(text = stringResource(LLString.generateSeriesPreviewTitle)) },
        text = {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .heightIn(max = 420.dp)
                    .verticalScroll(rememberScrollState())
            ) {
                Text(
                    text = confirmNote,
                    style = MaterialTheme.typography.bodySmall
                )
                Spacer(modifier = Modifier.height(12.dp))

                OutlinedTextField(
                    value = sharedSeriesName,
                    onValueChange = {
                        sharedSeriesName = it
                        errorMessage = null
                    },
                    label = { Text(text = seriesNameLabel) },
                    singleLine = true,
                    enabled = !isApplying,
                    modifier = Modifier.fillMaxWidth()
                )
                if (typeSelection.resolution.showTypeSelector) {
                    Spacer(modifier = Modifier.height(12.dp))
                    FormSpinner(
                        label = bookTypeLabel,
                        options = BookType.entries.map { it.strName },
                        selectedOption = typeSelection.bookType,
                        onSelectionChange = {
                            selectedType = it
                            errorMessage = null
                        },
                        modifier = Modifier.fillMaxWidth()
                    )
                }
                Spacer(modifier = Modifier.height(12.dp))

                proposal.items.forEach { item ->
                    val isIncluded = included[item.bookId] == true
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(vertical = 4.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Checkbox(
                            checked = isIncluded,
                            onCheckedChange = if (item.isCurrentBook) {
                                null
                            } else {
                                { checked -> included[item.bookId] = checked }
                            },
                            enabled = !item.isCurrentBook && !isApplying
                        )
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = item.title,
                                fontWeight = if (item.isCurrentBook) {
                                    FontWeight.Bold
                                } else {
                                    FontWeight.Normal
                                }
                            )
                            if (item.author.isNotBlank()) {
                                Text(
                                    text = item.author,
                                    style = MaterialTheme.typography.bodySmall
                                )
                            }
                            if (item.isCurrentBook) {
                                Text(
                                    text = currentBookLabel,
                                    style = MaterialTheme.typography.labelSmall,
                                    color = MaterialTheme.colorScheme.primary
                                )
                            }
                        }
                        Spacer(modifier = Modifier.width(8.dp))
                        OutlinedTextField(
                            value = entries[item.bookId].orEmpty(),
                            onValueChange = { input ->
                                entries[item.bookId] = input.filter(Char::isDigit)
                                errorMessage = null
                            },
                            label = { Text(text = entryLabel) },
                            singleLine = true,
                            enabled = isIncluded && !isApplying,
                            keyboardOptions = KeyboardOptions(
                                keyboardType = KeyboardType.Number,
                                imeAction = ImeAction.Next
                            ),
                            modifier = Modifier.width(96.dp)
                        )
                    }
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
            Button(
                onClick = confirm,
                enabled = !isApplying
            ) {
                Text(text = stringResource(LLString.confirm))
            }
        },
        dismissButton = {
            TextButton(
                onClick = onDismiss,
                enabled = !isApplying
            ) {
                Text(text = stringResource(LLString.cancel))
            }
        }
    )
}
