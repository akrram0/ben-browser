package com.benbrowser.ui

import android.app.Application
import android.content.Context
import android.content.Intent
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import com.benbrowser.data.AppUpdater
import com.benbrowser.data.BookmarkRepository
import com.benbrowser.data.UpdateInfo
import com.benbrowser.engine.GeckoEngine
import com.benbrowser.engine.UBlockStatus
import com.benbrowser.theme.ThemeMode
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import org.mozilla.geckoview.GeckoResult
import org.mozilla.geckoview.GeckoRuntime
import org.mozilla.geckoview.GeckoSession
import org.mozilla.geckoview.GeckoSessionSettings
import java.net.URI
import java.net.URLEncoder
import kotlin.math.abs

class BrowserViewModel(application: Application) : AndroidViewModel(application) {
    private val repository = BookmarkRepository(application)
    private val appUpdater = AppUpdater(application)

    val updateState: StateFlow<UpdateInfo> = appUpdater.updateState
    val uBlockStatus: StateFlow<UBlockStatus> = GeckoEngine.uBlockStatus

    private val sessions = mutableMapOf<String, GeckoSession>()
    private var geckoRuntime: GeckoRuntime? = null

    private val initialTab = BrowserTab()
    private val _state = MutableStateFlow(
        BrowserState(
            tabs = listOf(initialTab),
            activeTabId = initialTab.id,
            searchEngine = repository.getSearchEngine(),
            themeMode = repository.getThemeMode(),
            dynamicColor = repository.isDynamicColorEnabled(),
            strictEtp = repository.isStrictEtpEnabled(),
            hideBarOnScroll = repository.isHideBarOnScroll(),
            cookiePolicy = repository.getCookiePolicy(),
            httpsOnlyMode = repository.isHttpsOnlyMode(),
            dohMode = repository.getDoHMode(),
            bookmarks = repository.getBookmarks()
        )
    )
    val state: StateFlow<BrowserState> = _state.asStateFlow()

    // Isolated scroll visibility state so scrolling never triggers full-screen recompositions
    private val _isBarHidden = MutableStateFlow(false)
    val isBarHidden: StateFlow<Boolean> = _isBarHidden.asStateFlow()

    private val _activeSession = MutableStateFlow<GeckoSession?>(null)
    val activeSession: StateFlow<GeckoSession?> = _activeSession.asStateFlow()

    init {
        viewModelScope.launch {
            delay(2500)
            appUpdater.checkForUpdates()
        }
    }

    fun initializeEngine(context: Context) {
        if (geckoRuntime != null) return
        try {
            val cur = _state.value
            val runtime = GeckoEngine.getOrCreateRuntime(
                context = context,
                themeMode = cur.themeMode,
                uBlockEnabled = repository.isUBlockEnabled(),
                strictEtp = cur.strictEtp
            )
            geckoRuntime = runtime
            // Runtime is a process-wide singleton; re-apply persisted privacy settings
            // on every engine init so they survive process restarts.
            GeckoEngine.setCookieBehavior(cur.cookiePolicy.geckoBehavior)
            GeckoEngine.setHttpsOnly(cur.httpsOnlyMode)
            GeckoEngine.setDohMode(cur.dohMode.trrMode)
            ensureSessionForTab(cur.activeTabId)
        } catch (t: Throwable) {
            _state.update { it.copy(engineError = t.message ?: "Failed to initialize GeckoView") }
        }
    }

    private fun ensureSessionForTab(tabId: String): GeckoSession? {
        val rt = geckoRuntime ?: return null
        val existing = sessions[tabId]
        if (existing != null) {
            if (!existing.isOpen) existing.open(rt)
            if (_state.value.activeTabId == tabId) _activeSession.value = existing
            return existing
        }

        val tab = _state.value.tabs.find { it.id == tabId }
        val session = GeckoEngine.createSession(
            runtime = rt,
            desktopMode = tab?.isDesktopMode ?: false,
            strictEtp = _state.value.strictEtp
        )
        attachDelegates(tabId, session, rt)
        sessions[tabId] = session
        if (_state.value.activeTabId == tabId) {
            _activeSession.value = session
        }
        return session
    }

