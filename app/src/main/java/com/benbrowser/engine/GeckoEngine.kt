package com.benbrowser.engine

import android.content.Context
import android.util.Log
import com.benbrowser.theme.ThemeMode
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import org.mozilla.geckoview.ContentBlocking
import org.mozilla.geckoview.GeckoRuntime
import org.mozilla.geckoview.GeckoRuntimeSettings
import org.mozilla.geckoview.GeckoSession
import org.mozilla.geckoview.GeckoSessionSettings
import org.mozilla.geckoview.WebExtension
import org.mozilla.geckoview.WebExtensionController

data class UBlockStatus(
    val isInstalled: Boolean = false,
    val isEnabled: Boolean = true,
    val version: String = "",
    val dashboardUrl: String? = null,
    val error: String? = null
)

object GeckoEngine {
    const val UBLOCK_ID = "uBlock0@raymondhill.net"
    private const val UBLOCK_ASSET_URI = "resource://android/assets/extensions/ublock/"

    @Volatile
    private var runtime: GeckoRuntime? = null
    private var uBlockExtension: WebExtension? = null

    private val _uBlockStatus = MutableStateFlow(UBlockStatus())
    val uBlockStatus: StateFlow<UBlockStatus> = _uBlockStatus.asStateFlow()

    fun getOrCreateRuntime(
        context: Context,
        themeMode: ThemeMode,
        uBlockEnabled: Boolean,
        strictEtp: Boolean
    ): GeckoRuntime {
        val existing = runtime
        if (existing != null) return existing

        val blockingSettings = buildBlockingSettings(strictEtp)
        val created = GeckoRuntime.create(
            context.applicationContext,
            GeckoRuntimeSettings.Builder()
                .javaScriptEnabled(true)
                .preferredColorScheme(toGeckoColorScheme(themeMode))
                .contentBlocking(blockingSettings)
                .doubleTapZoomingEnabled(false)
                .inputAutoZoomEnabled(false)
                .forceUserScalableEnabled(true)
                .automaticFontSizeAdjustment(false)
                .globalPrivacyControlEnabled(true)
                .build()
        )
        runtime = created
        ensureUBlockOrigin(created, uBlockEnabled)
        return created
    }

    fun createSession(
        runtime: GeckoRuntime,
        desktopMode: Boolean = false,
        strictEtp: Boolean = true
    ): GeckoSession {
        val settings = GeckoSessionSettings.Builder()
            .useTrackingProtection(strictEtp)
            .userAgentMode(
                if (desktopMode) GeckoSessionSettings.USER_AGENT_MODE_DESKTOP
                else GeckoSessionSettings.USER_AGENT_MODE_MOBILE
            )
            .build()
        return GeckoSession(settings).apply {
            open(runtime)
        }
    }

    fun setThemeMode(themeMode: ThemeMode) {
        try {
            runtime?.settings?.preferredColorScheme = toGeckoColorScheme(themeMode)
        } catch (t: Throwable) {
            Log.w("GeckoEngine", "Unable to update color scheme", t)
        }
    }

    fun setStrictEtp(strict: Boolean) {
        try {
            val currentRuntime = runtime ?: return
            currentRuntime.settings.contentBlocking.setAntiTracking(
                if (strict) ContentBlocking.AntiTracking.DEFAULT or ContentBlocking.AntiTracking.STP
                else ContentBlocking.AntiTracking.NONE
            )
        } catch (t: Throwable) {
            Log.w("GeckoEngine", "Unable to update content blocking", t)
        }
    }

    /** Applies one of [ContentBlocking.CookieBehavior] constants at runtime level. */
    fun setCookieBehavior(behavior: Int) {
        try {
            runtime?.settings?.contentBlocking?.setCookieBehavior(behavior)
        } catch (t: Throwable) {
            Log.w("GeckoEngine", "Unable to update cookie policy", t)
        }
    }

    /** HTTPS-Only mode: [GeckoRuntimeSettings.ALLOW_ALL] or [GeckoRuntimeSettings.HTTPS_ONLY]. */
    fun setHttpsOnly(enabled: Boolean) {
        try {
            runtime?.settings?.setAllowInsecureConnections(
                if (enabled) GeckoRuntimeSettings.HTTPS_ONLY else GeckoRuntimeSettings.ALLOW_ALL
            )
        } catch (t: Throwable) {
            Log.w("GeckoEngine", "Unable to update HTTPS-only mode", t)
        }
    }

