package com.enoch02.viewer.components

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.dp
import com.enoch02.resources.composables.DialogListCard
import com.enoch02.resources.composables.DialogListItem
import com.enoch02.viewer.model.DocumentInfo
import com.enoch02.viewer.model.DocumentInfoField
import com.enoch02.viewer.model.DocumentInfoValueKind
import java.text.SimpleDateFormat
import java.util.Locale
import java.util.TimeZone

@Composable
fun DocumentInfoDialog(
    info: DocumentInfo,
    visible: Boolean,
    isLoading: Boolean = false,
    onDismiss: () -> Unit,
) {
    if (visible) {
        val visibleItems = info.visibleFields()

        AlertDialog(
            title = { Text("Document Information") },
            text = {
                when {
                    isLoading -> Box(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(16.dp),
                        contentAlignment = Alignment.Center,
                    ) {
                        CircularProgressIndicator()
                    }

                    visibleItems.isEmpty() -> Text("No document information available")

                    else -> DialogListCard {
                        itemsIndexed(visibleItems) { itemIndex, field ->
                            DialogListItem(
                                headline = field.label,
                                supportingText = if (field.kind == DocumentInfoValueKind.PDF_DATE) {
                                    parsePdfDate(field.value)
                                } else {
                                    field.value
                                },
                                showDivider = itemIndex != visibleItems.lastIndex
                            )
                        }
                    }
                }
            },
            confirmButton = { /* Optional confirm button */ },
            dismissButton = {
                TextButton(onClick = onDismiss) {
                    Text("OK")
                }
            },
            onDismissRequest = onDismiss
        )
    }
}

private fun parsePdfDate(pdfDate: String): String {
    try {
        val cleanDate = pdfDate.replace("D:", "")
            .replace("'", "")
            .substring(0, 14)

        val parseFormat = SimpleDateFormat("yyyyMMddHHmmss", Locale.ENGLISH)
        parseFormat.timeZone = TimeZone.getTimeZone("UTC")

        val date = parseFormat.parse(cleanDate)

        val outputFormat = SimpleDateFormat("MMMM d, yyyy 'at' h:mm a", Locale.ENGLISH)
        outputFormat.timeZone = TimeZone.getDefault()

        return date?.let { outputFormat.format(it) } ?: "Invalid Date"
    } catch (e: Exception) {
        return "Invalid Date"
    }
}

@Preview
@Composable
private fun Preview() {
    DocumentInfoDialog(
        info = DocumentInfo(
            listOf(
                DocumentInfoField("Title", "Title"),
                DocumentInfoField("Author", "Me"),
                DocumentInfoField("Subject", "IDK"),
            )
        ),
        visible = true,
        onDismiss = { }
    )
}