    private fun attachDelegates(tabId: String, session: GeckoSession, runtime: GeckoRuntime) {
        session.navigationDelegate = object : GeckoSession.NavigationDelegate {
            override fun onLocationChange(
                session: GeckoSession,
                url: String?,
                perms: MutableList<GeckoSession.PermissionDelegate.ContentPermission>,
                hasUserGesture: Boolean
            ) {
                val validUrl = url.orEmpty()
                if (validUrl.isBlank() || validUrl == "about:blank") return
                updateTab(tabId) { tab ->
                    if (tab.isStartPage) tab
                    else tab.copy(
                        currentUrl = validUrl,
                        displayUrl = extractDisplayHost(validUrl)
                    )
                }
                if (_state.value.activeTabId == tabId) {
                    _state.update { it.copy(isCurrentBookmarked = repository.isBookmarked(validUrl)) }
                }
            }

            override fun onCanGoBack(session: GeckoSession, canGoBack: Boolean) {
                updateTab(tabId) { it.copy(canGoBack = canGoBack) }
            }

            override fun onCanGoForward(session: GeckoSession, canGoForward: Boolean) {
                updateTab(tabId) { it.copy(canGoForward = canGoForward) }
            }

            override fun onNewSession(session: GeckoSession, uri: String): GeckoResult<GeckoSession>? {
                // Open target=_blank links smoothly in a new tab or current tab
                loadUrlInNewTab(uri)
                return null
            }
        }

        session.progressDelegate = object : GeckoSession.ProgressDelegate {
            override fun onPageStart(session: GeckoSession, url: String) {
                if (url.isBlank() || url == "about:blank") return
                _isBarHidden.value = false
                updateTab(tabId) { tab ->
                    if (tab.isStartPage) tab
                    else tab.copy(
                        currentUrl = url,
                        displayUrl = extractDisplayHost(url),
                        isLoading = true,
                        progress = 0.1f
                    )
                }
            }

            override fun onProgressChange(session: GeckoSession, progress: Int) {
                val next = progress / 100f
                updateTab(tabId) { tab ->
                    if (tab.isStartPage) tab
                    else if (progress < 100 && abs(next - tab.progress) < 0.05f) tab
                    else tab.copy(progress = next, isLoading = progress < 100)
                }
            }

            override fun onPageStop(session: GeckoSession, success: Boolean) {
                updateTab(tabId) { tab ->
                    if (tab.isStartPage) tab
                    else tab.copy(isLoading = false, progress = 1f)
                }
            }
        }

        session.contentDelegate = object : GeckoSession.ContentDelegate {
            override fun onTitleChange(session: GeckoSession, title: String?) {
                val clean = title.orEmpty().trim()
                if (clean.isBlank() || clean == "about:blank") return
                updateTab(tabId) { tab ->
                    if (tab.title == clean) tab else tab.copy(title = clean)
                }
            }

            override fun onCrash(session: GeckoSession) {
                try {
                    session.open(runtime)
                    session.reload()
                } catch (_: Throwable) {}
            }

            override fun onKill(session: GeckoSession) {
                try {
                    session.open(runtime)
                    session.reload()
                } catch (_: Throwable) {}
            }
        }

        var lastScrollY = 0
        var scrollAccum = 0
        session.scrollDelegate = object : GeckoSession.ScrollDelegate {
            override fun onScrollChanged(session: GeckoSession, scrollX: Int, scrollY: Int) {
                if (!_state.value.hideBarOnScroll) return
                val dy = scrollY - lastScrollY
                lastScrollY = scrollY
                if ((dy > 0 && scrollAccum < 0) || (dy < 0 && scrollAccum > 0)) {
                    scrollAccum = 0
                }
                scrollAccum += dy

                if (scrollY < 48) {
                    scrollAccum = 0
                    setBarHidden(false)
                } else if (scrollAccum > 130 && scrollY > 160) {
                    scrollAccum = 0
                    setBarHidden(true)
                } else if (scrollAccum < -80) {
                    scrollAccum = 0
                    setBarHidden(false)
                }
            }
        }
    }

    fun setBarHidden(hidden: Boolean) {
        val cur = _state.value
        val tab = cur.activeTab
        val target = if (tab.isStartPage || cur.isSearchOverlayOpen || !cur.hideBarOnScroll) false else hidden
        if (_isBarHidden.value != target) {
            _isBarHidden.value = target
        }
    }

