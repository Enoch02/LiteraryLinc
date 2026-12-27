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
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.FloatingActionButton
import androidx.compose.material3.Icon
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.rememberDatePickerState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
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
import androidx.compose.ui.unit.dp
import androidx.hilt.lifecycle.viewmodel.compose.hiltViewModel
import androidx.navigation.NavController
import com.enoch02.addbook.R
import com.enoch02.components.BackArrowButton
import com.enoch02.components.FormDatePicker
import com.enoch02.components.FormIntField
import com.enoch02.components.GenreField
import com.enoch02.components.FormSlider
import com.enoch02.components.FormSpinner
import com.enoch02.components.FormTextField
import com.enoch02.components.ImagePicker
import com.enoch02.components.IncrementalFormIntField
import com.enoch02.components.ProgressForm
import com.enoch02.components.progressValueOrZero
import com.enoch02.database.model.Book
import com.enoch02.database.model.Book.Companion.BookStatus
import com.enoch02.database.model.Book.Companion.BookType
import com.enoch02.database.model.chaptersVisible
import com.enoch02.database.model.pagesVisible
import com.enoch02.database.model.volumesVisible
import com.enoch02.database.util.normalizeDateToUtcStartOfDay
import com.enoch02.modifybook.components.GenerateSeriesPreviewDialog
import com.enoch02.resources.LLString
import com.enoch02.series.SeriesGenerationProposal
import com.enoch02.series.SeriesTypeConflict
import kotlinx.coroutines.launch

