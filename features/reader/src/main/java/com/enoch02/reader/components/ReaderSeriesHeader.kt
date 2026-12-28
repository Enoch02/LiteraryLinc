package com.enoch02.reader.components

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.ExpandLess
import androidx.compose.material.icons.rounded.ExpandMore
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material3.Card
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.Icon
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.dp
import coil.compose.AsyncImage
import com.enoch02.database.model.LLDocument
import com.enoch02.resources.LLString
import com.enoch02.series.SeriesGroup
import com.enoch02.series.SeriesProgress

@Composable
fun ReaderSeriesHeader(
    group: SeriesGroup<LLDocument>,
    coverPath: String?,
    expanded: Boolean,
    onToggle: () -> Unit,
    onResume: (() -> Unit)?,
    modifier: Modifier = Modifier
) {
    Card(
        modifier = modifier
            .fillMaxWidth()
            .clickable(onClick = onToggle)
    ) {
        Row(
            modifier = Modifier.padding(12.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            AsyncImage(
                model = coverPath,
                contentDescription = null,
                contentScale = ContentScale.Crop,
                modifier = Modifier
                    .size(width = 48.dp, height = 68.dp)
                    .clip(RoundedCornerShape(4.dp))
            )
            Spacer(modifier = Modifier.width(12.dp))
            Column(modifier = Modifier.weight(1f)) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(
                        text = group.name,
                        style = MaterialTheme.typography.titleMedium,
                        maxLines = 2,
                        overflow = TextOverflow.Ellipsis,
                        modifier = Modifier.weight(1f)
                    )

                    Icon(
                        imageVector = if (expanded) {
                            Icons.Rounded.ExpandLess
                        } else {
                            Icons.Rounded.ExpandMore
                        },
                        contentDescription = stringResource(
                            if (expanded) {
                                LLString.collapseSeriesGroup
                            } else {
                                LLString.expandSeriesGroup
                            }
                        )
                    )
                }

                Spacer(modifier = Modifier.height(4.dp))

                LinearProgressIndicator(
                    progress = { group.progress.fraction },
                    modifier = Modifier.fillMaxWidth()
                )

                Spacer(modifier = Modifier.height(4.dp))

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(
                        text = stringResource(
                            LLString.seriesCompletedItems,
                            group.progress.completedItems,
                            group.progress.totalItems
                        ),
                        style = MaterialTheme.typography.labelSmall,
                        modifier = Modifier.weight(1f)
                    )

                    if (onResume != null) {
                        FilledTonalButton(onClick = onResume) {
                            Icon(
                                imageVector = Icons.Rounded.PlayArrow,
                                contentDescription = null,
                                modifier = Modifier.size(18.dp)
                            )

                            Spacer(modifier = Modifier.width(4.dp))

                            Text(text = stringResource(LLString.resumeSeries))
                        }
                    }
                }
            }
        }
    }
}

@Preview
@Composable
private fun Preview() {
    Column {
        ReaderSeriesHeader(
            group = SeriesGroup(
                normalizedName = "My Special Series",
                name = "My Special Series",
                items = emptyList(),
                progress = SeriesProgress(5, 100)
            ),
            coverPath = "",
            expanded = false,
            onToggle = { },
            onResume = { }
        )

        Spacer(modifier = Modifier.height(4.dp))

        ReaderSeriesHeader(
            group = SeriesGroup(
                normalizedName = "My Other Special Series",
                name = "My Other Special Series",
                items = emptyList(),
                progress = SeriesProgress(100, 100)
            ),
            coverPath = "",
            expanded = false,
            onToggle = { },
            onResume = { }
        )
    }
}
