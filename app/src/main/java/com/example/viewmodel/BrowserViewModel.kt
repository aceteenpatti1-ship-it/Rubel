package com.example.viewmodel

import android.app.Application
import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import android.net.http.SslError
import android.webkit.HttpAuthHandler
import androidx.core.content.ContextCompat
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import com.example.TelegramActivity
import com.example.browser.AutomationPhase
import com.example.browser.BrowserCatalog
import com.example.browser.BrowserIdentitySnapshot
import com.example.browser.BrowserPlatform
import com.example.browser.BrowserPreset
import com.example.browser.ExportManager
import com.example.browser.FreeTunnelManager
import com.example.browser.LocalHeaderSanitizerProxy
import com.example.browser.PhoneCatalog
import com.example.browser.PrivacyFingerprintShield
import com.example.browser.ProxyManager
import com.example.browser.ProxyParser
import com.example.browser.RequestSanitizerProfile
import com.example.browser.SecureProxyStore
import com.example.browser.TelegramAutomationBus
import com.example.browser.TunnelProtocol
import com.example.browser.TunnelState
import com.example.browser.UpstreamRoutingMode
import com.example.browser.UrlUtils
import com.example.browser.UserAgentProvider
import com.example.browser.UtlsEngineManager
import com.example.browser.UtlsEngineState
import com.example.browser.WebViewStore
import com.example.data.db.AppDatabase
import com.example.data.db.BrowserRepository
import com.example.data.model.AppSettings
import com.example.data.model.BrowserActionEvent
import com.example.data.model.BrowserEntity
import com.example.data.model.BrowserSession
import com.example.data.model.PhoneVersionProfile
import com.example.data.model.ProxyState
import com.example.data.model.SaveColumnConfig
import com.example.data.model.TabEntity
import com.example.data.model.TabSession
import com.example.data.model.UserAgentType
import com.example.data.model.defaultSaveColumns
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharedFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asSharedFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import java.util.UUID
import java.util.concurrent.ConcurrentHashMap

class BrowserViewModel(application: Application) : AndroidViewModel(application) {

    private val db = AppDatabase.getInstance(application)
    val repository = BrowserRepository(db.browserDao(), db.pinnedLinkDao(), db.appSettingsDao())
    val webViewStore = WebViewStore(application)
    private val secureProxyStore = SecureProxyStore(application)
    private val utlsEngineManager = UtlsEngineManager(application)
    private val localHeaderSanitizerProxy = LocalHeaderSanitizerProxy {
        utlsEngineManager.getOrCreateCertAuthority()
    }
    private val mainExecutor = ContextCompat.getMainExecutor(application)

    private val tunnelManagers = ConcurrentHashMap<String, FreeTunnelManager>()
    private val _tunnelStatesByBrowser = MutableStateFlow<Map<String, TunnelState>>(emptyMap())
    private val _proxyStatesByBrowser = MutableStateFlow<Map<String, ProxyState>>(emptyMap())
    private val _utlsStatesByBrowser = MutableStateFlow<Map<String, UtlsEngineState>>(emptyMap())

    private val _browserSessions = MutableStateFlow<List<BrowserSession>>(emptyList())
    val browserSessions: StateFlow<List<BrowserSession>> = _browserSessions.asStateFlow()

    private val _activeBrowserId = MutableStateFlow("")
    val activeBrowserId: StateFlow<String> = _activeBrowserId.asStateFlow()

    val tunnelState: StateFlow<TunnelState> = combine(_tunnelStatesByBrowser, _activeBrowserId) { map, activeId ->
        map[activeId] ?: TunnelState.Off
    }.stateIn(viewModelScope, SharingStarted.Eagerly, TunnelState.Off)

    val proxyState: StateFlow<ProxyState> = combine(_proxyStatesByBrowser, _activeBrowserId) { map, activeId ->
        if (!ProxyManager.isSupported()) ProxyState.Unsupported
        else map[activeId] ?: ProxyState.Disabled
    }.stateIn(
        viewModelScope,
        SharingStarted.Eagerly,
        if (ProxyManager.isSupported()) ProxyState.Disabled else ProxyState.Unsupported
    )

    val utlsState: StateFlow<UtlsEngineState> = combine(_utlsStatesByBrowser, _activeBrowserId) { map, activeId ->
        if (!utlsEngineManager.isNativeSupported()) UtlsEngineState.Unavailable
        else map[activeId] ?: UtlsEngineState.Off(caTrusted = false)
    }.stateIn(
        viewModelScope,
        SharingStarted.Eagerly,
        if (utlsEngineManager.isNativeSupported()) UtlsEngineState.Off(caTrusted = false) else UtlsEngineState.Unavailable
    )

    val appSettings: StateFlow<AppSettings> = repository.appSettings.stateIn(
        scope = viewModelScope,
        started = SharingStarted.Eagerly,
        initialValue = AppSettings()
    )

    private val _clearInProgress = MutableStateFlow(false)
    val clearInProgress: StateFlow<Boolean> = _clearInProgress.asStateFlow()

    private val _multiProfileSupported = MutableStateFlow(webViewStore.isMultiProfileSupported())
    val multiProfileSupported: StateFlow<Boolean> = _multiProfileSupported.asStateFlow()

    private val _events = MutableSharedFlow<BrowserActionEvent>(extraBufferCapacity = 16)
    val events: SharedFlow<BrowserActionEvent> = _events.asSharedFlow()

    private val _pageFinishedEvents = MutableSharedFlow<Pair<String, String>>(extraBufferCapacity = 16)
    val pageFinishedEvents: SharedFlow<Pair<String, String>> = _pageFinishedEvents.asSharedFlow()

    private var hasAppliedDefaultOpen = false
    private var pendingAutomationUrl: String? = null
    private var isFinishingChainStep = false
    private var pendingAutoEnableUtlsAfterCa = false
    private var lastPreparedCycleId = -1L
    private var lastHandledSignupCycleId = -1L
    private var lastHandledOtpCycleKey = ""
    private val routingMutex = Mutex()
    private val recentPickedPresetIds = ArrayDeque<String>()
    private val secureRandom = java.security.SecureRandom()

    init {
        TelegramAutomationBus.ensureInitialized(application)
        loadSavedSessions()
        observeTelegramAutomationBus()
    }

    private fun observeTelegramAutomationBus() {
        viewModelScope.launch {
            TelegramAutomationBus.state.collect { st ->
                if (!st.autoEnabled) return@collect
                when (st.phase) {
                    AutomationPhase.RUNNING_TASKL1,
                    AutomationPhase.RUNNING_PAYGO -> {
                        if (st.cycleId > 0L && st.cycleId != lastPreparedCycleId) {
                            lastPreparedCycleId = st.cycleId
                            openAutomationSignupUrl(TelegramActivity.INSTAGRAM_SIGNUP_URL)
                        }
                    }
                    AutomationPhase.IG_SIGNUP -> {
                        if (st.igEmail.isNotBlank() && st.cycleId > 0L) {
                            if (st.cycleId != lastPreparedCycleId) {
                                lastPreparedCycleId = st.cycleId
                                lastHandledSignupCycleId = st.cycleId
                                openAutomationSignupUrl(TelegramActivity.INSTAGRAM_SIGNUP_URL)
                            } else if (st.cycleId != lastHandledSignupCycleId) {
                                lastHandledSignupCycleId = st.cycleId
                                notifyAutomationOtpReady()
                            }
                        }
                    }
                    AutomationPhase.OTP_READY -> {
                        val otpKey = "${st.cycleId}:${st.igOtp}"
                        if (st.igOtp.length == 6 && otpKey != lastHandledOtpCycleKey) {
                            lastHandledOtpCycleKey = otpKey
                            notifyAutomationOtpReady()
                        }
                    }
                    else -> Unit
                }
            }
        }
    }

    private fun tunnelManagerFor(browserId: String): FreeTunnelManager {
        return tunnelManagers.getOrPut(browserId) {
            val manager = FreeTunnelManager(getApplication(), browserId)
            viewModelScope.launch {
                manager.tunnelState.collect { st ->
                    _tunnelStatesByBrowser.update { it + (browserId to st) }
                }
            }
            manager
        }
    }

    private fun setBrowserProxyState(browserId: String, state: ProxyState) {
        if (browserId.isBlank()) return
        _proxyStatesByBrowser.update { it + (browserId to state) }
    }

    private fun setBrowserUtlsState(browserId: String, state: UtlsEngineState) {
        if (browserId.isBlank()) return
        _utlsStatesByBrowser.update { it + (browserId to state) }
    }

    private fun refreshBackgroundBrowserStatusIndicators(session: BrowserSession, caTrusted: Boolean) {
        val profileKey = UtlsEngineManager.mapProfileKey(
            session.customUserAgent,
            session.selectedProfileLabel,
            session.phoneProfileId
        )
        val upstreamLabel = when {
            _tunnelStatesByBrowser.value[session.id] is TunnelState.Connected -> {
                val t = _tunnelStatesByBrowser.value[session.id] as TunnelState.Connected
                "Free IP (${t.activeNode.displayHostPort})"
            }
            session.proxyEnabled && session.isProxyConfigured -> {
                val proto = parseTunnelProtocol(session.proxyProtocol)
                if (proto != TunnelProtocol.HTTP) "${proto.name.lowercase()}://${session.proxyHost}:${session.proxyPort}"
                else "${session.proxyHost}:${session.proxyPort}"
            }
            else -> "Direct"
        }
        val uState = when {
            !utlsEngineManager.isNativeSupported() -> UtlsEngineState.Unavailable
            session.utlsEnabled -> UtlsEngineState.Active(
                localPort = 0,
                profileKey = profileKey,
                upstreamLabel = upstreamLabel,
                caTrusted = caTrusted
            )
            else -> UtlsEngineState.Off(caTrusted = caTrusted)
        }
        setBrowserUtlsState(session.id, uState)

        val pState = when {
            !ProxyManager.isSupported() -> ProxyState.Unsupported
            session.proxyEnabled && session.isProxyConfigured -> ProxyState.Active(session.id)
            else -> ProxyState.Disabled
        }
        setBrowserProxyState(session.id, pState)
    }

    private fun syncSanitizerHeaderProfileImmediately(browser: BrowserSession) {
        val resolvedUaForSpec = if (browser.desktopModeEnabled) {
            webViewStore.effectiveUserAgentForBrowser(browser.customUserAgent, browser.shieldEnabled, true)
        } else {
            browser.customUserAgent
        }
        val spec = PrivacyFingerprintShield.parseUaProfile(
            resolvedUaForSpec,
            browser.identitySeed,
            browser.selectedProfileLabel,
            browser.phoneProfileId
        )
        val effectiveUa = if (browser.shieldEnabled && (browser.customUserAgent.isNotBlank() || browser.desktopModeEnabled)) {
            webViewStore.effectiveUserAgentForBrowser(browser.customUserAgent, true, browser.desktopModeEnabled)
        } else {
            ""
        }
        val profileKey = UtlsEngineManager.mapProfileKey(
            resolvedUaForSpec,
            browser.selectedProfileLabel,
            browser.phoneProfileId
        )
        val prevProfile = localHeaderSanitizerProxy.activeProfile
        val sameBrowser = prevProfile.browserId == browser.id
        val nextUtlsPort = if (sameBrowser && browser.utlsEnabled && utlsEngineManager.isNativeSupported()) {
            utlsEngineManager.updateProfileIfRunning(profileKey, browser.id)
            prevProfile.utlsLocalPort
        } else {
            0
        }
        val isAppleSafari = spec.platform == "iOS" || (spec.platform == "macOS" && spec.jsVendor.contains("Apple"))
        val chOverrides = if (browser.shieldEnabled) {
            PrivacyFingerprintShield.buildSanitizedClientHintHeaders(spec)
        } else {
            emptyMap()
        }
        val upstream = resolveUpstreamForBrowser(browser)
        localHeaderSanitizerProxy.activeProfile = RequestSanitizerProfile(
            browserId = browser.id,
            shieldEnabled = browser.shieldEnabled,
            userAgent = effectiveUa,
            acceptLanguage = webViewStore.acceptLanguageHeaderForBrowser(browser.id),
            isAppleSafari = isAppleSafari,
            isFirefox = spec.isFirefox,
            upstreamMode = upstream.mode,
            upstreamHost = upstream.host,
            upstreamPort = upstream.port,
            upstreamUsername = upstream.user,
            upstreamPassword = upstream.pass,
            utlsLocalPort = nextUtlsPort,
            clientHintOverrides = chOverrides
        )
        localHeaderSanitizerProxy.closeSocketsNotMatchingBrowser(browser.id)
    }

