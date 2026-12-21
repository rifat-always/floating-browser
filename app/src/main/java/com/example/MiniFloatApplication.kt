package com.example

import android.app.Application
import android.content.ComponentCallbacks2
import com.example.browser.OverlayMode
import com.example.browser.WebViewSessionManager
import com.example.database.BrowserRepository
import com.example.database.MiniFloatDatabase
import com.example.settings.SettingsRepository

class MiniFloatApplication : Application() {

    lateinit var database: MiniFloatDatabase
        private set

    lateinit var browserRepository: BrowserRepository
        private set

    lateinit var settingsRepository: SettingsRepository
        private set

    lateinit var webViewSessionManager: WebViewSessionManager
        private set

    override fun onCreate() {
        super.onCreate()
        database = MiniFloatDatabase.getInstance(this)
        browserRepository = BrowserRepository(
            bookmarkDao = database.bookmarkDao(),
            historyDao = database.historyDao()
        )
        settingsRepository = SettingsRepository(this)
        webViewSessionManager = WebViewSessionManager(
            appContext = applicationContext,
            browserRepository = browserRepository,
            settingsRepository = settingsRepository
        )
    }

    override fun onTrimMemory(level: Int) {
        super.onTrimMemory(level)
        if (level >= ComponentCallbacks2.TRIM_MEMORY_RUNNING_LOW &&
            webViewSessionManager.overlayMode.value != OverlayMode.FLOATING_WINDOW
        ) {
            webViewSessionManager.releaseOverlayResources()
        }
    }
}
