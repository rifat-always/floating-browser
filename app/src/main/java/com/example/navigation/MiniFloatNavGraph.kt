package com.example.navigation

import android.Manifest
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.BookmarkBorder
import androidx.compose.material.icons.outlined.History
import androidx.compose.material.icons.outlined.Home
import androidx.compose.material.icons.outlined.Settings
import androidx.compose.material.icons.rounded.Bookmark
import androidx.compose.material.icons.rounded.History
import androidx.compose.material.icons.rounded.Home
import androidx.compose.material.icons.rounded.Settings
import androidx.compose.material3.Icon
import androidx.compose.material3.NavigationBar
import androidx.compose.material3.NavigationBarItem
import androidx.compose.material3.NavigationRail
import androidx.compose.material3.NavigationRailItem
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.navigation.NavGraph.Companion.findStartDestination
import androidx.navigation.compose.NavHost
import androidx.navigation.compose.composable
import androidx.navigation.compose.currentBackStackEntryAsState
import androidx.navigation.compose.rememberNavController
import com.example.MiniFloatApplication
import com.example.R
import com.example.permissions.OverlayPermissionRationaleDialog
import com.example.permissions.PermissionHelper
import com.example.ui.MainViewModel
import com.example.ui.screens.AboutScreen
import com.example.ui.screens.BookmarksScreen
import com.example.ui.screens.DashboardScreen
import com.example.ui.screens.HistoryScreen
import com.example.ui.screens.InAppBrowserScreen
import com.example.ui.screens.SettingsScreen
import kotlinx.coroutines.launch

private enum class PendingOverlayType {
    WINDOW,
    BUBBLE
}

private data class PendingOverlayRequest(
    val type: PendingOverlayType,
    val url: String?
)

private data class NavTabItem(
    val route: String,
    val labelRes: Int,
    val selectedIcon: ImageVector,
    val unselectedIcon: ImageVector,
    val testTag: String
)

private val mainTabs = listOf(
    NavTabItem(Routes.ROUTE_DASHBOARD, R.string.nav_dashboard, Icons.Rounded.Home, Icons.Outlined.Home, "nav_dashboard"),
    NavTabItem(Routes.ROUTE_BOOKMARKS, R.string.nav_bookmarks, Icons.Rounded.Bookmark, Icons.Outlined.BookmarkBorder, "nav_bookmarks"),
    NavTabItem(Routes.ROUTE_HISTORY, R.string.nav_history, Icons.Rounded.History, Icons.Outlined.History, "nav_history"),
    NavTabItem(Routes.ROUTE_SETTINGS, R.string.nav_settings, Icons.Rounded.Settings, Icons.Outlined.Settings, "nav_settings")
)

