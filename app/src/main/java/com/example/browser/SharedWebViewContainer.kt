package com.example.browser

import android.annotation.SuppressLint
import android.view.MotionEvent
import android.view.ViewGroup
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.ui.Modifier
import androidx.compose.ui.viewinterop.AndroidView

/**
 * Hosts the single shared WebView instance inside any Compose surface
 * (In-App Browser or Floating Overlay Window) without reloading the page.
 * Ensures touch/scroll events inside the WebView are never intercepted by parent containers.
 */
@SuppressLint("ClickableViewAccessibility")
@Composable
fun SharedWebViewContainer(
    sessionManager: WebViewSessionManager,
    modifier: Modifier = Modifier,
    onWebViewTouch: (() -> Unit)? = null
) {
    DisposableEffect(sessionManager) {
        sessionManager.resumeSession()
        onDispose {
            sessionManager.detachWebViewFromParent()
        }
    }

    Box(modifier = modifier) {
        AndroidView(
            modifier = Modifier.fillMaxSize(),
            factory = {
                val webView = sessionManager.getOrCreateWebView()
                (webView.parent as? ViewGroup)?.removeView(webView)
                webView.setOnTouchListener { view, event ->
                    when (event.actionMasked) {
                        MotionEvent.ACTION_DOWN, MotionEvent.ACTION_MOVE -> {
                            view.parent?.requestDisallowInterceptTouchEvent(true)
                        }
                        MotionEvent.ACTION_UP -> {
                            onWebViewTouch?.invoke()
                        }
                    }
                    false
                }
                webView
            },
            update = { webView ->
                webView.setOnTouchListener { view, event ->
                    when (event.actionMasked) {
                        MotionEvent.ACTION_DOWN, MotionEvent.ACTION_MOVE -> {
                            view.parent?.requestDisallowInterceptTouchEvent(true)
                        }
                        MotionEvent.ACTION_UP -> {
                            onWebViewTouch?.invoke()
                        }
                    }
                    false
                }
            }
        )
    }
}
