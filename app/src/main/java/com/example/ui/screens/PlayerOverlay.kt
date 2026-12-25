package com.example.ui.screens

import android.app.Activity
import android.content.Context
import android.content.ContextWrapper
import android.content.pm.ActivityInfo
import android.media.AudioManager
import android.provider.Settings
import android.view.ViewGroup
import android.view.Window
import android.view.WindowManager
import androidx.activity.compose.BackHandler
import androidx.annotation.OptIn
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutVertically
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.gestures.calculateZoom
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.displayCutoutPadding
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.navigationBars
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawingPadding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.systemGestures
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.VolumeUp
import androidx.compose.material.icons.filled.AspectRatio
import androidx.compose.material.icons.filled.Audiotrack
import androidx.compose.material.icons.filled.BrightnessHigh
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.ErrorOutline
import androidx.compose.material.icons.filled.Favorite
import androidx.compose.material.icons.filled.Forward10
import androidx.compose.material.icons.filled.Fullscreen
import androidx.compose.material.icons.filled.FullscreenExit
import androidx.compose.material.icons.filled.KeyboardArrowDown
import androidx.compose.material.icons.filled.Lock
import androidx.compose.material.icons.filled.LockOpen
import androidx.compose.material.icons.filled.MoreVert
import androidx.compose.material.icons.filled.Pause
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.Replay10
import androidx.compose.material.icons.filled.ScreenRotation
import androidx.compose.material.icons.filled.SkipNext
import androidx.compose.material.icons.filled.SkipPrevious
import androidx.compose.material.icons.filled.Subtitles
import androidx.compose.material.icons.outlined.FavoriteBorder
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.Slider
import androidx.compose.material3.SliderDefaults
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.movableContentOf
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.core.view.WindowCompat
import androidx.core.view.WindowInsetsCompat
import androidx.core.view.WindowInsetsControllerCompat
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.media3.common.util.UnstableApi
import androidx.media3.exoplayer.ExoPlayer
import androidx.media3.ui.AspectRatioFrameLayout
import androidx.media3.ui.PlayerView
import com.example.R
import com.example.data.parser.FormatUtils
import com.example.data.repository.AspectMode
import com.example.data.repository.TrackOption
import com.example.data.repository.VideoItem
import com.example.player.PlaybackController
import com.example.player.PlayerUiState
import kotlinx.coroutines.delay
import kotlin.math.abs

private enum class DragMode {
    NONE,
    BRIGHTNESS,
    VOLUME,
    HORIZONTAL_SEEK,
    SWIPE_ORIENTATION,
    SWIPE_EXIT_TO_PORTRAIT,
    SWIPE_SHOW_QUEUE,
    SWIPE_HIDE_QUEUE,
}

internal enum class LandscapeVerticalGesture {
    NONE,
    EXIT_TO_PORTRAIT,
    SHOW_UP_NEXT_STRIP,
    HIDE_UP_NEXT_STRIP,
    BRIGHTNESS,
    VOLUME,
}

internal fun resetWindowBrightness(window: Window?) {
    window ?: return
    val lp = window.attributes
    if (lp.screenBrightness != WindowManager.LayoutParams.BRIGHTNESS_OVERRIDE_NONE) {
        lp.screenBrightness = WindowManager.LayoutParams.BRIGHTNESS_OVERRIDE_NONE
        window.attributes = lp
    }
}

internal fun isSwipeOrientationStartAllowed(
    touchY: Float,
    containerHeightPx: Float,
    bottomGuardPx: Float,
): Boolean {
    return touchY < (containerHeightPx - bottomGuardPx)
}

internal fun classifyLandscapeVerticalGesture(
    startX: Float,
    startY: Float,
    totalDy: Float,
    containerWidthPx: Float,
    containerHeightPx: Float,
    topExitZonePx: Float,
    bottomSafeExclusionPx: Float,
    bottomSwipeZoneTopPx: Float,
    isHorizontalQueueVisible: Boolean,
): LandscapeVerticalGesture {
    // Bottom exclusion area belongs strictly to the system home gesture.
    if (startY >= containerHeightPx - bottomSafeExclusionPx) {
        return LandscapeVerticalGesture.NONE
    }

    // When the horizontal strip is visible, dragging down hides it.
    if (isHorizontalQueueVisible) {
        return if (totalDy > 0f) LandscapeVerticalGesture.HIDE_UP_NEXT_STRIP else LandscapeVerticalGesture.NONE
    }

    // Swiping down from the top zone returns to portrait.
    if (startY <= topExitZonePx && totalDy > 0f) {
        return LandscapeVerticalGesture.EXIT_TO_PORTRAIT
    }

    // Swiping up from the bottom zone (above system home safe area) shows the horizontal Up next strip.
    if (startY >= bottomSwipeZoneTopPx && totalDy < 0f) {
        return LandscapeVerticalGesture.SHOW_UP_NEXT_STRIP
    }

    // Otherwise left half adjusts window brightness and right half adjusts media volume.
    return if (startX < containerWidthPx / 2f) {
        LandscapeVerticalGesture.BRIGHTNESS
    } else {
        LandscapeVerticalGesture.VOLUME
    }
}

private fun readSystemBrightnessFraction(context: Context): Float {
    return runCatching {
        val raw = Settings.System.getInt(
            context.contentResolver,
            Settings.System.SCREEN_BRIGHTNESS,
            128,
        )
        (raw / 255f).coerceIn(0.02f, 1.0f)
    }.getOrDefault(0.5f)
}

