package com.example.data.local

import androidx.room.Entity
import androidx.room.PrimaryKey

@Entity(tableName = "videos")
data class VideoEntity(
    @PrimaryKey val id: Long,
    val contentUri: String,
    val source: String = SOURCE_MEDIASTORE,
    val displayName: String,
    val cleanTitle: String,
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
    val parsedIsEpisode: Boolean,
    val parsedSeriesName: String?,
    val parsedSeriesKey: String?,
    val parsedSeasonNumber: Int?,
    val parsedEpisodeNumber: Int?,
    val parsedEpisodeTitle: String?,
    val lastScannedAt: Long,
) {
    companion object {
        const val SOURCE_MEDIASTORE = "MEDIASTORE"
        const val SOURCE_FOLDER = "FOLDER"
    }
}

@Entity(tableName = "video_overrides")
data class VideoOverrideEntity(
    @PrimaryKey val videoId: Long,
    val forceAsMovie: Boolean = false,
    val customSeriesKey: String? = null,
    val customSeriesName: String? = null,
    val customSeasonNumber: Int? = null,
    val customEpisodeNumber: Int? = null,
)

@Entity(tableName = "series_overrides")
data class SeriesOverrideEntity(
    @PrimaryKey val sourceSeriesKey: String,
    val targetSeriesKey: String? = null,
    val customName: String? = null,
    val splitAsMovies: Boolean = false,
)

@Entity(tableName = "watch_progress")
data class WatchProgressEntity(
    @PrimaryKey val videoId: Long,
    val positionMs: Long = 0L,
    val durationMs: Long = 0L,
    val isWatched: Boolean = false,
    val hideFromContinueWatching: Boolean = false,
    val lastPlayedAt: Long = 0L,
)

@Entity(tableName = "favorites")
data class FavoriteEntity(
    @PrimaryKey val contentUri: String,
    val favoritedAt: Long = System.currentTimeMillis(),
)

