package com.example.browser

import android.annotation.SuppressLint
import android.app.DownloadManager
import android.content.Context
import android.graphics.Bitmap
import android.graphics.Canvas
import android.net.Uri
import android.net.http.SslError
import android.os.Environment
import android.os.Message
import android.os.SystemClock
import android.view.MotionEvent
import android.view.ViewGroup
import android.webkit.CookieManager
import android.webkit.GeolocationPermissions
import android.webkit.HttpAuthHandler
import android.webkit.JavascriptInterface
import android.webkit.PermissionRequest
import android.webkit.SslErrorHandler
import android.webkit.URLUtil
import android.webkit.ValueCallback
import android.webkit.WebChromeClient
import android.webkit.WebResourceError
import android.webkit.WebResourceRequest
import android.webkit.WebSettings
import android.webkit.WebStorage
import android.webkit.WebView
import android.webkit.WebViewClient
import android.widget.FrameLayout
import androidx.webkit.Profile
import androidx.webkit.ProfileStore
import androidx.webkit.ScriptHandler
import androidx.webkit.UserAgentMetadata
import androidx.webkit.WebSettingsCompat
import androidx.webkit.WebViewCompat
import androidx.webkit.WebViewFeature
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.suspendCancellableCoroutine
import kotlinx.coroutines.withContext
import java.util.concurrent.ConcurrentHashMap
import kotlin.coroutines.resume

data class WebViewCallbacks(
    val onPageStarted: (tabId: String, url: String) -> Unit,
    val onPageFinished: (tabId: String, url: String, canGoBack: Boolean, canGoForward: Boolean) -> Unit,
    val onUrlChanged: (tabId: String, url: String, canGoBack: Boolean, canGoForward: Boolean) -> Unit,
    val onTitleChanged: (tabId: String, title: String) -> Unit,
    val onProgress: (tabId: String, progress: Int) -> Unit,
    val onOpenInNewTab: (browserId: String, url: String) -> Unit,
    val onFileChooser: (callback: ValueCallback<Array<Uri>>, params: WebChromeClient.FileChooserParams) -> Boolean,
    val onProxyHttpAuth: (handler: HttpAuthHandler) -> Boolean,
    val onProxyOrNetworkError: (description: String) -> Unit,
    val onInfoMessage: (message: String) -> Unit,
    val onMultiProfileStatus: (supported: Boolean) -> Unit,
    val onVerifyLocalCaCert: (error: SslError?) -> Boolean = { false },
    val onRequestOtpFromTelegram: () -> Unit = {},
    val onHumanOrErrorDetected: (reason: String) -> Unit = {},
    val onSignupCompletedCandidate: (browserId: String) -> Unit = {}
)

data class BrowserIdentitySnapshot(
    val customUserAgent: String,
    val identitySeed: Long,
    val profileLabel: String = "",
    val phoneProfileId: String = "",
    val desktopModeEnabled: Boolean = false
)

class WebViewHolder(
    val browserId: String,
    val tabId: String,
    val webView: WebView
) {
    var lastLoadedRequestId: Long = -1L
    var lastLoadedUrl: String = ""
    var lastUserAgent: String = ""
    var lastIdentitySeed: Long = -1L
    var lastShieldEnabled: Boolean? = null
    var lastDesktopModeEnabled: Boolean? = null
    var lastTimezone: String = ""
    var lastProfileLabel: String = ""
    var lastPhoneProfileId: String = ""
    var lastGeoKey: String = ""
    var autoSignupEnabled: Boolean = false
    var hasAutoBridgeAttached: Boolean = false
    var isPaused: Boolean = false
    var fingerprintScriptHandler: ScriptHandler? = null
    var desktopViewportScriptHandler: ScriptHandler? = null
    var latestCallbacks: WebViewCallbacks? = null
    var clientsAttached: Boolean = false
    var lastZoomedDesktopUrl: String = ""
}

class WebViewStore(private val appContext: Context) {

    private val holders = LinkedHashMap<String, WebViewHolder>()
    private var activeFocusedKey: String = ""
    private val hostWebViewVersion: String? by lazy {
        runCatching {
            WebViewCompat.getCurrentWebViewPackage(appContext)?.versionName
        }.getOrNull()
    }

    private val ipTimezoneByBrowser = ConcurrentHashMap<String, String>()
    private val ipGeoByBrowser = ConcurrentHashMap<String, PrivacyFingerprintShield.IpGeoOverride>()
    private val localMitmAllowedByBrowser = ConcurrentHashMap<String, Boolean>()

    private fun key(browserId: String, tabId: String) = "$browserId:$tabId"

    fun isMultiProfileSupported(): Boolean =
        WebViewFeature.isFeatureSupported(WebViewFeature.MULTI_PROFILE)

    fun setLocalMitmAllowedForBrowser(browserId: String, allowed: Boolean) {
        if (browserId.isNotBlank()) {
            localMitmAllowedByBrowser[browserId] = allowed
        }
    }

    fun setNetworkGeoMetadata(
        browserId: String,
        timezoneId: String,
        ipGeo: PrivacyFingerprintShield.IpGeoOverride?
    ) {
        if (browserId.isBlank()) return
        val cleanTz = timezoneId.trim()
        if (cleanTz.isBlank()) {
            ipTimezoneByBrowser.remove(browserId)
        } else {
            ipTimezoneByBrowser[browserId] = cleanTz
        }
        if (ipGeo == null) {
            ipGeoByBrowser.remove(browserId)
        } else {
            ipGeoByBrowser[browserId] = ipGeo
        }
    }

    fun getTimezoneForBrowser(browserId: String): String =
        ipTimezoneByBrowser[browserId].orEmpty()

    fun getIpGeoForBrowser(browserId: String): PrivacyFingerprintShield.IpGeoOverride? =
        ipGeoByBrowser[browserId]

    private fun getOrCreateProfile(browserId: String): Profile? {
        if (!isMultiProfileSupported()) return null
        return runCatching {
            ProfileStore.getInstance().getOrCreateProfile("profile_$browserId")
        }.getOrNull()
    }

