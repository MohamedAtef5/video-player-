package com.example.ui.components

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.CallSplit
import androidx.compose.material.icons.filled.AddToQueue
import androidx.compose.material.icons.filled.ArrowDownward
import androidx.compose.material.icons.filled.ArrowUpward
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.CheckCircleOutline
import androidx.compose.material.icons.filled.DeleteOutline
import androidx.compose.material.icons.filled.DriveFileMove
import androidx.compose.material.icons.filled.Edit
import androidx.compose.material.icons.filled.Favorite
import androidx.compose.material.icons.filled.Merge
import androidx.compose.material.icons.filled.Movie
import androidx.compose.material.icons.filled.RadioButtonUnchecked
import androidx.compose.material.icons.outlined.FavoriteBorder
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.ListItem
import androidx.compose.material3.ListItemDefaults
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.RadioButton
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.example.R
import com.example.data.repository.SeriesItem
import com.example.data.repository.SortField
import com.example.data.repository.SortOption
import com.example.data.repository.VideoItem

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun VideoActionsSheet(
    video: VideoItem,
    isFavorite: Boolean = video.isFavorite,
    isContinueWatching: Boolean = false,
    onDismiss: () -> Unit,
    onToggleFavorite: () -> Unit = {},
    onAddOrMoveToSeries: () -> Unit,
    onTreatAsMovie: () -> Unit,
    onToggleWatched: () -> Unit,
    onRemoveFromContinue: () -> Unit,
) {
    val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
    ModalBottomSheet(
        onDismissRequest = onDismiss,
        sheetState = sheetState,
        containerColor = MaterialTheme.colorScheme.surface,
    ) {
        Column(modifier = Modifier.padding(bottom = 24.dp)) {
            Text(
                text = video.title,
                style = MaterialTheme.typography.titleMedium,
                maxLines = 2,
                overflow = TextOverflow.Ellipsis,
                modifier = Modifier.padding(horizontal = 20.dp, vertical = 8.dp),
            )
            HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)

            SheetActionItem(
                icon = if (isFavorite) Icons.Filled.Favorite else Icons.Outlined.FavoriteBorder,
                label = stringResource(
                    if (isFavorite) R.string.video_remove_favorite else R.string.video_add_favorite
                ),
                onClick = {
                    onDismiss()
                    onToggleFavorite()
                },
                testTag = "action_toggle_favorite",
            )
            SheetActionItem(
                icon = if (video.isEpisode) Icons.Filled.DriveFileMove else Icons.Filled.AddToQueue,
                label = if (video.isEpisode) stringResource(R.string.video_move_to_series) else stringResource(R.string.video_add_to_series),
                onClick = {
                    onDismiss()
                    onAddOrMoveToSeries()
                },
                testTag = "action_assign_series",
            )
            if (video.isEpisode) {
                SheetActionItem(
                    icon = Icons.Filled.Movie,
                    label = stringResource(R.string.video_treat_as_movie),
                    onClick = {
                        onDismiss()
                        onTreatAsMovie()
                    },
                    testTag = "action_treat_movie",
                )
            }
            SheetActionItem(
                icon = if (video.isWatched) Icons.Filled.RadioButtonUnchecked else Icons.Filled.CheckCircleOutline,
                label = if (video.isWatched) stringResource(R.string.video_mark_unwatched) else stringResource(R.string.video_mark_watched),
                onClick = {
                    onDismiss()
                    onToggleWatched()
                },
                testTag = "action_toggle_watched",
            )
            if (isContinueWatching || video.isInProgress) {
                SheetActionItem(
                    icon = Icons.Filled.DeleteOutline,
                    label = stringResource(R.string.video_remove_continue),
                    onClick = {
                        onDismiss()
                        onRemoveFromContinue()
                    },
                    testTag = "action_remove_continue",
                )
            }
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun SeriesActionsSheet(
    series: SeriesItem,
    canMerge: Boolean,
    onDismiss: () -> Unit,
    onRename: () -> Unit,
    onMerge: () -> Unit,
    onSplit: () -> Unit,
) {
    val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
    ModalBottomSheet(
        onDismissRequest = onDismiss,
        sheetState = sheetState,
        containerColor = MaterialTheme.colorScheme.surface,
    ) {
        Column(modifier = Modifier.padding(bottom = 24.dp)) {
            Text(
                text = series.title,
                style = MaterialTheme.typography.titleMedium,
                maxLines = 2,
                overflow = TextOverflow.Ellipsis,
                modifier = Modifier.padding(horizontal = 20.dp, vertical = 8.dp),
            )
            Text(
                text = series.metadataLine,
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.padding(horizontal = 20.dp, vertical = 2.dp),
            )
            Spacer(modifier = Modifier.height(8.dp))
            HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)

            SheetActionItem(
                icon = Icons.Filled.Edit,
                label = stringResource(R.string.series_rename),
                onClick = {
                    onDismiss()
                    onRename()
                },
                testTag = "series_action_rename",
            )
            if (canMerge) {
                SheetActionItem(
                    icon = Icons.Filled.Merge,
                    label = stringResource(R.string.series_merge),
                    onClick = {
                        onDismiss()
                        onMerge()
                    },
                    testTag = "series_action_merge",
                )
            }
            SheetActionItem(
                icon = Icons.AutoMirrored.Filled.CallSplit,
                label = stringResource(R.string.series_split),
                onClick = {
                    onDismiss()
                    onSplit()
                },
                testTag = "series_action_split",
            )
        }
    }
}

@Composable
private fun SheetActionItem(
    icon: ImageVector,
    label: String,
    onClick: () -> Unit,
    testTag: String,
) {
    ListItem(
        headlineContent = {
            Text(text = label, style = MaterialTheme.typography.bodyLarge)
        },
        leadingContent = {
            Icon(
                imageVector = icon,
                contentDescription = null,
                tint = MaterialTheme.colorScheme.onSurface,
                modifier = Modifier.size(22.dp),
            )
        },
        colors = ListItemDefaults.colors(containerColor = Color.Transparent),
        modifier = Modifier
            .fillMaxWidth()
            .heightIn(min = 52.dp)
            .clickable(onClick = onClick)
            .testTag(testTag),
    )
}

@Composable
fun AssignSeriesDialog(
    video: VideoItem,
    existingSeries: List<SeriesItem>,
    onDismiss: () -> Unit,
    onConfirm: (seriesName: String, season: Int, episode: Int) -> Unit,
) {
    var seriesName by remember { mutableStateOf(video.seriesName ?: "") }
    var seasonText by remember { mutableStateOf((video.seasonNumber ?: 1).toString()) }
    var episodeText by remember { mutableStateOf((video.episodeNumber ?: 1).toString()) }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(text = if (video.isEpisode) "Move to series" else "Add to series") },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                OutlinedTextField(
                    value = seriesName,
                    onValueChange = { seriesName = it },
                    label = { Text("Series name") },
                    singleLine = true,
                    shape = RoundedCornerShape(12.dp),
                    modifier = Modifier.fillMaxWidth().testTag("assign_series_name_input"),
                )
                Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                    OutlinedTextField(
                        value = seasonText,
                        onValueChange = { seasonText = it.filter(Char::isDigit).take(2) },
                        label = { Text("Season") },
                        singleLine = true,
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                        shape = RoundedCornerShape(12.dp),
                        modifier = Modifier.weight(1f),
                    )
                    OutlinedTextField(
                        value = episodeText,
                        onValueChange = { episodeText = it.filter(Char::isDigit).take(3) },
                        label = { Text("Episode") },
                        singleLine = true,
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                        shape = RoundedCornerShape(12.dp),
                        modifier = Modifier.weight(1f),
                    )
                }
                if (existingSeries.isNotEmpty()) {
                    Text(
                        text = "Existing series",
                        style = MaterialTheme.typography.labelMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                    LazyColumn(modifier = Modifier.heightIn(max = 160.dp)) {
                        items(existingSeries, key = { it.seriesKey }) { s ->
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .heightIn(min = 48.dp)
                                    .clickable {
                                        seriesName = s.title
                                        val nextEp = (s.allEpisodes.maxOfOrNull { it.episodeNumber ?: 0 } ?: 0) + 1
                                        episodeText = nextEp.toString()
                                    }
                                    .padding(horizontal = 4.dp),
                            ) {
                                Text(
                                    text = s.title,
                                    style = MaterialTheme.typography.bodyMedium,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis,
                                    modifier = Modifier.weight(1f),
                                )
                                Text(
                                    text = "${s.totalEpisodes} ep",
                                    style = MaterialTheme.typography.labelSmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                )
                            }
                        }
                    }
                }
            }
        },
        confirmButton = {
            TextButton(
                onClick = {
                    val trimmed = seriesName.trim()
                    if (trimmed.isNotEmpty()) {
                        onConfirm(
                            trimmed,
                            seasonText.toIntOrNull()?.coerceAtLeast(1) ?: 1,
                            episodeText.toIntOrNull()?.coerceAtLeast(1) ?: 1,
                        )
                    }
                },
                enabled = seriesName.isNotBlank(),
                modifier = Modifier.testTag("assign_series_confirm"),
            ) {
                Text(stringResource(R.string.action_save))
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) {
                Text(stringResource(R.string.action_cancel))
            }
        },
    )
}