    fun loadUrl(input: String) {
        val trimmed = input.trim()
        if (trimmed.isBlank()) return
        val resolved = resolveUrl(trimmed, _state.value.searchEngine)
        val tabId = _state.value.activeTabId
        _isBarHidden.value = false

        ensureSessionForTab(tabId)
        updateTab(tabId) {
            it.copy(
                currentUrl = resolved,
                pendingUrl = resolved,
                displayUrl = extractDisplayHost(resolved),
                title = extractDisplayHost(resolved),
                isStartPage = false,
                isLoading = true,
                progress = 0.1f
            )
        }
        _state.update {
            it.copy(
                isSearchOverlayOpen = false,
                showMenuSheet = false,
                showBookmarksSheet = false,
                showTabsSheet = false,
                isCurrentBookmarked = repository.isBookmarked(resolved)
            )
        }
    }

    fun consumePendingUrl(tabId: String) {
        val pending = _state.value.tabs.find { it.id == tabId }?.pendingUrl ?: return
        val session = ensureSessionForTab(tabId) ?: return
        updateTab(tabId) { it.copy(pendingUrl = null) }
        session.loadUri(pending)
    }

    fun loadUrlInNewTab(input: String) {
        val resolved = resolveUrl(input.trim(), _state.value.searchEngine)
        val newTab = BrowserTab(
            title = extractDisplayHost(resolved),
            currentUrl = resolved,
            pendingUrl = resolved,
            displayUrl = extractDisplayHost(resolved),
            isStartPage = false,
            isLoading = true,
            progress = 0.1f
        )
        _isBarHidden.value = false
        _state.update {
            it.copy(
                tabs = it.tabs + newTab,
                activeTabId = newTab.id,
                isSearchOverlayOpen = false,
                showTabsSheet = false,
                showMenuSheet = false,
                isCurrentBookmarked = repository.isBookmarked(resolved)
            )
        }
        ensureSessionForTab(newTab.id)
    }

    fun createNewTab() {
        val newTab = BrowserTab()
        _isBarHidden.value = false
        _state.update {
            it.copy(
                tabs = it.tabs + newTab,
                activeTabId = newTab.id,
                isSearchOverlayOpen = false,
                showTabsSheet = false,
                showMenuSheet = false,
                isCurrentBookmarked = false
            )
        }
        ensureSessionForTab(newTab.id)
    }

    fun selectTab(tabId: String) {
        val tab = _state.value.tabs.find { it.id == tabId } ?: return
        _isBarHidden.value = false
        _state.update {
            it.copy(
                activeTabId = tabId,
                showTabsSheet = false,
                isCurrentBookmarked = repository.isBookmarked(tab.currentUrl)
            )
        }
        ensureSessionForTab(tabId)
    }

    fun closeTab(tabId: String) {
        val currentTabs = _state.value.tabs
        sessions.remove(tabId)?.let { session ->
            try {
                session.scrollDelegate = null
                if (session.isOpen) session.close()
            } catch (_: Throwable) {}
        }

        if (currentTabs.size <= 1) {
            val freshTab = BrowserTab()
            _isBarHidden.value = false
            _state.update {
                it.copy(
                    tabs = listOf(freshTab),
                    activeTabId = freshTab.id,
                    showTabsSheet = false,
                    isCurrentBookmarked = false
                )
            }
            ensureSessionForTab(freshTab.id)
            return
        }

        val index = currentTabs.indexOfFirst { it.id == tabId }
        val remaining = currentTabs.filterNot { it.id == tabId }
        val nextActive = if (_state.value.activeTabId == tabId) {
            remaining[index.coerceAtMost(remaining.lastIndex)]
        } else {
            remaining.find { it.id == _state.value.activeTabId } ?: remaining.first()
        }

        _state.update {
            it.copy(
                tabs = remaining,
                activeTabId = nextActive.id,
                isCurrentBookmarked = repository.isBookmarked(nextActive.currentUrl)
            )
        }
        ensureSessionForTab(nextActive.id)
    }

    fun openStartPage() {
        val tabId = _state.value.activeTabId
        _isBarHidden.value = false
        updateTab(tabId) {
            it.copy(
                isStartPage = true,
                title = "New Tab",
                currentUrl = "",
                pendingUrl = null,
                displayUrl = "",
                isLoading = false,
                progress = 0f
            )
        }
        _state.update {
            it.copy(
                isSearchOverlayOpen = false,
                showMenuSheet = false,
                bookmarks = repository.getBookmarks(),
                isCurrentBookmarked = false
            )
        }
    }

