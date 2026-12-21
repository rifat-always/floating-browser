package com.example.overlay

import android.annotation.SuppressLint
import android.content.Context
import android.graphics.Color
import android.graphics.PixelFormat
import android.graphics.drawable.GradientDrawable
import android.os.Build
import android.view.Gravity
import android.view.MotionEvent
import android.view.ViewConfiguration
import android.view.WindowManager
import android.widget.ImageButton
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.automirrored.rounded.ArrowForward
import androidx.compose.material.icons.rounded.Bookmark
import androidx.compose.material.icons.rounded.BookmarkBorder
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.DesktopWindows
import androidx.compose.material.icons.rounded.DragHandle
import androidx.compose.material.icons.rounded.FindInPage
import androidx.compose.material.icons.rounded.Fullscreen
import androidx.compose.material.icons.rounded.FullscreenExit
import androidx.compose.material.icons.rounded.HideImage
import androidx.compose.material.icons.rounded.KeyboardArrowDown
import androidx.compose.material.icons.rounded.KeyboardArrowUp
import androidx.compose.material.icons.rounded.Lock
import androidx.compose.material.icons.rounded.OpenInFull
import androidx.compose.material.icons.rounded.PushPin
import androidx.compose.material.icons.rounded.Refresh
import androidx.compose.material.icons.rounded.Remove
import androidx.compose.material.icons.rounded.Security
import androidx.compose.material.icons.rounded.Shield
import androidx.compose.material.icons.rounded.Tune
import androidx.compose.material.icons.rounded.Warning
import androidx.compose.material3.Button
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Slider
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.ExperimentalComposeUiApi
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.input.pointer.pointerInteropFilter
import androidx.compose.ui.platform.ComposeView
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.example.R
import com.example.browser.SharedWebViewContainer
import com.example.browser.WebViewSessionManager
import com.example.database.BrowserRepository
import com.example.settings.BrowserSettings
import com.example.settings.SettingsRepository
import com.example.settings.WindowSizePreset
import com.example.ui.theme.MiniFloatTheme
import com.example.ui.theme.SecureGreen
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlin.math.abs
import kotlin.math.roundToInt

