package com.example

import android.app.ActivityManager
import android.app.KeyguardManager
import android.app.PendingIntent
import android.app.PictureInPictureParams
import android.app.RemoteAction
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.content.pm.PackageManager
import android.content.res.Configuration
import android.os.Build
import android.os.Bundle
import android.util.Rational
import androidx.activity.ComponentActivity
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.result.contract.ActivityResultContracts
import androidx.activity.viewModels
import androidx.core.content.ContextCompat
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutVertically
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.navigationBars
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Favorite
import androidx.compose.material.icons.filled.Search
import androidx.compose.material.icons.filled.Settings
import androidx.compose.material.icons.filled.VideoLibrary
import androidx.compose.material.icons.outlined.FavoriteBorder
import androidx.compose.material.icons.outlined.Search
import androidx.compose.material.icons.outlined.Settings
import androidx.compose.material.icons.outlined.VideoLibrary
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.NavigationBar
import androidx.compose.material3.NavigationBarItem
import androidx.compose.material3.NavigationBarItemDefaults
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.example.data.repository.SeriesItem
import com.example.data.repository.VideoAccessState
import com.example.data.repository.VideoItem
import com.example.data.scanner.MediaPermissionHelper
import com.example.ui.AppScreen
import com.example.ui.AppTab
import com.example.ui.CineVaultViewModel
import com.example.ui.components.AssignSeriesDialog
import com.example.ui.components.MergeSeriesDialog
import com.example.ui.components.RenameSeriesDialog
import com.example.ui.components.SeriesActionsSheet
import com.example.ui.components.SortBottomSheet
import com.example.ui.components.VideoActionsSheet
import com.example.player.PlayerUiState
import com.example.ui.screens.DiagnosticsScreen
import com.example.ui.screens.FavoritesScreen
import com.example.ui.screens.FolderDetailScreen
import com.example.ui.screens.GroupingScreen
import com.example.ui.screens.HomeScreen
import com.example.ui.screens.MiniPlayerBar
import com.example.ui.screens.PermissionScreen
import com.example.ui.screens.PlayerOverlay
import com.example.ui.screens.SearchScreen
import com.example.ui.screens.SeriesDetailScreen
import com.example.ui.screens.SettingsScreen
import com.example.ui.screens.resetWindowBrightness
import com.example.ui.theme.CineVaultTheme

class MainActivity : ComponentActivity() {

    companion object {
        const val ACTION_PIP_PLAY_PAUSE = "com.example.cinevault.ACTION_PIP_PLAY_PAUSE"
        const val ACTION_PIP_CLOSE = "com.example.cinevault.ACTION_PIP_CLOSE"
        private const val REQUEST_PIP_PLAY_PAUSE = 1001
        private const val REQUEST_PIP_CLOSE = 1002
    }

    private val viewModel: CineVaultViewModel by viewModels { CineVaultViewModel.Factory }
    private var isInPipModeState by mutableStateOf(false)
    private var wasInPipMode: Boolean = false

    private val pipActionReceiver = object : BroadcastReceiver() {
        override fun onReceive(context: Context?, intent: Intent?) {
            when (intent?.action) {
                ACTION_PIP_PLAY_PAUSE -> {
                    viewModel.playbackController.togglePlayPause()
                    updatePipParams(viewModel.playerState.value)
                }
                ACTION_PIP_CLOSE -> {
                    stopAndReleaseForPipClose()
                }
            }
        }
    }

