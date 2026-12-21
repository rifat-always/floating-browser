package com.example.browser

import android.graphics.Bitmap

enum class OverlayMode {
    NONE,
    FLOATING_WINDOW,
    BUBBLE
}

data class PendingDownload(
    val url: String,
    val fileName: String,
    val mimeType: String?,
    val userAgent: String,
    val contentDisposition: String
)

data class PendingExternalLink(
    val url: String,
    val displayLabel: String
)

data class PendingWebPermission(
    val origin: String,
    val description: String,
    val onGrant: () -> Unit,
    val onDeny: () -> Unit
)

data class BrowserUiState(
    val currentUrl: String = "",
    val pageTitle: String = "New Tab",
    val progress: Int = 0,
    val isLoading: Boolean = false,
    val canGoBack: Boolean = false,
    val canGoForward: Boolean = false,
    val isSecure: Boolean = true,
    val sslErrorMessage: String? = null,
    val desktopModeOverride: Boolean? = null,
    val hasActiveSession: Boolean = false,
    val favicon: Bitmap? = null,
    val blockedTrackerCount: Int = 0,
    val isPinnedGhostMode: Boolean = false,
    val findActiveMatchIndex: Int = 0,
    val findTotalMatches: Int = 0,
    val pendingDownload: PendingDownload? = null,
    val pendingExternalLink: PendingExternalLink? = null,
    val pendingWebPermission: PendingWebPermission? = null
)