class FloatingWindowController(
    private val context: Context,
    private val sessionManager: WebViewSessionManager,
    private val browserRepository: BrowserRepository,
    private val settingsRepository: SettingsRepository,
    private val onMinimizeToBubble: () -> Unit,
    private val onCloseOverlay: () -> Unit,
    private val onPinStateChanged: (Boolean) -> Unit = {}
) {
    private val windowManager = context.getSystemService(Context.WINDOW_SERVICE) as WindowManager
    private val controllerScope = CoroutineScope(Dispatchers.Main.immediate)

    private var composeView: ComposeView? = null
    private var lifecycleOwner: OverlayLifecycleOwner? = null
    private var layoutParams: WindowManager.LayoutParams? = null
    private var unpinBadgeView: ImageButton? = null

    private var isFullscreen by mutableStateOf(false)
    private var isWindowFocusable = false
    private var isPinnedGhost = false
    private var currentOpacity = 1.0f

    private var savedX = 0
    private var savedY = 0
    private var savedWidth = 0
    private var savedHeight = 0
    private var savedUnpinX = -1
    private var savedUnpinY = -1

    val isShowing: Boolean
        get() = composeView != null

    val isPinned: Boolean
        get() = isPinnedGhost

    @SuppressLint("ClickableViewAccessibility")
    fun show(
        preset: WindowSizePreset = WindowSizePreset.STANDARD,
        initialOpacity: Float = 1.0f,
        initialUnpinX: Int = -1,
        initialUnpinY: Int = -1
    ) {
        if (composeView != null) return

        val metrics = context.resources.displayMetrics
        val screenW = metrics.widthPixels
        val screenH = metrics.heightPixels
        val density = metrics.density

        val defaultW = (screenW * preset.widthFraction).roundToInt()
            .coerceAtLeast((260 * density).roundToInt())
        val defaultH = (screenH * preset.heightFraction).roundToInt()
            .coerceAtLeast((260 * density).roundToInt())

        val initialX = (screenW - defaultW) / 2
        val initialY = (screenH - defaultH) / 4

        currentOpacity = initialOpacity.coerceIn(0.35f, 1.0f)
        if (savedUnpinX < 0 && initialUnpinX >= 0) savedUnpinX = initialUnpinX
        if (savedUnpinY < 0 && initialUnpinY >= 0) savedUnpinY = initialUnpinY
        isWindowFocusable = false
        isPinnedGhost = false
        sessionManager.setPinnedGhostMode(false)

        val params = WindowManager.LayoutParams(
            defaultW,
            defaultH,
            overlayWindowType(),
            BASE_FLAGS or WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE,
            PixelFormat.TRANSLUCENT
        ).apply {
            gravity = Gravity.TOP or Gravity.START
            x = initialX
            y = initialY
            alpha = currentOpacity
            softInputMode = WindowManager.LayoutParams.SOFT_INPUT_ADJUST_RESIZE
        }
        layoutParams = params

        val owner = OverlayLifecycleOwner()
        val view = ComposeView(context).apply {
            setOnTouchListener { _, event ->
                if (event.actionMasked == MotionEvent.ACTION_OUTSIDE) {
                    setWindowFocusable(false)
                }
                false
            }
            setContent {
                val settings by settingsRepository.settingsFlow.collectAsStateWithLifecycle(
                    initialValue = BrowserSettings()
                )
                MiniFloatTheme(themeMode = settings.themeMode) {
                    FloatingWindowContent(
                        sessionManager = sessionManager,
                        browserRepository = browserRepository,
                        settings = settings,
                        isFullscreen = isFullscreen,
                        onDragDelta = { dx, dy -> updateWindowPosition(dx, dy) },
                        onResizeDelta = { dw, dh -> updateWindowSize(dw, dh) },
                        onRequestKeyboardFocus = { focusable -> setWindowFocusable(focusable) },
                        onToggleFullscreen = { toggleFullscreen() },
                        onMinimizeToBubble = onMinimizeToBubble,
                        onClose = onCloseOverlay,
                        onOpacityChange = { newAlpha ->
                            applyOpacity(newAlpha)
                            controllerScope.launch { settingsRepository.setWindowOpacity(newAlpha) }
                        },
                        onEnableGhostPin = { setPinnedGhostMode(true) },
                        onTextZoomDelta = { delta ->
                            val next = (settings.textZoomPercent + delta).coerceIn(70, 160)
                            controllerScope.launch { settingsRepository.setTextZoomPercent(next) }
                        },
                        onToggleDataSaver = {
                            controllerScope.launch {
                                settingsRepository.setDataSaverNoImages(!settings.dataSaverNoImages)
                            }
                        },
                        onToggleTrackerBlock = {
                            controllerScope.launch {
                                settingsRepository.setTrackerBlockingEnabled(!settings.trackerBlockingEnabled)
                            }
                        }
                    )
                }
            }
        }

        owner.attachToView(view)
        lifecycleOwner = owner
        composeView = view
        sessionManager.ensureLoadedOrHome()
        windowManager.addView(view, params)
    }

    fun applyOpacity(opacity: Float) {
        currentOpacity = opacity.coerceIn(0.35f, 1.0f)
        val view = composeView ?: return
        val params = layoutParams ?: return
        params.alpha = if (isPinnedGhost) minOf(currentOpacity, 0.68f) else currentOpacity
        runCatching { windowManager.updateViewLayout(view, params) }
    }

    fun setPinnedGhostMode(pinned: Boolean) {
        val view = composeView ?: return
        val params = layoutParams ?: return
        if (isPinnedGhost == pinned) return

        isPinnedGhost = pinned
        sessionManager.setPinnedGhostMode(pinned)

        if (pinned) {
            isWindowFocusable = false
            params.flags = BASE_FLAGS or
                WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE or
                WindowManager.LayoutParams.FLAG_NOT_TOUCHABLE
            params.alpha = minOf(currentOpacity, 0.68f)
            showUnpinBadge()
        } else {
            params.flags = BASE_FLAGS or WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE
            params.alpha = currentOpacity
            hideUnpinBadge()
        }
        runCatching { windowManager.updateViewLayout(view, params) }
        onPinStateChanged(pinned)
    }

    @SuppressLint("ClickableViewAccessibility")
    private fun showUnpinBadge() {
        if (unpinBadgeView != null) return
        val metrics = context.resources.displayMetrics
        val density = metrics.density
        val sizePx = (42 * density).roundToInt()
        val marginPx = (14 * density).roundToInt()
        val maxX = (metrics.widthPixels - sizePx).coerceAtLeast(0)
        val maxY = (metrics.heightPixels - sizePx).coerceAtLeast(0)
        val touchSlop = ViewConfiguration.get(context).scaledTouchSlop

        val startPosX = if (savedUnpinX >= 0) {
            savedUnpinX.coerceIn(0, maxX)
        } else {
            (metrics.widthPixels - sizePx - marginPx).coerceAtLeast(0)
        }
        val startPosY = if (savedUnpinY >= 0) {
            savedUnpinY.coerceIn(0, maxY)
        } else {
            (metrics.heightPixels / 6).coerceIn(marginPx * 3, maxY)
        }

        val badgeDrawable = GradientDrawable().apply {
            shape = GradientDrawable.OVAL
            setColor(Color.parseColor("#06B6D4"))
            setStroke((2 * density).roundToInt(), Color.WHITE)
        }

        val badgeParams = WindowManager.LayoutParams(
            sizePx,
            sizePx,
            overlayWindowType(),
            WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE or
                WindowManager.LayoutParams.FLAG_LAYOUT_IN_SCREEN,
            PixelFormat.TRANSLUCENT
        ).apply {
            gravity = Gravity.TOP or Gravity.START
            x = startPosX
            y = startPosY
        }

        var downRawX = 0f
        var downRawY = 0f
        var downParamX = 0
        var downParamY = 0
        var moved = false

        val button = ImageButton(context).apply {
            background = badgeDrawable
            setImageResource(android.R.drawable.ic_lock_lock)
            setColorFilter(Color.WHITE)
            contentDescription = context.getString(R.string.cd_unpin_window)
            elevation = 8 * density
            setOnClickListener { setPinnedGhostMode(false) }
            setOnTouchListener { v, event ->
                when (event.actionMasked) {
                    MotionEvent.ACTION_DOWN -> {
                        downRawX = event.rawX
                        downRawY = event.rawY
                        downParamX = badgeParams.x
                        downParamY = badgeParams.y
                        moved = false
                        true
                    }
                    MotionEvent.ACTION_MOVE -> {
                        val dx = event.rawX - downRawX
                        val dy = event.rawY - downRawY
                        if (!moved && (abs(dx) > touchSlop || abs(dy) > touchSlop)) {
                            moved = true
                        }
                        if (moved) {
                            badgeParams.x = (downParamX + dx).roundToInt().coerceIn(0, maxX)
                            badgeParams.y = (downParamY + dy).roundToInt().coerceIn(0, maxY)
                            savedUnpinX = badgeParams.x
                            savedUnpinY = badgeParams.y
                            runCatching { windowManager.updateViewLayout(v, badgeParams) }
                        }
                        true
                    }
                    MotionEvent.ACTION_UP -> {
                        if (moved) {
                            savedUnpinX = badgeParams.x
                            savedUnpinY = badgeParams.y
                            controllerScope.launch {
                                settingsRepository.setUnpinBadgePosition(badgeParams.x, badgeParams.y)
                            }
                        } else {
                            v.performClick()
                        }
                        true
                    }
                    MotionEvent.ACTION_CANCEL -> true
                    else -> false
                }
            }
        }

        unpinBadgeView = button
        runCatching { windowManager.addView(button, badgeParams) }
    }

    private fun hideUnpinBadge() {
        val badge = unpinBadgeView ?: return
        runCatching {
            if (badge.isAttachedToWindow) {
                windowManager.removeViewImmediate(badge)
            }
        }
        unpinBadgeView = null
    }

    private fun setWindowFocusable(focusable: Boolean) {
        if (isPinnedGhost) return
        if (isWindowFocusable == focusable) return
        val view = composeView ?: return
        val params = layoutParams ?: return
        isWindowFocusable = focusable
        params.flags = if (focusable) {
            BASE_FLAGS
        } else {
            BASE_FLAGS or WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE
        }
        runCatching { windowManager.updateViewLayout(view, params) }
    }

    fun applyPresetSize(preset: WindowSizePreset) {
        val view = composeView ?: return
        val params = layoutParams ?: return
        if (isFullscreen) return
        val metrics = context.resources.displayMetrics
        val density = metrics.density
        params.width = (metrics.widthPixels * preset.widthFraction).roundToInt()
            .coerceAtLeast((260 * density).roundToInt())
        params.height = (metrics.heightPixels * preset.heightFraction).roundToInt()
            .coerceAtLeast((260 * density).roundToInt())
        params.x = params.x.coerceIn(0, (metrics.widthPixels - params.width).coerceAtLeast(0))
        params.y = params.y.coerceIn(0, (metrics.heightPixels - params.height).coerceAtLeast(0))
        runCatching { windowManager.updateViewLayout(view, params) }
    }

    private fun updateWindowPosition(dx: Int, dy: Int) {
        if (isFullscreen || isPinnedGhost) return
        val view = composeView ?: return
        val params = layoutParams ?: return
        val metrics = context.resources.displayMetrics
        val maxX = (metrics.widthPixels - params.width).coerceAtLeast(0)
        val maxY = (metrics.heightPixels - params.height).coerceAtLeast(0)
        params.x = (params.x + dx).coerceIn(0, maxX)
        params.y = (params.y + dy).coerceIn(0, maxY)
        runCatching { windowManager.updateViewLayout(view, params) }
    }

    private fun updateWindowSize(dw: Int, dh: Int) {
        if (isFullscreen || isPinnedGhost) return
        val view = composeView ?: return
        val params = layoutParams ?: return
        val metrics = context.resources.displayMetrics
        val density = metrics.density
        val minW = (240 * density).roundToInt()
        val minH = (240 * density).roundToInt()
        val maxW = (metrics.widthPixels - params.x).coerceAtLeast(minW)
        val maxH = (metrics.heightPixels - params.y).coerceAtLeast(minH)
        params.width = (params.width + dw).coerceIn(minW, maxW)
        params.height = (params.height + dh).coerceIn(minH, maxH)
        runCatching { windowManager.updateViewLayout(view, params) }
    }

    private fun toggleFullscreen() {
        val view = composeView ?: return
        val params = layoutParams ?: return
        val metrics = context.resources.displayMetrics
        if (!isFullscreen) {
            savedX = params.x
            savedY = params.y
            savedWidth = params.width
            savedHeight = params.height
            params.x = 0
            params.y = 0
            params.width = metrics.widthPixels
            params.height = metrics.heightPixels
            isFullscreen = true
        } else {
            params.x = savedX
            params.y = savedY
            params.width = savedWidth
            params.height = savedHeight
            isFullscreen = false
        }
        runCatching { windowManager.updateViewLayout(view, params) }
    }

    fun hide() {
        hideUnpinBadge()
        val view = composeView ?: return
        sessionManager.detachWebViewFromParent()
        runCatching {
            if (view.isAttachedToWindow) {
                windowManager.removeViewImmediate(view)
            }
        }
        lifecycleOwner?.destroy()
        lifecycleOwner = null
        composeView = null
        layoutParams = null
        isFullscreen = false
        isWindowFocusable = false
        isPinnedGhost = false
        sessionManager.setPinnedGhostMode(false)
    }

    private fun overlayWindowType(): Int {
        return if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            WindowManager.LayoutParams.TYPE_APPLICATION_OVERLAY
        } else {
            @Suppress("DEPRECATION")
            WindowManager.LayoutParams.TYPE_PHONE
        }
    }

    private companion object {
        const val BASE_FLAGS = WindowManager.LayoutParams.FLAG_NOT_TOUCH_MODAL or
            WindowManager.LayoutParams.FLAG_WATCH_OUTSIDE_TOUCH or
            WindowManager.LayoutParams.FLAG_LAYOUT_IN_SCREEN
    }
}

