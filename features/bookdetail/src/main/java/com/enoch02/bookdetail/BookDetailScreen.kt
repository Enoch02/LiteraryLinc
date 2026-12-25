package com.enoch02.bookdetail

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.rounded.Delete
import androidx.compose.material.icons.rounded.Edit
import androidx.compose.material.icons.rounded.Link
import androidx.compose.material.icons.rounded.LinkOff
import androidx.compose.material.icons.rounded.Warning
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Card
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import androidx.hilt.lifecycle.viewmodel.compose.hiltViewModel
import androidx.navigation.NavController
import coil.compose.AsyncImage
import com.enoch02.bookdetail.components.BasicInfoView
import com.enoch02.bookdetail.components.DocumentsBottomSheet
import com.enoch02.bookdetail.components.OtherBookInfoView
import com.enoch02.bookdetail.components.QuickActionView
import com.enoch02.bookdetail.components.WarningDialog
import com.enoch02.database.model.Book
import com.enoch02.database.model.chaptersVisible
import com.enoch02.database.model.primaryProgress
import com.enoch02.database.model.volumesVisible
import com.enoch02.database.util.formatEpochAsString
import com.enoch02.resources.LLString

@Composable
fun BookDetailScreen(
    navController: NavController,
    id: Int,
    onEditClick: () -> Unit,
    viewModel: BookDetailViewModel = hiltViewModel()
) {
    val nullableBook by viewModel.getBookWith(id).collectAsState(Book())
    var showWarningDialog by rememberSaveable {
        mutableStateOf(false)
    }
    var showUnlinkWarningDialog by rememberSaveable { mutableStateOf(false) }
    var showDocumentSelectionModal by remember { mutableStateOf(false) }

    if (nullableBook != null) {
        val book = nullableBook!!

        LaunchedEffect(key1 = book) {
            viewModel.getCover(book.coverImageName)
        }

        Scaffold(
            topBar = {
                TopAppBar(
                    title = {},
                    navigationIcon = {
                        IconButton(
                            onClick = { navController.popBackStack() },
                            content = {
                                Icon(
                                    imageVector = Icons.AutoMirrored.Rounded.ArrowBack,
                                    contentDescription = stringResource(LLString.navigateBack)
                                )
                            }
                        )
                    },
                    actions = {
                        val icons =
                            listOf(Icons.Rounded.Edit, Icons.Rounded.Delete)

                        icons.forEachIndexed { index, icon ->
                            IconButton(
                                onClick = {
                                    when (index) {
                                        0 -> {
                                            onEditClick()
                                        }

                                        1 -> {
                                            showWarningDialog = true
                                        }
                                    }
                                },
                                content = {
                                    Icon(
                                        imageVector = icon,
                                        contentDescription = null
                                    )
                                }
                            )
                        }

                        IconButton(
                            onClick = {
                                if (book.documentMd5.isNullOrEmpty()) {
                                    showDocumentSelectionModal = true
                                } else {
                                    showUnlinkWarningDialog = true
                                }
                            },
                            content = {
                                Icon(
                                    imageVector = if (book.documentMd5.isNullOrEmpty()) {
                                        Icons.Rounded.Link
                                    } else {
                                        Icons.Rounded.LinkOff
                                    },
                                    contentDescription = if (book.documentMd5.isNullOrEmpty()) {
                                        stringResource(LLString.linkDocument)
                                    } else {
                                        stringResource(LLString.unLinkDocument)
                                    }
                                )
                            }
                        )
                    }
                )
            },
            content = { paddingValues ->
                LazyColumn(
                    content = {
                        item {
                            val viewHeight = 225.dp

                            Card {
                                Row(modifier = Modifier.padding(4.dp)) {
                                    AsyncImage(
                                        model = viewModel.coverPath
                                            ?: R.drawable.placeholder_image,
                                        contentDescription = null,
                                        contentScale = ContentScale.FillBounds,
                                        modifier = Modifier
                                            .size(width = 149.dp, height = viewHeight)
                                            .padding(8.dp)
                                    )

                                    Spacer(modifier = Modifier.width(6.dp))

                                    Column(
                                        verticalArrangement = Arrangement.SpaceBetween,
                                        modifier = Modifier.height(viewHeight)
                                    ) {
                                        BasicInfoView(
                                            title = book.title,
                                            author = book.author,
                                            progress = book.primaryProgress()
                                        )

                                        QuickActionView(
                                            currentStatus = book.status,
                                            currentRating = book.personalRating,
                                            onBookStatusChange = { newStatus ->
                                                viewModel.updateBookStatus(book, newStatus)
                                            },
                                            onBookRatingChange = { newRating ->
                                                viewModel.updateBookRating(book, newRating)
                                            }
                                        )
                                    }
                                }
                            }
                        }

                        item {
                            Spacer(modifier = Modifier.height(24.dp))
                        }

                        item {
                            Text(
                                "Additional Information",
                                style = MaterialTheme.typography.headlineMedium
                            )
                        }

                        item {
                            OtherBookInfoView(
                                infoLabel = stringResource(LLString.bookType),
                                value = book.type
                            )
                        }

                        if (book.seriesName.isNotBlank()) {
                            item {
                                OtherBookInfoView(
                                    infoLabel = stringResource(LLString.series),
                                    value = book.seriesName
                                )
                            }
                        }

                        if (book.seriesVolume != null) {
                            item {
                                OtherBookInfoView(
                                    infoLabel = stringResource(LLString.seriesVolume),
                                    value = "${book.seriesVolume}"
                                )
                            }
                        }

                        if (book.chaptersVisible() && (book.chaptersRead > 0 || book.totalChapters > 0)) {
                            item {
                                OtherBookInfoView(
                                    infoLabel = stringResource(LLString.chaptersRead),
                                    value = "${book.chaptersRead}"
                                )
                            }
                            item {
                                OtherBookInfoView(
                                    infoLabel = stringResource(LLString.totalChapters),
                                    value = "${book.totalChapters}"
                                )
                            }
                        }

                        if (book.volumesVisible() && (book.volumesRead > 0 || book.totalVolumes > 0)) {
                            item {
                                OtherBookInfoView(
                                    infoLabel = stringResource(LLString.volumesRead),
                                    value = "${book.volumesRead}"
                                )
                            }
                            item {
                                OtherBookInfoView(
                                    infoLabel = stringResource(LLString.totalVolumes),
                                    value = "${book.totalVolumes}"
                                )
                            }
                        }

                        item {
                            OtherBookInfoView(
                                infoLabel = stringResource(LLString.dateStarted),
                                value = formatEpochAsString(book.dateStarted)
                            )
                        }

                        item {
                            OtherBookInfoView(
                                infoLabel = stringResource(LLString.dateCompleted),
                                value = formatEpochAsString(book.dateCompleted)
                            )
                        }

                        item {
                            OtherBookInfoView(
                                infoLabel = stringResource(LLString.timesReread),
                                value = "${book.timesReread}"
                            )
                        }

                        item {
                            OtherBookInfoView(
                                infoLabel = stringResource(LLString.isbn),
                                value = book.isbn
                            )
                        }

                        item {
                            OtherBookInfoView(
                                infoLabel = stringResource(LLString.genre),
                                value = book.genre
                            )
                        }

                        item {
                            OtherBookInfoView(
                                infoLabel = stringResource(LLString.additionalNotes),
                                value = book.notes
                            )
                        }
                    },
                    modifier = Modifier
                        .padding(paddingValues)
                        .padding(8.dp)
                        .fillMaxSize()
                )

                if (showWarningDialog) {
                    AlertDialog(
                        onDismissRequest = { showWarningDialog = false },
                        confirmButton = {
                            TextButton(
                                onClick = {
                                    viewModel.deleteBook(id)
                                    showWarningDialog = false
                                },
                                content = {
                                    Text(text = stringResource(LLString.yes), color = Color.Red)
                                }
                            )
                        },
                        dismissButton = {
                            TextButton(
                                onClick = { showWarningDialog = false },
                                content = {
                                    Text(text = stringResource(LLString.no))
                                }
                            )
                        },
                        icon = {
                            Icon(imageVector = Icons.Rounded.Warning, contentDescription = null)
                        },
                        text = {
                            Text(text = stringResource(LLString.deleteEntryWarning))
                        }
                    )
                }

                if (showUnlinkWarningDialog) {
                    WarningDialog(
                        onConfirm = {
                            viewModel.unlinkDocumentFromBook(book)
                            showUnlinkWarningDialog = false
                        },
                        onDismiss = {
                            showUnlinkWarningDialog = false
                        },
                        message = stringResource(LLString.unlinkWarning)
                    )
                }

                if (showDocumentSelectionModal) {
                    val covers = viewModel.getCovers()
                        .collectAsState(initial = emptyMap()).value
                    val documents = viewModel.documents.collectAsState(emptyList()).value

                    DocumentsBottomSheet(
                        documents = documents,
                        covers = covers,
                        onDismiss = { showDocumentSelectionModal = false },
                        onDocumentSelected = { documentId ->
                            showDocumentSelectionModal = false
                            viewModel.linkDocumentToBook(book, documentId)
                        }
                    )
                }
            }
        )
    } else {
        // Nothing to show, go back
        navController.popBackStack()
    }
}
