package com.enoch02.stats.stats

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.WindowInsetsSides
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.only
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.GridItemSpan
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.MenuBook
import androidx.compose.material.icons.automirrored.rounded.ReadMore
import androidx.compose.material.icons.rounded.AccessTime
import androidx.compose.material.icons.rounded.CalendarMonth
import androidx.compose.material.icons.rounded.Check
import androidx.compose.material.icons.rounded.ExpandLess
import androidx.compose.material.icons.rounded.ExpandMore
import androidx.compose.material.icons.rounded.StarRate
import androidx.compose.material3.Card
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.Icon
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarDuration
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.SnackbarResult
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import androidx.hilt.lifecycle.viewmodel.compose.hiltViewModel
import com.enoch02.resources.LLString
import com.enoch02.stats.components.EditReadingGoalDialog
import com.enoch02.stats.components.StatsTopAppBar
import kotlinx.coroutines.delay
import java.text.DateFormatSymbols
import java.text.NumberFormat
import java.util.Calendar
import kotlin.time.Duration.Companion.milliseconds

@Composable
fun StatsScreen(
    modifier: Modifier,
    viewModel: StatsViewModel = hiltViewModel(),
    snackbarHostState: SnackbarHostState
) {
    val currentStreak by viewModel.currentReadingStreak.collectAsState(0)
    val longestStreak by viewModel.longestReadingStreak.collectAsState(0)

    val formattedStreakMessage = if (currentStreak == 0) {
        stringResource(LLString.startReadingToBuildStreak)
    } else {
        val streakDays = pluralStringResource(
            com.enoch02.resources.R.plurals.streak_days,
            currentStreak,
            currentStreak
        )
        stringResource(
            LLString.readingStreak,
            if (currentStreak > 7) "🔥$streakDays" else streakDays
        )
    }
    val formattedLongestStreakMessage = if (longestStreak == 0) {
        stringResource(LLString.none)
    } else {
        pluralStringResource(
            com.enoch02.resources.R.plurals.streak_days,
            longestStreak,
            longestStreak
        )
    }

    val readingGoal by viewModel.readingGoal.collectAsState(0)
    val readingProgress by viewModel.readingProgress.collectAsState(0)
    val readingGoalAchievedMessage = stringResource(LLString.readingGoalAchieved)
    val setGoalActionLabel = stringResource(LLString.setGoalActionLabel)
    var goalDialogMode by remember { mutableStateOf<GoalDialogMode?>(null) }
    var showMoreStats by remember { mutableStateOf(false) }
    var showYearReviewCard by remember { mutableStateOf(shouldShowYearReviewCard()) }
    val goalDialogTitle = stringResource(
        if (goalDialogMode == GoalDialogMode.NEW) {
            LLString.setNewReadingGoal
        } else {
            LLString.modifyReadingGoal
        }
    )

    LaunchedEffect(Unit) {
        viewModel.updateReadingStreak()
    }

    LaunchedEffect(Unit) {
        while (true) {
            val nextMidnight = (Calendar.getInstance().clone() as Calendar).apply {
                add(Calendar.DAY_OF_YEAR, 1)
                set(Calendar.HOUR_OF_DAY, 0)
                set(Calendar.MINUTE, 0)
                set(Calendar.SECOND, 0)
                set(Calendar.MILLISECOND, 0)
            }
            delay((nextMidnight.timeInMillis - System.currentTimeMillis()).coerceAtLeast(1L).milliseconds)
            showYearReviewCard = shouldShowYearReviewCard()
        }
    }

    LaunchedEffect(readingGoal, readingProgress) {
        if (readingGoal > 0 && readingProgress == readingGoal) {
            val result = snackbarHostState.showSnackbar(
                message = readingGoalAchievedMessage,
                actionLabel = setGoalActionLabel,
                duration = SnackbarDuration.Short
            )

            when (result) {
                SnackbarResult.Dismissed -> {}
                SnackbarResult.ActionPerformed -> {
                    goalDialogMode = GoalDialogMode.NEW
                }
            }

        }
    }

    Scaffold(
        modifier = modifier,
        topBar = {
            StatsTopAppBar(onEditGoal = { goalDialogMode = GoalDialogMode.MODIFY })
        },
        contentWindowInsets = WindowInsets.safeDrawing.only(WindowInsetsSides.Horizontal),
        content = { paddingValues ->
            Column(
                modifier = Modifier
                    .fillMaxSize()
                    .padding(paddingValues)
                    .padding(8.dp),
                content = {
                    StreakView(streakMessage = formattedStreakMessage)

                    Spacer(Modifier.height(4.dp))

                    ReadingProgressView(
                        modifier = Modifier,
                        progress = readingProgress,
                        goal = readingGoal
                    )

                    Spacer(Modifier.height(4.dp))

                    LazyVerticalGrid(
                        columns = GridCells.Fixed(2),
                        modifier = Modifier
                            .padding(bottom = 4.dp)
                    ) {
                        if (showYearReviewCard) {
                            item(span = { GridItemSpan(maxLineSpan) }) {
                                YearReviewCard(
                                    year = viewModel.completionYear,
                                    summary = viewModel.yearReviewSummary
                                )
                            }
                        }

                        item(span = { GridItemSpan(maxLineSpan) }) {
                            Text(
                                text = stringResource(LLString.statsHighlights),
                                style = MaterialTheme.typography.titleMedium,
                                modifier = Modifier.padding(start = 8.dp, top = 8.dp, bottom = 4.dp)
                            )
                        }

                        if (viewModel.completedBooksByYear.isNotEmpty()) {
                            item(span = { GridItemSpan(maxLineSpan) }) {
                                Column(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .padding(8.dp)
                                ) {
                                    Text(
                                        text = stringResource(LLString.completionHistory),
                                        style = MaterialTheme.typography.titleMedium
                                    )
                                    val maxCount =
                                        viewModel.completedBooksByYear.values.maxOrNull() ?: 1
                                    viewModel.completedBooksByYear.forEach { (year, count) ->
                                        Row(
                                            modifier = Modifier
                                                .fillMaxWidth()
                                                .padding(top = 8.dp),
                                            horizontalArrangement = Arrangement.spacedBy(12.dp),
                                            verticalAlignment = Alignment.CenterVertically
                                        ) {
                                            Text(
                                                text = year.toString(),
                                                modifier = Modifier.weight(1f)
                                            )
                                            LinearProgressIndicator(
                                                progress = { count.toFloat() / maxCount },
                                                modifier = Modifier.weight(2f)
                                            )
                                            Text(
                                                text = stringResource(
                                                    LLString.completionYearCount,
                                                    count
                                                )
                                            )
                                        }
                                    }
                                }
                            }
                        }

                        item(span = { GridItemSpan(maxLineSpan) }) {
                            StatsRow(
                                title = stringResource(LLString.totalBooksRead),
                                value = viewModel.totalCount.withCommas(),
                                icon = Icons.AutoMirrored.Rounded.MenuBook
                            )
                        }

                        item(span = { GridItemSpan(maxLineSpan) }) {
                            StatsRow(
                                title = stringResource(LLString.pagesRead),
                                value = viewModel.pagesReadCount.withCommas(),
                                icon = Icons.AutoMirrored.Rounded.MenuBook
                            )
                        }

                        item(span = { GridItemSpan(maxLineSpan) }) {
                            StatsRow(
                                title = stringResource(LLString.reading),
                                value = stringResource(
                                    LLString.currentlyReading,
                                    viewModel.currentlyReadingCount
                                ),
                                icon = Icons.AutoMirrored.Rounded.ReadMore
                            )
                        }

                        item(span = { GridItemSpan(maxLineSpan) }) {
                            StatsRow(
                                title = stringResource(LLString.completedThisYear),
                                value = viewModel.booksReadThisYear.withCommas(),
                                icon = Icons.Rounded.Check
                            )
                        }

                        item(span = { GridItemSpan(maxLineSpan) }) {
                            TextButton(onClick = { showMoreStats = !showMoreStats }) {
                                Icon(
                                    imageVector = if (showMoreStats) {
                                        Icons.Rounded.ExpandLess
                                    } else {
                                        Icons.Rounded.ExpandMore
                                    },
                                    contentDescription = null
                                )
                                Text(
                                    text = stringResource(
                                        if (showMoreStats) LLString.fewerStats else LLString.moreStats
                                    )
                                )
                            }
                        }

                        if (showMoreStats) {
                            item(span = { GridItemSpan(maxLineSpan) }) {
                                MonthlyActivitySection(
                                    year = viewModel.completionYear,
                                    availableYears = viewModel.completedBooksByYear.keys.toList(),
                                    counts = viewModel.completedBooksByMonth,
                                    onYearSelected = viewModel::selectCompletionYear
                                )
                            }

                            item(span = { GridItemSpan(maxLineSpan) }) {
                                Text(
                                    text = stringResource(LLString.libraryBreakdowns),
                                    style = MaterialTheme.typography.titleMedium,
                                    modifier = Modifier.padding(start = 8.dp, top = 12.dp)
                                )
                            }

                            item(span = { GridItemSpan(maxLineSpan) }) {
                                BreakdownSection(
                                    title = stringResource(LLString.booksByType),
                                    counts = viewModel.libraryBreakdowns.bookTypes
                                )
                            }

                            item(span = { GridItemSpan(maxLineSpan) }) {
                                BreakdownSection(
                                    title = stringResource(LLString.booksByGenre),
                                    counts = viewModel.libraryBreakdowns.genres
                                )
                            }

                            item(span = { GridItemSpan(maxLineSpan) }) {
                                BreakdownSection(
                                    title = stringResource(LLString.linkedFormats),
                                    counts = viewModel.libraryBreakdowns.fileFormats
                                )
                            }

                            item(span = { GridItemSpan(maxLineSpan) }) {
                                StatsRow(
                                    title = stringResource(LLString.readingSessionDuration),
                                    value = formatReadingDuration(viewModel.totalReadingDurationMillis),
                                    icon = Icons.Rounded.AccessTime
                                )
                            }

                            item(span = { GridItemSpan(maxLineSpan) }) {
                                StatsRow(
                                    title = stringResource(LLString.longestStreak),
                                    value = formattedLongestStreakMessage,
                                    icon = Icons.Rounded.CalendarMonth
                                )
                            }

                            item(span = { GridItemSpan(maxLineSpan) }) {
                                StatsRow(
                                    title = stringResource(LLString.avgRating),
                                    value = viewModel.averageRating.toString(),
                                    icon = Icons.Rounded.StarRate
                                )
                            }
                        }
                    }
                }
            )
        }
    )

    EditReadingGoalDialog(
        title = goalDialogTitle,
        visible = goalDialogMode != null,
        goal = readingGoal,
        progress = if (goalDialogMode == GoalDialogMode.NEW) 0 else readingProgress,
        onDismiss = { goalDialogMode = null },
        onSave = { goal, progress ->
            viewModel.updateReadingGoalData(goal, progress)
        }
    )
}