    private fun generateUniqueIdentitySeed(): Long {
        val usedSeeds = _browserSessions.value.map { it.identitySeed }.toSet()
        var candidate: Long
        do {
            val raw = secureRandom.nextLong() and Long.MAX_VALUE
            candidate = if (raw < 100_000L) raw + 100_000L else raw
        } while (candidate in usedSeeds)
        return candidate
    }

    private fun loadSavedSessions() {
        viewModelScope.launch(Dispatchers.IO) {
            repository.ensureSettingsInitialized()
            var allWithTabs = repository.getAllBrowsersWithTabs()

            if (allWithTabs.isEmpty()) {
                val firstBrowserId = UUID.randomUUID().toString()
                val firstTabId = UUID.randomUUID().toString()
                val initialPreset = BrowserCatalog.defaultPreset()
                val initialBuilt = BrowserCatalog.buildIdentityForPreset(initialPreset)
                val initialProfile = initialBuilt.phoneProfile
                val initialSeed = generateUniqueIdentitySeed()
                repository.insertBrowser(
                    BrowserEntity(
                        id = firstBrowserId,
                        name = "Browser 1",
                        orderIndex = 0,
                        isActive = true,
                        activeTabIndex = 0,
                        userAgent = initialBuilt.userAgentType.name,
                        customUserAgent = initialBuilt.userAgentString,
                        selectedProfileLabel = initialBuilt.profileLabel,
                        identitySeed = initialSeed,
                        browserAppId = initialPreset.id,
                        phoneProfileId = initialProfile.id,
                        shieldEnabled = true,
                        utlsEnabled = utlsEngineManager.isNativeSupported()
                    )
                )
                repository.insertTab(
                    TabEntity(
                        id = firstTabId,
                        browserId = firstBrowserId,
                        orderIndex = 0,
                        url = "",
                        title = "Home"
                    )
                )
                repository.seedDefaultPinnedLinksIfEmpty(firstBrowserId)
                allWithTabs = repository.getAllBrowsersWithTabs()
            }

            val sessions = allWithTabs.map { bwt ->
                val uaType = UserAgentType.entries.firstOrNull { it.name == bwt.browser.userAgent }
                    ?: UserAgentType.DEFAULT
                val resolvedAppId = bwt.browser.browserAppId.ifBlank {
                    BrowserCatalog.inferPresetFromSession(
                        bwt.browser.browserAppId,
                        bwt.browser.customUserAgent,
                        bwt.browser.selectedProfileLabel
                    )?.id.orEmpty()
                }
                val resolvedPhoneProfileId = bwt.browser.phoneProfileId.ifBlank {
                    PhoneCatalog.findMatchingProfile(
                        bwt.browser.customUserAgent,
                        bwt.browser.selectedProfileLabel
                    )?.id.orEmpty()
                }
                val tabs = bwt.tabs.sortedBy { it.orderIndex }.ifEmpty {
                    val freshTab = TabEntity(
                        id = UUID.randomUUID().toString(),
                        browserId = bwt.browser.id,
                        orderIndex = 0,
                        url = "",
                        title = "Home"
                    )
                    repository.insertTab(freshTab)
                    listOf(freshTab)
                }.map { tabEntity ->
                    TabSession(
                        id = tabEntity.id,
                        url = tabEntity.url,
                        title = tabEntity.title.ifBlank { if (tabEntity.url.isBlank()) "Home" else tabEntity.url },
                        loadRequestId = if (tabEntity.url.isNotBlank()) 1L else 0L
                    )
                }

                // Clear stale freeIpEnabled flag on cold process boot
                if (bwt.browser.freeIpEnabled) {
                    repository.setBrowserFreeIp(bwt.browser.id, false)
                }

                BrowserSession(
                    id = bwt.browser.id,
                    name = bwt.browser.name,
                    tabs = tabs,
                    activeTabIndex = bwt.browser.activeTabIndex.coerceIn(0, (tabs.size - 1).coerceAtLeast(0)),
                    userAgent = uaType,
                    customUserAgent = bwt.browser.customUserAgent,
                    selectedProfileLabel = bwt.browser.selectedProfileLabel.ifBlank { uaType.shortName },
                    identitySeed = bwt.browser.identitySeed,
                    browserAppId = resolvedAppId,
                    phoneProfileId = resolvedPhoneProfileId,
                    shieldEnabled = bwt.browser.shieldEnabled,
                    autoEnabled = bwt.browser.autoEnabled,
                    desktopModeEnabled = bwt.browser.desktopModeEnabled,
                    utlsEnabled = bwt.browser.utlsEnabled,
                    freeIpEnabled = false,
                    proxyEnabled = bwt.browser.proxyEnabled,
                    proxyHasCredentials = bwt.browser.proxyHasCredentials,
                    proxyProtocol = bwt.browser.proxyProtocol,
                    proxyHost = bwt.browser.proxyHost,
                    proxyPort = bwt.browser.proxyPort
                )
            }

            val activeId = allWithTabs.firstOrNull { it.browser.isActive }?.browser?.id
                ?: sessions.firstOrNull()?.id.orEmpty()

            _browserSessions.value = sessions
            _activeBrowserId.value = activeId

            val caTrusted = utlsEngineManager.isCaTrustedBySystem()
            sessions.forEach { session ->
                tunnelManagerFor(session.id)
                refreshBackgroundBrowserStatusIndicators(session, caTrusted)
            }

            val activeSession = sessions.firstOrNull { it.id == activeId }
            TelegramAutomationBus.setAutoEnabled(getApplication(), activeSession?.autoEnabled == true)

            if (activeId.isNotBlank()) {
                repository.seedDefaultPinnedLinksIfEmpty(activeId)
            }

            if (activeSession != null) {
                syncSanitizerHeaderProfileImmediately(activeSession)
                reconcileNetworkProxyRouting(silent = true)
                if (activeSession.proxyEnabled && activeSession.isProxyConfigured) {
                    val creds = if (activeSession.proxyHasCredentials) secureProxyStore.loadCredentials(activeSession.id) else null
                    syncProxyTimezoneAsync(
                        activeSession.id,
                        activeSession.proxyHost,
                        activeSession.proxyPort,
                        creds?.username.orEmpty(),
                        creds?.password.orEmpty(),
                        parseTunnelProtocol(activeSession.proxyProtocol)
                    )
                } else {
                    syncDirectTimezoneAsync(activeSession.id)
                }
            }

            val queuedAutoUrl = pendingAutomationUrl
            if (!queuedAutoUrl.isNullOrBlank()) {
                pendingAutomationUrl = null
                hasAppliedDefaultOpen = true
                openAutomationSignupUrl(queuedAutoUrl)
            } else if (!hasAppliedDefaultOpen && activeId.isNotBlank()) {
                hasAppliedDefaultOpen = true
                val startupLink = repository.getDefaultOpenLink(activeId)
                val activeTab = activeSession?.activeTab
                if (startupLink != null && activeTab != null && activeTab.url.isBlank()) {
                    navigateToUrl(startupLink.url)
                }
            }
        }
    }

    fun handleIncomingExternalUrl(url: String) {
        if (url.isBlank()) return
        val activeSession = currentBrowser() ?: return
        val activeTab = activeSession.activeTab
        if (activeTab != null && activeTab.url.isBlank()) {
            navigateToUrl(url)
        } else {
            addTab(url)
        }
    }

    fun currentBrowser(): BrowserSession? {
        val activeId = _activeBrowserId.value
        return _browserSessions.value.firstOrNull { it.id == activeId } ?: _browserSessions.value.firstOrNull()
    }

    fun verifyLocalCaCert(error: SslError?): Boolean {
        return utlsEngineManager.isLeafCertificateSignedByLocalCa(error)
    }

    fun pickNextDifferentBrowserPreset(excludeId: String? = null): BrowserPreset {
        val openAppIds = _browserSessions.value.mapNotNull { session ->
            session.browserAppId.ifBlank {
                BrowserCatalog.inferPresetFromSession(
                    session.browserAppId,
                    session.customUserAgent,
                    session.selectedProfileLabel
                )?.id
            }
        }
        val picked = BrowserCatalog.pickNextDifferentPreset(
            activeBrowserAppIds = openAppIds,
            recentPresetIds = recentPickedPresetIds,
            excludeId = excludeId,
            preferAndroidChromium = true
        )
        recentPickedPresetIds.addLast(picked.id)
        val maxRecent = BrowserCatalog.standaloneAndroidChromiumPresets.size.coerceAtLeast(1)
        while (recentPickedPresetIds.size >= maxRecent) {
            recentPickedPresetIds.removeFirst()
        }
        return picked
    }

    fun suggestedBrowserName(preset: BrowserPreset? = null): String {
        val existingNames = _browserSessions.value.map { it.name }.toSet()
        if (preset != null) {
            val base = preset.name
            if (base !in existingNames) return base
            var idx = 2
            while ("$base $idx" in existingNames) {
                idx++
            }
            return "$base $idx"
        }
        var idx = _browserSessions.value.size + 1
        while ("Browser $idx" in existingNames) {
            idx++
        }
        return "Browser $idx"
    }

    fun addBrowser(
        rawName: String,
        preset: BrowserPreset? = null,
        phoneProfile: PhoneVersionProfile? = null
    ) {
        val chosenPreset = preset ?: pickNextDifferentBrowserPreset()
        if (preset != null) {
            recentPickedPresetIds.addLast(preset.id)
            while (recentPickedPresetIds.size >= BrowserCatalog.presets.size) {
                recentPickedPresetIds.removeFirst()
            }
        }
        val name = rawName.trim().ifBlank { suggestedBrowserName(chosenPreset) }
        val newBrowserId = UUID.randomUUID().toString()
        val firstTabId = UUID.randomUUID().toString()
        val orderIndex = _browserSessions.value.size

        val built = if (phoneProfile != null) {
            BrowserCatalog.buildIdentityForPhoneAndPreset(phoneProfile, chosenPreset)
        } else {
            BrowserCatalog.buildIdentityForPreset(chosenPreset)
        }
        val initUa = built.userAgentString
        val initLabel = built.profileLabel
        val initType = built.userAgentType
        val initPhoneId = built.phoneProfile.id
        val initSeed = generateUniqueIdentitySeed()
        val autoUtls = utlsEngineManager.isNativeSupported()

        val newSession = BrowserSession(
            id = newBrowserId,
            name = name,
            tabs = listOf(TabSession(id = firstTabId, url = "", title = "Home")),
            activeTabIndex = 0,
            userAgent = initType,
            customUserAgent = initUa,
            selectedProfileLabel = initLabel,
            identitySeed = initSeed,
            browserAppId = chosenPreset.id,
            phoneProfileId = initPhoneId,
            shieldEnabled = true,
            autoEnabled = false,
            desktopModeEnabled = false,
            utlsEnabled = autoUtls,
            freeIpEnabled = false,
            proxyEnabled = false
        )

        tunnelManagerFor(newBrowserId)
        _browserSessions.update { it + newSession }
        _activeBrowserId.value = newBrowserId
        webViewStore.pauseInactiveBrowsers(newBrowserId)
        syncSanitizerHeaderProfileImmediately(newSession)
        TelegramAutomationBus.setAutoEnabled(getApplication(), false)

        viewModelScope.launch(Dispatchers.IO) {
            val caTrusted = utlsEngineManager.isCaTrustedBySystem()
            refreshBackgroundBrowserStatusIndicators(newSession, caTrusted)
            repository.insertBrowser(
                BrowserEntity(
                    id = newBrowserId,
                    name = name,
                    orderIndex = orderIndex,
                    isActive = true,
                    activeTabIndex = 0,
                    userAgent = initType.name,
                    customUserAgent = initUa,
                    selectedProfileLabel = initLabel,
                    identitySeed = initSeed,
                    browserAppId = chosenPreset.id,
                    phoneProfileId = initPhoneId,
                    shieldEnabled = true,
                    autoEnabled = false,
                    desktopModeEnabled = false,
                    utlsEnabled = autoUtls,
                    freeIpEnabled = false,
                    proxyEnabled = false
                )
            )
            repository.setActiveBrowser(newBrowserId)
            repository.insertTab(
                TabEntity(
                    id = firstTabId,
                    browserId = newBrowserId,
                    orderIndex = 0,
                    url = "",
                    title = "Home"
                )
            )
            repository.seedDefaultPinnedLinksIfEmpty(newBrowserId)
            reconcileNetworkProxyRouting(silent = true)
            syncDirectTimezoneAsync(newBrowserId)
        }

        val hwSummary = PrivacyFingerprintShield.summaryForSeed(initUa, initSeed, initLabel, initPhoneId)
        _events.tryEmit(
            BrowserActionEvent.Message("${chosenPreset.name} (${chosenPreset.platform.label}) • ${built.phoneProfile.deviceName} • $hwSummary")
        )
    }