    fun goBack() {
        val tab = _state.value.activeTab
        if (tab.canGoBack && !tab.isStartPage) {
            try {
                sessions[tab.id]?.goBack()
            } catch (_: Throwable) {}
        } else if (!tab.isStartPage) {
            openStartPage()
        }
    }

    fun goForward() {
        val tab = _state.value.activeTab
        if (tab.canGoForward && !tab.isStartPage) {
            try {
                sessions[tab.id]?.goForward()
            } catch (_: Throwable) {}
        }
        setShowMenuSheet(false)
    }

    fun reloadOrStop() {
        val tab = _state.value.activeTab
        val session = sessions[tab.id] ?: return
        try {
            if (tab.isLoading) session.stop() else session.reload()
        } catch (_: Throwable) {}
        setShowMenuSheet(false)
    }

    fun toggleDesktopMode() {
        val tab = _state.value.activeTab
        val nextMode = !tab.isDesktopMode
        updateTab(tab.id) { it.copy(isDesktopMode = nextMode) }
        sessions[tab.id]?.let { session ->
            session.settings.userAgentMode = if (nextMode) {
                GeckoSessionSettings.USER_AGENT_MODE_DESKTOP
            } else {
                GeckoSessionSettings.USER_AGENT_MODE_MOBILE
            }
            if (!tab.isStartPage) session.reload()
        }
        setShowMenuSheet(false)
    }

    fun openUBlockDashboard() {
        val url = uBlockStatus.value.dashboardUrl
        setShowMenuSheet(false)
        setShowSettingsSheet(false)
        if (!url.isNullOrBlank()) {
            loadUrlInNewTab(url)
        }
    }

    fun setUBlockEnabled(enabled: Boolean) {
        repository.setUBlockEnabled(enabled)
        GeckoEngine.setUBlockEnabled(enabled)
    }

    fun setStrictEtp(enabled: Boolean) {
        repository.setStrictEtpEnabled(enabled)
        GeckoEngine.setStrictEtp(enabled)
        // Anti-tracking no longer owns the cookie behavior; keep the user's choice.
        GeckoEngine.setCookieBehavior(_state.value.cookiePolicy.geckoBehavior)
        sessions.values.forEach { session ->
            try {
                session.settings.useTrackingProtection = enabled
            } catch (_: Throwable) {}
        }
        _state.update { it.copy(strictEtp = enabled) }
    }

    fun setCookiePolicy(policy: BookmarkRepository.CookiePolicy) {
        repository.setCookiePolicy(policy)
        GeckoEngine.setCookieBehavior(policy.geckoBehavior)
        _state.update { it.copy(cookiePolicy = policy) }
    }

    fun setHttpsOnlyMode(enabled: Boolean) {
        repository.setHttpsOnlyMode(enabled)
        GeckoEngine.setHttpsOnly(enabled)
        _state.update { it.copy(httpsOnlyMode = enabled) }
    }

    fun setDoHMode(mode: BookmarkRepository.DoHMode) {
        repository.setDoHMode(mode)
        GeckoEngine.setDohMode(mode.trrMode)
        _state.update { it.copy(dohMode = mode) }
    }

    fun setThemeMode(mode: ThemeMode) {
        repository.setThemeMode(mode)
        GeckoEngine.setThemeMode(mode)
        _state.update { it.copy(themeMode = mode) }
    }

    fun setDynamicColor(enabled: Boolean) {
        repository.setDynamicColorEnabled(enabled)
        _state.update { it.copy(dynamicColor = enabled) }
    }

    fun setHideBarOnScroll(enabled: Boolean) {
        repository.setHideBarOnScroll(enabled)
        if (!enabled) _isBarHidden.value = false
        _state.update { it.copy(hideBarOnScroll = enabled) }
    }

    fun setSearchEngine(engine: String) {
        repository.setSearchEngine(engine)
        _state.update { it.copy(searchEngine = engine) }
    }

    fun shareCurrentUrl(context: Context) {
        val url = _state.value.activeTab.currentUrl
        if (url.isBlank()) return
        val shareIntent = Intent(Intent.ACTION_SEND).apply {
            type = "text/plain"
            putExtra(Intent.EXTRA_TEXT, url)
            putExtra(Intent.EXTRA_SUBJECT, _state.value.activeTab.title)
        }
        context.startActivity(Intent.createChooser(shareIntent, "Share link"))
        setShowMenuSheet(false)
    }

