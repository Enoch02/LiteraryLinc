package com.enoch02.more.file_scan

import android.app.Activity
import android.content.Intent
import android.net.Uri
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.rounded.Delete
import androidx.compose.material.icons.rounded.Image
import androidx.compose.material.icons.rounded.Search
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Card
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.ListItem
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
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.dp
import androidx.hilt.lifecycle.viewmodel.compose.hiltViewModel
import androidx.navigation.NavController
import androidx.work.WorkInfo
import com.enoch02.more.settings.components.DialogSettingItem
import com.enoch02.more.settings.components.SwitchSettingItem
import com.enoch02.resources.LLString
import com.enoch02.resources.workers.PROGRESS_KEY
import com.enoch02.resources.workers.file_scan.util.convert.CbrConversionReason
import com.enoch02.settings.SettingsRepository

@Composable
fun FileScanScreen(navController: NavController, viewModel: FileScanViewModel = hiltViewModel()) {
    val autoStartScans by viewModel.getPreference(key = SettingsRepository.BooleanPreferenceType.AUTO_SCAN_FILES)
        .collectAsState(initial = false)
    val selectedFrequency by viewModel.getPreference(key = SettingsRepository.IntPreferenceType.AUTO_FILE_SCAN_FREQ)
        .collectAsState(initial = 0)
    val convertCbrToCbz by viewModel.getPreference(key = SettingsRepository.BooleanPreferenceType.CONVERT_CBR_TO_CBZ)
        .collectAsState(initial = false)

    val context = LocalContext.current
    val totalDocuments by viewModel.totalDocuments.collectAsState(initial = 0)
    val fileScanInfo by viewModel.fileScanWorkInfo.collectAsState()
    val coverScanInfo by viewModel.coverScanWorkInfo.collectAsState()
    val cbrConversionResult = viewModel.cbrConversionResult
    val isScanningFiles = viewModel.isScanningFiles(fileScanInfo)
    val isScanningCovers = viewModel.isScanningCovers(coverScanInfo)
    val scanStatus = when {
        fileScanInfo?.state == WorkInfo.State.RUNNING -> ScanStatus(
            label = stringResource(LLString.scanningDocuments),
            progress = fileScanInfo.progressPercent()
        )
        coverScanInfo?.state == WorkInfo.State.RUNNING -> ScanStatus(
            label = stringResource(LLString.loadingCovers),
            progress = coverScanInfo.progressPercent()
        )
        isScanningFiles || isScanningCovers -> ScanStatus(
            label = stringResource(LLString.scanning),
            progress = null
        )
        else -> null
    }

    val directoryPickerLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.StartActivityForResult()
    ) { result ->
        if (result.resultCode == Activity.RESULT_OK) {
            result.data?.data?.let { uri ->
                viewModel.selectAppDirectory(context, uri)
                viewModel.loadDocuments(context, isScanningFiles, isScanningCovers)
            }
        }
    }
    val otherDirectoryPickerLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.StartActivityForResult()
    ) { result ->
        if (result.resultCode == Activity.RESULT_OK) {
            result.data?.data?.let { uri ->
                viewModel.addOtherDirectory(context, uri)
                viewModel.loadDocuments(context, isScanningFiles, isScanningCovers)
            }
        }
    }
    val intent = Intent(Intent.ACTION_OPEN_DOCUMENT_TREE)

    LaunchedEffect(Unit) {
        viewModel.refreshDirectories(context)
        viewModel.collectWorks()
    }

    Scaffold(
        topBar = {
            TopAppBar(
                title = { Text(text = stringResource(LLString.fileScan)) },
                navigationIcon = {
                    IconButton(
                        onClick = { navController.popBackStack() },
                        content = {
                            Icon(
                                imageVector = Icons.AutoMirrored.Rounded.ArrowBack,
                                contentDescription = null
                            )
                        }
                    )
                }
            )
        },
        content = { paddingValues ->
            ScreenContent(
                scanStatus = scanStatus,
                autoStartScans = autoStartScans,
                selectedFrequency = selectedFrequency,
                convertCbrToCbz = convertCbrToCbz,
                totalDocuments = totalDocuments,
                documentDirectory = viewModel.documentDirectory,
                scanDirectories = viewModel.scanDirectories,
                onAutoStartScansToggled = { state ->
                    viewModel.switchPreference(
                        key = SettingsRepository.BooleanPreferenceType.AUTO_SCAN_FILES,
                        newValue = state
                    )

                    if (!state) {
                        viewModel.cancelPeriodicScan()
                    }
                },
                onScanFrequencyChanged = { frequency ->
                    viewModel.switchPreference(
                        SettingsRepository.IntPreferenceType.AUTO_FILE_SCAN_FREQ,
                        frequency
                    )
                    viewModel.togglePeriodicScans(frequency)
                },
                onConvertCbrToCbzToggled = { state ->
                    viewModel.switchPreference(
                        key = SettingsRepository.BooleanPreferenceType.CONVERT_CBR_TO_CBZ,
                        newValue = state
                    )
                },
                onStartScan = {
                    viewModel.loadDocuments(context, isScanningFiles, isScanningCovers)
                },
                onRescanCovers = {
                    viewModel.rescanCovers(context, isScanningFiles, isScanningCovers)
                },
                onSelectAppDirectory = { directoryPickerLauncher.launch(intent) },
                onSelectOtherDirectory = { otherDirectoryPickerLauncher.launch(intent) },
                onRemoveDirectory = { uri ->
                    viewModel.removePersistedFolderAccess(context, uri)
                    viewModel.loadDocuments(context, isScanningFiles, isScanningCovers)
                },
                paddingValues = paddingValues
            )
        }
    )

    if (cbrConversionResult != null) {
        CbrConversionResultDialog(
            result = cbrConversionResult,
            onDismiss = viewModel::dismissCbrConversionResult
        )
    }
}

