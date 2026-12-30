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
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.dp
import com.enoch02.settings.PageScaleMode
import com.enoch02.settings.ReaderPreferences
import com.enoch02.settings.ReadingDirection
import com.enoch02.settings.ReadingMode
import com.enoch02.viewer.R
import com.enoch02.viewer.model.DocumentFormatCapabilities
import com.enoch02.viewer.model.SPREAD_MIN_WIDTH_DP
import com.enoch02.viewer.model.resolveDocumentFormatCapabilities

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun ReaderSettingsSheet(
    preferences: ReaderPreferences,
    capabilities: DocumentFormatCapabilities,
    viewportWidthDp: Int,
    onReadingDirectionChange: (ReadingDirection) -> Unit,
    onReadingModeChange: (ReadingMode) -> Unit,
    onPageScaleModeChange: (PageScaleMode) -> Unit,
    onKeepCoverSingleChange: (Boolean) -> Unit,
    onApplyToSeries: (() -> Unit)? = null,
    onDismissRequest: () -> Unit,
) {
    ModalBottomSheet(onDismissRequest = onDismissRequest) {
        ReaderSettingsContent(
            preferences = preferences,
            capabilities = capabilities,
            viewportWidthDp = viewportWidthDp,
            onReadingDirectionChange = onReadingDirectionChange,
            onReadingModeChange = onReadingModeChange,
            onPageScaleModeChange = onPageScaleModeChange,
            onKeepCoverSingleChange = onKeepCoverSingleChange,
            onApplyToSeries = onApplyToSeries,
        )
    }
}

@Composable
private fun ReaderSettingsContent(
    preferences: ReaderPreferences,
    capabilities: DocumentFormatCapabilities,
    viewportWidthDp: Int,
    onReadingDirectionChange: (ReadingDirection) -> Unit,
    onReadingModeChange: (ReadingMode) -> Unit,
    onPageScaleModeChange: (PageScaleMode) -> Unit,
    onKeepCoverSingleChange: (Boolean) -> Unit,
    onApplyToSeries: (() -> Unit)?,
    modifier: Modifier = Modifier,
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
                                        selected = direction == preferences.readingDirection,
                                        onClick = { onReadingDirectionChange(direction) },
                                    )
                                    .padding(vertical = 4.dp),
                                verticalAlignment = Alignment.CenterVertically,
                            ) {
                                RadioButton(
                                    selected = direction == preferences.readingDirection,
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

        item {
            ListItem(
                overlineContent = {
                    Text(
                        text = stringResource(R.string.reading_mode),
                        style = MaterialTheme.typography.titleMedium
                    )
                },
                content = {
                    Column {
                        ReadingMode.entries.forEach { mode ->
                            val supported = capabilities.supports(mode)
                            val label = when (mode) {
                                ReadingMode.SINGLE_PAGE -> stringResource(R.string.reading_mode_single)
                                ReadingMode.DOUBLE_PAGE -> stringResource(R.string.reading_mode_double)
                                ReadingMode.VERTICAL_SCROLL -> stringResource(R.string.reading_mode_vertical)
                            }
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .selectable(
                                        selected = mode == preferences.readingMode,
                                        enabled = supported,
                                        onClick = { onReadingModeChange(mode) },
                                    )
                                    .padding(vertical = 4.dp),
                                verticalAlignment = Alignment.CenterVertically,
                            ) {
                                RadioButton(
                                    selected = mode == preferences.readingMode,
                                    onClick = null,
                                    enabled = supported,
                                )
                                Column(
                                    modifier = Modifier.padding(start = 12.dp)
                                ) {
                                    Text(
                                        text = label,
                                        color = if (supported) {
                                            MaterialTheme.colorScheme.onSurface
                                        } else {
                                            MaterialTheme.colorScheme.onSurfaceVariant
                                        }
                                    )
                                    if (!supported) {
                                        Text(
                                            text = stringResource(R.string.reading_mode_unavailable),
                                            style = MaterialTheme.typography.bodySmall,
                                            color = MaterialTheme.colorScheme.onSurfaceVariant
                                        )
                                    } else if (
                                        mode == ReadingMode.DOUBLE_PAGE &&
                                        viewportWidthDp < SPREAD_MIN_WIDTH_DP
                                    ) {
                                        Text(
                                            text = stringResource(R.string.reading_mode_double_narrow),
                                            style = MaterialTheme.typography.bodySmall,
                                            color = MaterialTheme.colorScheme.onSurfaceVariant
                                        )
                                    }
                                }
                            }
                        }
                    }
                }
            )
        }

        item {
            ListItem(
                overlineContent = {
                    Text(
                        text = stringResource(R.string.page_scale),
                        style = MaterialTheme.typography.titleMedium
                    )
                },
                content = {
                    Column {
                        PageScaleMode.entries.forEach { scaleMode ->
                            val label = when (scaleMode) {
                                PageScaleMode.FIT_SCREEN -> stringResource(R.string.page_scale_fit_screen)
                                PageScaleMode.FIT_WIDTH -> stringResource(R.string.page_scale_fit_width)
                                PageScaleMode.FIT_HEIGHT -> stringResource(R.string.page_scale_fit_height)
                            }
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .selectable(
                                        selected = scaleMode == preferences.pageScaleMode,
                                        onClick = { onPageScaleModeChange(scaleMode) },
                                    )
                                    .padding(vertical = 4.dp),
                                verticalAlignment = Alignment.CenterVertically,
                            ) {
                                RadioButton(
                                    selected = scaleMode == preferences.pageScaleMode,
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

        if (capabilities.supportsSpread) {
            item {
                ListItem(
                    content = {
                        Text(
                            text = stringResource(R.string.keep_cover_single),
                            style = MaterialTheme.typography.titleMedium
                        )
                    },
                    supportingContent = {
                        Text(stringResource(R.string.keep_cover_single_description))
                    },
                    trailingContent = {
                        Switch(
                            checked = preferences.keepCoverSingle,
                            onCheckedChange = onKeepCoverSingleChange,
                        )
                    }
                )
            }
        }

        if (onApplyToSeries != null) {
            item {
                ListItem(
                    content = {
                        Text(
                            text = stringResource(R.string.apply_to_series),
                            style = MaterialTheme.typography.titleMedium
                        )
                    },
                    supportingContent = {
                        Text(stringResource(R.string.apply_to_series_description))
                    },
                    trailingContent = {
                        TextButton(onClick = onApplyToSeries) {
                            Text(stringResource(R.string.apply_to_series))
                        }
                    }
                )
            }
        }
    }
}

@Preview(showBackground = true)
@Composable
private fun ReaderSettingsSheetPreview() {
    Surface {
        ReaderSettingsContent(
            preferences = ReaderPreferences(),
            capabilities = resolveDocumentFormatCapabilities("PDF", null),
            viewportWidthDp = 800,
            onReadingDirectionChange = {},
            onReadingModeChange = {},
            onPageScaleModeChange = {},
            onKeepCoverSingleChange = {},
            onApplyToSeries = null,
        )
    }
}
