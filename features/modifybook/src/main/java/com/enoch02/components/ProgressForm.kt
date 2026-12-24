package com.enoch02.components

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import com.enoch02.database.model.Book.Companion.BookType
import com.enoch02.database.model.chaptersVisible
import com.enoch02.database.model.pagesVisible
import com.enoch02.database.model.volumesVisible
import com.enoch02.resources.LLString

@Composable
fun ProgressForm(
    pagesRead: String,
    onPagesReadChange: (String) -> Unit,
    pageCount: String,
    onPageCountChange: (String) -> Unit,
    bookType: String = BookType.ANY.strName,
    volumesRead: String = "0",
    onVolumesReadChange: (String) -> Unit = {},
    totalVolumes: String = "0",
    onTotalVolumesChange: (String) -> Unit = {},
    chaptersRead: String = "0",
    onChaptersReadChange: (String) -> Unit = {},
    totalChapters: String = "0",
    onTotalChaptersChange: (String) -> Unit = {},
) {
    Column {
        if (pagesVisible(bookType)) {
            ProgressRow(
                firstLabel = stringResource(LLString.pagesRead),
                firstValue = pagesRead,
                onFirstValueChange = onPagesReadChange,
                secondLabel = stringResource(LLString.pageCount),
                secondValue = pageCount,
                onSecondValueChange = onPageCountChange,
            )
        }

        if (chaptersVisible(bookType)) {
            ProgressRow(
                firstLabel = stringResource(LLString.chaptersRead),
                firstValue = chaptersRead,
                onFirstValueChange = onChaptersReadChange,
                secondLabel = stringResource(LLString.totalChapters),
                secondValue = totalChapters,
                onSecondValueChange = onTotalChaptersChange,
            )
        }

        if (volumesVisible(bookType)) {
            ProgressRow(
                firstLabel = stringResource(LLString.volumesRead),
                firstValue = volumesRead,
                onFirstValueChange = onVolumesReadChange,
                secondLabel = stringResource(LLString.totalVolumes),
                secondValue = totalVolumes,
                onSecondValueChange = onTotalVolumesChange,
            )
        }
    }
}

internal fun progressValueOrZero(value: String, visible: Boolean): String =
    if (visible) value else value.ifBlank { "0" }

@Composable
private fun ProgressRow(
    firstLabel: String,
    firstValue: String,
    onFirstValueChange: (String) -> Unit,
    secondLabel: String,
    secondValue: String,
    onSecondValueChange: (String) -> Unit,
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .padding(vertical = 8.dp),
        horizontalArrangement = Arrangement.SpaceBetween,
        content = {
            FormIntField(
                label = firstLabel,
                value = firstValue,
                onValueChange = onFirstValueChange,
                modifier = Modifier.weight(0.45f)
            )
            Spacer(
                modifier = Modifier
                    .width(4.dp)
                    .weight(0.1f)
            )
            FormIntField(
                label = secondLabel,
                value = secondValue,
                onValueChange = onSecondValueChange,
                modifier = Modifier.weight(0.45f)
            )
        }
    )
}