@Composable
private fun CbrConversionResultDialog(
    result: CbrConversionResult,
    onDismiss: () -> Unit
) {
    AlertDialog(
        onDismissRequest = onDismiss,
        confirmButton = {
            TextButton(onClick = onDismiss) {
                Text(text = stringResource(LLString.ok))
            }
        },
        title = {
            Text(text = stringResource(LLString.cbrConversionDialogTitle))
        },
        text = {
            Column(modifier = Modifier.fillMaxWidth()) {
                Text(
                    text = stringResource(
                        LLString.cbrConversionDialogSummary,
                        result.convertedCount,
                        result.failedCount
                    )
                )
                if (result.failures.isNotEmpty()) {
                    Spacer(modifier = Modifier.height(12.dp))
                    Text(text = stringResource(LLString.cbrConversionDialogFailures))
                    Spacer(modifier = Modifier.height(4.dp))
                    Card {
                        LazyColumn(modifier = Modifier.heightIn(max = 240.dp)) {
                            itemsIndexed(result.failures) { index, failure ->
                                ListItem(
                                    content = {
                                        Text(text = failure.fileName, maxLines = 1)
                                    },
                                    supportingContent = {
                                        Text(
                                            text = stringResource(
                                                failure.reason.messageResource()
                                            )
                                        )
                                    }
                                )
                                if (index != result.failures.lastIndex) {
                                    HorizontalDivider()
                                }
                            }
                        }
                    }
                }
            }
        }
    )
}

private fun CbrConversionReason.messageResource(): Int = when (this) {
    CbrConversionReason.INSUFFICIENT_STORAGE ->
        LLString.cbrConversionReasonInsufficientStorage
    CbrConversionReason.ENCRYPTED_OR_UNSUPPORTED_ARCHIVE ->
        LLString.cbrConversionReasonEncryptedOrUnsupportedArchive
    CbrConversionReason.CORRUPT_ARCHIVE -> LLString.cbrConversionReasonCorruptArchive
    CbrConversionReason.NO_IMAGES -> LLString.cbrConversionReasonNoImages
    CbrConversionReason.TARGET_EXISTS -> LLString.cbrConversionReasonTargetExists
    CbrConversionReason.WRITE_PERMISSION_DENIED ->
        LLString.cbrConversionReasonWritePermissionDenied
    CbrConversionReason.SOURCE_DELETE_FAILED ->
        LLString.cbrConversionReasonSourceDeleteFailed
    CbrConversionReason.IO_FAILURE -> LLString.cbrConversionReasonIoFailure
}