@Composable
private fun YearReviewCard(year: Int, summary: YearReviewSummary) {
    Card(
        modifier = Modifier
            .fillMaxWidth()
            .padding(8.dp)
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(16.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(
                    text = stringResource(LLString.yearInReview),
                    style = MaterialTheme.typography.titleMedium
                )
                Text(year.toString(), style = MaterialTheme.typography.titleSmall)
            }

            if (summary.completedBooks == 0) {
                Text(
                    text = stringResource(LLString.noYearReviewData),
                    style = MaterialTheme.typography.bodyMedium,
                    modifier = Modifier.padding(top = 12.dp)
                )
            } else {
                YearReviewMetric(
                    label = stringResource(LLString.booksCompleted),
                    value = stringResource(LLString.completionYearCount, summary.completedBooks)
                )
                YearReviewMetric(
                    label = stringResource(LLString.pagesRead),
                    value = NumberFormat.getNumberInstance().format(summary.pagesRead)
                )
                YearReviewMetric(
                    label = stringResource(LLString.avgRating),
                    value = summary.averageRating?.let {
                        stringResource(LLString.ratingValue, it)
                    } ?: stringResource(LLString.none)
                )
                BreakdownSection(
                    title = stringResource(LLString.booksByType),
                    counts = summary.bookTypes
                )
                BreakdownSection(
                    title = stringResource(LLString.booksByGenre),
                    counts = summary.genres
                )
            }
        }
    }
}

