package com.example.data.db

import androidx.room.Dao
import androidx.room.Embedded
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.Query
import androidx.room.Relation
import androidx.room.Transaction
import androidx.room.Update
import com.example.data.model.BrowserEntity
import com.example.data.model.TabEntity
import com.example.data.model.TabHistoryEntity
import kotlinx.coroutines.flow.Flow

data class BrowserWithTabs(
    @Embedded val browser: BrowserEntity,
    @Relation(
        parentColumn = "id",
        entityColumn = "browserId"
    )
    val tabs: List<TabEntity>
)

@Dao
interface BrowserDao {
    @Transaction
    @Query("SELECT * FROM browser_sessions ORDER BY orderIndex ASC")
    fun observeAllBrowsersWithTabs(): Flow<List<BrowserWithTabs>>

    @Transaction
    @Query("SELECT * FROM browser_sessions ORDER BY orderIndex ASC")
    suspend fun getAllBrowsersWithTabs(): List<BrowserWithTabs>

    @Query("SELECT * FROM browser_sessions ORDER BY orderIndex ASC")
    suspend fun getAllBrowsers(): List<BrowserEntity>

    @Query("SELECT * FROM browser_sessions WHERE id = :browserId LIMIT 1")
    suspend fun getBrowser(browserId: String): BrowserEntity?

    @Query("SELECT * FROM browser_sessions WHERE isActive = 1 LIMIT 1")
    suspend fun getActiveBrowser(): BrowserEntity?

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertBrowser(browser: BrowserEntity)

    @Update
    suspend fun updateBrowser(browser: BrowserEntity)

    @Query("UPDATE browser_sessions SET isActive = CASE WHEN id = :browserId THEN 1 ELSE 0 END")
    suspend fun setActiveBrowser(browserId: String)

    @Query("UPDATE browser_sessions SET activeTabIndex = :tabIndex WHERE id = :browserId")
    suspend fun updateActiveTabIndex(browserId: String, tabIndex: Int)

    @Query("UPDATE browser_sessions SET userAgent = :userAgent, customUserAgent = :customUserAgent, selectedProfileLabel = :profileLabel, identitySeed = :identitySeed, phoneProfileId = :phoneProfileId WHERE id = :browserId")
    suspend fun updateBrowserUserAgent(
        browserId: String,
        userAgent: String,
        customUserAgent: String,
        profileLabel: String,
        identitySeed: Long,
        phoneProfileId: String
    )

    @Query("UPDATE browser_sessions SET shieldEnabled = :enabled WHERE id = :browserId")
    suspend fun updateBrowserShield(browserId: String, enabled: Boolean)

    @Query("UPDATE browser_sessions SET autoEnabled = :enabled WHERE id = :browserId")
    suspend fun updateBrowserAuto(browserId: String, enabled: Boolean)

    @Query("UPDATE browser_sessions SET desktopModeEnabled = :enabled WHERE id = :browserId")
    suspend fun updateBrowserDesktopMode(browserId: String, enabled: Boolean)

    @Query("UPDATE browser_sessions SET utlsEnabled = :enabled WHERE id = :browserId")
    suspend fun updateBrowserUtls(browserId: String, enabled: Boolean)

    @Query("UPDATE browser_sessions SET freeIpEnabled = :enabled WHERE id = :browserId")
    suspend fun updateBrowserFreeIp(browserId: String, enabled: Boolean)

    @Query("UPDATE browser_sessions SET proxyHost = :host, proxyPort = :port, proxyHasCredentials = :hasCredentials, proxyProtocol = :protocol, proxyEnabled = :enabled WHERE id = :browserId")
    suspend fun updateBrowserProxy(
        browserId: String,
        host: String,
        port: Int,
        hasCredentials: Boolean,
        enabled: Boolean,
        protocol: String = "HTTP"
    )

    @Query("UPDATE browser_sessions SET proxyEnabled = :enabled WHERE id = :browserId")
    suspend fun updateBrowserProxyEnabled(browserId: String, enabled: Boolean)

    @Query("DELETE FROM browser_sessions WHERE id = :browserId")
    suspend fun deleteBrowser(browserId: String)

    @Query("SELECT * FROM tab_sessions WHERE browserId = :browserId ORDER BY orderIndex ASC")
    suspend fun getTabsForBrowser(browserId: String): List<TabEntity>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertTab(tab: TabEntity)

    @Update
    suspend fun updateTab(tab: TabEntity)

    @Query("UPDATE tab_sessions SET url = :url, title = :title WHERE id = :tabId")
    suspend fun updateTabUrlAndTitle(tabId: String, url: String, title: String)

    @Query("UPDATE tab_sessions SET historyIndex = :historyIndex WHERE id = :tabId")
    suspend fun updateTabHistoryIndex(tabId: String, historyIndex: Int)

    @Query("DELETE FROM tab_sessions WHERE id = :tabId")
    suspend fun deleteTab(tabId: String)

    @Query("DELETE FROM tab_sessions WHERE browserId = :browserId")
    suspend fun deleteTabsForBrowser(browserId: String)

    @Query("SELECT * FROM tab_history WHERE tabId = :tabId ORDER BY position ASC")
    suspend fun getHistoryForTab(tabId: String): List<TabHistoryEntity>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertHistoryEntries(entries: List<TabHistoryEntity>)

    @Query("DELETE FROM tab_history WHERE tabId = :tabId")
    suspend fun deleteHistoryForTab(tabId: String)

    @Transaction
    suspend fun replaceTabHistory(tabId: String, entries: List<TabHistoryEntity>, historyIndex: Int) {
        deleteHistoryForTab(tabId)
        if (entries.isNotEmpty()) {
            insertHistoryEntries(entries)
        }
        updateTabHistoryIndex(tabId, historyIndex)
    }

    @Transaction
    suspend fun resetBrowserTabs(browserId: String, freshTab: TabEntity) {
        deleteTabsForBrowser(browserId)
        insertTab(freshTab)
        updateActiveTabIndex(browserId, 0)
    }
}