    @SuppressLint("SetJavaScriptEnabled")
    fun getOrCreateWebView(
        context: Context,
        browserId: String,
        tabId: String,
        customUserAgent: String,
        identitySeed: Long,
        profileLabel: String = "",
        phoneProfileId: String = "",
        privacyShieldEnabled: Boolean,
        autoSignupEnabled: Boolean = false,
        desktopModeEnabled: Boolean = false,
        callbacks: WebViewCallbacks
    ): WebViewHolder {
        val k = key(browserId, tabId)
        val existing = holders[k]
        if (existing != null) {
            val autoChanged = existing.autoSignupEnabled != autoSignupEnabled
            val desktopChanged = existing.lastDesktopModeEnabled != desktopModeEnabled
            existing.autoSignupEnabled = autoSignupEnabled
            existing.latestCallbacks = callbacks
            syncAutoBridgeAttachment(existing, autoSignupEnabled)
            applyIdentityAndShield(existing, customUserAgent, identitySeed, privacyShieldEnabled, profileLabel, phoneProfileId, desktopModeEnabled)
            if (!existing.clientsAttached) {
                attachClients(existing.webView, browserId, tabId, privacyShieldEnabled, callbacks)
                existing.clientsAttached = true
            }
            if ((autoChanged || (desktopChanged && autoSignupEnabled)) && InstagramAutoSignupHelper.isInstagramUrl(existing.webView.url)) {
                val script = if (autoSignupEnabled) {
                    InstagramAutoSignupHelper.buildInstallScript(true, desktopModeEnabled)
                } else {
                    InstagramAutoSignupHelper.buildToggleFlagScript(false, desktopModeEnabled)
                }
                existing.webView.evaluateJavascript(script, null)
            }
            focusWebView(k)
            return existing
        }

        val webView = WebView(context).apply {
            layoutParams = FrameLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT,
                ViewGroup.LayoutParams.MATCH_PARENT
            )
            settings.apply {
                javaScriptEnabled = true
                domStorageEnabled = true
                databaseEnabled = true
                cacheMode = WebSettings.LOAD_DEFAULT
                useWideViewPort = true
                loadWithOverviewMode = true
                setSupportZoom(true)
                builtInZoomControls = true
                displayZoomControls = false
                setSupportMultipleWindows(true)
                javaScriptCanOpenWindowsAutomatically = true
                mixedContentMode = WebSettings.MIXED_CONTENT_COMPATIBILITY_MODE
                mediaPlaybackRequiresUserGesture = false
                allowFileAccess = false
                allowContentAccess = false
                @Suppress("DEPRECATION")
                allowFileAccessFromFileURLs = false
                @Suppress("DEPRECATION")
                allowUniversalAccessFromFileURLs = false
                setGeolocationEnabled(false)
                @Suppress("DEPRECATION")
                saveFormData = false
            }
        }

        val multiProfileSupported = isMultiProfileSupported()
        callbacks.onMultiProfileStatus(multiProfileSupported)
        if (multiProfileSupported) {
            runCatching {
                WebViewCompat.setProfile(webView, "profile_$browserId")
            }
        }

        val cookieManager = getCookieManagerForBrowser(browserId)
        cookieManager.setAcceptCookie(true)
        cookieManager.setAcceptThirdPartyCookies(webView, true)

