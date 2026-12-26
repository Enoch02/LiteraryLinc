package com.enoch02.viewer

import android.content.Intent
import android.os.Bundle
import android.os.SystemClock
import android.view.WindowManager
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.text.input.rememberTextFieldState
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.OutlinedSecureTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshotFlow
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.hilt.lifecycle.viewmodel.compose.hiltViewModel
import androidx.lifecycle.lifecycleScope
import com.artifex.mupdf.viewer.R
import com.enoch02.resources.theme.LiteraryLincTheme
import com.enoch02.settings.ReadingSessionManager
import com.enoch02.viewer.components.DocumentView
import com.enoch02.viewer.model.ContentState
import dagger.hilt.android.AndroidEntryPoint
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import javax.inject.Inject
import kotlin.time.Duration.Companion.milliseconds

@AndroidEntryPoint
class LLDocumentActivity : ComponentActivity() {
    @Inject
    lateinit var readingSessionManager: ReadingSessionManager

    private var tracksReadingSession = false
    private var sessionCheckpointElapsed: Long? = null
    private var checkpointJob: Job? = null

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        val intent = intent
        tracksReadingSession = intent.action == Intent.ACTION_VIEW && intent.data != null

        setContent {
            val viewModel: LLDocumentViewModel = hiltViewModel()
            val alwaysDark by viewModel.alwaysDark.collectAsState(initial = false)
            val dynamicColor by viewModel.dynamicColor.collectAsState(false)
            var viewerBarsVisible by remember { mutableStateOf(viewModel.showBarsInit) }
            val passwordState = rememberTextFieldState(
                initialText = viewModel.password
            )

            LaunchedEffect(Unit) {
                viewModel.readingProgressManager.updateReadingStreak(isBookOpen = true)
            }

            LaunchedEffect(passwordState) {
                snapshotFlow { passwordState.text.toString() }
                    .collect { viewModel.password = it }
            }

            DisposableEffect(Unit) {
                this@LLDocumentActivity.window.addFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON)
                onDispose {
                    this@LLDocumentActivity.window.clearFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON)
                }
            }

            if (Intent.ACTION_VIEW == intent.action) {
                val uri = intent.data
                val mimeType = getIntent().type
                val documentId = intent.getStringExtra("id")

                LiteraryLincTheme(
                    alwaysDark = alwaysDark,
                    dynamicColor = dynamicColor,
                    darkSystemBars = viewModel.contentState == ContentState.NOT_LOADING && !viewerBarsVisible,
                    content = {
                        if (uri == null) {
                            Text("Cannot open Document")
                        } else {
                            Surface(
                                modifier = Modifier.fillMaxSize(),
                                content = {
                                    DocumentView(
                                        uri = uri,
                                        mimeType = mimeType,
                                        documentId = documentId,
                                        viewModel = viewModel,
                                        closeViewAction = {
                                            finish()
                                        },
                                        onBarsVisibilityChanged = { viewerBarsVisible = it }
                                    )

                                    if (viewModel.requiresPassword) {
                                        AlertDialog(
                                            title = {
                                                Text(stringResource(R.string.password_required))
                                            },
                                            text = {
                                                OutlinedSecureTextField(
                                                    state = passwordState
                                                )
                                            },
                                            confirmButton = {
                                                TextButton(
                                                    onClick = {
                                                        viewModel.authenticate(this@LLDocumentActivity)
                                                    },
                                                    content = {
                                                        Text(stringResource(R.string.ok))
                                                    }
                                                )
                                            },
                                            dismissButton = {
                                                TextButton(
                                                    onClick = {
                                                        finish()
                                                    },
                                                    content = {
                                                        Text(stringResource(R.string.cancel))
                                                    }
                                                )
                                            },
                                            onDismissRequest = {}
                                        )
                                    }
                                }
                            )
                        }
                    }
                )
            }
        }
    }

    override fun onResume() {
        super.onResume()
        if (!tracksReadingSession) return

        sessionCheckpointElapsed = SystemClock.elapsedRealtime()
        checkpointJob = lifecycleScope.launch {
            while (isActive) {
                delay(SESSION_CHECKPOINT_INTERVAL_MILLIS.milliseconds)
                persistSessionCheckpoint()
            }
        }
    }

    override fun onPause() {
        checkpointJob?.cancel()
        checkpointJob = null

        if (tracksReadingSession) {
            val checkpointStart = sessionCheckpointElapsed

            sessionCheckpointElapsed = null
            if (checkpointStart != null) {
                val duration = SystemClock.elapsedRealtime() - checkpointStart
                lifecycleScope.launch {
                    readingSessionManager.recordForegroundDuration(duration)
                }
            }
        }
        super.onPause()
    }

    private suspend fun persistSessionCheckpoint() {
        val checkpointStart = sessionCheckpointElapsed ?: return
        val now = SystemClock.elapsedRealtime()
        sessionCheckpointElapsed = now
        readingSessionManager.recordForegroundDuration(now - checkpointStart)
    }

    private companion object {
        const val SESSION_CHECKPOINT_INTERVAL_MILLIS = 30_000L
    }
}