    /** DNS over HTTPS: one of the [GeckoRuntimeSettings.TRR_MODE_OFF] / TRR_MODE_FIRST / TRR_MODE_ONLY constants. */
    fun setDohMode(trrMode: Int) {
        try {
            runtime?.settings?.setTrustedRecursiveResolverMode(trrMode)
        } catch (t: Throwable) {
            Log.w("GeckoEngine", "Unable to update DNS over HTTPS", t)
        }
    }

    fun setUBlockEnabled(enabled: Boolean) {
        val rt = runtime
        val ext = uBlockExtension
        if (rt == null || ext == null) {
            _uBlockStatus.value = _uBlockStatus.value.copy(isEnabled = enabled)
            if (rt != null) ensureUBlockOrigin(rt, enabled)
            return
        }

        val controller = rt.webExtensionController
        val result = if (enabled) {
            controller.enable(ext, WebExtensionController.EnableSource.USER)
        } else {
            controller.disable(ext, WebExtensionController.EnableSource.USER)
        }

        result.accept(
            { updated ->
                if (updated != null) uBlockExtension = updated
                _uBlockStatus.value = _uBlockStatus.value.copy(
                    isInstalled = true,
                    isEnabled = enabled,
                    error = null
                )
            },
            { error ->
                Log.e("GeckoEngine", "Failed toggling uBlock Origin", error)
                _uBlockStatus.value = _uBlockStatus.value.copy(error = error?.message)
            }
        )
    }

    private fun ensureUBlockOrigin(rt: GeckoRuntime, desiredEnabled: Boolean) {
        rt.webExtensionController
            .ensureBuiltIn(UBLOCK_ASSET_URI, UBLOCK_ID)
            .accept(
                { ext ->
                    if (ext != null) {
                        uBlockExtension = ext
                        val optionsUrl = ext.metaData.optionsPageUrl
                        val version = ext.metaData.version
                        if (!desiredEnabled) {
                            rt.webExtensionController.disable(ext, WebExtensionController.EnableSource.USER)
                        } else {
                            rt.webExtensionController.enable(ext, WebExtensionController.EnableSource.USER)
                        }
                        _uBlockStatus.value = UBlockStatus(
                            isInstalled = true,
                            isEnabled = desiredEnabled,
                            version = version,
                            dashboardUrl = optionsUrl
                        )
                        Log.i("GeckoEngine", "uBlock Origin ready: v$version ($optionsUrl)")
                    }
                },
                { error ->
                    Log.e("GeckoEngine", "Failed to load built-in uBlock Origin", error)
                    _uBlockStatus.value = UBlockStatus(
                        isInstalled = false,
                        isEnabled = desiredEnabled,
                        error = error?.message ?: "uBlock Origin failed to load"
                    )
                }
            )
    }

    private fun buildBlockingSettings(strict: Boolean): ContentBlocking.Settings {
        return ContentBlocking.Settings.Builder()
            .antiTracking(
                if (strict) ContentBlocking.AntiTracking.DEFAULT or ContentBlocking.AntiTracking.STP
                else ContentBlocking.AntiTracking.NONE
            )
            .safeBrowsing(ContentBlocking.SafeBrowsing.DEFAULT)
            .cookieBehavior(
                if (strict) ContentBlocking.CookieBehavior.ACCEPT_FIRST_PARTY_AND_ISOLATE_OTHERS
                else ContentBlocking.CookieBehavior.ACCEPT_NON_TRACKERS
            )
            .build()
    }

    private fun toGeckoColorScheme(themeMode: ThemeMode): Int = when (themeMode) {
        ThemeMode.SYSTEM -> GeckoRuntimeSettings.COLOR_SCHEME_SYSTEM
        ThemeMode.DARK -> GeckoRuntimeSettings.COLOR_SCHEME_DARK
        ThemeMode.LIGHT -> GeckoRuntimeSettings.COLOR_SCHEME_LIGHT
    }
}