        val holder = WebViewHolder(browserId, tabId, webView).apply {
            this.autoSignupEnabled = autoSignupEnabled
            this.latestCallbacks = callbacks
        }
        syncAutoBridgeAttachment(holder, autoSignupEnabled)
        applyIdentityAndShield(holder, customUserAgent, identitySeed, privacyShieldEnabled, profileLabel, phoneProfileId, desktopModeEnabled)
        attachClients(webView, browserId, tabId, privacyShieldEnabled, callbacks)
        holder.clientsAttached = true
        holders[k] = holder
        focusWebView(k)
        return holder
    }

    private fun focusWebView(activeKey: String) {
        val activeHolder = holders[activeKey]
        if (activeFocusedKey == activeKey && activeHolder != null && !activeHolder.isPaused) {
            return
        }
        activeFocusedKey = activeKey
        holders.forEach { (k, holder) ->
            if (k == activeKey) {
                if (holder.isPaused) {
                    runCatching { holder.webView.onResume() }
                    holder.isPaused = false
                }
            } else if (!holder.isPaused) {
                runCatching { holder.webView.onPause() }
                holder.isPaused = true
            }
        }
    }

    fun pauseInactiveBrowsers(activeBrowserId: String) {
        if (activeFocusedKey.isNotBlank() && !activeFocusedKey.startsWith("$activeBrowserId:")) {
            activeFocusedKey = ""
        }
        holders.values.forEach { holder ->
            if (holder.browserId != activeBrowserId && !holder.isPaused) {
                runCatching { holder.webView.onPause() }
                holder.isPaused = true
            }
        }
    }

    private fun syncAutoBridgeAttachment(holder: WebViewHolder, enabled: Boolean) {
        if (enabled && !holder.hasAutoBridgeAttached) {
            holder.webView.addJavascriptInterface(BlastAutoJsBridge(appContext, holder), "BlastAutoBridge")
            holder.hasAutoBridgeAttached = true
        } else if (!enabled && holder.hasAutoBridgeAttached) {
            runCatching { holder.webView.removeJavascriptInterface("BlastAutoBridge") }
            holder.hasAutoBridgeAttached = false
        }
    }

    private class BlastAutoJsBridge(
        private val appContext: Context,
        private val holder: WebViewHolder
    ) {
        @JavascriptInterface
        fun getStateJson(): String {
            if (!holder.autoSignupEnabled) {
                return "{\"autoEnabled\":false,\"phase\":\"IDLE\",\"igEmail\":\"\",\"igUser\":\"\",\"igOtp\":\"\",\"igLastFilledOtp\":\"\"}"
            }
            return TelegramAutomationBus.snapshot().toJsonString()
        }

        @JavascriptInterface
        fun requestOtp(): Boolean {
            if (!holder.autoSignupEnabled) return false
            val started = TelegramAutomationBus.requestOtp(appContext)
            if (started) {
                holder.webView.post {
                    holder.latestCallbacks?.onRequestOtpFromTelegram?.invoke()
                }
            }
            return started
        }

        @JavascriptInterface
        fun markOtpFilled(otp: String) {
            if (!holder.autoSignupEnabled) return
            TelegramAutomationBus.markOtpFilled(appContext, otp)
        }

        @JavascriptInterface
        fun onHumanVerificationOrError(reason: String) {
            if (!holder.autoSignupEnabled) return
            holder.webView.post {
                holder.latestCallbacks?.onHumanOrErrorDetected?.invoke(reason)
            }
        }

        @JavascriptInterface
        fun onSignupCompletedCandidate() {
            if (!holder.autoSignupEnabled) return
            holder.webView.post {
                holder.latestCallbacks?.onSignupCompletedCandidate?.invoke(holder.browserId)
            }
        }
    }

    private fun toDesktopUserAgent(ua: String): String {
        val safeUa = ua.ifBlank { PrivacyFingerprintShield.MASKED_DEFAULT_UA }
        val lower = safeUa.lowercase()
        val isAlreadyDesktop = (lower.contains("windows nt") ||
            (lower.contains("macintosh") && !lower.contains("iphone") && !lower.contains("ipad")) ||
            (lower.contains("x11;") && lower.contains("linux") && !lower.contains("android"))) &&
            !lower.contains("mobile")
        if (isAlreadyDesktop) return safeUa

        val isGeckoFirefox = (lower.contains("firefox/") || lower.contains("fxios/")) &&
            lower.contains("gecko/") && !lower.contains("like gecko")
        if (isGeckoFirefox) {
            val fxVer = Regex("(?:Firefox|FxiOS)/([0-9.]+)").find(safeUa)?.groupValues?.getOrNull(1) ?: "136.0"
            return "Mozilla/5.0 (Windows NT 10.0; Win64; x64; rv:$fxVer) Gecko/20100101 Firefox/$fxVer"
        }

        if (lower.contains("iphone") || lower.contains("ipad") || lower.contains("cpu os")) {
            val crios = Regex("CriOS/([0-9.]+)").find(safeUa)?.groupValues?.getOrNull(1)
            if (!crios.isNullOrBlank()) {
                return "Mozilla/5.0 (Macintosh; Intel Mac OS X 10_15_7) AppleWebKit/537.36 (KHTML, like Gecko) Chrome/$crios Safari/537.36"
            }
            val ver = Regex("Version/([0-9.]+)").find(safeUa)?.groupValues?.getOrNull(1) ?: "18.3"
            return "Mozilla/5.0 (Macintosh; Intel Mac OS X 10_15_7) AppleWebKit/605.1.15 (KHTML, like Gecko) Version/$ver Safari/605.1.15"
        }

        val fallbackChrome = hostWebViewVersion?.takeIf { it.isNotBlank() } ?: "134.0.6998.135"
        val chromeVer = Regex("Chrome/([0-9.]+)").find(safeUa)?.groupValues?.getOrNull(1) ?: fallbackChrome
        val edgeVer = Regex("(?:EdgA|Edg)/([0-9.]+)").find(safeUa)?.groupValues?.getOrNull(1)
        val oprVer = Regex("OPR/([0-9.]+)").find(safeUa)?.groupValues?.getOrNull(1)
        val vivVer = Regex("Vivaldi/([0-9.]+)").find(safeUa)?.groupValues?.getOrNull(1)
        val extraToken = when {
            !edgeVer.isNullOrBlank() -> " Edg/$edgeVer"
            !oprVer.isNullOrBlank() -> " OPR/$oprVer"
            !vivVer.isNullOrBlank() -> " Vivaldi/$vivVer"
            else -> ""
        }
        return "Mozilla/5.0 (Windows NT 10.0; Win64; x64) AppleWebKit/537.36 (KHTML, like Gecko) Chrome/$chromeVer Safari/537.36$extraToken"
    }

    private fun buildDesktopViewportScript(): String = """
        (function() {
          if (window.__blastDesktopViewportInstalled) return;
          window.__blastDesktopViewportInstalled = true;
          var TARGET_CONTENT = 'width=980, user-scalable=yes';
          var observedMeta = null;
          var metaAttrObs = null;
          var headObs = null;
          function enforceMeta(meta) {
            if (!meta || meta.tagName !== 'META') return;
            var name = (meta.getAttribute('name') || '').toLowerCase().trim();
            if (name !== 'viewport') return;
            if (meta.getAttribute('content') !== TARGET_CONTENT) {
              meta.setAttribute('content', TARGET_CONTENT);
            }
            if (observedMeta !== meta && typeof MutationObserver === 'function') {
              observedMeta = meta;
              try {
                if (metaAttrObs) metaAttrObs.disconnect();
                metaAttrObs = new MutationObserver(function() {
                  if (meta.getAttribute('content') !== TARGET_CONTENT) {
                    meta.setAttribute('content', TARGET_CONTENT);
                  }
                });
                metaAttrObs.observe(meta, { attributes: true, attributeFilter: ['content'] });
              } catch (e) {}
            }
          }
          function ensureViewport() {
            try {
              var head = document.head || document.getElementsByTagName('head')[0] || document.documentElement;
              if (!head) return;
              var metas = document.querySelectorAll('meta[name="viewport"], meta[name="Viewport"], meta[name="VIEWPORT"]');
              if (!metas || metas.length === 0) {
                var m = document.createElement('meta');
                m.setAttribute('name', 'viewport');
                m.setAttribute('content', TARGET_CONTENT);
                head.appendChild(m);
                enforceMeta(m);
              } else {
                for (var i = 0; i < metas.length; i++) {
                  enforceMeta(metas[i]);
                }
              }
              if (!headObs && typeof MutationObserver === 'function' && document.head) {
                headObs = new MutationObserver(function(mutations) {
                  for (var i = 0; i < mutations.length; i++) {
                    var added = mutations[i].addedNodes;
                    if (!added) continue;
                    for (var j = 0; j < added.length; j++) {
                      var n = added[j];
                      if (n && n.tagName === 'META') enforceMeta(n);
                    }
                  }
                });
                headObs.observe(document.head, { childList: true, subtree: false });
              }
            } catch (e) {}
          }
          ensureViewport();
          if (document.readyState === 'loading') {
            document.addEventListener('DOMContentLoaded', ensureViewport, { once: true });
          }
        })();
    """.trimIndent()

    fun effectiveUserAgentForBrowser(
        customUserAgent: String,
        privacyShieldEnabled: Boolean,
        desktopModeEnabled: Boolean = false
    ): String {
        val baseUa = if (customUserAgent.isNotBlank()) {
            customUserAgent
        } else if (privacyShieldEnabled) {
            BrowserCatalog.syncModernChromiumVersion(PrivacyFingerprintShield.MASKED_DEFAULT_UA, hostWebViewVersion)
        } else {
            PrivacyFingerprintShield.MASKED_DEFAULT_UA
        }
        return if (desktopModeEnabled) toDesktopUserAgent(baseUa) else baseUa
    }

    fun applyIdentityAndShield(
        holder: WebViewHolder,
        customUserAgent: String,
        identitySeed: Long,
        privacyShieldEnabled: Boolean,
        profileLabel: String = "",
        phoneProfileId: String = "",
        desktopModeEnabled: Boolean = false
    ) {
        val targetUa = effectiveUserAgentForBrowser(customUserAgent, privacyShieldEnabled, desktopModeEnabled)

        val settings = holder.webView.settings
        val targetTimezone = ipTimezoneByBrowser[holder.browserId].orEmpty()
        val targetGeo = ipGeoByBrowser[holder.browserId]
        val targetGeoKey = if (targetGeo != null && targetGeo.isForeign) {
            "${targetGeo.countryCode.uppercase()}:${targetGeo.latitude ?: ""}:${targetGeo.longitude ?: ""}"
        } else {
            "BD"
        }
        val uaChanged = holder.lastUserAgent != targetUa
        val seedChanged = holder.lastIdentitySeed != identitySeed
        val shieldChanged = holder.lastShieldEnabled != privacyShieldEnabled
        val desktopChanged = holder.lastDesktopModeEnabled != desktopModeEnabled
        val tzChanged = holder.lastTimezone != targetTimezone
        val geoChanged = holder.lastGeoKey != targetGeoKey
        val profileLabelChanged = holder.lastProfileLabel != profileLabel
        val phoneProfileIdChanged = holder.lastPhoneProfileId != phoneProfileId

        if (uaChanged || seedChanged || shieldChanged || desktopChanged || tzChanged || geoChanged || profileLabelChanged || phoneProfileIdChanged) {
            settings.userAgentString = targetUa
            holder.lastUserAgent = targetUa
            holder.lastIdentitySeed = identitySeed
            holder.lastShieldEnabled = privacyShieldEnabled
            holder.lastDesktopModeEnabled = desktopModeEnabled
            holder.lastTimezone = targetTimezone
            holder.lastGeoKey = targetGeoKey
            holder.lastProfileLabel = profileLabel
            holder.lastPhoneProfileId = phoneProfileId

            settings.textZoom = 100
            settings.useWideViewPort = true
            settings.loadWithOverviewMode = true
            settings.layoutAlgorithm = if (desktopModeEnabled) {
                WebSettings.LayoutAlgorithm.NORMAL
            } else {
                WebSettings.LayoutAlgorithm.TEXT_AUTOSIZING
            }
            if (desktopChanged) {
                holder.webView.setInitialScale(0)
            }
            settings.setGeolocationEnabled(false)
            settings.allowFileAccess = false
            settings.allowContentAccess = false

            if (WebViewFeature.isFeatureSupported(WebViewFeature.REQUESTED_WITH_HEADER_ALLOW_LIST)) {
                runCatching {
                    WebSettingsCompat.setRequestedWithHeaderOriginAllowList(settings, emptySet())
                }
            }

            if (WebViewFeature.isFeatureSupported(WebViewFeature.SAFE_BROWSING_ENABLE)) {
                runCatching {
                    WebSettingsCompat.setSafeBrowsingEnabled(settings, !privacyShieldEnabled)
                }
            }

            if (WebViewFeature.isFeatureSupported(WebViewFeature.USER_AGENT_METADATA)) {
                val spec = PrivacyFingerprintShield.parseUaProfile(targetUa, identitySeed, profileLabel, phoneProfileId)
                val isAppleSafari = spec.platform == "iOS" ||
                    (spec.platform == "macOS" && spec.jsVendor.contains("Apple"))
                val chromeMajorInt = spec.chromeMajorVersion.toIntOrNull() ?: 134
                val suppressClientHints = !privacyShieldEnabled ||
                    spec.isFirefox ||
                    isAppleSafari ||
                    chromeMajorInt < 90
                runCatching {
                    if (suppressClientHints) {
                        WebSettingsCompat.setUserAgentMetadata(settings, UserAgentMetadata.Builder().build())
                    } else {
                        WebSettingsCompat.setUserAgentMetadata(
                            settings,
                            PrivacyFingerprintShield.buildUserAgentMetadata(targetUa, identitySeed, profileLabel, phoneProfileId)
                        )
                    }
                }
            }

            // Re-register document-start JS anti-fingerprinting & fake hardware hook
            runCatching { holder.fingerprintScriptHandler?.remove() }
            holder.fingerprintScriptHandler = null
            if (privacyShieldEnabled && WebViewFeature.isFeatureSupported(WebViewFeature.DOCUMENT_START_SCRIPT)) {
                runCatching {
                    holder.fingerprintScriptHandler = WebViewCompat.addDocumentStartJavaScript(
                        holder.webView,
                        PrivacyFingerprintShield.buildDocumentStartScript(
                            userAgentString = targetUa,
                            identitySeed = identitySeed,
                            timezoneId = targetTimezone,
                            profileLabel = profileLabel,
                            phoneProfileId = phoneProfileId,
                            ipGeo = targetGeo
                        ),
                        setOf("*")
                    )
                }
            }

            runCatching { holder.desktopViewportScriptHandler?.remove() }
            holder.desktopViewportScriptHandler = null
            if (desktopModeEnabled && WebViewFeature.isFeatureSupported(WebViewFeature.DOCUMENT_START_SCRIPT)) {
                runCatching {
                    holder.desktopViewportScriptHandler = WebViewCompat.addDocumentStartJavaScript(
                        holder.webView,
                        buildDesktopViewportScript(),
                        setOf("*")
                    )
                }
            }
        }
    }

    fun acceptLanguageHeaderForBrowser(browserId: String): String =
        AdvancedAntiDetectShield.buildAcceptLanguageHeader(ipGeoByBrowser[browserId])

    fun loadUrlWithIdentity(holder: WebViewHolder, url: String) {
        if (url.isBlank()) return
        val scheme = Uri.parse(url).scheme?.lowercase().orEmpty()
        if (holder.lastShieldEnabled == true && (scheme == "http" || scheme == "https")) {
            holder.webView.loadUrl(url, mapOf("Accept-Language" to acceptLanguageHeaderForBrowser(holder.browserId)))
        } else {
            holder.webView.loadUrl(url)
        }
    }

    fun updateUserAgentForBrowser(
        browserId: String,
        customUserAgent: String,
        identitySeed: Long,
        privacyShieldEnabled: Boolean,
        profileLabel: String = "",
        phoneProfileId: String = "",
        desktopModeEnabled: Boolean = false
    ) {
        holders.values
            .filter { it.browserId == browserId }
            .forEach {
                applyIdentityAndShield(
                    it,
                    customUserAgent,
                    identitySeed,
                    privacyShieldEnabled,
                    profileLabel,
                    phoneProfileId,
                    desktopModeEnabled
                )
            }
    }

    fun updatePrivacyShieldForBrowser(
        browserId: String,
        privacyShieldEnabled: Boolean,
        identity: BrowserIdentitySnapshot
    ) {
        holders.values
            .filter { it.browserId == browserId }
            .forEach { holder ->
                applyIdentityAndShield(
                    holder,
                    identity.customUserAgent,
                    identity.identitySeed,
                    privacyShieldEnabled,
                    identity.profileLabel,
                    identity.phoneProfileId,
                    identity.desktopModeEnabled
                )
            }
    }

    fun updateDesktopModeForBrowser(
        browserId: String,
        desktopModeEnabled: Boolean,
        privacyShieldEnabled: Boolean,
        identity: BrowserIdentitySnapshot
    ) {
        holders.values
            .filter { it.browserId == browserId }
            .forEach { holder ->
                applyIdentityAndShield(
                    holder,
                    identity.customUserAgent,
                    identity.identitySeed,
                    privacyShieldEnabled,
                    identity.profileLabel,
                    identity.phoneProfileId,
                    desktopModeEnabled
                )
                if (holder.autoSignupEnabled && InstagramAutoSignupHelper.isInstagramUrl(holder.webView.url)) {
                    holder.webView.evaluateJavascript(
                        InstagramAutoSignupHelper.buildToggleFlagScript(true, desktopModeEnabled),
                        null
                    )
                }
            }
    }

    fun updateNetworkGeoForBrowser(
        browserId: String,
        timezoneId: String,
        ipGeo: PrivacyFingerprintShield.IpGeoOverride?,
        privacyShieldEnabled: Boolean,
        identity: BrowserIdentitySnapshot
    ) {
        setNetworkGeoMetadata(browserId, timezoneId, ipGeo)
        holders.values
            .filter { it.browserId == browserId }
            .forEach { holder ->
                applyIdentityAndShield(
                    holder,
                    identity.customUserAgent,
                    identity.identitySeed,
                    privacyShieldEnabled,
                    identity.profileLabel,
                    identity.phoneProfileId,
                    identity.desktopModeEnabled
                )
            }
    }

    fun updateAutoSignupForBrowser(browserId: String, enabled: Boolean) {
        holders.values
            .filter { it.browserId == browserId }
            .forEach { holder ->
                holder.autoSignupEnabled = enabled
                syncAutoBridgeAttachment(holder, enabled)
                val currentUrl = holder.webView.url
                if (InstagramAutoSignupHelper.isInstagramUrl(currentUrl)) {
                    val isDesktop = holder.lastDesktopModeEnabled == true
                    val script = if (enabled) {
                        InstagramAutoSignupHelper.buildInstallScript(true, isDesktop)
                    } else {
                        InstagramAutoSignupHelper.buildToggleFlagScript(false, isDesktop)
                    }
                    holder.webView.evaluateJavascript(script, null)
                }
            }
    }

    fun triggerAutoStep(browserId: String, tabId: String) {
        val holder = holders[key(browserId, tabId)] ?: return
        if (!holder.autoSignupEnabled) return
        holder.webView.post {
            holder.webView.evaluateJavascript(
                "if (typeof window.__blastRunAutoStep === 'function') { window.__blastRunAutoStep(); }",
                null
            )
        }
    }

    private fun attachClients(
        webView: WebView,
        browserId: String,
        tabId: String,
        privacyShieldEnabled: Boolean,
        callbacks: WebViewCallbacks
    ) {
        webView.webViewClient = object : WebViewClient() {
            override fun shouldOverrideUrlLoading(view: WebView?, request: WebResourceRequest?): Boolean {
                val url = request?.url?.toString().orEmpty()
                return when (val result = UrlUtils.handleNavigationUrl(webView.context, url)) {
                    is UrlUtils.UrlInterceptResult.AllowWebView -> false
                    is UrlUtils.UrlInterceptResult.LoadFallbackUrl -> {
                        val targetHolder = holders[key(browserId, tabId)]
                        if (targetHolder != null) {
                            loadUrlWithIdentity(targetHolder, result.url)
                        } else {
                            view?.loadUrl(result.url)
                        }
                        true
                    }
                    is UrlUtils.UrlInterceptResult.HandledExternally -> true
                    is UrlUtils.UrlInterceptResult.Blocked -> {
                        callbacks.onInfoMessage(result.reason)
                        true
                    }
                }
            }

            override fun onPageStarted(view: WebView?, url: String?, favicon: Bitmap?) {
                val safeUrl = url.orEmpty()
                callbacks.onPageStarted(tabId, safeUrl)
                callbacks.onUrlChanged(
                    tabId,
                    safeUrl,
                    view?.canGoBack() ?: false,
                    view?.canGoForward() ?: false
                )
            }

            override fun onPageFinished(view: WebView?, url: String?) {
                val safeUrl = url.orEmpty()
                val holder = holders[key(browserId, tabId)]
                if (holder?.autoSignupEnabled == true) {
                    getCookieManagerForBrowser(browserId).flush()
                }
                if (view != null && holder?.lastDesktopModeEnabled == true) {
                    view.evaluateJavascript(buildDesktopViewportScript(), null)
                    if (holder.lastZoomedDesktopUrl != safeUrl) {
                        holder.lastZoomedDesktopUrl = safeUrl
                        view.postDelayed({
                            if (holder.lastDesktopModeEnabled == true) {
                                var steps = 0
                                while (steps < 6 && view.zoomOut()) {
                                    steps++
                                }
                            }
                        }, 120L)
                    }
                }
                if (view != null && holder?.autoSignupEnabled == true && InstagramAutoSignupHelper.isInstagramUrl(safeUrl)) {
                    view.evaluateJavascript(
                        InstagramAutoSignupHelper.buildInstallScript(true, holder.lastDesktopModeEnabled == true),
                        null
                    )
                }
                callbacks.onPageFinished(
                    tabId,
                    safeUrl,
                    view?.canGoBack() ?: false,
                    view?.canGoForward() ?: false
                )
            }

            override fun doUpdateVisitedHistory(view: WebView?, url: String?, isReload: Boolean) {
                val safeUrl = url.orEmpty()
                val holder = holders[key(browserId, tabId)]
                if (view != null && holder?.lastDesktopModeEnabled == true) {
                    view.evaluateJavascript(
                        "if (!window.__blastDesktopViewportInstalled) { ${buildDesktopViewportScript()} }",
                        null
                    )
                }
                if (view != null && holder?.autoSignupEnabled == true && InstagramAutoSignupHelper.isInstagramUrl(safeUrl)) {
                    view.evaluateJavascript(
                        InstagramAutoSignupHelper.buildInstallScript(true, holder.lastDesktopModeEnabled == true),
                        null
                    )
                }
                callbacks.onUrlChanged(
                    tabId,
                    safeUrl,
                    view?.canGoBack() ?: false,
                    view?.canGoForward() ?: false
                )
            }

            override fun onReceivedHttpAuthRequest(
                view: WebView?,
                handler: HttpAuthHandler?,
                host: String?,
                realm: String?
            ) {
                if (handler != null && callbacks.onProxyHttpAuth(handler)) {
                    return
                }
                super.onReceivedHttpAuthRequest(view, handler, host, realm)
            }

            override fun onReceivedError(
                view: WebView?,
                request: WebResourceRequest?,
                error: WebResourceError?
            ) {
                if (request?.isForMainFrame == true) {
                    val desc = error?.description?.toString().orEmpty()
                    if (desc.contains("PROXY", ignoreCase = true) ||
                        desc.contains("TUNNEL", ignoreCase = true) ||
                        desc.contains("ERR_CONNECTION", ignoreCase = true) ||
                        desc.contains("ERR_EMPTY_RESPONSE", ignoreCase = true) ||
                        desc.contains("CHUNKED", ignoreCase = true) ||
                        desc.contains("ERR_HTTP2", ignoreCase = true) ||
                        desc.contains("ERR_SSL", ignoreCase = true) ||
                        desc.contains("ERR_TIMED_OUT", ignoreCase = true)
                    ) {
                        callbacks.onProxyOrNetworkError("Connection or uTLS failure ($desc)")
                    }
                }
            }

            override fun onReceivedSslError(
                view: WebView?,
                handler: SslErrorHandler?,
                error: SslError?
            ) {
                val mitmExpected = localMitmAllowedByBrowser[browserId] == true
                if (mitmExpected &&
                    error != null &&
                    error.primaryError == SslError.SSL_UNTRUSTED &&
                    callbacks.onVerifyLocalCaCert(error)
                ) {
                    handler?.proceed()
                    return
                }
                handler?.cancel()
                val primary = error?.primaryError ?: -1
                callbacks.onProxyOrNetworkError("TLS certificate error ($primary)")
            }
        }

        webView.webChromeClient = object : WebChromeClient() {
            override fun onProgressChanged(view: WebView?, newProgress: Int) {
                callbacks.onProgress(tabId, newProgress)
            }

            override fun onReceivedTitle(view: WebView?, title: String?) {
                if (!title.isNullOrBlank()) {
                    callbacks.onTitleChanged(tabId, title)
                }
            }

            override fun onGeolocationPermissionsShowPrompt(
                origin: String?,
                callback: GeolocationPermissions.Callback?
            ) {
                callback?.invoke(origin, false, false)
            }

            override fun onPermissionRequest(request: PermissionRequest?) {
                val shieldOn = holders[key(browserId, tabId)]?.lastShieldEnabled ?: privacyShieldEnabled
                if (shieldOn) {
                    request?.deny()
                } else {
                    super.onPermissionRequest(request)
                }
            }

            override fun onShowFileChooser(
                webView: WebView?,
                filePathCallback: ValueCallback<Array<Uri>>?,
                fileChooserParams: FileChooserParams?
            ): Boolean {
                if (filePathCallback == null || fileChooserParams == null) return false
                return callbacks.onFileChooser(filePathCallback, fileChooserParams)
            }

            override fun onCreateWindow(
                view: WebView?,
                isDialog: Boolean,
                isUserGesture: Boolean,
                resultMsg: Message?
            ): Boolean {
                val transport = resultMsg?.obj as? WebView.WebViewTransport ?: return false
                val holder = holders[key(browserId, tabId)]
                val probe = WebView(appContext).apply {
                    if (isMultiProfileSupported()) {
                        runCatching { WebViewCompat.setProfile(this, "profile_$browserId") }
                    }
                    settings.apply {
                        val targetUa = holder?.lastUserAgent ?: PrivacyFingerprintShield.MASKED_DEFAULT_UA
                        userAgentString = targetUa
                        textZoom = 100
                        setGeolocationEnabled(false)
                        allowFileAccess = false
                        allowContentAccess = false
                        @Suppress("DEPRECATION")
                        allowFileAccessFromFileURLs = false
                        @Suppress("DEPRECATION")
                        allowUniversalAccessFromFileURLs = false
                        if (WebViewFeature.isFeatureSupported(WebViewFeature.REQUESTED_WITH_HEADER_ALLOW_LIST)) {
                            runCatching {
                                WebSettingsCompat.setRequestedWithHeaderOriginAllowList(this, emptySet())
                            }
                        }
                        val shieldOn = holder?.lastShieldEnabled ?: privacyShieldEnabled
                        if (WebViewFeature.isFeatureSupported(WebViewFeature.SAFE_BROWSING_ENABLE)) {
                            runCatching {
                                WebSettingsCompat.setSafeBrowsingEnabled(this, !shieldOn)
                            }
                        }
                        if (WebViewFeature.isFeatureSupported(WebViewFeature.USER_AGENT_METADATA) && holder != null) {
                            val spec = PrivacyFingerprintShield.parseUaProfile(
                                targetUa,
                                holder.lastIdentitySeed,
                                holder.lastProfileLabel,
                                holder.lastPhoneProfileId
                            )
                            val isAppleSafari = spec.platform == "iOS" ||
                                (spec.platform == "macOS" && spec.jsVendor.contains("Apple"))
                            val chromeMajorInt = spec.chromeMajorVersion.toIntOrNull() ?: 134
                            val suppressClientHints = !shieldOn ||
                                spec.isFirefox ||
                                isAppleSafari ||
                                chromeMajorInt < 90
                            runCatching {
                                if (suppressClientHints) {
                                    WebSettingsCompat.setUserAgentMetadata(this, UserAgentMetadata.Builder().build())
                                } else {
                                    WebSettingsCompat.setUserAgentMetadata(
                                        this,
                                        PrivacyFingerprintShield.buildUserAgentMetadata(
                                            targetUa,
                                            holder.lastIdentitySeed,
                                            holder.lastProfileLabel,
                                            holder.lastPhoneProfileId
                                        )
                                    )
                                }
                            }
                        }
                    }
                }
                probe.webViewClient = object : WebViewClient() {
                    override fun shouldOverrideUrlLoading(v: WebView?, req: WebResourceRequest?): Boolean {
                        val targetUrl = req?.url?.toString().orEmpty()
                        if (targetUrl.isNotBlank()) {
                            callbacks.onOpenInNewTab(browserId, targetUrl)
                        }
                        probe.destroy()
                        return true
                    }
                }
                transport.webView = probe
                resultMsg.sendToTarget()
                return true
            }
        }

        webView.setDownloadListener { url, userAgent, contentDisposition, mimetype, _ ->
            runCatching {
                val request = DownloadManager.Request(Uri.parse(url)).apply {
                    val fileName = URLUtil.guessFileName(url, contentDisposition, mimetype)
                    setTitle(fileName)
                    setDescription("Downloading file...")
                    setNotificationVisibility(DownloadManager.Request.VISIBILITY_VISIBLE_NOTIFY_COMPLETED)
                    addRequestHeader("User-Agent", userAgent)
                    val cookies = getCookieManagerForBrowser(browserId).getCookie(url)
                    if (!cookies.isNullOrBlank()) {
                        addRequestHeader("Cookie", cookies)
                    }
                    setDestinationInExternalPublicDir(Environment.DIRECTORY_DOWNLOADS, fileName)
                }
                val dm = appContext.getSystemService(Context.DOWNLOAD_SERVICE) as DownloadManager
                dm.enqueue(request)
                callbacks.onInfoMessage("Download started")
            }.onFailure {
                callbacks.onInfoMessage("Download failed")
            }
        }
    }

    fun getCookieManagerForBrowser(browserId: String): CookieManager {
        val profile = getOrCreateProfile(browserId)
        return profile?.cookieManager ?: CookieManager.getInstance()
    }

    suspend fun readCookies(browserId: String, url: String): String = withContext(Dispatchers.Main) {
        if (url.isBlank()) return@withContext ""
        runCatching {
            val cm = getCookieManagerForBrowser(browserId)
            cm.flush()
            cm.getCookie(url).orEmpty()
        }.getOrDefault("")
    }

    fun goBack(browserId: String, tabId: String): Boolean {
        val wv = holders[key(browserId, tabId)]?.webView ?: return false
        if (wv.canGoBack()) {
            wv.goBack()
            return true
        }
        return false
    }

    fun goForward(browserId: String, tabId: String): Boolean {
        val wv = holders[key(browserId, tabId)]?.webView ?: return false
        if (wv.canGoForward()) {
            wv.goForward()
            return true
        }
        return false
    }

    fun reload(browserId: String, tabId: String) {
        holders[key(browserId, tabId)]?.webView?.reload()
    }

    fun stopLoading(browserId: String, tabId: String) {
        holders[key(browserId, tabId)]?.webView?.stopLoading()
    }

    fun evaluateJavascript(
        browserId: String,
        tabId: String,
        script: String,
        onResult: ((String) -> Unit)? = null
    ): Boolean {
        val wv = holders[key(browserId, tabId)]?.webView ?: return false
        wv.evaluateJavascript(script) { value ->
            onResult?.invoke(value.orEmpty())
        }
        return true
    }

    suspend fun evaluateJavascriptSuspend(
        browserId: String,
        tabId: String,
        script: String
    ): String = withContext(Dispatchers.Main) {
        val wv = holders[key(browserId, tabId)]?.webView
            ?: return@withContext "{\"error\":\"No active WebView\"}"
        suspendCancellableCoroutine { cont ->
            wv.evaluateJavascript(script) { raw ->
                val normalized = decodeWebViewJsResult(raw)
                if (cont.isActive) cont.resume(normalized)
            }
        }
    }

    suspend fun captureWebViewBitmap(
        browserId: String,
        tabId: String,
        maxWidth: Int = 768
    ): Bitmap? = withContext(Dispatchers.Main) {
        val wv = holders[key(browserId, tabId)]?.webView ?: return@withContext null
        val w = wv.width
        val h = wv.height
        if (w <= 0 || h <= 0) return@withContext null
        runCatching {
            val scale = if (w > maxWidth) maxWidth.toFloat() / w.toFloat() else 1f
            val targetW = (w * scale).toInt().coerceAtLeast(1)
            val targetH = (h * scale).toInt().coerceAtLeast(1)
            val bitmap = Bitmap.createBitmap(targetW, targetH, Bitmap.Config.ARGB_8888)
            val canvas = Canvas(bitmap)
            canvas.drawColor(android.graphics.Color.WHITE)
            canvas.scale(scale, scale)
            wv.draw(canvas)
            bitmap
        }.getOrNull()
    }

    suspend fun tapWebViewAtPercent(
        browserId: String,
        tabId: String,
        xPercent: Int,
        yPercent: Int
    ): Boolean = withContext(Dispatchers.Main) {
        val wv = holders[key(browserId, tabId)]?.webView ?: return@withContext false
        val w = wv.width
        val h = wv.height
        if (w <= 0 || h <= 0) return@withContext false
        val x = (xPercent.coerceIn(1, 99) / 100f) * w
        val y = (yPercent.coerceIn(1, 99) / 100f) * h
        val now = SystemClock.uptimeMillis()
        val down = MotionEvent.obtain(now, now, MotionEvent.ACTION_DOWN, x, y, 0)
        wv.dispatchTouchEvent(down)
        down.recycle()
        delay(75L)
        val upTime = SystemClock.uptimeMillis()
        val up = MotionEvent.obtain(now, upTime, MotionEvent.ACTION_UP, x, y, 0)
        wv.dispatchTouchEvent(up)
        up.recycle()
        true
    }

    private fun decodeWebViewJsResult(raw: String?): String {
        val trimmed = raw?.trim().orEmpty()
        if (trimmed.isEmpty() || trimmed == "null" || trimmed == "undefined") return ""
        return runCatching {
            val parsed = org.json.JSONTokener(trimmed).nextValue()
            parsed?.toString().orEmpty()
        }.getOrDefault(trimmed)
    }

    fun destroyTab(browserId: String, tabId: String) {
        val k = key(browserId, tabId)
        if (activeFocusedKey == k) activeFocusedKey = ""
        val holder = holders.remove(k) ?: return
        runCatching { holder.fingerprintScriptHandler?.remove() }
        runCatching { holder.desktopViewportScriptHandler?.remove() }
        holder.webView.stopLoading()
        holder.webView.destroy()
    }

    suspend fun clearBrowserData(browserId: String): Boolean = withContext(Dispatchers.Main) {
        if (activeFocusedKey.startsWith("$browserId:")) activeFocusedKey = ""
        val browserHolders = holders.entries.filter { it.value.browserId == browserId }
        browserHolders.forEach { (k, holder) ->
            runCatching { holder.fingerprintScriptHandler?.remove() }
            runCatching { holder.desktopViewportScriptHandler?.remove() }
            holder.webView.stopLoading()
            holder.webView.clearCache(true)
            holder.webView.clearHistory()
            holder.webView.clearFormData()
            holder.webView.destroy()
            holders.remove(k)
        }

        val cm = getCookieManagerForBrowser(browserId)
        suspendCancellableCoroutine { cont ->
            cm.removeAllCookies {
                cm.flush()
                runCatching {
                    val profile = getOrCreateProfile(browserId)
                    (profile?.webStorage ?: WebStorage.getInstance()).deleteAllData()
                }
                if (cont.isActive) cont.resume(true)
            }
        }
    }

    fun deleteBrowserProfile(browserId: String) {
        ipTimezoneByBrowser.remove(browserId)
        ipGeoByBrowser.remove(browserId)
        localMitmAllowedByBrowser.remove(browserId)
        val cm = getCookieManagerForBrowser(browserId)
        val profile = getOrCreateProfile(browserId)
        val browserHolders = holders.entries.filter { it.value.browserId == browserId }
        browserHolders.forEach { (k, holder) ->
            runCatching { holder.fingerprintScriptHandler?.remove() }
            runCatching { holder.desktopViewportScriptHandler?.remove() }
            holder.webView.stopLoading()
            holder.webView.clearCache(true)
            holder.webView.clearHistory()
            holder.webView.clearFormData()
            holder.webView.destroy()
            holders.remove(k)
        }
        runCatching {
            cm.removeAllCookies { cm.flush() }
            (profile?.webStorage ?: WebStorage.getInstance()).deleteAllData()
        }
        if (isMultiProfileSupported()) {
            runCatching {
                ProfileStore.getInstance().deleteProfile("profile_$browserId")
            }
        }
    }

    fun releaseAll() {
        holders.values.forEach { holder ->
            runCatching { holder.fingerprintScriptHandler?.remove() }
            runCatching { holder.desktopViewportScriptHandler?.remove() }
            holder.webView.stopLoading()
            holder.webView.destroy()
        }
        holders.clear()
        ipTimezoneByBrowser.clear()
        ipGeoByBrowser.clear()
        localMitmAllowedByBrowser.clear()
    }
}