    fun switchBrowser(browserId: String) {
        if (_activeBrowserId.value == browserId) return
        val target = _browserSessions.value.firstOrNull { it.id == browserId } ?: return
        _activeBrowserId.value = browserId
        webViewStore.pauseInactiveBrowsers(browserId)
        syncSanitizerHeaderProfileImmediately(target)
        TelegramAutomationBus.setAutoEnabled(getApplication(), target.autoEnabled)

        viewModelScope.launch(Dispatchers.IO) {
            repository.setActiveBrowser(browserId)
            repository.seedDefaultPinnedLinksIfEmpty(browserId)
            reconcileNetworkProxyRouting(silent = true)
            val tState = _tunnelStatesByBrowser.value[browserId]
            if (tState !is TunnelState.Connected) {
                if (target.proxyEnabled && target.isProxyConfigured) {
                    if (webViewStore.getTimezoneForBrowser(browserId).isBlank()) {
                        val creds = if (target.proxyHasCredentials) secureProxyStore.loadCredentials(browserId) else null
                        syncProxyTimezoneAsync(
                            browserId,
                            target.proxyHost,
                            target.proxyPort,
                            creds?.username.orEmpty(),
                            creds?.password.orEmpty(),
                            parseTunnelProtocol(target.proxyProtocol)
                        )
                    }
                } else if (webViewStore.getTimezoneForBrowser(browserId).isBlank()) {
                    syncDirectTimezoneAsync(browserId)
                }
            }
        }
    }

    fun closeBrowser(browserId: String) {
        val currentList = _browserSessions.value
        if (currentList.size <= 1) {
            clearBrowserData()
            return
        }
        val idx = currentList.indexOfFirst { it.id == browserId }
        if (idx < 0) return

        val remaining = currentList.filterNot { it.id == browserId }
        val wasActive = _activeBrowserId.value == browserId
        val newActiveId = if (wasActive) {
            remaining.getOrNull((idx - 1).coerceAtLeast(0))?.id ?: remaining.first().id
        } else {
            _activeBrowserId.value
        }

        _browserSessions.value = remaining
        _activeBrowserId.value = newActiveId
        if (wasActive) {
            remaining.firstOrNull { it.id == newActiveId }?.let { syncSanitizerHeaderProfileImmediately(it) }
        }

        tunnelManagers.remove(browserId)?.stopTunnel()
        _tunnelStatesByBrowser.update { it - browserId }
        _proxyStatesByBrowser.update { it - browserId }
        _utlsStatesByBrowser.update { it - browserId }
        secureProxyStore.clearCredentials(browserId)

        viewModelScope.launch(Dispatchers.Main) {
            webViewStore.deleteBrowserProfile(browserId)
        }
        viewModelScope.launch(Dispatchers.IO) {
            repository.deleteBrowser(browserId)
            repository.setActiveBrowser(newActiveId)
            if (wasActive) {
                val nextTarget = remaining.firstOrNull { it.id == newActiveId }
                TelegramAutomationBus.setAutoEnabled(getApplication(), nextTarget?.autoEnabled == true)
                reconcileNetworkProxyRouting(silent = true)
            }
        }
    }

    fun addTab(initialUrl: String = "") {
        val browser = currentBrowser() ?: return
        val normalized = if (initialUrl.isBlank()) "" else UrlUtils.normalizeInputToUrl(initialUrl)
        val tabId = UUID.randomUUID().toString()
        val newTab = TabSession(
            id = tabId,
            url = normalized,
            title = if (normalized.isBlank()) "Home" else UrlUtils.extractHost(normalized).ifBlank { normalized },
            loadRequestId = if (normalized.isNotBlank()) System.nanoTime() else 0L
        )
        val newTabs = browser.tabs + newTab
        val newIndex = newTabs.lastIndex

        updateBrowserInState(browser.id) {
            it.copy(tabs = newTabs, activeTabIndex = newIndex)
        }

        viewModelScope.launch(Dispatchers.IO) {
            repository.insertTab(
                TabEntity(
                    id = tabId,
                    browserId = browser.id,
                    orderIndex = newIndex,
                    url = normalized,
                    title = newTab.title
                )
            )
            repository.updateActiveTabIndex(browser.id, newIndex)
        }
    }

    fun openInNewTab(browserId: String, url: String) {
        val normalized = UrlUtils.normalizeInputToUrl(url)
        if (normalized.isBlank()) return
        val browser = _browserSessions.value.firstOrNull { it.id == browserId } ?: return
        val tabId = UUID.randomUUID().toString()
        val newTab = TabSession(
            id = tabId,
            url = normalized,
            title = UrlUtils.extractHost(normalized).ifBlank { normalized },
            loadRequestId = System.nanoTime()
        )
        val newTabs = browser.tabs + newTab
        val newIndex = newTabs.lastIndex
        updateBrowserInState(browserId) {
            it.copy(tabs = newTabs, activeTabIndex = newIndex)
        }
        viewModelScope.launch(Dispatchers.IO) {
            repository.insertTab(
                TabEntity(
                    id = tabId,
                    browserId = browserId,
                    orderIndex = newIndex,
                    url = normalized,
                    title = newTab.title
                )
            )
            repository.updateActiveTabIndex(browserId, newIndex)
        }
    }

    fun switchTab(tabIndex: Int) {
        val browser = currentBrowser() ?: return
        if (tabIndex !in browser.tabs.indices || browser.activeTabIndex == tabIndex) return
        updateBrowserInState(browser.id) { it.copy(activeTabIndex = tabIndex) }
        viewModelScope.launch(Dispatchers.IO) {
            repository.updateActiveTabIndex(browser.id, tabIndex)
        }
    }

    fun closeTab(tabIndex: Int) {
        val browser = currentBrowser() ?: return
        val targetTab = browser.tabs.getOrNull(tabIndex) ?: return

        if (browser.tabs.size <= 1) {
            val freshTabId = UUID.randomUUID().toString()
            val freshTab = TabSession(id = freshTabId, url = "", title = "Home")
            updateBrowserInState(browser.id) {
                it.copy(tabs = listOf(freshTab), activeTabIndex = 0)
            }
            viewModelScope.launch(Dispatchers.Main) {
                webViewStore.destroyTab(browser.id, targetTab.id)
            }
            viewModelScope.launch(Dispatchers.IO) {
                repository.deleteTab(targetTab.id)
                repository.insertTab(
                    TabEntity(
                        id = freshTabId,
                        browserId = browser.id,
                        orderIndex = 0,
                        url = "",
                        title = "Home"
                    )
                )
                repository.updateActiveTabIndex(browser.id, 0)
            }
            return
        }

        val remaining = browser.tabs.filterIndexed { index, _ -> index != tabIndex }
        val newActiveIndex = when {
            browser.activeTabIndex > tabIndex -> browser.activeTabIndex - 1
            browser.activeTabIndex >= remaining.size -> remaining.lastIndex
            else -> browser.activeTabIndex
        }.coerceAtLeast(0)

        updateBrowserInState(browser.id) {
            it.copy(tabs = remaining, activeTabIndex = newActiveIndex)
        }
        viewModelScope.launch(Dispatchers.Main) {
            webViewStore.destroyTab(browser.id, targetTab.id)
        }
        viewModelScope.launch(Dispatchers.IO) {
            repository.deleteTab(targetTab.id)
            repository.updateActiveTabIndex(browser.id, newActiveIndex)
        }
    }

    fun navigateToUrl(rawInput: String) {
        val browser = currentBrowser() ?: return
        val tab = browser.activeTab ?: return
        val normalized = UrlUtils.normalizeInputToUrl(rawInput)
        if (normalized.isBlank()) return

        val title = UrlUtils.extractHost(normalized).ifBlank { normalized }
        updateTabInState(browser.id, tab.id) {
            it.copy(
                url = normalized,
                title = title,
                isLoading = true,
                progress = 10,
                loadRequestId = System.nanoTime()
            )
        }
        viewModelScope.launch(Dispatchers.IO) {
            repository.updateTabUrlAndTitle(tab.id, normalized, title)
        }
    }

    fun goHome() {
        val browser = currentBrowser() ?: return
        val tab = browser.activeTab ?: return
        updateTabInState(browser.id, tab.id) {
            it.copy(
                url = "",
                title = "Home",
                isLoading = false,
                progress = 0,
                canGoBack = false,
                canGoForward = false,
                loadRequestId = 0L
            )
        }
        viewModelScope.launch(Dispatchers.Main) {
            webViewStore.destroyTab(browser.id, tab.id)
        }
        viewModelScope.launch(Dispatchers.IO) {
            repository.updateTabUrlAndTitle(tab.id, "", "Home")
        }
    }

    fun goBack(): Boolean {
        val browser = currentBrowser() ?: return false
        val tab = browser.activeTab ?: return false
        if (tab.url.isBlank()) return false
        if (webViewStore.goBack(browser.id, tab.id)) {
            return true
        }
        goHome()
        return true
    }

    fun goForward() {
        val browser = currentBrowser() ?: return
        val tab = browser.activeTab ?: return
        webViewStore.goForward(browser.id, tab.id)
    }

    fun reload() {
        val browser = currentBrowser() ?: return
        val tab = browser.activeTab ?: return
        if (tab.url.isNotBlank()) {
            webViewStore.reload(browser.id, tab.id)
        }
    }

    fun stopLoading() {
        val browser = currentBrowser() ?: return
        val tab = browser.activeTab ?: return
        webViewStore.stopLoading(browser.id, tab.id)
        updateTabInState(browser.id, tab.id) { it.copy(isLoading = false, progress = 100) }
    }

    fun onPageStarted(browserId: String, tabId: String, url: String) {
        updateTabInState(browserId, tabId) {
            it.copy(
                url = if (url.isNotBlank()) url else it.url,
                isLoading = true,
                progress = 15
            )
        }
    }

    fun onPageFinished(browserId: String, tabId: String, url: String, canGoBack: Boolean, canGoForward: Boolean) {
        val safeUrl = url.ifBlank { return }
        val fallbackTitle = UrlUtils.extractHost(safeUrl).ifBlank { safeUrl }
        updateTabInState(browserId, tabId) {
            it.copy(
                url = safeUrl,
                title = if (it.title == "Home" || it.title.isBlank()) fallbackTitle else it.title,
                isLoading = false,
                progress = 100,
                canGoBack = canGoBack,
                canGoForward = canGoForward
            )
        }
        viewModelScope.launch(Dispatchers.IO) {
            val currentTab = _browserSessions.value
                .firstOrNull { it.id == browserId }
                ?.tabs?.firstOrNull { it.id == tabId }
            repository.updateTabUrlAndTitle(tabId, safeUrl, currentTab?.title ?: fallbackTitle)
        }
        _pageFinishedEvents.tryEmit(browserId to safeUrl)
    }

    fun onUrlChanged(browserId: String, tabId: String, url: String, canGoBack: Boolean, canGoForward: Boolean) {
        updateTabInState(browserId, tabId) {
            it.copy(
                url = if (url.isNotBlank()) url else it.url,
                canGoBack = canGoBack,
                canGoForward = canGoForward
            )
        }
    }

