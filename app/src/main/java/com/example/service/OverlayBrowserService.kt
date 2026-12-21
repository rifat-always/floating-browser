package com.example.service

import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.app.Service
import android.content.Context
import android.content.Intent
import android.content.pm.ServiceInfo
import android.os.Build
import android.os.IBinder
import androidx.core.app.NotificationCompat
import com.example.MainActivity
import com.example.MiniFloatApplication
import com.example.R
import com.example.browser.OverlayMode
import com.example.bubble.BubbleController
import com.example.overlay.FloatingWindowController
import com.example.permissions.PermissionHelper
import com.example.settings.BrowserSettings
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.flow.collectLatest
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch

class OverlayBrowserService : Service() {

    private val serviceScope = CoroutineScope(SupervisorJob() + Dispatchers.Main.immediate)

    private lateinit var floatingWindowController: FloatingWindowController
    private lateinit var bubbleController: BubbleController
    private var currentSettings = BrowserSettings()
    private var lastPresetApplied = currentSettings.windowSizePreset
    private var lastBubblePresetApplied = currentSettings.bubbleSizePreset
    private var lastOpacityApplied = currentSettings.windowOpacity

    override fun onCreate() {
        super.onCreate()
        val app = application as MiniFloatApplication
        createNotificationChannel()

        floatingWindowController = FloatingWindowController(
            context = this,
            sessionManager = app.webViewSessionManager,
            browserRepository = app.browserRepository,
            settingsRepository = app.settingsRepository,
            onMinimizeToBubble = { switchToBubble() },
            onCloseOverlay = { closeOverlaysAndStop() },
            onPinStateChanged = { pinned ->
                if (floatingWindowController.isShowing) {
                    updateNotification(OverlayMode.FLOATING_WINDOW, pinned)
                }
            }
        )

        bubbleController = BubbleController(
            context = this,
            sessionManager = app.webViewSessionManager,
            settingsRepository = app.settingsRepository,
            onExpandToWindow = { switchToWindow() },
            onCloseBubble = { closeOverlaysAndStop() }
        )

        serviceScope.launch {
            app.settingsRepository.settingsFlow.collectLatest { settings ->
                currentSettings = settings
                if (settings.windowSizePreset != lastPresetApplied) {
                    lastPresetApplied = settings.windowSizePreset
                    floatingWindowController.applyPresetSize(settings.windowSizePreset)
                }
                if (settings.bubbleSizePreset != lastBubblePresetApplied) {
                    lastBubblePresetApplied = settings.bubbleSizePreset
                    bubbleController.updateBubblePreset(settings.bubbleSizePreset)
                }
                if (settings.windowOpacity != lastOpacityApplied) {
                    lastOpacityApplied = settings.windowOpacity
                    floatingWindowController.applyOpacity(settings.windowOpacity)
                }
            }
        }
    }

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        val action = intent?.action ?: ACTION_SHOW_WINDOW
        val urlToLoad = intent?.getStringExtra(EXTRA_URL)

        if (action == ACTION_CLOSE_OVERLAY) {
            closeOverlaysAndStop()
            return START_NOT_STICKY
        }

        if (action == ACTION_UNPIN_WINDOW) {
            floatingWindowController.setPinnedGhostMode(false)
            return START_STICKY
        }

        if (!PermissionHelper.canDrawOverlays(this)) {
            stopSelf()
            return START_NOT_STICKY
        }

        val initialMode = if (action == ACTION_SHOW_BUBBLE || action == ACTION_MINIMIZE_TO_BUBBLE) {
            OverlayMode.BUBBLE
        } else {
            OverlayMode.FLOATING_WINDOW
        }
        startAsForeground(mode = initialMode, isPinned = floatingWindowController.isPinned)

        val app = application as MiniFloatApplication
        if (!urlToLoad.isNullOrBlank()) {
            app.webViewSessionManager.loadUrlOrSearch(urlToLoad)
        }

        serviceScope.launch {
            currentSettings = app.settingsRepository.settingsFlow.first()
            lastPresetApplied = currentSettings.windowSizePreset
            lastBubblePresetApplied = currentSettings.bubbleSizePreset
            lastOpacityApplied = currentSettings.windowOpacity

            when (action) {
                ACTION_SHOW_WINDOW, ACTION_EXPAND_TO_WINDOW -> switchToWindow()
                ACTION_SHOW_BUBBLE, ACTION_MINIMIZE_TO_BUBBLE -> switchToBubble()
            }
        }