@Composable
private fun YearReviewMetric(label: String, value: String) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .padding(top = 10.dp),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically
    ) {
        Text(label, style = MaterialTheme.typography.bodyMedium)
        Text(value, style = MaterialTheme.typography.titleSmall)
    }
}

@Composable
private fun formatReadingDuration(durationMillis: Long): String {
    val totalMinutes = durationMillis.coerceAtLeast(0L) / 60_000L
    val hours = totalMinutes / 60L
    val minutes = (totalMinutes % 60L).toInt()
    val durationText = mutableListOf<String>()
    if (hours > 0) {
        durationText += pluralStringResource(
            com.enoch02.resources.R.plurals.reading_duration_hours,
            hours.coerceAtMost(Int.MAX_VALUE.toLong()).toInt(),
            hours
        )
    }
    if (minutes > 0 || hours == 0L) {
        durationText += pluralStringResource(
            com.enoch02.resources.R.plurals.reading_duration_minutes,
            minutes,
            minutes
        )
    }
    return durationText.joinToString(" ")
}

@Composable
private fun MonthlyActivitySection(
    year: Int,
    availableYears: List<Int>,
    counts: Map<Int, Int>,
    onYearSelected: (Int) -> Unit
) {
    var yearMenuExpanded by remember { mutableStateOf(false) }
    val monthNames = DateFormatSymbols.getInstance().shortMonths
    val maxCount = counts.values.maxOrNull()?.coerceAtLeast(1) ?: 1

    Column(
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = 8.dp, vertical = 8.dp)
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Text(
                text = stringResource(LLString.monthlyActivity),
                style = MaterialTheme.typography.titleMedium,
                modifier = Modifier.weight(1f)
            )
            Box {
                TextButton(onClick = { yearMenuExpanded = true }) {
                    Text(year.toString())
                }
                DropdownMenu(
                    expanded = yearMenuExpanded,
                    onDismissRequest = { yearMenuExpanded = false }
                ) {
                    availableYears.forEach { availableYear ->
                        DropdownMenuItem(
                            text = { Text(availableYear.toString()) },
                            onClick = {
                                onYearSelected(availableYear)
                                yearMenuExpanded = false
                            }
                        )
                    }
                }
            }
        }

        counts.forEach { (month, count) ->
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(top = 6.dp),
                horizontalArrangement = Arrangement.spacedBy(12.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(
                    text = monthNames.getOrNull(month - 1).orEmpty(),
                    modifier = Modifier.weight(1f),
                    style = MaterialTheme.typography.bodySmall
                )
                LinearProgressIndicator(
                    progress = { count.toFloat() / maxCount },
                    modifier = Modifier.weight(2f)
                )
                Text(stringResource(LLString.completionYearCount, count))
            }
        }
    }
}