    fun onTitleChanged(browserId: String, tabId: String, title: String) {
        if (title.isBlank()) return
        updateTabInState(browserId, tabId) { it.copy(title = title) }
        val currentUrl = _browserSessions.value
            .firstOrNull { it.id == browserId }
            ?.tabs?.firstOrNull { it.id == tabId }?.url.orEmpty()
        if (currentUrl.isNotBlank()) {
            viewModelScope.launch(Dispatchers.IO) {
                repository.updateTabUrlAndTitle(tabId, currentUrl, title)
            }
        }
    }

    fun onProgressChanged(browserId: String, tabId: String, progress: Int) {
        updateTabInState(browserId, tabId) {
            it.copy(progress = progress, isLoading = progress in 1..99)
        }
    }

    fun onMultiProfileStatus(supported: Boolean) {
        if (!supported && _multiProfileSupported.value) {
            _multiProfileSupported.value = false
            _events.tryEmit(BrowserActionEvent.MultiProfileUnavailable)
        }
    }

    fun setUserAgent(type: UserAgentType) {
        val browser = currentBrowser() ?: return
        val (uaString, label) = UserAgentProvider.generateUserAgent(type)
        val matchedPhoneId = PhoneCatalog.findMatchingProfile(uaString, label)?.id.orEmpty()
        val nextSeed = generateUniqueIdentitySeed()
        applyUserAgentInternal(browser.id, type, uaString, label, nextSeed, phoneProfileId = matchedPhoneId)
    }

    fun setPhoneProfile(profile: PhoneVersionProfile) {
        val browser = currentBrowser() ?: return
        val mappedType = UserAgentProvider.userAgentTypeForProfile(profile)
        val label = "${profile.osVersionLabel} • ${profile.deviceName}"
        val nextSeed = generateUniqueIdentitySeed()
        applyUserAgentInternal(browser.id, mappedType, profile.userAgent, label, nextSeed, phoneProfileId = profile.id)
    }

    fun setCustomUserAgentString(rawUa: String, label: String = "Custom UA") {
        val browser = currentBrowser() ?: return
        val cleaned = rawUa.trim()
        if (cleaned.isBlank()) {
            setUserAgent(UserAgentType.DEFAULT)
            return
        }
        val matchedPhoneId = PhoneCatalog.findMatchingProfile(cleaned, label)?.id.orEmpty()
        val nextSeed = generateUniqueIdentitySeed()
        applyUserAgentInternal(browser.id, UserAgentType.CUSTOM_PHONE, cleaned, label, nextSeed, phoneProfileId = matchedPhoneId)
    }

    fun randomizeDeviceIdentity() {
        val browser = currentBrowser() ?: return
        val currentSpec = PrivacyFingerprintShield.parseUaProfile(
            browser.customUserAgent,
            browser.identitySeed,
            browser.selectedProfileLabel,
            browser.phoneProfileId
        )
        val currentPreset = BrowserCatalog.inferPresetFromSession(
            browser.browserAppId,
            browser.customUserAgent,
            browser.selectedProfileLabel
        )
        val targetIsIos = currentPreset?.platform == BrowserPlatform.IOS || currentSpec.platform == "iOS"
        val pool = PhoneCatalog.profiles.filter { p ->
            !p.osFamily.isDesktop &&
                (if (targetIsIos) p.osFamily.isIos else !p.osFamily.isIos) &&
                !p.modelCode.equals(currentSpec.model, ignoreCase = true)
        }.ifEmpty {
            listOf(UserAgentProvider.pickRandomMobileProfile(excludeModelCode = currentSpec.model))
        }
        val profile = pool.random()
        val chosenPreset = currentPreset?.takeIf {
            if (profile.osFamily.isIos) it.platform == BrowserPlatform.IOS else it.platform == BrowserPlatform.ANDROID
        } ?: if (profile.osFamily.isIos) {
            BrowserCatalog.findById("safari_ios")
        } else {
            BrowserCatalog.defaultPreset()
        }
        val built = if (chosenPreset != null) {
            BrowserCatalog.buildIdentityForPhoneAndPreset(profile, chosenPreset)
        } else {
            null
        }
        val uaString = built?.userAgentString ?: profile.userAgent
        val mappedType = built?.userAgentType ?: UserAgentProvider.userAgentTypeForProfile(profile)
        val label = built?.profileLabel ?: "${profile.osVersionLabel} • ${profile.deviceName}"
        val newSeed = generateUniqueIdentitySeed()
        if (!browser.shieldEnabled) {
            updateBrowserInState(browser.id) { it.copy(shieldEnabled = true) }
            viewModelScope.launch(Dispatchers.IO) {
                repository.setBrowserShield(browser.id, true)
            }
        }
        applyUserAgentInternal(
            browserId = browser.id,
            type = mappedType,
            uaString = uaString,
            label = label,
            seed = newSeed,
            phoneProfileId = profile.id,
            forceShieldOn = true,
            customMessage = "Fake Device: $label (${PrivacyFingerprintShield.summaryForSeed(uaString, newSeed, label, profile.id)})"
        )
    }

    private fun applyUserAgentInternal(
        browserId: String,
        type: UserAgentType,
        uaString: String,
        label: String,
        seed: Long,
        phoneProfileId: String = "",
        forceShieldOn: Boolean = false,
        customMessage: String? = null
    ) {
        updateBrowserInState(browserId) {
            it.copy(
                userAgent = type,
                customUserAgent = uaString,
                selectedProfileLabel = label,
                identitySeed = seed,
                phoneProfileId = phoneProfileId,
                shieldEnabled = if (forceShieldOn) true else it.shieldEnabled
            )
        }
        val updatedBrowser = _browserSessions.value.firstOrNull { it.id == browserId }
        val effectiveShield = forceShieldOn || (updatedBrowser?.shieldEnabled ?: true)
        val effectiveDesktop = updatedBrowser?.desktopModeEnabled ?: false
        webViewStore.updateUserAgentForBrowser(browserId, uaString, seed, effectiveShield, label, phoneProfileId, effectiveDesktop)
        if (_activeBrowserId.value == browserId && updatedBrowser != null) {
            syncSanitizerHeaderProfileImmediately(updatedBrowser)
        }

        viewModelScope.launch(Dispatchers.IO) {
            repository.updateBrowserUserAgent(browserId, type.name, uaString, label, seed, phoneProfileId)
            if (_activeBrowserId.value == browserId) {
                reconcileNetworkProxyRouting(silent = true)
            }
            val latest = _browserSessions.value.firstOrNull { it.id == browserId }
            val activeTab = latest?.activeTab
            if (activeTab != null && activeTab.url.isNotBlank()) {
                kotlinx.coroutines.withContext(Dispatchers.Main) {
                    webViewStore.reload(browserId, activeTab.id)
                }
            }
        }
        val resolvedMessage = customMessage ?: if (effectiveShield) {
            "$label (${PrivacyFingerprintShield.summaryForSeed(uaString, seed, label, phoneProfileId)})"
        } else {
            "Device Identity: $label"
        }
        _events.tryEmit(BrowserActionEvent.Message(resolvedMessage))
    }

    fun togglePrivacyShield() {
        val browser = currentBrowser() ?: return
        val next = !browser.shieldEnabled
        updateBrowserInState(browser.id) { it.copy(shieldEnabled = next) }
        val updated = _browserSessions.value.firstOrNull { it.id == browser.id } ?: browser.copy(shieldEnabled = next)
        webViewStore.updatePrivacyShieldForBrowser(
            browser.id,
            next,
            BrowserIdentitySnapshot(
                browser.customUserAgent,
                browser.identitySeed,
                browser.selectedProfileLabel,
                browser.phoneProfileId,
                browser.desktopModeEnabled
            )
        )
        if (_activeBrowserId.value == browser.id) {
            syncSanitizerHeaderProfileImmediately(updated)
        }
        viewModelScope.launch(Dispatchers.IO) {
            repository.setBrowserShield(browser.id, next)
            if (_activeBrowserId.value == browser.id) {
                reconcileNetworkProxyRouting(silent = true)
            }
            val latest = _browserSessions.value.firstOrNull { it.id == browser.id }
            val activeTab = latest?.activeTab
            if (activeTab != null && activeTab.url.isNotBlank()) {
                kotlinx.coroutines.withContext(Dispatchers.Main) {
                    webViewStore.reload(browser.id, activeTab.id)
                }
            }
        }
        _events.tryEmit(
            BrowserActionEvent.Message(
                if (next) "${browser.name}: Shield ON" else "${browser.name}: Shield OFF"
            )
        )
    }

    fun toggleDesktopMode() {
        val browser = currentBrowser() ?: return
        val next = !browser.desktopModeEnabled
        updateBrowserInState(browser.id) { it.copy(desktopModeEnabled = next) }
        val updated = _browserSessions.value.firstOrNull { it.id == browser.id } ?: browser.copy(desktopModeEnabled = next)
        webViewStore.updateDesktopModeForBrowser(
            browserId = browser.id,
            desktopModeEnabled = next,
            privacyShieldEnabled = updated.shieldEnabled,
            identity = BrowserIdentitySnapshot(
                updated.customUserAgent,
                updated.identitySeed,
                updated.selectedProfileLabel,
                updated.phoneProfileId,
                next
            )
        )
        if (_activeBrowserId.value == browser.id) {
            syncSanitizerHeaderProfileImmediately(updated)
        }
        viewModelScope.launch(Dispatchers.IO) {
            repository.setBrowserDesktopMode(browser.id, next)
            if (_activeBrowserId.value == browser.id) {
                reconcileNetworkProxyRouting(silent = true)
            }
            val latest = _browserSessions.value.firstOrNull { it.id == browser.id }
            val activeTab = latest?.activeTab
            if (activeTab != null && activeTab.url.isNotBlank()) {
                kotlinx.coroutines.withContext(Dispatchers.Main) {
                    webViewStore.reload(browser.id, activeTab.id)
                }
            }
        }
        _events.tryEmit(
            BrowserActionEvent.Message(
                if (next) "${browser.name}: Desktop ON" else "${browser.name}: Desktop OFF"
            )
        )
    }

    fun toggleAutoSignup() {
        val browser = currentBrowser() ?: return
        val next = !browser.autoEnabled
        if (!next) {
            lastPreparedCycleId = -1L
            lastHandledSignupCycleId = -1L
            lastHandledOtpCycleKey = ""
        }
        updateBrowserInState(browser.id) { it.copy(autoEnabled = next) }
        TelegramAutomationBus.setAutoEnabled(getApplication(), next)
        webViewStore.updateAutoSignupForBrowser(browser.id, next)
        viewModelScope.launch(Dispatchers.IO) {
            repository.setBrowserAuto(browser.id, next)
        }
        _events.tryEmit(
            BrowserActionEvent.Message(
                if (next) "${browser.name}: Auto ON" else "${browser.name}: Auto OFF"
            )
        )
    }

    fun openAutomationSignupUrl(url: String) {
        val browser = currentBrowser()
        if (browser == null) {
            pendingAutomationUrl = url
            return
        }
        if (!browser.autoEnabled) return
        val currentCycle = TelegramAutomationBus.snapshot().cycleId
        if (currentCycle > 0L) {
            lastPreparedCycleId = currentCycle
        }
        val targetUrl = if (browser.desktopModeEnabled &&
            url.contains("instagram.com/accounts/signup", ignoreCase = true)
        ) {
            "https://www.instagram.com/accounts/emailsignup/"
        } else {
            url
        }
        isFinishingChainStep = false
        viewModelScope.launch {
            _clearInProgress.value = true
            clearSpecificBrowserOnly(browser.id)
            _clearInProgress.value = false
            navigateToUrl(targetUrl)
        }
    }

    fun notifyAutomationOtpReady() {
        val browser = currentBrowser() ?: return
        if (!browser.autoEnabled) return
        val tab = browser.activeTab ?: return
        webViewStore.triggerAutoStep(browser.id, tab.id)
    }

    fun requestOtpFromBridge() {
        val browser = currentBrowser() ?: return
        if (!browser.autoEnabled) return
        if (!TelegramAutomationBus.isTelegramOpen()) {
            _events.tryEmit(BrowserActionEvent.OpenTelegramVault("#@PayGoeasy_bot", popupMode = true))
        }
    }

