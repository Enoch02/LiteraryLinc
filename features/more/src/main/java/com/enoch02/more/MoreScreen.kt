package com.enoch02.more

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.WindowInsetsSides
import androidx.compose.foundation.layout.only
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Info
import androidx.compose.material.icons.rounded.Search
import androidx.compose.material.icons.rounded.Settings
import androidx.compose.material3.Icon
import androidx.compose.material3.ListItem
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.tooling.preview.Preview
import androidx.navigation.NavController
import com.enoch02.more.components.MoreTopAppBar
import com.enoch02.more.navigation.MoreScreenDestination
import com.enoch02.resources.LLString


@Composable
fun MoreScreen(navController: NavController, modifier: Modifier) {
    Scaffold(
        modifier = modifier,
        topBar = {
            MoreTopAppBar()
        },
        contentWindowInsets = WindowInsets.safeDrawing.only(WindowInsetsSides.Horizontal),
        content = { paddingValues ->
            ScreenContent(
                modifier = Modifier.padding(paddingValues),
                onOpenFileScan = {
                    navController.navigate(MoreScreenDestination.FileScan)
                },
                onOpenSettings = {
                    navController.navigate(MoreScreenDestination.Settings)
                },
                onOpenBackupRestore = {
                    navController.navigate(MoreScreenDestination.BackupRestore)
                },
                onOpenAbout = {
                    navController.navigate(MoreScreenDestination.About)
                }
            )
        }
    )
}

@Composable
private fun ScreenContent(
    modifier: Modifier,
    onOpenFileScan: () -> Unit,
    onOpenSettings: () -> Unit,
    onOpenBackupRestore: () -> Unit,
    onOpenAbout: () -> Unit
) {
    LazyColumn(
        content = {
            item {
                ListItem(
                    leadingContent = {
                        Icon(imageVector = Icons.Rounded.Search, contentDescription = null)
                    },
                    content = { Text(text = stringResource(LLString.fileScan)) },
                    supportingContent = {
                        Text(stringResource(LLString.fileScanDesc))
                    },
                    modifier = Modifier.clickable(onClick = onOpenFileScan)
                )
            }

            item {
                ListItem(
                    leadingContent = {
                        Icon(
                            imageVector = Icons.Rounded.Settings,
                            contentDescription = null
                        )
                    },
                    content = { Text(stringResource(LLString.settings)) },
                    supportingContent = {
                        Text(stringResource(LLString.settingsDesc))
                    },
                    modifier = Modifier.clickable(onClick = onOpenSettings)
                )
            }

            item {
                ListItem(
                    leadingContent = {
                        Icon(
                            painter = painterResource(id = R.drawable.round_settings_backup_restore_24),
                            contentDescription = null
                        )
                    },
                    content = { Text(stringResource(LLString.backupRestore)) },
                    supportingContent = {
                        Text(stringResource(LLString.backupRestoreDesc))
                    },
                    modifier = Modifier.clickable(onClick = onOpenBackupRestore)
                )
            }

            item {
                ListItem(
                    leadingContent = {
                        Icon(
                            imageVector = Icons.Rounded.Info,
                            contentDescription = null
                        )
                    },
                    content = { Text(stringResource(LLString.about)) },
                    supportingContent = {
                        Text(stringResource(LLString.aboutDesc))
                    },
                    modifier = Modifier.clickable(onClick = onOpenAbout)
                )
            }
        },
        modifier = modifier
    )
}

@Preview(showBackground = true, showSystemUi = true)
@Composable
private fun MoreScreenContentPreview() {
    Scaffold { paddingValues ->
        ScreenContent(
            modifier = Modifier.padding(paddingValues),
            onOpenFileScan = {},
            onOpenSettings = {},
            onOpenBackupRestore = {},
            onOpenAbout = {}
        )
    }
}