    private val screenOffReceiver = object : BroadcastReceiver() {
        override fun onReceive(context: Context?, intent: Intent?) {
            if (intent?.action == Intent.ACTION_SCREEN_OFF) {
                viewModel.playbackController.pause()
            }
        }
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.P) {
            setTaskDescription(
                ActivityManager.TaskDescription.Builder()
                    .setLabel(getString(R.string.app_name))
                    .build()
            )
        }
        val filter = IntentFilter().apply {
            addAction(ACTION_PIP_PLAY_PAUSE)
            addAction(ACTION_PIP_CLOSE)
        }
        ContextCompat.registerReceiver(this, pipActionReceiver, filter, ContextCompat.RECEIVER_NOT_EXPORTED)
        val screenOffFilter = IntentFilter(Intent.ACTION_SCREEN_OFF)
        ContextCompat.registerReceiver(this, screenOffReceiver, screenOffFilter, ContextCompat.RECEIVER_NOT_EXPORTED)
        setContent {
            val settings by viewModel.settings.collectAsStateWithLifecycle()
            val playerState by viewModel.playerState.collectAsStateWithLifecycle()

            LaunchedEffect(playerState.isPlaying, playerState.currentVideo?.id, playerState.hasActiveVideo) {
                if (playerState.hasActiveVideo) {
                    updatePipParams(playerState)
                }
            }

            CineVaultTheme(darkTheme = settings.darkTheme) {
                CineVaultRoot(
                    viewModel = viewModel,
                    isInPipMode = isInPipModeState,
                )
            }
        }
    }

    override fun onResume() {
        super.onResume()
        wasInPipMode = false
    }

    override fun onUserLeaveHint() {
        super.onUserLeaveHint()
        val state = viewModel.playerState.value
        if (state.hasActiveVideo && state.isPlaying && supportsPip()) {
            resetWindowBrightness(window)
            viewModel.playbackController.expandPlayer()
            val entered = runCatching {
                enterPictureInPictureMode(buildPipParams(state))
            }.getOrDefault(false)
            if (entered) {
                wasInPipMode = true
            }
        }
    }

    override fun onPictureInPictureModeChanged(isInPictureInPictureMode: Boolean, newConfig: Configuration) {
        super.onPictureInPictureModeChanged(isInPictureInPictureMode, newConfig)
        isInPipModeState = isInPictureInPictureMode
        if (isInPictureInPictureMode) {
            wasInPipMode = true
            resetWindowBrightness(window)
        } else if (wasInPipMode && !lifecycle.currentState.isAtLeast(Lifecycle.State.STARTED)) {
            // PiP window was swiped away, closed, or dismissed by the system (not expanded back to foreground)
            stopAndReleaseForPipClose()
        }
    }

    override fun onStop() {
        super.onStop()
        resetWindowBrightness(window)
        val keyguardManager = getSystemService(Context.KEYGUARD_SERVICE) as? KeyguardManager
        val isLocked = keyguardManager?.isKeyguardLocked == true
        if (isLocked) {
            viewModel.playbackController.pause()
        }
        if (wasInPipMode || isInPipModeState) {
            // PiP window is no longer visible: stop audio and release the player completely
            stopAndReleaseForPipClose()
        } else {
            viewModel.playbackController.saveCurrentPositionNow()
        }
    }

    internal fun stopAndReleaseForPipClose() {
        val hadPip = isInPipModeState
        wasInPipMode = false
        isInPipModeState = false
        resetWindowBrightness(window)
        viewModel.playbackController.closeAndReleasePlayer()
        if (hadPip) {
            runCatching { moveTaskToBack(true) }
        }
    }

    override fun onDestroy() {
        runCatching { unregisterReceiver(pipActionReceiver) }
        runCatching { unregisterReceiver(screenOffReceiver) }
        super.onDestroy()
    }

    private fun supportsPip(): Boolean {
        return packageManager.hasSystemFeature(PackageManager.FEATURE_PICTURE_IN_PICTURE)
    }

    private fun updatePipParams(state: PlayerUiState) {
        if (!supportsPip()) return
        runCatching {
            setPictureInPictureParams(buildPipParams(state))
        }
    }

    private fun buildPipParams(state: PlayerUiState): PictureInPictureParams {
        val ratio = computeSafeAspectRatio(state.currentVideo)
        val playPauseIntent = Intent(ACTION_PIP_PLAY_PAUSE).setPackage(packageName)
        val playPausePending = PendingIntent.getBroadcast(
            this,
            REQUEST_PIP_PLAY_PAUSE,
            playPauseIntent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
        )
        val playPauseIcon = if (state.isPlaying) {
            android.graphics.drawable.Icon.createWithResource(this, R.drawable.ic_pip_pause)
        } else {
            android.graphics.drawable.Icon.createWithResource(this, R.drawable.ic_pip_play)
        }
        val playPauseTitle = getString(if (state.isPlaying) R.string.pip_pause else R.string.pip_play)
        val playPauseAction = RemoteAction(playPauseIcon, playPauseTitle, playPauseTitle, playPausePending)

        val closeIntent = Intent(ACTION_PIP_CLOSE).setPackage(packageName)
        val closePending = PendingIntent.getBroadcast(
            this,
            REQUEST_PIP_CLOSE,
            closeIntent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
        )
        val closeIcon = android.graphics.drawable.Icon.createWithResource(this, R.drawable.ic_pip_close)
        val closeTitle = getString(R.string.pip_close)
        val closeAction = RemoteAction(closeIcon, closeTitle, closeTitle, closePending)

        val builder = PictureInPictureParams.Builder()
            .setAspectRatio(ratio)
            .setActions(listOf(playPauseAction, closeAction))

        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
            builder.setAutoEnterEnabled(false)
        }
        return builder.build()
    }

    private fun computeSafeAspectRatio(video: VideoItem?): Rational {
        if (video == null || video.width <= 0 || video.height <= 0) {
            return Rational(16, 9)
        }
        val raw = video.width.toFloat() / video.height.toFloat()
        return when {
            raw < 0.42f -> Rational(42, 100)
            raw > 2.39f -> Rational(239, 100)
            else -> Rational((raw * 100).toInt().coerceIn(42, 239), 100)
        }
    }
}

