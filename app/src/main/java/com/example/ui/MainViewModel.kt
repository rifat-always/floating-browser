package com.example.ui

import android.app.Application
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import com.example.MiniFloatApplication
import com.example.browser.BrowserUiState
import com.example.browser.OverlayMode
import com.example.database.BookmarkEntity
import com.example.database.HistoryEntity
import com.example.permissions.PermissionHelper
import com.example.service.OverlayBrowserService
import com.example.settings.BrowserSettings
import com.example.settings.BubbleSizePreset
import com.example.settings.SearchEngine
import com.example.settings.ThemeMode
import com.example.settings.WindowSizePreset
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.flatMapLatest
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch

@OptIn(ExperimentalCoroutinesApi::class)
class MainViewModel(application: Application) : AndroidViewModel(application) {

    private val app = application as MiniFloatApplication
    private val browserRepository = app.browserRepository
    private val settingsRepository = app.settingsRepository
    val sessionManager = app.webViewSessionManager

    val settings: StateFlow<BrowserSettings> = settingsRepository.settingsFlow
        .stateIn(
            scope = viewModelScope,
            started = SharingStarted.WhileSubscribed(5000),
            initialValue = BrowserSettings()
        )

    val bookmarks: StateFlow<List<BookmarkEntity>> = browserRepository.bookmarks
        .stateIn(
            scope = viewModelScope,
            started = SharingStarted.WhileSubscribed(5000),
            initialValue = emptyList()
        )

    val recentQuickSites: StateFlow<List<HistoryEntity>> = browserRepository.recentQuickSites
        .stateIn(
            scope = viewModelScope,
            started = SharingStarted.WhileSubscribed(5000),
            initialValue = emptyList()
        )

    private val _historySearchQuery = MutableStateFlow("")
    val historySearchQuery: StateFlow<String> = _historySearchQuery.asStateFlow()

    val filteredHistory: StateFlow<List<HistoryEntity>> = _historySearchQuery
        .flatMapLatest { query -> browserRepository.searchHistory(query) }
        .stateIn(
            scope = viewModelScope,
            started = SharingStarted.WhileSubscribed(5000),
            initialValue = emptyList()
        )

    val browserState: StateFlow<BrowserUiState> = sessionManager.browserState
    val overlayMode: StateFlow<OverlayMode> = sessionManager.overlayMode

    private val _hasOverlayPermission = MutableStateFlow(PermissionHelper.canDrawOverlays(app))
    val hasOverlayPermission: StateFlow<Boolean> = _hasOverlayPermission.asStateFlow()

    fun refreshPermissions() {
        _hasOverlayPermission.value = PermissionHelper.canDrawOverlays(app)
    }

    fun openInAppBrowser(rawInput: String? = null) {
        if (overlayMode.value != OverlayMode.NONE) {
            OverlayBrowserService.startOverlay(app, OverlayBrowserService.ACTION_CLOSE_OVERLAY)
        }
        if (!rawInput.isNullOrBlank()) {
            sessionManager.loadUrlOrSearch(rawInput)
        } else {
            sessionManager.ensureLoadedOrHome()
        }
    }

    fun launchFloatingWindow(rawInput: String? = null) {
        if (!PermissionHelper.canDrawOverlays(app)) return
        OverlayBrowserService.startOverlay(
            context = app,
            action = OverlayBrowserService.ACTION_SHOW_WINDOW,
            url = rawInput?.takeIf { it.isNotBlank() }
        )
    }

    fun launchBubbleMode(rawInput: String? = null) {
        if (!PermissionHelper.canDrawOverlays(app)) return
        OverlayBrowserService.startOverlay(
            context = app,
            action = OverlayBrowserService.ACTION_SHOW_BUBBLE,
            url = rawInput?.takeIf { it.isNotBlank() }
        )
    }

    fun closeOverlay() {
        OverlayBrowserService.startOverlay(app, OverlayBrowserService.ACTION_CLOSE_OVERLAY)
    }

    fun unpinOverlayWindow() {
        OverlayBrowserService.startOverlay(app, OverlayBrowserService.ACTION_UNPIN_WINDOW)
    }

    fun toggleBookmark(title: String, url: String) {
        viewModelScope.launch {
            browserRepository.toggleBookmark(title, url)
        }
    }

    fun addBookmark(title: String, url: String) {
        viewModelScope.launch {
            browserRepository.addBookmark(title, url)
        }
    }

    fun removeBookmark(id: Long) {
        viewModelScope.launch {
            browserRepository.removeBookmark(id)
        }
    }

    fun updateHistorySearch(query: String) {
        _historySearchQuery.value = query
    }

    fun deleteHistoryItem(id: Long) {
        viewModelScope.launch {
            browserRepository.deleteHistoryItem(id)
        }
    }

    fun clearHistory() {
        viewModelScope.launch {
            browserRepository.clearHistory()
        }
    }

    fun clearCache() {
        sessionManager.clearCacheAndCookies()
    }

    fun clearAllBrowsingData() {
        viewModelScope.launch {
            browserRepository.clearHistory()
            sessionManager.clearCacheAndCookies()
        }
    }

    fun setThemeMode(mode: ThemeMode) {
        viewModelScope.launch { settingsRepository.setThemeMode(mode) }
    }

    fun setSearchEngine(engine: SearchEngine) {
        viewModelScope.launch { settingsRepository.setSearchEngine(engine) }
    }

    fun setWindowSizePreset(preset: WindowSizePreset) {
        viewModelScope.launch { settingsRepository.setWindowSizePreset(preset) }
    }

    fun setBubbleSizePreset(preset: BubbleSizePreset) {
        viewModelScope.launch { settingsRepository.setBubbleSizePreset(preset) }
    }

    fun setJavaScriptEnabled(enabled: Boolean) {
        viewModelScope.launch { settingsRepository.setJavaScriptEnabled(enabled) }
    }

    fun setDesktopMode(enabled: Boolean) {
        viewModelScope.launch { settingsRepository.setDesktopMode(enabled) }
    }

    fun setSafeBrowsingEnabled(enabled: Boolean) {
        viewModelScope.launch { settingsRepository.setSafeBrowsingEnabled(enabled) }
    }

    fun setDataSaverNoImages(enabled: Boolean) {
        viewModelScope.launch { settingsRepository.setDataSaverNoImages(enabled) }
    }

    fun setTrackerBlockingEnabled(enabled: Boolean) {
        viewModelScope.launch { settingsRepository.setTrackerBlockingEnabled(enabled) }
    }

    fun setWindowOpacity(opacity: Float) {
        viewModelScope.launch { settingsRepository.setWindowOpacity(opacity) }
    }

    fun setTextZoomPercent(percent: Int) {
        viewModelScope.launch { settingsRepository.setTextZoomPercent(percent) }
    }
}
