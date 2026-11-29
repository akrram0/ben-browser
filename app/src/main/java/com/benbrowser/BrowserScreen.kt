package com.benbrowser

import android.view.View
import android.view.ViewGroup
import androidx.activity.compose.BackHandler
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.viewinterop.AndroidView
import androidx.compose.ui.zIndex
import androidx.core.view.ViewCompat
import androidx.core.view.WindowInsetsCompat
import androidx.core.view.doOnLayout
import androidx.lifecycle.viewmodel.compose.viewModel
import com.benbrowser.ui.BrowserViewModel
import com.benbrowser.ui.components.BookmarksSheet
import com.benbrowser.ui.components.M3BottomBar
import com.benbrowser.ui.components.M3MenuSheet
import com.benbrowser.ui.components.M3SearchOverlay
import com.benbrowser.ui.components.M3SettingsSheet
import com.benbrowser.ui.components.M3StartPage
import com.benbrowser.ui.components.M3TabsSheet
import org.mozilla.geckoview.GeckoSession
import org.mozilla.geckoview.GeckoView

@Composable
fun BrowserScreen(
    viewModel: BrowserViewModel = viewModel()
) {
    val context = LocalContext.current
    val state by viewModel.state.collectAsState()
    val activeSession by viewModel.activeSession.collectAsState()
    val isBarHidden by viewModel.isBarHidden.collectAsState()
    val uBlockStatus by viewModel.uBlockStatus.collectAsState()
    val updateInfo by viewModel.updateState.collectAsState()

    var geckoViewInstance by remember { mutableStateOf<GeckoView?>(null) }

    LaunchedEffect(Unit) {
        viewModel.initializeEngine(context)
    }

    val activeTab = state.activeTab
    val canvasColor = MaterialTheme.colorScheme.background.toArgb()

    // Dispatch a queued URL only once the GeckoView is laid out and has a live surface.
    // Loading while the view is hidden is what caused the black page (GeckoView bug 1554309).
    LaunchedEffect(activeTab.id, activeTab.pendingUrl, activeSession, geckoViewInstance) {
        val pending = activeTab.pendingUrl ?: return@LaunchedEffect
        val view = geckoViewInstance ?: return@LaunchedEffect
        if (activeSession == null) return@LaunchedEffect
        view.coverUntilFirstPaint(canvasColor)
        view.doOnLayout {
            if (viewModel.state.value.tabs.any { it.id == activeTab.id && it.pendingUrl == pending }) {
                viewModel.consumePendingUrl(activeTab.id)
            }
        }
    }

    // Handle Android system Back navigation smoothly
    BackHandler(
        enabled = state.isSearchOverlayOpen ||
            !activeTab.isStartPage ||
            activeTab.canGoBack
    ) {
        when {
            state.isSearchOverlayOpen -> viewModel.setSearchOverlayOpen(false)
            !activeTab.isStartPage -> viewModel.goBack()
        }
    }

    Surface(
        modifier = Modifier.fillMaxSize(),
        color = MaterialTheme.colorScheme.background
    ) {
        Box(modifier = Modifier.fillMaxSize()) {
            // 1. Direct Hardware Scanout GeckoView Layer (SurfaceView = 120 FPS APZ scrolling)
            val currentSession = activeSession
            if (currentSession != null) {
                AndroidView(
                    factory = { ctx ->
                        GeckoView(ctx).apply {
                            layoutParams = ViewGroup.LayoutParams(
                                ViewGroup.LayoutParams.MATCH_PARENT,
                                ViewGroup.LayoutParams.MATCH_PARENT
                            )
                            setViewBackend(GeckoView.BACKEND_SURFACE_VIEW)
                            // Keep the render surface alive at all times. Hiding the view
                            // (GONE/INVISIBLE) destroys the SurfaceView surface and GeckoView
                            // then fails to paint the next document -> black page.
                            visibility = View.VISIBLE
                            setBackgroundColor(canvasColor)
                            coverUntilFirstPaint(canvasColor)

                            ViewCompat.setOnApplyWindowInsetsListener(this) { v, insets ->
                                if (v.hasFocus()) {
                                    ViewCompat.onApplyWindowInsets(v, insets)
                                } else {
                                    WindowInsetsCompat.CONSUMED
                                }
                            }

                            setSession(currentSession)
                            tag = currentSession
                            geckoViewInstance = this
                        }
                    },
                    update = { view ->
                        if (geckoViewInstance != view) {
                            geckoViewInstance = view
                        }
                        if (view.visibility != View.VISIBLE) {
                            view.visibility = View.VISIBLE
                        }
                        val attached = view.tag as? GeckoSession
                        if (attached !== currentSession) {
                            if (attached != null) {
                                try {
                                    view.releaseSession()
                                } catch (_: Throwable) {}
                            }
                            view.setSession(currentSession)
                            view.tag = currentSession
                            view.coverUntilFirstPaint(canvasColor)
                        }
                    },
                    modifier = Modifier.fillMaxSize()
                )
            }

            // 2. Material 3 Start Page
            AnimatedVisibility(
                visible = activeTab.isStartPage,
                enter = fadeIn(tween(140, easing = FastOutSlowInEasing)),
                exit = fadeOut(tween(100, easing = FastOutSlowInEasing)),
                modifier = Modifier
                    .fillMaxSize()
                    .zIndex(1f)
            ) {
                M3StartPage(
                    bookmarks = state.bookmarks,
                    searchEngine = state.searchEngine,
                    uBlockStatus = uBlockStatus,
                    isUpdateAvailable = updateInfo.isAvailable,
                    engineError = state.engineError,
                    onSelectBookmark = { url -> viewModel.loadUrl(url) },
                    onOpenSearch = { viewModel.setSearchOverlayOpen(true) },
                    onOpenSettings = { viewModel.setShowSettingsSheet(true) },
                    onOpenUBlock = { viewModel.openUBlockDashboard() }
                )
            }

            // 3. Docked Material 3 Bottom Address & Navigation Bar
            M3BottomBar(
                activeTab = activeTab,
                tabCount = state.tabs.size,
                uBlockStatus = uBlockStatus,
                isBarHidden = isBarHidden,
                onOpenSearch = { viewModel.setSearchOverlayOpen(true) },
                onBack = { viewModel.goBack() },
                onReloadOrStop = { viewModel.reloadOrStop() },
                onOpenTabs = { viewModel.setShowTabsSheet(true) },
                onOpenMenu = { viewModel.setShowMenuSheet(true) },
                onOpenShield = { viewModel.setShowMenuSheet(true) },
                modifier = Modifier
                    .align(Alignment.BottomCenter)
                    .zIndex(2f)
            )

            // 4. Full-Screen Material 3 Search Overlay
            AnimatedVisibility(
                visible = state.isSearchOverlayOpen,
                enter = fadeIn(tween(120)),
                exit = fadeOut(tween(100)),
                modifier = Modifier
                    .fillMaxSize()
                    .zIndex(3f)
            ) {
                M3SearchOverlay(
                    initialUrl = activeTab.currentUrl,
                    isStartPage = activeTab.isStartPage,
                    searchEngine = state.searchEngine,
                    bookmarks = state.bookmarks,
                    onSubmit = { query -> viewModel.loadUrl(query) },
                    onDismiss = { viewModel.setSearchOverlayOpen(false) }
                )
            }
        }
    }

    if (state.showMenuSheet) {
        M3MenuSheet(
            state = state,
            uBlockStatus = uBlockStatus,
            onForward = { viewModel.goForward() },
            onReloadOrStop = { viewModel.reloadOrStop() },
            onHome = { viewModel.openStartPage() },
            onShare = { viewModel.shareCurrentUrl(context) },
            onToggleBookmark = { viewModel.toggleBookmark() },
            onToggleDesktopMode = { viewModel.toggleDesktopMode() },
            onToggleUBlock = { enabled -> viewModel.setUBlockEnabled(enabled) },
            onOpenUBlockDashboard = { viewModel.openUBlockDashboard() },
            onOpenBookmarks = { viewModel.setShowBookmarksSheet(true) },
            onOpenSettings = { viewModel.setShowSettingsSheet(true) },
            onDismiss = { viewModel.setShowMenuSheet(false) }
        )
    }

    if (state.showTabsSheet) {
        M3TabsSheet(
            tabs = state.tabs,
            activeTabId = state.activeTabId,
            onSelectTab = { id -> viewModel.selectTab(id) },
            onCloseTab = { id -> viewModel.closeTab(id) },
            onNewTab = { viewModel.createNewTab() },
            onDismiss = { viewModel.setShowTabsSheet(false) }
        )
    }

    if (state.showBookmarksSheet) {
        BookmarksSheet(
            bookmarks = state.bookmarks,
            isCurrentBookmarked = state.isCurrentBookmarked,
            currentUrl = activeTab.currentUrl,
            onToggleBookmark = { viewModel.toggleBookmark() },
            onOpenStartPage = { viewModel.openStartPage() },
            onSelectBookmark = { url -> viewModel.loadUrl(url) },
            onDeleteBookmark = { id -> viewModel.removeBookmark(id) },
            onDismiss = { viewModel.setShowBookmarksSheet(false) }
        )
    }

    if (state.showSettingsSheet) {
        M3SettingsSheet(
            state = state,
            uBlockStatus = uBlockStatus,
            updateInfo = updateInfo,
            onSelectThemeMode = { mode -> viewModel.setThemeMode(mode) },
            onToggleDynamicColor = { enabled -> viewModel.setDynamicColor(enabled) },
            onSelectSearchEngine = { engine -> viewModel.setSearchEngine(engine) },
            onToggleUBlock = { enabled -> viewModel.setUBlockEnabled(enabled) },
            onOpenUBlockDashboard = { viewModel.openUBlockDashboard() },
            onToggleStrictEtp = { enabled -> viewModel.setStrictEtp(enabled) },
            onSelectCookiePolicy = { policy -> viewModel.setCookiePolicy(policy) },
            onToggleHttpsOnly = { enabled -> viewModel.setHttpsOnlyMode(enabled) },
            onSelectDoHMode = { mode -> viewModel.setDoHMode(mode) },
            onToggleHideBarOnScroll = { enabled -> viewModel.setHideBarOnScroll(enabled) },
            onAddBookmark = { title, url -> viewModel.addCustomBookmark(title, url) },
            onResetBookmarks = { viewModel.resetDefaultBookmarks() },
            onCheckForUpdates = { viewModel.checkForUpdates() },
            onDownloadUpdate = { viewModel.startUpdateDownload() },
            onInstallUpdate = { viewModel.installDownloadedUpdate() },
            onDismiss = { viewModel.setShowSettingsSheet(false) }
        )
    }
}