@Composable
fun RenameSeriesDialog(
    series: SeriesItem,
    onDismiss: () -> Unit,
    onConfirm: (String) -> Unit,
) {
    var name by remember { mutableStateOf(series.title) }
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(stringResource(R.string.series_rename)) },
        text = {
            OutlinedTextField(
                value = name,
                onValueChange = { name = it },
                label = { Text("New series name") },
                singleLine = true,
                shape = RoundedCornerShape(12.dp),
                modifier = Modifier.fillMaxWidth().testTag("rename_series_input"),
            )
        },
        confirmButton = {
            TextButton(
                onClick = { if (name.isNotBlank()) onConfirm(name.trim()) },
                enabled = name.isNotBlank(),
                modifier = Modifier.testTag("rename_series_confirm"),
            ) {
                Text(stringResource(R.string.action_save))
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) {
                Text(stringResource(R.string.action_cancel))
            }
        },
    )
}

@Composable
fun MergeSeriesDialog(
    source: SeriesItem,
    candidates: List<SeriesItem>,
    onDismiss: () -> Unit,
    onSelectTarget: (SeriesItem) -> Unit,
) {
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("Merge \"${source.title}\" into") },
        text = {
            LazyColumn(modifier = Modifier.heightIn(max = 280.dp)) {
                items(candidates, key = { it.seriesKey }) { target ->
                    ListItem(
                        headlineContent = { Text(target.title, maxLines = 1, overflow = TextOverflow.Ellipsis) },
                        supportingContent = { Text(target.metadataLine) },
                        colors = ListItemDefaults.colors(containerColor = Color.Transparent),
                        modifier = Modifier
                            .fillMaxWidth()
                            .clickable { onSelectTarget(target) },
                    )
                }
            }
        },
        confirmButton = {},
        dismissButton = {
            TextButton(onClick = onDismiss) {
                Text(stringResource(R.string.action_cancel))
            }
        },
    )
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun SortBottomSheet(
    currentSort: SortOption,
    onDismiss: () -> Unit,
    onSelectSort: (SortOption) -> Unit,
) {
    val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
    ModalBottomSheet(
        onDismissRequest = onDismiss,
        sheetState = sheetState,
        containerColor = MaterialTheme.colorScheme.surface,
    ) {
        Column(modifier = Modifier.padding(bottom = 24.dp)) {
            Text(
                text = stringResource(R.string.sort_title),
                style = MaterialTheme.typography.titleLarge,
                modifier = Modifier.padding(horizontal = 20.dp, vertical = 10.dp),
            )
            SortField.entries.forEach { field ->
                val selected = currentSort.field == field
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    modifier = Modifier
                        .fillMaxWidth()
                        .heightIn(min = 52.dp)
                        .clickable {
                            onSelectSort(currentSort.copy(field = field))
                            onDismiss()
                        }
                        .padding(horizontal = 20.dp),
                ) {
                    RadioButton(selected = selected, onClick = null)
                    Text(
                        text = field.label,
                        style = MaterialTheme.typography.bodyLarge,
                        fontWeight = if (selected) FontWeight.SemiBold else FontWeight.Normal,
                        modifier = Modifier.padding(start = 12.dp).weight(1f),
                    )
                    if (selected) {
                        Icon(
                            imageVector = Icons.Filled.Check,
                            contentDescription = null,
                            tint = MaterialTheme.colorScheme.primary,
                            modifier = Modifier.size(18.dp),
                        )
                    }
                }
            }
            HorizontalDivider(
                modifier = Modifier.padding(vertical = 8.dp),
                color = MaterialTheme.colorScheme.outlineVariant,
            )
            Row(
                verticalAlignment = Alignment.CenterVertically,
                modifier = Modifier
                    .fillMaxWidth()
                    .heightIn(min = 52.dp)
                    .clickable {
                        onSelectSort(currentSort.copy(ascending = !currentSort.ascending))
                        onDismiss()
                    }
                    .padding(horizontal = 20.dp),
            ) {
                Icon(
                    imageVector = if (currentSort.ascending) Icons.Filled.ArrowUpward else Icons.Filled.ArrowDownward,
                    contentDescription = null,
                    tint = MaterialTheme.colorScheme.primary,
                    modifier = Modifier.size(20.dp),
                )
                Text(
                    text = if (currentSort.ascending) stringResource(R.string.sort_ascending) else stringResource(R.string.sort_descending),
                    style = MaterialTheme.typography.bodyLarge,
                    modifier = Modifier.padding(start = 14.dp),
                )
            }
        }
    }
}
