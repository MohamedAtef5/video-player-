package com.example.ui.screens

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.History
import androidx.compose.material.icons.filled.Search
import androidx.compose.material.icons.filled.Tv
import androidx.compose.material3.AssistChip
import androidx.compose.material3.AssistChipDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.example.R
import com.example.data.repository.LibrarySnapshot
import com.example.data.repository.SeriesItem
import com.example.data.repository.VideoItem
import com.example.ui.components.VideoThumbnail

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun SearchScreen(
    query: String,
    recentSearches: List<String>,
    library: LibrarySnapshot,
    currentPlayingId: Long?,
    bottomContentPadding: PaddingValues,
    onQueryChange: (String) -> Unit,
    onCommitSearch: (String) -> Unit,
    onClearRecent: () -> Unit,
    onPlayVideo: (VideoItem, List<VideoItem>) -> Unit,
    onOpenSeries: (SeriesItem) -> Unit,
    onVideoMoreClick: (VideoItem) -> Unit,
    onToggleFavorite: (VideoItem) -> Unit = {},
    modifier: Modifier = Modifier,
) {
    val trimmed = query.trim().lowercase()

    val matchingSeries = remember(trimmed, library.series) {
        if (trimmed.isEmpty()) emptyList()
        else library.series.filter { it.title.lowercase().contains(trimmed) }
    }
    val matchingMovies = remember(trimmed, library.movies) {
        if (trimmed.isEmpty()) emptyList()
        else library.movies.filter {
            it.title.lowercase().contains(trimmed) ||
                it.displayName.lowercase().contains(trimmed)
        }
    }
    val matchingEpisodes = remember(trimmed, library.allVideos) {
        if (trimmed.isEmpty()) emptyList()
        else library.allVideos.filter {
            it.isEpisode && (
                it.title.lowercase().contains(trimmed) ||
                    it.displayName.lowercase().contains(trimmed) ||
                    (it.seriesName?.lowercase()?.contains(trimmed) == true)
                )
        }
    }

    Column(
        modifier = modifier
            .fillMaxSize()
            .padding(horizontal = 16.dp),
    ) {
        Spacer(modifier = Modifier.height(10.dp))
        OutlinedTextField(
            value = query,
            onValueChange = onQueryChange,
            placeholder = { Text(stringResource(R.string.search_hint)) },
            leadingIcon = {
                Icon(
                    imageVector = Icons.Filled.Search,
                    contentDescription = null,
                    tint = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            },
            trailingIcon = {
                if (query.isNotEmpty()) {
                    IconButton(
                        onClick = { onQueryChange("") },
                        modifier = Modifier.testTag("search_clear_button"),
                    ) {
                        Icon(
                            imageVector = Icons.Filled.Close,
                            contentDescription = stringResource(R.string.cd_clear_search),
                        )
                    }
                }
            },
            singleLine = true,
            shape = RoundedCornerShape(14.dp),
            colors = OutlinedTextFieldDefaults.colors(
                focusedContainerColor = MaterialTheme.colorScheme.surfaceVariant,
                unfocusedContainerColor = MaterialTheme.colorScheme.surfaceVariant,
                focusedBorderColor = MaterialTheme.colorScheme.primary,
                unfocusedBorderColor = MaterialTheme.colorScheme.outlineVariant,
            ),
            keyboardOptions = KeyboardOptions(imeAction = ImeAction.Search),
            keyboardActions = KeyboardActions(onSearch = { onCommitSearch(query) }),
            modifier = Modifier
                .fillMaxWidth()
                .testTag("search_input"),
        )

        Spacer(modifier = Modifier.height(12.dp))

        if (trimmed.isEmpty()) {
            if (recentSearches.isNotEmpty()) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    modifier = Modifier.fillMaxWidth(),
                ) {
                    Text(
                        text = stringResource(R.string.search_recent),
                        style = MaterialTheme.typography.titleSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.weight(1f),
                    )
                    TextButton(
                        onClick = onClearRecent,
                        modifier = Modifier.testTag("search_clear_recent"),
                    ) {
                        Text(stringResource(R.string.search_clear))
                    }
                }
                Spacer(modifier = Modifier.height(6.dp))
                FlowRow(
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    recentSearches.forEach { term ->
                        AssistChip(
                            onClick = {
                                onQueryChange(term)
                                onCommitSearch(term)
                            },
                            label = { Text(term) },
                            leadingIcon = {
                                Icon(
                                    imageVector = Icons.Filled.History,
                                    contentDescription = null,
                                    modifier = Modifier.size(16.dp),
                                )
                            },
                            colors = AssistChipDefaults.assistChipColors(
                                containerColor = MaterialTheme.colorScheme.surfaceVariant,
                            ),
                            border = null,
                        )
                    }
                }
            } else {
                Column(
                    horizontalAlignment = Alignment.CenterHorizontally,
                    verticalArrangement = Arrangement.Center,
                    modifier = Modifier
                        .fillMaxWidth()
                        .weight(1f),
                ) {
                    Icon(
                        imageVector = Icons.Filled.Search,
                        contentDescription = null,
                        tint = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.4f),
                        modifier = Modifier.size(48.dp),
                    )
                    Spacer(modifier = Modifier.height(10.dp))
                    Text(
                        text = "Search movies, series, and episodes",
                        style = MaterialTheme.typography.bodyLarge,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
            }
        } else if (matchingSeries.isEmpty() && matchingMovies.isEmpty() && matchingEpisodes.isEmpty()) {
            Column(
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.Center,
                modifier = Modifier
                    .fillMaxWidth()
                    .weight(1f),
            ) {
                Text(
                    text = stringResource(R.string.search_no_results),
                    style = MaterialTheme.typography.titleMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
        } else {
            LazyColumn(
                contentPadding = PaddingValues(bottom = bottomContentPadding.calculateBottomPadding() + 28.dp),
                verticalArrangement = Arrangement.spacedBy(10.dp),
                modifier = Modifier
                    .weight(1f)
                    .fillMaxWidth()
                    .testTag("search_results_list"),
            ) {
                if (matchingSeries.isNotEmpty()) {
                    item(key = "hdr_series") {
                        SectionHeader("Series")
                    }
                    items(matchingSeries, key = { "sr_${it.seriesKey}" }) { s ->
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            modifier = Modifier
                                .fillMaxWidth()
                                .clickable {
                                    onCommitSearch(query)
                                    onOpenSeries(s)
                                }
                                .padding(vertical = 4.dp),
                        ) {
                            VideoThumbnail(
                                contentUri = s.latestEpisode.contentUri,
                                durationMs = s.latestEpisode.durationMs,
                                progressFraction = s.overallProgress,
                                isWatched = s.isFullyWatched,
                                badgeText = "SERIES",
                                contentDescription = s.title,
                                modifier = Modifier.width(136.dp),
                            )
                            Spacer(modifier = Modifier.width(12.dp))
                            Column(modifier = Modifier.weight(1f)) {
                                Text(
                                    text = s.title,
                                    style = MaterialTheme.typography.titleSmall,
                                    fontWeight = FontWeight.SemiBold,
                                    maxLines = 2,
                                    overflow = TextOverflow.Ellipsis,
                                )
                                Spacer(modifier = Modifier.height(4.dp))
                                Row(verticalAlignment = Alignment.CenterVertically) {
                                    Icon(
                                        imageVector = Icons.Filled.Tv,
                                        contentDescription = null,
                                        tint = MaterialTheme.colorScheme.primary,
                                        modifier = Modifier.size(14.dp),
                                    )
                                    Spacer(modifier = Modifier.width(4.dp))
                                    Text(
                                        text = s.metadataLine,
                                        style = MaterialTheme.typography.bodySmall,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                                    )
                                }
                            }
                        }
                    }
                }

                if (matchingMovies.isNotEmpty()) {
                    item(key = "hdr_movies") {
                        SectionHeader("Movies")
                    }
                    items(matchingMovies, key = { "mv_${it.id}" }) { movie ->
                        EpisodeRow(
                            episode = movie,
                            isPlayingNow = currentPlayingId == movie.id,
                            onClick = {
                                onCommitSearch(query)
                                onPlayVideo(movie, matchingMovies)
                            },
                            onLongClick = { onVideoMoreClick(movie) },
                            onMoreClick = { onVideoMoreClick(movie) },
                            onToggleFavorite = { onToggleFavorite(movie) },
                        )
                    }
                }

                if (matchingEpisodes.isNotEmpty()) {
                    item(key = "hdr_eps") {
                        SectionHeader("Episodes")
                    }
                    items(matchingEpisodes, key = { "ep_${it.id}" }) { ep ->
                        EpisodeRow(
                            episode = ep.copy(
                                title = "${ep.seriesName ?: ""} • ${ep.title}".trim(' ', '•')
                            ),
                            isPlayingNow = currentPlayingId == ep.id,
                            onClick = {
                                onCommitSearch(query)
                                val seriesEps = library.series
                                    .firstOrNull { it.seriesKey == ep.seriesKey }
                                    ?.allEpisodes ?: listOf(ep)
                                onPlayVideo(ep, seriesEps)
                            },
                            onLongClick = { onVideoMoreClick(ep) },
                            onMoreClick = { onVideoMoreClick(ep) },
                            onToggleFavorite = { onToggleFavorite(ep) },
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun SectionHeader(title: String) {
    Text(
        text = title,
        style = MaterialTheme.typography.titleMedium,
        fontWeight = FontWeight.Bold,
        color = MaterialTheme.colorScheme.onBackground,
        modifier = Modifier.padding(top = 8.dp, bottom = 4.dp),
    )
}
