package com.example.ui.screens

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.background
import androidx.compose.foundation.combinedClickable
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
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.MoreVert
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilterChipDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import coil.compose.AsyncImage
import coil.request.ImageRequest
import coil.request.videoFrameMillis
import com.example.R
import com.example.data.parser.FormatUtils
import com.example.data.repository.SeriesItem
import com.example.data.repository.VideoItem
import com.example.ui.components.VideoThumbnail
import com.example.ui.theme.CineWatchedGreen

@Composable
fun SeriesDetailScreen(
    series: SeriesItem,
    currentPlayingId: Long?,
    isMiniPlayerActive: Boolean,
    bottomContentPadding: PaddingValues,
    onBack: () -> Unit,
    onPlayEpisode: (VideoItem, List<VideoItem>) -> Unit,
    onEpisodeMoreClick: (VideoItem) -> Unit,
    onSeriesMoreClick: (SeriesItem) -> Unit,
    onToggleFavorite: (VideoItem) -> Unit = {},
    miniPlayerSlot: (@Composable () -> Unit)? = null,
    modifier: Modifier = Modifier,
) {
    BackHandler(onBack = onBack)

    var selectedSeason by remember(series.seriesKey) {
        mutableIntStateOf(series.nextEpisodeToPlay.seasonNumber ?: series.seasons.firstOrNull()?.seasonNumber ?: 1)
    }
    val activeSeasonGroup = remember(series, selectedSeason) {
        series.seasons.firstOrNull { it.seasonNumber == selectedSeason } ?: series.seasons.firstOrNull()
    }
    val visibleEpisodes = activeSeasonGroup?.episodes.orEmpty()
    val allEpisodesQueue = remember(series) { series.allEpisodes }

    Column(modifier = modifier.fillMaxSize()) {
        // When mini player is up, dock it directly above the browsable episode list!
        if (isMiniPlayerActive && miniPlayerSlot != null) {
            miniPlayerSlot()
        }

        BoxWithConstraints(modifier = Modifier.weight(1f).fillMaxWidth()) {
            val isWide = maxWidth >= 600.dp
            val columns = if (maxWidth >= 960.dp) 4 else if (isWide) 2 else 1

            LazyVerticalGrid(
                columns = GridCells.Fixed(columns),
                contentPadding = PaddingValues(
                    bottom = bottomContentPadding.calculateBottomPadding() + 28.dp,
                ),
                horizontalArrangement = Arrangement.spacedBy(12.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp),
                modifier = Modifier
                    .fillMaxSize()
                    .testTag("series_detail_list"),
            ) {
                // Cinematic backdrop header from latest episode
                if (!isMiniPlayerActive) {
                    item(span = { GridItemSpan(maxLineSpan) }, key = "series_header") {
                        SeriesBackdropHeader(
                            series = series,
                            onBack = onBack,
                            onMoreClick = { onSeriesMoreClick(series) },
                            onPlayNext = { onPlayEpisode(series.nextEpisodeToPlay, allEpisodesQueue) },
                        )
                    }
                } else {
                    item(span = { GridItemSpan(maxLineSpan) }, key = "series_compact_header") {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(horizontal = 8.dp, vertical = 8.dp),
                        ) {
                            IconButton(onClick = onBack) {
                                Icon(
                                    imageVector = Icons.AutoMirrored.Filled.ArrowBack,
                                    contentDescription = stringResource(R.string.cd_back),
                                )
                            }
                            Column(modifier = Modifier.weight(1f).padding(horizontal = 4.dp)) {
                                Text(
                                    text = series.title,
                                    style = MaterialTheme.typography.titleMedium,
                                    fontWeight = FontWeight.Bold,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis,
                                )
                                Text(
                                    text = series.metadataLine,
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                    maxLines = 1,
                                )
                            }
                            IconButton(onClick = { onSeriesMoreClick(series) }) {
                                Icon(
                                    imageVector = Icons.Filled.MoreVert,
                                    contentDescription = stringResource(R.string.cd_more_options),
                                )
                            }
                        }
                    }
                }

                // Season selector chips when > 1 season
                if (series.seasons.size > 1) {
                    item(span = { GridItemSpan(maxLineSpan) }, key = "season_chips") {
                        LazyRow(
                            contentPadding = PaddingValues(horizontal = 16.dp, vertical = 8.dp),
                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                        ) {
                            items(series.seasons, key = { "season_${it.seasonNumber}" }) { group ->
                                val selected = activeSeasonGroup?.seasonNumber == group.seasonNumber
                                FilterChip(
                                    selected = selected,
                                    onClick = { selectedSeason = group.seasonNumber },
                                    label = {
                                        Text(
                                            text = "Season ${group.seasonNumber}",
                                            style = MaterialTheme.typography.labelLarge,
                                        )
                                    },
                                    shape = RoundedCornerShape(8.dp),
                                    colors = FilterChipDefaults.filterChipColors(
                                        containerColor = MaterialTheme.colorScheme.surfaceVariant,
                                        labelColor = MaterialTheme.colorScheme.onSurface,
                                        selectedContainerColor = MaterialTheme.colorScheme.primary,
                                        selectedLabelColor = MaterialTheme.colorScheme.onPrimary,
                                    ),
                                    border = null,
                                )
                            }
                        }
                    }
                }

                items(
                    items = visibleEpisodes,
                    key = { "ep_${it.id}" },
                ) { ep ->
                    EpisodeRow(
                        episode = ep,
                        isPlayingNow = currentPlayingId == ep.id,
                        onClick = { onPlayEpisode(ep, allEpisodesQueue) },
                        onLongClick = { onEpisodeMoreClick(ep) },
                        onMoreClick = { onEpisodeMoreClick(ep) },
                        onToggleFavorite = { onToggleFavorite(ep) },
                        modifier = Modifier.padding(horizontal = 16.dp),
                    )
                }
            }
        }
    }
}

