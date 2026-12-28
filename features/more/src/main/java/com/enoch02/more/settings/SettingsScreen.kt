package com.enoch02.more.settings

import android.os.Build
import android.text.format.Formatter
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.ListItem
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalResources
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.tooling.preview.Preview
import androidx.hilt.lifecycle.viewmodel.compose.hiltViewModel
import androidx.navigation.NavController
import com.enoch02.coverfile.CoverCleanupSummary
import com.enoch02.more.settings.components.ConfirmationSettingItem
import com.enoch02.more.settings.components.SwitchSettingItem
import com.enoch02.resources.LLString
import com.enoch02.settings.SettingsRepository

@Composable
fun SettingsScreen(navController: NavController, viewModel: SettingViewModel = hiltViewModel()) {
    val snackbarHostState = remember { SnackbarHostState() }
    val context = LocalContext.current
    val resources = LocalResources.current

    val alwaysDark by viewModel.alwaysDark.collectAsState(false)
    val dynamicColors by viewModel.dynamicColors.collectAsState(false)
    val volumeButtonPaging by viewModel.volumeButtonPaging.collectAsState(false)
    val showDocViewerBars by viewModel.showDocViewerBars.collectAsState(false)
    val askForRating by viewModel.askForRating.collectAsState(true)
    val coverCleanupState by viewModel.coverCleanupState.collectAsState()

    LaunchedEffect(Unit) {
        viewModel.refreshUnusedCovers()
    }
    LaunchedEffect(Unit) {
        viewModel.events.collect { event ->
            val message = when (event) {
                is SettingsEvent.CoversCleared -> resources.getString(
                    LLString.cleanupUnusedCoversComplete,
                    event.summary.fileCount,
                    Formatter.formatShortFileSize(context, event.summary.totalBytes)
                )

                SettingsEvent.CoverCleanupFailed -> resources.getString(
                    LLString.cleanupUnusedCoversFailed
                )

                SettingsEvent.BooklistCleared -> resources.getString(LLString.booklistCleared)
                SettingsEvent.ReaderlistCleared -> resources.getString(LLString.readerlistCleared)
            }
            snackbarHostState.showSnackbar(message)
        }
    }

    Scaffold(
        snackbarHost = { SnackbarHost(hostState = snackbarHostState) },
        topBar = {
            TopAppBar(
                title = { Text(text = stringResource(id = LLString.settings)) },
                navigationIcon = {
                    IconButton(
                        onClick = { navController.popBackStack() },
                        content = {
                            Icon(
                                imageVector = Icons.AutoMirrored.Rounded.ArrowBack,
                                contentDescription = stringResource(id = LLString.navigateBack)
                            )
                        }
                    )
                }
            )
        },
        content = { paddingValues ->
            ScreenContent(
                modifier = Modifier.padding(paddingValues),
                alwaysDark = alwaysDark,
                dynamicColors = dynamicColors,
                volumeButtonPaging = volumeButtonPaging,
                showDocViewerBars = showDocViewerBars,
                askForRating = askForRating,
                coverCleanupState = coverCleanupState,
                onDarkModeChanged = {
                    viewModel.switchPreference(
                        key = SettingsRepository.BooleanPreferenceType.DARK_MODE,
                        newValue = it
                    )
                },
                onDynamicColorsChanged = {
                    viewModel.switchPreference(
                        key = SettingsRepository.BooleanPreferenceType.DYNAMIC_COLOR,
                        newValue = it
                    )
                },
                onVolumeButtonPagingChanged = {
                    viewModel.switchPreference(
                        key = SettingsRepository.BooleanPreferenceType.VOLUME_BTN_PAGING,
                        newValue = it
                    )
                },
                onShowDocViewerBarsChanged = {
                    viewModel.switchPreference(
                        key = SettingsRepository.BooleanPreferenceType.SHOW_DOC_VIEWER_BARS,
                        newValue = it
                    )
                },
                onAskForRatingChanged = {
                    viewModel.switchPreference(
                        key = SettingsRepository.BooleanPreferenceType.ASK_FOR_RATING,
                        newValue = it
                    )
                },
                onResetBooklist = { viewModel.resetBooklist() },
                onResetReaderList = { viewModel.resetReaderList() },
                onClearUnusedCovers = { viewModel.clearUnusedCovers() }
            )
        }
    )
}

