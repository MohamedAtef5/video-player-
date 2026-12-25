package com.example.player

import android.content.Context
import android.net.Uri
import android.os.Build
import android.os.Bundle
import androidx.annotation.OptIn
import androidx.lifecycle.SavedStateHandle
import androidx.media3.common.AudioAttributes
import androidx.media3.common.C
import androidx.media3.common.MediaItem
import androidx.media3.common.MimeTypes
import androidx.media3.common.PlaybackException
import androidx.media3.common.PlaybackParameters
import androidx.media3.common.Player
import androidx.media3.common.TrackSelectionOverride
import androidx.media3.common.Tracks
import androidx.media3.common.util.UnstableApi
import androidx.media3.exoplayer.DefaultRenderersFactory
import androidx.media3.exoplayer.ExoPlayer
import androidx.media3.exoplayer.mediacodec.MediaCodecDecoderException
import androidx.media3.exoplayer.mediacodec.MediaCodecRenderer
import com.example.data.repository.AspectMode
import com.example.data.repository.LibraryRepository
import com.example.data.repository.TrackOption
import com.example.data.repository.VideoItem
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import java.io.File
import java.io.FileNotFoundException

data class PlayerUiState(
    val currentVideo: VideoItem? = null,
    val queue: List<VideoItem> = emptyList(),
    val queueIndex: Int = -1,
    val isExpanded: Boolean = false,
    val isMinimized: Boolean = false,
    val isPlaying: Boolean = false,
    val isBuffering: Boolean = false,
    val positionMs: Long = 0L,
    val bufferedPositionMs: Long = 0L,
    val durationMs: Long = 0L,
    val playbackSpeed: Float = 1.0f,
    val aspectMode: AspectMode = AspectMode.FIT,
    val isLocked: Boolean = false,
    val isFullscreenLandscape: Boolean = false,
    val isTrueFullscreen: Boolean = false,
    val errorMessage: String? = null,
    val subtitleTracks: List<TrackOption> = emptyList(),
    val audioTracks: List<TrackOption> = emptyList(),
    val subtitlesDisabled: Boolean = false,
    val nextEpisodeCountdownSec: Int? = null,
    val playerGeneration: Int = 0,
) {
    val hasActiveVideo: Boolean get() = currentVideo != null
    val hasNext: Boolean get() = queueIndex >= 0 && queueIndex < queue.lastIndex
    val hasPrevious: Boolean get() = queueIndex > 0
    val nextVideo: VideoItem? get() = queue.getOrNull(queueIndex + 1)
    val previousVideo: VideoItem? get() = queue.getOrNull(queueIndex - 1)
    val progressFraction: Float
        get() = if (durationMs <= 0L) 0f else (positionMs.toFloat() / durationMs.toFloat()).coerceIn(0f, 1f)
    val bufferedFraction: Float
        get() = if (durationMs <= 0L) 0f else (bufferedPositionMs.toFloat() / durationMs.toFloat()).coerceIn(0f, 1f)
}

