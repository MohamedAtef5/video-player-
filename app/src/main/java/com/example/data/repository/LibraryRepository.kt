package com.example.data.repository

import com.example.data.local.CineVaultDao
import com.example.data.local.FavoriteEntity
import com.example.data.local.PreferencesRepository
import com.example.data.local.SeriesOverrideEntity
import com.example.data.local.VideoEntity
import com.example.data.local.VideoOverrideEntity
import com.example.data.local.WatchProgressEntity
import com.example.data.scanner.MediaStoreScanner
import com.example.data.scanner.ScanDiagnostics
import com.example.data.scanner.ScanOutcome
import com.example.data.scanner.ScanProgress
import com.example.data.scanner.stripFileExtension
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.flowOn
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.withContext

class LibraryRepository(
    private val dao: CineVaultDao,
    private val scanner: MediaStoreScanner,
    private val preferences: PreferencesRepository,
    private val previousCrashReport: String? = null,
) {
    private val scanMutex = Mutex()
    private var lastSignature: String = ""
    private val _diagnostics = MutableStateFlow(
        scanner.buildDiagnosticsHeader().let { header ->
            if (!previousCrashReport.isNullOrBlank()) {
                header.copy(
                    exceptions = listOf(previousCrashReport),
                    lastException = previousCrashReport,
                )
            } else {
                header
            }
        }
    )
    val diagnostics: StateFlow<ScanDiagnostics> = _diagnostics.asStateFlow()

    companion object {
        const val WATCHED_THRESHOLD = 0.90f

        internal fun normalizeSeriesKey(raw: String): String {
            return raw.lowercase()
                .replace(Regex("[^a-z0-9]+"), "_")
                .trim('_')
                .ifBlank { "series" }
        }
    }

    val libraryFlow: Flow<LibrarySnapshot> = combine(
        dao.observeVideos(),
        dao.observeVideoOverrides(),
        dao.observeSeriesOverrides(),
        dao.observeWatchProgress(),
        dao.observeFavorites(),
    ) { videos, videoOverrides, seriesOverrides, progressList, favorites ->
        buildSnapshot(
            videos = videos,
            videoOverrides = videoOverrides,
            seriesOverrides = seriesOverrides,
            progressList = progressList,
            favorites = favorites,
        )
    }.flowOn(Dispatchers.Default)

    fun refreshDiagnosticsHeader() {
        val current = _diagnostics.value
        val fresh = scanner.buildDiagnosticsHeader()
        _diagnostics.value = current.copy(
            compileSdk = fresh.compileSdk,
            targetSdk = fresh.targetSdk,
            minSdk = fresh.minSdk,
            runtimeTargetSdk = fresh.runtimeTargetSdk,
            runtimeMinSdk = fresh.runtimeMinSdk,
            deviceApiLevel = fresh.deviceApiLevel,
            deviceRelease = fresh.deviceRelease,
            accessState = fresh.accessState,
            declaredPermissions = fresh.declaredPermissions,
            readMediaVideoState = fresh.readMediaVideoState,
            readExternalStorageState = fresh.readExternalStorageState,
            readMediaVisualUserSelectedState = fresh.readMediaVisualUserSelectedState,
            externalVolumeNames = fresh.externalVolumeNames,
        )
    }

    suspend fun rescanIfChanged(onProgress: (ScanProgress) -> Unit): Boolean {
        if (scanMutex.isLocked) return false
        val currentSig = runCatching { scanner.getMediaStoreSignature() }.getOrDefault("")
        if (currentSig == lastSignature && lastSignature.isNotEmpty() && _diagnostics.value.lastScanTimestampMs > 0L) {
            return false
        }
        rescanLibrary(hasMediaPermission = true, onProgress = onProgress)
        return true
    }

    suspend fun rescanLibrary(
        hasMediaPermission: Boolean = true,
        onProgress: (ScanProgress) -> Unit,
    ) = withContext(Dispatchers.IO) {
        if (!scanMutex.tryLock()) return@withContext
        try {
            val allExceptions = mutableListOf<String>()
            if (!previousCrashReport.isNullOrBlank()) {
                allExceptions.add(previousCrashReport)
            }

            // Ensure any legacy SAF folder-picker rows are cleared (MediaStore-only library)
            runCatching {
                dao.replaceVideosForSource(VideoEntity.SOURCE_FOLDER, emptyList())
            }.onFailure { e ->
                allExceptions.add("Clearing legacy folder entries failed: ${e.javaClass.simpleName}: ${e.message}")
            }

            val mediaOutcome = if (hasMediaPermission) {
                try {
                    val res = scanner.scanVideosWithDiagnostics(onProgress)
                    allExceptions.addAll(res.diagnostics.exceptions)
                    val anyQuerySucceeded = res.diagnostics.queryResults.any { it.rowCount != null }
                    if (anyQuerySucceeded) {
                        runCatching {
                            dao.replaceVideosForSource(VideoEntity.SOURCE_MEDIASTORE, res.videos)
                        }.onFailure { e ->
                            allExceptions.add("Saving MediaStore videos failed: ${e.javaClass.simpleName}: ${e.message}")
                        }
                        lastSignature = runCatching { scanner.getMediaStoreSignature() }.getOrDefault("")
                    }
                    res
                } catch (e: Exception) {
                    allExceptions.add("MediaStore scan crashed: ${e.javaClass.simpleName}: ${e.message}")
                    onProgress(
                        ScanProgress(
                            isScanning = false,
                            scannedCount = 0,
                            totalCount = 0,
                            lastRawRowCount = 0,
                            lastScanVolumeCount = 0,
                            hasCompletedInitialScan = true,
                        )
                    )
                    ScanOutcome(
                        videos = emptyList(),
                        diagnostics = scanner.buildDiagnosticsHeader().copy(
                            lastScanTimestampMs = System.currentTimeMillis(),
                        ),
                    )
                }
            } else {
                onProgress(
                    ScanProgress(
                        isScanning = false,
                        scannedCount = 0,
                        totalCount = 0,
                        lastRawRowCount = 0,
                        lastScanVolumeCount = 0,
                        hasCompletedInitialScan = true,
                    )
                )
                ScanOutcome(
                    videos = emptyList(),
                    diagnostics = scanner.buildDiagnosticsHeader().copy(
                        lastScanTimestampMs = System.currentTimeMillis(),
                    ),
                )
            }

            _diagnostics.value = mediaOutcome.diagnostics.copy(
                exceptions = allExceptions,
                lastException = allExceptions.lastOrNull(),
            )
        } finally {
            scanMutex.unlock()
        }
    }

    suspend fun saveProgress(
        videoId: Long,
        positionMs: Long,
        durationMs: Long,
        forceWatched: Boolean? = null,
    ) = withContext(Dispatchers.IO) {
        val existing = dao.getProgress(videoId)
        val safeDuration = durationMs.coerceAtLeast(existing?.durationMs ?: 0L)
        val autoWatched = safeDuration > 0L && (positionMs.toFloat() / safeDuration.toFloat()) >= WATCHED_THRESHOLD
        val finalWatched = forceWatched ?: (autoWatched || (existing?.isWatched == true && positionMs >= safeDuration * WATCHED_THRESHOLD))
        val finalPos = if (forceWatched == true) safeDuration else positionMs.coerceAtLeast(0L)
        dao.upsertProgress(
            WatchProgressEntity(
                videoId = videoId,
                positionMs = finalPos,
                durationMs = safeDuration,
                isWatched = finalWatched,
                hideFromContinueWatching = false,
                lastPlayedAt = System.currentTimeMillis(),
            )
        )
        if (finalPos > 0L) {
            preferences.saveLastPlayed(videoId, finalPos)
        }
    }

    suspend fun markWatched(videoId: Long, durationMs: Long, watched: Boolean) = withContext(Dispatchers.IO) {
        val existing = dao.getProgress(videoId)
        val safeDuration = durationMs.coerceAtLeast(existing?.durationMs ?: 0L)
        dao.upsertProgress(
            WatchProgressEntity(
                videoId = videoId,
                positionMs = if (watched) safeDuration else 0L,
                durationMs = safeDuration,
                isWatched = watched,
                hideFromContinueWatching = !watched && (existing?.hideFromContinueWatching ?: false),
                lastPlayedAt = if (watched) System.currentTimeMillis() else 0L,
            )
        )
    }

    suspend fun removeFromContinueWatching(videoId: Long) = withContext(Dispatchers.IO) {
        val existing = dao.getProgress(videoId)
        if (existing != null) {
            dao.hideFromContinueWatching(videoId)
        }
    }

    suspend fun clearWatchHistory() = withContext(Dispatchers.IO) {
        dao.clearAllProgress()
    }

    suspend fun toggleFavorite(contentUri: String): Boolean = withContext(Dispatchers.IO) {
        dao.toggleFavorite(contentUri)
    }

    suspend fun removeFavorite(contentUri: String) = withContext(Dispatchers.IO) {
        dao.deleteFavorite(contentUri)
    }

    // Manual Overrides (survive rescans!)

    suspend fun assignVideoToSeries(
        videoId: Long,
        seriesName: String,
        seasonNumber: Int,
        episodeNumber: Int,
    ) = withContext(Dispatchers.IO) {
        val cleaned = seriesName.trim()
        if (cleaned.isEmpty()) return@withContext
        val key = "manual::${normalizeSeriesKey(cleaned)}"
        dao.upsertVideoOverride(
            VideoOverrideEntity(
                videoId = videoId,
                forceAsMovie = false,
                customSeriesKey = key,
                customSeriesName = cleaned,
                customSeasonNumber = seasonNumber.coerceAtLeast(1),
                customEpisodeNumber = episodeNumber.coerceAtLeast(1),
            )
        )
    }

    suspend fun treatVideoAsMovie(videoId: Long) = withContext(Dispatchers.IO) {
        dao.upsertVideoOverride(
            VideoOverrideEntity(
                videoId = videoId,
                forceAsMovie = true,
                customSeriesKey = null,
                customSeriesName = null,
                customSeasonNumber = null,
                customEpisodeNumber = null,
            )
        )
    }

    suspend fun renameSeries(seriesKey: String, newName: String) = withContext(Dispatchers.IO) {
        val cleaned = newName.trim()
        if (cleaned.isEmpty()) return@withContext
        val existing = dao.getSeriesOverride(seriesKey)
        dao.upsertSeriesOverride(
            SeriesOverrideEntity(
                sourceSeriesKey = seriesKey,
                targetSeriesKey = existing?.targetSeriesKey,
                customName = cleaned,
                splitAsMovies = false,
            )
        )
        val videoOverrides = dao.getVideoOverridesForSeries(seriesKey)
        if (videoOverrides.isNotEmpty()) {
            dao.upsertVideoOverrides(
                videoOverrides.map { it.copy(customSeriesName = cleaned) }
            )
        }
    }

    suspend fun mergeSeries(sourceKey: String, targetKey: String, targetName: String) = withContext(Dispatchers.IO) {
        if (sourceKey == targetKey) return@withContext
        dao.upsertSeriesOverride(
            SeriesOverrideEntity(
                sourceSeriesKey = sourceKey,
                targetSeriesKey = targetKey,
                customName = targetName,
                splitAsMovies = false,
            )
        )
        val indirect = dao.getSeriesOverridesTargeting(sourceKey)
        indirect.forEach { child ->
            dao.upsertSeriesOverride(
                child.copy(targetSeriesKey = targetKey, customName = targetName, splitAsMovies = false)
            )
        }
        val videoOverrides = dao.getVideoOverridesForSeries(sourceKey)
        if (videoOverrides.isNotEmpty()) {
            dao.upsertVideoOverrides(
                videoOverrides.map { it.copy(customSeriesKey = targetKey, customSeriesName = targetName) }
            )
        }
    }

    suspend fun splitSeriesIntoMovies(series: SeriesItem) = withContext(Dispatchers.IO) {
        dao.upsertSeriesOverride(
            SeriesOverrideEntity(
                sourceSeriesKey = series.seriesKey,
                targetSeriesKey = null,
                customName = null,
                splitAsMovies = true,
            )
        )
        val overrides = series.allEpisodes.map { ep ->
            VideoOverrideEntity(
                videoId = ep.id,
                forceAsMovie = true,
            )
        }
        dao.upsertVideoOverrides(overrides)
    }

    internal fun buildSnapshot(
        videos: List<VideoEntity>,
        videoOverrides: List<VideoOverrideEntity>,
        seriesOverrides: List<SeriesOverrideEntity>,
        progressList: List<WatchProgressEntity>,
        favorites: List<FavoriteEntity> = emptyList(),
    ): LibrarySnapshot {
        val favoriteMap = favorites.associateBy { it.contentUri }
        val favoriteUriSet = favoriteMap.keys.toSet()

        // Strictly MediaStore-only: ignore any legacy SOURCE_FOLDER rows if present
        val mediaStoreVideos = videos.filter { it.source != VideoEntity.SOURCE_FOLDER }
        if (mediaStoreVideos.isEmpty()) {
            return LibrarySnapshot(
                favoriteUris = favoriteUriSet,
                rawTotalVideosCount = 0,
            )
        }

        // De-duplicate strictly by contentUri without hiding any distinct video by duration, size, folder, name, or date
        val dedupedVideos = linkedMapOf<String, VideoEntity>().apply {
            for (mv in mediaStoreVideos) {
                putIfAbsent(mv.contentUri, mv)
            }
        }.values.toList()

        val vOverrideMap = videoOverrides.associateBy { it.videoId }
        val sOverrideMap = seriesOverrides.associateBy { it.sourceSeriesKey }
        val progressMap = progressList.associateBy { it.videoId }

        fun folderKeyFor(entity: VideoEntity): String {
            val path = entity.relativePath.ifBlank { entity.folderName }.ifBlank { "Root" }
            return "folder::$path"
        }

        fun folderLabelFor(folderPath: String, vids: List<VideoEntity>): String {
            return vids.firstNotNullOfOrNull { it.folderName.takeIf { n -> n.isNotBlank() && n != "Root" } }
                ?: folderPath.trimEnd('/').substringAfterLast('/').ifBlank { "Root" }
        }

        // Resolve initial grouping key per video (folder-based, respecting manual overrides)
        data class Candidate(
            val entity: VideoEntity,
            val baseItem: VideoItem,
            val targetKey: String?,
            val targetName: String?,
            val isManualSeries: Boolean,
        )

        val candidates = dedupedVideos.map { entity ->
            val progress = progressMap[entity.id]
            val vOverride = vOverrideMap[entity.id]
            val exactTitle = stripFileExtension(entity.displayName)
            val folderKey = folderKeyFor(entity)
            val folderName = entity.folderName.ifBlank {
                entity.relativePath.trimEnd('/').substringAfterLast('/').ifBlank { "Root" }
            }

            var resolvedKey: String?
            var resolvedName: String?
            var hasOverride = false
            var isManualSeries = false

            if (vOverride != null) {
                hasOverride = true
                if (vOverride.forceAsMovie) {
                    resolvedKey = null
                    resolvedName = null
                } else if (!vOverride.customSeriesKey.isNullOrBlank()) {
                    resolvedKey = vOverride.customSeriesKey
                    resolvedName = vOverride.customSeriesName ?: vOverride.customSeriesKey.removePrefix("manual::")
                    isManualSeries = true
                } else {
                    resolvedKey = folderKey
                    resolvedName = folderName
                }
            } else {
                resolvedKey = folderKey
                resolvedName = folderName
            }

            // Apply series-level rename / merge / split overrides
            if (resolvedKey != null) {
                val sOverride = sOverrideMap[resolvedKey]
                if (sOverride != null) {
                    hasOverride = true
                    if (sOverride.splitAsMovies) {
                        resolvedKey = null
                        resolvedName = null
                        isManualSeries = false
                    } else {
                        if (!sOverride.targetSeriesKey.isNullOrBlank()) {
                            val targetKey = sOverride.targetSeriesKey
                            resolvedKey = targetKey
                            resolvedName = sOverride.customName
                                ?: sOverrideMap[targetKey]?.customName
                                ?: resolvedName
                            isManualSeries = true
                        } else if (!sOverride.customName.isNullOrBlank()) {
                            resolvedName = sOverride.customName
                        }
                    }
                }
            }

            val baseItem = VideoItem(
                id = entity.id,
                contentUri = entity.contentUri,
                displayName = entity.displayName,
                title = exactTitle,
                relativePath = entity.relativePath,
                folderName = folderName,
                durationMs = entity.durationMs,
                sizeBytes = entity.sizeBytes,
                dateAddedSec = entity.dateAddedSec,
                width = entity.width,
                height = entity.height,
                filePath = entity.filePath,
                isHiddenFolder = false,
                isPending = entity.isPending,
                source = entity.source,
                positionMs = progress?.positionMs ?: 0L,
                isWatched = progress?.isWatched ?: false,
                hideFromContinueWatching = progress?.hideFromContinueWatching ?: false,
                lastPlayedAt = progress?.lastPlayedAt ?: 0L,
                seriesKey = null,
                seriesName = null,
                seasonNumber = null,
                episodeNumber = null,
                episodeTitle = null,
                hasManualOverride = hasOverride,
                isFavorite = favoriteMap.containsKey(entity.contentUri),
                favoritedAt = favoriteMap[entity.contentUri]?.favoritedAt ?: 0L,
            )

            Candidate(
                entity = entity,
                baseItem = baseItem,
                targetKey = resolvedKey,
                targetName = resolvedName,
                isManualSeries = isManualSeries,
            )
        }

        val grouped = candidates
            .filter { it.targetKey != null }
            .groupBy { it.targetKey!! }

        val moviesList = mutableListOf<VideoItem>()
        val seriesGroups = mutableListOf<SeriesItem>()
        val allResolvedVideos = mutableListOf<VideoItem>()

        // Forced-as-movie videos
        candidates.filter { it.targetKey == null }.forEach { c ->
            moviesList.add(c.baseItem)
            allResolvedVideos.add(c.baseItem)
        }

        for ((groupKey, groupCandidates) in grouped) {
            val anyManual = groupCandidates.any { it.isManualSeries }
            if (groupCandidates.size == 1 && !anyManual) {
                // Single video in a folder -> movie card
                val item = groupCandidates.first().baseItem
                moviesList.add(item)
                allResolvedVideos.add(item)
            } else {
                // 2+ videos in a folder (or manually grouped series) -> series card named after folder/override
                val folderPath = groupCandidates.first().entity.relativePath
                    .ifBlank { groupCandidates.first().entity.folderName }
                    .ifBlank { "Root" }
                val defaultLabel = folderLabelFor(folderPath, groupCandidates.map { it.entity })
                val resolvedTitle = sOverrideMap[groupKey]?.customName?.takeIf { it.isNotBlank() }
                    ?: groupCandidates.firstNotNullOfOrNull { it.targetName?.takeIf { n -> n.isNotBlank() } }
                    ?: defaultLabel

                val sortedVideos = groupCandidates
                    .sortedWith(
                        compareBy<Candidate>(
                            { it.entity.displayName.lowercase() },
                            { it.entity.dateAddedSec },
                        )
                    )
                    .map { c ->
                        c.baseItem.copy(
                            seriesKey = groupKey,
                            seriesName = resolvedTitle,
                            seasonNumber = null,
                            episodeNumber = null,
                            episodeTitle = null,
                        )
                    }

                allResolvedVideos.addAll(sortedVideos)

                val seasons = listOf(
                    SeasonGroup(
                        seasonNumber = 1,
                        episodes = sortedVideos,
                    )
                )

                val totalCount = sortedVideos.size
                val watchedCount = sortedVideos.count { it.isWatched }
                val totalDuration = sortedVideos.sumOf { it.durationMs }
                val totalSize = sortedVideos.sumOf { it.sizeBytes }
                val latestAdded = sortedVideos.maxOfOrNull { it.dateAddedSec } ?: 0L
                val latestVideo = sortedVideos.maxByOrNull { it.dateAddedSec } ?: sortedVideos.last()
                val overallProgress = if (totalDuration > 0L) {
                    (sortedVideos.sumOf { vid ->
                        if (vid.isWatched) vid.durationMs else vid.positionMs.coerceAtMost(vid.durationMs)
                    }.toFloat() / totalDuration.toFloat()).coerceIn(0f, 1f)
                } else {
                    if (totalCount > 0) watchedCount.toFloat() / totalCount else 0f
                }

                val lastPlayed = sortedVideos.filter { it.lastPlayedAt > 0L }.maxByOrNull { it.lastPlayedAt }
                val nextToPlay = when {
                    lastPlayed != null && !lastPlayed.isWatched -> lastPlayed
                    lastPlayed != null -> {
                        val idx = sortedVideos.indexOf(lastPlayed)
                        sortedVideos.getOrNull(idx + 1) ?: sortedVideos.firstOrNull { !it.isWatched } ?: sortedVideos.first()
                    }
                    else -> sortedVideos.firstOrNull { !it.isWatched } ?: sortedVideos.first()
                }

                seriesGroups.add(
                    SeriesItem(
                        seriesKey = groupKey,
                        title = resolvedTitle,
                        seasons = seasons,
                        latestEpisode = latestVideo,
                        totalEpisodes = totalCount,
                        watchedEpisodes = watchedCount,
                        totalDurationMs = totalDuration,
                        totalSizeBytes = totalSize,
                        latestDateAddedSec = latestAdded,
                        overallProgress = overallProgress,
                        nextEpisodeToPlay = nextToPlay,
                        lastPlayedAt = sortedVideos.maxOfOrNull { it.lastPlayedAt } ?: 0L,
                    )
                )
            }
        }

        val sortedMovies = moviesList.sortedWith(compareBy({ it.title.lowercase() }, { it.dateAddedSec }))
        val sortedSeries = seriesGroups.sortedBy { it.title.lowercase() }

        val folders = allResolvedVideos
            .groupBy { it.relativePath.ifBlank { it.folderName }.ifBlank { "Root" } }
            .map { (path, vids) ->
                val sorted = vids.sortedWith(compareBy({ it.displayName.lowercase() }, { it.dateAddedSec }))
                val newest = vids.maxByOrNull { it.dateAddedSec } ?: vids.first()
                FolderItem(
                    folderPath = path,
                    folderName = newest.folderName.ifBlank { "Root" },
                    videos = sorted,
                    thumbnailUri = newest.contentUri,
                    totalSizeBytes = vids.sumOf { it.sizeBytes },
                    totalDurationMs = vids.sumOf { it.durationMs },
                    latestDateAddedSec = vids.maxOfOrNull { it.dateAddedSec } ?: 0L,
                )
            }
            .sortedBy { it.folderName.lowercase() }

        val continueWatching = allResolvedVideos
            .filter { it.isInProgress }
            .sortedByDescending { it.lastPlayedAt }

        val favoritedVideos = allResolvedVideos
            .filter { it.isFavorite }
            .sortedByDescending { it.favoritedAt }

        return LibrarySnapshot(
            allVideos = allResolvedVideos.sortedWith(compareBy({ it.displayName.lowercase() }, { it.dateAddedSec })),
            movies = sortedMovies,
            series = sortedSeries,
            folders = folders,
            continueWatching = continueWatching,
            favorites = favoritedVideos,
            favoriteUris = favoriteUriSet,
            rawTotalVideosCount = dedupedVideos.size,
        )
    }
}
