package com.benbrowser.data

import android.content.Context
import android.content.SharedPreferences
import com.benbrowser.theme.ThemeMode
import org.json.JSONArray
import org.json.JSONObject
import org.mozilla.geckoview.ContentBlocking
import org.mozilla.geckoview.GeckoRuntimeSettings
import java.net.URI
import java.util.UUID

class BookmarkRepository(context: Context) {
    private val prefs: SharedPreferences =
        context.getSharedPreferences("ben_browser_prefs", Context.MODE_PRIVATE)

    companion object {
        private const val KEY_BOOKMARKS = "ben_bookmarks_v4"
        private const val KEY_SEARCH_ENGINE = "default_search_engine"
        private const val KEY_THEME_MODE = "theme_mode"
        private const val KEY_DYNAMIC_COLOR = "dynamic_color"
        private const val KEY_UBLOCK_ENABLED = "ublock_enabled"
        private const val KEY_STRICT_ETP = "strict_etp_enabled"
        private const val KEY_HIDE_BAR_ON_SCROLL = "hide_bar_on_scroll"
        private const val KEY_COOKIE_POLICY = "cookie_policy"
        private const val KEY_HTTPS_ONLY = "https_only_mode"
        private const val KEY_DOH_MODE = "doh_mode"

        const val ENGINE_DUCKDUCKGO = "DuckDuckGo"
        const val ENGINE_BRAVE = "Brave"
        const val ENGINE_GOOGLE = "Google"

        val DEFAULT_FAVORITES = listOf(
            Bookmark("fav_ddg", "DuckDuckGo", "https://duckduckgo.com"),
            Bookmark("fav_github", "GitHub", "https://github.com"),
            Bookmark("fav_youtube", "YouTube", "https://m.youtube.com"),
            Bookmark("fav_wiki", "Wikipedia", "https://www.wikipedia.org"),
            Bookmark("fav_hn", "Hacker News", "https://news.ycombinator.com"),
            Bookmark("fav_reddit", "Reddit", "https://www.reddit.com"),
            Bookmark("fav_google", "Google", "https://www.google.com"),
            Bookmark("fav_archive", "Internet Archive", "https://archive.org")
        )
    }

    fun getSearchEngine(): String =
        prefs.getString(KEY_SEARCH_ENGINE, ENGINE_DUCKDUCKGO) ?: ENGINE_DUCKDUCKGO

    fun setSearchEngine(engine: String) {
        prefs.edit().putString(KEY_SEARCH_ENGINE, engine).apply()
    }

    fun getThemeMode(): ThemeMode {
        val raw = prefs.getString(KEY_THEME_MODE, ThemeMode.SYSTEM.name)
        return ThemeMode.entries.find { it.name == raw } ?: ThemeMode.SYSTEM
    }

    fun setThemeMode(mode: ThemeMode) {
        prefs.edit().putString(KEY_THEME_MODE, mode.name).apply()
    }

    fun isDynamicColorEnabled(): Boolean = prefs.getBoolean(KEY_DYNAMIC_COLOR, true)

    fun setDynamicColorEnabled(enabled: Boolean) {
        prefs.edit().putBoolean(KEY_DYNAMIC_COLOR, enabled).apply()
    }

    fun isUBlockEnabled(): Boolean = prefs.getBoolean(KEY_UBLOCK_ENABLED, true)

    fun setUBlockEnabled(enabled: Boolean) {
        prefs.edit().putBoolean(KEY_UBLOCK_ENABLED, enabled).apply()
    }

    fun isStrictEtpEnabled(): Boolean = prefs.getBoolean(KEY_STRICT_ETP, true)

    fun setStrictEtpEnabled(enabled: Boolean) {
        prefs.edit().putBoolean(KEY_STRICT_ETP, enabled).apply()
    }

    fun isHideBarOnScroll(): Boolean = prefs.getBoolean(KEY_HIDE_BAR_ON_SCROLL, true)

    fun setHideBarOnScroll(enabled: Boolean) {
        prefs.edit().putBoolean(KEY_HIDE_BAR_ON_SCROLL, enabled).apply()
    }

    fun getCookiePolicy(): CookiePolicy {
        val raw = prefs.getString(KEY_COOKIE_POLICY, CookiePolicy.BLOCK_THIRD_PARTY.name)
        return CookiePolicy.values().find { it.name == raw } ?: CookiePolicy.BLOCK_THIRD_PARTY
    }