@Composable
private fun SeriesBackdropHeader(
    series: SeriesItem,
    onBack: () -> Unit,
    onMoreClick: () -> Unit,
    onPlayNext: () -> Unit,
) {
    val context = LocalContext.current
    val nextEp = series.nextEpisodeToPlay
    val playLabel = remember(series) {
        when {
            series.isFullyWatched -> "Watch again"
            series.watchedEpisodes == 0 && nextEp.positionMs < 3_000L -> "Play"
            else -> "Resume"
        }
    }

    Box(
        modifier = Modifier
            .fillMaxWidth()
            .height(272.dp)
            .background(MaterialTheme.colorScheme.surfaceVariant),
    ) {
        AsyncImage(
            model = ImageRequest.Builder(context)
                .data(series.latestEpisode.contentUri)
                .size(960, 540)
                .videoFrameMillis(5_000L)
                .crossfade(200)
                .build(),
            contentDescription = stringResource(R.string.cd_series_backdrop),
            contentScale = ContentScale.Crop,
            modifier = Modifier.fillMaxSize(),
        )
        Box(
            modifier = Modifier
                .fillMaxSize()
                .background(
                    Brush.verticalGradient(
                        colors = listOf(
                            Color.Black.copy(alpha = 0.55f),
                            Color.Black.copy(alpha = 0.25f),
                            MaterialTheme.colorScheme.background.copy(alpha = 0.90f),
                            MaterialTheme.colorScheme.background,
                        )
                    )
                ),
        )

        // Top controls
        Row(
            verticalAlignment = Alignment.CenterVertically,
            modifier = Modifier
                .fillMaxWidth()
                .align(Alignment.TopCenter)
                .padding(horizontal = 8.dp, vertical = 8.dp),
        ) {
            IconButton(
                onClick = onBack,
                modifier = Modifier.testTag("series_back_button"),
            ) {
                Icon(
                    imageVector = Icons.AutoMirrored.Filled.ArrowBack,
                    contentDescription = stringResource(R.string.cd_back),
                    tint = Color.White,
                )
            }
            Spacer(modifier = Modifier.weight(1f))
            IconButton(
                onClick = onMoreClick,
                modifier = Modifier.testTag("series_more_button"),
            ) {
                Icon(
                    imageVector = Icons.Filled.MoreVert,
                    contentDescription = stringResource(R.string.cd_more_options),
                    tint = Color.White,
                )
            }
        }

        // Series details at bottom of backdrop
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .align(Alignment.BottomStart)
                .padding(horizontal = 16.dp, vertical = 12.dp),
        ) {
            Text(
                text = series.title,
                style = MaterialTheme.typography.headlineMedium,
                color = MaterialTheme.colorScheme.onBackground,
                fontWeight = FontWeight.Bold,
                maxLines = 2,
                overflow = TextOverflow.Ellipsis,
            )
            Spacer(modifier = Modifier.height(4.dp))
            Text(
                text = series.metadataLine,
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
            Spacer(modifier = Modifier.height(10.dp))
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(10.dp),
            ) {
                LinearProgressIndicator(
                    progress = { series.overallProgress },
                    color = MaterialTheme.colorScheme.primary,
                    trackColor = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.16f),
                    modifier = Modifier
                        .weight(1f)
                        .height(4.dp)
                        .clip(RoundedCornerShape(2.dp)),
                )
                Text(
                    text = FormatUtils.formatPercent(series.overallProgress),
                    style = MaterialTheme.typography.labelMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
            Spacer(modifier = Modifier.height(14.dp))
            Button(
                onClick = onPlayNext,
                shape = RoundedCornerShape(12.dp),
                colors = ButtonDefaults.buttonColors(
                    containerColor = MaterialTheme.colorScheme.primary,
                    contentColor = MaterialTheme.colorScheme.onPrimary,
                ),
                modifier = Modifier
                    .fillMaxWidth()
                    .height(48.dp)
                    .testTag("series_play_next_button"),
            ) {
                Icon(
                    imageVector = Icons.Filled.PlayArrow,
                    contentDescription = null,
                    modifier = Modifier.size(20.dp),
                )
                Text(
                    text = playLabel,
                    style = MaterialTheme.typography.labelLarge,
                    fontWeight = FontWeight.Bold,
                    modifier = Modifier.padding(start = 6.dp),
                )
            }
        }
    }
}