    fun onHumanOrErrorFromBridge(reason: String) {
        val browser = currentBrowser() ?: return
        if (!browser.autoEnabled || isFinishingChainStep) return
        isFinishingChainStep = true
        val tState = _tunnelStatesByBrowser.value[browser.id]
        if (tState is TunnelState.Connected) {
            tunnelManagerFor(browser.id).markCurrentNodeFlagged()
        }
        viewModelScope.launch {
            runCatching {
                clearSpecificBrowserOnly(browser.id)
                TelegramAutomationBus.resetForNextAttempt(getApplication(), reason)
                _events.tryEmit(BrowserActionEvent.Message("$reason — restarting loop", isError = true))
                if (!TelegramAutomationBus.isTelegramOpen()) {
                    _events.tryEmit(BrowserActionEvent.OpenTelegramVault("#@Taskl1_bot", popupMode = true))
                }
            }
            isFinishingChainStep = false
        }
    }

    fun onSignupCompletedCandidateFromBridge(browserId: String) {
        val browser = _browserSessions.value.firstOrNull { it.id == browserId } ?: return
        if (!browser.autoEnabled || isFinishingChainStep) return
        viewModelScope.launch {
            val cookies = webViewStore.readCookies(browserId, "https://www.instagram.com/")
            if (!cookies.contains("sessionid=")) return@launch
            if (isFinishingChainStep) return@launch
            isFinishingChainStep = true
            runCatching {
                TelegramAutomationBus.saveCapturedCookies(getApplication(), cookies)
                clearSpecificBrowserOnly(browserId)
                _events.tryEmit(BrowserActionEvent.Message("Cookies captured — sending to Taskl1"))
                if (!TelegramAutomationBus.isTelegramOpen()) {
                    _events.tryEmit(BrowserActionEvent.OpenTelegramVault("#@Taskl1_bot", popupMode = true))
                }
            }
            isFinishingChainStep = false
        }
    }

    private suspend fun clearSpecificBrowserOnly(browserId: String) {
        runCatching {
            webViewStore.clearBrowserData(browserId)
            val freshTabId = UUID.randomUUID().toString()
            val freshTab = TabSession(id = freshTabId, url = "", title = "Home")
            updateBrowserInState(browserId) {
                it.copy(tabs = listOf(freshTab), activeTabIndex = 0)
            }
            kotlinx.coroutines.withContext(Dispatchers.IO) {
                repository.resetBrowserTabs(
                    browserId,
                    TabEntity(
                        id = freshTabId,
                        browserId = browserId,
                        orderIndex = 0,
                        url = "",
                        title = "Home"
                    )
                )
            }
        }
    }

    fun getCustomTunnelPool(): String {
        val id = _activeBrowserId.value.ifBlank { "global" }
        return tunnelManagerFor(id).getCustomPoolText()
    }

    fun saveCustomTunnelPool(rawText: String) {
        val id = _activeBrowserId.value.ifBlank { "global" }
        tunnelManagerFor(id).saveCustomPoolText(rawText)
        _events.tryEmit(
            BrowserActionEvent.Message(
                if (rawText.isBlank()) "Using built-in live IP pool" else "Custom IP pool saved for browser"
            )
        )
    }

    fun toggleTunnel() {
        val browser = currentBrowser() ?: return
        val browserId = browser.id
        val manager = tunnelManagerFor(browserId)
        val current = _tunnelStatesByBrowser.value[browserId] ?: TunnelState.Off
        if (current is TunnelState.Connected || current is TunnelState.Connecting) {
            disconnectTunnelForBrowser(browserId)
            return
        }
        if (!ProxyManager.isSupported()) {
            _events.tryEmit(BrowserActionEvent.Message("Tunnel proxy routing not supported on this WebView", isError = true))
            return
        }
        if (browser.proxyEnabled) {
            updateBrowserInState(browserId) { it.copy(proxyEnabled = false) }
            viewModelScope.launch(Dispatchers.IO) {
                repository.updateBrowserProxyEnabled(browserId, false)
            }
        }
        _events.tryEmit(BrowserActionEvent.Message("${browser.name}: Finding fast live IP..."))
        manager.startTunnel(
            onConnected = { localPort, node ->
                updateBrowserInState(browserId) { it.copy(freeIpEnabled = true) }
                val nodeGeo = PrivacyFingerprintShield.IpGeoOverride(
                    countryCode = node.countryCode,
                    city = node.city,
                    latitude = node.lat,
                    longitude = node.lon
                ).takeIf { it.isForeign }
                applyNetworkGeoToBrowser(browserId, node.timezone, nodeGeo, reloadIfGeoChanged = false)
                setBrowserProxyState(browserId, ProxyState.Applying(browserId))
                viewModelScope.launch(Dispatchers.IO) {
                    repository.setBrowserFreeIp(browserId, true)
                    if (_activeBrowserId.value == browserId) {
                        localHeaderSanitizerProxy.closeSocketsForBrowser(browserId)
                        reconcileNetworkProxyRouting(
                            silent = true,
                            forceRestartUtls = true,
                            onApplied = {
                                val latest = currentBrowser()
                                if (latest?.id == browserId && latest.activeTab != null && latest.activeTab!!.url.isNotBlank()) {
                                    webViewStore.reload(latest.id, latest.activeTab!!.id)
                                }
                                val countryPrefix = node.countryDisplay.takeIf { it.isNotBlank() }?.let { "$it • " }.orEmpty()
                                val tzTag = node.timezone.takeIf { it.isNotBlank() }?.let { " • $it" }.orEmpty()
                                val utlsTag = if (latest?.utlsEnabled == true) " • uTLS" else ""
                                _events.tryEmit(
                                    BrowserActionEvent.Message("${browser.name} IP: ${countryPrefix}${node.displayHostPort} (${node.protocol.label}, ${node.latencyMs}ms)$tzTag$utlsTag")
                                )
                            },
                            onError = { reason ->
                                manager.stopTunnel()
                                updateBrowserInState(browserId) { it.copy(freeIpEnabled = false) }
                                _events.tryEmit(BrowserActionEvent.Message("Tunnel proxy failed: $reason", isError = true))
                            }
                        )
                    }
                    verifyTunnelExitGeoAsync(browserId, localPort, node.timezone, node.countryCode)
                }
            },
            onError = { reason ->
                updateBrowserInState(browserId) { it.copy(freeIpEnabled = false) }
                _events.tryEmit(BrowserActionEvent.Message(reason, isError = true))
            }
        )
    }

    fun rotateTunnelIp() {
        val browser = currentBrowser() ?: return
        val browserId = browser.id
        val manager = tunnelManagerFor(browserId)
        manager.rotateIp(
            onRotated = { node, changeCount ->
                localHeaderSanitizerProxy.closeSocketsForBrowser(browserId)
                val nodeGeo = PrivacyFingerprintShield.IpGeoOverride(
                    countryCode = node.countryCode,
                    city = node.city,
                    latitude = node.lat,
                    longitude = node.lon
                ).takeIf { it.isForeign }
                applyNetworkGeoToBrowser(browserId, node.timezone, nodeGeo, reloadIfGeoChanged = false)
                val activeTunnel = _tunnelStatesByBrowser.value[browserId] as? TunnelState.Connected
                viewModelScope.launch(Dispatchers.IO) {
                    if (_activeBrowserId.value == browserId) {
                        reconcileNetworkProxyRouting(
                            silent = true,
                            forceRestartUtls = true,
                            onApplied = {
                                val latest = currentBrowser()
                                if (latest?.id == browserId && latest.activeTab != null && latest.activeTab!!.url.isNotBlank()) {
                                    webViewStore.reload(latest.id, latest.activeTab!!.id)
                                }
                            }
                        )
                    }
                    if (activeTunnel != null) {
                        verifyTunnelExitGeoAsync(browserId, activeTunnel.localHttpPort, node.timezone, node.countryCode)
                    }
                }
                val countryPrefix = node.countryDisplay.takeIf { it.isNotBlank() }?.let { "$it • " }.orEmpty()
                val tzTag = node.timezone.takeIf { it.isNotBlank() }?.let { " • $it" }.orEmpty()
                _events.tryEmit(
                    BrowserActionEvent.Message("${browser.name} IP #$changeCount: ${countryPrefix}${node.displayHostPort} (${node.protocol.label})$tzTag")
                )
            },
            onError = { reason ->
                _events.tryEmit(BrowserActionEvent.Message(reason, isError = true))
            }
        )
    }

    private suspend fun verifyTunnelExitGeoAsync(
        browserId: String,
        localTunnelPort: Int,
        initialTz: String,
        initialCountryCode: String
    ) {
        if (localTunnelPort !in 1..65535) return
        val exitMeta = tunnelManagerFor(browserId).resolveExitGeoViaHttpProxy("127.0.0.1", localTunnelPort) ?: return
        val exitTz = exitMeta.timezone.trim()
        val exitCountry = exitMeta.countryCode.trim().uppercase()
        if (exitTz.isBlank() && exitCountry.isBlank()) return
        val exitGeo = PrivacyFingerprintShield.IpGeoOverride(
            countryCode = exitCountry,
            city = exitMeta.city,
            latitude = exitMeta.lat,
            longitude = exitMeta.lon
        ).takeIf { it.isForeign }
        if (exitTz != initialTz.trim() || !exitCountry.equals(initialCountryCode.trim(), ignoreCase = true)) {
            applyNetworkGeoToBrowser(browserId, exitTz, exitGeo, reloadIfGeoChanged = true)
        }
    }

    private fun disconnectTunnelForBrowser(browserId: String, silent: Boolean = false) {
        tunnelManagerFor(browserId).stopTunnel()
        localHeaderSanitizerProxy.closeSocketsForBrowser(browserId)
        updateBrowserInState(browserId) { it.copy(freeIpEnabled = false) }
        val browser = _browserSessions.value.firstOrNull { it.id == browserId }
        viewModelScope.launch(Dispatchers.IO) {
            repository.setBrowserFreeIp(browserId, false)
            if (browser != null && browser.proxyEnabled && browser.isProxyConfigured) {
                val creds = if (browser.proxyHasCredentials) secureProxyStore.loadCredentials(browserId) else null
                syncProxyTimezoneAsync(
                    browserId,
                    browser.proxyHost,
                    browser.proxyPort,
                    creds?.username.orEmpty(),
                    creds?.password.orEmpty(),
                    parseTunnelProtocol(browser.proxyProtocol)
                )
            } else {
                syncDirectTimezoneAsync(browserId)
            }
            if (_activeBrowserId.value == browserId) {
                reconcileNetworkProxyRouting(silent = true, forceRestartUtls = true)
            }
        }
        if (!silent) {
            val bName = browser?.name ?: "Browser"
            _events.tryEmit(BrowserActionEvent.Message("$bName: Free IP disconnected"))
        }
    }

    private fun applyNetworkGeoToBrowser(
        browserId: String,
        timezoneId: String,
        ipGeo: PrivacyFingerprintShield.IpGeoOverride?,
        reloadIfGeoChanged: Boolean = false,
        baselineTz: String? = null,
        baselineCountry: String? = null
    ) {
        val browser = _browserSessions.value.firstOrNull { it.id == browserId } ?: return
        val prevTz = baselineTz ?: webViewStore.getTimezoneForBrowser(browserId)
        val prevCountry = baselineCountry ?: webViewStore.getIpGeoForBrowser(browserId)?.countryCode.orEmpty()
        val cleanTz = timezoneId.trim()
        val newCountry = ipGeo?.countryCode.orEmpty().trim().uppercase()

        webViewStore.setNetworkGeoMetadata(browserId, cleanTz, ipGeo)
        if (_activeBrowserId.value == browserId) {
            localHeaderSanitizerProxy.activeProfile = localHeaderSanitizerProxy.activeProfile.copy(
                acceptLanguage = webViewStore.acceptLanguageHeaderForBrowser(browserId)
            )
        }

        val tzDiffers = cleanTz.isNotBlank() &&
            !prevTz.equals(cleanTz, ignoreCase = true) &&
            !(prevTz.isBlank() && cleanTz.equals("Asia/Dhaka", ignoreCase = true))
        val countryDiffers = newCountry.isNotBlank() &&
            !prevCountry.equals(newCountry, ignoreCase = true) &&
            !(prevCountry.isBlank() && newCountry.equals("BD", ignoreCase = true))
        val droppedForeignToLocal = (prevTz.isNotBlank() && !prevTz.equals("Asia/Dhaka", ignoreCase = true) && (cleanTz.isBlank() || cleanTz.equals("Asia/Dhaka", ignoreCase = true))) ||
            (prevCountry.isNotBlank() && !prevCountry.equals("BD", ignoreCase = true) && (newCountry.isBlank() || newCountry.equals("BD", ignoreCase = true)))

        val identity = BrowserIdentitySnapshot(
            browser.customUserAgent,
            browser.identitySeed,
            browser.selectedProfileLabel,
            browser.phoneProfileId,
            browser.desktopModeEnabled
        )
        viewModelScope.launch(Dispatchers.Main) {
            webViewStore.updateNetworkGeoForBrowser(
                browserId = browserId,
                timezoneId = cleanTz,
                ipGeo = ipGeo,
                privacyShieldEnabled = browser.shieldEnabled,
                identity = identity
            )
            if (reloadIfGeoChanged && (tzDiffers || countryDiffers || droppedForeignToLocal) && _activeBrowserId.value == browserId) {
                val latest = currentBrowser()
                val activeTab = latest?.activeTab
                if (latest?.id == browserId && activeTab != null && activeTab.url.isNotBlank()) {
                    webViewStore.reload(latest.id, activeTab.id)
                }
            }
        }
    }

