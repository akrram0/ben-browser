package com.benbrowser.ui

import com.benbrowser.data.Bookmark
import com.benbrowser.data.BookmarkRepository
import com.benbrowser.theme.ThemeMode
import java.util.UUID

data class BrowserTab(
    val id: String = UUID.randomUUID().toString(),
    val title: String = "New Tab",
    val currentUrl: String = "",
    val pendingUrl: String? = null,
    val displayUrl: String = "",
    val isStartPage: Boolean = true,
    val isLoading: Boolean = false,
    val progress: Float = 0f,
    val canGoBack: Boolean = false,
    val canGoForward: Boolean = false,
    val isDesktopMode: Boolean = false
)

data class BrowserState(
    val tabs: List<BrowserTab> = listOf(BrowserTab()),
    val activeTabId: String = tabs.first().id,
    val isSearchOverlayOpen: Boolean = false,
    val showMenuSheet: Boolean = false,
    val showTabsSheet: Boolean = false,
    val showBookmarksSheet: Boolean = false,
    val showSettingsSheet: Boolean = false,
    val isCurrentBookmarked: Boolean = false,
    val searchEngine: String = BookmarkRepository.ENGINE_DUCKDUCKGO,
    val themeMode: ThemeMode = ThemeMode.SYSTEM,
    val dynamicColor: Boolean = true,
    val strictEtp: Boolean = true,
    val hideBarOnScroll: Boolean = true,
    val cookiePolicy: BookmarkRepository.CookiePolicy = BookmarkRepository.CookiePolicy.BLOCK_THIRD_PARTY,
    val httpsOnlyMode: Boolean = false,
    val dohMode: BookmarkRepository.DoHMode = BookmarkRepository.DoHMode.OFF,
    val bookmarks: List<Bookmark> = emptyList(),
    val engineError: String? = null
) {
    val activeTab: BrowserTab
        get() = tabs.find { it.id == activeTabId } ?: tabs.first()
}
