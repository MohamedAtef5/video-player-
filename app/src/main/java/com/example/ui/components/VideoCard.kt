package com.example.ui.components

import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.background
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.Favorite
import androidx.compose.material.icons.filled.Folder
import androidx.compose.material.icons.filled.Movie
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.outlined.FavoriteBorder
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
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
import com.example.data.repository.FolderItem
import com.example.data.repository.SeriesItem
import com.example.data.repository.VideoItem
import com.example.ui.theme.CineWatchedGreen

@Composable
fun VideoThumbnail(
    contentUri: String,
    durationMs: Long,
    progressFraction: Float,
    isWatched: Boolean,
    badgeText: String? = null,
    contentDescription: String,
    isFavorite: Boolean = false,
    onToggleFavorite: (() -> Unit)? = null,
    favoriteTestTag: String? = null,
    modifier: Modifier = Modifier,
) {
    val context = LocalContext.current
    val frameTimeMs = remember(contentUri, durationMs) {
        when {
            durationMs > 20_000L -> (durationMs * 0.12f).toLong().coerceAtMost(120_000L)
            durationMs > 4_000L -> 2_000L
            else -> 0L
        }
    }
    val imageRequest = remember(contentUri, frameTimeMs) {
        ImageRequest.Builder(context)
            .data(contentUri)
            .size(480, 270)
            .videoFrameMillis(frameTimeMs)
            .crossfade(160)
            .build()
    }

    Column(modifier = modifier.fillMaxWidth()) {
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .aspectRatio(16f / 9f)
                .clip(RoundedCornerShape(12.dp))
                .background(MaterialTheme.colorScheme.surfaceVariant),
        ) {
            // Subtle placeholder icon behind async video frame
            Icon(
                imageVector = Icons.Filled.Movie,
                contentDescription = null,
                tint = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.25f),
                modifier = Modifier
                    .size(32.dp)
                    .align(Alignment.Center),
            )

            AsyncImage(
                model = imageRequest,
                contentDescription = contentDescription,
                contentScale = ContentScale.Crop,
                modifier = Modifier.fillMaxSize(),
            )

            // Bottom subtle vignette for legibility of duration pill
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(38.dp)
                    .align(Alignment.BottomCenter)
                    .background(
                        Brush.verticalGradient(
                            colors = listOf(Color.Transparent, Color.Black.copy(alpha = 0.65f))
                        )
                    )
            )

            // Top-left optional series/resolution badge
            if (!badgeText.isNullOrBlank()) {
                Surface(
                    color = Color.Black.copy(alpha = 0.72f),
                    shape = RoundedCornerShape(6.dp),
                    modifier = Modifier
                        .align(Alignment.TopStart)
                        .padding(6.dp),
                ) {
                    Text(
                        text = badgeText,
                        style = MaterialTheme.typography.labelSmall,
                        color = Color.White,
                        fontWeight = FontWeight.SemiBold,
                        modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp),
                    )
                }
            }

            // Top-right favorite heart toggle (48dp touch target, consumes tap without opening video)
            if (onToggleFavorite != null) {
                IconButton(
                    onClick = onToggleFavorite,
                    modifier = Modifier
                        .align(Alignment.TopEnd)
                        .then(if (favoriteTestTag != null) Modifier.testTag(favoriteTestTag) else Modifier),
                ) {
                    Box(
                        contentAlignment = Alignment.Center,
                        modifier = Modifier
                            .size(30.dp)
                            .clip(CircleShape)
                            .background(Color.Black.copy(alpha = 0.62f)),
                    ) {
                        Icon(
                            imageVector = if (isFavorite) Icons.Filled.Favorite else Icons.Outlined.FavoriteBorder,
                            contentDescription = stringResource(
                                if (isFavorite) R.string.cd_remove_favorite else R.string.cd_add_favorite
                            ),
                            tint = if (isFavorite) MaterialTheme.colorScheme.primary else Color.White,
                            modifier = Modifier.size(18.dp),
                        )
                    }
                }
            }

            // Bottom-left watched check badge (kept clear of heart button in top-right)
            if (isWatched) {
                Box(
                    contentAlignment = Alignment.Center,
                    modifier = Modifier
                        .align(Alignment.BottomStart)
                        .padding(6.dp)
                        .size(22.dp)
                        .clip(CircleShape)
                        .background(CineWatchedGreen),
                ) {
                    Icon(
                        imageVector = Icons.Filled.Check,
                        contentDescription = stringResource(R.string.cd_watched),
                        tint = Color.Black,
                        modifier = Modifier.size(14.dp),
                    )
                }
            }

            // Bottom-right duration badge
            if (durationMs > 0L) {
                Surface(
                    color = Color.Black.copy(alpha = 0.80f),
                    shape = RoundedCornerShape(6.dp),
                    modifier = Modifier
                        .align(Alignment.BottomEnd)
                        .padding(6.dp),
                ) {
                    Text(
                        text = FormatUtils.formatDuration(durationMs),
                        style = MaterialTheme.typography.labelSmall,
                        color = Color.White,
                        modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp),
                    )
                }
            }
        }

        // Thin progress bar directly under every thumbnail showing exact percentage watched
        Spacer(modifier = Modifier.height(4.dp))
        Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(6.dp),
            modifier = Modifier.fillMaxWidth(),
        ) {
            Box(
                modifier = Modifier
                    .weight(1f)
                    .height(3.dp)
                    .clip(RoundedCornerShape(2.dp))
                    .background(MaterialTheme.colorScheme.onSurface.copy(alpha = 0.16f)),
            ) {
                Box(
                    modifier = Modifier
                        .fillMaxWidth(progressFraction.coerceIn(0f, 1f))
                        .height(3.dp)
                        .clip(RoundedCornerShape(2.dp))
                        .background(MaterialTheme.colorScheme.primary),
                )
            }
            Text(
                text = FormatUtils.formatPercent(progressFraction.coerceIn(0f, 1f)),
                style = MaterialTheme.typography.labelSmall,
                color = if (progressFraction > 0.005f) {
                    MaterialTheme.colorScheme.primary
                } else {
                    MaterialTheme.colorScheme.onSurfaceVariant
                },
                fontWeight = FontWeight.Medium,
            )
        }
    }
}