@Composable
private fun StatsRow(
    title: String,
    value: String,
    icon: androidx.compose.ui.graphics.vector.ImageVector
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = 8.dp, vertical = 10.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        Icon(
            imageVector = icon,
            contentDescription = null,
            tint = MaterialTheme.colorScheme.primary
        )
        Text(title, modifier = Modifier.weight(1f), style = MaterialTheme.typography.bodyMedium)
        Text(value, style = MaterialTheme.typography.titleSmall)
    }
}

@Composable
private fun BreakdownSection(title: String, counts: Map<String, Int>) {
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = 8.dp, vertical = 4.dp)
    ) {
        Text(title, style = MaterialTheme.typography.titleSmall)
        if (counts.isEmpty()) {
            Text(
                text = stringResource(LLString.noBreakdownData),
                style = MaterialTheme.typography.bodySmall,
                modifier = Modifier.padding(top = 6.dp)
            )
            return@Column
        }

        val maxCount = counts.values.maxOrNull()?.coerceAtLeast(1) ?: 1
        counts.forEach { (label, count) ->
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(top = 6.dp),
                horizontalArrangement = Arrangement.spacedBy(12.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(
                    label,
                    modifier = Modifier.weight(1f),
                    style = MaterialTheme.typography.bodySmall
                )
                LinearProgressIndicator(
                    progress = { count.toFloat() / maxCount },
                    modifier = Modifier.weight(1f)
                )
                Text(stringResource(LLString.breakdownCount, count))
            }
        }
    }
}

private enum class GoalDialogMode {
    MODIFY,
    NEW
}

@Composable
fun StreakView(
    modifier: Modifier = Modifier,
    streakMessage: String,
) {
    Column(modifier = modifier) {
        Text(
            text = streakMessage,
            style = MaterialTheme.typography.headlineSmall
        )
    }
}

@Composable
fun ReadingProgressView(modifier: Modifier, progress: Int, goal: Int) {
    val message = if (progress >= 0 && goal > 0) {
        stringResource(LLString.readingGoalText, progress, goal)
    } else {
        stringResource(LLString.setReadingGoalMsg)
    }

    Column(modifier = modifier.fillMaxWidth()) {
        Text(message)

        Spacer(Modifier.height(4.dp))

        LinearProgressIndicator(
            progress = {
                if (progress > 0 && goal > 0) {
                    progress.toFloat() / goal
                } else {
                    0f
                }
            },
            modifier = Modifier.fillMaxWidth(),
        )
    }
}