@OptIn(ExperimentalFoundationApi::class)
@Composable
fun EpisodeRow(
    episode: VideoItem,
    isPlayingNow: Boolean,
    onClick: () -> Unit,
    onLongClick: () -> Unit,
    onMoreClick: () -> Unit,
    onToggleFavorite: (() -> Unit)? = null,
    modifier: Modifier = Modifier,
) {
    val label = remember(episode.displayName) {
        com.example.data.scanner.stripFileExtension(episode.displayName)
    }

    Row(
        verticalAlignment = Alignment.CenterVertically,
        modifier = modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(12.dp))
            .background(
                if (isPlayingNow) {
                    MaterialTheme.colorScheme.primary.copy(alpha = 0.14f)
                } else {
                    Color.Transparent
                }
            )
            .combinedClickable(
                onClick = onClick,
                onLongClick = onLongClick,
            )
            .testTag("episode_row_${episode.id}")
            .padding(vertical = 6.dp, horizontal = 4.dp),
    ) {
        VideoThumbnail(
            contentUri = episode.contentUri,
            durationMs = episode.durationMs,
            progressFraction = episode.progressFraction,
            isWatched = episode.isWatched,
            badgeText = if (isPlayingNow) "PLAYING" else null,
            contentDescription = label,
            isFavorite = episode.isFavorite,
            onToggleFavorite = onToggleFavorite,
            favoriteTestTag = "episode_favorite_toggle_${episode.id}",
            modifier = Modifier.width(142.dp),
        )
        Spacer(modifier = Modifier.width(12.dp))
        Column(modifier = Modifier.weight(1f)) {
            Text(
                text = label,
                style = MaterialTheme.typography.titleSmall,
                color = if (isPlayingNow) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onBackground,
                fontWeight = FontWeight.SemiBold,
                maxLines = 2,
                overflow = TextOverflow.Ellipsis,
            )
            if (episode.displayName.isNotBlank()) {
                Text(
                    text = episode.displayName,
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
            }
            Spacer(modifier = Modifier.height(4.dp))
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(6.dp),
            ) {
                if (episode.isWatched) {
                    Icon(
                        imageVector = Icons.Filled.CheckCircle,
                        contentDescription = stringResource(R.string.cd_watched),
                        tint = CineWatchedGreen,
                        modifier = Modifier.size(14.dp),
                    )
                }
                Text(
                    text = buildString {
                        append(FormatUtils.formatDuration(episode.durationMs))
                        if (!episode.isWatched && episode.progressFraction > 0.01f) {
                            append(" • ")
                            append(FormatUtils.formatTimeLeft(episode.positionMs, episode.durationMs))
                        } else if (episode.isWatched) {
                            append(" • Watched")
                        }
                    },
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    maxLines = 1,
                )
            }
        }
        IconButton(
            onClick = onMoreClick,
            modifier = Modifier.testTag("episode_more_${episode.id}"),
        ) {
            Icon(
                imageVector = Icons.Filled.MoreVert,
                contentDescription = stringResource(R.string.cd_more_options),
                tint = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
    }
}