    fun toggleBookmark() {
        val tab = _state.value.activeTab
        val url = tab.currentUrl
        if (url.isBlank() || tab.isStartPage) return
        val clean = url.trimEnd('/')
        val existing = repository.getBookmarks().find {
            it.url.trimEnd('/').equals(clean, ignoreCase = true)
        }
        if (existing != null) {
            repository.removeBookmark(existing.id)
        } else {
            repository.addBookmark(tab.title.ifBlank { extractDisplayHost(url) }, url)
        }
        _state.update {
            it.copy(
                isCurrentBookmarked = repository.isBookmarked(url),
                bookmarks = repository.getBookmarks()
            )
        }
    }

    fun addCustomBookmark(title: String, url: String) {
        if (url.isBlank()) return
        repository.addBookmark(title, url)
        val curUrl = _state.value.activeTab.currentUrl
        _state.update {
            it.copy(
                isCurrentBookmarked = repository.isBookmarked(curUrl),
                bookmarks = repository.getBookmarks()
            )
        }
    }

    fun removeBookmark(id: String) {
        repository.removeBookmark(id)
        val curUrl = _state.value.activeTab.currentUrl
        _state.update {
            it.copy(
                isCurrentBookmarked = repository.isBookmarked(curUrl),
                bookmarks = repository.getBookmarks()
            )
        }
    }

    fun resetDefaultBookmarks() {
        val defaults = repository.resetDefaultBookmarks()
        val curUrl = _state.value.activeTab.currentUrl
        _state.update {
            it.copy(
                isCurrentBookmarked = repository.isBookmarked(curUrl),
                bookmarks = defaults
            )
        }
    }

    fun setSearchOverlayOpen(open: Boolean) {
        if (open) _isBarHidden.value = false
        _state.update { it.copy(isSearchOverlayOpen = open) }
    }

    fun setShowMenuSheet(show: Boolean) {
        _state.update { it.copy(showMenuSheet = show) }
    }

    fun setShowTabsSheet(show: Boolean) {
        _state.update { it.copy(showTabsSheet = show) }
    }

    fun setShowBookmarksSheet(show: Boolean) {
        _state.update {
            it.copy(
                showBookmarksSheet = show,
                bookmarks = if (show) repository.getBookmarks() else it.bookmarks
            )
        }
    }

    fun setShowSettingsSheet(show: Boolean) {
        _state.update { it.copy(showSettingsSheet = show) }
    }

    fun checkForUpdates() {
        viewModelScope.launch { appUpdater.checkForUpdates() }
    }

    fun startUpdateDownload() {
        appUpdater.startDownloadAndInstall()
    }

    fun installDownloadedUpdate() {
        appUpdater.promptInstall()
    }

    private fun updateTab(tabId: String, transform: (BrowserTab) -> BrowserTab) {
        _state.update { cur ->
            val updated = cur.tabs.map { if (it.id == tabId) transform(it) else it }
            cur.copy(tabs = updated)
        }
    }

    private fun resolveUrl(input: String, engine: String): String = when {
        input.startsWith("http://", ignoreCase = true) ||
            input.startsWith("https://", ignoreCase = true) ||
            input.startsWith("moz-extension://", ignoreCase = true) -> input
        input.contains(".") && !input.contains(" ") -> "https://$input"
        else -> {
            val encoded = URLEncoder.encode(input, "UTF-8")
            when (engine) {
                BookmarkRepository.ENGINE_GOOGLE -> "https://www.google.com/search?q=$encoded"
                BookmarkRepository.ENGINE_BRAVE -> "https://search.brave.com/search?q=$encoded"
                else -> "https://duckduckgo.com/?q=$encoded"
            }
        }
    }

    private fun extractDisplayHost(url: String): String {
        if (url.startsWith("moz-extension://", ignoreCase = true)) {
            return "uBlock Origin"
        }
        return try {
            URI(url).host?.removePrefix("www.")?.removePrefix("m.") ?: url
        } catch (_: Exception) {
            url
        }
    }

    override fun onCleared() {
        super.onCleared()
        sessions.values.forEach { session ->
            try {
                session.scrollDelegate = null
                if (session.isOpen) session.close()
            } catch (_: Throwable) {}
        }
        sessions.clear()
    }
}
