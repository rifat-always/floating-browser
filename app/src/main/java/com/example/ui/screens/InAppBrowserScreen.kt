package com.example.ui.screens

import androidx.activity.compose.BackHandler
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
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
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.width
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
import androidx.compose.material.icons.rounded.FindInPage
import androidx.compose.material.icons.rounded.Home
import androidx.compose.material.icons.rounded.KeyboardArrowDown
import androidx.compose.material.icons.rounded.KeyboardArrowUp
import androidx.compose.material.icons.rounded.Lock
import androidx.compose.material.icons.rounded.PictureInPictureAlt
import androidx.compose.material.icons.rounded.RadioButtonChecked
import androidx.compose.material.icons.rounded.Refresh
import androidx.compose.material.icons.rounded.Security
import androidx.compose.material.icons.rounded.Warning
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.SolidColor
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
import com.example.ui.theme.SecureGreen
import kotlinx.coroutines.launch

@Composable
fun InAppBrowserScreen(
    sessionManager: WebViewSessionManager,
    browserRepository: BrowserRepository,
    onPopOutFloatingWindow: () -> Unit,
    onMinimizeToBubble: () -> Unit,
    onNavigateBackToDashboard: () -> Unit,
    modifier: Modifier = Modifier
) {
    val browserState by sessionManager.browserState.collectAsStateWithLifecycle()
    val isBookmarked by browserRepository.observeIsBookmarked(browserState.currentUrl)
        .collectAsStateWithLifecycle(initialValue = false)
    val focusManager = LocalFocusManager.current

    var urlText by remember { mutableStateOf(browserState.currentUrl) }
    var isEditing by remember { mutableStateOf(false) }
    var showFindBar by remember { mutableStateOf(false) }
    var findQuery by remember { mutableStateOf("") }

    LaunchedEffect(Unit) {
        sessionManager.ensureLoadedOrHome()
    }

    LaunchedEffect(browserState.currentUrl) {
        if (!isEditing) {
            urlText = browserState.currentUrl
        }
    }

    BackHandler {
        if (browserState.canGoBack) {
            sessionManager.goBack()
        } else {
            onNavigateBackToDashboard()
        }
    }

    Column(
        modifier = modifier
            .fillMaxSize()
            .background(MaterialTheme.colorScheme.background)
            .statusBarsPadding()
            .navigationBarsPadding()
    ) {
        // Top URL & Action Bar
        Surface(
            color = MaterialTheme.colorScheme.surface,
            tonalElevation = 2.dp
        ) {
            Column {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 8.dp, vertical = 8.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    IconButton(
                        onClick = onNavigateBackToDashboard,
                        modifier = Modifier.testTag("browser_home_button")
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.Home,
                            contentDescription = stringResource(R.string.nav_dashboard)
                        )
                    }

                    Surface(
                        modifier = Modifier
                            .weight(1f)
                            .height(42.dp),
                        shape = RoundedCornerShape(14.dp),
                        color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.55f),
                        border = BorderStroke(
                            1.dp,
                            MaterialTheme.colorScheme.outline.copy(alpha = 0.3f)
                        )
                    ) {
                        Row(
                            modifier = Modifier
                                .fillMaxSize()
                                .padding(horizontal = 12.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Icon(
                                imageVector = if (browserState.isSecure) Icons.Rounded.Lock else Icons.Rounded.Warning,
                                contentDescription = null,
                                tint = if (browserState.isSecure) SecureGreen else MaterialTheme.colorScheme.error,
                                modifier = Modifier.size(16.dp)
                            )
                            Spacer(modifier = Modifier.width(8.dp))
                            BasicTextField(
                                value = urlText,
                                onValueChange = {
                                    isEditing = true
                                    urlText = it
                                },
                                singleLine = true,
                                textStyle = MaterialTheme.typography.labelMedium.copy(
                                    color = MaterialTheme.colorScheme.onSurface
                                ),
                                cursorBrush = SolidColor(MaterialTheme.colorScheme.primary),
                                keyboardOptions = KeyboardOptions(imeAction = ImeAction.Go),
                                keyboardActions = KeyboardActions(
                                    onGo = {
                                        isEditing = false
                                        focusManager.clearFocus()
                                        sessionManager.loadUrlOrSearch(urlText)
                                    }
                                ),
                                modifier = Modifier
                                    .weight(1f)
                                    .testTag("browser_url_input")
                            )
                            if (isEditing && urlText.isNotEmpty()) {
                                IconButton(
                                    onClick = { urlText = "" },
                                    modifier = Modifier.size(28.dp)
                                ) {
                                    Icon(
                                        imageVector = Icons.Rounded.Close,
                                        contentDescription = "Clear URL",
                                        modifier = Modifier.size(16.dp)
                                    )
                                }
                            }
                        }
                    }

                    IconButton(
                        onClick = onPopOutFloatingWindow,
                        modifier = Modifier.testTag("browser_popout_window_button")
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.PictureInPictureAlt,
                            contentDescription = stringResource(R.string.cd_open_in_overlay),
                            tint = MaterialTheme.colorScheme.primary
                        )
                    }
                    IconButton(
                        onClick = onMinimizeToBubble,
                        modifier = Modifier.testTag("browser_popout_bubble_button")
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.RadioButtonChecked,
                            contentDescription = stringResource(R.string.cd_minimize_bubble),
                            tint = MaterialTheme.colorScheme.secondary
                        )
                    }
                }

                AnimatedVisibility(visible = showFindBar) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .background(MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.45f))
                            .padding(horizontal = 10.dp, vertical = 6.dp),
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
                                            MaterialTheme.colorScheme.surface,
                                            RoundedCornerShape(10.dp)
                                        )
                                        .padding(horizontal = 10.dp, vertical = 8.dp)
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
                                .testTag("browser_find_input")
                        )
                        Spacer(modifier = Modifier.width(8.dp))
                        Text(
                            text = if (findQuery.isBlank()) "0/0" else "${browserState.findActiveMatchIndex}/${browserState.findTotalMatches}",
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                        IconButton(onClick = { sessionManager.findNext(false) }, modifier = Modifier.size(32.dp)) {
                            Icon(Icons.Rounded.KeyboardArrowUp, contentDescription = "Previous match", modifier = Modifier.size(18.dp))
                        }
                        IconButton(onClick = { sessionManager.findNext(true) }, modifier = Modifier.size(32.dp)) {
                            Icon(Icons.Rounded.KeyboardArrowDown, contentDescription = "Next match", modifier = Modifier.size(18.dp))
                        }
                        IconButton(
                            onClick = {
                                showFindBar = false
                                findQuery = ""
                                sessionManager.clearFindInPage()
                            },
                            modifier = Modifier.size(32.dp)
                        ) {
                            Icon(Icons.Rounded.Close, contentDescription = "Close find", modifier = Modifier.size(16.dp))
                        }
                    }
                }

                AnimatedVisibility(visible = browserState.isLoading) {
                    LinearProgressIndicator(
                        progress = { (browserState.progress / 100f).coerceIn(0.05f, 1f) },
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(2.5.dp)
                    )
                }

                browserState.sslErrorMessage?.let { sslMsg ->
                    Surface(
                        color = MaterialTheme.colorScheme.errorContainer,
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Row(
                            modifier = Modifier.padding(horizontal = 12.dp, vertical = 8.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Icon(
                                imageVector = Icons.Rounded.Security,
                                contentDescription = null,
                                tint = MaterialTheme.colorScheme.onErrorContainer,
                                modifier = Modifier.size(18.dp)
                            )
                            Spacer(modifier = Modifier.width(8.dp))
                            Text(
                                text = sslMsg,
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onErrorContainer,
                                maxLines = 2,
                                overflow = TextOverflow.Ellipsis,
                                modifier = Modifier.weight(1f)
                            )
                            IconButton(
                                onClick = { sessionManager.dismissSslBanner() },
                                modifier = Modifier.size(28.dp)
                            ) {
                                Icon(
                                    imageVector = Icons.Rounded.Close,
                                    contentDescription = "Dismiss",
                                    modifier = Modifier.size(16.dp)
                                )
                            }
                        }
                    }
                }
            }
        }

        // Shared WebView Viewport
        SharedWebViewContainer(
            sessionManager = sessionManager,
            modifier = Modifier.weight(1f)
        )

        // Bottom Browser Toolbar
        Surface(
            color = MaterialTheme.colorScheme.surface,
            tonalElevation = 3.dp
        ) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 12.dp, vertical = 4.dp),
                horizontalArrangement = Arrangement.SpaceEvenly,
                verticalAlignment = Alignment.CenterVertically
            ) {
                IconButton(
                    onClick = { sessionManager.goBack() },
                    enabled = browserState.canGoBack,
                    modifier = Modifier.testTag("browser_back_button")
                ) {
                    Icon(
                        imageVector = Icons.AutoMirrored.Rounded.ArrowBack,
                        contentDescription = stringResource(R.string.cd_back)
                    )
                }
                IconButton(
                    onClick = { sessionManager.goForward() },
                    enabled = browserState.canGoForward,
                    modifier = Modifier.testTag("browser_forward_button")
                ) {
                    Icon(
                        imageVector = Icons.AutoMirrored.Rounded.ArrowForward,
                        contentDescription = stringResource(R.string.cd_forward)
                    )
                }
                IconButton(
                    onClick = { sessionManager.reloadOrStop() },
                    modifier = Modifier.testTag("browser_reload_button")
                ) {
                    Icon(
                        imageVector = if (browserState.isLoading) Icons.Rounded.Close else Icons.Rounded.Refresh,
                        contentDescription = stringResource(R.string.cd_reload)
                    )
                }
                BookmarkToggleButton(
                    isBookmarked = isBookmarked,
                    browserRepository = browserRepository,
                    title = browserState.pageTitle,
                    url = browserState.currentUrl
                )
                IconButton(
                    onClick = {
                        showFindBar = !showFindBar
                        if (!showFindBar) {
                            findQuery = ""
                            sessionManager.clearFindInPage()
                        }
                    },
                    modifier = Modifier.testTag("browser_find_button")
                ) {
                    Icon(
                        imageVector = Icons.Rounded.FindInPage,
                        contentDescription = stringResource(R.string.find_in_page_hint),
                        tint = if (showFindBar) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
                IconButton(
                    onClick = { sessionManager.toggleDesktopModeForSession() },
                    modifier = Modifier.testTag("browser_desktop_button")
                ) {
                    Icon(
                        imageVector = Icons.Rounded.DesktopWindows,
                        contentDescription = stringResource(R.string.cd_desktop_mode),
                        tint = if (browserState.desktopModeOverride == true) {
                            MaterialTheme.colorScheme.primary
                        } else {
                            MaterialTheme.colorScheme.onSurfaceVariant
                        }
                    )
                }
            }
        }
    }

    // Download Consent Dialog
    browserState.pendingDownload?.let { dl ->
        AlertDialog(
            onDismissRequest = { sessionManager.dismissDownload() },
            title = { Text(stringResource(R.string.download_confirm_title)) },
            text = { Text(stringResource(R.string.download_confirm_message, dl.fileName)) },
            confirmButton = {
                Button(onClick = { sessionManager.confirmDownload(dl) }) {
                    Text(stringResource(R.string.download_action))
                }
            },
            dismissButton = {
                TextButton(onClick = { sessionManager.dismissDownload() }) {
                    Text(stringResource(R.string.cancel_action))
                }
            }
        )
    }

    // External App Link Dialog
    browserState.pendingExternalLink?.let { link ->
        AlertDialog(
            onDismissRequest = { sessionManager.dismissExternalLink() },
            title = { Text(stringResource(R.string.external_link_title)) },
            text = { Text(stringResource(R.string.external_link_message, link.displayLabel)) },
            confirmButton = {
                Button(onClick = { sessionManager.confirmExternalLink(link) }) {
                    Text(stringResource(R.string.open_action))
                }
            },
            dismissButton = {
                TextButton(onClick = { sessionManager.dismissExternalLink() }) {
                    Text(stringResource(R.string.cancel_action))
                }
            }
        )
    }

    // Website Permission Request Dialog
    browserState.pendingWebPermission?.let { perm ->
        AlertDialog(
            onDismissRequest = { sessionManager.resolveWebPermission(false) },
            title = { Text(perm.origin) },
            text = { Text(perm.description) },
            confirmButton = {
                Button(onClick = { sessionManager.resolveWebPermission(true) }) {
                    Text("Allow")
                }
            },
            dismissButton = {
                TextButton(onClick = { sessionManager.resolveWebPermission(false) }) {
                    Text("Deny")
                }
            }
        )
    }
}

@Composable
private fun BookmarkToggleButton(
    isBookmarked: Boolean,
    browserRepository: BrowserRepository,
    title: String,
    url: String
) {
    val scope = androidx.compose.runtime.rememberCoroutineScope()
    IconButton(
        onClick = {
            scope.launch {
                browserRepository.toggleBookmark(title, url)
            }
        },
        modifier = Modifier.testTag("browser_bookmark_button")
    ) {
        Icon(
            imageVector = if (isBookmarked) Icons.Rounded.Bookmark else Icons.Rounded.BookmarkBorder,
            contentDescription = stringResource(R.string.cd_bookmark),
            tint = if (isBookmarked) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurfaceVariant
        )
    }
}