@OptIn(UnstableApi::class)
class PlaybackController(
    private val context: Context,
    private val repository: LibraryRepository,
    private val savedStateHandle: SavedStateHandle,
    private val scope: CoroutineScope,
    private val getResumeEnabled: () -> Boolean,
    private val getAutoPlayNext: () -> Boolean,
    private val getDefaultSpeed: () -> Float,
) {
    companion object {
        private const val KEY_VIDEO_ID = "playback_video_id"
        private const val KEY_POSITION_MS = "playback_position_ms"
        private const val KEY_WAS_PLAYING = "playback_was_playing"
        private const val KEY_MINIMIZED = "playback_minimized"
        private const val KEY_EXPANDED = "playback_expanded"
        private const val SAVE_INTERVAL_MS = 5_000L
        val SPEED_OPTIONS = listOf(0.5f, 0.75f, 1.0f, 1.25f, 1.5f, 2.0f)
    }

    private val _state = MutableStateFlow(PlayerUiState())
    val state: StateFlow<PlayerUiState> = _state.asStateFlow()

    var exoPlayer: ExoPlayer = buildExoPlayer()
        private set
    private var isPlayerReleased: Boolean = false

    private var positionTickerJob: Job? = null
    private var periodicSaveJob: Job? = null
    private var countdownJob: Job? = null
    private var lastSavedPositionMs: Long = -1L

    private val playerListener = object : Player.Listener {
        override fun onIsPlayingChanged(isPlaying: Boolean) {
            _state.update { it.copy(isPlaying = isPlaying) }
            if (isPlaying) {
                startPositionTicker()
                startPeriodicSave()
                cancelCountdown()
            } else {
                stopPeriodicSave()
                saveCurrentPositionNow()
            }
            savedStateHandle[KEY_WAS_PLAYING] = isPlaying
        }

        override fun onPlaybackStateChanged(playbackState: Int) {
            when (playbackState) {
                Player.STATE_BUFFERING -> _state.update { it.copy(isBuffering = true) }
                Player.STATE_READY -> {
                    val dur = exoPlayer.duration.takeIf { it > 0L && it != C.TIME_UNSET }
                        ?: _state.value.currentVideo?.durationMs ?: 0L
                    _state.update {
                        it.copy(
                            isBuffering = false,
                            durationMs = dur,
                            errorMessage = null,
                        )
                    }
                    refreshTracks()
                }
                Player.STATE_ENDED -> {
                    _state.update { it.copy(isBuffering = false, isPlaying = false) }
                    val video = _state.value.currentVideo
                    if (video != null) {
                        val dur = exoPlayer.duration.takeIf { it > 0L && it != C.TIME_UNSET } ?: video.durationMs
                        scope.launch {
                            repository.saveProgress(video.id, dur, dur, forceWatched = true)
                        }
                    }
                    if (_state.value.hasNext && getAutoPlayNext()) {
                        startNextEpisodeCountdown()
                    }
                }
                Player.STATE_IDLE -> _state.update { it.copy(isBuffering = false) }
            }
        }

        override fun onTracksChanged(tracks: Tracks) {
            refreshTracks(tracks)
        }

        override fun onPlaybackParametersChanged(playbackParameters: PlaybackParameters) {
            _state.update { it.copy(playbackSpeed = playbackParameters.speed) }
        }

        override fun onPlayerError(error: PlaybackException) {
            val message = classifyError(error)
            _state.update {
                it.copy(
                    isBuffering = false,
                    isPlaying = false,
                    errorMessage = message,
                )
            }
        }
    }

    init {
        exoPlayer.addListener(playerListener)
    }

    private fun ensureExoPlayer(): ExoPlayer {
        if (isPlayerReleased) {
            exoPlayer = buildExoPlayer()
            exoPlayer.addListener(playerListener)
            isPlayerReleased = false
            _state.update { it.copy(playerGeneration = it.playerGeneration + 1) }
        }
        return exoPlayer
    }

    private fun buildExoPlayer(): ExoPlayer {
        val renderersFactory = DefaultRenderersFactory(context)
            .setExtensionRendererMode(DefaultRenderersFactory.EXTENSION_RENDERER_MODE_ON)
        val audioAttributes = AudioAttributes.Builder()
            .setUsage(C.USAGE_MEDIA)
            .setContentType(C.AUDIO_CONTENT_TYPE_MOVIE)
            .build()
        return ExoPlayer.Builder(context, renderersFactory)
            .setAudioAttributes(audioAttributes, /* handleAudioFocus = */ true)
            .setHandleAudioBecomingNoisy(true)
            .build()
    }

    fun restoreFromSavedStateIfNeeded(allVideos: List<VideoItem>) {
        if (_state.value.currentVideo != null) return
        val savedId = savedStateHandle.get<Long>(KEY_VIDEO_ID) ?: return
        val video = allVideos.firstOrNull { it.id == savedId } ?: return
        val savedPos = savedStateHandle.get<Long>(KEY_POSITION_MS) ?: video.positionMs
        val wasPlaying = savedStateHandle.get<Boolean>(KEY_WAS_PLAYING) ?: false
        val wasMinimized = savedStateHandle.get<Boolean>(KEY_MINIMIZED) ?: false
        val wasExpanded = savedStateHandle.get<Boolean>(KEY_EXPANDED) ?: false
        if (!wasExpanded && !wasMinimized) return
        loadVideoInternal(
            video = video,
            queue = listOf(video),
            startPositionMs = savedPos,
            autoPlay = wasPlaying,
            expand = wasExpanded,
            minimize = wasMinimized,
        )
    }

    fun playVideo(
        video: VideoItem,
        queue: List<VideoItem> = listOf(video),
        startExpanded: Boolean = true,
        forceStartFromBeginning: Boolean = false,
        preserveOrientation: Boolean = false,
    ) {
        // Save previous video position immediately before replacing
        saveCurrentPositionNow()
        cancelCountdown()

        val resumePos = when {
            forceStartFromBeginning -> 0L
            !getResumeEnabled() -> 0L
            video.isWatched -> 0L
            video.positionMs > 2_000L && video.durationMs > 0L && video.positionMs < (video.durationMs * 0.90).toLong() -> video.positionMs
            else -> 0L
        }

        val effectiveQueue = if (queue.any { it.id == video.id }) queue else listOf(video)
        loadVideoInternal(
            video = video,
            queue = effectiveQueue,
            startPositionMs = resumePos,
            autoPlay = true,
            expand = startExpanded,
            minimize = !startExpanded,
            preserveOrientation = preserveOrientation,
        )
    }

    fun playInMiniPlayer(video: VideoItem, queue: List<VideoItem>) {
        playVideo(video = video, queue = queue, startExpanded = false)
    }

    private fun loadVideoInternal(
        video: VideoItem,
        queue: List<VideoItem>,
        startPositionMs: Long,
        autoPlay: Boolean,
        expand: Boolean,
        minimize: Boolean,
        preserveOrientation: Boolean = false,
    ) {
        val index = queue.indexOfFirst { it.id == video.id }.coerceAtLeast(0)
        val speed = getDefaultSpeed()

        _state.update {
            it.copy(
                currentVideo = video,
                queue = queue,
                queueIndex = index,
                isExpanded = expand,
                isMinimized = minimize,
                isBuffering = true,
                positionMs = startPositionMs,
                bufferedPositionMs = startPositionMs,
                durationMs = video.durationMs,
                playbackSpeed = speed,
                errorMessage = null,
                nextEpisodeCountdownSec = null,
                isLocked = false,
                subtitlesDisabled = false,
                isFullscreenLandscape = if (preserveOrientation) it.isFullscreenLandscape else false,
                isTrueFullscreen = if (preserveOrientation) it.isTrueFullscreen else false,
            )
        }

        savedStateHandle[KEY_VIDEO_ID] = video.id
        savedStateHandle[KEY_POSITION_MS] = startPositionMs
        savedStateHandle[KEY_EXPANDED] = expand
        savedStateHandle[KEY_MINIMIZED] = minimize
        savedStateHandle[KEY_WAS_PLAYING] = autoPlay

        val activePlayer = ensureExoPlayer()
        val mediaItem = buildMediaItemWithSubtitles(video)
        activePlayer.stop()
        activePlayer.setMediaItem(mediaItem, startPositionMs)
        activePlayer.playbackParameters = PlaybackParameters(speed)
        activePlayer.prepare()
        activePlayer.playWhenReady = autoPlay
        startPositionTicker()
    }

    private fun buildMediaItemWithSubtitles(video: VideoItem): MediaItem {
        val builder = MediaItem.Builder()
            .setMediaId(video.id.toString())
            .setUri(Uri.parse(video.contentUri))

        val subtitleConfigs = findSiblingSubtitles(video)
        if (subtitleConfigs.isNotEmpty()) {
            builder.setSubtitleConfigurations(subtitleConfigs)
        }
        return builder.build()
    }

    private fun findSiblingSubtitles(video: VideoItem): List<MediaItem.SubtitleConfiguration> {
        if (video.filePath.isBlank()) return emptyList()
        return runCatching {
            val videoFile = File(video.filePath)
            val parentDir = videoFile.parentFile ?: return emptyList()
            if (!parentDir.exists() || !parentDir.isDirectory) return emptyList()

            val baseName = videoFile.nameWithoutExtension
            val srtFiles = parentDir.listFiles { f ->
                f.isFile && f.extension.equals("srt", ignoreCase = true)
            } ?: return emptyList()

            // Prioritize matching basename first, then any other .srt in the same folder
            val matching = srtFiles.filter {
                it.nameWithoutExtension.equals(baseName, ignoreCase = true) ||
                    it.nameWithoutExtension.startsWith("$baseName.", ignoreCase = true)
            }.sortedBy { it.name.lowercase() }

            val others = srtFiles.filterNot { it in matching }.sortedBy { it.name.lowercase() }
            (matching + others).take(5).mapIndexed { idx, file ->
                val suffix = file.nameWithoutExtension.removePrefix(baseName).trimStart('.', '_', '-', ' ')
                val label = when {
                    suffix.isNotBlank() && file in matching -> "SRT ($suffix)"
                    else -> file.nameWithoutExtension
                }
                MediaItem.SubtitleConfiguration.Builder(Uri.fromFile(file))
                    .setMimeType(MimeTypes.APPLICATION_SUBRIP)
                    .setLabel(label)
                    .setLanguage(suffix.takeIf { it.length in 2..3 })
                    .setSelectionFlags(if (idx == 0 && file in matching) C.SELECTION_FLAG_DEFAULT else 0)
                    .build()
            }
        }.getOrDefault(emptyList())
    }

    fun togglePlayPause() {
        if (isPlayerReleased) return
        cancelCountdown()
        if (exoPlayer.playbackState == Player.STATE_ENDED) {
            exoPlayer.seekTo(0L)
            exoPlayer.playWhenReady = true
            return
        }
        if (exoPlayer.isPlaying) {
            exoPlayer.pause()
        } else {
            exoPlayer.play()
        }
    }

    fun pause() {
        if (isPlayerReleased) return
        cancelCountdown()
        exoPlayer.playWhenReady = false
        exoPlayer.pause()
        savedStateHandle[KEY_WAS_PLAYING] = false
        saveCurrentPositionNow()
    }

    fun seekTo(positionMs: Long) {
        val duration = exoPlayer.duration.takeIf { it > 0L && it != C.TIME_UNSET }
            ?: _state.value.durationMs
        val clamped = if (duration > 0L) positionMs.coerceIn(0L, duration) else positionMs.coerceAtLeast(0L)
        exoPlayer.seekTo(clamped)
        _state.update { it.copy(positionMs = clamped) }
        savedStateHandle[KEY_POSITION_MS] = clamped
        cancelCountdown()
    }

    fun seekBy(deltaMs: Long) {
        seekTo(exoPlayer.currentPosition + deltaMs)
    }

    fun setPlaybackSpeed(speed: Float) {
        val safe = speed.coerceIn(0.25f, 3.0f)
        exoPlayer.playbackParameters = PlaybackParameters(safe)
        _state.update { it.copy(playbackSpeed = safe) }
    }

    fun cycleAspectMode() {
        val next = when (_state.value.aspectMode) {
            AspectMode.FIT -> AspectMode.FILL
            AspectMode.FILL -> AspectMode.ZOOM
            AspectMode.ZOOM -> AspectMode.FIT
        }
        _state.update { it.copy(aspectMode = next) }
    }

    fun setAspectMode(mode: AspectMode) {
        _state.update { it.copy(aspectMode = mode) }
    }

    fun toggleLock() {
        _state.update { it.copy(isLocked = !it.isLocked) }
    }

    fun setFullscreenLandscape(landscape: Boolean) {
        _state.update {
            it.copy(
                isFullscreenLandscape = landscape,
                isTrueFullscreen = if (!landscape) false else it.isTrueFullscreen,
            )
        }
    }

    fun setTrueFullscreen(fullscreen: Boolean) {
        _state.update { it.copy(isTrueFullscreen = fullscreen) }
    }

    fun toggleTrueFullscreen() {
        _state.update { it.copy(isTrueFullscreen = !it.isTrueFullscreen) }
    }

    fun minimizePlayer() {
        _state.update {
            it.copy(
                isExpanded = false,
                isMinimized = true,
                isLocked = false,
                isFullscreenLandscape = false,
                isTrueFullscreen = false,
            )
        }
        savedStateHandle[KEY_EXPANDED] = false
        savedStateHandle[KEY_MINIMIZED] = true
    }

    fun expandPlayer() {
        if (_state.value.currentVideo == null) return
        _state.update {
            it.copy(
                isExpanded = true,
                isMinimized = false,
                isFullscreenLandscape = false,
                isTrueFullscreen = false,
            )
        }
        savedStateHandle[KEY_EXPANDED] = true
        savedStateHandle[KEY_MINIMIZED] = false
    }

    fun closePlayer() {
        cancelCountdown()
        saveCurrentPositionNow()
        stopPositionTicker()
        stopPeriodicSave()
        if (!isPlayerReleased) {
            exoPlayer.stop()
            exoPlayer.clearMediaItems()
        }
        val nextGen = _state.value.playerGeneration
        _state.update { PlayerUiState(playerGeneration = nextGen) }
        savedStateHandle.remove<Long>(KEY_VIDEO_ID)
        savedStateHandle[KEY_POSITION_MS] = 0L
        savedStateHandle[KEY_WAS_PLAYING] = false
        savedStateHandle[KEY_EXPANDED] = false
        savedStateHandle[KEY_MINIMIZED] = false
    }

    /**
     * Stops playback completely, saves progress, clears media items, and releases ExoPlayer
     * so no audio or decoder keeps running after PiP is closed or dismissed.
     */
    fun closeAndReleasePlayer() {
        cancelCountdown()
        saveCurrentPositionNow()
        stopPositionTicker()
        stopPeriodicSave()
        if (!isPlayerReleased) {
            isPlayerReleased = true
            runCatching {
                exoPlayer.playWhenReady = false
                exoPlayer.stop()
                exoPlayer.clearMediaItems()
                exoPlayer.removeListener(playerListener)
                exoPlayer.release()
            }
        }
        val nextGen = _state.value.playerGeneration + 1
        _state.update { PlayerUiState(playerGeneration = nextGen) }
        savedStateHandle.remove<Long>(KEY_VIDEO_ID)
        savedStateHandle[KEY_POSITION_MS] = 0L
        savedStateHandle[KEY_WAS_PLAYING] = false
        savedStateHandle[KEY_EXPANDED] = false
        savedStateHandle[KEY_MINIMIZED] = false
    }

    fun playNextEpisode() {
        cancelCountdown()
        val next = _state.value.nextVideo ?: return
        playVideo(
            next,
            _state.value.queue,
            startExpanded = _state.value.isExpanded,
            forceStartFromBeginning = true,
            preserveOrientation = true,
        )
    }

    fun playPreviousEpisode() {
        cancelCountdown()
        val currentPos = exoPlayer.currentPosition
        if (currentPos > 5_000L && !_state.value.hasPrevious) {
            seekTo(0L)
            return
        }
        val prev = _state.value.previousVideo ?: run {
            seekTo(0L)
            return
        }
        playVideo(
            prev,
            _state.value.queue,
            startExpanded = _state.value.isExpanded,
            forceStartFromBeginning = true,
            preserveOrientation = true,
        )
    }

    fun selectSubtitleTrack(option: TrackOption?) {
        val currentParams = exoPlayer.trackSelectionParameters
        if (option == null) {
            exoPlayer.trackSelectionParameters = currentParams
                .buildUpon()
                .setTrackTypeDisabled(C.TRACK_TYPE_TEXT, true)
                .clearOverridesOfType(C.TRACK_TYPE_TEXT)
                .build()
            _state.update { it.copy(subtitlesDisabled = true) }
        } else {
            val group = exoPlayer.currentTracks.groups.getOrNull(option.groupIndex) ?: return
            exoPlayer.trackSelectionParameters = currentParams
                .buildUpon()
                .setTrackTypeDisabled(C.TRACK_TYPE_TEXT, false)
                .setOverrideForType(TrackSelectionOverride(group.mediaTrackGroup, option.trackIndex))
                .build()
            _state.update { it.copy(subtitlesDisabled = false) }
        }
        refreshTracks()
    }

    fun selectAudioTrack(option: TrackOption) {
        val group = exoPlayer.currentTracks.groups.getOrNull(option.groupIndex) ?: return
        exoPlayer.trackSelectionParameters = exoPlayer.trackSelectionParameters
            .buildUpon()
            .setOverrideForType(TrackSelectionOverride(group.mediaTrackGroup, option.trackIndex))
            .build()
        refreshTracks()
    }

    fun cancelCountdown() {
        countdownJob?.cancel()
        countdownJob = null
        _state.update { it.copy(nextEpisodeCountdownSec = null) }
    }

    private fun startNextEpisodeCountdown() {
        cancelCountdown()
        countdownJob = scope.launch {
            for (sec in 5 downTo 1) {
                _state.update { it.copy(nextEpisodeCountdownSec = sec) }
                delay(1_000L)
            }
            _state.update { it.copy(nextEpisodeCountdownSec = null) }
            if (_state.value.hasNext) {
                playNextEpisode()
            }
        }
    }

    private fun startPositionTicker() {
        if (positionTickerJob?.isActive == true) return
        positionTickerJob = scope.launch {
            while (isActive) {
                if (_state.value.currentVideo != null) {
                    val pos = exoPlayer.currentPosition.coerceAtLeast(0L)
                    val buf = exoPlayer.bufferedPosition.coerceAtLeast(pos)
                    val dur = exoPlayer.duration.takeIf { it > 0L && it != C.TIME_UNSET }
                        ?: _state.value.durationMs
                    _state.update {
                        it.copy(
                            positionMs = pos,
                            bufferedPositionMs = buf,
                            durationMs = dur,
                        )
                    }
                    savedStateHandle[KEY_POSITION_MS] = pos
                }
                delay(350L)
            }
        }
    }

    private fun stopPositionTicker() {
        positionTickerJob?.cancel()
        positionTickerJob = null
    }

    private fun startPeriodicSave() {
        if (periodicSaveJob?.isActive == true) return
        periodicSaveJob = scope.launch {
            while (isActive) {
                delay(SAVE_INTERVAL_MS)
                saveCurrentPositionNow()
            }
        }
    }

    private fun stopPeriodicSave() {
        periodicSaveJob?.cancel()
        periodicSaveJob = null
    }

    fun saveCurrentPositionNow() {
        if (isPlayerReleased) return
        val video = _state.value.currentVideo ?: return
        val pos = exoPlayer.currentPosition.coerceAtLeast(0L)
        val dur = exoPlayer.duration.takeIf { it > 0L && it != C.TIME_UNSET } ?: video.durationMs
        if (pos == lastSavedPositionMs && pos != 0L) return
        lastSavedPositionMs = pos
        savedStateHandle[KEY_POSITION_MS] = pos
        scope.launch {
            repository.saveProgress(video.id, pos, dur)
        }
    }

    private fun refreshTracks(tracks: Tracks = exoPlayer.currentTracks) {
        val subtitles = mutableListOf<TrackOption>()
        val audios = mutableListOf<TrackOption>()
        var subCounter = 1
        var audioCounter = 1

        tracks.groups.forEachIndexed { groupIndex, group ->
            when (group.type) {
                C.TRACK_TYPE_TEXT -> {
                    for (trackIndex in 0 until group.length) {
                        val format = group.getTrackFormat(trackIndex)
                        val isExternal = format.id?.startsWith("SRT") == true ||
                            format.sampleMimeType == MimeTypes.APPLICATION_SUBRIP
                        val label = format.label?.takeIf { it.isNotBlank() }
                            ?: format.language?.takeIf { it.isNotBlank() }?.uppercase()
                            ?: "Subtitle ${subCounter++}"
                        subtitles.add(
                            TrackOption(
                                groupIndex = groupIndex,
                                trackIndex = trackIndex,
                                label = label,
                                language = format.language,
                                isSelected = group.isTrackSelected(trackIndex) && !_state.value.subtitlesDisabled,
                                isExternal = isExternal,
                            )
                        )
                    }
                }
                C.TRACK_TYPE_AUDIO -> {
                    for (trackIndex in 0 until group.length) {
                        val format = group.getTrackFormat(trackIndex)
                        val langLabel = format.label?.takeIf { it.isNotBlank() }
                            ?: format.language?.takeIf { it.isNotBlank() }?.uppercase()
                            ?: "Track ${audioCounter++}"
                        val channels = if (format.channelCount > 0) " • ${format.channelCount}ch" else ""
                        audios.add(
                            TrackOption(
                                groupIndex = groupIndex,
                                trackIndex = trackIndex,
                                label = "$langLabel$channels",
                                language = format.language,
                                isSelected = group.isTrackSelected(trackIndex),
                            )
                        )
                    }
                }
            }
        }
        _state.update { it.copy(subtitleTracks = subtitles, audioTracks = audios) }
    }

    private fun classifyError(error: PlaybackException): String {
        val cause = error.cause
        return when {
            cause is FileNotFoundException ||
                error.errorCode == PlaybackException.ERROR_CODE_IO_FILE_NOT_FOUND ||
                error.errorCode == PlaybackException.ERROR_CODE_IO_UNSPECIFIED -> {
                "This video file could not be opened. It may have been moved or deleted."
            }
            cause is MediaCodecDecoderException ||
                cause is MediaCodecRenderer.DecoderInitializationException ||
                error.errorCode == PlaybackException.ERROR_CODE_DECODER_INIT_FAILED ||
                error.errorCode == PlaybackException.ERROR_CODE_DECODING_FAILED ||
                error.errorCode == PlaybackException.ERROR_CODE_DECODING_FORMAT_UNSUPPORTED -> {
                "Unsupported video codec or format (${error.errorCodeName}). Your device decoder cannot play this file."
            }
            else -> "Playback error: ${error.localizedMessage ?: error.errorCodeName}"
        }
    }

    fun release() {
        cancelCountdown()
        stopPositionTicker()
        stopPeriodicSave()
        saveCurrentPositionNow()
        if (!isPlayerReleased) {
            isPlayerReleased = true
            runCatching {
                exoPlayer.stop()
                exoPlayer.clearMediaItems()
                exoPlayer.removeListener(playerListener)
                exoPlayer.release()
            }
        }
    }
}