    private fun syncDirectTimezoneAsync(browserId: String) {
        val beforeTz = webViewStore.getTimezoneForBrowser(browserId)
        val beforeCountry = webViewStore.getIpGeoForBrowser(browserId)?.countryCode.orEmpty()
        applyNetworkGeoToBrowser(browserId, "", null, reloadIfGeoChanged = false)
        viewModelScope.launch(Dispatchers.IO) {
            val meta = tunnelManagerFor(browserId).resolveDirectGeo()
            if (meta != null) {
                val tz = meta.timezone.trim()
                val geo = PrivacyFingerprintShield.IpGeoOverride(
                    countryCode = meta.countryCode,
                    city = meta.city,
                    latitude = meta.lat,
                    longitude = meta.lon
                ).takeIf { it.countryCode.isNotBlank() }
                applyNetworkGeoToBrowser(
                    browserId = browserId,
                    timezoneId = tz,
                    ipGeo = geo,
                    reloadIfGeoChanged = true,
                    baselineTz = beforeTz,
                    baselineCountry = beforeCountry
                )
            } else if (beforeTz.isNotBlank() || beforeCountry.isNotBlank()) {
                applyNetworkGeoToBrowser(
                    browserId = browserId,
                    timezoneId = "",
                    ipGeo = null,
                    reloadIfGeoChanged = true,
                    baselineTz = beforeTz,
                    baselineCountry = beforeCountry
                )
            }
        }
    }

    private fun syncProxyTimezoneAsync(
        browserId: String,
        host: String,
        port: Int = 0,
        username: String = "",
        password: String = "",
        protocol: TunnelProtocol = TunnelProtocol.HTTP
    ) {
        val beforeTz = webViewStore.getTimezoneForBrowser(browserId)
        val beforeCountry = webViewStore.getIpGeoForBrowser(browserId)?.countryCode.orEmpty()
        applyNetworkGeoToBrowser(browserId, "", null, reloadIfGeoChanged = false)
        viewModelScope.launch(Dispatchers.IO) {
            val manager = tunnelManagerFor(browserId)
            val meta = if (port in 1..65535) {
                when (protocol) {
                    TunnelProtocol.SOCKS5 ->
                        manager.resolveExitGeoViaSocks5Proxy(host, port, username, password)
                            ?: manager.resolveExitGeoViaHttpProxy(host, port, username, password)
                            ?: manager.resolveProxyGeo(host)
                    TunnelProtocol.HTTPS ->
                        manager.resolveExitGeoViaHttpsProxy(host, port, username, password)
                            ?: manager.resolveExitGeoViaHttpProxy(host, port, username, password)
                            ?: manager.resolveProxyGeo(host)
                    TunnelProtocol.HTTP ->
                        manager.resolveExitGeoViaHttpProxy(host, port, username, password)
                            ?: manager.resolveExitGeoViaSocks5Proxy(host, port, username, password)
                            ?: manager.resolveProxyGeo(host)
                }
            } else {
                manager.resolveProxyGeo(host)
            }
            val tz = meta?.timezone?.trim().orEmpty()
            val geo = if (meta != null) {
                PrivacyFingerprintShield.IpGeoOverride(
                    countryCode = meta.countryCode,
                    city = meta.city,
                    latitude = meta.lat,
                    longitude = meta.lon
                ).takeIf { it.isForeign }
            } else {
                null
            }
            applyNetworkGeoToBrowser(
                browserId = browserId,
                timezoneId = tz,
                ipGeo = geo,
                reloadIfGeoChanged = true,
                baselineTz = beforeTz,
                baselineCountry = beforeCountry
            )
        }
    }

    fun clearBrowserData() {
        val browser = currentBrowser() ?: return
        if (_clearInProgress.value) return
        _clearInProgress.value = true

        viewModelScope.launch {
            runCatching {
                webViewStore.clearBrowserData(browser.id)
            }.onSuccess {
                val freshTabId = UUID.randomUUID().toString()
                val freshTab = TabSession(id = freshTabId, url = "", title = "Home")
                updateBrowserInState(browser.id) {
                    it.copy(tabs = listOf(freshTab), activeTabIndex = 0)
                }
                viewModelScope.launch(Dispatchers.IO) {
                    repository.resetBrowserTabs(
                        browser.id,
                        TabEntity(
                            id = freshTabId,
                            browserId = browser.id,
                            orderIndex = 0,
                            url = "",
                            title = "Home"
                        )
                    )
                }
                _events.tryEmit(BrowserActionEvent.Message("${browser.name} data cleared"))
            }.onFailure {
                _events.tryEmit(BrowserActionEvent.Message("Couldn't clear browser data", isError = true))
            }
            _clearInProgress.value = false
        }
    }

    fun copyAllCookies() {
        val browser = currentBrowser() ?: return
        val tab = browser.activeTab ?: return
        if (tab.url.isBlank()) {
            _events.tryEmit(BrowserActionEvent.Message("No cookies on Home page"))
            return
        }
        viewModelScope.launch {
            val cookies = webViewStore.readCookies(browser.id, tab.url)
            if (cookies.isBlank()) {
                _events.tryEmit(BrowserActionEvent.Message("No cookies found for this site"))
            } else {
                copyToClipboard("PopUp Cookies", cookies)
                _events.tryEmit(BrowserActionEvent.Message("All cookies copied to clipboard"))
            }
        }
    }

    fun copyCookieKey() {
        val browser = currentBrowser() ?: return
        val tab = browser.activeTab ?: return
        if (tab.url.isBlank()) {
            _events.tryEmit(BrowserActionEvent.Message("No cookies on Home page"))
            return
        }
        val targetKey = appSettings.value.cookieKey.ifBlank { "c_user" }
        viewModelScope.launch {
            val cookies = webViewStore.readCookies(browser.id, tab.url)
            val value = UrlUtils.extractCookieValue(cookies, targetKey)
            if (value == null) {
                _events.tryEmit(BrowserActionEvent.Message("Cookie key '$targetKey' not found", isError = true))
            } else {
                copyToClipboard(targetKey, value)
                _events.tryEmit(BrowserActionEvent.Message("Copied $value to clipboard"))
            }
        }
    }

    fun setCookieKey(rawKey: String) {
        val cleaned = rawKey.trim().ifBlank { "c_user" }
        viewModelScope.launch(Dispatchers.IO) {
            repository.setCookieKey(cleaned)
        }
        _events.tryEmit(BrowserActionEvent.Message("Cookie key set to '$cleaned'"))
    }

    fun setSaveConfig(
        fileUri: String,
        format: String,
        separator: String,
        columns: List<SaveColumnConfig>,
        removeDuplicates: Boolean
    ) {
        viewModelScope.launch(Dispatchers.IO) {
            repository.updateSaveConfig(fileUri, format, separator, columns, removeDuplicates)
        }
        _events.tryEmit(BrowserActionEvent.Message("Save settings configured"))
    }

    fun resetSaveConfig() {
        viewModelScope.launch(Dispatchers.IO) {
            repository.updateSaveConfig(
                fileUri = "",
                format = "txt",
                separator = "|",
                columns = defaultSaveColumns(),
                removeDuplicates = true
            )
        }
        _events.tryEmit(BrowserActionEvent.Message("Save settings reset"))
    }

    fun saveToFile() {
        val browser = currentBrowser() ?: return
        val tab = browser.activeTab ?: return
        val settings = appSettings.value

        if (!settings.isSaveConfigured) {
            _events.tryEmit(BrowserActionEvent.Message("Configure save settings first (long-press)"))
            _events.tryEmit(BrowserActionEvent.OpenSaveSettings)
            return
        }

        if (tab.url.isBlank()) {
            _events.tryEmit(BrowserActionEvent.Message("No cookies on Home page"))
            return
        }

        viewModelScope.launch {
            val cookies = webViewStore.readCookies(browser.id, tab.url)
            val keyName = settings.cookieKey.ifBlank { "c_user" }
            val keyValue = UrlUtils.extractCookieValue(cookies, keyName)

            val result = kotlinx.coroutines.withContext(Dispatchers.IO) {
                ExportManager.saveRecord(
                    context = getApplication(),
                    fileUriString = settings.saveFileUri,
                    format = settings.saveFileFormat,
                    separator = settings.saveSeparator,
                    columns = settings.saveColumns,
                    removeDuplicates = settings.saveRemoveDuplicates,
                    cookieKeyValue = keyValue,
                    allCookies = cookies
                )
            }

            when (result) {
                is ExportManager.SaveResult.Success -> {
                    val msg = if (result.replacedDuplicate) "Saved ✓ (updated existing)" else "Saved ✓"
                    _events.tryEmit(BrowserActionEvent.Message(msg))
                }
                is ExportManager.SaveResult.Error -> {
                    _events.tryEmit(BrowserActionEvent.Message(result.message, isError = true))
                }
            }
        }
    }

    fun setProxy(rawInput: String) {
        val browser = currentBrowser() ?: return
        val browserId = browser.id
        val trimmed = rawInput.trim()
        if (trimmed.isEmpty()) {
            clearProxyConfig()
            return
        }
        val parsed = ProxyParser.parse(trimmed)
        if (parsed == null) {
            _events.tryEmit(BrowserActionEvent.Message("Use host:port, host:port:user:pass, or socks5://user:pass@host:port", isError = true))
            return
        }

        val credsSaved = if (parsed.hasCredentials) {
            secureProxyStore.saveCredentials(browserId, parsed.username, parsed.password)
        } else {
            secureProxyStore.clearCredentials(browserId)
            true
        }
        if (!credsSaved) {
            _events.tryEmit(BrowserActionEvent.Message("Couldn't save proxy credentials securely", isError = true))
            return
        }

        val tState = _tunnelStatesByBrowser.value[browserId] ?: TunnelState.Off
        if (tState !is TunnelState.Off) {
            tunnelManagerFor(browserId).stopTunnel()
        }
        localHeaderSanitizerProxy.closeSocketsForBrowser(browserId)

        updateBrowserInState(browserId) {
            it.copy(
                proxyHost = parsed.host,
                proxyPort = parsed.port,
                proxyHasCredentials = parsed.hasCredentials,
                proxyProtocol = parsed.protocol.name,
                proxyEnabled = true,
                freeIpEnabled = false
            )
        }
        viewModelScope.launch(Dispatchers.IO) {
            repository.setBrowserFreeIp(browserId, false)
            repository.updateBrowserProxy(
                browserId,
                parsed.host,
                parsed.port,
                parsed.hasCredentials,
                enabled = true,
                protocol = parsed.protocol.name
            )
            if (_activeBrowserId.value == browserId) {
                reconcileNetworkProxyRouting(silent = false, forceRestartUtls = true)
            }
            syncProxyTimezoneAsync(browserId, parsed.host, parsed.port, parsed.username, parsed.password, parsed.protocol)
        }
    }