    fun setCookiePolicy(policy: CookiePolicy) {
        prefs.edit().putString(KEY_COOKIE_POLICY, policy.name).apply()
    }

    fun isHttpsOnlyMode(): Boolean = prefs.getBoolean(KEY_HTTPS_ONLY, false)

    fun setHttpsOnlyMode(enabled: Boolean) {
        prefs.edit().putBoolean(KEY_HTTPS_ONLY, enabled).apply()
    }

    fun getDoHMode(): DoHMode {
        val raw = prefs.getString(KEY_DOH_MODE, DoHMode.OFF.name)
        return DoHMode.values().find { it.name == raw } ?: DoHMode.OFF
    }

    fun setDoHMode(mode: DoHMode) {
        prefs.edit().putString(KEY_DOH_MODE, mode.name).apply()
    }

    fun getBookmarks(): List<Bookmark> {
        val jsonString = prefs.getString(KEY_BOOKMARKS, null)
        if (jsonString == null) {
            saveBookmarks(DEFAULT_FAVORITES)
            return DEFAULT_FAVORITES
        }
        return try {
            val array = JSONArray(jsonString)
            List(array.length()) { i ->
                val obj = array.getJSONObject(i)
                Bookmark(
                    id = obj.getString("id"),
                    title = obj.getString("title"),
                    url = obj.getString("url"),
                    timestamp = obj.optLong("timestamp", 0L)
                )
            }
        } catch (_: Exception) {
            DEFAULT_FAVORITES
        }
    }

    fun addBookmark(title: String, url: String): Bookmark {
        val normalizedUrl = if (url.startsWith("http://", true) || url.startsWith("https://", true)) {
            url.trim()
        } else {
            "https://${url.trim()}"
        }
        val current = getBookmarks().toMutableList()
        val existing = current.find { it.url.trimEnd('/').equals(normalizedUrl.trimEnd('/'), ignoreCase = true) }
        if (existing != null) return existing

        val newBookmark = Bookmark(
            id = UUID.randomUUID().toString(),
            title = title.trim().ifBlank { extractDomain(normalizedUrl) },
            url = normalizedUrl
        )
        current.add(0, newBookmark)
        saveBookmarks(current)
        return newBookmark
    }

    fun resetDefaultBookmarks(): List<Bookmark> {
        saveBookmarks(DEFAULT_FAVORITES)
        return DEFAULT_FAVORITES
    }

    fun removeBookmark(id: String) {
        val current = getBookmarks().filterNot { it.id == id }
        saveBookmarks(current)
    }

    fun isBookmarked(url: String): Boolean {
        if (url.isBlank()) return false
        val clean = url.trimEnd('/')
        return getBookmarks().any { it.url.trimEnd('/').equals(clean, ignoreCase = true) }
    }

    private fun saveBookmarks(bookmarks: List<Bookmark>) {
        val array = JSONArray()
        for (b in bookmarks) {
            array.put(
                JSONObject()
                    .put("id", b.id)
                    .put("title", b.title)
                    .put("url", b.url)
                    .put("timestamp", b.timestamp)
            )
        }
        prefs.edit().putString(KEY_BOOKMARKS, array.toString()).apply()
    }

    private fun extractDomain(url: String): String = try {
        URI(url).host?.removePrefix("www.")?.removePrefix("m.") ?: url
    } catch (_: Exception) {
        url
    }

    enum class CookiePolicy(val label: String, val geckoBehavior: Int) {
        ALLOW_ALL("Allow all", ContentBlocking.CookieBehavior.ACCEPT_ALL),
        BLOCK_THIRD_PARTY("Block third-party", ContentBlocking.CookieBehavior.ACCEPT_FIRST_PARTY),
        BLOCK_ALL("Block all", ContentBlocking.CookieBehavior.ACCEPT_NONE),
        BLOCK_THIRD_PARTY_STRICT(
            "Block 3rd-party + isolate",
            ContentBlocking.CookieBehavior.ACCEPT_FIRST_PARTY_AND_ISOLATE_OTHERS
        )
    }

    enum class DoHMode(val label: String, val trrMode: Int) {
        OFF("Off", GeckoRuntimeSettings.TRR_MODE_OFF),
        FIRST("First (fallback)", GeckoRuntimeSettings.TRR_MODE_FIRST),
        ONLY("Only HTTPS", GeckoRuntimeSettings.TRR_MODE_ONLY)
    }
}
