package com.example.browser

import android.annotation.SuppressLint
import android.app.DownloadManager
import android.content.Context
import android.content.Intent
import android.content.MutableContextWrapper
import android.graphics.Bitmap
import android.net.Uri
import android.net.http.SslError
import android.os.Build
import android.os.Environment
import android.view.View
import android.view.ViewGroup
import android.webkit.CookieManager
import android.webkit.GeolocationPermissions
import android.webkit.PermissionRequest
import android.webkit.SslErrorHandler
import android.webkit.URLUtil
import android.webkit.WebChromeClient
import android.webkit.WebResourceRequest
import android.webkit.WebResourceResponse
import android.webkit.WebSettings
import android.webkit.WebView
import android.webkit.WebViewClient
import com.example.database.BrowserRepository
import com.example.settings.BrowserSettings
import com.example.settings.SettingsRepository
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.collectLatest
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import java.io.ByteArrayInputStream

class WebViewSessionManager(
    private val appContext: Context,
    private val browserRepository: BrowserRepository,
    private val settingsRepository: SettingsRepository
) {
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Main.immediate)

    private val _browserState = MutableStateFlow(BrowserUiState())
    val browserState: StateFlow<BrowserUiState> = _browserState.asStateFlow()

    private val _overlayMode = MutableStateFlow(OverlayMode.NONE)
    val overlayMode: StateFlow<OverlayMode> = _overlayMode.asStateFlow()

    private var currentSettings: BrowserSettings = BrowserSettings()
    private var webViewInstance: WebView? = null
    private var defaultUserAgent: String = ""
    private var lastRecordedHistoryUrl: String = ""
    private var lastAppliedDesktopMode: Boolean? = null
    private var safeBrowsingInitialized = false

    init {
        scope.launch {
            settingsRepository.settingsFlow.collectLatest { settings ->
                val prevDesktop = currentSettings.desktopMode
                val prevJs = currentSettings.javaScriptEnabled
                val prevSafe = currentSettings.safeBrowsingEnabled
                val prevNoImages = currentSettings.dataSaverNoImages
                currentSettings = settings
                webViewInstance?.let { wv ->
                    applySettingsToWebView(wv, settings)
                    val effectiveDesktop = _browserState.value.desktopModeOverride ?: settings.desktopMode
                    if (prevDesktop != settings.desktopMode && _browserState.value.desktopModeOverride == null) {
                        applyDesktopUserAgent(wv, effectiveDesktop, reload = wv.url != null)
                    } else if ((prevJs != settings.javaScriptEnabled || prevNoImages != settings.dataSaverNoImages) && wv.url != null) {
                        wv.reload()
                    } else if (prevSafe != settings.safeBrowsingEnabled && Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
                        wv.settings.safeBrowsingEnabled = settings.safeBrowsingEnabled
                    }
                }
            }
        }
    }

    fun setOverlayMode(mode: OverlayMode) {
        _overlayMode.value = mode
    }

    fun setPinnedGhostMode(pinned: Boolean) {
        _browserState.update { it.copy(isPinnedGhostMode = pinned) }
    }

    fun getOrCreateWebView(): WebView {
        webViewInstance?.let { return it }

        if (!safeBrowsingInitialized && Build.VERSION.SDK_INT >= Build.VERSION_CODES.O_MR1) {
            safeBrowsingInitialized = true
            runCatching {
                WebView.startSafeBrowsing(appContext) { /* Safe Browsing initialized lazily */ }
            }
        }

        val contextWrapper = MutableContextWrapper(appContext)
        val webView = WebView(contextWrapper).apply {
            layoutParams = ViewGroup.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT,
                ViewGroup.LayoutParams.MATCH_PARENT
            )
            isFocusable = true
            isFocusableInTouchMode = true
            isVerticalScrollBarEnabled = true
            isHorizontalScrollBarEnabled = true
            isNestedScrollingEnabled = true
            overScrollMode = View.OVER_SCROLL_ALWAYS
            defaultUserAgent = settings.userAgentString
            configureWebView(this)
        }
        webViewInstance = webView
        return webView
    }

    @SuppressLint("SetJavaScriptEnabled")
    private fun configureWebView(webView: WebView) {
        applySettingsToWebView(webView, currentSettings)
        val effectiveDesktop = _browserState.value.desktopModeOverride ?: currentSettings.desktopMode
        applyDesktopUserAgent(webView, effectiveDesktop, reload = false)

        webView.setFindListener { activeMatchOrdinal, numberOfMatches, _ ->
            _browserState.update {
                it.copy(
                    findActiveMatchIndex = if (numberOfMatches > 0) activeMatchOrdinal + 1 else 0,
                    findTotalMatches = numberOfMatches
                )
            }
        }

        webView.webViewClient = object : WebViewClient() {
            override fun shouldInterceptRequest(
                view: WebView?,
                request: WebResourceRequest?
            ): WebResourceResponse? {
                if (currentSettings.trackerBlockingEnabled && request != null && !request.isForMainFrame) {
                    val host = request.url?.host
                    if (TrackerBlocker.isBlockedHost(host)) {
                        _browserState.update { it.copy(blockedTrackerCount = it.blockedTrackerCount + 1) }
                        return WebResourceResponse("text/plain", "utf-8", ByteArrayInputStream(ByteArray(0)))
                    }
                }
                return super.shouldInterceptRequest(view, request)
            }

            override fun shouldOverrideUrlLoading(
                view: WebView?,
                request: WebResourceRequest?
            ): Boolean {
                val uri = request?.url ?: return false
                val url = uri.toString()
                val scheme = uri.scheme?.lowercase().orEmpty()

                if (scheme == "http" || scheme == "https") {
                    return false
                }
                if (scheme == "javascript" || scheme == "file" || scheme == "data" || scheme == "content") {
                    return true
                }

                _browserState.update {
                    it.copy(
                        pendingExternalLink = PendingExternalLink(
                            url = url,
                            displayLabel = url.take(80)
                        )
                    )
                }
                return true
            }

            override fun onPageStarted(view: WebView?, url: String?, favicon: Bitmap?) {
                super.onPageStarted(view, url, favicon)
                val safeUrl = url.orEmpty()
                _browserState.update {
                    it.copy(
                        currentUrl = safeUrl,
                        isLoading = true,
                        progress = 10,
                        isSecure = UrlUtils.isHttpsUrl(safeUrl),
                        sslErrorMessage = null,
                        hasActiveSession = true,
                        blockedTrackerCount = 0,
                        canGoBack = view?.canGoBack() ?: false,
                        canGoForward = view?.canGoForward() ?: false
                    )
                }
            }

            override fun onPageFinished(view: WebView?, url: String?) {
                super.onPageFinished(view, url)
                val finalUrl = url ?: view?.url.orEmpty()
                val title = view?.title?.takeIf { it.isNotBlank() }
                    ?: UrlUtils.extractHost(finalUrl).ifBlank { finalUrl }
                _browserState.update {
                    it.copy(
                        currentUrl = finalUrl,
                        pageTitle = title,
                        isLoading = false,
                        progress = 100,
                        isSecure = UrlUtils.isHttpsUrl(finalUrl),
                        hasActiveSession = finalUrl.isNotBlank(),
                        canGoBack = view?.canGoBack() ?: false,
                        canGoForward = view?.canGoForward() ?: false
                    )
                }
                if (UrlUtils.isSafeWebUrl(finalUrl) && finalUrl != lastRecordedHistoryUrl) {
                    lastRecordedHistoryUrl = finalUrl
                    scope.launch(Dispatchers.IO) {
                        browserRepository.recordVisit(title, finalUrl)
                    }
                }
            }

            override fun onReceivedSslError(
                view: WebView?,
                handler: SslErrorHandler?,
                error: SslError?
            ) {
                handler?.cancel()
                _browserState.update {
                    it.copy(
                        isLoading = false,
                        isSecure = false,
                        sslErrorMessage = "Blocked untrusted SSL certificate (${error?.url ?: "site"})."
                    )
                }
            }
        }

        webView.webChromeClient = object : WebChromeClient() {
            override fun onProgressChanged(view: WebView?, newProgress: Int) {
                _browserState.update {
                    it.copy(
                        progress = newProgress,
                        isLoading = newProgress in 1..99,
                        canGoBack = view?.canGoBack() ?: it.canGoBack,
                        canGoForward = view?.canGoForward() ?: it.canGoForward
                    )
                }
            }

            override fun onReceivedTitle(view: WebView?, title: String?) {
                if (!title.isNullOrBlank()) {
                    _browserState.update { it.copy(pageTitle = title) }
                }
            }

            override fun onReceivedIcon(view: WebView?, icon: Bitmap?) {
                if (icon != null) {
                    val lightweightIcon = if (icon.width > 48 || icon.height > 48) {
                        Bitmap.createScaledBitmap(icon, 48, 48, true)
                    } else {
                        icon
                    }
                    _browserState.update { it.copy(favicon = lightweightIcon) }
                }
            }

            override fun onPermissionRequest(request: PermissionRequest?) {
                if (request == null) return
                val resourcesList = request.resources?.joinToString(", ") { res ->
                    when (res) {
                        PermissionRequest.RESOURCE_VIDEO_CAPTURE -> "Camera"
                        PermissionRequest.RESOURCE_AUDIO_CAPTURE -> "Microphone"
                        else -> "Site Capability"
                    }
                } ?: "Site Capability"
                _browserState.update {
                    it.copy(
                        pendingWebPermission = PendingWebPermission(
                            origin = request.origin?.host ?: "Website",
                            description = "This site is requesting access to: $resourcesList",
                            onGrant = { request.grant(request.resources) },
                            onDeny = { request.deny() }
                        )
                    )
                }
            }

            override fun onGeolocationPermissionsShowPrompt(
                origin: String?,
                callback: GeolocationPermissions.Callback?
            ) {
                if (callback == null) return
                _browserState.update {
                    it.copy(
                        pendingWebPermission = PendingWebPermission(
                            origin = origin ?: "Website",
                            description = "This site is requesting access to your location.",
                            onGrant = { callback.invoke(origin, true, false) },
                            onDeny = { callback.invoke(origin, false, false) }
                        )
                    )
                }
            }
        }

        webView.setDownloadListener { url, userAgent, contentDisposition, mimeType, _ ->
            if (!UrlUtils.isSafeWebUrl(url)) return@setDownloadListener
            val fileName = URLUtil.guessFileName(url, contentDisposition, mimeType)
            _browserState.update {
                it.copy(
                    pendingDownload = PendingDownload(
                        url = url,
                        fileName = fileName,
                        mimeType = mimeType,
                        userAgent = userAgent,
                        contentDisposition = contentDisposition
                    )
                )
            }
        }
    }

    @SuppressLint("SetJavaScriptEnabled")
    private fun applySettingsToWebView(webView: WebView, settings: BrowserSettings) {
        webView.settings.apply {
            javaScriptEnabled = settings.javaScriptEnabled
            loadsImagesAutomatically = !settings.dataSaverNoImages
            blockNetworkImage = settings.dataSaverNoImages
            textZoom = settings.textZoomPercent
            domStorageEnabled = true
            databaseEnabled = false
            allowFileAccess = false
            allowContentAccess = false
            @Suppress("DEPRECATION")
            allowFileAccessFromFileURLs = false
            @Suppress("DEPRECATION")
            allowUniversalAccessFromFileURLs = false
            setSupportMultipleWindows(false)
            mixedContentMode = WebSettings.MIXED_CONTENT_NEVER_ALLOW
            mediaPlaybackRequiresUserGesture = true
            setNeedInitialFocus(false)
            useWideViewPort = true
            loadWithOverviewMode = true
            builtInZoomControls = true
            displayZoomControls = false
            cacheMode = WebSettings.LOAD_DEFAULT
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
                safeBrowsingEnabled = settings.safeBrowsingEnabled
            }
        }
    }

    private fun applyDesktopUserAgent(webView: WebView, desktop: Boolean, reload: Boolean) {
        if (lastAppliedDesktopMode == desktop && !reload) return
        lastAppliedDesktopMode = desktop
        webView.settings.userAgentString = if (desktop) {
            "Mozilla/5.0 (X11; Linux x86_64) AppleWebKit/537.36 (KHTML, like Gecko) Chrome/126.0.0.0 Safari/537.36"
        } else {
            defaultUserAgent
        }
        if (reload && webView.url != null) {
            webView.reload()
        }
    }

    fun loadUrlOrSearch(rawInput: String) {
        val targetUrl = UrlUtils.resolveInputToUrl(rawInput, currentSettings.searchEngine)
        val wv = getOrCreateWebView()
        wv.onResume()
        _browserState.update {
            it.copy(
                currentUrl = targetUrl,
                isLoading = true,
                progress = 5,
                sslErrorMessage = null,
                hasActiveSession = true
            )
        }
        wv.loadUrl(targetUrl)
    }

    fun ensureLoadedOrHome() {
        val wv = getOrCreateWebView()
        wv.onResume()
        if (wv.url.isNullOrBlank()) {
            loadUrlOrSearch(currentSettings.searchEngine.homeUrl)
        }
    }

    fun goBack() {
        webViewInstance?.let { wv ->
            if (wv.canGoBack()) wv.goBack()
        }
    }

    fun goForward() {
        webViewInstance?.let { wv ->
            if (wv.canGoForward()) wv.goForward()
        }
    }

    fun reloadOrStop() {
        webViewInstance?.let { wv ->
            if (_browserState.value.isLoading) {
                wv.stopLoading()
                _browserState.update { it.copy(isLoading = false, progress = 0) }
            } else {
                wv.reload()
            }
        }
    }

    fun toggleDesktopModeForSession() {
        val currentEffective = _browserState.value.desktopModeOverride ?: currentSettings.desktopMode
        val next = !currentEffective
        _browserState.update { it.copy(desktopModeOverride = next) }
        webViewInstance?.let { applyDesktopUserAgent(it, next, reload = true) }
    }

    fun findInPage(query: String) {
        val wv = webViewInstance ?: return
        if (query.isBlank()) {
            clearFindInPage()
        } else {
            wv.findAllAsync(query)
        }
    }

    fun findNext(forward: Boolean) {
        webViewInstance?.findNext(forward)
    }

    fun clearFindInPage() {
        webViewInstance?.clearMatches()
        _browserState.update { it.copy(findActiveMatchIndex = 0, findTotalMatches = 0) }
    }

    fun dismissSslBanner() {
        _browserState.update { it.copy(sslErrorMessage = null) }
    }

    fun confirmDownload(download: PendingDownload) {
        _browserState.update { it.copy(pendingDownload = null) }
        runCatching {
            val request = DownloadManager.Request(Uri.parse(download.url)).apply {
                setMimeType(download.mimeType)
                addRequestHeader("User-Agent", download.userAgent)
                setTitle(download.fileName)
                setDescription("Downloading via MiniFloat Browser")
                setNotificationVisibility(DownloadManager.Request.VISIBILITY_VISIBLE_NOTIFY_COMPLETED)
                setDestinationInExternalPublicDir(Environment.DIRECTORY_DOWNLOADS, download.fileName)
            }
            val dm = appContext.getSystemService(Context.DOWNLOAD_SERVICE) as DownloadManager
            dm.enqueue(request)
        }
    }

    fun dismissDownload() {
        _browserState.update { it.copy(pendingDownload = null) }
    }

    fun confirmExternalLink(link: PendingExternalLink) {
        _browserState.update { it.copy(pendingExternalLink = null) }
        runCatching {
            val intent = Intent(Intent.ACTION_VIEW, Uri.parse(link.url)).apply {
                addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            }
            appContext.startActivity(intent)
        }
    }

    fun dismissExternalLink() {
        _browserState.update { it.copy(pendingExternalLink = null) }
    }

    fun resolveWebPermission(grant: Boolean) {
        val pending = _browserState.value.pendingWebPermission ?: return
        _browserState.update { it.copy(pendingWebPermission = null) }
        if (grant) pending.onGrant() else pending.onDeny()
    }

    fun detachWebViewFromParent() {
        webViewInstance?.let { wv ->
            wv.setOnTouchListener(null)
            (wv.parent as? ViewGroup)?.removeView(wv)
        }
    }

    fun onMinimizedToBubble() {
        webViewInstance?.onPause()
    }

    fun onExpandedFromBubble() {
        webViewInstance?.onResume()
    }

    fun resumeSession() {
        webViewInstance?.onResume()
    }

    fun releaseOverlayResources() {
        webViewInstance?.let { wv ->
            wv.onPause()
            @Suppress("DEPRECATION")
            wv.freeMemory()
        }
    }

    fun clearCacheAndCookies() {
        webViewInstance?.apply {
            clearCache(true)
            clearFormData()
        }
        CookieManager.getInstance().removeAllCookies(null)
        CookieManager.getInstance().flush()
    }

    fun destroySession() {
        webViewInstance?.let { wv ->
            wv.stopLoading()
            wv.setOnTouchListener(null)
            (wv.parent as? ViewGroup)?.removeView(wv)
            wv.removeAllViews()
            wv.destroy()
        }
        webViewInstance = null
        lastRecordedHistoryUrl = ""
        _browserState.value = BrowserUiState()
    }
}
