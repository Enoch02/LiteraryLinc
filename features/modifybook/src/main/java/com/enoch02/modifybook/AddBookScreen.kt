package com.enoch02.modifybook

import android.net.Uri
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.defaultMinSize
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.FloatingActionButton
import androidx.compose.material3.Icon
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.rememberDatePickerState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardCapitalization
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.dp
import androidx.hilt.lifecycle.viewmodel.compose.hiltViewModel
import androidx.navigation.NavController
import androidx.navigation.compose.rememberNavController
import com.enoch02.addbook.R
import com.enoch02.components.BackArrowButton
import com.enoch02.components.FormDatePicker
import com.enoch02.components.FormIntField
import com.enoch02.components.FormSlider
import com.enoch02.components.FormSpinner
import com.enoch02.components.FormTextField
import com.enoch02.components.ImagePicker
import com.enoch02.components.IncrementalFormIntField
import com.enoch02.components.ProgressForm
import com.enoch02.components.progressValueOrZero
import com.enoch02.database.model.Book
import com.enoch02.database.model.Book.Companion.BookStatus
import com.enoch02.database.model.chaptersVisible
import com.enoch02.database.model.pagesVisible
import com.enoch02.database.model.volumesVisible
import com.enoch02.database.util.currentDateEpochMillis
import com.enoch02.database.util.normalizeDateToUtcStartOfDay
import com.enoch02.resources.LLString
import kotlinx.coroutines.launch