@OptIn(ExperimentalComposeUiApi::class)
@Composable
private fun FloatingWindowContent(
    sessionManager: WebViewSessionManager,
    browserRepository: BrowserRepository,
    settings: BrowserSettings,
    isFullscreen: Boolean,
    onDragDelta: (Int, Int) -> Unit,
    onResizeDelta: (Int, Int) -> Unit,
    onRequestKeyboardFocus: (Boolean) -> Unit,
    onToggleFullscreen: () -> Unit,
    onMinimizeToBubble: () -> Unit,
    onClose: () -> Unit,
    onOpacityChange: (Float) -> Unit,
    onEnableGhostPin: () -> Unit,
    onTextZoomDelta: (Int) -> Unit,
    onToggleDataSaver: () -> Unit,
    onToggleTrackerBlock: () -> Unit
) {
    val browserState by sessionManager.browserState.collectAsStateWithLifecycle()
    val isBookmarked by browserRepository.observeIsBookmarked(browserState.currentUrl)
        .collectAsStateWithLifecycle(initialValue = false)
    val coroutineScope = rememberCoroutineScope()
    val focusManager = LocalFocusManager.current

    var urlInput by remember { mutableStateOf(browserState.currentUrl) }
    var isEditingUrl by remember { mutableStateOf(false) }
    var showQuickTools by remember { mutableStateOf(false) }
    var showFindBar by remember { mutableStateOf(false) }
    var findQuery by remember { mutableStateOf("") }

    LaunchedEffect(browserState.currentUrl) {
        if (!isEditingUrl) {
            urlInput = browserState.currentUrl
        }
    }

    val cornerRadius = if (isFullscreen) 0.dp else 16.dp

    Surface(
        modifier = Modifier
            .fillMaxSize()
            .clip(RoundedCornerShape(cornerRadius))
            .border(
                width = if (isFullscreen) 0.dp else 1.dp,
                color = MaterialTheme.colorScheme.outline.copy(alpha = 0.5f),
                shape = RoundedCornerShape(cornerRadius)
            ),
        color = MaterialTheme.colorScheme.surface
    ) {
        Box(modifier = Modifier.fillMaxSize()) {
            Column(modifier = Modifier.fillMaxSize()) {
                // Draggable Top Bar + Minimize / Fullscreen / Close
                FloatingWindowTopBar(
                    isFullscreen = isFullscreen,
                    pageTitle = browserState.pageTitle,
                    onDragDelta = onDragDelta,
                    onMinimizeToBubble = {
                        focusManager.clearFocus()
                        onRequestKeyboardFocus(false)
                        onMinimizeToBubble()
                    },
                    onToggleFullscreen = onToggleFullscreen,
                    onClose = {
                        focusManager.clearFocus()
                        onRequestKeyboardFocus(false)
                        onClose()
                    }
                )

                // Slim Navigation & Address Bar
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .background(MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.45f))
                        .padding(horizontal = 4.dp, vertical = 3.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    IconButton(
                        onClick = { sessionManager.goBack() },
                        enabled = browserState.canGoBack,
                        modifier = Modifier
                            .size(32.dp)
                            .testTag("overlay_back_button")
                    ) {
                        Icon(
                            imageVector = Icons.AutoMirrored.Rounded.ArrowBack,
                            contentDescription = stringResource(R.string.cd_back),
                            modifier = Modifier.size(17.dp)
                        )
                    }
                    IconButton(
                        onClick = { sessionManager.goForward() },
                        enabled = browserState.canGoForward,
                        modifier = Modifier
                            .size(32.dp)
                            .testTag("overlay_forward_button")
                    ) {
                        Icon(
                            imageVector = Icons.AutoMirrored.Rounded.ArrowForward,
                            contentDescription = stringResource(R.string.cd_forward),
                            modifier = Modifier.size(17.dp)
                        )
                    }

                    // Compact URL input pill
                    Surface(
                        modifier = Modifier
                            .weight(1f)
                            .height(32.dp)
                            .padding(horizontal = 3.dp),
                        shape = RoundedCornerShape(9.dp),
                        color = MaterialTheme.colorScheme.surface,
                        border = BorderStroke(
                            1.dp,
                            MaterialTheme.colorScheme.outline.copy(alpha = 0.35f)
                        )
                    ) {
                        Row(
                            modifier = Modifier
                                .fillMaxSize()
                                .padding(horizontal = 8.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Icon(
                                imageVector = if (browserState.isSecure) Icons.Rounded.Lock else Icons.Rounded.Warning,
                                contentDescription = null,
                                tint = if (browserState.isSecure) SecureGreen else MaterialTheme.colorScheme.error,
                                modifier = Modifier.size(13.dp)
                            )
                            Spacer(modifier = Modifier.width(6.dp))
                            BasicTextField(
                                value = urlInput,
                                onValueChange = {
                                    isEditingUrl = true
                                    urlInput = it
                                },
                                singleLine = true,
                                textStyle = MaterialTheme.typography.labelMedium.copy(
                                    color = MaterialTheme.colorScheme.onSurface
                                ),
                                cursorBrush = SolidColor(MaterialTheme.colorScheme.primary),
                                keyboardOptions = KeyboardOptions(imeAction = ImeAction.Go),
                                keyboardActions = KeyboardActions(
                                    onGo = {
                                        isEditingUrl = false
                                        focusManager.clearFocus()
                                        onRequestKeyboardFocus(false)
                                        sessionManager.loadUrlOrSearch(urlInput)
                                    }
                                ),
                                modifier = Modifier
                                    .weight(1f)
                                    .onFocusChanged { focusState ->
                                        onRequestKeyboardFocus(focusState.isFocused)
                                        if (!focusState.isFocused) {
                                            isEditingUrl = false
                                        }
                                    }
                                    .testTag("overlay_url_input")
                            )
                        }
                    }

                    IconButton(
                        onClick = { sessionManager.reloadOrStop() },
                        modifier = Modifier
                            .size(32.dp)
                            .testTag("overlay_reload_button")
                    ) {
                        Icon(
                            imageVector = if (browserState.isLoading) Icons.Rounded.Close else Icons.Rounded.Refresh,
                            contentDescription = stringResource(R.string.cd_reload),
                            modifier = Modifier.size(17.dp)
                        )
                    }
                    IconButton(
                        onClick = {
                            coroutineScope.launch {
                                browserRepository.toggleBookmark(
                                    title = browserState.pageTitle,
                                    url = browserState.currentUrl
                                )
                            }
                        },
                        modifier = Modifier
                            .size(32.dp)
                            .testTag("overlay_bookmark_button")
                    ) {
                        Icon(
                            imageVector = if (isBookmarked) Icons.Rounded.Bookmark else Icons.Rounded.BookmarkBorder,
                            contentDescription = stringResource(R.string.cd_bookmark),
                            tint = if (isBookmarked) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurfaceVariant,
                            modifier = Modifier.size(17.dp)
                        )
                    }
                    IconButton(
                        onClick = { showQuickTools = !showQuickTools },
                        modifier = Modifier
                            .size(32.dp)
                            .testTag("overlay_tools_button")
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.Tune,
                            contentDescription = stringResource(R.string.cd_quick_tools),
                            tint = if (showQuickTools) {
                                MaterialTheme.colorScheme.primary
                            } else {
                                MaterialTheme.colorScheme.onSurfaceVariant
                            },
                            modifier = Modifier.size(17.dp)
                        )
                    }
                }

                // Collapsible Lightweight Quick Tools Panel (Opacity, Zoom, Pin, Data Saver, Tracker Block, Find)
                AnimatedVisibility(visible = showQuickTools) {
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .background(MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.35f))
                            .padding(horizontal = 10.dp, vertical = 6.dp),
                        verticalArrangement = Arrangement.spacedBy(4.dp)
                    ) {
                        // Opacity Slider + Text Zoom
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Text(
                                text = "Opacity ${(settings.windowOpacity * 100).roundToInt()}%",
                                style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                            Slider(
                                value = settings.windowOpacity,
                                onValueChange = onOpacityChange,
                                valueRange = 0.35f..1.0f,
                                modifier = Modifier
                                    .weight(1f)
                                    .height(28.dp)
                                    .padding(horizontal = 8.dp)
                                    .testTag("overlay_opacity_slider")
                            )
                            Text(
                                text = "A-",
                                style = MaterialTheme.typography.labelMedium,
                                color = MaterialTheme.colorScheme.primary,
                                modifier = Modifier
                                    .clip(RoundedCornerShape(6.dp))
                                    .clickable { onTextZoomDelta(-10) }
                                    .padding(horizontal = 6.dp, vertical = 3.dp)
                            )
                            Text(
                                text = "${settings.textZoomPercent}%",
                                style = MaterialTheme.typography.labelSmall,
                                modifier = Modifier.padding(horizontal = 2.dp)
                            )
                            Text(
                                text = "A+",
                                style = MaterialTheme.typography.labelMedium,
                                color = MaterialTheme.colorScheme.primary,
                                modifier = Modifier
                                    .clip(RoundedCornerShape(6.dp))
                                    .clickable { onTextZoomDelta(10) }
                                    .padding(horizontal = 6.dp, vertical = 3.dp)
                            )
                        }

                        // Compact Toggle Chips
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .horizontalScroll(rememberScrollState()),
                            horizontalArrangement = Arrangement.spacedBy(6.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            FilterChip(
                                selected = false,
                                onClick = {
                                    showQuickTools = false
                                    focusManager.clearFocus()
                                    onRequestKeyboardFocus(false)
                                    onEnableGhostPin()
                                },
                                label = { Text("Pin", style = MaterialTheme.typography.labelSmall) },
                                leadingIcon = {
                                    Icon(
                                        imageVector = Icons.Rounded.PushPin,
                                        contentDescription = null,
                                        modifier = Modifier.size(14.dp)
                                    )
                                },
                                modifier = Modifier.height(30.dp).testTag("overlay_pin_chip")
                            )
                            FilterChip(
                                selected = showFindBar,
                                onClick = {
                                    showFindBar = !showFindBar
                                    if (!showFindBar) {
                                        findQuery = ""
                                        sessionManager.clearFindInPage()
                                    }
                                },
                                label = { Text("Find", style = MaterialTheme.typography.labelSmall) },
                                leadingIcon = {
                                    Icon(
                                        imageVector = Icons.Rounded.FindInPage,
                                        contentDescription = null,
                                        modifier = Modifier.size(14.dp)
                                    )
                                },
                                modifier = Modifier.height(30.dp).testTag("overlay_find_chip")
                            )
                            FilterChip(
                                selected = settings.dataSaverNoImages,
                                onClick = onToggleDataSaver,
                                label = { Text("No Img", style = MaterialTheme.typography.labelSmall) },
                                leadingIcon = {
                                    Icon(
                                        imageVector = Icons.Rounded.HideImage,
                                        contentDescription = null,
                                        modifier = Modifier.size(14.dp)
                                    )
                                },
                                modifier = Modifier.height(30.dp).testTag("overlay_datasaver_chip")
                            )
                            FilterChip(
                                selected = settings.trackerBlockingEnabled,
                                onClick = onToggleTrackerBlock,
                                label = {
                                    val count = browserState.blockedTrackerCount
                                    Text(
                                        text = if (count > 0) "Shield $count" else "Shield",
                                        style = MaterialTheme.typography.labelSmall
                                    )
                                },
                                leadingIcon = {
                                    Icon(
                                        imageVector = Icons.Rounded.Shield,
                                        contentDescription = null,
                                        modifier = Modifier.size(14.dp)
                                    )
                                },
                                modifier = Modifier.height(30.dp).testTag("overlay_shield_chip")
                            )
                            FilterChip(
                                selected = browserState.desktopModeOverride == true,
                                onClick = { sessionManager.toggleDesktopModeForSession() },
                                label = { Text("Desktop", style = MaterialTheme.typography.labelSmall) },
                                leadingIcon = {
                                    Icon(
                                        imageVector = Icons.Rounded.DesktopWindows,
                                        contentDescription = null,
                                        modifier = Modifier.size(14.dp)
                                    )
                                },
                                modifier = Modifier.height(30.dp).testTag("overlay_desktop_chip")
                            )
                        }
                    }
                }

                // Compact Find in Page Bar
                AnimatedVisibility(visible = showFindBar) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .background(MaterialTheme.colorScheme.surface)
                            .padding(horizontal = 8.dp, vertical = 4.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        BasicTextField(
                            value = findQuery,
                            onValueChange = { q ->
                                findQuery = q
                                sessionManager.findInPage(q)
                            },
                            singleLine = true,
                            textStyle = MaterialTheme.typography.bodySmall.copy(
                                color = MaterialTheme.colorScheme.onSurface
                            ),
                            cursorBrush = SolidColor(MaterialTheme.colorScheme.primary),
                            decorationBox = { innerTextField ->
                                Box(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .background(
                                            MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.55f),
                                            RoundedCornerShape(8.dp)
                                        )
                                        .padding(horizontal = 8.dp, vertical = 6.dp)
                                ) {
                                    if (findQuery.isEmpty()) {
                                        Text(
                                            text = stringResource(R.string.find_in_page_hint),
                                            style = MaterialTheme.typography.bodySmall,
                                            color = MaterialTheme.colorScheme.onSurfaceVariant
                                        )
                                    }
                                    innerTextField()
                                }
                            },
                            modifier = Modifier
                                .weight(1f)
                                .onFocusChanged { onRequestKeyboardFocus(it.isFocused) }
                                .testTag("overlay_find_input")
                        )
                        Spacer(modifier = Modifier.width(6.dp))
                        Text(
                            text = if (findQuery.isBlank()) "0/0" else "${browserState.findActiveMatchIndex}/${browserState.findTotalMatches}",
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                        IconButton(
                            onClick = { sessionManager.findNext(false) },
                            modifier = Modifier.size(28.dp)
                        ) {
                            Icon(Icons.Rounded.KeyboardArrowUp, contentDescription = "Previous match", modifier = Modifier.size(18.dp))
                        }
                        IconButton(
                            onClick = { sessionManager.findNext(true) },
                            modifier = Modifier.size(28.dp)
                        ) {
                            Icon(Icons.Rounded.KeyboardArrowDown, contentDescription = "Next match", modifier = Modifier.size(18.dp))
                        }
                        IconButton(
                            onClick = {
                                showFindBar = false
                                findQuery = ""
                                sessionManager.clearFindInPage()
                                focusManager.clearFocus()
                                onRequestKeyboardFocus(false)
                            },
                            modifier = Modifier.size(28.dp)
                        ) {
                            Icon(Icons.Rounded.Close, contentDescription = "Close find", modifier = Modifier.size(16.dp))
                        }
                    }
                }

                // Loading Progress Bar
                AnimatedVisibility(visible = browserState.isLoading) {
                    LinearProgressIndicator(
                        progress = { (browserState.progress / 100f).coerceIn(0.05f, 1f) },
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(2.dp),
                        color = MaterialTheme.colorScheme.primary,
                        trackColor = MaterialTheme.colorScheme.surfaceVariant
                    )
                }

                // SSL Warning Banner
                browserState.sslErrorMessage?.let { sslMsg ->
                    Surface(
                        color = MaterialTheme.colorScheme.errorContainer,
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Row(
                            modifier = Modifier.padding(horizontal = 10.dp, vertical = 5.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Icon(
                                imageVector = Icons.Rounded.Security,
                                contentDescription = null,
                                tint = MaterialTheme.colorScheme.onErrorContainer,
                                modifier = Modifier.size(15.dp)
                            )
                            Spacer(modifier = Modifier.width(6.dp))
                            Text(
                                text = sslMsg,
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onErrorContainer,
                                modifier = Modifier.weight(1f),
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                            IconButton(
                                onClick = { sessionManager.dismissSslBanner() },
                                modifier = Modifier.size(24.dp)
                            ) {
                                Icon(
                                    imageVector = Icons.Rounded.Close,
                                    contentDescription = null,
                                    modifier = Modifier.size(14.dp)
                                )
                            }
                        }
                    }
                }

                // Scrollable Shared WebView Viewport
                Box(modifier = Modifier.weight(1f)) {
                    SharedWebViewContainer(
                        sessionManager = sessionManager,
                        modifier = Modifier.fillMaxSize(),
                        onWebViewTouch = {
                            onRequestKeyboardFocus(true)
                        }
                    )

                    browserState.pendingDownload?.let { dl ->
                        InlineConsentOverlay(
                            title = stringResource(R.string.download_confirm_title),
                            message = stringResource(R.string.download_confirm_message, dl.fileName),
                            confirmLabel = stringResource(R.string.download_action),
                            onConfirm = { sessionManager.confirmDownload(dl) },
                            onDismiss = { sessionManager.dismissDownload() }
                        )
                    }

                    browserState.pendingExternalLink?.let { link ->
                        InlineConsentOverlay(
                            title = stringResource(R.string.external_link_title),
                            message = stringResource(R.string.external_link_message, link.displayLabel),
                            confirmLabel = stringResource(R.string.open_action),
                            onConfirm = { sessionManager.confirmExternalLink(link) },
                            onDismiss = { sessionManager.dismissExternalLink() }
                        )
                    }

                    browserState.pendingWebPermission?.let { perm ->
                        InlineConsentOverlay(
                            title = perm.origin,
                            message = perm.description,
                            confirmLabel = "Allow",
                            onConfirm = { sessionManager.resolveWebPermission(true) },
                            onDismiss = { sessionManager.resolveWebPermission(false) }
                        )
                    }
                }
            }

            // Bottom-right Resize Handle
            if (!isFullscreen) {
                var lastRawX by remember { mutableStateOf(0f) }
                var lastRawY by remember { mutableStateOf(0f) }

                Box(
                    modifier = Modifier
                        .align(Alignment.BottomEnd)
                        .padding(4.dp)
                        .size(28.dp)
                        .clip(CircleShape)
                        .background(MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.9f))
                        .pointerInteropFilter { event ->
                            when (event.actionMasked) {
                                MotionEvent.ACTION_DOWN -> {
                                    lastRawX = event.rawX
                                    lastRawY = event.rawY
                                    true
                                }
                                MotionEvent.ACTION_MOVE -> {
                                    val dx = (event.rawX - lastRawX).roundToInt()
                                    val dy = (event.rawY - lastRawY).roundToInt()
                                    if (dx != 0 || dy != 0) {
                                        onResizeDelta(dx, dy)
                                        lastRawX = event.rawX
                                        lastRawY = event.rawY
                                    }
                                    true
                                }
                                else -> true
                            }
                        }
                        .testTag("overlay_resize_handle"),
                    contentAlignment = Alignment.Center
                ) {
                    Icon(
                        imageVector = Icons.Rounded.OpenInFull,
                        contentDescription = stringResource(R.string.cd_resize_window),
                        tint = MaterialTheme.colorScheme.primary,
                        modifier = Modifier.size(14.dp)
                    )
                }
            }
        }
    }
}

