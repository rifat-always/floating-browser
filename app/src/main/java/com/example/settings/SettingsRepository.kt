package com.example.settings

import android.content.Context
import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.booleanPreferencesKey
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.floatPreferencesKey
import androidx.datastore.preferences.core.intPreferencesKey
import androidx.datastore.preferences.core.stringPreferencesKey
import androidx.datastore.preferences.preferencesDataStore
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map

private val Context.settingsDataStore: DataStore<Preferences> by preferencesDataStore(
    name = "minifloat_settings"
)

class SettingsRepository(private val context: Context) {

    private object Keys {
        val THEME_MODE = stringPreferencesKey("theme_mode")
        val SEARCH_ENGINE = stringPreferencesKey("search_engine")
        val WINDOW_SIZE = stringPreferencesKey("window_size")
        val BUBBLE_SIZE = stringPreferencesKey("bubble_size")
        val JAVASCRIPT_ENABLED = booleanPreferencesKey("javascript_enabled")
        val DESKTOP_MODE = booleanPreferencesKey("desktop_mode")
        val SAFE_BROWSING = booleanPreferencesKey("safe_browsing_enabled")
        val DATA_SAVER_NO_IMAGES = booleanPreferencesKey("data_saver_no_images")
        val TRACKER_BLOCKING = booleanPreferencesKey("tracker_blocking_enabled")
        val WINDOW_OPACITY = floatPreferencesKey("window_opacity")
        val TEXT_ZOOM_PERCENT = intPreferencesKey("text_zoom_percent")
        val UNPIN_BADGE_X = intPreferencesKey("unpin_badge_x")
        val UNPIN_BADGE_Y = intPreferencesKey("unpin_badge_y")
    }

    val settingsFlow: Flow<BrowserSettings> = context.settingsDataStore.data.map { prefs ->
        BrowserSettings(
            themeMode = prefs[Keys.THEME_MODE]?.let { name ->
                ThemeMode.entries.find { it.name == name }
            } ?: ThemeMode.SYSTEM,
            searchEngine = prefs[Keys.SEARCH_ENGINE]?.let { name ->
                SearchEngine.entries.find { it.name == name }
            } ?: SearchEngine.GOOGLE,
            windowSizePreset = prefs[Keys.WINDOW_SIZE]?.let { name ->
                WindowSizePreset.entries.find { it.name == name }
            } ?: WindowSizePreset.STANDARD,
            bubbleSizePreset = prefs[Keys.BUBBLE_SIZE]?.let { name ->
                BubbleSizePreset.entries.find { it.name == name }
            } ?: BubbleSizePreset.MEDIUM,
            javaScriptEnabled = prefs[Keys.JAVASCRIPT_ENABLED] ?: true,
            desktopMode = prefs[Keys.DESKTOP_MODE] ?: false,
            safeBrowsingEnabled = prefs[Keys.SAFE_BROWSING] ?: true,
            dataSaverNoImages = prefs[Keys.DATA_SAVER_NO_IMAGES] ?: false,
            trackerBlockingEnabled = prefs[Keys.TRACKER_BLOCKING] ?: true,
            windowOpacity = (prefs[Keys.WINDOW_OPACITY] ?: 1.0f).coerceIn(0.35f, 1.0f),
            textZoomPercent = (prefs[Keys.TEXT_ZOOM_PERCENT] ?: 100).coerceIn(70, 160),
            unpinBadgeX = prefs[Keys.UNPIN_BADGE_X] ?: -1,
            unpinBadgeY = prefs[Keys.UNPIN_BADGE_Y] ?: -1
        )
    }

    suspend fun setThemeMode(mode: ThemeMode) {
        context.settingsDataStore.edit { it[Keys.THEME_MODE] = mode.name }
    }

    suspend fun setSearchEngine(engine: SearchEngine) {
        context.settingsDataStore.edit { it[Keys.SEARCH_ENGINE] = engine.name }
    }

    suspend fun setWindowSizePreset(preset: WindowSizePreset) {
        context.settingsDataStore.edit { it[Keys.WINDOW_SIZE] = preset.name }
    }

    suspend fun setBubbleSizePreset(preset: BubbleSizePreset) {
        context.settingsDataStore.edit { it[Keys.BUBBLE_SIZE] = preset.name }
    }

    suspend fun setJavaScriptEnabled(enabled: Boolean) {
        context.settingsDataStore.edit { it[Keys.JAVASCRIPT_ENABLED] = enabled }
    }

    suspend fun setDesktopMode(enabled: Boolean) {
        context.settingsDataStore.edit { it[Keys.DESKTOP_MODE] = enabled }
    }

    suspend fun setSafeBrowsingEnabled(enabled: Boolean) {
        context.settingsDataStore.edit { it[Keys.SAFE_BROWSING] = enabled }
    }

    suspend fun setDataSaverNoImages(enabled: Boolean) {
        context.settingsDataStore.edit { it[Keys.DATA_SAVER_NO_IMAGES] = enabled }
    }

    suspend fun setTrackerBlockingEnabled(enabled: Boolean) {
        context.settingsDataStore.edit { it[Keys.TRACKER_BLOCKING] = enabled }
    }

    suspend fun setWindowOpacity(opacity: Float) {
        context.settingsDataStore.edit { it[Keys.WINDOW_OPACITY] = opacity.coerceIn(0.35f, 1.0f) }
    }

    suspend fun setTextZoomPercent(percent: Int) {
        context.settingsDataStore.edit { it[Keys.TEXT_ZOOM_PERCENT] = percent.coerceIn(70, 160) }
    }

    suspend fun setUnpinBadgePosition(x: Int, y: Int) {
        context.settingsDataStore.edit {
            it[Keys.UNPIN_BADGE_X] = x
            it[Keys.UNPIN_BADGE_Y] = y
        }
    }
}