@Composable
fun EditBookScreen(
    navController: NavController,
    id: Int,
    viewModel: ModifyBookViewModel = hiltViewModel()
) {
    val snackbarHostState = remember { SnackbarHostState() }
    val coroutineScope = rememberCoroutineScope()
    var book by remember { mutableStateOf(Book()) }
    // For the cover currently stored in the app
    var coverPath: String? by rememberSaveable { mutableStateOf(null) }

    var title by rememberSaveable { mutableStateOf("") }
    var author by rememberSaveable { mutableStateOf("") }
    var seriesName by rememberSaveable { mutableStateOf("") }
    var seriesEntry by rememberSaveable { mutableStateOf("") }
    var type by rememberSaveable { mutableStateOf(BookType.ANY.strName) }
    var status by rememberSaveable { mutableStateOf(BookStatus.PLANNING.strName) }
    var pagesRead by rememberSaveable { mutableStateOf("0") }
    var pageCount by rememberSaveable { mutableStateOf("0") }
    val dateStarted = rememberDatePickerState(initialSelectedDateMillis = null)
    val dateCompleted = rememberDatePickerState(initialSelectedDateMillis = null)
    var timesReread by rememberSaveable { mutableStateOf("0") }
    var personalRating by rememberSaveable { mutableStateOf("0") }
    var isbn by rememberSaveable { mutableStateOf("") }
    var genre by rememberSaveable { mutableStateOf("") }
    var bookNotes by rememberSaveable { mutableStateOf("") }
    var coverImageUri by rememberSaveable { mutableStateOf<Uri?>(null) }
    var volumesRead by rememberSaveable { mutableStateOf("0") }
    var totalVolumes by rememberSaveable { mutableStateOf("0") }
    var chaptersRead by rememberSaveable { mutableStateOf("0") }
    var totalChapters by rememberSaveable { mutableStateOf("0") }
    var seriesProposal by remember { mutableStateOf<SeriesGenerationProposal?>(null) }
    var isGeneratingSeries by remember { mutableStateOf(false) }
    var isApplyingSeries by remember { mutableStateOf(false) }
    var typeConflict by remember { mutableStateOf<SeriesTypeConflict?>(null) }
    var isSaving by remember { mutableStateOf(false) }

    val noMatchMessage = stringResource(LLString.generateSeriesNoMatch)
    val generateFailedMessage = stringResource(LLString.generateSeriesFailed)
    val applyFailedMessage = stringResource(LLString.generateSeriesApplyFailed)

    LaunchedEffect(key1 = Unit) {
        book = viewModel.getBook(id)
        if (!book.coverImageName.isNullOrEmpty()) {
            coverPath = viewModel.getCover(book.coverImageName!!)
        }

        title = book.title
        author = book.author
        seriesName = book.seriesName
        seriesEntry = book.seriesEntry?.toString().orEmpty()
        type = book.type
        status = book.status
        pagesRead = book.pagesRead.toString()
        pageCount = book.pageCount.toString()
        dateStarted.selectedDateMillis = book.dateStarted?.let(::normalizeDateToUtcStartOfDay)
        dateCompleted.selectedDateMillis = book.dateCompleted?.let(::normalizeDateToUtcStartOfDay)
        timesReread = book.timesReread.toString()
        personalRating = book.personalRating.toString()
        isbn = book.isbn
        genre = book.genre
        bookNotes = book.notes
        volumesRead = book.volumesRead.toString()
        totalVolumes = book.totalVolumes.toString()
        chaptersRead = book.chaptersRead.toString()
        totalChapters = book.totalChapters.toString()
    }

    val saveBook: (Boolean) -> Unit = { applyTypeToSeries ->
        coroutineScope.launch {
            if (isSaving) return@launch
            isSaving = true
            try {
                val result = viewModel.updateBook(
                    id = id,
                    title = title,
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
                    coverImageName = book.coverImageName,
                    notes = bookNotes,
                    status = status,
                    volumesRead = progressValueOrZero(volumesRead, volumesVisible(type)),
                    totalVolumes = progressValueOrZero(totalVolumes, volumesVisible(type)),
                    documentMd5 = book.documentMd5,
                    seriesName = seriesName,
                    seriesEntry = seriesEntry,
                    chaptersRead = progressValueOrZero(chaptersRead, chaptersVisible(type)),
                    totalChapters = progressValueOrZero(totalChapters, chaptersVisible(type))
                )
                if (result.isSuccess) {
                    if (applyTypeToSeries) {
                        val applyResult = viewModel.applyBookTypeToSeries(seriesName, type)
                        if (applyResult.isFailure) {
                            snackbarHostState.showSnackbar(
                                applyResult.exceptionOrNull()?.message ?: applyFailedMessage
                            )
                            return@launch
                        }
                    }
                    typeConflict = null
                    navController.popBackStack()
                } else {
                    snackbarHostState.showSnackbar(
                        result.exceptionOrNull()?.message.orEmpty()
                    )
                }
            } finally {
                isSaving = false
            }
        }
    }

    Scaffold(
        snackbarHost = { SnackbarHost(hostState = snackbarHostState) },
        topBar = {
            TopAppBar(
                title = { },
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
                    if (isSaving) return@FloatingActionButton
                    scope.launch {
                        val conflict = viewModel.findSeriesTypeConflict(
                            bookId = id,
                            originalSeriesName = book.seriesName,
                            originalBookType = book.type,
                            seriesName = seriesName,
                            bookType = type
                        )
                        if (conflict == null) {
                            saveBook(false)
                        } else {
                            typeConflict = conflict
                        }
                    }
                },
                content = {
                    Icon(
                        painter = painterResource(id = R.drawable.round_save_24),
                        contentDescription = stringResource(LLString.save)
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
                                    label = stringResource(LLString.coverImagePickerLabel),
                                    launcher = rememberLauncherForActivityResult(
                                        ActivityResultContracts.StartActivityForResult()
                                    ) {
                                        coverImageUri = it.data?.data
                                    },
                                    coverImageUri = coverImageUri,
                                    coverImagePath = coverPath
                                )

                                Spacer(modifier = Modifier.width(12.dp))
                            }
                        )
                    }
                    item {
                        FormTextField(
                            label = stringResource(LLString.bookTitle),
                            value = title,
                            onValueChange = { title = it },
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
                            label = stringResource(LLString.seriesEntry),
                            value = seriesEntry,
                            onValueChange = { seriesEntry = it },
                            modifier = Modifier.padding(vertical = 8.dp)
                        )
                    }

                    item {
                        Button(
                            onClick = {
                                coroutineScope.launch {
                                    isGeneratingSeries = true
                                    try {
                                        val proposal = viewModel.generateSeriesPreview(
                                            bookId = id,
                                            title = title,
                                            author = author,
                                            seriesName = seriesName,
                                            seriesEntry = seriesEntry.toIntOrNull(),
                                            bookType = type
                                        )
                                        if (proposal == null) {
                                            snackbarHostState.showSnackbar(noMatchMessage)
                                        } else {
                                            seriesProposal = proposal
                                        }
                                    } catch (e: Exception) {
                                        snackbarHostState.showSnackbar(
                                            e.message ?: generateFailedMessage
                                        )
                                    } finally {
                                        isGeneratingSeries = false
                                    }
                                }
                            },
                            enabled = !isGeneratingSeries,
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(vertical = 8.dp)
                        ) {
                            Text(text = stringResource(LLString.generateSeries))
                        }
                    }

                    item {
                        FormSpinner(
                            label = stringResource(LLString.bookType),
                            options = BookType.entries.map { it.strName },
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
                        GenreField(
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
                                ),
                            )
                        }
                    }
                }
            )
        }
    )

    seriesProposal?.let { proposal ->
        GenerateSeriesPreviewDialog(
            proposal = proposal,
            isApplying = isApplyingSeries,
            onDismiss = { seriesProposal = null },
            onConfirm = { _, assignments ->
                coroutineScope.launch {
                    isApplyingSeries = true
                    try {
                        val result = viewModel.applyGeneratedSeries(assignments)
                        if (result.isSuccess) {
                            val refreshedBook = viewModel.getBook(id)
                            book = refreshedBook

                            if (assignments.any { it.bookId == id }) {
                                val formState = generatedSeriesFormState(refreshedBook)
                                seriesName = formState.seriesName
                                seriesEntry = formState.seriesEntry
                                type = formState.bookType
                            }
                            seriesProposal = null
                        } else {
                            snackbarHostState.showSnackbar(
                                result.exceptionOrNull()?.message ?: applyFailedMessage
                            )
                        }
                    } finally {
                        isApplyingSeries = false
                    }
                }
            }
        )
    }

    typeConflict?.let { conflict ->
        AlertDialog(
            onDismissRequest = { if (!isSaving) typeConflict = null },
            title = { Text(text = stringResource(LLString.seriesTypeConflictTitle)) },
            text = {
                Text(
                    text = stringResource(
                        LLString.seriesTypeConflictMessage,
                        conflict.seriesName,
                        conflict.bookType
                    )
                )
            },
            confirmButton = {
                Button(
                    onClick = {
                        typeConflict = null
                        saveBook(true)
                    },
                    enabled = !isSaving
                ) {
                    Text(text = stringResource(LLString.applyTypeToSeries))
                }
            },
            dismissButton = {
                Row {
                    TextButton(
                        onClick = { typeConflict = null },
                        enabled = !isSaving
                    ) {
                        Text(text = stringResource(LLString.cancel))
                    }
                    TextButton(
                        onClick = {
                            typeConflict = null
                            saveBook(false)
                        },
                        enabled = !isSaving
                    ) {
                        Text(text = stringResource(LLString.saveOnlyThisBook))
                    }
                }
            }
        )
    }
}

internal data class GeneratedSeriesFormState(
    val book: Book,
    val seriesName: String,
    val seriesEntry: String,
    val bookType: String
)

internal fun generatedSeriesFormState(persistedBook: Book) = GeneratedSeriesFormState(
    book = persistedBook,
    seriesName = persistedBook.seriesName,
    seriesEntry = persistedBook.seriesEntry?.toString().orEmpty(),
    bookType = persistedBook.type
)