package com.example.ui.screens

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.GridItemSpan
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.Sort
import androidx.compose.material.icons.filled.AccountTree
import androidx.compose.material.icons.filled.FilterListOff
import androidx.compose.material.icons.filled.PermMedia
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material.icons.filled.Search
import androidx.compose.material.icons.filled.Settings
import androidx.compose.material.icons.filled.VideoLibrary
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilterChipDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.pulltorefresh.PullToRefreshBox
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import com.example.R
import com.example.data.repository.FolderItem
import com.example.data.repository.LibraryFilter
import com.example.data.repository.LibraryGridItem
import com.example.data.repository.SeriesItem
import com.example.data.repository.VideoAccessState
import com.example.data.repository.VideoItem
import com.example.data.scanner.ScanProgress
import com.example.ui.components.ContinueWatchingCard
import com.example.ui.components.FolderGridCard
import com.example.ui.components.MovieGridCard
import com.example.ui.components.SeriesGridCard

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun HomeScreen(
    accessState: VideoAccessState,
    activeFilter: LibraryFilter,
    scanProgress: ScanProgress,
    isRefreshing: Boolean,
    totalVisibleVideos: Int,
    rawTotalVideos: Int,
    rawMediaStoreCount: Int?,
    folderVideosCount: Int,
    lastException: String?,
    gridItems: List<LibraryGridItem>,
    continueWatching: List<VideoItem>,
    folders: List<FolderItem>,
    bottomContentPadding: PaddingValues,
    onSelectFilter: (LibraryFilter) -> Unit,
    onOpenSearch: () -> Unit,
    onOpenSort: () -> Unit,
    onOpenSettings: () -> Unit,
    onOpenGrouping: () -> Unit,
    onAddFolder: () -> Unit,
    onRefresh: () -> Unit,
    onAllowAllVideos: () -> Unit,
    onAllowAccess: () -> Unit = onAllowAllVideos,
    onPlayVideo: (VideoItem, List<VideoItem>) -> Unit,
    onOpenSeries: (SeriesItem) -> Unit,
    onOpenFolder: (FolderItem) -> Unit,
    onVideoLongClick: (VideoItem, Boolean) -> Unit,
    onSeriesLongClick: (SeriesItem) -> Unit,
    modifier: Modifier = Modifier,
) {
    Column(modifier = modifier.fillMaxSize()) {
        // Cinematic top bar
        Row(
            verticalAlignment = Alignment.CenterVertically,
            modifier = Modifier
                .fillMaxWidth()
                .padding(start = 16.dp, end = 8.dp, top = 10.dp, bottom = 6.dp),
        ) {
            Box(
                contentAlignment = Alignment.Center,
                modifier = Modifier
                    .size(30.dp)
                    .clip(RoundedCornerShape(8.dp))
                    .background(MaterialTheme.colorScheme.primary),
            ) {
                Icon(
                    imageVector = Icons.Filled.PlayArrow,
                    contentDescription = null,
                    tint = Color.White,
                    modifier = Modifier.size(20.dp),
                )
            }
            Spacer(modifier = Modifier.width(10.dp))
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = stringResource(R.string.app_name),
                    style = MaterialTheme.typography.headlineSmall,
                    color = MaterialTheme.colorScheme.onBackground,
                    fontWeight = FontWeight.Bold,
                )
                val countSubtitle = when {
                    scanProgress.isScanning -> {
                        if (scanProgress.lastRawRowCount > 0) {
                            "Scanning… ${scanProgress.scannedCount} / ${scanProgress.lastRawRowCount} videos"
                        } else {
                            "Scanning device storage…"
                        }
                    }
                    scanProgress.hasCompletedInitialScan || rawTotalVideos > 0 || rawMediaStoreCount != null || folderVideosCount > 0 -> {
                        val msText = rawMediaStoreCount?.toString() ?: "err"
                        "$totalVisibleVideos shown • MediaStore raw: $msText • Folders: $folderVideosCount"
                    }
                    else -> null
                }
                if (countSubtitle != null) {
                    Text(
                        text = countSubtitle,
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.testTag("home_video_count"),
                    )
                }
            }
            IconButton(
                onClick = onRefresh,
                modifier = Modifier.testTag("home_rescan_button"),
            ) {
                Icon(
                    imageVector = Icons.Filled.Refresh,
                    contentDescription = stringResource(R.string.rescan_button),
                    tint = MaterialTheme.colorScheme.onBackground,
                )
            }
            IconButton(
                onClick = onOpenSearch,
                modifier = Modifier.testTag("home_search_button"),
            ) {
                Icon(
                    imageVector = Icons.Filled.Search,
                    contentDescription = stringResource(R.string.cd_search),
                    tint = MaterialTheme.colorScheme.onBackground,
                )
            }
            IconButton(
                onClick = onOpenSort,
                modifier = Modifier.testTag("home_sort_button"),
            ) {
                Icon(
                    imageVector = Icons.AutoMirrored.Filled.Sort,
                    contentDescription = stringResource(R.string.cd_sort),
                    tint = MaterialTheme.colorScheme.onBackground,
                )
            }
        }

        // Scrollable filter chips with crimson selected accent
        LazyRow(
            contentPadding = PaddingValues(horizontal = 16.dp, vertical = 6.dp),
            horizontalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            items(LibraryFilter.entries, key = { it.name }) { filter ->
                val selected = activeFilter == filter
                FilterChip(
                    selected = selected,
                    onClick = { onSelectFilter(filter) },
                    label = {
                        Text(
                            text = filter.label,
                            style = MaterialTheme.typography.labelLarge,
                            fontWeight = if (selected) FontWeight.Bold else FontWeight.Medium,
                        )
                    },
                    shape = RoundedCornerShape(8.dp),
                    colors = FilterChipDefaults.filterChipColors(
                        containerColor = MaterialTheme.colorScheme.surfaceContainerHigh,
                        labelColor = MaterialTheme.colorScheme.onBackground,
                        selectedContainerColor = MaterialTheme.colorScheme.onBackground,
                        selectedLabelColor = MaterialTheme.colorScheme.background,
                    ),
                    border = null,
                    modifier = Modifier.testTag("filter_chip_${filter.name.lowercase()}"),
                )
            }
        }

        // Android 14 partial access banner with prominent "Allow all videos" button
        AnimatedVisibility(visible = accessState == VideoAccessState.PARTIAL) {
            Surface(
                color = MaterialTheme.colorScheme.primaryContainer,
                shape = RoundedCornerShape(12.dp),
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 16.dp, vertical = 4.dp)
                    .testTag("partial_access_banner"),
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    modifier = Modifier.padding(start = 14.dp, end = 6.dp, top = 6.dp, bottom = 6.dp),
                ) {
                    Icon(
                        imageVector = Icons.Filled.PermMedia,
                        contentDescription = null,
                        tint = MaterialTheme.colorScheme.onPrimaryContainer,
                        modifier = Modifier.size(18.dp),
                    )
                    Text(
                        text = stringResource(R.string.permission_partial_banner),
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onPrimaryContainer,
                        modifier = Modifier
                            .weight(1f)
                            .padding(horizontal = 10.dp),
                    )
                    TextButton(
                        onClick = onAllowAllVideos,
                        modifier = Modifier.testTag("allow_all_videos_button"),
                    ) {
                        Text(
                            text = stringResource(R.string.permission_allow_all),
                            fontWeight = FontWeight.Bold,
                            color = MaterialTheme.colorScheme.primary,
                        )
                    }
                }
            }
        }

        // Show last MediaStore / folder exception visibly instead of failing silently
        AnimatedVisibility(visible = !lastException.isNullOrBlank()) {
            Surface(
                color = MaterialTheme.colorScheme.errorContainer,
                shape = RoundedCornerShape(10.dp),
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 16.dp, vertical = 4.dp)
                    .testTag("home_exception_banner"),
            ) {
                Text(
                    text = "Scan error: $lastException",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onErrorContainer,
                    maxLines = 3,
                    modifier = Modifier.padding(horizontal = 12.dp, vertical = 8.dp),
                )
            }
        }

        // Scan progress indicator showing exact count
        AnimatedVisibility(visible = scanProgress.isScanning) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 16.dp, vertical = 4.dp),
            ) {
                if (scanProgress.totalCount > 0) {
                    LinearProgressIndicator(
                        progress = { scanProgress.fraction },
                        color = MaterialTheme.colorScheme.primary,
                        trackColor = MaterialTheme.colorScheme.surfaceVariant,
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(3.dp)
                            .clip(RoundedCornerShape(2.dp)),
                    )
                } else {
                    LinearProgressIndicator(
                        color = MaterialTheme.colorScheme.primary,
                        trackColor = MaterialTheme.colorScheme.surfaceVariant,
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(3.dp)
                            .clip(RoundedCornerShape(2.dp)),
                    )
                }
            }
        }

        PullToRefreshBox(
            isRefreshing = isRefreshing,
            onRefresh = onRefresh,
            modifier = Modifier.weight(1f),
        ) {
            val isEmpty = when (activeFilter) {
                LibraryFilter.FOLDERS -> folders.isEmpty()
                else -> gridItems.isEmpty() && !(activeFilter == LibraryFilter.ALL && continueWatching.isNotEmpty())
            }

            if (isEmpty && !scanProgress.isScanning) {
                EmptyLibraryState(
                    accessState = accessState,
                    activeFilter = activeFilter,
                    rawTotalVideos = rawTotalVideos,
                    onAllowAllVideos = onAllowAllVideos,
                    onAllowAccess = onAllowAccess,
                    onAddFolder = onAddFolder,
                    onOpenSettings = onOpenSettings,
                    onOpenGrouping = onOpenGrouping,
                    onRefresh = onRefresh,
                )
            } else {
                BoxWithConstraints(modifier = Modifier.fillMaxSize()) {
                    val columns = when {
                        maxWidth >= 960.dp -> 5
                        maxWidth >= 600.dp -> 4
                        else -> 2
                    }

                    LazyVerticalGrid(
                        columns = GridCells.Fixed(columns),
                        contentPadding = PaddingValues(
                            start = 16.dp,
                            end = 16.dp,
                            top = 8.dp,
                            bottom = bottomContentPadding.calculateBottomPadding() + 24.dp,
                        ),
                        horizontalArrangement = Arrangement.spacedBy(12.dp),
                        verticalArrangement = Arrangement.spacedBy(16.dp),
                        modifier = Modifier
                            .fillMaxSize()
                            .testTag("library_grid"),
                    ) {
                        if (activeFilter == LibraryFilter.ALL && continueWatching.isNotEmpty()) {
                            item(span = { GridItemSpan(maxLineSpan) }, key = "section_continue") {
                                Column(modifier = Modifier.fillMaxWidth()) {
                                    Text(
                                        text = stringResource(R.string.section_continue_watching),
                                        style = MaterialTheme.typography.titleMedium,
                                        color = MaterialTheme.colorScheme.onBackground,
                                        fontWeight = FontWeight.Bold,
                                    )
                                    Spacer(modifier = Modifier.height(10.dp))
                                    LazyRow(
                                        horizontalArrangement = Arrangement.spacedBy(12.dp),
                                        modifier = Modifier.fillMaxWidth(),
                                    ) {
                                        items(continueWatching, key = { "cw_${it.id}" }) { vid ->
                                            ContinueWatchingCard(
                                                video = vid,
                                                onClick = { onPlayVideo(vid, continueWatching) },
                                                onLongClick = { onVideoLongClick(vid, true) },
                                            )
                                        }
                                    }
                                    Spacer(modifier = Modifier.height(18.dp))
                                    Text(
                                        text = stringResource(R.string.section_library),
                                        style = MaterialTheme.typography.titleMedium,
                                        color = MaterialTheme.colorScheme.onBackground,
                                        fontWeight = FontWeight.Bold,
                                    )
                                }
                            }
                        }

                        if (activeFilter == LibraryFilter.FOLDERS) {
                            items(folders, key = { "folder_${it.folderPath}" }) { folder ->
                                FolderGridCard(
                                    folder = folder,
                                    onClick = { onOpenFolder(folder) },
                                )
                            }
                        } else {
                            items(
                                items = gridItems,
                                key = { it.stableKey },
                            ) { item ->
                                when (item) {
                                    is LibraryGridItem.MovieCard -> {
                                        val isContinue = activeFilter == LibraryFilter.CONTINUE_WATCHING
                                        MovieGridCard(
                                            video = item.video,
                                            onClick = {
                                                val queue = gridItems
                                                    .filterIsInstance<LibraryGridItem.MovieCard>()
                                                    .map { it.video }
                                                onPlayVideo(item.video, queue)
                                            },
                                            onLongClick = { onVideoLongClick(item.video, isContinue) },
                                        )
                                    }
                                    is LibraryGridItem.SeriesCard -> {
                                        SeriesGridCard(
                                            series = item.series,
                                            onClick = { onOpenSeries(item.series) },
                                            onLongClick = { onSeriesLongClick(item.series) },
                                        )
                                    }
                                }
                            }
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun EmptyLibraryState(
    accessState: VideoAccessState,
    activeFilter: LibraryFilter,
    rawTotalVideos: Int,
    onAllowAllVideos: () -> Unit,
    onAllowAccess: () -> Unit,
    onAddFolder: () -> Unit,
    onOpenSettings: () -> Unit,
    onOpenGrouping: () -> Unit,
    onRefresh: () -> Unit,
) {
    val isDenied = accessState == VideoAccessState.DENIED && rawTotalVideos == 0
    val isPartial = accessState == VideoAccessState.PARTIAL
    val isEmptySeries = activeFilter == LibraryFilter.SERIES && rawTotalVideos > 0
    val isFiltered = rawTotalVideos > 0 && !isEmptySeries

    Column(
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.Center,
        modifier = Modifier
            .fillMaxSize()
            .padding(32.dp)
            .testTag("empty_library_state"),
    ) {
        Box(
            contentAlignment = Alignment.Center,
            modifier = Modifier
                .size(72.dp)
                .clip(CircleShape)
                .background(MaterialTheme.colorScheme.surfaceContainerHigh),
        ) {
            Icon(
                imageVector = when {
                    isEmptySeries -> Icons.Filled.AccountTree
                    isPartial -> Icons.Filled.PermMedia
                    isFiltered -> Icons.Filled.FilterListOff
                    else -> Icons.Filled.VideoLibrary
                },
                contentDescription = null,
                tint = if (isPartial || isEmptySeries || isDenied) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.size(34.dp),
            )
        }
        Spacer(modifier = Modifier.height(16.dp))
        Text(
            text = when {
                isEmptySeries -> "No series matched yet"
                isFiltered -> stringResource(R.string.empty_filtered_title)
                isPartial -> stringResource(R.string.empty_partial_title)
                isDenied -> stringResource(R.string.empty_permission_title)
                else -> stringResource(R.string.empty_library_title)
            },
            style = MaterialTheme.typography.titleLarge,
            color = MaterialTheme.colorScheme.onBackground,
            textAlign = TextAlign.Center,
        )
        Spacer(modifier = Modifier.height(8.dp))
        Text(
            text = when {
                isEmptySeries -> "None of your $rawTotalVideos videos matched an episode pattern like S01E02, 1x02, EP02, or \" - 02 - \". Open Grouping to see every file."
                isFiltered -> stringResource(R.string.empty_filtered_subtitle, rawTotalVideos)
                isPartial -> stringResource(R.string.empty_partial_subtitle)
                isDenied -> stringResource(R.string.empty_permission_subtitle)
                else -> stringResource(R.string.empty_library_subtitle)
            },
            style = MaterialTheme.typography.bodyMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            textAlign = TextAlign.Center,
        )
        Spacer(modifier = Modifier.height(20.dp))

        if (isDenied) {
            Button(
                onClick = onAllowAccess,
                colors = ButtonDefaults.buttonColors(containerColor = MaterialTheme.colorScheme.primary, contentColor = Color.White),
                shape = RoundedCornerShape(12.dp),
                modifier = Modifier.testTag("empty_allow_access_button"),
            ) {
                Text(stringResource(R.string.permission_grant))
            }
            Spacer(modifier = Modifier.height(8.dp))
        }

        if (isEmptySeries) {
            Button(
                onClick = onOpenGrouping,
                colors = ButtonDefaults.buttonColors(containerColor = MaterialTheme.colorScheme.primary),
                shape = RoundedCornerShape(12.dp),
                modifier = Modifier.testTag("empty_open_grouping_button"),
            ) {
                Icon(
                    imageVector = Icons.Filled.AccountTree,
                    contentDescription = null,
                    modifier = Modifier.size(18.dp),
                )
                Text(
                    text = stringResource(R.string.grouping_title),
                    modifier = Modifier.padding(start = 8.dp),
                )
            }
            Spacer(modifier = Modifier.height(8.dp))
        }

        if (isPartial) {
            Button(
                onClick = onAllowAllVideos,
                colors = ButtonDefaults.buttonColors(containerColor = MaterialTheme.colorScheme.primary),
                shape = RoundedCornerShape(12.dp),
                modifier = Modifier.testTag("empty_allow_all_button"),
            ) {
                Text(stringResource(R.string.permission_allow_all))
            }
            Spacer(modifier = Modifier.height(8.dp))
        }

        if (isFiltered) {
            Button(
                onClick = onOpenSettings,
                shape = RoundedCornerShape(12.dp),
                modifier = Modifier.testTag("empty_open_filters_button"),
            ) {
                Icon(
                    imageVector = Icons.Filled.Settings,
                    contentDescription = null,
                    modifier = Modifier.size(18.dp),
                )
                Text(
                    text = stringResource(R.string.settings_title),
                    modifier = Modifier.padding(start = 8.dp),
                )
            }
            Spacer(modifier = Modifier.height(8.dp))
        }

        Button(
            onClick = onAddFolder,
            colors = ButtonDefaults.buttonColors(
                containerColor = if (!isPartial && !isFiltered) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.surfaceVariant,
                contentColor = if (!isPartial && !isFiltered) Color.White else MaterialTheme.colorScheme.onSurface,
            ),
            shape = RoundedCornerShape(12.dp),
            modifier = Modifier.testTag("empty_add_folder_button"),
        ) {
            Text("Add folder")
        }
        Spacer(modifier = Modifier.height(8.dp))
        OutlinedButton(
            onClick = onRefresh,
            shape = RoundedCornerShape(12.dp),
            modifier = Modifier.testTag("empty_rescan_button"),
        ) {
            Icon(
                imageVector = Icons.Filled.Refresh,
                contentDescription = null,
                modifier = Modifier.size(18.dp),
            )
            Text(
                text = stringResource(R.string.rescan_button),
                modifier = Modifier.padding(start = 8.dp),
            )
        }
    }
}
