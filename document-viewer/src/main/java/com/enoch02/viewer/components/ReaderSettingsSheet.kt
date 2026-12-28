package com.enoch02.viewer.components

import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.selection.selectable
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.ListItem
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.RadioButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.dp
import com.artifex.mupdf.viewer.R
import com.enoch02.settings.ReadingDirection

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun ReaderSettingsSheet(
    readingDirection: ReadingDirection,
    onReadingDirectionChange: (ReadingDirection) -> Unit,
    onDismissRequest: () -> Unit,
) {
    ModalBottomSheet(onDismissRequest = onDismissRequest) {
        ReaderSettingsContent(
            readingDirection = readingDirection,
            onReadingDirectionChange = onReadingDirectionChange
        )
    }
}

@Composable
private fun ReaderSettingsContent(
    readingDirection: ReadingDirection,
    onReadingDirectionChange: (ReadingDirection) -> Unit,
    modifier: Modifier = Modifier
) {
    LazyColumn(
        modifier = modifier
            .fillMaxWidth()
            .padding(bottom = 24.dp)
    ) {
        item {
            Text(
                text = stringResource(R.string.reader_settings),
                style = MaterialTheme.typography.titleLarge,
                modifier = Modifier.padding(horizontal = 24.dp, vertical = 8.dp)
            )
        }

        item {
            ListItem(
                overlineContent = {
                    Text(
                        text = stringResource(R.string.reading_direction),
                        style = MaterialTheme.typography.titleMedium
                    )
                },
                content = {
                    Column {
                        ReadingDirection.entries.forEach { direction ->
                            val label = when (direction) {
                                ReadingDirection.LEFT_TO_RIGHT -> stringResource(R.string.reading_direction_ltr)
                                ReadingDirection.RIGHT_TO_LEFT -> stringResource(R.string.reading_direction_rtl)
                            }
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .selectable(
                                        selected = direction == readingDirection,
                                        onClick = { onReadingDirectionChange(direction) },
                                    )
                                    .padding(vertical = 4.dp),
                                verticalAlignment = Alignment.CenterVertically,
                            ) {
                                RadioButton(
                                    selected = direction == readingDirection,
                                    onClick = null,
                                )
                                Text(
                                    text = label,
                                    modifier = Modifier.padding(start = 12.dp)
                                )
                            }
                        }
                    }
                }
            )
        }
    }
}

@Preview(showBackground = true)
@Composable
private fun ReaderSettingsSheetPreview() {
    Surface {
        ReaderSettingsContent(
            readingDirection = ReadingDirection.LEFT_TO_RIGHT,
            onReadingDirectionChange = {}
        )
    }
}
