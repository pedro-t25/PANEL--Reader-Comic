package com.example.data.local

import android.app.UiModeManager
import android.content.Context
import android.os.Build
import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.booleanPreferencesKey
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.stringPreferencesKey
import androidx.datastore.preferences.preferencesDataStore
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.withContext

private val Context.dataStore: DataStore<Preferences> by preferencesDataStore(name = "vineta_prefs")
private const val THEME_PREFS_NAME = "vineta_theme_prefs"
private const val KEY_LIGHT_THEME = "is_light_theme"
private const val KEY_VIEW_MODE = "library_view_mode"
private const val KEY_NIGHT_LIGHT_PERCENT = "reader_night_light_percent"
private const val KEY_NIGHT_LIGHT_LAST_USED = "reader_night_light_last_used"
private const val KEY_OS_NIGHT_SYNCED_LIGHT = "os_night_synced_light"
private const val KEY_FIRST_FOLDER_HINT_SHOWN = "first_folder_hint_shown"
private const val DEFAULT_NIGHT_LIGHT_LAST_USED = 50

enum class LibraryViewMode {
    STACKED,
    CAROUSEL,
    GRID
}

class PreferencesRepository(private val context: Context) {

    private val syncPrefs = context.getSharedPreferences(THEME_PREFS_NAME, Context.MODE_PRIVATE)
    private val _isLightTheme = MutableStateFlow(syncPrefs.getBoolean(KEY_LIGHT_THEME, false))
    val isLightTheme: StateFlow<Boolean> = _isLightTheme.asStateFlow()

    private val _viewMode = MutableStateFlow(readInitialViewMode())
    val viewMode: StateFlow<LibraryViewMode> = _viewMode.asStateFlow()

    private val _nightLightPercent = MutableStateFlow(
        syncPrefs.getInt(KEY_NIGHT_LIGHT_PERCENT, 0).coerceIn(0, 100)
    )
    val nightLightPercent: StateFlow<Int> = _nightLightPercent.asStateFlow()

    private val _lastUsedNightLightPercent = MutableStateFlow(
        syncPrefs.getInt(KEY_NIGHT_LIGHT_LAST_USED, DEFAULT_NIGHT_LIGHT_LAST_USED).coerceIn(1, 100)
    )
    val lastUsedNightLightPercent: StateFlow<Int> = _lastUsedNightLightPercent.asStateFlow()

    private val _firstFolderHintShown = MutableStateFlow(
        syncPrefs.getBoolean(KEY_FIRST_FOLDER_HINT_SHOWN, false)
    )
    val firstFolderHintShown: StateFlow<Boolean> = _firstFolderHintShown.asStateFlow()

    private object Keys {
        val FOLDER_URI = stringPreferencesKey("selected_folder_uri")
        val VIEW_MODE = stringPreferencesKey("library_view_mode")
        val MANGA_MODE = booleanPreferencesKey("reader_manga_mode")
    }

    val selectedFolderUri: Flow<String?> = context.dataStore.data.map { prefs ->
        prefs[Keys.FOLDER_URI]
    }

    val legacyDataStoreViewMode: Flow<LibraryViewMode?> = context.dataStore.data.map { prefs ->
        when (prefs[Keys.VIEW_MODE]) {
            LibraryViewMode.STACKED.name -> LibraryViewMode.STACKED
            LibraryViewMode.CAROUSEL.name -> LibraryViewMode.CAROUSEL
            LibraryViewMode.GRID.name -> LibraryViewMode.GRID
            else -> null
        }
    }

    val mangaMode: Flow<Boolean> = context.dataStore.data.map { prefs ->
        prefs[Keys.MANGA_MODE] ?: false
    }

    private fun readInitialViewMode(): LibraryViewMode {
        return when (syncPrefs.getString(KEY_VIEW_MODE, LibraryViewMode.STACKED.name)) {
            LibraryViewMode.CAROUSEL.name -> LibraryViewMode.CAROUSEL
            LibraryViewMode.GRID.name -> LibraryViewMode.GRID
            else -> LibraryViewMode.STACKED
        }
    }

    fun hasSavedViewModeInSyncPrefs(): Boolean = syncPrefs.contains(KEY_VIEW_MODE)

    fun setLightTheme(enabled: Boolean) {
        syncPrefs.edit().putBoolean(KEY_LIGHT_THEME, enabled).apply()
        _isLightTheme.value = enabled
        syncApplicationNightModeIfNeeded(enabled)
    }

    suspend fun warmUpFromStorage() = withContext(Dispatchers.IO) {
        if (!hasSavedViewModeInSyncPrefs()) {
            val legacyMode = legacyDataStoreViewMode.first()
            if (legacyMode != null) {
                setViewMode(legacyMode)
            }
        }
        // Warm up DataStore into memory off the main thread
        selectedFolderUri.first()
        syncApplicationNightModeIfNeeded(_isLightTheme.value)
    }

    private fun syncApplicationNightModeIfNeeded(isLight: Boolean) {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
            val alreadySynced = syncPrefs.contains(KEY_OS_NIGHT_SYNCED_LIGHT) &&
                syncPrefs.getBoolean(KEY_OS_NIGHT_SYNCED_LIGHT, false) == isLight
            if (!alreadySynced) {
                runCatching {
                    val uiModeManager = context.getSystemService(UiModeManager::class.java)
                    uiModeManager?.setApplicationNightMode(
                        if (isLight) UiModeManager.MODE_NIGHT_NO else UiModeManager.MODE_NIGHT_YES
                    )
                    syncPrefs.edit().putBoolean(KEY_OS_NIGHT_SYNCED_LIGHT, isLight).apply()
                }
            }
        }
    }

    fun setNightLightPercent(percent: Int, rememberAsLastUsed: Boolean = false) {
        val clamped = percent.coerceIn(0, 100)
        val editor = syncPrefs.edit().putInt(KEY_NIGHT_LIGHT_PERCENT, clamped)
        if (rememberAsLastUsed && clamped > 0) {
            editor.putInt(KEY_NIGHT_LIGHT_LAST_USED, clamped)
            _lastUsedNightLightPercent.value = clamped
        }
        editor.apply()
        _nightLightPercent.value = clamped
    }

    fun toggleNightLight(): Int {
        val current = _nightLightPercent.value
        val next = if (current > 0) 0 else _lastUsedNightLightPercent.value.coerceIn(1, 100)
        syncPrefs.edit().putInt(KEY_NIGHT_LIGHT_PERCENT, next).apply()
        _nightLightPercent.value = next
        return next
    }

    fun markFirstFolderHintShown() {
        if (!_firstFolderHintShown.value) {
            syncPrefs.edit().putBoolean(KEY_FIRST_FOLDER_HINT_SHOWN, true).apply()
            _firstFolderHintShown.value = true
        }
    }

    suspend fun setSelectedFolderUri(uriString: String?) {
        context.dataStore.edit { prefs ->
            if (uriString == null) {
                prefs.remove(Keys.FOLDER_URI)
            } else {
                prefs[Keys.FOLDER_URI] = uriString
            }
        }
    }

    suspend fun setViewMode(mode: LibraryViewMode) {
        syncPrefs.edit().putString(KEY_VIEW_MODE, mode.name).apply()
        _viewMode.value = mode
        context.dataStore.edit { prefs ->
            prefs[Keys.VIEW_MODE] = mode.name
        }
    }

    suspend fun setMangaMode(enabled: Boolean) {
        context.dataStore.edit { prefs ->
            prefs[Keys.MANGA_MODE] = enabled
        }
    }
}
