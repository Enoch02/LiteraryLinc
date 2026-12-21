package com.enoch02.components

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.material3.DatePicker
import androidx.compose.material3.DatePickerDialog
import androidx.compose.material3.DatePickerState
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.enoch02.addbook.R
import com.enoch02.database.util.formatEpochAsString
import com.enoch02.resources.LLString

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun FormDatePicker(
    modifier: Modifier,
    label: String,
    datePickerState: DatePickerState
) {
    var showDialog by remember { mutableStateOf(false) }
    val formattedDate = formatEpochAsString(datePickerState.selectedDateMillis)

    Column(modifier = modifier) {
        Text(text = label, fontWeight = FontWeight.Bold)
        Spacer(modifier = Modifier.height(8.dp))

        OutlinedTextField(
            readOnly = true,
            value = formattedDate,
            onValueChange = { },
            trailingIcon = {
                IconButton(
                    onClick = { showDialog = true },
                    content = {
                        Icon(
                            painter = painterResource(R.drawable.round_arrow_drop_down_24),
                            contentDescription = null
                        )
                    }
                )
            },
            enabled = false,
            colors = OutlinedTextFieldDefaults.colors(
                disabledTextColor = MaterialTheme.colorScheme.onSurface,
                disabledBorderColor = MaterialTheme.colorScheme.outline,
                disabledLeadingIconColor = MaterialTheme.colorScheme.onSurfaceVariant,
                disabledTrailingIconColor = MaterialTheme.colorScheme.onSurfaceVariant,
                disabledLabelColor = MaterialTheme.colorScheme.onSurfaceVariant,
                disabledPlaceholderColor = MaterialTheme.colorScheme.onSurfaceVariant
            ),
            modifier = Modifier
                .fillMaxWidth()
                .clickable { showDialog = true },
        )

        if (showDialog) {
            val confirmEnabled by remember { derivedStateOf { datePickerState.selectedDateMillis != null } }

            DatePickerDialog(
                onDismissRequest = { showDialog = false },
                confirmButton = {
                    TextButton(
                        onClick = {
                            showDialog = false
                        },
                        enabled = confirmEnabled,
                        content = { Text(text = stringResource(LLString.ok)) }
                    )
                },
                dismissButton = {
                    Row {
                        TextButton(
                            onClick = {
                                datePickerState.selectedDateMillis = null
                                showDialog = false
                            },
                            content = {
                                Text(text = stringResource(LLString.clear))
                            }
                        )

                        TextButton(
                            onClick = { showDialog = false },
                            content = {
                                Text(text = stringResource(LLString.cancel))
                            }
                        )
                    }
                },
                content = {
                    DatePicker(state = datePickerState)
                }
            )
        }
    }
}