@Composable
fun MiniFloatApp(viewModel: MainViewModel) {
    val context = LocalContext.current
    val app = context.applicationContext as MiniFloatApplication
    val lifecycleOwner = LocalLifecycleOwner.current
    val navController = rememberNavController()
    val snackbarHostState = remember { SnackbarHostState() }
    val coroutineScope = rememberCoroutineScope()

    val settings by viewModel.settings.collectAsStateWithLifecycle()
    val bookmarks by viewModel.bookmarks.collectAsStateWithLifecycle()
    val recentQuickSites by viewModel.recentQuickSites.collectAsStateWithLifecycle()
    val filteredHistory by viewModel.filteredHistory.collectAsStateWithLifecycle()
    val historySearchQuery by viewModel.historySearchQuery.collectAsStateWithLifecycle()
    val browserState by viewModel.browserState.collectAsStateWithLifecycle()
    val overlayMode by viewModel.overlayMode.collectAsStateWithLifecycle()
    val hasOverlayPermission by viewModel.hasOverlayPermission.collectAsStateWithLifecycle()

    var showOverlayRationale by remember { mutableStateOf(false) }
    var pendingOverlayRequest by remember { mutableStateOf<PendingOverlayRequest?>(null) }

    val deniedOverlayMessage = stringResource(R.string.overlay_permission_denied)
    val historyClearedMsg = stringResource(R.string.history_cleared)
    val cacheClearedMsg = stringResource(R.string.cache_cleared)

    val notificationPermissionLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.RequestPermission()
    ) { _ ->
        pendingOverlayRequest?.let { req ->
            pendingOverlayRequest = null
            if (PermissionHelper.canDrawOverlays(context)) {
                when (req.type) {
                    PendingOverlayType.WINDOW -> viewModel.launchFloatingWindow(req.url)
                    PendingOverlayType.BUBBLE -> viewModel.launchBubbleMode(req.url)
                }
            }
        }
    }

    val overlayPermissionLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.StartActivityForResult()
    ) {
        viewModel.refreshPermissions()
        val granted = PermissionHelper.canDrawOverlays(context)
        if (granted) {
            if (PermissionHelper.needsNotificationRuntimeRequest() &&
                !PermissionHelper.hasNotificationPermission(context)
            ) {
                notificationPermissionLauncher.launch(Manifest.permission.POST_NOTIFICATIONS)
            } else {
                pendingOverlayRequest?.let { req ->
                    pendingOverlayRequest = null
                    when (req.type) {
                        PendingOverlayType.WINDOW -> viewModel.launchFloatingWindow(req.url)
                        PendingOverlayType.BUBBLE -> viewModel.launchBubbleMode(req.url)
                    }
                }
            }
        } else {
            pendingOverlayRequest = null
            coroutineScope.launch {
                snackbarHostState.showSnackbar(deniedOverlayMessage)
            }
        }
    }

    DisposableEffect(lifecycleOwner) {
        val observer = LifecycleEventObserver { _, event ->
            if (event == Lifecycle.Event.ON_RESUME) {
                viewModel.refreshPermissions()
            }
        }
        lifecycleOwner.lifecycle.addObserver(observer)
        onDispose { lifecycleOwner.lifecycle.removeObserver(observer) }
    }

    fun requestOverlayLaunch(type: PendingOverlayType, url: String?) {
        val cleanUrl = url?.takeIf { it.isNotBlank() }
        if (PermissionHelper.canDrawOverlays(context)) {
            if (PermissionHelper.needsNotificationRuntimeRequest() &&
                !PermissionHelper.hasNotificationPermission(context)
            ) {
                pendingOverlayRequest = PendingOverlayRequest(type, cleanUrl)
                notificationPermissionLauncher.launch(Manifest.permission.POST_NOTIFICATIONS)
            } else {
                when (type) {
                    PendingOverlayType.WINDOW -> viewModel.launchFloatingWindow(cleanUrl)
                    PendingOverlayType.BUBBLE -> viewModel.launchBubbleMode(cleanUrl)
                }
            }
        } else {
            pendingOverlayRequest = PendingOverlayRequest(type, cleanUrl)
            showOverlayRationale = true
        }
    }

    val navBackStackEntry by navController.currentBackStackEntryAsState()
    val currentRoute = navBackStackEntry?.destination?.route ?: Routes.ROUTE_DASHBOARD
    val showTopLevelChrome = currentRoute in mainTabs.map { it.route }

    BoxWithConstraints(modifier = Modifier.fillMaxSize()) {
        val useNavRail = maxWidth >= 600.dp

        Scaffold(
            snackbarHost = { SnackbarHost(hostState = snackbarHostState) },
            contentWindowInsets = if (showTopLevelChrome) WindowInsets.safeDrawing else WindowInsets(0),
            bottomBar = {
                if (showTopLevelChrome && !useNavRail) {
                    NavigationBar {
                        mainTabs.forEach { tab ->
                            val selected = currentRoute == tab.route
                            NavigationBarItem(
                                selected = selected,
                                onClick = {
                                    navController.navigate(tab.route) {
                                        popUpTo(navController.graph.findStartDestination().id) {
                                            saveState = true
                                        }
                                        launchSingleTop = true
                                        restoreState = true
                                    }
                                },
                                icon = {
                                    Icon(
                                        imageVector = if (selected) tab.selectedIcon else tab.unselectedIcon,
                                        contentDescription = stringResource(tab.labelRes)
                                    )
                                },
                                label = { Text(stringResource(tab.labelRes)) },
                                modifier = Modifier.testTag(tab.testTag)
                            )
                        }
                    }
                }
            }
        ) { innerPadding ->
            Row(
                modifier = Modifier
                    .fillMaxSize()
                    .padding(innerPadding)
            ) {
                if (showTopLevelChrome && useNavRail) {
                    NavigationRail {
                        mainTabs.forEach { tab ->
                            val selected = currentRoute == tab.route
                            NavigationRailItem(
                                selected = selected,
                                onClick = {
                                    navController.navigate(tab.route) {
                                        popUpTo(navController.graph.findStartDestination().id) {
                                            saveState = true
                                        }
                                        launchSingleTop = true
                                        restoreState = true
                                    }
                                },
                                icon = {
                                    Icon(
                                        imageVector = if (selected) tab.selectedIcon else tab.unselectedIcon,
                                        contentDescription = stringResource(tab.labelRes)
                                    )
                                },
                                label = { Text(stringResource(tab.labelRes)) },
                                modifier = Modifier.testTag(tab.testTag)
                            )
                        }
                    }
                }

                NavHost(
                    navController = navController,
                    startDestination = Routes.ROUTE_DASHBOARD,
                    modifier = Modifier.weight(1f)
                ) {
                    composable(Routes.ROUTE_DASHBOARD) {
                        DashboardScreen(
                            searchEngine = settings.searchEngine,
                            browserState = browserState,
                            overlayMode = overlayMode,
                            hasOverlayPermission = hasOverlayPermission,
                            recentSites = recentQuickSites,
                            bookmarks = bookmarks,
                            onOpenInApp = { input ->
                                viewModel.openInAppBrowser(input)
                                navController.navigate(Routes.ROUTE_BROWSER) {
                                    launchSingleTop = true
                                }
                            },
                            onLaunchFloatingWindow = { input ->
                                requestOverlayLaunch(PendingOverlayType.WINDOW, input)
                            },
                            onLaunchBubbleMode = { input ->
                                requestOverlayLaunch(PendingOverlayType.BUBBLE, input)
                            },
                            onUnpinOverlay = { viewModel.unpinOverlayWindow() },
                            onCloseOverlay = { viewModel.closeOverlay() },
                            onNavigateToBookmarks = {
                                navController.navigate(Routes.ROUTE_BOOKMARKS) { launchSingleTop = true }
                            },
                            onNavigateToHistory = {
                                navController.navigate(Routes.ROUTE_HISTORY) { launchSingleTop = true }
                            },
                            onNavigateToSettings = {
                                navController.navigate(Routes.ROUTE_SETTINGS) { launchSingleTop = true }
                            }
                        )
                    }

                    composable(Routes.ROUTE_BROWSER) {
                        InAppBrowserScreen(
                            sessionManager = viewModel.sessionManager,
                            browserRepository = app.browserRepository,
                            onPopOutFloatingWindow = {
                                requestOverlayLaunch(PendingOverlayType.WINDOW, null)
                            },
                            onMinimizeToBubble = {
                                requestOverlayLaunch(PendingOverlayType.BUBBLE, null)
                            },
                            onNavigateBackToDashboard = {
                                navController.popBackStack(Routes.ROUTE_DASHBOARD, inclusive = false)
                            }
                        )
                    }

                    composable(Routes.ROUTE_BOOKMARKS) {
                        BookmarksScreen(
                            bookmarks = bookmarks,
                            searchEngine = settings.searchEngine,
                            onOpenUrl = { url ->
                                viewModel.openInAppBrowser(url)
                                navController.navigate(Routes.ROUTE_BROWSER) { launchSingleTop = true }
                            },
                            onOpenInFloatingWindow = { url ->
                                requestOverlayLaunch(PendingOverlayType.WINDOW, url)
                            },
                            onAddBookmark = { title, url -> viewModel.addBookmark(title, url) },
                            onRemoveBookmark = { id -> viewModel.removeBookmark(id) }
                        )
                    }

                    composable(Routes.ROUTE_HISTORY) {
                        HistoryScreen(
                            historyItems = filteredHistory,
                            searchQuery = historySearchQuery,
                            onSearchQueryChange = viewModel::updateHistorySearch,
                            onOpenUrl = { url ->
                                viewModel.openInAppBrowser(url)
                                navController.navigate(Routes.ROUTE_BROWSER) { launchSingleTop = true }
                            },
                            onOpenInFloatingWindow = { url ->
                                requestOverlayLaunch(PendingOverlayType.WINDOW, url)
                            },
                            onDeleteItem = viewModel::deleteHistoryItem,
                            onClearHistory = {
                                viewModel.clearHistory()
                                coroutineScope.launch { snackbarHostState.showSnackbar(historyClearedMsg) }
                            },
                            onClearCache = {
                                viewModel.clearCache()
                                coroutineScope.launch { snackbarHostState.showSnackbar(cacheClearedMsg) }
                            }
                        )
                    }

                    composable(Routes.ROUTE_SETTINGS) {
                        SettingsScreen(
                            settings = settings,
                            hasOverlayPermission = hasOverlayPermission,
                            onSetThemeMode = viewModel::setThemeMode,
                            onSetSearchEngine = viewModel::setSearchEngine,
                            onSetWindowSizePreset = viewModel::setWindowSizePreset,
                            onSetBubbleSizePreset = viewModel::setBubbleSizePreset,
                            onSetJavaScriptEnabled = viewModel::setJavaScriptEnabled,
                            onSetDesktopMode = viewModel::setDesktopMode,
                            onSetSafeBrowsingEnabled = viewModel::setSafeBrowsingEnabled,
                            onSetDataSaverNoImages = viewModel::setDataSaverNoImages,
                            onSetTrackerBlockingEnabled = viewModel::setTrackerBlockingEnabled,
                            onSetWindowOpacity = viewModel::setWindowOpacity,
                            onSetTextZoomPercent = viewModel::setTextZoomPercent,
                            onRequestOverlayPermission = {
                                overlayPermissionLauncher.launch(
                                    PermissionHelper.buildOverlayPermissionIntent(context)
                                )
                            },
                            onClearBrowsingData = {
                                viewModel.clearAllBrowsingData()
                                coroutineScope.launch {
                                    snackbarHostState.showSnackbar("Cleared history, cache, and cookies")
                                }
                            },
                            onNavigateToAbout = {
                                navController.navigate(Routes.ROUTE_ABOUT) { launchSingleTop = true }
                            }
                        )
                    }

                    composable(Routes.ROUTE_ABOUT) {
                        AboutScreen(
                            onBack = { navController.popBackStack() }
                        )
                    }
                }
            }
        }
    }

    if (showOverlayRationale) {
        OverlayPermissionRationaleDialog(
            onGrantClick = {
                showOverlayRationale = false
                overlayPermissionLauncher.launch(
                    PermissionHelper.buildOverlayPermissionIntent(context)
                )
            },
            onDismiss = {
                showOverlayRationale = false
                pendingOverlayRequest = null
                coroutineScope.launch {
                    snackbarHostState.showSnackbar(deniedOverlayMessage)
                }
            }
        )
    }
}