@OptIn(UnstableApi::class)
@Composable
fun PlayerOverlay(
    playerState: PlayerUiState,
    exoPlayer: ExoPlayer,
    onMinimize: () -> Unit,
    onTogglePlayPause: () -> Unit,
    onSeekTo: (Long) -> Unit,
    onSeekBy: (Long) -> Unit,
    onNextEpisode: () -> Unit,
    onPreviousEpisode: () -> Unit,
    onSelectSpeed: (Float) -> Unit,
    onCycleAspectMode: () -> Unit,
    onToggleLock: () -> Unit,
    onSelectSubtitle: (TrackOption?) -> Unit,
    onSelectAudio: (TrackOption) -> Unit,
    onCancelCountdown: () -> Unit,
    onSetFullscreenLandscape: (Boolean) -> Unit,
    onDismissError: () -> Unit,
    isInPipMode: Boolean = false,
    siblingVideos: List<VideoItem> = emptyList(),
    queueHeaderTitle: String = "",
    onPlayFromQueue: (VideoItem) -> Unit = {},
    onToggleTrueFullscreen: () -> Unit = {},
    onSetTrueFullscreen: (Boolean) -> Unit = {},
    isFavorite: Boolean = false,
    onToggleFavorite: () -> Unit = {},
    modifier: Modifier = Modifier,
) {
    val video = playerState.currentVideo ?: return
    val context = LocalContext.current
    val view = LocalView.current
    val lifecycleOwner = LocalLifecycleOwner.current
    val activity = remember(context) { context.findActivity() }
    val audioManager = remember(context) { context.getSystemService(Context.AUDIO_SERVICE) as AudioManager }
    val maxVolume = remember(audioManager) { audioManager.getStreamMaxVolume(AudioManager.STREAM_MUSIC).coerceAtLeast(1) }

    var controlsVisible by remember { mutableStateOf(true) }
    var interactionTick by remember { mutableIntStateOf(0) }
    var showSpeedSheet by remember { mutableStateOf(false) }
    var showSubtitleSheet by remember { mutableStateOf(false) }
    var showAudioSheet by remember { mutableStateOf(false) }
    var showOverflowMenu by remember { mutableStateOf(false) }
    var showHorizontalQueue by remember { mutableStateOf(false) }

    // Gesture feedback states
    var zoomScale by remember { mutableFloatStateOf(1f) }
    var doubleTapText by remember { mutableStateOf<String?>(null) }
    var doubleTapIsLeft by remember { mutableStateOf(false) }
    var doubleTapTick by remember { mutableIntStateOf(0) }

    var brightnessHud by remember { mutableStateOf<Float?>(null) }
    var volumeHud by remember { mutableStateOf<Float?>(null) }
    var seekPreviewMs by remember { mutableStateOf<Long?>(null) }
    var seekDeltaMs by remember { mutableLongStateOf(0L) }

    var isScrubbing by remember { mutableStateOf(false) }
    var scrubPositionMs by remember { mutableLongStateOf(0L) }

    // Reusable video surface so transitioning split <-> fullscreen <-> PiP never recreates PlayerView
    val videoSurface = remember(exoPlayer) {
        movableContentOf { resizeMode: Int, currentZoom: Float ->
            AndroidView(
                factory = { ctx ->
                    PlayerView(ctx).apply {
                        useController = false
                        layoutParams = ViewGroup.LayoutParams(
                            ViewGroup.LayoutParams.MATCH_PARENT,
                            ViewGroup.LayoutParams.MATCH_PARENT,
                        )
                        player = exoPlayer
                    }
                },
                update = { pv ->
                    if (pv.player !== exoPlayer) {
                        pv.player = exoPlayer
                    }
                    pv.resizeMode = resizeMode
                },
                onRelease = { pv ->
                    if (pv.player === exoPlayer) {
                        pv.player = null
                    }
                },
                modifier = Modifier
                    .fillMaxSize()
                    .graphicsLayer {
                        scaleX = currentZoom
                        scaleY = currentZoom
                    },
            )
        }
    }

    val resizeMode = when (playerState.aspectMode) {
        AspectMode.FIT -> AspectRatioFrameLayout.RESIZE_MODE_FIT
        AspectMode.FILL -> AspectRatioFrameLayout.RESIZE_MODE_FILL
        AspectMode.ZOOM -> AspectRatioFrameLayout.RESIZE_MODE_ZOOM
    }

    // Reset zoom and hide horizontal queue strip when video changes
    LaunchedEffect(video.id) {
        zoomScale = 1f
        controlsVisible = true
        showHorizontalQueue = false
        interactionTick++
    }

    // Reset window brightness back to system whenever playback stops/pauses or PiP starts
    LaunchedEffect(playerState.isPlaying, isInPipMode) {
        if (!playerState.isPlaying || isInPipMode) {
            resetWindowBrightness(activity?.window)
            brightnessHud = null
        }
    }

    // Reset window brightness when player is not visible (ON_PAUSE / ON_STOP)
    DisposableEffect(lifecycleOwner, activity) {
        val observer = LifecycleEventObserver { _, event ->
            if (event == Lifecycle.Event.ON_PAUSE || event == Lifecycle.Event.ON_STOP) {
                resetWindowBrightness(activity?.window)
                brightnessHud = null
            }
        }
        lifecycleOwner.lifecycle.addObserver(observer)
        onDispose {
            lifecycleOwner.lifecycle.removeObserver(observer)
        }
    }

    // Auto-hide controls after 3 seconds while playing
    LaunchedEffect(controlsVisible, playerState.isPlaying, interactionTick, showSpeedSheet, showSubtitleSheet, showAudioSheet, isScrubbing, isInPipMode) {
        if (!isInPipMode && controlsVisible && playerState.isPlaying && !showSpeedSheet && !showSubtitleSheet && !showAudioSheet && !isScrubbing) {
            delay(3_000L)
            controlsVisible = false
        }
    }

    // Clear double-tap visual after brief delay
    LaunchedEffect(doubleTapTick) {
        if (doubleTapTick > 0) {
            delay(650L)
            doubleTapText = null
        }
    }

    // Keep screen awake + restore window brightness & system bars on dispose
    DisposableEffect(activity, view) {
        val window = activity?.window
        window?.addFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON)
        val controller = if (window != null) WindowCompat.getInsetsController(window, view) else null

        onDispose {
            resetWindowBrightness(window)
            window?.clearFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON)
            controller?.show(WindowInsetsCompat.Type.systemBars())
            activity?.requestedOrientation = ActivityInfo.SCREEN_ORIENTATION_UNSPECIFIED
        }
    }

    fun enterLandscapeFullscreen() {
        showHorizontalQueue = false
        onSetFullscreenLandscape(true)
        onSetTrueFullscreen(true)
        activity?.requestedOrientation = ActivityInfo.SCREEN_ORIENTATION_SENSOR_LANDSCAPE
    }

    fun exitToPortrait() {
        showHorizontalQueue = false
        onSetTrueFullscreen(false)
        onSetFullscreenLandscape(false)
        activity?.requestedOrientation = ActivityInfo.SCREEN_ORIENTATION_PORTRAIT
    }

    fun toggleLandscapeFullscreen() {
        if (playerState.isFullscreenLandscape || playerState.isTrueFullscreen) {
            exitToPortrait()
        } else {
            enterLandscapeFullscreen()
        }
    }

    fun minimizeSafely() {
        resetWindowBrightness(activity?.window)
        brightnessHud = null
        onMinimize()
    }

    fun dismissErrorSafely() {
        resetWindowBrightness(activity?.window)
        brightnessHud = null
        onDismissError()
    }

    // Clean video-only rendering while in Picture-in-Picture mode
    if (isInPipMode) {
        Box(
            modifier = modifier
                .fillMaxSize()
                .background(Color.Black)
                .testTag("pip_player_surface"),
        ) {
            videoSurface(AspectRatioFrameLayout.RESIZE_MODE_FIT, 1f)
        }
        return
    }

    BoxWithConstraints(
        modifier = modifier
            .fillMaxSize()
            .background(MaterialTheme.colorScheme.background)
            .testTag("full_player_overlay"),
    ) {
        val wantsLandscapeFullscreen = playerState.isFullscreenLandscape || playerState.isTrueFullscreen
        val shouldHideSystemBars = !isInPipMode && wantsLandscapeFullscreen

        // Enforce portrait on open and landscape when user explicitly enters fullscreen.
        LaunchedEffect(wantsLandscapeFullscreen, isInPipMode, activity) {
            if (isInPipMode) return@LaunchedEffect
            activity?.requestedOrientation = if (wantsLandscapeFullscreen) {
                ActivityInfo.SCREEN_ORIENTATION_SENSOR_LANDSCAPE
            } else {
                ActivityInfo.SCREEN_ORIENTATION_PORTRAIT
            }
            if (!wantsLandscapeFullscreen) {
                showHorizontalQueue = false
            }
        }

        LaunchedEffect(shouldHideSystemBars, activity, view) {
            val window = activity?.window ?: return@LaunchedEffect
            val controller = WindowCompat.getInsetsController(window, view)
            if (shouldHideSystemBars) {
                controller.systemBarsBehavior = WindowInsetsControllerCompat.BEHAVIOR_SHOW_TRANSIENT_BARS_BY_SWIPE
                controller.hide(WindowInsetsCompat.Type.systemBars())
            } else {
                controller.show(WindowInsetsCompat.Type.systemBars())
            }
        }

        fun handleBackOrDown() {
            when {
                showHorizontalQueue -> showHorizontalQueue = false
                wantsLandscapeFullscreen -> exitToPortrait()
                else -> minimizeSafely()
            }
        }

        BackHandler(enabled = true) {
            if (playerState.isLocked) {
                controlsVisible = true
                interactionTick++
            } else {
                handleBackOrDown()
            }
        }

        @Composable
        fun PlayerViewport(
            compact: Boolean,
            viewportModifier: Modifier,
            portraitBox: Boolean = false,
        ) {
            val density = LocalDensity.current
            val navBarBottomPx = WindowInsets.navigationBars.getBottom(density).toFloat()
            val systemGestureBottomPx = WindowInsets.systemGestures.getBottom(density).toFloat()
            val safeBottomExclusionPx = maxOf(navBarBottomPx, systemGestureBottomPx) + with(density) { 48.dp.toPx() }
            val effectiveBottomGuardPx = if (compact) with(density) { 48.dp.toPx() } else safeBottomExclusionPx

            BoxWithConstraints(
                modifier = viewportModifier
                    .background(Color.Black)
                    .testTag(
                        when {
                            portraitBox -> "player_portrait_16_9"
                            compact -> "player_split_top"
                            else -> "player_full_viewport"
                        }
                    ),
            ) {
                val containerWidthPx = constraints.maxWidth.toFloat().coerceAtLeast(1f)
                val containerHeightPx = constraints.maxHeight.toFloat().coerceAtLeast(1f)
                val topExitZonePx = maxOf(containerHeightPx * 0.30f, with(density) { 110.dp.toPx() })
                val bottomSwipeBandHeightPx = maxOf(containerHeightPx * 0.30f, with(density) { 120.dp.toPx() })
                val bottomSwipeZoneTopPx = (containerHeightPx - safeBottomExclusionPx - bottomSwipeBandHeightPx)
                    .coerceAtLeast(topExitZonePx)

                videoSurface(resizeMode, zoomScale)

                // Gesture capture layer scoped strictly to the video viewport
                Box(
                    modifier = Modifier
                        .fillMaxSize()
                        .pointerInput(playerState.isLocked, playerState.durationMs, wantsLandscapeFullscreen, showHorizontalQueue) {
                            detectTapGestures(
                                onTap = {
                                    if (showHorizontalQueue) {
                                        showHorizontalQueue = false
                                    } else {
                                        controlsVisible = !controlsVisible
                                    }
                                    interactionTick++
                                },
                                onDoubleTap = { offset ->
                                    if (playerState.isLocked || showHorizontalQueue) return@detectTapGestures
                                    val isLeft = offset.x < containerWidthPx / 2f
                                    if (isLeft) {
                                        onSeekBy(-10_000L)
                                        doubleTapIsLeft = true
                                        doubleTapText = "-10s"
                                    } else {
                                        onSeekBy(10_000L)
                                        doubleTapIsLeft = false
                                        doubleTapText = "+10s"
                                    }
                                    doubleTapTick++
                                    interactionTick++
                                },
                            )
                        }
                        .pointerInput(
                            playerState.isLocked,
                            playerState.durationMs,
                            wantsLandscapeFullscreen,
                            showHorizontalQueue,
                            effectiveBottomGuardPx,
                            safeBottomExclusionPx,
                            topExitZonePx,
                            bottomSwipeZoneTopPx,
                        ) {
                            awaitEachGesture {
                                val down = awaitFirstDown(requireUnconsumed = false)
                                if (playerState.isLocked) return@awaitEachGesture

                                var totalDx = 0f
                                var totalDy = 0f
                                var mode = DragMode.NONE
                                val startPosMs = playerState.positionMs
                                val startLeftSide = down.position.x < containerWidthPx / 2f
                                val startCenterBand = down.position.x in (containerWidthPx * 0.25f)..(containerWidthPx * 0.75f)
                                val canStartPortraitSwipe = startCenterBand && isSwipeOrientationStartAllowed(
                                    touchY = down.position.y,
                                    containerHeightPx = containerHeightPx,
                                    bottomGuardPx = effectiveBottomGuardPx,
                                )
                                val startBrightness = activity?.window?.attributes?.screenBrightness
                                    ?.takeIf { it >= 0f }
                                    ?: readSystemBrightnessFraction(context)
                                var currentBrightness = startBrightness
                                val startVolume = audioManager.getStreamVolume(AudioManager.STREAM_MUSIC).toFloat() / maxVolume.toFloat()
                                var currentVolume = startVolume
                                var multiTouchUsed = false

                                val touchSlop = viewConfiguration.touchSlop

                                while (true) {
                                    val event = awaitPointerEvent()
                                    val pressed = event.changes.filter { it.pressed }
                                    if (pressed.isEmpty()) break

                                    if (pressed.size >= 2) {
                                        multiTouchUsed = true
                                        val zoomChange = event.calculateZoom()
                                        if (abs(zoomChange - 1f) > 0.005f) {
                                            zoomScale = (zoomScale * zoomChange).coerceIn(1f, 3f)
                                            pressed.forEach { it.consume() }
                                        }
                                        continue
                                    }

                                    if (multiTouchUsed) continue

                                    val change = pressed.first()
                                    val delta = change.position - change.previousPosition
                                    totalDx += delta.x
                                    totalDy += delta.y

                                    if (mode == DragMode.NONE) {
                                        if (!showHorizontalQueue && abs(totalDx) > touchSlop * 2f && abs(totalDx) > abs(totalDy) * 1.3f) {
                                            mode = DragMode.HORIZONTAL_SEEK
                                        } else if (abs(totalDy) > touchSlop * 2f && abs(totalDy) > abs(totalDx) * 1.3f) {
                                            mode = if (wantsLandscapeFullscreen) {
                                                when (
                                                    classifyLandscapeVerticalGesture(
                                                        startX = down.position.x,
                                                        startY = down.position.y,
                                                        totalDy = totalDy,
                                                        containerWidthPx = containerWidthPx,
                                                        containerHeightPx = containerHeightPx,
                                                        topExitZonePx = topExitZonePx,
                                                        bottomSafeExclusionPx = safeBottomExclusionPx,
                                                        bottomSwipeZoneTopPx = bottomSwipeZoneTopPx,
                                                        isHorizontalQueueVisible = showHorizontalQueue,
                                                    )
                                                ) {
                                                    LandscapeVerticalGesture.EXIT_TO_PORTRAIT -> DragMode.SWIPE_EXIT_TO_PORTRAIT
                                                    LandscapeVerticalGesture.SHOW_UP_NEXT_STRIP -> DragMode.SWIPE_SHOW_QUEUE
                                                    LandscapeVerticalGesture.HIDE_UP_NEXT_STRIP -> DragMode.SWIPE_HIDE_QUEUE
                                                    LandscapeVerticalGesture.BRIGHTNESS -> DragMode.BRIGHTNESS
                                                    LandscapeVerticalGesture.VOLUME -> DragMode.VOLUME
                                                    LandscapeVerticalGesture.NONE -> DragMode.NONE
                                                }
                                            } else if (startCenterBand) {
                                                if (canStartPortraitSwipe) DragMode.SWIPE_ORIENTATION else DragMode.NONE
                                            } else if (startLeftSide) {
                                                DragMode.BRIGHTNESS
                                            } else {
                                                DragMode.VOLUME
                                            }
                                        }
                                    }

                                    when (mode) {
                                        DragMode.HORIZONTAL_SEEK -> {
                                            val duration = playerState.durationMs.coerceAtLeast(1L)
                                            val scrubSpanMs = minOf(duration.toFloat(), 120_000f)
                                            val dMs = ((totalDx / containerWidthPx) * scrubSpanMs).toLong()
                                            val target = (startPosMs + dMs).coerceIn(0L, duration)
                                            seekPreviewMs = target
                                            seekDeltaMs = target - startPosMs
                                            change.consume()
                                        }
                                        DragMode.BRIGHTNESS -> {
                                            val deltaFrac = -delta.y / (containerHeightPx * 0.65f)
                                            currentBrightness = (currentBrightness + deltaFrac).coerceIn(0.02f, 1.0f)
                                            // Window-only brightness override; never writes to Settings.System
                                            activity?.window?.let { w ->
                                                val lp = w.attributes
                                                lp.screenBrightness = currentBrightness
                                                w.attributes = lp
                                            }
                                            brightnessHud = currentBrightness
                                            change.consume()
                                        }
                                        DragMode.VOLUME -> {
                                            val deltaFrac = -delta.y / (containerHeightPx * 0.65f)
                                            currentVolume = (currentVolume + deltaFrac).coerceIn(0f, 1f)
                                            val targetVol = (currentVolume * maxVolume).toInt().coerceIn(0, maxVolume)
                                            audioManager.setStreamVolume(AudioManager.STREAM_MUSIC, targetVol, 0)
                                            volumeHud = currentVolume
                                            change.consume()
                                        }
                                        DragMode.SWIPE_ORIENTATION,
                                        DragMode.SWIPE_EXIT_TO_PORTRAIT,
                                        DragMode.SWIPE_SHOW_QUEUE,
                                        DragMode.SWIPE_HIDE_QUEUE,
                                        -> {
                                            change.consume()
                                        }
                                        DragMode.NONE -> Unit
                                    }
                                }

                                // Finalize gesture on release
                                when (mode) {
                                    DragMode.HORIZONTAL_SEEK -> {
                                        seekPreviewMs?.let { onSeekTo(it) }
                                        seekPreviewMs = null
                                    }
                                    DragMode.BRIGHTNESS -> brightnessHud = null
                                    DragMode.VOLUME -> volumeHud = null
                                    DragMode.SWIPE_ORIENTATION -> {
                                        val threshold = containerHeightPx * 0.14f
                                        if (totalDy < -threshold) {
                                            enterLandscapeFullscreen()
                                        } else if (totalDy > threshold) {
                                            minimizeSafely()
                                        }
                                    }
                                    DragMode.SWIPE_EXIT_TO_PORTRAIT -> {
                                        val threshold = minOf(containerHeightPx * 0.12f, with(density) { 96.dp.toPx() })
                                        if (totalDy > threshold) {
                                            exitToPortrait()
                                        }
                                    }
                                    DragMode.SWIPE_SHOW_QUEUE -> {
                                        val threshold = minOf(containerHeightPx * 0.12f, with(density) { 80.dp.toPx() })
                                        if (totalDy < -threshold) {
                                            showHorizontalQueue = true
                                            controlsVisible = false
                                        }
                                    }
                                    DragMode.SWIPE_HIDE_QUEUE -> {
                                        val threshold = minOf(containerHeightPx * 0.10f, with(density) { 64.dp.toPx() })
                                        if (totalDy > threshold) {
                                            showHorizontalQueue = false
                                        }
                                    }
                                    DragMode.NONE -> Unit
                                }
                            }
                        },
                )

                // Buffering spinner
                if (playerState.isBuffering && playerState.errorMessage == null) {
                    CircularProgressIndicator(
                        color = MaterialTheme.colorScheme.primary,
                        modifier = Modifier
                            .size(if (compact) 36.dp else 48.dp)
                            .align(Alignment.Center),
                    )
                }

                // Double-tap seek feedback pill
                AnimatedVisibility(
                    visible = doubleTapText != null,
                    enter = fadeIn(),
                    exit = fadeOut(),
                    modifier = Modifier
                        .align(if (doubleTapIsLeft) Alignment.CenterStart else Alignment.CenterEnd)
                        .padding(horizontal = if (compact) 24.dp else 40.dp),
                ) {
                    Surface(
                        color = Color.Black.copy(alpha = 0.72f),
                        shape = CircleShape,
                    ) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            modifier = Modifier.padding(horizontal = 16.dp, vertical = 10.dp),
                        ) {
                            Icon(
                                imageVector = if (doubleTapIsLeft) Icons.Filled.Replay10 else Icons.Filled.Forward10,
                                contentDescription = null,
                                tint = Color.White,
                                modifier = Modifier.size(20.dp),
                            )
                            Spacer(modifier = Modifier.width(6.dp))
                            Text(
                                text = doubleTapText.orEmpty(),
                                color = Color.White,
                                style = MaterialTheme.typography.titleMedium,
                                fontWeight = FontWeight.Bold,
                            )
                        }
                    }
                }

                // Brightness / Volume vertical drag HUD
                if (brightnessHud != null || volumeHud != null) {
                    val isBrightness = brightnessHud != null
                    val level = (brightnessHud ?: volumeHud ?: 0f).coerceIn(0f, 1f)
                    Surface(
                        color = Color.Black.copy(alpha = 0.78f),
                        shape = RoundedCornerShape(16.dp),
                        modifier = Modifier.align(Alignment.Center),
                    ) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(12.dp),
                            modifier = Modifier.padding(horizontal = 18.dp, vertical = 12.dp),
                        ) {
                            Icon(
                                imageVector = if (isBrightness) Icons.Filled.BrightnessHigh else Icons.AutoMirrored.Filled.VolumeUp,
                                contentDescription = null,
                                tint = Color.White,
                                modifier = Modifier.size(22.dp),
                            )
                            LinearProgressIndicator(
                                progress = { level },
                                color = MaterialTheme.colorScheme.primary,
                                trackColor = Color.White.copy(alpha = 0.25f),
                                modifier = Modifier
                                    .width(120.dp)
                                    .height(5.dp)
                                    .clip(RoundedCornerShape(3.dp)),
                            )
                            Text(
                                text = "${(level * 100).toInt()}%",
                                color = Color.White,
                                style = MaterialTheme.typography.labelLarge,
                            )
                        }
                    }
                }

                // Horizontal drag seek preview HUD
                seekPreviewMs?.let { target ->
                    val sign = if (seekDeltaMs >= 0L) "+" else "-"
                    Surface(
                        color = Color.Black.copy(alpha = 0.80f),
                        shape = RoundedCornerShape(14.dp),
                        modifier = Modifier.align(Alignment.Center),
                    ) {
                        Column(
                            horizontalAlignment = Alignment.CenterHorizontally,
                            modifier = Modifier.padding(horizontal = 20.dp, vertical = 12.dp),
                        ) {
                            Text(
                                text = FormatUtils.formatDuration(target),
                                color = Color.White,
                                style = if (compact) MaterialTheme.typography.titleLarge else MaterialTheme.typography.headlineSmall,
                                fontWeight = FontWeight.Bold,
                            )
                            Text(
                                text = "$sign${FormatUtils.formatDuration(abs(seekDeltaMs))}",
                                color = MaterialTheme.colorScheme.primary,
                                style = MaterialTheme.typography.labelLarge,
                            )
                        }
                    }
                }

                // Error card
                playerState.errorMessage?.let { msg ->
                    Box(
                        contentAlignment = Alignment.Center,
                        modifier = Modifier
                            .fillMaxSize()
                            .background(Color.Black.copy(alpha = 0.82f))
                            .padding(if (compact) 12.dp else 24.dp),
                    ) {
                        Surface(
                            color = MaterialTheme.colorScheme.surface,
                            shape = RoundedCornerShape(18.dp),
                        ) {
                            Column(
                                horizontalAlignment = Alignment.CenterHorizontally,
                                modifier = Modifier.padding(if (compact) 14.dp else 24.dp),
                            ) {
                                Icon(
                                    imageVector = Icons.Filled.ErrorOutline,
                                    contentDescription = null,
                                    tint = MaterialTheme.colorScheme.error,
                                    modifier = Modifier.size(if (compact) 28.dp else 44.dp),
                                )
                                Spacer(modifier = Modifier.height(8.dp))
                                Text(
                                    text = msg,
                                    style = if (compact) MaterialTheme.typography.bodySmall else MaterialTheme.typography.bodyLarge,
                                    color = MaterialTheme.colorScheme.onSurface,
                                    textAlign = TextAlign.Center,
                                    maxLines = 3,
                                    overflow = TextOverflow.Ellipsis,
                                )
                                Spacer(modifier = Modifier.height(12.dp))
                                Button(
                                    onClick = { dismissErrorSafely() },
                                    colors = ButtonDefaults.buttonColors(
                                        containerColor = MaterialTheme.colorScheme.primary,
                                        contentColor = MaterialTheme.colorScheme.onPrimary,
                                    ),
                                    shape = RoundedCornerShape(12.dp),
                                ) {
                                    Text(stringResource(R.string.player_dismiss))
                                }
                            }
                        }
                    }
                }

                // Next episode 5-second countdown card
                playerState.nextEpisodeCountdownSec?.let { sec ->
                    val nextVid = playerState.nextVideo
                    if (nextVid != null) {
                        Surface(
                            color = Color.Black.copy(alpha = 0.86f),
                            shape = RoundedCornerShape(16.dp),
                            modifier = Modifier
                                .align(Alignment.BottomEnd)
                                .then(if (compact) Modifier.padding(end = 12.dp, bottom = 12.dp) else Modifier.safeDrawingPadding().padding(end = 20.dp, bottom = 92.dp))
                                .testTag("next_episode_countdown"),
                        ) {
                            Column(modifier = Modifier.padding(if (compact) 10.dp else 16.dp)) {
                                Text(
                                    text = stringResource(R.string.player_next_episode_in, sec),
                                    color = MaterialTheme.colorScheme.primary,
                                    style = MaterialTheme.typography.labelLarge,
                                )
                                Spacer(modifier = Modifier.height(2.dp))
                                Text(
                                    text = nextVid.title,
                                    color = Color.White,
                                    style = MaterialTheme.typography.titleSmall,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis,
                                )
                                Spacer(modifier = Modifier.height(6.dp))
                                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                    TextButton(onClick = onCancelCountdown) {
                                        Text(stringResource(R.string.player_cancel), color = Color.White)
                                    }
                                    Button(
                                        onClick = onNextEpisode,
                                        colors = ButtonDefaults.buttonColors(
                                            containerColor = MaterialTheme.colorScheme.primary,
                                            contentColor = MaterialTheme.colorScheme.onPrimary,
                                        ),
                                        shape = RoundedCornerShape(10.dp),
                                    ) {
                                        Text(stringResource(R.string.player_play_now))
                                    }
                                }
                            }
                        }
                    }
                }

                // Controls overlay
                AnimatedVisibility(
                    visible = controlsVisible && playerState.errorMessage == null,
                    enter = fadeIn(),
                    exit = fadeOut(),
                    modifier = Modifier.fillMaxSize(),
                ) {
                    val controlsInsetMod = when {
                        portraitBox -> Modifier
                        compact -> Modifier.displayCutoutPadding()
                        else -> Modifier.safeDrawingPadding()
                    }
                    if (playerState.isLocked) {
                        Box(
                            modifier = Modifier
                                .fillMaxSize()
                                .then(controlsInsetMod),
                        ) {
                            Surface(
                                color = Color.Black.copy(alpha = 0.72f),
                                shape = RoundedCornerShape(24.dp),
                                modifier = Modifier
                                    .align(Alignment.CenterStart)
                                    .padding(start = 20.dp)
                                    .clickable {
                                        onToggleLock()
                                        interactionTick++
                                    }
                                    .testTag("player_unlock_button"),
                            ) {
                                Row(
                                    verticalAlignment = Alignment.CenterVertically,
                                    modifier = Modifier.padding(horizontal = 16.dp, vertical = 12.dp),
                                ) {
                                    Icon(
                                        imageVector = Icons.Filled.Lock,
                                        contentDescription = stringResource(R.string.cd_unlock),
                                        tint = Color.White,
                                        modifier = Modifier.size(20.dp),
                                    )
                                    Spacer(modifier = Modifier.width(8.dp))
                                    Text(
                                        text = stringResource(R.string.player_tap_unlock),
                                        color = Color.White,
                                        style = MaterialTheme.typography.labelLarge,
                                    )
                                }
                            }
                        }
                    } else {
                        Box(
                            modifier = Modifier
                                .fillMaxSize()
                                .background(
                                    Brush.verticalGradient(
                                        colors = listOf(
                                            Color.Black.copy(alpha = 0.72f),
                                            Color.Transparent,
                                            Color.Transparent,
                                            Color.Black.copy(alpha = 0.80f),
                                        )
                                    )
                                )
                                .then(controlsInsetMod),
                        ) {
                            // Top bar
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .align(Alignment.TopCenter)
                                    .padding(horizontal = 6.dp, vertical = if (compact) 2.dp else 6.dp),
                            ) {
                                IconButton(
                                    onClick = { minimizeSafely() },
                                    modifier = Modifier.testTag("player_minimize_button"),
                                ) {
                                    Icon(
                                        imageVector = Icons.Filled.KeyboardArrowDown,
                                        contentDescription = stringResource(R.string.cd_minimize),
                                        tint = Color.White,
                                        modifier = Modifier.size(28.dp),
                                    )
                                }
                                Column(
                                    modifier = Modifier
                                        .weight(1f)
                                        .padding(horizontal = 4.dp),
                                ) {
                                    Text(
                                        text = video.title,
                                        color = Color.White,
                                        style = if (compact) MaterialTheme.typography.titleSmall else MaterialTheme.typography.titleMedium,
                                        fontWeight = FontWeight.Bold,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis,
                                    )
                                    if (!compact && (!video.seriesName.isNullOrBlank() || video.folderName.isNotBlank())) {
                                        Text(
                                            text = video.seriesName?.takeIf { it.isNotBlank() } ?: video.folderName,
                                            color = Color.White.copy(alpha = 0.75f),
                                            style = MaterialTheme.typography.bodySmall,
                                            maxLines = 1,
                                            overflow = TextOverflow.Ellipsis,
                                        )
                                    }
                                }
                                IconButton(
                                    onClick = {
                                        showSubtitleSheet = true
                                        interactionTick++
                                    },
                                    modifier = Modifier.testTag("player_subtitles_button"),
                                ) {
                                    Icon(
                                        imageVector = Icons.Filled.Subtitles,
                                        contentDescription = stringResource(R.string.cd_subtitles),
                                        tint = if (playerState.subtitleTracks.any { it.isSelected }) {
                                            MaterialTheme.colorScheme.primary
                                        } else {
                                            Color.White
                                        },
                                    )
                                }
                                IconButton(
                                    onClick = {
                                        showAudioSheet = true
                                        interactionTick++
                                    },
                                    modifier = Modifier.testTag("player_audio_button"),
                                ) {
                                    Icon(
                                        imageVector = Icons.Filled.Audiotrack,
                                        contentDescription = stringResource(R.string.cd_audio),
                                        tint = Color.White,
                                    )
                                }
                                IconButton(
                                    onClick = {
                                        onCycleAspectMode()
                                        zoomScale = 1f
                                        interactionTick++
                                    },
                                    modifier = Modifier.testTag("player_aspect_button"),
                                ) {
                                    Icon(
                                        imageVector = Icons.Filled.AspectRatio,
                                        contentDescription = stringResource(R.string.cd_aspect),
                                        tint = Color.White,
                                    )
                                }
                                IconButton(
                                    onClick = {
                                        onToggleLock()
                                        interactionTick++
                                    },
                                    modifier = Modifier.testTag("player_lock_button"),
                                ) {
                                    Icon(
                                        imageVector = Icons.Filled.LockOpen,
                                        contentDescription = stringResource(R.string.cd_lock),
                                        tint = Color.White,
                                    )
                                }
                                Box {
                                    IconButton(
                                        onClick = {
                                            showOverflowMenu = true
                                            interactionTick++
                                        },
                                        modifier = Modifier.testTag("player_overflow_button"),
                                    ) {
                                        Icon(
                                            imageVector = Icons.Filled.MoreVert,
                                            contentDescription = stringResource(R.string.cd_more_options),
                                            tint = Color.White,
                                        )
                                    }
                                    DropdownMenu(
                                        expanded = showOverflowMenu,
                                        onDismissRequest = { showOverflowMenu = false },
                                    ) {
                                        DropdownMenuItem(
                                            text = {
                                                Text(
                                                    stringResource(
                                                        if (isFavorite) R.string.video_remove_favorite else R.string.video_add_favorite
                                                    )
                                                )
                                            },
                                            leadingIcon = {
                                                Icon(
                                                    imageVector = if (isFavorite) Icons.Filled.Favorite else Icons.Outlined.FavoriteBorder,
                                                    contentDescription = null,
                                                    tint = if (isFavorite) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurfaceVariant,
                                                )
                                            },
                                            onClick = {
                                                showOverflowMenu = false
                                                onToggleFavorite()
                                                interactionTick++
                                            },
                                            modifier = Modifier.testTag("player_overflow_favorite"),
                                        )
                                    }
                                }
                            }

                            // Center transport controls
                            val playButtonSize = if (compact) 52.dp else 68.dp
                            val playIconSize = if (compact) 32.dp else 40.dp
                            val transportIconSize = if (compact) 26.dp else 32.dp

                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(if (compact) 8.dp else 12.dp),
                                modifier = Modifier.align(Alignment.Center),
                            ) {
                                IconButton(
                                    onClick = {
                                        onPreviousEpisode()
                                        interactionTick++
                                    },
                                    enabled = playerState.hasPrevious || playerState.positionMs > 4_000L,
                                    modifier = Modifier.testTag("player_prev_button"),
                                ) {
                                    Icon(
                                        imageVector = Icons.Filled.SkipPrevious,
                                        contentDescription = stringResource(R.string.cd_previous),
                                        tint = Color.White.copy(alpha = if (playerState.hasPrevious || playerState.positionMs > 4_000L) 1f else 0.35f),
                                        modifier = Modifier.size(transportIconSize),
                                    )
                                }
                                IconButton(
                                    onClick = {
                                        onSeekBy(-10_000L)
                                        interactionTick++
                                    },
                                    modifier = Modifier.testTag("player_rewind_button"),
                                ) {
                                    Icon(
                                        imageVector = Icons.Filled.Replay10,
                                        contentDescription = stringResource(R.string.cd_rewind),
                                        tint = Color.White,
                                        modifier = Modifier.size(transportIconSize),
                                    )
                                }
                                Surface(
                                    color = MaterialTheme.colorScheme.primary,
                                    shape = CircleShape,
                                    modifier = Modifier
                                        .size(playButtonSize)
                                        .clickable {
                                            onTogglePlayPause()
                                            interactionTick++
                                        }
                                        .testTag("player_play_pause_button"),
                                ) {
                                    Box(contentAlignment = Alignment.Center) {
                                        Icon(
                                            imageVector = if (playerState.isPlaying) Icons.Filled.Pause else Icons.Filled.PlayArrow,
                                            contentDescription = if (playerState.isPlaying) {
                                                stringResource(R.string.cd_pause)
                                            } else {
                                                stringResource(R.string.cd_play)
                                            },
                                            tint = MaterialTheme.colorScheme.onPrimary,
                                            modifier = Modifier.size(playIconSize),
                                        )
                                    }
                                }
                                IconButton(
                                    onClick = {
                                        onSeekBy(10_000L)
                                        interactionTick++
                                    },
                                    modifier = Modifier.testTag("player_forward_button"),
                                ) {
                                    Icon(
                                        imageVector = Icons.Filled.Forward10,
                                        contentDescription = stringResource(R.string.cd_forward),
                                        tint = Color.White,
                                        modifier = Modifier.size(transportIconSize),
                                    )
                                }
                                IconButton(
                                    onClick = {
                                        onNextEpisode()
                                        interactionTick++
                                    },
                                    enabled = playerState.hasNext,
                                    modifier = Modifier.testTag("player_next_button"),
                                ) {
                                    Icon(
                                        imageVector = Icons.Filled.SkipNext,
                                        contentDescription = stringResource(R.string.cd_next),
                                        tint = Color.White.copy(alpha = if (playerState.hasNext) 1f else 0.35f),
                                        modifier = Modifier.size(transportIconSize),
                                    )
                                }
                            }

                            // Bottom bar: timestamps, seekbar with buffer, speed pill, split/fullscreen toggle
                            Column(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .align(Alignment.BottomCenter)
                                    .padding(horizontal = 12.dp, vertical = if (compact) 2.dp else 10.dp),
                            ) {
                                val displayPos = if (isScrubbing) scrubPositionMs else playerState.positionMs
                                val duration = playerState.durationMs.coerceAtLeast(1L)

                                Box(modifier = Modifier.fillMaxWidth(), contentAlignment = Alignment.Center) {
                                    Box(
                                        modifier = Modifier
                                            .fillMaxWidth()
                                            .padding(horizontal = 8.dp)
                                            .height(4.dp)
                                            .clip(RoundedCornerShape(2.dp))
                                            .background(Color.White.copy(alpha = 0.25f)),
                                    ) {
                                        Box(
                                            modifier = Modifier
                                                .fillMaxWidth(playerState.bufferedFraction)
                                                .height(4.dp)
                                                .background(Color.White.copy(alpha = 0.50f)),
                                        )
                                    }
                                    Slider(
                                        value = displayPos.toFloat().coerceIn(0f, duration.toFloat()),
                                        onValueChange = {
                                            isScrubbing = true
                                            scrubPositionMs = it.toLong()
                                            interactionTick++
                                        },
                                        onValueChangeFinished = {
                                            onSeekTo(scrubPositionMs)
                                            isScrubbing = false
                                            interactionTick++
                                        },
                                        valueRange = 0f..duration.toFloat(),
                                        colors = SliderDefaults.colors(
                                            thumbColor = MaterialTheme.colorScheme.primary,
                                            activeTrackColor = MaterialTheme.colorScheme.primary,
                                            inactiveTrackColor = Color.Transparent,
                                        ),
                                        modifier = Modifier
                                            .fillMaxWidth()
                                            .testTag("player_seek_slider"),
                                    )
                                }

                                Row(
                                    verticalAlignment = Alignment.CenterVertically,
                                    modifier = Modifier.fillMaxWidth(),
                                ) {
                                    Text(
                                        text = "${FormatUtils.formatDuration(displayPos)} / ${FormatUtils.formatDuration(playerState.durationMs)}",
                                        color = Color.White,
                                        style = MaterialTheme.typography.labelLarge,
                                        modifier = Modifier.weight(1f),
                                    )

                                    Text(
                                        text = playerState.aspectMode.label,
                                        color = Color.White.copy(alpha = 0.72f),
                                        style = MaterialTheme.typography.labelMedium,
                                        modifier = Modifier.padding(end = 8.dp),
                                    )

                                    Surface(
                                        color = Color.White.copy(alpha = 0.16f),
                                        shape = RoundedCornerShape(16.dp),
                                        modifier = Modifier
                                            .heightIn(min = 48.dp)
                                            .clickable {
                                                showSpeedSheet = true
                                                interactionTick++
                                            }
                                            .padding(horizontal = 2.dp)
                                            .testTag("player_speed_button"),
                                    ) {
                                        Box(
                                            contentAlignment = Alignment.Center,
                                            modifier = Modifier.padding(horizontal = 12.dp),
                                        ) {
                                            Text(
                                                text = FormatUtils.formatSpeed(playerState.playbackSpeed),
                                                color = Color.White,
                                                style = MaterialTheme.typography.labelLarge,
                                                fontWeight = FontWeight.Bold,
                                            )
                                        }
                                    }

                                    // Rotate button (alternative to swipe up/down orientation gestures)
                                    IconButton(
                                        onClick = {
                                            toggleLandscapeFullscreen()
                                            interactionTick++
                                        },
                                        modifier = Modifier.testTag("player_rotate_button"),
                                    ) {
                                        Icon(
                                            imageVector = Icons.Filled.ScreenRotation,
                                            contentDescription = if (wantsLandscapeFullscreen) {
                                                stringResource(R.string.cd_exit_fullscreen)
                                            } else {
                                                stringResource(R.string.cd_fullscreen)
                                            },
                                            tint = Color.White,
                                            modifier = Modifier.size(22.dp),
                                        )
                                    }

                                    // Full screen button (alternative to swipe up/down gestures)
                                    IconButton(
                                        onClick = {
                                            toggleLandscapeFullscreen()
                                            interactionTick++
                                        },
                                        modifier = Modifier.testTag("player_fullscreen_button"),
                                    ) {
                                        Icon(
                                            imageVector = if (wantsLandscapeFullscreen) Icons.Filled.FullscreenExit else Icons.Filled.Fullscreen,
                                            contentDescription = if (wantsLandscapeFullscreen) {
                                                stringResource(R.string.cd_exit_fullscreen)
                                            } else {
                                                stringResource(R.string.cd_fullscreen)
                                            },
                                            tint = Color.White,
                                            modifier = Modifier.size(28.dp),
                                        )
                                    }
                                }
                            }
                        }
                    }
                }

                // YouTube-style horizontal Up next card strip overlay in landscape full screen
                if (wantsLandscapeFullscreen && !isInPipMode) {
                    AnimatedVisibility(
                        visible = showHorizontalQueue && playerState.errorMessage == null,
                        enter = slideInVertically { it } + fadeIn(),
                        exit = slideOutVertically { it } + fadeOut(),
                        modifier = Modifier.align(Alignment.BottomCenter),
                    ) {
                        LandscapeUpNextStrip(
                            headerTitle = queueHeaderTitle,
                            videos = siblingVideos,
                            currentVideoId = video.id,
                            onPlayVideo = { target ->
                                showHorizontalQueue = false
                                onPlayFromQueue(target)
                            },
                            onDismiss = {
                                showHorizontalQueue = false
                                interactionTick++
                            },
                        )
                    }
                }
            }
        }

        if (wantsLandscapeFullscreen) {
            PlayerViewport(
                compact = false,
                viewportModifier = Modifier.fillMaxSize(),
            )
        } else {
            val upNextListState = rememberLazyListState()
            Column(
                    modifier = Modifier
                        .fillMaxSize()
                        .background(MaterialTheme.colorScheme.background)
                        .statusBarsPadding()
                        .navigationBarsPadding(),
                ) {
                    PlayerViewport(
                        compact = true,
                        portraitBox = true,
                        viewportModifier = Modifier
                            .fillMaxWidth()
                            .aspectRatio(16f / 9f),
                    )
                    LazyColumn(
                        state = upNextListState,
                        contentPadding = PaddingValues(bottom = 24.dp),
                        modifier = Modifier
                            .fillMaxWidth()
                            .weight(1f)
                            .background(MaterialTheme.colorScheme.background)
                            .testTag("player_portrait_up_next"),
                    ) {
                        item(key = "portrait_video_header") {
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(start = 16.dp, end = 4.dp, top = 12.dp, bottom = 10.dp),
                            ) {
                                Column(modifier = Modifier.weight(1f)) {
                                    Text(
                                        text = video.title,
                                        color = MaterialTheme.colorScheme.onBackground,
                                        style = MaterialTheme.typography.titleMedium,
                                        fontWeight = FontWeight.Bold,
                                        maxLines = 2,
                                        overflow = TextOverflow.Ellipsis,
                                    )
                                    val metaParts = buildList {
                                        val groupLabel = queueHeaderTitle.ifBlank { video.seriesName ?: video.folderName }
                                        if (groupLabel.isNotBlank()) add(groupLabel)
                                        if (video.durationMs > 0L) add(FormatUtils.formatDuration(video.durationMs))
                                        FormatUtils.formatResolution(video.width, video.height)?.let { add(it) }
                                    }
                                    if (metaParts.isNotEmpty()) {
                                        Spacer(modifier = Modifier.height(4.dp))
                                        Text(
                                            text = metaParts.joinToString(" • "),
                                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                                            style = MaterialTheme.typography.bodySmall,
                                            maxLines = 1,
                                            overflow = TextOverflow.Ellipsis,
                                        )
                                    }
                                }
                                IconButton(
                                    onClick = {
                                        enterLandscapeFullscreen()
                                        interactionTick++
                                    },
                                    modifier = Modifier.testTag("player_portrait_fullscreen_button"),
                                ) {
                                    Icon(
                                        imageVector = Icons.Filled.Fullscreen,
                                        contentDescription = stringResource(R.string.player_fullscreen),
                                        tint = MaterialTheme.colorScheme.onBackground,
                                    )
                                }
                            }
                        }

                        item(key = "portrait_divider") {
                            HorizontalDivider(
                                color = MaterialTheme.colorScheme.outlineVariant,
                                thickness = 1.dp,
                            )
                        }

                        item(key = "portrait_up_next_header") {
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(horizontal = 16.dp, vertical = 12.dp),
                            ) {
                                Text(
                                    text = stringResource(R.string.player_up_next),
                                    color = MaterialTheme.colorScheme.onBackground,
                                    style = MaterialTheme.typography.titleSmall,
                                    fontWeight = FontWeight.Bold,
                                    modifier = Modifier.weight(1f),
                                )
                                Text(
                                    text = if (siblingVideos.size == 1) "1 video" else "${siblingVideos.size} videos",
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                    style = MaterialTheme.typography.labelSmall,
                                )
                            }
                        }

                        if (siblingVideos.isEmpty()) {
                            item(key = "portrait_up_next_empty") {
                                Text(
                                    text = "No other videos in this series or folder",
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                    style = MaterialTheme.typography.bodySmall,
                                    modifier = Modifier.padding(horizontal = 16.dp, vertical = 8.dp),
                                )
                            }
                        } else {
                            itemsIndexed(
                                items = siblingVideos,
                                key = { _, item -> "p_up_${item.id}" },
                            ) { _, item ->
                                val isCurrent = item.id == video.id
                                Box(modifier = Modifier.padding(horizontal = 12.dp, vertical = 3.dp)) {
                                    QueueVideoRow(
                                        video = item,
                                        isCurrent = isCurrent,
                                        onClick = { if (!isCurrent) onPlayFromQueue(item) },
                                    )
                                }
                            }
                        }
                    }
                }
        }
    }

    // Speed selector sheet
    if (showSpeedSheet) {
        TrackPickerSheet(
            title = stringResource(R.string.player_speed),
            onDismiss = { showSpeedSheet = false },
        ) {
            PlaybackController.SPEED_OPTIONS.forEach { speed ->
                val selected = abs(playerState.playbackSpeed - speed) < 0.01f
                PickerOptionRow(
                    label = FormatUtils.formatSpeed(speed),
                    selected = selected,
                    onClick = {
                        onSelectSpeed(speed)
                        showSpeedSheet = false
                    },
                )
            }
        }
    }

    // Subtitles picker sheet
    if (showSubtitleSheet) {
        TrackPickerSheet(
            title = stringResource(R.string.player_subtitles),
            onDismiss = { showSubtitleSheet = false },
        ) {
            PickerOptionRow(
                label = stringResource(R.string.player_off),
                selected = playerState.subtitlesDisabled || playerState.subtitleTracks.none { it.isSelected },
                onClick = {
                    onSelectSubtitle(null)
                    showSubtitleSheet = false
                },
            )
            if (playerState.subtitleTracks.isEmpty()) {
                Text(
                    text = "No embedded or sibling .srt subtitles found for this video.",
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.padding(horizontal = 20.dp, vertical = 14.dp),
                )
            } else {
                playerState.subtitleTracks.forEach { option ->
                    PickerOptionRow(
                        label = if (option.isExternal) "${option.label} (SRT)" else option.label,
                        selected = option.isSelected,
                        onClick = {
                            onSelectSubtitle(option)
                            showSubtitleSheet = false
                        },
                    )
                }
            }
        }
    }

    // Audio tracks picker sheet
    if (showAudioSheet) {
        TrackPickerSheet(
            title = stringResource(R.string.player_audio_tracks),
            onDismiss = { showAudioSheet = false },
        ) {
            if (playerState.audioTracks.isEmpty()) {
                Text(
                    text = "No selectable audio tracks found.",
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.padding(horizontal = 20.dp, vertical = 14.dp),
                )
            } else {
                playerState.audioTracks.forEach { option ->
                    PickerOptionRow(
                        label = option.label,
                        selected = option.isSelected,
                        onClick = {
                            onSelectAudio(option)
                            showAudioSheet = false
                        },
                    )
                }
            }
        }
    }
}

