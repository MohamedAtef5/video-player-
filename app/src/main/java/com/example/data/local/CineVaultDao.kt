package com.example.data.local

import androidx.room.Dao
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.Query
import androidx.room.Transaction
import kotlinx.coroutines.flow.Flow

@Dao
interface CineVaultDao {

    @Query("SELECT * FROM videos ORDER BY displayName COLLATE NOCASE ASC")
    fun observeVideos(): Flow<List<VideoEntity>>

    @Query("SELECT * FROM video_overrides")
    fun observeVideoOverrides(): Flow<List<VideoOverrideEntity>>

    @Query("SELECT * FROM series_overrides")
    fun observeSeriesOverrides(): Flow<List<SeriesOverrideEntity>>

    @Query("SELECT * FROM watch_progress")
    fun observeWatchProgress(): Flow<List<WatchProgressEntity>>

    @Query("SELECT * FROM videos WHERE id = :id LIMIT 1")
    suspend fun getVideoById(id: Long): VideoEntity?

    @Query("SELECT * FROM watch_progress WHERE videoId = :videoId LIMIT 1")
    suspend fun getProgress(videoId: Long): WatchProgressEntity?

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsertVideos(videos: List<VideoEntity>)

    @Query("SELECT id FROM videos WHERE source = :source")
    suspend fun getVideoIdsBySource(source: String): List<Long>

    @Query("DELETE FROM videos WHERE source = :source AND id IN (:ids)")
    suspend fun deleteVideosByIds(source: String, ids: List<Long>)

    @Query("DELETE FROM videos WHERE source = :source")
    suspend fun deleteAllVideosBySource(source: String)

    @Transaction
    suspend fun replaceVideosForSource(source: String, videos: List<VideoEntity>) {
        if (videos.isEmpty()) {
            deleteAllVideosBySource(source)
        } else {
            val newIds = videos.mapTo(HashSet(videos.size)) { it.id }
            val existingIds = getVideoIdsBySource(source)
            val staleIds = existingIds.filterNot { it in newIds }
            videos.chunked(400).forEach { chunk -> upsertVideos(chunk) }
            staleIds.chunked(400).forEach { chunk -> deleteVideosByIds(source, chunk) }
        }
    }

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsertVideoOverride(override: VideoOverrideEntity)

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsertVideoOverrides(overrides: List<VideoOverrideEntity>)

    @Query("DELETE FROM video_overrides WHERE videoId = :videoId")
    suspend fun deleteVideoOverride(videoId: Long)

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsertSeriesOverride(override: SeriesOverrideEntity)

    @Query("DELETE FROM series_overrides WHERE sourceSeriesKey = :key")
    suspend fun deleteSeriesOverride(key: String)

    @Query("SELECT * FROM series_overrides WHERE sourceSeriesKey = :key LIMIT 1")
    suspend fun getSeriesOverride(key: String): SeriesOverrideEntity?

    @Query("SELECT * FROM series_overrides WHERE targetSeriesKey = :targetKey")
    suspend fun getSeriesOverridesTargeting(targetKey: String): List<SeriesOverrideEntity>

    @Query("SELECT * FROM video_overrides WHERE customSeriesKey = :seriesKey")
    suspend fun getVideoOverridesForSeries(seriesKey: String): List<VideoOverrideEntity>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsertProgress(progress: WatchProgressEntity)

    @Query("UPDATE watch_progress SET hideFromContinueWatching = 1 WHERE videoId = :videoId")
    suspend fun hideFromContinueWatching(videoId: Long)

    @Query("DELETE FROM watch_progress")
    suspend fun clearAllProgress()

    @Query("SELECT * FROM favorites ORDER BY favoritedAt DESC")
    fun observeFavorites(): Flow<List<FavoriteEntity>>

    @Query("SELECT EXISTS(SELECT 1 FROM favorites WHERE contentUri = :contentUri)")
    suspend fun isFavorite(contentUri: String): Boolean

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsertFavorite(favorite: FavoriteEntity)

    @Query("DELETE FROM favorites WHERE contentUri = :contentUri")
    suspend fun deleteFavorite(contentUri: String)

    @Transaction
    suspend fun toggleFavorite(contentUri: String, timestamp: Long = System.currentTimeMillis()): Boolean {
        return if (isFavorite(contentUri)) {
            deleteFavorite(contentUri)
            false
        } else {
            upsertFavorite(FavoriteEntity(contentUri = contentUri, favoritedAt = timestamp))
            true
        }
    }
}