@Composable
private fun ScreenContent(
    alwaysDark: Boolean,
    dynamicColors: Boolean,
    volumeButtonPaging: Boolean,
    showDocViewerBars: Boolean,
    askForRating: Boolean,
    coverCleanupState: CoverCleanupUiState,
    onDarkModeChanged: (Boolean) -> Unit,
    onDynamicColorsChanged: (Boolean) -> Unit,
    onVolumeButtonPagingChanged: (Boolean) -> Unit,
    onShowDocViewerBarsChanged: (Boolean) -> Unit,
    onAskForRatingChanged: (Boolean) -> Unit,
    onResetBooklist: () -> Unit,
    onResetReaderList: () -> Unit,
    onClearUnusedCovers: () -> Unit,
    modifier: Modifier = Modifier
) {
    val context = LocalContext.current

    val unusedCoversDescription = when {
        coverCleanupState.isLoading -> stringResource(LLString.scanningUnusedCovers)
        coverCleanupState.summary.isEmpty -> stringResource(LLString.noUnusedCovers)
        else -> stringResource(
            LLString.unusedCoversSummary,
            coverCleanupState.summary.fileCount,
            Formatter.formatShortFileSize(context, coverCleanupState.summary.totalBytes)
        )
    }
    val canClearUnusedCovers =
        !coverCleanupState.isLoading && !coverCleanupState.summary.isEmpty
    val unusedCoversWarning = stringResource(
        LLString.cleanupUnusedCoversWarning,
        coverCleanupState.summary.fileCount,
        Formatter.formatShortFileSize(context, coverCleanupState.summary.totalBytes)
    )

    LazyColumn(
        content = {
            item {
                ListItem(
                    overlineContent = { Text(text = stringResource(LLString.appearance)) },
                    content = {
                        Column {
                            SwitchSettingItem(
                                label = stringResource(LLString.alwaysDarkLabel),
                                description = stringResource(LLString.alwaysDarkDesc),
                                checked = alwaysDark,
                                onCheckChanged = onDarkModeChanged
                            )

                            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
                                SwitchSettingItem(
                                    label = stringResource(LLString.dynamicColorsLabel),
                                    description = stringResource(LLString.dynamicColorsDesc),
                                    checked = dynamicColors,
                                    onCheckChanged = onDynamicColorsChanged
                                )
                            }
                        }
                    },
                )
            }

            item {
                ListItem(
                    overlineContent = {
                        Text(text = stringResource(LLString.behavior))
                    },
                    content = {
                        Column {
                            SwitchSettingItem(
                                label = stringResource(LLString.volumePaging),
                                description = stringResource(LLString.volumePagingDesc),
                                checked = volumeButtonPaging,
                                onCheckChanged = onVolumeButtonPagingChanged
                            )

                            SwitchSettingItem(
                                label = stringResource(LLString.showDocViewerBars),
                                description = stringResource(LLString.showDocViewerBarsDesc),
                                checked = showDocViewerBars,
                                onCheckChanged = onShowDocViewerBarsChanged
                            )

                            SwitchSettingItem(
                                label = stringResource(LLString.askForRating),
                                description = stringResource(LLString.askForRatingDesc),
                                checked = askForRating,
                                onCheckChanged = onAskForRatingChanged
                            )
                        }
                    }
                )
            }

            item {
                ListItem(
                    overlineContent = {
                        Text(text = stringResource(LLString.data))
                    },
                    content = {
                        Column {
                            ConfirmationSettingItem(
                                label = stringResource(LLString.resetBooklist),
                                onClick = onResetBooklist,
                                description = stringResource(LLString.resetBooklistDesc),
                                alertMsg = stringResource(LLString.resetBooklistWarning)
                            )

                            ConfirmationSettingItem(
                                label = stringResource(LLString.resetReaderlist),
                                onClick = onResetReaderList,
                                description = stringResource(LLString.resetReaderlistDesc),
                                alertMsg = stringResource(LLString.resetReaderlistWarning)
                            )

                            ConfirmationSettingItem(
                                label = stringResource(LLString.cleanupUnusedCovers),
                                onClick = onClearUnusedCovers,
                                description = unusedCoversDescription,
                                alertTitle = stringResource(LLString.warning),
                                alertMsg = unusedCoversWarning,
                                enabled = canClearUnusedCovers
                            )
                        }
                    }
                )
            }
        },
        modifier = modifier
    )
}

@Preview(showBackground = true, showSystemUi = true)
@Composable
private fun SettingsContentPreview() {
    Scaffold { paddingValues ->
        ScreenContent(
            modifier = Modifier.padding(paddingValues),
            alwaysDark = true,
            dynamicColors = false,
            volumeButtonPaging = false,
            showDocViewerBars = true,
            askForRating = true,
            coverCleanupState = CoverCleanupUiState(
                isLoading = false,
                summary = CoverCleanupSummary(
                    fileCount = 3,
                    totalBytes = 2_400_000L
                )
            ),
            onDarkModeChanged = {},
            onDynamicColorsChanged = {},
            onVolumeButtonPagingChanged = {},
            onShowDocViewerBarsChanged = {},
            onAskForRatingChanged = {},
            onResetBooklist = {},
            onResetReaderList = {},
            onClearUnusedCovers = {}
        )
    }
}
