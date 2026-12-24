package com.example.data.repository

import com.example.data.local.CineVaultDao
import com.example.data.local.PreferencesRepository
import com.example.data.local.SeriesOverrideEntity
import com.example.data.local.VideoEntity
import com.example.data.local.VideoOverrideEntity
import com.example.data.local.WatchProgressEntity
import com.example.data.parser.EpisodeParser
import com.example.data.scanner.FolderTreeScanner
import com.example.data.scanner.MediaStoreScanner
import com.example.data.scanner.ScanDiagnostics
import com.example.data.scanner.ScanProgress
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.flowOn
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext

class LibraryRepository(
    private val dao: CineVaultDao,
    private val scanner: MediaStoreScanner,
    private val folderScanner: FolderTreeScanner,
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
    }

    val libraryFlow: Flow<LibrarySnapshot> = combine(
        dao.observeVideos(),
        dao.observeVideoOverrides(),
        dao.observeSeriesOverrides(),
        dao.observeWatchProgress(),
        preferences.settings,
    ) { videos, videoOverrides, seriesOverrides, progressList, settings ->
        buildSnapshot(
            videos = videos,
            videoOverrides = videoOverrides,
            seriesOverrides = seriesOverrides,
            progressList = progressList,
            hideHiddenFolders = settings.hideHiddenFolders,
            skipShortVideos = settings.skipShortVideos,
            skipPendingItems = settings.skipPendingItems,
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

            val linkedFolders = runCatching {
                preferences.settings.first().linkedFolderUris
            }.onFailure { e ->
                allExceptions.add("Preferences read failed: ${e.javaClass.simpleName}: ${e.message}")
            }.getOrDefault(emptyList())

            // 1. Scan linked folders (needs NO media permission at all!)
            val folderOutcome = if (linkedFolders.isNotEmpty()) {
                try {
                    folderScanner.scanFolders(linkedFolders)
                } catch (e: Exception) {
                    com.example.data.scanner.FolderScanOutcome(
                        emptyList(),
                        listOf("Folder scan crashed: ${e.javaClass.simpleName}: ${e.message}"),
                    )
                }
            } else {
                com.example.data.scanner.FolderScanOutcome(emptyList(), emptyList())
            }
            allExceptions.addAll(folderOutcome.exceptions)
            runCatching {
                dao.replaceVideosForSource(VideoEntity.SOURCE_FOLDER, folderOutcome.videos)
            }.onFailure { e ->
                allExceptions.add("Saving folder videos failed: ${e.javaClass.simpleName}: ${e.message}")
            }

            // 2. Scan MediaStore if permitted (or record real header & exception if not)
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
                            scannedCount = folderOutcome.videos.size,
                            totalCount = folderOutcome.videos.size,
                            lastRawRowCount = 0,
                            lastScanVolumeCount = 0,
                            hasCompletedInitialScan = true,
                        )
                    )
                    com.example.data.scanner.ScanOutcome(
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
                        scannedCount = folderOutcome.videos.size,
                        totalCount = folderOutcome.videos.size,
                        lastRawRowCount = 0,
                        lastScanVolumeCount = 0,
                        hasCompletedInitialScan = true,
                    )
                )
                com.example.data.scanner.ScanOutcome(
                    videos = emptyList(),
                    diagnostics = scanner.buildDiagnosticsHeader().copy(
                        lastScanTimestampMs = System.currentTimeMillis(),
                    ),
                )
            }

            _diagnostics.value = mediaOutcome.diagnostics.copy(
                folderVideosCount = folderOutcome.videos.size,
                linkedFoldersCount = linkedFolders.size,
                exceptions = allExceptions,
                lastException = allExceptions.lastOrNull(),
            )
        } finally {
            scanMutex.unlock()
        }
    }

    suspend fun rescanFoldersOnly(onProgress: (ScanProgress) -> Unit) = withContext(Dispatchers.IO) {
        scanMutex.withLock {
            val current = _diagnostics.value
            val extraExceptions = mutableListOf<String>()
            val linkedFolders = runCatching {
                preferences.settings.first().linkedFolderUris
            }.onFailure { e ->
                extraExceptions.add("Preferences read failed: ${e.javaClass.simpleName}: ${e.message}")
            }.getOrDefault(emptyList())

            val outcome = try {
                folderScanner.scanFolders(linkedFolders)
            } catch (e: Exception) {
                com.example.data.scanner.FolderScanOutcome(
                    emptyList(),
                    listOf("Folder scan crashed: ${e.javaClass.simpleName}: ${e.message}"),
                )
            }
            runCatching {
                dao.replaceVideosForSource(VideoEntity.SOURCE_FOLDER, outcome.videos)
            }.onFailure { e ->
                extraExceptions.add("Saving folder videos failed: ${e.javaClass.simpleName}: ${e.message}")
            }
            val mergedExceptions = (current.exceptions + outcome.exceptions + extraExceptions).distinct()
            _diagnostics.value = current.copy(
                folderVideosCount = outcome.videos.size,
                linkedFoldersCount = linkedFolders.size,
                exceptions = mergedExceptions,
                lastException = mergedExceptions.lastOrNull(),
                lastScanTimestampMs = System.currentTimeMillis(),
            )
            onProgress(
                ScanProgress(
                    isScanning = false,
                    scannedCount = outcome.videos.size,
                    totalCount = outcome.videos.size,
                    lastRawRowCount = maxOf(current.rawVolumeExternalCount ?: 0, outcome.videos.size),
                    lastScanVolumeCount = current.externalVolumeNames.size.coerceAtLeast(1),
                    hasCompletedInitialScan = true,
                )
            )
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

    // Manual Overrides (survive rescans!)

    suspend fun assignVideoToSeries(
        videoId: Long,
        seriesName: String,
        seasonNumber: Int,
        episodeNumber: Int,
    ) = withContext(Dispatchers.IO) {
        val cleaned = seriesName.trim()
        if (cleaned.isEmpty()) return@withContext
        val key = EpisodeParser.normalizeKey(cleaned)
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
        // Also update any video overrides pointing directly to this series key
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
        // Flatten any chains targeting sourceKey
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

    private fun buildSnapshot(
        videos: List<VideoEntity>,
        videoOverrides: List<VideoOverrideEntity>,
        seriesOverrides: List<SeriesOverrideEntity>,
        progressList: List<WatchProgressEntity>,
        hideHiddenFolders: Boolean,
        skipShortVideos: Boolean,
        skipPendingItems: Boolean,
    ): LibrarySnapshot {
        if (videos.isEmpty()) {
            return LibrarySnapshot(rawTotalVideosCount = 0)
        }
        // Merge both sources de-duplicated by URI (and name+size fallback), with FOLDER taking priority!
        val folderVideos = videos.filter { it.source == VideoEntity.SOURCE_FOLDER }
        val mediaStoreVideos = videos.filter { it.source != VideoEntity.SOURCE_FOLDER }
        val merged = linkedMapOf<String, VideoEntity>()
        val seenNameSize = mutableSetOf<String>()
        for (fv in folderVideos) {
            merged[fv.contentUri] = fv
            if (fv.sizeBytes > 0L) {
                seenNameSize.add("${fv.displayName.lowercase()}|${fv.sizeBytes}")
            }
        }
        for (mv in mediaStoreVideos) {
            val sig = "${mv.displayName.lowercase()}|${mv.sizeBytes}"
            if (!merged.containsKey(mv.contentUri) && !(mv.sizeBytes > 0L && sig in seenNameSize)) {
                merged[mv.contentUri] = mv
            }
        }
        val dedupedVideos = merged.values.toList()

        val visibleVideos = dedupedVideos.filter { entity ->
            if (hideHiddenFolders && entity.isHiddenFolder) return@filter false
            if (skipShortVideos && entity.durationMs in 1L until MediaStoreScanner.SHORT_VIDEO_THRESHOLD_MS) return@filter false
            if (skipPendingItems && entity.isPending) return@filter false
            true
        }
        val vOverrideMap = videoOverrides.associateBy { it.videoId }
        val sOverrideMap = seriesOverrides.associateBy { it.sourceSeriesKey }
        val progressMap = progressList.associateBy { it.videoId }

        val resolvedVideos = visibleVideos.map { entity ->
            val progress = progressMap[entity.id]
            val vOverride = vOverrideMap[entity.id]
            // Always derive series info from filename only so cached rows pick up parser fixes immediately.
            val liveParsed = EpisodeParser.parse(entity.displayName)

            var effectiveSeriesKey: String? = null
            var effectiveSeriesName: String? = null
            var effectiveSeason: Int? = null
            var effectiveEpisode: Int? = null
            var hasOverride = false

            if (vOverride != null) {
                hasOverride = true
                if (!vOverride.forceAsMovie && !vOverride.customSeriesKey.isNullOrBlank()) {
                    effectiveSeriesKey = vOverride.customSeriesKey
                    effectiveSeriesName = vOverride.customSeriesName ?: vOverride.customSeriesKey
                    effectiveSeason = vOverride.customSeasonNumber ?: 1
                    effectiveEpisode = vOverride.customEpisodeNumber ?: 1
                }
            } else if (liveParsed.isEpisode && !liveParsed.seriesNormalizedKey.isNullOrBlank()) {
                val sOverride = sOverrideMap[liveParsed.seriesNormalizedKey]
                if (sOverride?.splitAsMovies == true) {
                    hasOverride = true
                } else {
                    effectiveSeriesKey = liveParsed.seriesNormalizedKey
                    effectiveSeriesName = liveParsed.seriesName ?: liveParsed.displayTitle
                    effectiveSeason = liveParsed.seasonNumber ?: 1
                    effectiveEpisode = liveParsed.episodeNumber ?: 1
                }
            }

            // Apply series-level merge/rename chains
            if (effectiveSeriesKey != null) {
                val sOverride = sOverrideMap[effectiveSeriesKey]
                if (sOverride != null) {
                    if (sOverride.splitAsMovies) {
                        effectiveSeriesKey = null
                        effectiveSeriesName = null
                        effectiveSeason = null
                        effectiveEpisode = null
                    } else {
                        if (!sOverride.targetSeriesKey.isNullOrBlank()) {
                            effectiveSeriesKey = sOverride.targetSeriesKey
                            effectiveSeriesName = sOverride.customName
                                ?: sOverrideMap[sOverride.targetSeriesKey]?.customName
                                ?: effectiveSeriesName
                        } else if (!sOverride.customName.isNullOrBlank()) {
                            effectiveSeriesName = sOverride.customName
                        }
                    }
                }
            }

            val isEpisode = effectiveSeriesKey != null
            val displayTitle = when {
                isEpisode -> liveParsed.episodeTitle ?: EpisodeParser.cleanText(
                    entity.displayName.substringBeforeLast('.')
                ).ifBlank { "Episode ${effectiveEpisode ?: 1}" }
                else -> liveParsed.displayTitle.ifBlank { entity.displayName }
            }

            VideoItem(
                id = entity.id,
                contentUri = entity.contentUri,
                displayName = entity.displayName,
                title = displayTitle,
                relativePath = entity.relativePath,
                folderName = entity.folderName,
                durationMs = entity.durationMs,
                sizeBytes = entity.sizeBytes,
                dateAddedSec = entity.dateAddedSec,
                width = entity.width,
                height = entity.height,
                filePath = entity.filePath,
                isHiddenFolder = entity.isHiddenFolder,
                isPending = entity.isPending,
                source = entity.source,
                positionMs = progress?.positionMs ?: 0L,
                isWatched = progress?.isWatched ?: false,
                hideFromContinueWatching = progress?.hideFromContinueWatching ?: false,
                lastPlayedAt = progress?.lastPlayedAt ?: 0L,
                seriesKey = effectiveSeriesKey,
                seriesName = effectiveSeriesName,
                seasonNumber = effectiveSeason,
                episodeNumber = effectiveEpisode,
                episodeTitle = liveParsed.episodeTitle,
                hasManualOverride = hasOverride,
            )
        }

        val movies = resolvedVideos.filterNot { it.isEpisode }

        // Group every folder containing videos as one series card.
        // Filename patterns are kept strictly as a bonus for season/episode ordering inside each folder.
        val parsedById = visibleVideos.associate { it.id to EpisodeParser.parse(it.displayName) }
        val seriesGroups = resolvedVideos
            .groupBy { it.relativePath.ifBlank { it.folderName }.ifBlank { "Videos" } }
            .map { (folderPath, rawFolderVideos) ->
                val folderKey = "folder::$folderPath"
                val folderName = rawFolderVideos.firstNotNullOfOrNull { it.folderName.takeIf { n -> n.isNotBlank() } }
                    ?: folderPath.trimEnd('/').substringAfterLast('/').ifBlank { "Videos" }
                val resolvedTitle = sOverrideMap[folderKey]?.customName?.takeIf { it.isNotBlank() }
                    ?: folderName

                val orderedRaw = rawFolderVideos.sortedWith(
                    compareBy<VideoItem>(
                        { if (it.isEpisode) 0 else 1 },
                        { if (it.isEpisode) (it.seasonNumber ?: 1) else 1 },
                        { if (it.isEpisode) (it.episodeNumber ?: Int.MAX_VALUE) else Int.MAX_VALUE },
                        { it.displayName.lowercase() },
                        { it.dateAddedSec },
                    )
                )

                val enrichedEpisodes = orderedRaw.mapIndexed { idx, vid ->
                    val parsed = parsedById[vid.id]
                    val hasBonusPattern = vid.isEpisode && vid.episodeNumber != null
                    val epNum = if (hasBonusPattern) vid.episodeNumber!! else idx + 1
                    val seasonNum = if (hasBonusPattern) (vid.seasonNumber ?: 1) else 1
                    val epTitle = if (hasBonusPattern) {
                        parsed?.episodeTitle?.takeIf { it.isNotBlank() } ?: "Episode $epNum"
                    } else {
                        "Episode ${idx + 1}"
                    }
                    vid.copy(
                        seriesKey = folderKey,
                        seriesName = resolvedTitle,
                        seasonNumber = seasonNum,
                        episodeNumber = epNum,
                        title = epTitle,
                    )
                }

                val seasons = enrichedEpisodes
                    .groupBy { it.seasonNumber ?: 1 }
                    .toSortedMap()
                    .map { (seasonNum, seasonEps) ->
                        SeasonGroup(
                            seasonNumber = seasonNum,
                            episodes = seasonEps,
                        )
                    }

                val flatOrdered = seasons.flatMap { it.episodes }
                val totalEps = flatOrdered.size
                val watchedEps = flatOrdered.count { it.isWatched }
                val totalDuration = flatOrdered.sumOf { it.durationMs }
                val totalSize = flatOrdered.sumOf { it.sizeBytes }
                val latestAdded = flatOrdered.maxOfOrNull { it.dateAddedSec } ?: 0L
                val latestEpisode = flatOrdered.maxByOrNull { it.dateAddedSec } ?: flatOrdered.last()
                val overallProgress = if (totalDuration > 0L) {
                    (flatOrdered.sumOf { ep ->
                        if (ep.isWatched) ep.durationMs else ep.positionMs.coerceAtMost(ep.durationMs)
                    }.toFloat() / totalDuration.toFloat()).coerceIn(0f, 1f)
                } else {
                    if (totalEps > 0) watchedEps.toFloat() / totalEps else 0f
                }

                val lastPlayedEp = flatOrdered.filter { it.lastPlayedAt > 0L }.maxByOrNull { it.lastPlayedAt }
                val nextToPlay = when {
                    lastPlayedEp != null && !lastPlayedEp.isWatched -> lastPlayedEp
                    lastPlayedEp != null -> {
                        val idx = flatOrdered.indexOf(lastPlayedEp)
                        flatOrdered.getOrNull(idx + 1) ?: flatOrdered.firstOrNull { !it.isWatched } ?: flatOrdered.first()
                    }
                    else -> flatOrdered.firstOrNull { !it.isWatched } ?: flatOrdered.first()
                }

                SeriesItem(
                    seriesKey = folderKey,
                    title = resolvedTitle,
                    seasons = seasons,
                    latestEpisode = latestEpisode,
                    totalEpisodes = totalEps,
                    watchedEpisodes = watchedEps,
                    totalDurationMs = totalDuration,
                    totalSizeBytes = totalSize,
                    latestDateAddedSec = latestAdded,
                    overallProgress = overallProgress,
                    nextEpisodeToPlay = nextToPlay,
                    lastPlayedAt = flatOrdered.maxOfOrNull { it.lastPlayedAt } ?: 0L,
                )
            }
            .sortedBy { it.title.lowercase() }

        val folders = resolvedVideos
            .groupBy { it.relativePath.ifBlank { it.folderName } }
            .map { (path, vids) ->
                val sorted = vids.sortedWith(compareBy({ it.displayName.lowercase() }, { it.dateAddedSec }))
                val newest = vids.maxByOrNull { it.dateAddedSec } ?: vids.first()
                FolderItem(
                    folderPath = path,
                    folderName = newest.folderName.ifBlank { "Videos" },
                    videos = sorted,
                    thumbnailUri = newest.contentUri,
                    totalSizeBytes = vids.sumOf { it.sizeBytes },
                    totalDurationMs = vids.sumOf { it.durationMs },
                    latestDateAddedSec = vids.maxOfOrNull { it.dateAddedSec } ?: 0L,
                )
            }
            .sortedBy { it.folderName.lowercase() }

        val continueWatching = resolvedVideos
            .filter { it.isInProgress }
            .sortedByDescending { it.lastPlayedAt }

        return LibrarySnapshot(
            allVideos = resolvedVideos,
            movies = movies,
            series = seriesGroups,
            folders = folders,
            continueWatching = continueWatching,
            rawTotalVideosCount = dedupedVideos.size,
        )
    }
}
