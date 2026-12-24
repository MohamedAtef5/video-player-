package com.example.data.repository

import com.example.data.local.VideoEntity

enum class LibraryFilter(val label: String) {
    ALL("All"),
    MOVIES("Movies"),
    SERIES("Series"),
    CONTINUE_WATCHING("Continue watching"),
    FOLDERS("Folders"),
    RECENT("Recently added"),
}

enum class SortField(val label: String) {
    NAME("Name"),
    DATE_ADDED("Date added"),
    DURATION("Duration"),
    SIZE("Size"),
}

data class SortOption(
    val field: SortField = SortField.NAME,
    val ascending: Boolean = true,
)

data class UserSettings(
    val darkTheme: Boolean = true,
    val defaultSpeed: Float = 1.0f,
    val autoPlayNext: Boolean = true,
    val resumeEnabled: Boolean = true,
    val hideHiddenFolders: Boolean = false,
    val skipShortVideos: Boolean = false,
    val skipPendingItems: Boolean = false,
    val permissionRequestedBefore: Boolean = false,
    val linkedFolderUris: List<String> = emptyList(),
    val sortOption: SortOption = SortOption(),
    val recentSearches: List<String> = emptyList(),
)

data class VideoItem(
    val id: Long,
    val contentUri: String,
    val displayName: String,
    val title: String,
    val relativePath: String,
    val folderName: String,
    val durationMs: Long,
    val sizeBytes: Long,
    val dateAddedSec: Long,
    val width: Int,
    val height: Int,
    val filePath: String,
    val isHiddenFolder: Boolean,
    val isPending: Boolean = false,
    val source: String = "MEDIASTORE",
    val positionMs: Long,
    val isWatched: Boolean,
    val hideFromContinueWatching: Boolean,
    val lastPlayedAt: Long,
    val seriesKey: String?,
    val seriesName: String?,
    val seasonNumber: Int?,
    val episodeNumber: Int?,
    val episodeTitle: String?,
    val hasManualOverride: Boolean,
) {
    val progressFraction: Float
        get() = when {
            isWatched -> 1f
            durationMs <= 0L -> 0f
            else -> (positionMs.toFloat() / durationMs.toFloat()).coerceIn(0f, 1f)
        }

    val isInProgress: Boolean
        get() = !isWatched && !hideFromContinueWatching && positionMs > 3_000L && durationMs > 0L

    val isEpisode: Boolean
        get() = seriesKey != null
}

data class SeasonGroup(
    val seasonNumber: Int,
    val episodes: List<VideoItem>,
)

data class SeriesItem(
    val seriesKey: String,
    val title: String,
    val seasons: List<SeasonGroup>,
    val latestEpisode: VideoItem,
    val totalEpisodes: Int,
    val watchedEpisodes: Int,
    val totalDurationMs: Long,
    val totalSizeBytes: Long,
    val latestDateAddedSec: Long,
    val overallProgress: Float,
    val nextEpisodeToPlay: VideoItem,
    val lastPlayedAt: Long,
) {
    val primarySeasonLabel: String
        get() = if (seasons.size == 1) {
            "S${seasons.first().seasonNumber}"
        } else {
            "${seasons.size} seasons"
        }

    val metadataLine: String
        get() = buildString {
            append(primarySeasonLabel)
            append(" • ")
            append(if (totalEpisodes == 1) "1 episode" else "$totalEpisodes episodes")
            if (watchedEpisodes > 0) {
                append(" • ")
                append("$watchedEpisodes watched")
            }
        }

    val allEpisodes: List<VideoItem>
        get() = seasons.flatMap { it.episodes }

    val isFullyWatched: Boolean
        get() = totalEpisodes > 0 && watchedEpisodes >= totalEpisodes
}

data class FolderItem(
    val folderPath: String,
    val folderName: String,
    val videos: List<VideoItem>,
    val thumbnailUri: String,
    val totalSizeBytes: Long,
    val totalDurationMs: Long,
    val latestDateAddedSec: Long,
)

sealed interface LibraryGridItem {
    val stableKey: String
    val sortTitle: String
    val sortDateAdded: Long
    val sortDuration: Long
    val sortSize: Long

    data class MovieCard(val video: VideoItem) : LibraryGridItem {
        override val stableKey: String = "movie_${video.id}"
        override val sortTitle: String = video.title
        override val sortDateAdded: Long = video.dateAddedSec
        override val sortDuration: Long = video.durationMs
        override val sortSize: Long = video.sizeBytes
    }

    data class SeriesCard(val series: SeriesItem) : LibraryGridItem {
        override val stableKey: String = "series_${series.seriesKey}"
        override val sortTitle: String = series.title
        override val sortDateAdded: Long = series.latestDateAddedSec
        override val sortDuration: Long = series.totalDurationMs
        override val sortSize: Long = series.totalSizeBytes
    }
}

data class LibrarySnapshot(
    val allVideos: List<VideoItem> = emptyList(),
    val movies: List<VideoItem> = emptyList(),
    val series: List<SeriesItem> = emptyList(),
    val folders: List<FolderItem> = emptyList(),
    val continueWatching: List<VideoItem> = emptyList(),
    val rawTotalVideosCount: Int = 0,
)

enum class AspectMode(val label: String) {
    FIT("Fit"),
    FILL("Fill"),
    ZOOM("Zoom"),
}

data class TrackOption(
    val groupIndex: Int,
    val trackIndex: Int,
    val label: String,
    val language: String?,
    val isSelected: Boolean,
    val isExternal: Boolean = false,
)

enum class VideoAccessState {
    GRANTED,
    PARTIAL,
    DENIED,
}
