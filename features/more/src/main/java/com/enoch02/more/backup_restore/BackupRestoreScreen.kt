package com.enoch02.more.backup_restore

import android.app.Activity.RESULT_OK
import android.content.Intent
import android.widget.Toast
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material3.FilterChip
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.ListItem
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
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
import androidx.compose.ui.unit.dp
import androidx.hilt.lifecycle.viewmodel.compose.hiltViewModel
import androidx.navigation.NavController
import androidx.work.WorkInfo
import com.enoch02.database.export_and_import.BackupImportConflictMode
import com.enoch02.database.util.formatEpochAsString
import com.enoch02.resources.LLString
import com.enoch02.resources.workers.PROGRESS_KEY

@Composable
fun BackupRestoreScreen(
    navController: NavController,
    viewModel: BackupRestoreViewModel = hiltViewModel()
) {
    val context = LocalContext.current
    var conflictMode by remember { mutableStateOf(BackupImportConflictMode.SKIP) }
    val backupWorkInfo by viewModel.backupWorkInfo.collectAsState(initial = null)
    val restoreWorkInfo by viewModel.restoreWorkInfo.collectAsState(initial = null)
    val backupSucceeded = backupWorkInfo.completionResult()
    val restoreSucceeded = restoreWorkInfo.completionResult()
    val isBackingUp = backupWorkInfo?.state?.isFinished == false
    val isRestoring = restoreWorkInfo?.state?.isFinished == false
    val backupProgress = backupWorkInfo?.progress?.getInt(PROGRESS_KEY, 0) ?: 0
    val restoreProgress = restoreWorkInfo?.progress?.getInt(PROGRESS_KEY, 0) ?: 0

    LaunchedEffect(backupSucceeded) {
        when (backupSucceeded) {
            true -> Toast.makeText(context, "Backup complete", Toast.LENGTH_SHORT).show()
            false -> Toast.makeText(context, "Backup failed", Toast.LENGTH_SHORT).show()
            null -> Unit
        }
    }

    LaunchedEffect(restoreSucceeded) {
        when (restoreSucceeded) {
            true -> Toast.makeText(context, "Restore complete", Toast.LENGTH_SHORT).show()
            false -> Toast.makeText(context, "Restore failed", Toast.LENGTH_SHORT).show()
            null -> Unit
        }
    }

    val createCsvFileIntent = Intent(Intent.ACTION_CREATE_DOCUMENT).apply {
        addCategory(Intent.CATEGORY_OPENABLE)
        type = "text/csv"
    }
    val createZipFileIntent = Intent(Intent.ACTION_CREATE_DOCUMENT).apply {
        addCategory(Intent.CATEGORY_OPENABLE)
        type = "application/zip"
    }
    val csvBackupLauncher =
        rememberLauncherForActivityResult(
            contract = ActivityResultContracts.StartActivityForResult(),
            onResult = { result ->
                if (result.resultCode == RESULT_OK) {
                    result.data?.data?.let(viewModel::createCSVBackup)
                }
            }
        )
    val excelFriendlyBackupLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.StartActivityForResult(),
        onResult = { result ->
            if (result.resultCode == RESULT_OK) {
                result.data?.data?.let(viewModel::createExcelFriendlyBackup)
            }
        }
    )
    val zipJsonBackupLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.StartActivityForResult(),
        onResult = { result ->
            if (result.resultCode == RESULT_OK) {
                result.data?.data?.let(viewModel::createZipJsonBackup)
            }
        }
    )

    val openFileLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.GetContent(),
        onResult = { uri ->
            uri?.let { selectedUri ->
                viewModel.restoreCSVBackup(selectedUri, conflictMode)
            }
        }
    )
    val openZipFileLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.GetContent(),
        onResult = { uri ->
            uri?.let { selectedUri ->
                viewModel.restoreZipJsonBackup(selectedUri, conflictMode)
            }
        }
    )

    Scaffold(
        topBar = {
            TopAppBar(
                title = { Text(text = stringResource(LLString.backupRestore)) },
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
        content = {
            LazyColumn(
                content = {
                    if (isBackingUp || isRestoring) {
                        item {
                            Column {
                                if (isBackingUp) {
                                    BackupRestoreProgress(
                                        label = stringResource(LLString.backupInProgress),
                                        progress = backupProgress
                                    )
                                }
                                if (isRestoring) {
                                    BackupRestoreProgress(
                                        label = stringResource(LLString.restoreInProgress),
                                        progress = restoreProgress
                                    )
                                }
                            }
                        }
                    }

                    item {
                        ListItem(
                            content = { Text(text = "Duplicate handling") },
                            supportingContent = {
                                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                    FilterChip(
                                        selected = conflictMode == BackupImportConflictMode.SKIP,
                                        onClick = {
                                            conflictMode =
                                                BackupImportConflictMode.SKIP
                                        },
                                        label = { Text("Skip") }
                                    )
                                    FilterChip(
                                        selected = conflictMode == BackupImportConflictMode.MERGE,
                                        onClick = {
                                            conflictMode =
                                                BackupImportConflictMode.MERGE
                                        },
                                        label = { Text("Merge") }
                                    )
                                    FilterChip(
                                        selected = conflictMode == BackupImportConflictMode.OVERWRITE,
                                        onClick = {
                                            conflictMode =
                                                BackupImportConflictMode.OVERWRITE
                                        },
                                        label = { Text("Overwrite") }
                                    )
                                }
                            }
                        )
                    }

                    item {
                        Column {
                            HorizontalDivider()

                            ListItem(
                                content = { Text(text = stringResource(LLString.createCSV)) },
                                supportingContent = {
                                    Text(text = stringResource(LLString.createCSVDesc))
                                },
                                modifier = Modifier.clickable {
                                    csvBackupLauncher.launch(
                                        createCsvFileIntent.apply {
                                            putExtra(
                                                Intent.EXTRA_TITLE,
                                                "literarylinc_csv_backup-${
                                                    formatEpochAsString(
                                                        System.currentTimeMillis()
                                                    )
                                                }"
                                            )
                                        }
                                    )
                                }
                            )

                            ListItem(
                                content = { Text(text = stringResource(LLString.excelFriendlyExport)) },
                                supportingContent = {
                                    Text(
                                        text = stringResource(
                                            LLString.excelFriendlyExportDesc
                                        )
                                    )
                                },
                                modifier = Modifier.clickable {
                                    excelFriendlyBackupLauncher.launch(
                                        createCsvFileIntent.apply {
                                            putExtra(
                                                Intent.EXTRA_TITLE,
                                                "literarylinc_friendly_csv_backup-${
                                                    formatEpochAsString(
                                                        System.currentTimeMillis()
                                                    )
                                                }"
                                            )
                                        }
                                    )
                                }
                            )

                            ListItem(
                                content = { Text(text = stringResource(LLString.createZipJson)) },
                                supportingContent = {
                                    Text(text = stringResource(LLString.createZipJsonDesc))
                                },
                                modifier = Modifier.clickable {
                                    zipJsonBackupLauncher.launch(
                                        createZipFileIntent.apply {
                                            putExtra(
                                                Intent.EXTRA_TITLE,
                                                "literarylinc_zip_json_backup-${
                                                    formatEpochAsString(System.currentTimeMillis())
                                                }.zip"
                                            )
                                        }
                                    )
                                }
                            )

                            HorizontalDivider()
                        }
                    }

                    item {
                        ListItem(
                            content = { Text(text = stringResource(LLString.restoreCSV)) },
                            supportingContent = {
                                Text(
                                    text = stringResource(
                                        LLString.restoreCSVDesc
                                    )
                                )
                            },
                            modifier = Modifier.clickable {
                                openFileLauncher.launch("*/*")
                            }
                        )

                        ListItem(
                            content = { Text(text = stringResource(LLString.restoreZipJson)) },
                            supportingContent = {
                                Text(text = stringResource(LLString.restoreZipJsonDesc))
                            },
                            modifier = Modifier.clickable {
                                openZipFileLauncher.launch("application/zip")
                            }
                        )
                    }
                },
                modifier = Modifier.padding(it)
            )
        }
    )
}

private fun WorkInfo?.completionResult(): Boolean? =
    when (this?.state) {
        WorkInfo.State.SUCCEEDED -> true
        WorkInfo.State.FAILED,
        WorkInfo.State.CANCELLED -> false

        else -> null
    }

@Composable
private fun BackupRestoreProgress(
    label: String,
    progress: Int
) {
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
            Text(text = stringResource(LLString.progressPercent, progress))
        }
        Spacer(modifier = Modifier.height(8.dp))
        LinearProgressIndicator(
            progress = { progress / 100f },
            modifier = Modifier.fillMaxWidth()
        )
    }
}