@Composable
fun AddBookScreen(
    navController: NavController,
    modifier: Modifier,
    viewModel: ModifyBookViewModel = hiltViewModel()
) {
    val snackbarHostState = remember { SnackbarHostState() }
    val coroutineScope = rememberCoroutineScope()

    var bookTitle by rememberSaveable { mutableStateOf("") }
    var author by rememberSaveable { mutableStateOf("") }
    var seriesName by rememberSaveable { mutableStateOf("") }
    var seriesVolume by rememberSaveable { mutableStateOf("") }
    var pagesRead by rememberSaveable { mutableStateOf("0") }
    var pageCount by rememberSaveable { mutableStateOf("0") }
    val dateStarted = rememberDatePickerState(initialSelectedDateMillis = currentDateEpochMillis())
    val dateCompleted = rememberDatePickerState(initialSelectedDateMillis = null)
    var timesReread by rememberSaveable { mutableStateOf("0") }
    var personalRating by rememberSaveable { mutableStateOf("0") }
    var isbn by rememberSaveable { mutableStateOf("") }
    var genre by rememberSaveable { mutableStateOf("") }
    var type by rememberSaveable { mutableStateOf(Book.Companion.BookType.ANY.strName) }
    var coverImageUri by rememberSaveable { mutableStateOf<Uri?>(null) }
    var bookNotes by rememberSaveable { mutableStateOf("") }
    var status by rememberSaveable { mutableStateOf(BookStatus.PLANNING.strName) }
    var volumesRead by rememberSaveable { mutableStateOf("0") }
    var totalVolumes by rememberSaveable { mutableStateOf("0") }
    var chaptersRead by rememberSaveable { mutableStateOf("0") }
    var totalChapters by rememberSaveable { mutableStateOf("0") }

    Scaffold(
        modifier = modifier,
        snackbarHost = { SnackbarHost(hostState = snackbarHostState) },
        topBar = {
            TopAppBar(
                title = { Text(text = stringResource(LLString.addANewBook)) },
                navigationIcon = {
                    BackArrowButton {
                        navController.popBackStack()
                    }
                }
            )
        },
        floatingActionButton = {
            val scope = rememberCoroutineScope()

            FloatingActionButton(
                onClick = {
                    scope.launch {
                        viewModel.addBook(
                            title = bookTitle,
                            author = author,
                            pagesRead = progressValueOrZero(pagesRead, pagesVisible(type)),
                            pageCount = progressValueOrZero(pageCount, pagesVisible(type)),
                            dateStarted = dateStarted.selectedDateMillis?.let(::normalizeDateToUtcStartOfDay),
                            dateCompleted = dateCompleted.selectedDateMillis?.let(::normalizeDateToUtcStartOfDay),
                            timesReread = timesReread,
                            personalRating = personalRating,
                            isbn = isbn,
                            genre = genre,
                            type = type,
                            coverImageUri = coverImageUri,
                            notes = bookNotes,
                            status = status,
                            volumesRead = progressValueOrZero(volumesRead, volumesVisible(type)),
                            totalVolumes = progressValueOrZero(totalVolumes, volumesVisible(type)),
                            seriesName = seriesName,
                            seriesVolume = seriesVolume,
                            chaptersRead = progressValueOrZero(chaptersRead, chaptersVisible(type)),
                            totalChapters = progressValueOrZero(totalChapters, chaptersVisible(type))
                        ).onSuccess {
                            navController.popBackStack()
                        }.onFailure { e ->
                            coroutineScope.launch {
                                snackbarHostState.showSnackbar("${e.message}")
                            }
                        }
                    }
                },
                content = {
                    Icon(
                        painter = painterResource(id = R.drawable.round_save_24),
                        contentDescription = stringResource(LLString.saveBookDetails)
                    )
                }
            )
        },
        content = { paddingValues ->
            LazyColumn(
                modifier = Modifier
                    .fillMaxSize()
                    .padding(paddingValues)
                    .padding(8.dp),
                content = {
                    item {
                        Row(
                            modifier = Modifier.fillMaxSize(),
                            verticalAlignment = Alignment.Top,
                            content = {
                                ImagePicker(
                                    label = stringResource(LLString.addCoverImage),
                                    launcher = rememberLauncherForActivityResult(
                                        ActivityResultContracts.StartActivityForResult()
                                    ) {
                                        coverImageUri = it.data?.data
                                    },
                                    coverImageUri = coverImageUri
                                )

                                Spacer(modifier = Modifier.width(12.dp))
                            }
                        )
                    }
                    item {
                        FormTextField(
                            label = stringResource(LLString.bookTitle),
                            value = bookTitle,
                            onValueChange = { bookTitle = it },
                            modifier = Modifier.padding(vertical = 8.dp)
                        )
                    }

                    item {
                        FormTextField(
                            label = stringResource(LLString.author),
                            value = author,
                            onValueChange = { author = it },
                            modifier = Modifier.padding(vertical = 8.dp)
                        )
                    }

                    item {
                        FormTextField(
                            label = stringResource(LLString.seriesName),
                            value = seriesName,
                            onValueChange = { seriesName = it },
                            modifier = Modifier.padding(vertical = 8.dp)
                        )
                    }

                    item {
                        FormIntField(
                            label = stringResource(LLString.seriesVolume),
                            value = seriesVolume,
                            onValueChange = { seriesVolume = it },
                            modifier = Modifier.padding(vertical = 8.dp)
                        )
                    }

                    item {
                        FormSpinner(
                            label = stringResource(LLString.bookType),
                            options = Book.Companion.BookType.entries.map { it.strName },
                            selectedOption = type,
                            onSelectionChange = { type = it },
                            modifier = Modifier.padding(vertical = 8.dp)
                        )
                    }

                    item {
                        FormSpinner(
                            label = stringResource(LLString.status),
                            options = BookStatus.entries.map { it.strName },
                            selectedOption = status,
                            onSelectionChange = { status = it }
                        )
                    }

                    item {
                        FormDatePicker(
                            label = stringResource(LLString.startDate),
                            datePickerState = dateStarted,
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(vertical = 8.dp),
                        )
                    }

                    item {
                        FormDatePicker(
                            label = stringResource(LLString.completionDate),
                            datePickerState = dateCompleted,
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(vertical = 8.dp)
                        )
                    }

                    item {
                        ProgressForm(
                            bookType = type,
                            pagesRead = pagesRead,
                            onPagesReadChange = { pagesRead = it },
                            pageCount = pageCount,
                            onPageCountChange = { pageCount = it },
                            volumesRead = volumesRead,
                            onVolumesReadChange = { volumesRead = it },
                            totalVolumes = totalVolumes,
                            onTotalVolumesChange = { totalVolumes = it },
                            chaptersRead = chaptersRead,
                            onChaptersReadChange = { chaptersRead = it },
                            totalChapters = totalChapters,
                            onTotalChaptersChange = { totalChapters = it }
                        )
                    }

                    item {
                        IncrementalFormIntField(
                            label = stringResource(LLString.timesReread),
                            value = timesReread,
                            onValueChange = { timesReread = it },
                            onIncrement = { timesReread = it },
                            onDecrement = { timesReread = it }
                        )
                    }

                    item {
                        FormSlider(
                            label = stringResource(LLString.rating),
                            value = personalRating.toFloat(),
                            onValueChange = { personalRating = "${it.toInt()}" },
                            range = 0f..10f,
                            steps = 9,
                            modifier = Modifier.padding(vertical = 8.dp)
                        )
                    }

                    item {
                        FormIntField(
                            label = stringResource(LLString.isbn),
                            value = isbn,
                            onValueChange = { isbn = it },
                            modifier = Modifier.padding(vertical = 8.dp)
                        )
                    }

                    item {
                        FormTextField(
                            label = stringResource(LLString.genre),
                            value = genre,
                            onValueChange = { genre = it },
                            modifier = Modifier.padding(vertical = 8.dp)
                        )
                    }

                    item {
                        Column(
                            modifier = Modifier.padding(vertical = 8.dp)
                        ) {
                            Text(
                                text = stringResource(LLString.additionalNotes),
                                fontWeight = FontWeight.Bold
                            )
                            Spacer(modifier = Modifier.height(8.dp))
                            OutlinedTextField(
                                value = bookNotes,
                                onValueChange = { bookNotes = it },
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .defaultMinSize(minHeight = 200.dp),
                                keyboardOptions = KeyboardOptions(
                                    keyboardType = KeyboardType.Text,
                                    imeAction = ImeAction.Next,
                                    capitalization = KeyboardCapitalization.Sentences,
                                )
                            )
                        }
                    }
                }
            )
        }
    )
}

@Preview(showBackground = true, showSystemUi = true)
@Composable
private fun Preview() {
    AddBookScreen(
        navController = rememberNavController(), modifier = Modifier.padding(8.dp)
    )
}