        return START_STICKY
    }

    private fun switchToWindow() {
        if (!PermissionHelper.canDrawOverlays(this)) {
            closeOverlaysAndStop()
            return
        }
        val app = application as MiniFloatApplication
        bubbleController.hide()
        app.webViewSessionManager.onExpandedFromBubble()
        floatingWindowController.show(
            preset = currentSettings.windowSizePreset,
            initialOpacity = currentSettings.windowOpacity,
            initialUnpinX = currentSettings.unpinBadgeX,
            initialUnpinY = currentSettings.unpinBadgeY
        )
        app.webViewSessionManager.setOverlayMode(OverlayMode.FLOATING_WINDOW)
        updateNotification(OverlayMode.FLOATING_WINDOW, floatingWindowController.isPinned)
    }

    private fun switchToBubble() {
        if (!PermissionHelper.canDrawOverlays(this)) {
            closeOverlaysAndStop()
            return
        }
        val app = application as MiniFloatApplication
        floatingWindowController.hide()
        app.webViewSessionManager.onMinimizedToBubble()
        bubbleController.show(currentSettings.bubbleSizePreset)
        app.webViewSessionManager.setOverlayMode(OverlayMode.BUBBLE)
        updateNotification(OverlayMode.BUBBLE, isPinned = false)
    }

    private fun closeOverlaysAndStop() {
        val app = application as MiniFloatApplication
        floatingWindowController.hide()
        bubbleController.hide()
        app.webViewSessionManager.releaseOverlayResources()
        app.webViewSessionManager.setOverlayMode(OverlayMode.NONE)
        stopForeground(STOP_FOREGROUND_REMOVE)
        stopSelf()
    }

    private fun startAsForeground(mode: OverlayMode, isPinned: Boolean) {
        val notification = buildNotification(mode, isPinned)
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.UPSIDE_DOWN_CAKE) {
            startForeground(
                NOTIFICATION_ID,
                notification,
                ServiceInfo.FOREGROUND_SERVICE_TYPE_SPECIAL_USE
            )
        } else {
            startForeground(NOTIFICATION_ID, notification)
        }
    }

    private fun updateNotification(mode: OverlayMode, isPinned: Boolean) {
        val nm = getSystemService(Context.NOTIFICATION_SERVICE) as NotificationManager
        nm.notify(NOTIFICATION_ID, buildNotification(mode, isPinned))
    }

    private fun buildNotification(mode: OverlayMode, isPinned: Boolean): Notification {
        val openAppIntent = PendingIntent.getActivity(
            this,
            0,
            Intent(this, MainActivity::class.java).apply {
                flags = Intent.FLAG_ACTIVITY_SINGLE_TOP or Intent.FLAG_ACTIVITY_CLEAR_TOP
            },
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )

        val toggleIntent = PendingIntent.getService(
            this,
            1,
            Intent(this, OverlayBrowserService::class.java).apply {
                action = if (mode == OverlayMode.FLOATING_WINDOW) {
                    ACTION_MINIMIZE_TO_BUBBLE
                } else {
                    ACTION_EXPAND_TO_WINDOW
                }
            },
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )

        val closeIntent = PendingIntent.getService(
            this,
            2,
            Intent(this, OverlayBrowserService::class.java).apply {
                action = ACTION_CLOSE_OVERLAY
            },
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )

        val contentText = when {
            isPinned -> getString(R.string.service_notif_text_pinned)
            mode == OverlayMode.FLOATING_WINDOW -> getString(R.string.service_notif_text_window)
            else -> getString(R.string.service_notif_text_bubble)
        }
        val toggleLabel = if (mode == OverlayMode.FLOATING_WINDOW) {
            getString(R.string.service_action_bubble)
        } else {
            getString(R.string.service_action_expand)
        }

        val builder = NotificationCompat.Builder(this, CHANNEL_ID)
            .setSmallIcon(R.mipmap.ic_launcher_round)
            .setContentTitle(getString(R.string.service_notif_title))
            .setContentText(contentText)
            .setContentIntent(openAppIntent)
            .setOngoing(true)
            .setSilent(true)
            .setPriority(NotificationCompat.PRIORITY_LOW)
            .addAction(0, toggleLabel, toggleIntent)

        if (isPinned) {
            val unpinIntent = PendingIntent.getService(
                this,
                3,
                Intent(this, OverlayBrowserService::class.java).apply {
                    action = ACTION_UNPIN_WINDOW
                },
                PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
            )
            builder.addAction(0, getString(R.string.service_action_unpin), unpinIntent)
        }

        return builder
            .addAction(0, getString(R.string.service_action_close), closeIntent)
            .build()
    }

    private fun createNotificationChannel() {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            val channel = NotificationChannel(
                CHANNEL_ID,
                getString(R.string.service_channel_name),
                NotificationManager.IMPORTANCE_LOW
            ).apply {
                description = getString(R.string.service_channel_desc)
                setShowBadge(false)
            }
            val nm = getSystemService(Context.NOTIFICATION_SERVICE) as NotificationManager
            nm.createNotificationChannel(channel)
        }
    }

    override fun onDestroy() {
        floatingWindowController.hide()
        bubbleController.hide()
        (application as? MiniFloatApplication)?.webViewSessionManager?.setOverlayMode(OverlayMode.NONE)
        serviceScope.cancel()
        super.onDestroy()
    }

    override fun onBind(intent: Intent?): IBinder? = null

    companion object {
        private const val CHANNEL_ID = "minifloat_overlay_channel"
        private const val NOTIFICATION_ID = 4091

        const val ACTION_SHOW_WINDOW = "com.example.action.SHOW_WINDOW"
        const val ACTION_SHOW_BUBBLE = "com.example.action.SHOW_BUBBLE"
        const val ACTION_MINIMIZE_TO_BUBBLE = "com.example.action.MINIMIZE_TO_BUBBLE"
        const val ACTION_EXPAND_TO_WINDOW = "com.example.action.EXPAND_TO_WINDOW"
        const val ACTION_UNPIN_WINDOW = "com.example.action.UNPIN_WINDOW"
        const val ACTION_CLOSE_OVERLAY = "com.example.action.CLOSE_OVERLAY"
        const val EXTRA_URL = "extra_url"

        fun startOverlay(context: Context, action: String, url: String? = null) {
            val intent = Intent(context, OverlayBrowserService::class.java).apply {
                this.action = action
                if (!url.isNullOrBlank()) {
                    putExtra(EXTRA_URL, url)
                }
            }
            if (action == ACTION_CLOSE_OVERLAY || action == ACTION_UNPIN_WINDOW) {
                context.startService(intent)
            } else if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
                context.startForegroundService(intent)
            } else {
                context.startService(intent)
            }
        }
    }
}
