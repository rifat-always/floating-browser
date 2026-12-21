package com.example.bubble

import android.animation.ValueAnimator
import android.content.Context
import android.graphics.PixelFormat
import android.os.Build
import android.view.Gravity
import android.view.HapticFeedbackConstants
import android.view.MotionEvent
import android.view.ViewConfiguration
import android.view.WindowManager
import android.view.animation.OvershootInterpolator
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.OpenInNew
import androidx.compose.material.icons.rounded.Public
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.ExperimentalComposeUiApi
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.input.pointer.pointerInteropFilter
import androidx.compose.ui.platform.ComposeView
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.example.R
import com.example.browser.WebViewSessionManager
import com.example.overlay.OverlayLifecycleOwner
import com.example.settings.BrowserSettings
import com.example.settings.BubbleSizePreset
import com.example.settings.SettingsRepository
import com.example.ui.theme.CyanAccent
import com.example.ui.theme.IndigoAccent
import com.example.ui.theme.MiniFloatTheme
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlin.math.abs
import kotlin.math.roundToInt

class BubbleController(
    private val context: Context,
    private val sessionManager: WebViewSessionManager,
    private val settingsRepository: SettingsRepository,
    private val onExpandToWindow: () -> Unit,
    private val onCloseBubble: () -> Unit
) {
    private val windowManager = context.getSystemService(Context.WINDOW_SERVICE) as WindowManager
    private var composeView: ComposeView? = null
    private var lifecycleOwner: OverlayLifecycleOwner? = null
    private var layoutParams: WindowManager.LayoutParams? = null
    private var edgeSnapAnimator: ValueAnimator? = null
    private var currentPreset: BubbleSizePreset = BubbleSizePreset.MEDIUM

    private var savedBubbleX: Int? = null
    private var savedBubbleY: Int? = null

    val isShowing: Boolean
        get() = composeView != null

    fun show(preset: BubbleSizePreset = BubbleSizePreset.MEDIUM) {
        if (composeView != null) return
        currentPreset = preset

        val metrics = context.resources.displayMetrics
        val density = metrics.density
        val bubblePx = (preset.sizeDp * density).roundToInt()
        val marginPx = (10 * density).roundToInt()

        val initialX = savedBubbleX ?: (metrics.widthPixels - bubblePx - marginPx)
        val initialY = savedBubbleY ?: (metrics.heightPixels / 3)

        val windowType = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            WindowManager.LayoutParams.TYPE_APPLICATION_OVERLAY
        } else {
            @Suppress("DEPRECATION")
            WindowManager.LayoutParams.TYPE_PHONE
        }

        val params = WindowManager.LayoutParams(
            WindowManager.LayoutParams.WRAP_CONTENT,
            WindowManager.LayoutParams.WRAP_CONTENT,
            windowType,
            WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE or
                WindowManager.LayoutParams.FLAG_LAYOUT_NO_LIMITS,
            PixelFormat.TRANSLUCENT
        ).apply {
            gravity = Gravity.TOP or Gravity.START
            x = initialX.coerceIn(0, (metrics.widthPixels - bubblePx - marginPx).coerceAtLeast(0))
            y = initialY.coerceIn(marginPx, (metrics.heightPixels - bubblePx - marginPx).coerceAtLeast(marginPx))
        }
        layoutParams = params

        val owner = OverlayLifecycleOwner()
        val view = ComposeView(context).apply {
            setContent {
                val settings by settingsRepository.settingsFlow.collectAsStateWithLifecycle(
                    initialValue = BrowserSettings()
                )
                MiniFloatTheme(themeMode = settings.themeMode) {
                    BubbleOverlayContent(
                        bubbleSize = settings.bubbleSizePreset.sizeDp.dp,
                        sessionManager = sessionManager,
                        onTapExpand = onExpandToWindow,
                        onDragStart = { edgeSnapAnimator?.cancel() },
                        onDragDelta = { dx, dy -> moveBubble(dx, dy) },
                        onDragEnd = { snapToNearestEdge(settings.bubbleSizePreset.sizeDp) },
                        onClose = onCloseBubble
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

    fun updateBubblePreset(preset: BubbleSizePreset) {
        currentPreset = preset
        if (isShowing) {
            snapToNearestEdge(preset.sizeDp)
        }
    }

    private fun moveBubble(dx: Int, dy: Int) {
        val view = composeView ?: return
        val params = layoutParams ?: return
        val metrics = context.resources.displayMetrics
        val bubblePx = (currentPreset.sizeDp * metrics.density).roundToInt()
        params.x = (params.x + dx).coerceIn(0, (metrics.widthPixels - bubblePx).coerceAtLeast(0))
        params.y = (params.y + dy).coerceIn(0, (metrics.heightPixels - bubblePx).coerceAtLeast(0))
        savedBubbleX = params.x
        savedBubbleY = params.y
        runCatching { windowManager.updateViewLayout(view, params) }
    }

    private fun snapToNearestEdge(bubbleSizeDp: Int) {
        val view = composeView ?: return
        val params = layoutParams ?: return
        val metrics = context.resources.displayMetrics
        val density = metrics.density
        val bubblePx = (bubbleSizeDp * density).roundToInt()
        val marginPx = (10 * density).roundToInt()

        val centerX = params.x + bubblePx / 2
        val targetX = if (centerX < metrics.widthPixels / 2) {
            marginPx
        } else {
            (metrics.widthPixels - bubblePx - marginPx).coerceAtLeast(marginPx)
        }

        edgeSnapAnimator?.cancel()
        edgeSnapAnimator = ValueAnimator.ofInt(params.x, targetX).apply {
            duration = 210L
            interpolator = OvershootInterpolator(0.8f)
            addUpdateListener { anim ->
                val currentView = composeView ?: return@addUpdateListener
                val currentParams = layoutParams ?: return@addUpdateListener
                currentParams.x = anim.animatedValue as Int
                savedBubbleX = currentParams.x
                savedBubbleY = currentParams.y
                runCatching { windowManager.updateViewLayout(currentView, currentParams) }
            }
            start()
        }
    }

    fun hide() {
        edgeSnapAnimator?.cancel()
        edgeSnapAnimator = null
        val view = composeView ?: return
        runCatching {
            if (view.isAttachedToWindow) {
                windowManager.removeViewImmediate(view)
            }
        }
        lifecycleOwner?.destroy()
        lifecycleOwner = null
        composeView = null
        layoutParams = null
    }
}

@OptIn(ExperimentalComposeUiApi::class)
@Composable
private fun BubbleOverlayContent(
    bubbleSize: Dp,
    sessionManager: WebViewSessionManager,
    onTapExpand: () -> Unit,
    onDragStart: () -> Unit,
    onDragDelta: (Int, Int) -> Unit,
    onDragEnd: () -> Unit,
    onClose: () -> Unit
) {
    val browserState by sessionManager.browserState.collectAsStateWithLifecycle()
    val hostView = LocalView.current
    val touchSlop = remember(hostView) { ViewConfiguration.get(hostView.context).scaledTouchSlop }
    var showQuickActions by remember { mutableStateOf(false) }

    var downRawX by remember { mutableStateOf(0f) }
    var downRawY by remember { mutableStateOf(0f) }
    var lastRawX by remember { mutableStateOf(0f) }
    var lastRawY by remember { mutableStateOf(0f) }
    var movedBeyondSlop by remember { mutableStateOf(false) }
    var longPressJob by remember { mutableStateOf<Job?>(null) }
    val coroutineScope = rememberCoroutineScope()

    Column(
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(6.dp),
        modifier = Modifier.padding(4.dp)
    ) {
        Box(
            modifier = Modifier
                .size(bubbleSize)
                .clip(CircleShape)
                .background(Brush.linearGradient(colors = listOf(CyanAccent, IndigoAccent)))
                .border(2.dp, MaterialTheme.colorScheme.surface.copy(alpha = 0.9f), CircleShape)
                .pointerInteropFilter { event ->
                    when (event.actionMasked) {
                        MotionEvent.ACTION_DOWN -> {
                            downRawX = event.rawX
                            downRawY = event.rawY
                            lastRawX = event.rawX
                            lastRawY = event.rawY
                            movedBeyondSlop = false
                            onDragStart()
                            longPressJob?.cancel()
                            longPressJob = coroutineScope.launch {
                                delay(450L)
                                if (!movedBeyondSlop) {
                                    hostView.performHapticFeedback(HapticFeedbackConstants.LONG_PRESS)
                                    showQuickActions = !showQuickActions
                                }
                            }
                            true
                        }
                        MotionEvent.ACTION_MOVE -> {
                            val totalDx = abs(event.rawX - downRawX)
                            val totalDy = abs(event.rawY - downRawY)
                            if (totalDx > touchSlop || totalDy > touchSlop) {
                                movedBeyondSlop = true
                                longPressJob?.cancel()
                            }
                            if (movedBeyondSlop) {
                                val dx = (event.rawX - lastRawX).roundToInt()
                                val dy = (event.rawY - lastRawY).roundToInt()
                                if (dx != 0 || dy != 0) {
                                    onDragDelta(dx, dy)
                                    lastRawX = event.rawX
                                    lastRawY = event.rawY
                                }
                            }
                            true
                        }
                        MotionEvent.ACTION_UP, MotionEvent.ACTION_CANCEL -> {
                            longPressJob?.cancel()
                            if (movedBeyondSlop) {
                                onDragEnd()
                            } else if (event.actionMasked == MotionEvent.ACTION_UP) {
                                if (showQuickActions) {
                                    showQuickActions = false
                                } else {
                                    onTapExpand()
                                }
                            }
                            true
                        }
                        else -> false
                    }
                }
                .testTag("floating_bubble_button"),
            contentAlignment = Alignment.Center
        ) {
            val favicon = browserState.favicon
            if (favicon != null) {
                Image(
                    bitmap = favicon.asImageBitmap(),
                    contentDescription = stringResource(R.string.cd_bubble_icon),
                    modifier = Modifier
                        .size(bubbleSize * 0.56f)
                        .clip(CircleShape)
                )
            } else {
                Icon(
                    imageVector = Icons.Rounded.Public,
                    contentDescription = stringResource(R.string.cd_bubble_icon),
                    tint = MaterialTheme.colorScheme.onPrimary,
                    modifier = Modifier.size(bubbleSize * 0.48f)
                )
            }
        }

        // Long-press quick action pill (Expand to Window / Close)
        AnimatedVisibility(visible = showQuickActions) {
            Surface(
                shape = RoundedCornerShape(20.dp),
                color = MaterialTheme.colorScheme.surface,
                border = androidx.compose.foundation.BorderStroke(
                    1.dp,
                    MaterialTheme.colorScheme.outline.copy(alpha = 0.4f)
                )
            ) {
                Row(
                    modifier = Modifier.padding(horizontal = 4.dp, vertical = 2.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    IconButton(
                        onClick = {
                            showQuickActions = false
                            onTapExpand()
                        },
                        modifier = Modifier
                            .size(34.dp)
                            .testTag("bubble_quick_expand_button")
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.OpenInNew,
                            contentDescription = stringResource(R.string.cd_open_in_overlay),
                            tint = MaterialTheme.colorScheme.primary,
                            modifier = Modifier.size(17.dp)
                        )
                    }
                    IconButton(
                        onClick = {
                            showQuickActions = false
                            onClose()
                        },
                        modifier = Modifier
                            .size(34.dp)
                            .testTag("bubble_quick_close_button")
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.Close,
                            contentDescription = stringResource(R.string.cd_close_overlay),
                            tint = MaterialTheme.colorScheme.error,
                            modifier = Modifier.size(17.dp)
                        )
                    }
                }
            }
        }
    }
}