@OptIn(ExperimentalFoundationApi::class)
@Composable
fun MovieGridCard(
    video: VideoItem,
    onClick: () -> Unit,
    onLongClick: () -> Unit,
    onToggleFavorite: (() -> Unit)? = null,
    favoriteTestTag: String? = "favorite_toggle_${video.id}",
    modifier: Modifier = Modifier,
) {
    val resBadge = remember(video.width, video.height) {
        FormatUtils.formatResolution(video.width, video.height)
    }
    val metadata = remember(video.isWatched, video.progressFraction, video.sizeBytes, video.folderName) {
        buildString {
            when {
                video.isWatched -> append("Watched")
                video.progressFraction > 0.01f -> append(FormatUtils.formatPercent(video.progressFraction))
                else -> append(FormatUtils.formatFileSize(video.sizeBytes))
            }
            if (video.folderName.isNotBlank()) {
                append(" • ")
                append(video.folderName)
            }
        }
    }

    Column(
        modifier = modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(12.dp))
            .combinedClickable(
                onClick = onClick,
                onLongClick = onLongClick,
            )
            .testTag("movie_card_${video.id}")
            .padding(bottom = 4.dp),
    ) {
        VideoThumbnail(
            contentUri = video.contentUri,
            durationMs = video.durationMs,
            progressFraction = video.progressFraction,
            isWatched = video.isWatched,
            badgeText = resBadge,
            contentDescription = video.title,
            isFavorite = video.isFavorite,
            onToggleFavorite = onToggleFavorite,
            favoriteTestTag = favoriteTestTag,
        )
        Spacer(modifier = Modifier.height(6.dp))
        Text(
            text = video.title,
            style = MaterialTheme.typography.titleSmall,
            color = MaterialTheme.colorScheme.onBackground,
            fontWeight = FontWeight.SemiBold,
            maxLines = 2,
            overflow = TextOverflow.Ellipsis,
        )
        Spacer(modifier = Modifier.height(2.dp))
        Text(
            text = metadata,
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
        )
    }
}

@OptIn(ExperimentalFoundationApi::class)
@Composable
fun SeriesGridCard(
    series: SeriesItem,
    onClick: () -> Unit,
    onLongClick: () -> Unit,
    modifier: Modifier = Modifier,
) {
    Column(
        modifier = modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(12.dp))
            .combinedClickable(
                onClick = onClick,
                onLongClick = onLongClick,
            )
            .testTag("series_card_${series.seriesKey}")
            .padding(bottom = 4.dp),
    ) {
        VideoThumbnail(
            contentUri = series.latestEpisode.contentUri,
            durationMs = series.latestEpisode.durationMs,
            progressFraction = series.overallProgress,
            isWatched = series.isFullyWatched,
            badgeText = "SERIES",
            contentDescription = series.title,
        )
        Spacer(modifier = Modifier.height(6.dp))
        Text(
            text = series.title,
            style = MaterialTheme.typography.titleSmall,
            color = MaterialTheme.colorScheme.onBackground,
            fontWeight = FontWeight.SemiBold,
            maxLines = 2,
            overflow = TextOverflow.Ellipsis,
        )
        Spacer(modifier = Modifier.height(2.dp))
        Text(
            text = series.metadataLine,
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
        )
    }
}