    fun clearProxyConfig() {
        val browser = currentBrowser() ?: return
        val browserId = browser.id
        val tState = _tunnelStatesByBrowser.value[browserId] ?: TunnelState.Off
        if (tState !is TunnelState.Off) {
            tunnelManagerFor(browserId).stopTunnel()
        }
        localHeaderSanitizerProxy.closeSocketsForBrowser(browserId)
        secureProxyStore.clearCredentials(browserId)
        updateBrowserInState(browserId) {
            it.copy(
                proxyHost = "",
                proxyPort = 0,
                proxyHasCredentials = false,
                proxyProtocol = TunnelProtocol.HTTP.name,
                proxyEnabled = false,
                freeIpEnabled = false
            )
        }
        setBrowserProxyState(browserId, ProxyState.Disabled)
        viewModelScope.launch(Dispatchers.IO) {
            repository.setBrowserFreeIp(browserId, false)
            repository.updateBrowserProxy(browserId, "", 0, hasCredentials = false, enabled = false, protocol = TunnelProtocol.HTTP.name)
            if (_activeBrowserId.value == browserId) {
                reconcileNetworkProxyRouting(silent = true, forceRestartUtls = true)
            }
            syncDirectTimezoneAsync(browserId)
        }
        _events.tryEmit(BrowserActionEvent.Message("${browser.name}: Proxy cleared"))
    }

    fun toggleProxy() {
        val browser = currentBrowser() ?: return
        val browserId = browser.id
        if (!ProxyManager.isSupported()) {
            setBrowserProxyState(browserId, ProxyState.Unsupported)
            _events.tryEmit(BrowserActionEvent.Message("Proxy override not supported", isError = true))
            return
        }
        if (!browser.isProxyConfigured) {
            _events.tryEmit(BrowserActionEvent.Message("Configure a proxy for ${browser.name} first"))
            _events.tryEmit(BrowserActionEvent.OpenProxySettings)
            return
        }
        val tState = _tunnelStatesByBrowser.value[browserId] ?: TunnelState.Off
        if (tState !is TunnelState.Off) {
            tunnelManagerFor(browserId).stopTunnel()
        }
        localHeaderSanitizerProxy.closeSocketsForBrowser(browserId)
        val nextEnabled = !browser.proxyEnabled
        updateBrowserInState(browserId) {
            it.copy(proxyEnabled = nextEnabled, freeIpEnabled = false)
        }
        viewModelScope.launch(Dispatchers.IO) {
            repository.setBrowserFreeIp(browserId, false)
            repository.updateBrowserProxyEnabled(browserId, nextEnabled)
            if (_activeBrowserId.value == browserId) {
                if (nextEnabled) {
                    val creds = if (browser.proxyHasCredentials) secureProxyStore.loadCredentials(browserId) else null
                    syncProxyTimezoneAsync(
                        browserId,
                        browser.proxyHost,
                        browser.proxyPort,
                        creds?.username.orEmpty(),
                        creds?.password.orEmpty(),
                        parseTunnelProtocol(browser.proxyProtocol)
                    )
                    reconcileNetworkProxyRouting(silent = false, forceRestartUtls = true)
                } else {
                    syncDirectTimezoneAsync(browserId)
                    reconcileNetworkProxyRouting(silent = true, forceRestartUtls = true)
                    _events.tryEmit(BrowserActionEvent.Message("${browser.name}: Proxy disabled"))
                }
            } else {
                refreshBackgroundBrowserStatusIndicators(
                    _browserSessions.value.firstOrNull { it.id == browserId } ?: browser,
                    utlsEngineManager.isCaTrustedBySystem()
                )
            }
        }
    }

    fun currentUtlsProfileKey(): String {
        val b = currentBrowser()
        return if (b != null) {
            UtlsEngineManager.mapProfileKey(b.customUserAgent, b.selectedProfileLabel, b.phoneProfileId)
        } else {
            "chrome"
        }
    }

    fun markPendingUtlsCaInstall() {
        pendingAutoEnableUtlsAfterCa = true
    }

    suspend fun prepareUtlsCaInstallAction() = utlsEngineManager.prepareCaInstallAction()

    fun refreshUtlsCaStatus() {
        viewModelScope.launch(Dispatchers.IO) {
            val status = utlsEngineManager.refreshStatus()
            val active = currentBrowser()
            val caTrusted = utlsEngineManager.isCaTrustedBySystem()
            if (active != null && pendingAutoEnableUtlsAfterCa && caTrusted) {
                pendingAutoEnableUtlsAfterCa = false
                updateBrowserInState(active.id) { it.copy(utlsEnabled = true) }
                repository.setBrowserUtls(active.id, true)
                reconcileNetworkProxyRouting(silent = false)
            } else if (active != null && active.utlsEnabled) {
                reconcileNetworkProxyRouting(silent = true)
            } else if (active != null) {
                setBrowserUtlsState(active.id, status)
            }
        }
    }

    fun toggleUtlsEngine() {
        val browser = currentBrowser() ?: return
        val browserId = browser.id
        if (!utlsEngineManager.isNativeSupported()) {
            _events.tryEmit(BrowserActionEvent.Message("uTLS binary requires an arm64-v8a device", isError = true))
            return
        }
        val next = !browser.utlsEnabled
        updateBrowserInState(browserId) { it.copy(utlsEnabled = next) }
        viewModelScope.launch(Dispatchers.IO) {
            repository.setBrowserUtls(browserId, next)
            if (_activeBrowserId.value == browserId) {
                reconcileNetworkProxyRouting(
                    silent = false,
                    onApplied = {
                        val latest = currentBrowser()
                        if (latest?.id == browserId && latest.activeTab != null && latest.activeTab!!.url.isNotBlank()) {
                            webViewStore.reload(latest.id, latest.activeTab!!.id)
                        }
                    }
                )
                if (!next) {
                    _events.tryEmit(BrowserActionEvent.Message("${browser.name}: uTLS OFF"))
                }
            }
        }
    }

    private suspend fun reconcileNetworkProxyRouting(
        silent: Boolean = true,
        forceRestartUtls: Boolean = false,
        onApplied: (() -> Unit)? = null,
        onError: ((String) -> Unit)? = null
    ) = routingMutex.withLock {
        val browser = currentBrowser() ?: return@withLock
        val browserId = browser.id
        val tState = _tunnelStatesByBrowser.value[browserId] ?: TunnelState.Off
        val resolvedUaForSpec = if (browser.desktopModeEnabled) {
            webViewStore.effectiveUserAgentForBrowser(browser.customUserAgent, browser.shieldEnabled, true)
        } else {
            browser.customUserAgent
        }
        val spec = PrivacyFingerprintShield.parseUaProfile(
            resolvedUaForSpec,
            browser.identitySeed,
            browser.selectedProfileLabel,
            browser.phoneProfileId
        )
        val effectiveUa = if (browser.shieldEnabled && (browser.customUserAgent.isNotBlank() || browser.desktopModeEnabled)) {
            webViewStore.effectiveUserAgentForBrowser(browser.customUserAgent, true, browser.desktopModeEnabled)
        } else {
            ""
        }

        val (upstreamUrl, upstreamMode, upstreamHost, upstreamPort, upstreamUser, upstreamPass, upstreamLabel) =
            resolveUpstreamForBrowser(browser)

        val profileKey = UtlsEngineManager.mapProfileKey(
            resolvedUaForSpec,
            browser.selectedProfileLabel,
            browser.phoneProfileId
        )
        val caTrusted = utlsEngineManager.isCaTrustedBySystem()

        var utlsError: String? = null
        val utlsPort: Int = if (browser.utlsEnabled && utlsEngineManager.isNativeSupported()) {
            val started = utlsEngineManager.startOrUpdate(
                profileKey = profileKey,
                upstreamUrl = upstreamUrl,
                upstreamLabel = upstreamLabel,
                browserId = browserId,
                forceRestart = forceRestartUtls
            )
            started.getOrElse { err ->
                utlsError = err.message ?: "uTLS failed"
                0
            }
        } else {
            utlsEngineManager.stop()
            0
        }

        if (utlsPort > 0) {
            setBrowserUtlsState(browserId, UtlsEngineState.Active(utlsPort, profileKey, upstreamLabel, caTrusted))
        } else if (!utlsEngineManager.isNativeSupported()) {
            setBrowserUtlsState(browserId, UtlsEngineState.Unavailable)
        } else if (utlsError != null) {
            setBrowserUtlsState(browserId, UtlsEngineState.Error(utlsError!!))
            updateBrowserInState(browserId) { it.copy(utlsEnabled = false) }
            repository.setBrowserUtls(browserId, false)
        } else {
            setBrowserUtlsState(browserId, UtlsEngineState.Off(caTrusted))
        }

        val shouldUseLocalSanitizer = browser.shieldEnabled || utlsPort > 0 || upstreamMode != UpstreamRoutingMode.DIRECT
        if (shouldUseLocalSanitizer && ProxyManager.isSupported()) {
            val isAppleSafari = spec.platform == "iOS" || (spec.platform == "macOS" && spec.jsVendor.contains("Apple"))
            val chOverrides = if (browser.shieldEnabled) {
                PrivacyFingerprintShield.buildSanitizedClientHintHeaders(spec)
            } else {
                emptyMap()
            }
            localHeaderSanitizerProxy.activeProfile = RequestSanitizerProfile(
                browserId = browserId,
                shieldEnabled = browser.shieldEnabled,
                userAgent = effectiveUa,
                acceptLanguage = webViewStore.acceptLanguageHeaderForBrowser(browserId),
                isAppleSafari = isAppleSafari,
                isFirefox = spec.isFirefox,
                upstreamMode = upstreamMode,
                upstreamHost = upstreamHost,
                upstreamPort = upstreamPort,
                upstreamUsername = upstreamUser,
                upstreamPassword = upstreamPass,
                utlsLocalPort = utlsPort,
                clientHintOverrides = chOverrides
            )
            val sanitizerPort = localHeaderSanitizerProxy.ensureStarted()
            webViewStore.setLocalMitmAllowedForBrowser(browserId, true)

            applyGlobalProxy(
                host = "127.0.0.1",
                port = sanitizerPort,
                browserId = browserId,
                markProxyActive = upstreamMode != UpstreamRoutingMode.DIRECT && tState !is TunnelState.Connected,
                silent = true,
                onApplied = {
                    if (!silent) {
                        when {
                            utlsError != null -> _events.tryEmit(
                                BrowserActionEvent.Message("uTLS error: $utlsError", isError = true)
                            )
                            utlsPort > 0 -> _events.tryEmit(
                                BrowserActionEvent.Message(
                                    "${browser.name}: uTLS ON (${UtlsEngineManager.profileDisplayLabel(profileKey)}) • $upstreamLabel"
                                )
                            )
                            upstreamMode != UpstreamRoutingMode.DIRECT -> _events.tryEmit(
                                BrowserActionEvent.Message("${browser.name}: Proxy active ($upstreamLabel)")
                            )
                            else -> _events.tryEmit(
                                BrowserActionEvent.Message("${browser.name}: Shield headers synced")
                            )
                        }
                    }
                    onApplied?.invoke()
                },
                onError = onError
            )
            return@withLock
        }

        webViewStore.setLocalMitmAllowedForBrowser(browserId, false)
        if (!silent && utlsError != null) {
            _events.tryEmit(BrowserActionEvent.Message("uTLS error: $utlsError", isError = true))
        }
        if (upstreamMode != UpstreamRoutingMode.DIRECT && upstreamHost.isNotBlank() && upstreamPort in 1..65535) {
            applyGlobalProxy(
                host = upstreamHost,
                port = upstreamPort,
                browserId = browserId,
                markProxyActive = tState !is TunnelState.Connected,
                silent = silent,
                onApplied = onApplied,
                onError = onError
            )
        } else {
            ProxyManager.clearProxy(mainExecutor) {
                setBrowserProxyState(
                    browserId,
                    if (ProxyManager.isSupported()) ProxyState.Disabled else ProxyState.Unsupported
                )
                onApplied?.invoke()
            }
        }
    }

    private fun parseTunnelProtocol(raw: String): TunnelProtocol {
        return TunnelProtocol.entries.firstOrNull { it.name.equals(raw.trim(), ignoreCase = true) }
            ?: TunnelProtocol.HTTP
    }