@OptIn(ExperimentalComposeUiApi::class)
@Composable
private fun FloatingWindowTopBar(
    isFullscreen: Boolean,
    pageTitle: String,
    onDragDelta: (Int, Int) -> Unit,
    onMinimizeToBubble: () -> Unit,
    onToggleFullscreen: () -> Unit,
    onClose: () -> Unit
) {
    var lastRawX by remember { mutableStateOf(0f) }
    var lastRawY by remember { mutableStateOf(0f) }

    Row(
        modifier = Modifier
            .fillMaxWidth()
            .height(40.dp)
            .background(MaterialTheme.colorScheme.surface)
            .padding(start = 8.dp, end = 4.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        // Drag zone isolated to handle + title so right-side buttons always receive taps
        Row(
            modifier = Modifier
                .weight(1f)
                .height(40.dp)
                .pointerInteropFilter { event ->
                    when (event.actionMasked) {
                        MotionEvent.ACTION_DOWN -> {
                            lastRawX = event.rawX
                            lastRawY = event.rawY
                            true
                        }
                        MotionEvent.ACTION_MOVE -> {
                            val dx = (event.rawX - lastRawX).roundToInt()
                            val dy = (event.rawY - lastRawY).roundToInt()
                            if (dx != 0 || dy != 0) {
                                onDragDelta(dx, dy)
                                lastRawX = event.rawX
                                lastRawY = event.rawY
                            }
                            true
                        }
                        MotionEvent.ACTION_UP, MotionEvent.ACTION_CANCEL -> true
                        else -> false
                    }
                },
            verticalAlignment = Alignment.CenterVertically
        ) {
            Icon(
                imageVector = Icons.Rounded.DragHandle,
                contentDescription = stringResource(R.string.cd_drag_window),
                tint = MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.size(18.dp)
            )
            Spacer(modifier = Modifier.width(6.dp))
            Text(
                text = pageTitle.ifBlank { "MiniFloat" },
                style = MaterialTheme.typography.titleSmall,
                color = MaterialTheme.colorScheme.onSurface,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
        }

        IconButton(
            onClick = onMinimizeToBubble,
            modifier = Modifier
                .size(36.dp)
                .testTag("overlay_minimize_bubble_button")
        ) {
            Icon(
                imageVector = Icons.Rounded.Remove,
                contentDescription = stringResource(R.string.cd_minimize_bubble),
                tint = MaterialTheme.colorScheme.primary,
                modifier = Modifier.size(20.dp)
            )
        }
        IconButton(
            onClick = onToggleFullscreen,
            modifier = Modifier
                .size(36.dp)
                .testTag("overlay_fullscreen_button")
        ) {
            Icon(
                imageVector = if (isFullscreen) Icons.Rounded.FullscreenExit else Icons.Rounded.Fullscreen,
                contentDescription = stringResource(R.string.cd_expand_fullscreen),
                tint = MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.size(18.dp)
            )
        }
        IconButton(
            onClick = onClose,
            modifier = Modifier
                .size(36.dp)
                .testTag("overlay_close_button")
        ) {
            Icon(
                imageVector = Icons.Rounded.Close,
                contentDescription = stringResource(R.string.cd_close_overlay),
                tint = MaterialTheme.colorScheme.error,
                modifier = Modifier.size(18.dp)
            )
        }
    }
}

@Composable
private fun InlineConsentOverlay(
    title: String,
    message: String,
    confirmLabel: String,
    onConfirm: () -> Unit,
    onDismiss: () -> Unit
) {
    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(MaterialTheme.colorScheme.scrim.copy(alpha = 0.55f))
            .clickable(enabled = false) {}
            .padding(16.dp),
        contentAlignment = Alignment.Center
    ) {
        Surface(
            shape = RoundedCornerShape(16.dp),
            color = MaterialTheme.colorScheme.surface
        ) {
            Column(
                modifier = Modifier.padding(16.dp),
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                Text(text = title, style = MaterialTheme.typography.titleMedium)
                Text(
                    text = message,
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.End
                ) {
                    OutlinedButton(onClick = onDismiss) {
                        Text(stringResource(R.string.cancel_action))
                    }
                    Spacer(modifier = Modifier.width(8.dp))
                    Button(onClick = onConfirm) {
                        Text(confirmLabel)
                    }
                }
            }
        }
    }
}