@OptIn(ExperimentalFoundationApi::class)
@Composable
fun ContinueWatchingCard(
    video: VideoItem,
    onClick: () -> Unit,
    onLongClick: () -> Unit,
    onToggleFavorite: (() -> Unit)? = null,
    modifier: Modifier = Modifier,
) {
    val label = video.title
    val timeLeft = remember(video.positionMs, video.durationMs, video.seriesName, video.folderName) {
        buildString {
            append(FormatUtils.formatTimeLeft(video.positionMs, video.durationMs))
            val contextLabel = video.seriesName?.takeIf { it.isNotBlank() } ?: video.folderName
            if (contextLabel.isNotBlank()) {
                append(" • ")
                append(contextLabel)
            }
        }
    }

    Column(
        modifier = modifier
            .width(216.dp)
            .clip(RoundedCornerShape(12.dp))
            .combinedClickable(
                onClick = onClick,
                onLongClick = onLongClick,
            )
            .testTag("continue_card_${video.id}"),
    ) {
        Box {
            VideoThumbnail(
                contentUri = video.contentUri,
                durationMs = video.durationMs,
                progressFraction = video.progressFraction,
                isWatched = false,
                badgeText = FormatUtils.formatPercent(video.progressFraction),
                contentDescription = label,
                isFavorite = video.isFavorite,
                onToggleFavorite = onToggleFavorite,
                favoriteTestTag = "continue_favorite_toggle_${video.id}",
            )
            Box(
                contentAlignment = Alignment.Center,
                modifier = Modifier
                    .align(Alignment.Center)
                    .size(40.dp)
                    .clip(CircleShape)
                    .background(Color.Black.copy(alpha = 0.60f)),
            ) {
                Icon(
                    imageVector = Icons.Filled.PlayArrow,
                    contentDescription = stringResource(R.string.cd_play),
                    tint = Color.White,
                    modifier = Modifier.size(24.dp),
                )
            }
        }
        Spacer(modifier = Modifier.height(6.dp))
        Text(
            text = label,
            style = MaterialTheme.typography.titleSmall,
            color = MaterialTheme.colorScheme.onBackground,
            fontWeight = FontWeight.SemiBold,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
        )
        Text(
            text = timeLeft,
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.primary,
            maxLines = 1,
        )
    }
}

@Composable
fun FolderGridCard(
    folder: FolderItem,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
) {
    Column(
        modifier = modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(12.dp))
            .combinedClickable(onClick = onClick)
            .testTag("folder_card_${folder.folderName}")
            .padding(bottom = 4.dp),
    ) {
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .aspectRatio(16f / 9f)
                .clip(RoundedCornerShape(12.dp))
                .background(MaterialTheme.colorScheme.surfaceVariant),
        ) {
            AsyncImage(
                model = ImageRequest.Builder(LocalContext.current)
                    .data(folder.thumbnailUri)
                    .size(480, 270)
                    .videoFrameMillis(2_000L)
                    .crossfade(160)
                    .build(),
                contentDescription = folder.folderName,
                contentScale = ContentScale.Crop,
                modifier = Modifier.fillMaxSize(),
            )
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .background(Color.Black.copy(alpha = 0.40f)),
            )
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(6.dp),
                modifier = Modifier
                    .align(Alignment.BottomStart)
                    .padding(8.dp),
            ) {
                Icon(
                    imageVector = Icons.Filled.Folder,
                    contentDescription = null,
                    tint = Color.White,
                    modifier = Modifier.size(18.dp),
                )
                Text(
                    text = if (folder.videos.size == 1) "1 video" else "${folder.videos.size} videos",
                    style = MaterialTheme.typography.labelMedium,
                    color = Color.White,
                )
            }
        }
        val folderProgress = remember(folder.videos) {
            val totalDur = folder.videos.sumOf { it.durationMs }
            if (totalDur > 0L) {
                (folder.videos.sumOf { if (it.isWatched) it.durationMs else it.positionMs.coerceAtMost(it.durationMs) }.toFloat() / totalDur.toFloat()).coerceIn(0f, 1f)
            } else if (folder.videos.isNotEmpty()) {
                folder.videos.count { it.isWatched }.toFloat() / folder.videos.size.toFloat()
            } else {
                0f
            }
        }
        Spacer(modifier = Modifier.height(4.dp))
        Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(6.dp),
            modifier = Modifier.fillMaxWidth(),
        ) {
            Box(
                modifier = Modifier
                    .weight(1f)
                    .height(3.dp)
                    .clip(RoundedCornerShape(2.dp))
                    .background(MaterialTheme.colorScheme.onSurface.copy(alpha = 0.16f)),
            ) {
                Box(
                    modifier = Modifier
                        .fillMaxWidth(folderProgress)
                        .height(3.dp)
                        .clip(RoundedCornerShape(2.dp))
                        .background(MaterialTheme.colorScheme.primary),
                )
            }
            Text(
                text = FormatUtils.formatPercent(folderProgress),
                style = MaterialTheme.typography.labelSmall,
                color = if (folderProgress > 0.005f) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurfaceVariant,
                fontWeight = FontWeight.Medium,
            )
        }
        Spacer(modifier = Modifier.height(4.dp))
        Text(
            text = folder.folderName,
            style = MaterialTheme.typography.titleSmall,
            color = MaterialTheme.colorScheme.onBackground,
            fontWeight = FontWeight.SemiBold,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
        )
        Text(
            text = FormatUtils.formatFileSize(folder.totalSizeBytes),
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            maxLines = 1,
        )
    }
}