private data class ScanStatus(
    val label: String,
    val progress: Int?
)

@Composable
private fun ScreenContent(
    scanStatus: ScanStatus?,
    autoStartScans: Boolean,
    selectedFrequency: Int,
    convertCbrToCbz: Boolean,
    totalDocuments: Int,
    documentDirectory: Uri?,
    scanDirectories: List<ScanDirectory>,
    onAutoStartScansToggled: (state: Boolean) -> Unit,
    onScanFrequencyChanged: (frequency: Int) -> Unit,
    onConvertCbrToCbzToggled: (state: Boolean) -> Unit,
    onStartScan: () -> Unit,
    onRescanCovers: () -> Unit,
    onSelectAppDirectory: () -> Unit,
    onSelectOtherDirectory: () -> Unit,
    onRemoveDirectory: (uri: Uri) -> Unit,
    paddingValues: PaddingValues = PaddingValues()
) {
    var showRemovalDialog by remember {
        mutableStateOf(false)
    }

    Column(
        content = {
            AnimatedVisibility(visible = scanStatus != null) {
                scanStatus?.let { status ->
                    ScanProgress(label = status.label, progress = status.progress)
                }
            }

            LazyColumn(
                content = {
                    item {
                        Column {
                            SwitchSettingItem(
                                label = stringResource(LLString.autoStartScans),
                                description = stringResource(LLString.autoStartScansDesc),
                                checked = autoStartScans,
                                onCheckChanged = {
                                    onAutoStartScansToggled(it)
                                }
                            )

                            if (autoStartScans) {
                                val values = mapOf(
                                    6 to stringResource(LLString.every6Hours),
                                    12 to stringResource(LLString.every12Hours),
                                    24 to stringResource(LLString.daily),
                                    48 to stringResource(LLString.every2Days),
                                    168 to stringResource(LLString.weekly)
                                )

                                DialogSettingItem(
                                    title = stringResource(LLString.fileScanFrequency),
                                    values = values.values.toList(),
                                    selected = values[selectedFrequency]
                                        ?: stringResource(LLString.off),
                                    onSelectionChange = { newValue ->
                                        values.entries
                                            .firstOrNull { it.value == newValue }
                                            ?.let { onScanFrequencyChanged(it.key) }
                                    }
                                )
                            }

                            SwitchSettingItem(
                                label = stringResource(LLString.convertCbrToCbz),
                                description = stringResource(LLString.convertCbrToCbzDesc),
                                checked = convertCbrToCbz,
                                onCheckChanged = {
                                    onConvertCbrToCbzToggled(it)
                                }
                            )

                            ListItem(
                                content = {
                                    Row(
                                        horizontalArrangement = Arrangement.SpaceBetween,
                                        modifier = Modifier.fillMaxWidth(),
                                        content = {
                                            Text(text = stringResource(LLString.totalDocuments))
                                            Text(text = totalDocuments.toString())
                                        }
                                    )
                                },
                                supportingContent = {
                                    Text(stringResource(LLString.totalDocumentsDesc))
                                },
                            )

                            ListItem(
                                content = {
                                    Text(text = stringResource(LLString.startScan))
                                },
                                supportingContent = {
                                    Text(stringResource(LLString.startScanDesc))
                                },
                                trailingContent = {
                                    Icon(
                                        imageVector = Icons.Rounded.Search,
                                        contentDescription = stringResource(LLString.startScan)
                                    )
                                },
                                modifier = Modifier.clickable {
                                    onStartScan()
                                }
                            )

                            ListItem(
                                content = {
                                    Text(text = stringResource(LLString.reloadCoversLabel))
                                },
                                supportingContent = {
                                    Text(stringResource(LLString.reloadCoversDesc))
                                },
                                trailingContent = {
                                    Icon(
                                        imageVector = Icons.Rounded.Image,
                                        contentDescription = stringResource(LLString.reloadCoversLabel)
                                    )
                                },
                                modifier = Modifier.clickable {
                                    onRescanCovers()
                                }
                            )

                            HorizontalDivider()
                        }
                    }

                    item {
                        ListItem(
                            content = {
                                Text(text = stringResource(LLString.selectAppDir))
                            },
                            supportingContent = {
                                if (documentDirectory != null) {
                                    Text(
                                        text = stringResource(
                                            LLString.currentAppDir,
                                            documentDirectory.path.toString()
                                        )
                                    )
                                } else {
                                    Text(text = stringResource(LLString.norDirMessage))
                                }
                            },
                            modifier = Modifier.clickable {
                                onSelectAppDirectory()
                            }
                        )

                        ListItem(
                            content = {
                                Text(text = stringResource(LLString.selectOtherDirs))
                            },
                            supportingContent = {
                                Text(
                                    text = stringResource(
                                        LLString.totalSelected,
                                        scanDirectories.size
                                    )
                                )
                            },
                            modifier = Modifier.clickable {
                                onSelectOtherDirectory()
                            }
                        )

                        ListItem(
                            content = {
                                Text(text = stringResource(LLString.removeOtherDirs))
                            },
                            supportingContent = {
                                Text(stringResource(LLString.removeOtherDirsDesc))
                            },
                            modifier = Modifier.clickable {
                                showRemovalDialog = true
                            }
                        )
                    }
                }
            )
        },
        modifier = Modifier.padding(paddingValues)
    )

    if (showRemovalDialog) {
        AlertDialog(
            onDismissRequest = { showRemovalDialog = false },
            confirmButton = {
                TextButton(
                    content = { Text(text = stringResource(LLString.cancel)) },
                    onClick = { showRemovalDialog = false }
                )
            },
            title = {
                Text(stringResource(LLString.scannedDirs))
            },
            text = {
                if (scanDirectories.isEmpty()) {
                    Text(text = stringResource(LLString.noOtherDirs))
                } else {
                    Card {
                        LazyColumn(
                            content = {
                                items(scanDirectories, key = { it.uri.toString() }) { directory ->
                                    ListItem(
                                        content = {
                                            Text(text = directory.name, maxLines = 1)
                                        },
                                        trailingContent = {
                                            IconButton(
                                                onClick = {
                                                    onRemoveDirectory(directory.uri)
                                                    showRemovalDialog = false
                                                },
                                                content = {
                                                    Icon(
                                                        imageVector = Icons.Rounded.Delete,
                                                        contentDescription = stringResource(LLString.delete)
                                                    )
                                                }
                                            )
                                        }
                                    )

                                    if (directory != scanDirectories.last()) {
                                        HorizontalDivider()
                                    }
                                }
                            }
                        )
                    }
                }
            }
        )
    }
}

