package com.example.data.model

import androidx.room.Entity
import androidx.room.ForeignKey
import androidx.room.Index
import androidx.room.PrimaryKey

@Entity(
    tableName = "browser_sessions",
    indices = [Index(value = ["orderIndex"])]
)
data class BrowserEntity(
    @PrimaryKey val id: String,
    val name: String,
    val orderIndex: Int,
    val isActive: Boolean = false,
    val activeTabIndex: Int = 0,
    val userAgent: String = UserAgentType.DEFAULT.name,
    val customUserAgent: String = "",
    val selectedProfileLabel: String = "",
    val identitySeed: Long = 101L,
    val browserAppId: String = "",
    val phoneProfileId: String = "",
    val shieldEnabled: Boolean = true,
    val autoEnabled: Boolean = false,
    val desktopModeEnabled: Boolean = false,
    val utlsEnabled: Boolean = false,
    val freeIpEnabled: Boolean = false,
    val proxyEnabled: Boolean = false,
    val proxyHasCredentials: Boolean = false,
    val proxyProtocol: String = "HTTP",
    val proxyHost: String = "",
    val proxyPort: Int = 0
)

@Entity(
    tableName = "tab_sessions",
    foreignKeys = [
        ForeignKey(
            entity = BrowserEntity::class,
            parentColumns = ["id"],
            childColumns = ["browserId"],
            onDelete = ForeignKey.CASCADE
        )
    ],
    indices = [
        Index(value = ["browserId"]),
        Index(value = ["browserId", "orderIndex"])
    ]
)
data class TabEntity(
    @PrimaryKey val id: String,
    val browserId: String,
    val orderIndex: Int,
    val url: String = "",
    val title: String = "Home",
    val historyIndex: Int = -1
)

@Entity(
    tableName = "tab_history",
    primaryKeys = ["tabId", "position"],
    foreignKeys = [
        ForeignKey(
            entity = TabEntity::class,
            parentColumns = ["id"],
            childColumns = ["tabId"],
            onDelete = ForeignKey.CASCADE
        )
    ],
    indices = [
        Index(value = ["browserId"]),
        Index(value = ["tabId"])
    ]
)
data class TabHistoryEntity(
    val browserId: String,
    val tabId: String,
    val position: Int,
    val url: String,
    val title: String
)

@Entity(
    tableName = "pinned_links",
    indices = [
        Index(value = ["browserId"]),
        Index(value = ["browserId", "position"])
    ]
)
data class PinnedLink(
    @PrimaryKey(autoGenerate = true) val id: Int = 0,
    val browserId: String,
    val position: Int,
    val title: String,
    val url: String,
    val isDefaultOpen: Boolean = false
)

@Entity(tableName = "app_settings")
data class AppSettingsEntity(
    @PrimaryKey val id: Int = 1,
    val cookieKey: String = "c_user",
    val proxyEnabled: Boolean = false,
    val proxyHasCredentials: Boolean = false,
    val proxyHost: String = "",
    val proxyPort: Int = 0,
    val saveColumns: String = "",
    val saveFileFormat: String = "txt",
    val saveFileUri: String = "",
    val saveRemoveDuplicates: Boolean = true,
    val saveSeparator: String = "|",
    val privacyShieldEnabled: Boolean = true,
    val autoSignupEnabled: Boolean = false
)
