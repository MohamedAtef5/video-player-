package com.example.ui

import android.app.Application
import android.content.Intent
import android.net.Uri
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.SavedStateHandle
import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.createSavedStateHandle
import androidx.lifecycle.viewModelScope
import androidx.lifecycle.viewmodel.CreationExtras
import com.example.CineVaultApp
import com.example.data.local.PreferencesRepository
import com.example.data.repository.LibraryFilter
import com.example.data.repository.LibraryGridItem
import com.example.data.repository.LibraryRepository
import com.example.data.repository.LibrarySnapshot
import com.example.data.repository.SeriesItem
import com.example.data.repository.SortField
import com.example.data.repository.SortOption
import com.example.data.repository.UserSettings
import com.example.data.repository.VideoAccessState
import com.example.data.repository.VideoItem
import com.example.data.scanner.MediaPermissionHelper
import com.example.data.scanner.ScanDiagnostics
import com.example.data.scanner.ScanProgress
import com.example.player.PlaybackController
import com.example.player.PlayerUiState
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

enum class AppTab {
    LIBRARY,
    SEARCH,
    SETTINGS,
}

sealed interface AppScreen {
    data object Root : AppScreen
    data class SeriesDetail(val seriesKey: String) : AppScreen
    data class FolderDetail(val folderPath: String) : AppScreen
    data object Diagnostics : AppScreen
    data object Grouping : AppScreen
}

data class HomeUiState(
    val accessState: VideoAccessState = VideoAccessState.DENIED,
    val selectedTab: AppTab = AppTab.LIBRARY,
    val backStack: List<AppScreen> = listOf(AppScreen.Root),
    val activeFilter: LibraryFilter = LibraryFilter.ALL,
    val searchQuery: String = "",
    val scanProgress: ScanProgress = ScanProgress(),
    val isRefreshing: Boolean = false,
    val statusMessage: String? = null,
    val permissionPromptDismissed: Boolean = false,
) {
    val currentScreen: AppScreen get() = backStack.lastOrNull() ?: AppScreen.Root
}