    private fun resolveUpstreamForBrowser(browser: BrowserSession): UpstreamResolved {
        val tState = _tunnelStatesByBrowser.value[browser.id] ?: TunnelState.Off
        return when {
            tState is TunnelState.Connected -> UpstreamResolved(
                utlsUrl = "http://127.0.0.1:${tState.localHttpPort}",
                mode = UpstreamRoutingMode.UPSTREAM_HTTP_PROXY,
                host = "127.0.0.1",
                port = tState.localHttpPort,
                user = "",
                pass = "",
                label = "Free IP (${tState.activeNode.displayHostPort})"
            )
            browser.proxyEnabled && browser.isProxyConfigured -> {
                val creds = if (browser.proxyHasCredentials) secureProxyStore.loadCredentials(browser.id) else null
                val proto = parseTunnelProtocol(browser.proxyProtocol)
                val routingMode = when (proto) {
                    TunnelProtocol.SOCKS5 -> UpstreamRoutingMode.UPSTREAM_SOCKS5_PROXY
                    TunnelProtocol.HTTPS -> UpstreamRoutingMode.UPSTREAM_HTTPS_PROXY
                    TunnelProtocol.HTTP -> UpstreamRoutingMode.UPSTREAM_HTTP_PROXY
                }
                val url = UtlsEngineManager.buildUpstreamProxyUrl(
                    host = browser.proxyHost,
                    port = browser.proxyPort,
                    username = creds?.username.orEmpty(),
                    password = creds?.password.orEmpty(),
                    protocol = proto
                )
                val displayLabel = if (proto != TunnelProtocol.HTTP) {
                    "${proto.name.lowercase()}://${browser.proxyHost}:${browser.proxyPort}"
                } else {
                    "${browser.proxyHost}:${browser.proxyPort}"
                }
                UpstreamResolved(
                    utlsUrl = url,
                    mode = routingMode,
                    host = browser.proxyHost,
                    port = browser.proxyPort,
                    user = creds?.username.orEmpty(),
                    pass = creds?.password.orEmpty(),
                    label = displayLabel
                )
            }
            else -> UpstreamResolved(
                utlsUrl = "",
                mode = UpstreamRoutingMode.DIRECT,
                host = "",
                port = 0,
                user = "",
                pass = "",
                label = "Direct"
            )
        }
    }

    private data class UpstreamResolved(
        val utlsUrl: String,
        val mode: UpstreamRoutingMode,
        val host: String,
        val port: Int,
        val user: String,
        val pass: String,
        val label: String
    )

    private fun applyGlobalProxy(
        host: String,
        port: Int,
        browserId: String,
        markProxyActive: Boolean,
        silent: Boolean,
        onApplied: (() -> Unit)? = null,
        onError: ((String) -> Unit)? = null
    ) {
        if (!ProxyManager.isSupported()) {
            setBrowserProxyState(browserId, ProxyState.Unsupported)
            onError?.invoke("Proxy override not supported")
            return
        }
        if (markProxyActive) {
            setBrowserProxyState(browserId, ProxyState.Applying(browserId))
        }
        ProxyManager.applyProxy(
            host = host,
            port = port,
            executor = mainExecutor,
            onApplied = {
                setBrowserProxyState(
                    browserId,
                    if (markProxyActive) ProxyState.Active(browserId) else ProxyState.Disabled
                )
                if (!silent) {
                    _events.tryEmit(BrowserActionEvent.Message("Proxy active ($host:$port)"))
                }
                onApplied?.invoke()
            },
            onError = { reason ->
                setBrowserProxyState(
                    browserId,
                    if (markProxyActive) ProxyState.Failed(browserId, reason) else ProxyState.Disabled
                )
                _events.tryEmit(BrowserActionEvent.Message(reason, isError = true))
                onError?.invoke(reason)
            }
        )
    }

    fun handleProxyHttpAuth(handler: HttpAuthHandler): Boolean {
        val browser = currentBrowser() ?: return false
        if (!browser.proxyEnabled || !browser.proxyHasCredentials) return false
        val creds = secureProxyStore.loadCredentials(browser.id) ?: return false
        handler.proceed(creds.username, creds.password)
        return true
    }

    fun currentProxyInputDisplay(): String {
        val browser = currentBrowser() ?: return ""
        if (!browser.isProxyConfigured) return ""
        val proto = parseTunnelProtocol(browser.proxyProtocol)
        val schemePrefix = if (proto != TunnelProtocol.HTTP) "${proto.name.lowercase()}://" else ""
        val base = "$schemePrefix${browser.proxyHost}:${browser.proxyPort}"
        return if (browser.proxyHasCredentials) {
            val creds = secureProxyStore.loadCredentials(browser.id)
            if (creds != null) "$base:${creds.username}:${creds.password}" else base
        } else {
            base
        }
    }

    fun notifyMessage(message: String, isError: Boolean = false) {
        _events.tryEmit(BrowserActionEvent.Message(message, isError))
    }

    fun setPrivacyShieldEnabled(enabled: Boolean) {
        val browser = currentBrowser() ?: return
        if (browser.shieldEnabled != enabled) {
            togglePrivacyShield()
        }
    }

    fun setDesktopModeEnabled(enabled: Boolean) {
        val browser = currentBrowser() ?: return
        if (browser.desktopModeEnabled != enabled) {
            toggleDesktopMode()
        }
    }

    fun setAutoSignupEnabled(enabled: Boolean) {
        val browser = currentBrowser() ?: return
        if (browser.autoEnabled != enabled) {
            toggleAutoSignup()
        }
    }

    fun setUtlsEnabled(enabled: Boolean) {
        val browser = currentBrowser() ?: return
        if (browser.utlsEnabled != enabled) {
            toggleUtlsEngine()
        }
    }

    fun setTunnelEnabled(enabled: Boolean) {
        val browser = currentBrowser() ?: return
        val current = _tunnelStatesByBrowser.value[browser.id] ?: TunnelState.Off
        val isActive = current is TunnelState.Connected || current is TunnelState.Connecting
        if (enabled && !isActive) {
            toggleTunnel()
        } else if (!enabled && isActive) {
            toggleTunnel()
        }
    }

    fun switchBrowserByQuery(query: String): String? {
        val cleaned = query.trim()
        if (cleaned.isBlank()) return null
        val match = _browserSessions.value.firstOrNull {
            it.id == cleaned || it.name.equals(cleaned, ignoreCase = true)
        } ?: _browserSessions.value.firstOrNull {
            it.name.contains(cleaned, ignoreCase = true)
        } ?: return null
        switchBrowser(match.id)
        return match.name
    }

    fun selectPhoneProfileByQuery(query: String): String? {
        val tokens = query.trim().lowercase().split(Regex("\\s+")).filter { it.isNotBlank() }
        if (tokens.isEmpty()) return null
        val match = PhoneCatalog.profiles.firstOrNull { p ->
            val hay = "${p.deviceName} ${p.osVersionLabel} ${p.brand.label} ${p.modelCode} ${p.osFamily.label}".lowercase()
            tokens.all { it in hay }
        } ?: PhoneCatalog.profiles.firstOrNull { p ->
            val hay = "${p.deviceName} ${p.osVersionLabel} ${p.brand.label}".lowercase()
            tokens.any { it in hay }
        } ?: return null
        setPhoneProfile(match)
        return "${match.osVersionLabel} • ${match.deviceName}"
    }

    fun openTelegramVault(targetHash: String = "", popupMode: Boolean = false) {
        _events.tryEmit(BrowserActionEvent.OpenTelegramVault(targetHash = targetHash, popupMode = popupMode))
    }

    fun runJavaScriptInActiveTab(script: String): Boolean {
        val browser = currentBrowser() ?: return false
        val tab = browser.activeTab ?: return false
        if (tab.url.isBlank() || script.isBlank()) return false
        viewModelScope.launch(Dispatchers.Main) {
            webViewStore.evaluateJavascript(browser.id, tab.id, script)
        }
        return true
    }

    suspend fun observeActiveTabDom(): String {
        val browser = currentBrowser()
            ?: return "{\"screen\":\"HOME\",\"url\":\"\",\"title\":\"Home\",\"elements\":[],\"note\":\"No active browser session\"}"
        val tab = browser.activeTab
            ?: return "{\"screen\":\"HOME\",\"url\":\"\",\"title\":\"Home\",\"elements\":[],\"note\":\"No active tab\"}"
        if (tab.url.isBlank()) {
            return "{\"screen\":\"HOME\",\"url\":\"\",\"title\":\"Home\",\"elements\":[],\"note\":\"On PopUp Home Screen. Use NAVIGATE with a URL (like https://www.google.com) to open a webpage.\"}"
        }
        return kotlinx.coroutines.withTimeoutOrNull(4_000L) {
            webViewStore.evaluateJavascriptSuspend(
                browserId = browser.id,
                tabId = tab.id,
                script = com.example.ai.BrowserAgentDomBridge.buildObserveDomScript()
            )
        }?.ifBlank {
            "{\"screen\":\"WEBVIEW\",\"url\":\"${tab.url}\",\"title\":\"${tab.title}\",\"isLoading\":${tab.isLoading},\"elements\":[]}"
        } ?: "{\"screen\":\"WEBVIEW\",\"url\":\"${tab.url}\",\"title\":\"${tab.title}\",\"isLoading\":${tab.isLoading},\"note\":\"DOM observation timed out\",\"elements\":[]}"
    }

    suspend fun executeActiveTabAgentScript(script: String): String {
        val browser = currentBrowser() ?: return "{\"ok\":false,\"error\":\"No active browser\"}"
        val tab = browser.activeTab ?: return "{\"ok\":false,\"error\":\"No active tab\"}"
        if (tab.url.isBlank()) return "{\"ok\":false,\"error\":\"No webpage loaded (currently on Home)\"}"
        return kotlinx.coroutines.withTimeoutOrNull(4_000L) {
            webViewStore.evaluateJavascriptSuspend(browser.id, tab.id, script)
        } ?: "{\"ok\":false,\"error\":\"JS execution timed out\"}"
    }

    suspend fun captureActiveTabAnnotatedScreenshot(domSnapshotJson: String): android.graphics.Bitmap? {
        val browser = currentBrowser() ?: return null
        val tab = browser.activeTab ?: return null
        if (tab.url.isBlank()) return null
        val rawBitmap = webViewStore.captureWebViewBitmap(browser.id, tab.id) ?: return null
        val annotated = com.example.ai.BrowserVisionAnnotator.annotateBitmap(rawBitmap, domSnapshotJson)
        if (annotated !== rawBitmap) {
            rawBitmap.recycle()
        }
        return annotated
    }

    suspend fun tapActiveTabAtPercent(xPercent: Int, yPercent: Int): Boolean {
        val browser = currentBrowser() ?: return false
        val tab = browser.activeTab ?: return false
        if (tab.url.isBlank()) return false
        return webViewStore.tapWebViewAtPercent(browser.id, tab.id, xPercent, yPercent)
    }

    fun copyAgentTextToClipboard(label: String, text: String) {
        if (text.isBlank()) return
        copyToClipboard(label, text)
    }

    private fun copyToClipboard(label: String, text: String) {
        val cm = getApplication<Application>().getSystemService(Context.CLIPBOARD_SERVICE) as ClipboardManager
        cm.setPrimaryClip(ClipData.newPlainText(label, text))
    }

    private fun updateBrowserInState(browserId: String, transform: (BrowserSession) -> BrowserSession) {
        _browserSessions.update { list ->
            list.map { if (it.id == browserId) transform(it) else it }
        }
    }

    private fun updateTabInState(browserId: String, tabId: String, transform: (TabSession) -> TabSession) {
        updateBrowserInState(browserId) { browser ->
            browser.copy(
                tabs = browser.tabs.map { if (it.id == tabId) transform(it) else it }
            )
        }
    }

    override fun onCleared() {
        super.onCleared()
        localHeaderSanitizerProxy.stop()
        utlsEngineManager.stopSyncOnDestroy()
        tunnelManagers.values.forEach { it.stopTunnel() }
        tunnelManagers.clear()
        webViewStore.releaseAll()
    }
}