@kotlin.OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun TrackPickerSheet(
    title: String,
    onDismiss: () -> Unit,
    content: @Composable () -> Unit,
) {
    val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
    ModalBottomSheet(
        onDismissRequest = onDismiss,
        sheetState = sheetState,
        containerColor = MaterialTheme.colorScheme.surface,
    ) {
        Column(modifier = Modifier.padding(bottom = 24.dp)) {
            Text(
                text = title,
                style = MaterialTheme.typography.titleLarge,
                modifier = Modifier.padding(horizontal = 20.dp, vertical = 10.dp),
            )
            content()
        }
    }
}

@Composable
private fun PickerOptionRow(
    label: String,
    selected: Boolean,
    onClick: () -> Unit,
) {
    Row(
        verticalAlignment = Alignment.CenterVertically,
        modifier = Modifier
            .fillMaxWidth()
            .heightIn(min = 52.dp)
            .clickable(onClick = onClick)
            .padding(horizontal = 20.dp),
    ) {
        Text(
            text = label,
            style = MaterialTheme.typography.bodyLarge,
            fontWeight = if (selected) FontWeight.Bold else FontWeight.Normal,
            color = if (selected) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurface,
            modifier = Modifier.weight(1f),
        )
        if (selected) {
            Icon(
                imageVector = Icons.Filled.Check,
                contentDescription = null,
                tint = MaterialTheme.colorScheme.primary,
                modifier = Modifier.size(20.dp),
            )
        }
    }
}

private tailrec fun Context.findActivity(): Activity? = when (this) {
    is Activity -> this
    is ContextWrapper -> baseContext.findActivity()
    else -> null
}