@Composable
private fun ScanProgress(label: String, progress: Int?) {
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = 16.dp, vertical = 12.dp)
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween
        ) {
            Text(text = label)
            if (progress != null) {
                Text(text = stringResource(LLString.progressPercent, progress))
            }
        }
        Spacer(modifier = Modifier.height(8.dp))
        if (progress != null) {
            LinearProgressIndicator(
                progress = { progress / 100f },
                modifier = Modifier.fillMaxWidth()
            )
        } else {
            LinearProgressIndicator(modifier = Modifier.fillMaxWidth())
        }
    }
}

private fun WorkInfo?.progressPercent(): Int? {
    if (this == null || state != WorkInfo.State.RUNNING) return null
    if (!progress.keyValueMap.containsKey(PROGRESS_KEY)) return null
    return progress.getInt(PROGRESS_KEY, 0)
}

@Preview(showBackground = true, showSystemUi = true)
@Composable
private fun FileScanContentPreview() {
    Scaffold { paddingValues ->
        ScreenContent(
            scanStatus = ScanStatus(label = "Scanning documents", progress = 40),
            autoStartScans = true,
            selectedFrequency = 24,
            convertCbrToCbz = true,
            totalDocuments = 12,
            documentDirectory = null,
            scanDirectories = emptyList(),
            onAutoStartScansToggled = {},
            onScanFrequencyChanged = {},
            onConvertCbrToCbzToggled = {},
            onStartScan = {},
            onRescanCovers = {},
            onSelectAppDirectory = {},
            onSelectOtherDirectory = {},
            onRemoveDirectory = {},
            paddingValues = paddingValues
        )
    }
}
