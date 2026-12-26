package com.enoch02.booklist.components

import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.Checkbox
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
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
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import com.enoch02.resources.LLString

@Composable
fun AssignSeriesDialog(
    onDismiss: () -> Unit,
    onConfirm: (seriesName: String, sequential: Boolean, startingVolume: Int) -> Unit,
    modifier: Modifier = Modifier
) {
    var seriesName by remember { mutableStateOf("") }
    var sequential by remember { mutableStateOf(false) }
    var startingVolume by remember { mutableStateOf("1") }
    var errorMessage by remember { mutableStateOf<String?>(null) }

    val invalidVolumeMessage = stringResource(LLString.assignSeriesInvalidVolume)

    val confirm = {
        val parsedStart = startingVolume.trim().toIntOrNull()
        if (sequential && (parsedStart == null || parsedStart < 0)) {
            errorMessage = invalidVolumeMessage
        } else {
            errorMessage = null
            onConfirm(seriesName, sequential, parsedStart ?: 1)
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
                Spacer(modifier = Modifier.height(12.dp))

                Row(verticalAlignment = Alignment.CenterVertically) {
                    Checkbox(
                        checked = sequential,
                        onCheckedChange = {
                            sequential = it
                            errorMessage = null
                        }
                    )
                    Text(text = stringResource(LLString.numberVolumesSequentially))
                }

                if (sequential) {
                    Spacer(modifier = Modifier.height(8.dp))
                    OutlinedTextField(
                        value = startingVolume,
                        onValueChange = { input ->
                            startingVolume = input.filter(Char::isDigit)
                            errorMessage = null
                        },
                        label = { Text(text = stringResource(LLString.startingVolume)) },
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