class CineVaultViewModel(
    application: Application,
    private val repository: LibraryRepository,
    private val preferences: PreferencesRepository,
    savedStateHandle: SavedStateHandle,
) : AndroidViewModel(application) {

    private val _uiState = MutableStateFlow(
        HomeUiState(accessState = MediaPermissionHelper.checkAccessState(application))
    )
    val uiState: StateFlow<HomeUiState> = _uiState.asStateFlow()

    val settings: StateFlow<UserSettings> = preferences.settings.stateIn(
        scope = viewModelScope,
        started = SharingStarted.WhileSubscribed(5_000),
        initialValue = UserSettings(),
    )

    val library: StateFlow<LibrarySnapshot> = repository.libraryFlow.stateIn(
        scope = viewModelScope,
        started = SharingStarted.WhileSubscribed(5_000),
        initialValue = LibrarySnapshot(),
    )

    val diagnostics: StateFlow<ScanDiagnostics> = repository.diagnostics

    val playbackController = PlaybackController(
        context = application,
        repository = repository,
        savedStateHandle = savedStateHandle,
        scope = viewModelScope,
        getResumeEnabled = { settings.value.resumeEnabled },
        getAutoPlayNext = { settings.value.autoPlayNext },
        getDefaultSpeed = { settings.value.defaultSpeed },
    )

    val playerState: StateFlow<PlayerUiState> = playbackController.state

    val filteredGridItems: StateFlow<List<LibraryGridItem>> = combine(
        library,
        uiState,
        settings,
    ) { snapshot, ui, userSettings ->
        val sort = userSettings.sortOption
        val rawItems: List<LibraryGridItem> = when (ui.activeFilter) {
            LibraryFilter.ALL -> {
                snapshot.series.map { LibraryGridItem.SeriesCard(it) }
            }
            LibraryFilter.MOVIES -> snapshot.movies.map { LibraryGridItem.MovieCard(it) }
            LibraryFilter.SERIES -> snapshot.series.map { LibraryGridItem.SeriesCard(it) }
            LibraryFilter.CONTINUE_WATCHING -> snapshot.continueWatching.map { LibraryGridItem.MovieCard(it) }
            LibraryFilter.RECENT -> {
                snapshot.allVideos
                    .sortedByDescending { it.dateAddedSec }
                    .map { LibraryGridItem.MovieCard(it) }
            }
            LibraryFilter.FOLDERS -> emptyList()
        }
        if (ui.activeFilter == LibraryFilter.RECENT || ui.activeFilter == LibraryFilter.CONTINUE_WATCHING) {
            rawItems
        } else {
            sortGridItems(rawItems, sort)
        }
    }.stateIn(
        scope = viewModelScope,
        started = SharingStarted.WhileSubscribed(5_000),
        initialValue = emptyList(),
    )

    init {
        viewModelScope.launch {
            scanLibrary()
        }
        viewModelScope.launch {
            library.collect { snapshot ->
                if (snapshot.allVideos.isNotEmpty()) {
                    playbackController.restoreFromSavedStateIfNeeded(snapshot.allVideos)
                }
            }
        }
    }

    fun onPermissionRequested() {
        viewModelScope.launch {
            preferences.markPermissionRequested()
        }
    }

    fun dismissPermissionPrompt() {
        _uiState.update { it.copy(permissionPromptDismissed = true) }
    }

    fun onPermissionResult() {
        val state = MediaPermissionHelper.checkAccessState(getApplication())
        _uiState.update { it.copy(accessState = state, permissionPromptDismissed = false) }
        repository.refreshDiagnosticsHeader()
        if (state != VideoAccessState.DENIED) {
            scanLibrary()
        }
    }

    fun onAppResumed() {
        val state = MediaPermissionHelper.checkAccessState(getApplication())
        val prev = _uiState.value.accessState
        _uiState.update { it.copy(accessState = state) }
        repository.refreshDiagnosticsHeader()
        if (state != VideoAccessState.DENIED && !_uiState.value.scanProgress.isScanning) {
            viewModelScope.launch {
                runCatching {
                    if (prev == VideoAccessState.DENIED) {
                        scanLibrary()
                    } else {
                        repository.rescanIfChanged { progress ->
                            _uiState.update { it.copy(scanProgress = progress) }
                        }
                    }
                }.onFailure { e ->
                    showMessage("Scan error: ${e.javaClass.simpleName}: ${e.message}")
                    _uiState.update { it.copy(isRefreshing = false, scanProgress = it.scanProgress.copy(isScanning = false)) }
                }
            }
        }
    }

    fun scanLibrary(isPullToRefresh: Boolean = false) {
        if (_uiState.value.scanProgress.isScanning) return
        val hasPerm = _uiState.value.accessState != VideoAccessState.DENIED
        _uiState.update {
            it.copy(
                scanProgress = it.scanProgress.copy(isScanning = true),
                isRefreshing = isPullToRefresh,
            )
        }
        viewModelScope.launch {
            runCatching {
                repository.rescanLibrary(hasMediaPermission = hasPerm) { progress ->
                    _uiState.update { it.copy(scanProgress = progress) }
                }
            }.onFailure { e ->
                showMessage("Scan error: ${e.javaClass.simpleName}: ${e.message}")
            }
            _uiState.update {
                it.copy(
                    isRefreshing = false,
                    scanProgress = it.scanProgress.copy(isScanning = false, hasCompletedInitialScan = true),
                )
            }
        }
    }

    fun addLinkedFolder(treeUri: Uri) {
        val app = getApplication<Application>()
        runCatching {
            val takeFlags = Intent.FLAG_GRANT_READ_URI_PERMISSION
            app.contentResolver.takePersistableUriPermission(treeUri, takeFlags)
        }.onFailure { e ->
            showMessage("Could not persist folder permission: ${e.message}")
        }
        viewModelScope.launch {
            runCatching {
                preferences.addLinkedFolder(treeUri.toString())
                _uiState.update {
                    it.copy(
                        scanProgress = it.scanProgress.copy(isScanning = true),
                        statusMessage = "Scanning selected folder…",
                    )
                }
                repository.rescanFoldersOnly { progress ->
                    _uiState.update { it.copy(scanProgress = progress) }
                }
                val count = diagnostics.value.folderVideosCount
                showMessage(if (count == 1) "Folder added • 1 video found" else "Folder added • $count videos found")
            }.onFailure { e ->
                showMessage("Folder scan failed: ${e.javaClass.simpleName}: ${e.message}")
            }
            _uiState.update {
                it.copy(scanProgress = it.scanProgress.copy(isScanning = false, hasCompletedInitialScan = true))
            }
        }
    }

    fun removeLinkedFolder(uriString: String) {
        val app = getApplication<Application>()
        runCatching {
            val uri = Uri.parse(uriString)
            app.contentResolver.releasePersistableUriPermission(uri, Intent.FLAG_GRANT_READ_URI_PERMISSION)
        }
        viewModelScope.launch {
            runCatching {
                preferences.removeLinkedFolder(uriString)
                repository.rescanFoldersOnly { progress ->
                    _uiState.update { it.copy(scanProgress = progress) }
                }
                showMessage("Folder removed")
            }.onFailure { e ->
                showMessage("Failed to remove folder: ${e.javaClass.simpleName}: ${e.message}")
            }
            _uiState.update {
                it.copy(scanProgress = it.scanProgress.copy(isScanning = false))
            }
        }
    }

    fun selectTab(tab: AppTab) {
        _uiState.update {
            it.copy(
                selectedTab = tab,
                backStack = listOf(AppScreen.Root),
            )
        }
    }

    fun openSeries(seriesKey: String) {
        _uiState.update {
            it.copy(backStack = it.backStack + AppScreen.SeriesDetail(seriesKey))
        }
    }

    fun openFolder(folderPath: String) {
        _uiState.update {
            it.copy(backStack = it.backStack + AppScreen.FolderDetail(folderPath))
        }
    }

    fun openDiagnostics() {
        repository.refreshDiagnosticsHeader()
        _uiState.update {
            it.copy(backStack = it.backStack + AppScreen.Diagnostics)
        }
        // Always run a fresh diagnostic scan when opening Diagnostics
        scanLibrary()
    }

    fun openGrouping() {
        _uiState.update {
            it.copy(backStack = it.backStack + AppScreen.Grouping)
        }
    }

    fun navigateBack(): Boolean {
        if (playerState.value.isExpanded) {
            playbackController.minimizePlayer()
            return true
        }
        val stack = _uiState.value.backStack
        if (stack.size > 1) {
            _uiState.update { it.copy(backStack = stack.dropLast(1)) }
            return true
        }
        if (_uiState.value.selectedTab != AppTab.LIBRARY) {
            _uiState.update { it.copy(selectedTab = AppTab.LIBRARY) }
            return true
        }
        return false
    }

    fun selectFilter(filter: LibraryFilter) {
        _uiState.update { it.copy(activeFilter = filter) }
    }

    fun updateSearchQuery(query: String) {
        _uiState.update { it.copy(searchQuery = query) }
    }

    fun commitSearch(query: String) {
        val trimmed = query.trim()
        if (trimmed.isNotEmpty()) {
            viewModelScope.launch {
                preferences.addRecentSearch(trimmed)
            }
        }
    }

    fun clearRecentSearches() {
        viewModelScope.launch { preferences.clearRecentSearches() }
    }

    fun setSortOption(option: SortOption) {
        viewModelScope.launch { preferences.setSortOption(option) }
    }

    fun setDarkTheme(enabled: Boolean) {
        viewModelScope.launch { preferences.setDarkTheme(enabled) }
    }

    fun setDefaultSpeed(speed: Float) {
        viewModelScope.launch { preferences.setDefaultSpeed(speed) }
        playbackController.setPlaybackSpeed(speed)
    }

    fun setAutoPlayNext(enabled: Boolean) {
        viewModelScope.launch { preferences.setAutoPlayNext(enabled) }
    }

    fun setResumeEnabled(enabled: Boolean) {
        viewModelScope.launch { preferences.setResumeEnabled(enabled) }
    }

    fun setHideHiddenFolders(enabled: Boolean) {
        viewModelScope.launch { preferences.setHideHiddenFolders(enabled) }
    }

    fun setSkipShortVideos(enabled: Boolean) {
        viewModelScope.launch { preferences.setSkipShortVideos(enabled) }
    }

    fun setSkipPendingItems(enabled: Boolean) {
        viewModelScope.launch { preferences.setSkipPendingItems(enabled) }
    }

    fun clearWatchHistory() {
        viewModelScope.launch {
            repository.clearWatchHistory()
            showMessage("Watch history cleared")
        }
    }

    fun markVideoWatched(video: VideoItem, watched: Boolean) {
        viewModelScope.launch {
            repository.markWatched(video.id, video.durationMs, watched)
        }
    }

    fun removeFromContinueWatching(video: VideoItem) {
        viewModelScope.launch {
            repository.removeFromContinueWatching(video.id)
            showMessage("Removed from Continue watching")
        }
    }

    fun assignVideoToSeries(video: VideoItem, seriesName: String, season: Int, episode: Int) {
        viewModelScope.launch {
            repository.assignVideoToSeries(video.id, seriesName, season, episode)
            showMessage("Added to $seriesName")
        }
    }

    fun treatVideoAsMovie(video: VideoItem) {
        viewModelScope.launch {
            repository.treatVideoAsMovie(video.id)
            showMessage("Moved to Movies")
        }
    }

    fun renameSeries(series: SeriesItem, newName: String) {
        viewModelScope.launch {
            repository.renameSeries(series.seriesKey, newName)
            showMessage("Renamed to $newName")
        }
    }

    fun mergeSeries(source: SeriesItem, target: SeriesItem) {
        viewModelScope.launch {
            repository.mergeSeries(source.seriesKey, target.seriesKey, target.title)
            showMessage("Merged into ${target.title}")
        }
    }

    fun splitSeries(series: SeriesItem) {
        viewModelScope.launch {
            repository.splitSeriesIntoMovies(series)
            showMessage("Split ${series.title} into movies")
            navigateBack()
        }
    }

    fun clearStatusMessage() {
        _uiState.update { it.copy(statusMessage = null) }
    }

    private fun showMessage(msg: String) {
        _uiState.update { it.copy(statusMessage = msg) }
    }

    private fun sortGridItems(items: List<LibraryGridItem>, sort: SortOption): List<LibraryGridItem> {
        val comparator = when (sort.field) {
            SortField.NAME -> compareBy<LibraryGridItem> { it.sortTitle.lowercase() }
            SortField.DATE_ADDED -> compareBy<LibraryGridItem> { it.sortDateAdded }
            SortField.DURATION -> compareBy<LibraryGridItem> { it.sortDuration }
            SortField.SIZE -> compareBy<LibraryGridItem> { it.sortSize }
        }
        return if (sort.ascending) items.sortedWith(comparator) else items.sortedWith(comparator.reversed())
    }

    override fun onCleared() {
        super.onCleared()
        playbackController.release()
    }

    companion object {
        val Factory: ViewModelProvider.Factory = object : ViewModelProvider.Factory {
            @Suppress("UNCHECKED_CAST")
            override fun <T : ViewModel> create(modelClass: Class<T>, extras: CreationExtras): T {
                val app = checkNotNull(extras[ViewModelProvider.AndroidViewModelFactory.APPLICATION_KEY]) as CineVaultApp
                val savedStateHandle = extras.createSavedStateHandle()
                return CineVaultViewModel(
                    application = app,
                    repository = app.container.libraryRepository,
                    preferences = app.container.preferencesRepository,
                    savedStateHandle = savedStateHandle,
                ) as T
            }
        }
    }
}
