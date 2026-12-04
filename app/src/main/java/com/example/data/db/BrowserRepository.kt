package com.example.data.db

import com.example.data.model.AppSettings
import com.example.data.model.AppSettingsEntity
import com.example.data.model.BrowserEntity
import com.example.data.model.PinnedLink
import com.example.data.model.SaveColumnConfig
import com.example.data.model.TabEntity
import com.example.data.model.TabHistoryEntity
import com.example.data.model.defaultSaveColumns
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map

class BrowserRepository(
    private val browserDao: BrowserDao,
    private val pinnedLinkDao: PinnedLinkDao,
    private val appSettingsDao: AppSettingsDao
) {
    val browsersWithTabs: Flow<List<BrowserWithTabs>> = browserDao.observeAllBrowsersWithTabs()

    val appSettings: Flow<AppSettings> = appSettingsDao.observeSettings().map { entity ->
        entity?.toDomain() ?: AppSettings()
    }

    suspend fun ensureSettingsInitialized(): AppSettings {
        val existing = appSettingsDao.getSettings()
        if (existing != null) return existing.toDomain()
        val initial = AppSettingsEntity(
            id = 1,
            cookieKey = "c_user",
            saveColumns = Converters.fromSaveColumns(defaultSaveColumns())
        )
        appSettingsDao.upsertSettings(initial)
        return initial.toDomain()
    }

    suspend fun getAllBrowsersWithTabs(): List<BrowserWithTabs> = browserDao.getAllBrowsersWithTabs()

    suspend fun getAllBrowsers(): List<BrowserEntity> = browserDao.getAllBrowsers()

    suspend fun getHistoryForTab(tabId: String): List<TabHistoryEntity> =
        browserDao.getHistoryForTab(tabId)

    suspend fun insertBrowser(browser: BrowserEntity) = browserDao.insertBrowser(browser)

    suspend fun updateBrowser(browser: BrowserEntity) = browserDao.updateBrowser(browser)

    suspend fun setActiveBrowser(browserId: String) = browserDao.setActiveBrowser(browserId)

    suspend fun updateActiveTabIndex(browserId: String, tabIndex: Int) =
        browserDao.updateActiveTabIndex(browserId, tabIndex)

    suspend fun updateBrowserUserAgent(
        browserId: String,
        userAgent: String,
        customUserAgent: String,
        profileLabel: String,
        identitySeed: Long,
        phoneProfileId: String
    ) = browserDao.updateBrowserUserAgent(browserId, userAgent, customUserAgent, profileLabel, identitySeed, phoneProfileId)

    suspend fun setBrowserShield(browserId: String, enabled: Boolean) =
        browserDao.updateBrowserShield(browserId, enabled)

    suspend fun setBrowserAuto(browserId: String, enabled: Boolean) =
        browserDao.updateBrowserAuto(browserId, enabled)

    suspend fun setBrowserDesktopMode(browserId: String, enabled: Boolean) =
        browserDao.updateBrowserDesktopMode(browserId, enabled)

    suspend fun setBrowserUtls(browserId: String, enabled: Boolean) =
        browserDao.updateBrowserUtls(browserId, enabled)

    suspend fun setBrowserFreeIp(browserId: String, enabled: Boolean) =
        browserDao.updateBrowserFreeIp(browserId, enabled)

    suspend fun updateBrowserProxy(
        browserId: String,
        host: String,
        port: Int,
        hasCredentials: Boolean,
        enabled: Boolean,
        protocol: String = "HTTP"
    ) = browserDao.updateBrowserProxy(browserId, host, port, hasCredentials, enabled, protocol)

    suspend fun updateBrowserProxyEnabled(browserId: String, enabled: Boolean) =
        browserDao.updateBrowserProxyEnabled(browserId, enabled)

    suspend fun deleteBrowser(browserId: String) {
        pinnedLinkDao.deleteLinksForBrowser(browserId)
        browserDao.deleteBrowser(browserId)
    }

    suspend fun insertTab(tab: TabEntity) = browserDao.insertTab(tab)

    suspend fun updateTabUrlAndTitle(tabId: String, url: String, title: String) =
        browserDao.updateTabUrlAndTitle(tabId, url, title)

    suspend fun replaceTabHistory(tabId: String, entries: List<TabHistoryEntity>, historyIndex: Int) =
        browserDao.replaceTabHistory(tabId, entries, historyIndex)

    suspend fun deleteTab(tabId: String) = browserDao.deleteTab(tabId)

    suspend fun resetBrowserTabs(browserId: String, freshTab: TabEntity) =
        browserDao.resetBrowserTabs(browserId, freshTab)

    suspend fun setCookieKey(cookieKey: String) {
        ensureSettingsInitialized()
        appSettingsDao.updateCookieKey(cookieKey)
    }

    suspend fun updateProxy(host: String, port: Int, hasCredentials: Boolean, enabled: Boolean) {
        ensureSettingsInitialized()
        appSettingsDao.updateProxy(host, port, hasCredentials, enabled)
    }

    suspend fun updateProxyEnabled(enabled: Boolean) {
        ensureSettingsInitialized()
        appSettingsDao.updateProxyEnabled(enabled)
    }

    suspend fun updateSaveConfig(
        fileUri: String,
        format: String,
        separator: String,
        columns: List<SaveColumnConfig>,
        removeDuplicates: Boolean
    ) {
        ensureSettingsInitialized()
        appSettingsDao.updateSaveConfig(
            fileUri = fileUri,
            format = format,
            separator = separator,
            columnsJson = Converters.fromSaveColumns(columns),
            removeDuplicates = removeDuplicates
        )
    }

    suspend fun setPrivacyShield(enabled: Boolean) {
        ensureSettingsInitialized()
        appSettingsDao.updatePrivacyShield(enabled)
    }

    suspend fun setAutoSignup(enabled: Boolean) {
        ensureSettingsInitialized()
        appSettingsDao.updateAutoSignup(enabled)
    }

    fun getPinnedLinks(browserId: String): Flow<List<PinnedLink>> =
        pinnedLinkDao.getLinksForBrowser(browserId)

    suspend fun seedDefaultPinnedLinksIfEmpty(browserId: String) {
        if (pinnedLinkDao.getLinksForBrowserSync(browserId).isEmpty()) {
            pinnedLinkDao.insertLinks(defaultPinnedLinks(browserId))
        }
    }

    suspend fun getDefaultOpenLink(browserId: String): PinnedLink? =
        pinnedLinkDao.getDefaultOpenLink(browserId)

    suspend fun addPinnedLink(browserId: String, title: String, url: String, isDefaultOpen: Boolean) {
        if (isDefaultOpen) pinnedLinkDao.clearDefaultOpen(browserId)
        val pos = pinnedLinkDao.nextPosition(browserId)
        pinnedLinkDao.insertLink(
            PinnedLink(
                browserId = browserId,
                position = pos,
                title = title,
                url = url,
                isDefaultOpen = isDefaultOpen
            )
        )
    }

    suspend fun updatePinnedLink(link: PinnedLink) {
        if (link.isDefaultOpen) pinnedLinkDao.clearDefaultOpen(link.browserId)
        pinnedLinkDao.updateLink(link)
    }

    suspend fun deletePinnedLink(id: Int) = pinnedLinkDao.deleteLink(id)

    private fun AppSettingsEntity.toDomain() = AppSettings(
        cookieKey = cookieKey,
        proxyEnabled = proxyEnabled,
        proxyHasCredentials = proxyHasCredentials,
        proxyHost = proxyHost,
        proxyPort = proxyPort,
        saveColumns = Converters.toSaveColumns(saveColumns),
        saveFileFormat = saveFileFormat,
        saveFileUri = saveFileUri,
        saveRemoveDuplicates = saveRemoveDuplicates,
        saveSeparator = saveSeparator,
        privacyShieldEnabled = privacyShieldEnabled,
        autoSignupEnabled = autoSignupEnabled
    )

    companion object {
        fun defaultPinnedLinks(browserId: String): List<PinnedLink> = listOf(
            PinnedLink(browserId = browserId, position = 0, title = "Facebook", url = "https://facebook.com"),
            PinnedLink(browserId = browserId, position = 1, title = "YouTube", url = "https://youtube.com"),
            PinnedLink(browserId = browserId, position = 2, title = "Google", url = "https://google.com"),
            PinnedLink(browserId = browserId, position = 3, title = "Instagram", url = "https://instagram.com"),
            PinnedLink(browserId = browserId, position = 4, title = "Messenger", url = "https://messenger.com"),
            PinnedLink(browserId = browserId, position = 5, title = "WhatsApp", url = "https://web.whatsapp.com"),
            PinnedLink(browserId = browserId, position = 6, title = "X", url = "https://x.com")
        )
    }
}
