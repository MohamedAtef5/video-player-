package com.example.data.local

import android.content.Context
import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.booleanPreferencesKey
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.emptyPreferences
import androidx.datastore.preferences.core.floatPreferencesKey
import androidx.datastore.preferences.core.longPreferencesKey
import androidx.datastore.preferences.core.stringPreferencesKey
import androidx.datastore.preferences.preferencesDataStore
import com.example.data.repository.SortField
import com.example.data.repository.SortOption
import com.example.data.repository.UserSettings
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.flow.map
import java.io.IOException

private val Context.dataStore: DataStore<Preferences> by preferencesDataStore(name = "cinevault_settings")

class PreferencesRepository(private val context: Context) {

    private object Keys {
        val DARK_THEME = booleanPreferencesKey("dark_theme")
        val DEFAULT_SPEED = floatPreferencesKey("default_speed")
        val AUTO_PLAY_NEXT = booleanPreferencesKey("auto_play_next")
        val RESUME_ENABLED = booleanPreferencesKey("resume_enabled")
        val HIDE_HIDDEN = booleanPreferencesKey("hide_hidden_folders")
        val SKIP_SHORT = booleanPreferencesKey("skip_short_videos")
        val SKIP_PENDING = booleanPreferencesKey("skip_pending_items")
        val PERMISSION_REQUESTED = booleanPreferencesKey("permission_requested_before")
        val LINKED_FOLDERS = stringPreferencesKey("linked_folder_uris")
        val SORT_FIELD = stringPreferencesKey("sort_field")
        val SORT_ASC = booleanPreferencesKey("sort_ascending")
        val RECENT_SEARCHES = stringPreferencesKey("recent_searches")
        val LAST_PLAYED_VIDEO_ID = longPreferencesKey("last_played_video_id")
        val LAST_PLAYED_POSITION_MS = longPreferencesKey("last_played_position_ms")
    }

    private companion object {
        const val SEARCH_DELIM = "\u001F"
        const val MAX_RECENT_SEARCHES = 10
    }

    val settings: Flow<UserSettings> = context.dataStore.data
        .catch { e ->
            if (e is IOException) {
                emit(emptyPreferences())
            } else {
                throw e
            }
        }
        .map { prefs ->
        val fieldName = prefs[Keys.SORT_FIELD] ?: SortField.NAME.name
        val field = runCatching { SortField.valueOf(fieldName) }.getOrDefault(SortField.NAME)
        val rawSearches = prefs[Keys.RECENT_SEARCHES].orEmpty()
        val searches = if (rawSearches.isBlank()) {
            emptyList()
        } else {
            rawSearches.split(SEARCH_DELIM).filter { it.isNotBlank() }
        }
        val rawFolders = prefs[Keys.LINKED_FOLDERS].orEmpty()
        val linkedFolders = if (rawFolders.isBlank()) {
            emptyList()
        } else {
            rawFolders.split(SEARCH_DELIM).filter { it.isNotBlank() }
        }
        UserSettings(
            darkTheme = prefs[Keys.DARK_THEME] ?: true,
            defaultSpeed = prefs[Keys.DEFAULT_SPEED] ?: 1.0f,
            autoPlayNext = prefs[Keys.AUTO_PLAY_NEXT] ?: true,
            resumeEnabled = prefs[Keys.RESUME_ENABLED] ?: true,
            hideHiddenFolders = prefs[Keys.HIDE_HIDDEN] ?: false,
            skipShortVideos = prefs[Keys.SKIP_SHORT] ?: false,
            skipPendingItems = prefs[Keys.SKIP_PENDING] ?: false,
            permissionRequestedBefore = prefs[Keys.PERMISSION_REQUESTED] ?: false,
            linkedFolderUris = linkedFolders,
            sortOption = SortOption(
                field = field,
                ascending = prefs[Keys.SORT_ASC] ?: true,
            ),
            recentSearches = searches,
        )
    }

    suspend fun setDarkTheme(enabled: Boolean) {
        context.dataStore.edit { it[Keys.DARK_THEME] = enabled }
    }

    suspend fun setDefaultSpeed(speed: Float) {
        context.dataStore.edit { it[Keys.DEFAULT_SPEED] = speed }
    }

    suspend fun setAutoPlayNext(enabled: Boolean) {
        context.dataStore.edit { it[Keys.AUTO_PLAY_NEXT] = enabled }
    }

    suspend fun setResumeEnabled(enabled: Boolean) {
        context.dataStore.edit { it[Keys.RESUME_ENABLED] = enabled }
    }

    suspend fun setHideHiddenFolders(enabled: Boolean) {
        context.dataStore.edit { it[Keys.HIDE_HIDDEN] = enabled }
    }

    suspend fun setSkipShortVideos(enabled: Boolean) {
        context.dataStore.edit { it[Keys.SKIP_SHORT] = enabled }
    }

    suspend fun setSkipPendingItems(enabled: Boolean) {
        context.dataStore.edit { it[Keys.SKIP_PENDING] = enabled }
    }

    suspend fun markPermissionRequested() {
        context.dataStore.edit { it[Keys.PERMISSION_REQUESTED] = true }
    }

    suspend fun addLinkedFolder(uriString: String) {
        val trimmed = uriString.trim()
        if (trimmed.isEmpty()) return
        context.dataStore.edit { prefs ->
            val current = prefs[Keys.LINKED_FOLDERS]
                .orEmpty()
                .split(SEARCH_DELIM)
                .filter { it.isNotBlank() && it != trimmed }
            prefs[Keys.LINKED_FOLDERS] = (current + trimmed).joinToString(SEARCH_DELIM)
        }
    }

    suspend fun removeLinkedFolder(uriString: String) {
        context.dataStore.edit { prefs ->
            val updated = prefs[Keys.LINKED_FOLDERS]
                .orEmpty()
                .split(SEARCH_DELIM)
                .filter { it.isNotBlank() && it != uriString }
            prefs[Keys.LINKED_FOLDERS] = updated.joinToString(SEARCH_DELIM)
        }
    }

    suspend fun setSortOption(option: SortOption) {
        context.dataStore.edit {
            it[Keys.SORT_FIELD] = option.field.name
            it[Keys.SORT_ASC] = option.ascending
        }
    }

    suspend fun addRecentSearch(query: String) {
        val trimmed = query.trim()
        if (trimmed.isEmpty()) return
        context.dataStore.edit { prefs ->
            val current = prefs[Keys.RECENT_SEARCHES]
                .orEmpty()
                .split(SEARCH_DELIM)
                .filter { it.isNotBlank() && !it.equals(trimmed, ignoreCase = true) }
            val updated = (listOf(trimmed) + current).take(MAX_RECENT_SEARCHES)
            prefs[Keys.RECENT_SEARCHES] = updated.joinToString(SEARCH_DELIM)
        }
    }

    suspend fun clearRecentSearches() {
        context.dataStore.edit { it.remove(Keys.RECENT_SEARCHES) }
    }

    suspend fun saveLastPlayed(videoId: Long, positionMs: Long) {
        context.dataStore.edit {
            it[Keys.LAST_PLAYED_VIDEO_ID] = videoId
            it[Keys.LAST_PLAYED_POSITION_MS] = positionMs
        }
    }
}