@Composable
private fun CineVaultRoot(
    viewModel: CineVaultViewModel,
    isInPipMode: Boolean,
) {
    val uiState by viewModel.uiState.collectAsStateWithLifecycle()
    val settings by viewModel.settings.collectAsStateWithLifecycle()
    val library by viewModel.library.collectAsStateWithLifecycle()
    val gridItems by viewModel.filteredGridItems.collectAsStateWithLifecycle()
    val playerState by viewModel.playerState.collectAsStateWithLifecycle()
    val diagnostics by viewModel.diagnostics.collectAsStateWithLifecycle()

    val snackbarHostState = remember { SnackbarHostState() }
    val lifecycleOwner = LocalLifecycleOwner.current

    // Compute sibling videos for portrait Up next & landscape split view (folder series, or active queue)
    val currentVideo = playerState.currentVideo
    val isCurrentFavorite = currentVideo != null && currentVideo.contentUri in library.favoriteUris
    val siblingInfo = remember(currentVideo?.id, currentVideo?.seriesKey, currentVideo?.relativePath, currentVideo?.folderName, library.series, library.folders, playerState.queue) {
        if (currentVideo == null) {
            "" to emptyList<VideoItem>()
        } else {
            val seriesMatch = library.series.firstOrNull { series ->
                series.allEpisodes.any { it.id == currentVideo.id }
            }
            val folderMatch = library.folders.firstOrNull {
                it.folderPath == currentVideo.relativePath.ifBlank { currentVideo.folderName }
            }
            when {
                seriesMatch != null -> seriesMatch.title to seriesMatch.allEpisodes
                playerState.queue.size > 1 -> "Up next" to playerState.queue
                folderMatch != null -> folderMatch.folderName to folderMatch.videos
                else -> currentVideo.folderName.ifBlank { "Up next" } to listOf(currentVideo)
            }
        }
    }

    // In PiP mode show only the clean video player surface
    if (isInPipMode && playerState.hasActiveVideo) {
        PlayerOverlay(
            playerState = playerState,
            exoPlayer = viewModel.playbackController.exoPlayer,
            isInPipMode = true,
            siblingVideos = siblingInfo.second,
            queueHeaderTitle = siblingInfo.first,
            onMinimize = { viewModel.playbackController.minimizePlayer() },
            onTogglePlayPause = { viewModel.playbackController.togglePlayPause() },
            onSeekTo = { viewModel.playbackController.seekTo(it) },
            onSeekBy = { viewModel.playbackController.seekBy(it) },
            onNextEpisode = { viewModel.playbackController.playNextEpisode() },
            onPreviousEpisode = { viewModel.playbackController.playPreviousEpisode() },
            onSelectSpeed = { viewModel.playbackController.setPlaybackSpeed(it) },
            onCycleAspectMode = { viewModel.playbackController.cycleAspectMode() },
            onToggleLock = { viewModel.playbackController.toggleLock() },
            onSelectSubtitle = { viewModel.playbackController.selectSubtitleTrack(it) },
            onSelectAudio = { viewModel.playbackController.selectAudioTrack(it) },
            onCancelCountdown = { viewModel.playbackController.cancelCountdown() },
            onSetFullscreenLandscape = { viewModel.playbackController.setFullscreenLandscape(it) },
            onDismissError = { viewModel.playbackController.closePlayer() },
            onPlayFromQueue = { vid ->
                viewModel.playbackController.playVideo(vid, siblingInfo.second, startExpanded = true, preserveOrientation = true)
            },
            onToggleTrueFullscreen = { viewModel.playbackController.toggleTrueFullscreen() },
            onSetTrueFullscreen = { viewModel.playbackController.setTrueFullscreen(it) },
        )
        return
    }

    // Re-check permission and re-scan if MediaStore changed when returning to foreground
    DisposableEffect(lifecycleOwner) {
        val observer = LifecycleEventObserver { _, event ->
            if (event == Lifecycle.Event.ON_RESUME) {
                viewModel.onAppResumed()
            }
        }
        lifecycleOwner.lifecycle.addObserver(observer)
        onDispose { lifecycleOwner.lifecycle.removeObserver(observer) }
    }

    val context = androidx.compose.ui.platform.LocalContext.current

    val permissionLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.RequestMultiplePermissions()
    ) {
        viewModel.onPermissionResult()
    }

    val allowAllVideoLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.RequestPermission()
    ) {
        viewModel.onPermissionResult()
    }

    // Display transient feedback messages
    LaunchedEffect(uiState.statusMessage) {
        val msg = uiState.statusMessage ?: return@LaunchedEffect
        snackbarHostState.showSnackbar(msg)
        viewModel.clearStatusMessage()
    }

    // Dialog / BottomSheet state
    var showSortSheet by remember { mutableStateOf(false) }
    var selectedVideoForSheet by remember { mutableStateOf<Pair<VideoItem, Boolean>?>(null) }
    var videoForAssignSeries by remember { mutableStateOf<VideoItem?>(null) }
    var selectedSeriesForSheet by remember { mutableStateOf<SeriesItem?>(null) }
    var seriesForRename by remember { mutableStateOf<SeriesItem?>(null) }
    var seriesForMerge by remember { mutableStateOf<SeriesItem?>(null) }

    val isInDetailWithMiniPlayer = playerState.isMinimized &&
        playerState.hasActiveVideo &&
        (uiState.currentScreen is AppScreen.SeriesDetail || uiState.currentScreen is AppScreen.FolderDetail)

    val miniPlayerComposable: @Composable () -> Unit = {
        MiniPlayerBar(
            playerState = playerState,
            exoPlayer = viewModel.playbackController.exoPlayer,
            onExpand = { viewModel.playbackController.expandPlayer() },
            onTogglePlayPause = { viewModel.playbackController.togglePlayPause() },
            onClose = { viewModel.playbackController.closePlayer() },
        )
    }

    val showPermissionGate = uiState.accessState == VideoAccessState.DENIED &&
        !uiState.permissionPromptDismissed &&
        library.allVideos.isEmpty()

    Box(modifier = Modifier.fillMaxSize()) {
        if (showPermissionGate) {
            Scaffold(
                containerColor = MaterialTheme.colorScheme.background,
                contentWindowInsets = WindowInsets.safeDrawing,
            ) { innerPadding ->
                PermissionScreen(
                    accessState = uiState.accessState,
                    wasDeniedBefore = settings.permissionRequestedBefore,
                    onGrantAccess = {
                        viewModel.onPermissionRequested()
                        permissionLauncher.launch(MediaPermissionHelper.requiredPermissions())
                    },
                    onNotNow = { viewModel.dismissPermissionPrompt() },
                    modifier = Modifier.padding(innerPadding),
                )
            }
        } else {
            Scaffold(
                containerColor = MaterialTheme.colorScheme.background,
                contentWindowInsets = WindowInsets.safeDrawing,
                snackbarHost = { SnackbarHost(snackbarHostState) },
                bottomBar = {
                    Column(modifier = Modifier.windowInsetsPadding(WindowInsets.navigationBars)) {
                        // On Home/Search/Settings, dock mini player directly above bottom navigation bar
                        AnimatedVisibility(
                            visible = playerState.isMinimized && playerState.hasActiveVideo && !isInDetailWithMiniPlayer,
                            enter = slideInVertically { it } + fadeIn(),
                            exit = slideOutVertically { it } + fadeOut(),
                        ) {
                            miniPlayerComposable()
                        }

                        NavigationBar(
                            containerColor = MaterialTheme.colorScheme.surface,
                            tonalElevation = 0.dp,
                            windowInsets = WindowInsets(0, 0, 0, 0),
                        ) {
                            NavigationBarItem(
                                selected = uiState.selectedTab == AppTab.LIBRARY,
                                onClick = { viewModel.selectTab(AppTab.LIBRARY) },
                                icon = {
                                    Icon(
                                        imageVector = if (uiState.selectedTab == AppTab.LIBRARY) Icons.Filled.VideoLibrary else Icons.Outlined.VideoLibrary,
                                        contentDescription = stringResource(R.string.nav_library),
                                    )
                                },
                                label = { Text(stringResource(R.string.nav_library)) },
                                colors = NavigationBarItemDefaults.colors(
                                    selectedIconColor = MaterialTheme.colorScheme.onPrimary,
                                    selectedTextColor = MaterialTheme.colorScheme.primary,
                                    indicatorColor = MaterialTheme.colorScheme.primary,
                                    unselectedIconColor = MaterialTheme.colorScheme.onSurfaceVariant,
                                    unselectedTextColor = MaterialTheme.colorScheme.onSurfaceVariant,
                                ),
                                modifier = Modifier.testTag("nav_tab_library"),
                            )
                            NavigationBarItem(
                                selected = uiState.selectedTab == AppTab.FAVORITES,
                                onClick = { viewModel.selectTab(AppTab.FAVORITES) },
                                icon = {
                                    Icon(
                                        imageVector = if (uiState.selectedTab == AppTab.FAVORITES) Icons.Filled.Favorite else Icons.Outlined.FavoriteBorder,
                                        contentDescription = stringResource(R.string.nav_favorites),
                                    )
                                },
                                label = { Text(stringResource(R.string.nav_favorites)) },
                                colors = NavigationBarItemDefaults.colors(
                                    selectedIconColor = MaterialTheme.colorScheme.onPrimary,
                                    selectedTextColor = MaterialTheme.colorScheme.primary,
                                    indicatorColor = MaterialTheme.colorScheme.primary,
                                    unselectedIconColor = MaterialTheme.colorScheme.onSurfaceVariant,
                                    unselectedTextColor = MaterialTheme.colorScheme.onSurfaceVariant,
                                ),
                                modifier = Modifier.testTag("nav_tab_favorites"),
                            )
                            NavigationBarItem(
                                selected = uiState.selectedTab == AppTab.SEARCH,
                                onClick = { viewModel.selectTab(AppTab.SEARCH) },
                                icon = {
                                    Icon(
                                        imageVector = if (uiState.selectedTab == AppTab.SEARCH) Icons.Filled.Search else Icons.Outlined.Search,
                                        contentDescription = stringResource(R.string.nav_search),
                                    )
                                },
                                label = { Text(stringResource(R.string.nav_search)) },
                                colors = NavigationBarItemDefaults.colors(
                                    selectedIconColor = MaterialTheme.colorScheme.onPrimary,
                                    selectedTextColor = MaterialTheme.colorScheme.primary,
                                    indicatorColor = MaterialTheme.colorScheme.primary,
                                    unselectedIconColor = MaterialTheme.colorScheme.onSurfaceVariant,
                                    unselectedTextColor = MaterialTheme.colorScheme.onSurfaceVariant,
                                ),
                                modifier = Modifier.testTag("nav_tab_search"),
                            )
                            NavigationBarItem(
                                selected = uiState.selectedTab == AppTab.SETTINGS,
                                onClick = { viewModel.selectTab(AppTab.SETTINGS) },
                                icon = {
                                    Icon(
                                        imageVector = if (uiState.selectedTab == AppTab.SETTINGS) Icons.Filled.Settings else Icons.Outlined.Settings,
                                        contentDescription = stringResource(R.string.nav_settings),
                                    )
                                },
                                label = { Text(stringResource(R.string.nav_settings)) },
                                colors = NavigationBarItemDefaults.colors(
                                    selectedIconColor = MaterialTheme.colorScheme.onPrimary,
                                    selectedTextColor = MaterialTheme.colorScheme.primary,
                                    indicatorColor = MaterialTheme.colorScheme.primary,
                                    unselectedIconColor = MaterialTheme.colorScheme.onSurfaceVariant,
                                    unselectedTextColor = MaterialTheme.colorScheme.onSurfaceVariant,
                                ),
                                modifier = Modifier.testTag("nav_tab_settings"),
                            )
                        }
                    }
                },
            ) { innerPadding ->
                val contentBottomPadding = PaddingValues(bottom = 12.dp)
                Box(
                    modifier = Modifier
                        .fillMaxSize()
                        .padding(innerPadding),
                ) {
                    when (val screen = uiState.currentScreen) {
                        is AppScreen.SeriesDetail -> {
                            val series = library.series.firstOrNull { it.seriesKey == screen.seriesKey }
                            if (series != null) {
                                SeriesDetailScreen(
                                    series = series,
                                    currentPlayingId = playerState.currentVideo?.id,
                                    isMiniPlayerActive = playerState.isMinimized && playerState.hasActiveVideo,
                                    bottomContentPadding = contentBottomPadding,
                                    onBack = { viewModel.navigateBack() },
                                    onPlayEpisode = { ep, queue ->
                                        // Picking another episode while mini player is up loads it right into mini player!
                                        if (playerState.isMinimized && playerState.hasActiveVideo) {
                                            viewModel.playbackController.playInMiniPlayer(ep, queue)
                                        } else {
                                            viewModel.playbackController.playVideo(ep, queue)
                                        }
                                    },
                                    onEpisodeMoreClick = { ep -> selectedVideoForSheet = ep to false },
                                    onSeriesMoreClick = { s -> selectedSeriesForSheet = s },
                                    onToggleFavorite = viewModel::toggleFavorite,
                                    miniPlayerSlot = miniPlayerComposable,
                                )
                            } else {
                                LaunchedEffect(screen.seriesKey) { viewModel.navigateBack() }
                            }
                        }

                        is AppScreen.FolderDetail -> {
                            val folder = library.folders.firstOrNull { it.folderPath == screen.folderPath }
                            if (folder != null) {
                                FolderDetailScreen(
                                    folder = folder,
                                    currentPlayingId = playerState.currentVideo?.id,
                                    isMiniPlayerActive = playerState.isMinimized && playerState.hasActiveVideo,
                                    bottomContentPadding = contentBottomPadding,
                                    onBack = { viewModel.navigateBack() },
                                    onPlayVideo = { vid, queue ->
                                        if (playerState.isMinimized && playerState.hasActiveVideo) {
                                            viewModel.playbackController.playInMiniPlayer(vid, queue)
                                        } else {
                                            viewModel.playbackController.playVideo(vid, queue)
                                        }
                                    },
                                    onVideoMoreClick = { vid -> selectedVideoForSheet = vid to false },
                                    onToggleFavorite = viewModel::toggleFavorite,
                                    miniPlayerSlot = miniPlayerComposable,
                                )
                            } else {
                                LaunchedEffect(screen.folderPath) { viewModel.navigateBack() }
                            }
                        }

                        is AppScreen.Diagnostics -> {
                            DiagnosticsScreen(
                                diagnostics = diagnostics,
                                isScanning = uiState.scanProgress.isScanning,
                                visibleVideosCount = library.allVideos.size,
                                bottomContentPadding = contentBottomPadding,
                                onBack = { viewModel.navigateBack() },
                                onRunScan = { viewModel.scanLibrary() },
                            )
                        }

                        is AppScreen.Grouping -> {
                            GroupingScreen(
                                seriesList = library.series,
                                movies = library.movies,
                                bottomContentPadding = contentBottomPadding,
                                onBack = { viewModel.navigateBack() },
                                onVideoClick = { vid -> videoForAssignSeries = vid },
                                onSeriesClick = { series -> selectedSeriesForSheet = series },
                            )
                        }

                        AppScreen.Root -> {
                            when (uiState.selectedTab) {
                                AppTab.LIBRARY -> HomeScreen(
                                    accessState = uiState.accessState,
                                    activeFilter = uiState.activeFilter,
                                    scanProgress = uiState.scanProgress,
                                    isRefreshing = uiState.isRefreshing,
                                    totalVisibleVideos = library.allVideos.size,
                                    rawTotalVideos = library.rawTotalVideosCount,
                                    lastException = diagnostics.lastException,
                                    gridItems = gridItems,
                                    continueWatching = library.continueWatching,
                                    folders = library.folders,
                                    bottomContentPadding = contentBottomPadding,
                                    onSelectFilter = viewModel::selectFilter,
                                    onOpenSearch = { viewModel.selectTab(AppTab.SEARCH) },
                                    onOpenSort = { showSortSheet = true },
                                    onOpenSettings = { viewModel.selectTab(AppTab.SETTINGS) },
                                    onOpenGrouping = { viewModel.openGrouping() },
                                    onRefresh = { viewModel.scanLibrary(isPullToRefresh = true) },
                                    onAllowAllVideos = {
                                        if (android.os.Build.VERSION.SDK_INT >= android.os.Build.VERSION_CODES.TIRAMISU) {
                                            allowAllVideoLauncher.launch(android.Manifest.permission.READ_MEDIA_VIDEO)
                                        } else {
                                            MediaPermissionHelper.openAppPermissionSettings(context)
                                        }
                                    },
                                    onAllowAccess = {
                                        viewModel.onPermissionRequested()
                                        permissionLauncher.launch(MediaPermissionHelper.requiredPermissions())
                                    },
                                    onPlayVideo = { vid, queue ->
                                        viewModel.playbackController.playVideo(vid, queue)
                                    },
                                    onOpenSeries = { series -> viewModel.openSeries(series.seriesKey) },
                                    onOpenFolder = { folder -> viewModel.openFolder(folder.folderPath) },
                                    onVideoLongClick = { vid, isContinue ->
                                        selectedVideoForSheet = vid to isContinue
                                    },
                                    onSeriesLongClick = { s -> selectedSeriesForSheet = s },
                                    onToggleFavorite = viewModel::toggleFavorite,
                                )

                                AppTab.FAVORITES -> FavoritesScreen(
                                    favorites = library.favorites,
                                    query = uiState.favoritesQuery,
                                    bottomContentPadding = contentBottomPadding,
                                    onQueryChange = viewModel::updateFavoritesQuery,
                                    onPlayVideo = { vid, queue ->
                                        viewModel.playbackController.playVideo(vid, queue)
                                    },
                                    onRemoveFavorite = viewModel::removeFavorite,
                                    onVideoLongClick = { vid ->
                                        selectedVideoForSheet = vid to false
                                    },
                                )

                                AppTab.SEARCH -> SearchScreen(
                                    query = uiState.searchQuery,
                                    recentSearches = settings.recentSearches,
                                    library = library,
                                    currentPlayingId = playerState.currentVideo?.id,
                                    bottomContentPadding = contentBottomPadding,
                                    onQueryChange = viewModel::updateSearchQuery,
                                    onCommitSearch = viewModel::commitSearch,
                                    onClearRecent = viewModel::clearRecentSearches,
                                    onPlayVideo = { vid, queue ->
                                        viewModel.playbackController.playVideo(vid, queue)
                                    },
                                    onOpenSeries = { s -> viewModel.openSeries(s.seriesKey) },
                                    onVideoMoreClick = { vid -> selectedVideoForSheet = vid to false },
                                    onToggleFavorite = viewModel::toggleFavorite,
                                )

                                AppTab.SETTINGS -> SettingsScreen(
                                    settings = settings,
                                    isScanning = uiState.scanProgress.isScanning,
                                    totalVideos = library.allVideos.size,
                                    bottomContentPadding = contentBottomPadding,
                                    onDarkThemeChange = viewModel::setDarkTheme,
                                    onDefaultSpeedChange = viewModel::setDefaultSpeed,
                                    onAutoPlayNextChange = viewModel::setAutoPlayNext,
                                    onResumeEnabledChange = viewModel::setResumeEnabled,
                                    onRescanClick = { viewModel.scanLibrary() },
                                    onOpenGrouping = { viewModel.openGrouping() },
                                    onOpenDiagnostics = { viewModel.openDiagnostics() },
                                    onClearHistory = viewModel::clearWatchHistory,
                                )
                            }
                        }
                    }
                }
            }
        }

        // Full-screen immersive player overlay
        AnimatedVisibility(
            visible = playerState.isExpanded && playerState.hasActiveVideo,
            enter = slideInVertically { it / 2 } + fadeIn(),
            exit = slideOutVertically { it } + fadeOut(),
        ) {
            PlayerOverlay(
                playerState = playerState,
                exoPlayer = viewModel.playbackController.exoPlayer,
                isInPipMode = false,
                siblingVideos = siblingInfo.second,
                queueHeaderTitle = siblingInfo.first,
                onMinimize = { viewModel.playbackController.minimizePlayer() },
                onTogglePlayPause = { viewModel.playbackController.togglePlayPause() },
                onSeekTo = { viewModel.playbackController.seekTo(it) },
                onSeekBy = { viewModel.playbackController.seekBy(it) },
                onNextEpisode = { viewModel.playbackController.playNextEpisode() },
                onPreviousEpisode = { viewModel.playbackController.playPreviousEpisode() },
                onSelectSpeed = { viewModel.playbackController.setPlaybackSpeed(it) },
                onCycleAspectMode = { viewModel.playbackController.cycleAspectMode() },
                onToggleLock = { viewModel.playbackController.toggleLock() },
                onSelectSubtitle = { viewModel.playbackController.selectSubtitleTrack(it) },
                onSelectAudio = { viewModel.playbackController.selectAudioTrack(it) },
                onCancelCountdown = { viewModel.playbackController.cancelCountdown() },
                onSetFullscreenLandscape = { viewModel.playbackController.setFullscreenLandscape(it) },
                onDismissError = { viewModel.playbackController.closePlayer() },
                onPlayFromQueue = { vid ->
                    viewModel.playbackController.playVideo(vid, siblingInfo.second, startExpanded = true, preserveOrientation = true)
                },
                onToggleTrueFullscreen = { viewModel.playbackController.toggleTrueFullscreen() },
                onSetTrueFullscreen = { viewModel.playbackController.setTrueFullscreen(it) },
                isFavorite = isCurrentFavorite,
                onToggleFavorite = {
                    currentVideo?.let { viewModel.toggleFavorite(it) }
                },
            )
        }
    }

    // Bottom sheets & dialogs
    if (showSortSheet) {
        SortBottomSheet(
            currentSort = settings.sortOption,
            onDismiss = { showSortSheet = false },
            onSelectSort = viewModel::setSortOption,
        )
    }

    selectedVideoForSheet?.let { (video, isContinue) ->
        VideoActionsSheet(
            video = video,
            isFavorite = video.contentUri in library.favoriteUris,
            isContinueWatching = isContinue,
            onDismiss = { selectedVideoForSheet = null },
            onToggleFavorite = { viewModel.toggleFavorite(video) },
            onAddOrMoveToSeries = { videoForAssignSeries = video },
            onTreatAsMovie = { viewModel.treatVideoAsMovie(video) },
            onToggleWatched = { viewModel.markVideoWatched(video, !video.isWatched) },
            onRemoveFromContinue = { viewModel.removeFromContinueWatching(video) },
        )
    }

    videoForAssignSeries?.let { video ->
        AssignSeriesDialog(
            video = video,
            existingSeries = library.series,
            onDismiss = { videoForAssignSeries = null },
            onConfirm = { name, season, episode ->
                viewModel.assignVideoToSeries(video, name, season, episode)
                videoForAssignSeries = null
            },
        )
    }

    selectedSeriesForSheet?.let { series ->
        SeriesActionsSheet(
            series = series,
            canMerge = library.series.size > 1,
            onDismiss = { selectedSeriesForSheet = null },
            onRename = { seriesForRename = series },
            onMerge = { seriesForMerge = series },
            onSplit = { viewModel.splitSeries(series) },
        )
    }

    seriesForRename?.let { series ->
        RenameSeriesDialog(
            series = series,
            onDismiss = { seriesForRename = null },
            onConfirm = { newName ->
                viewModel.renameSeries(series, newName)
                seriesForRename = null
            },
        )
    }

    seriesForMerge?.let { source ->
        MergeSeriesDialog(
            source = source,
            candidates = library.series.filter { it.seriesKey != source.seriesKey },
            onDismiss = { seriesForMerge = null },
            onSelectTarget = { target ->
                viewModel.mergeSeries(source, target)
                seriesForMerge = null
            },
        )
    }
}
