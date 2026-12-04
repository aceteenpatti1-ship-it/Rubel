package com.example.data.db

import androidx.room.Dao
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.Query
import com.example.data.model.AppSettingsEntity
import kotlinx.coroutines.flow.Flow

@Dao
interface AppSettingsDao {
    @Query("SELECT * FROM app_settings WHERE id = 1 LIMIT 1")
    fun observeSettings(): Flow<AppSettingsEntity?>

    @Query("SELECT * FROM app_settings WHERE id = 1 LIMIT 1")
    suspend fun getSettings(): AppSettingsEntity?

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsertSettings(settings: AppSettingsEntity)

    @Query("UPDATE app_settings SET cookieKey = :cookieKey WHERE id = 1")
    suspend fun updateCookieKey(cookieKey: String)

    @Query("UPDATE app_settings SET proxyHost = :host, proxyPort = :port, proxyHasCredentials = :hasCredentials, proxyEnabled = :enabled WHERE id = 1")
    suspend fun updateProxy(host: String, port: Int, hasCredentials: Boolean, enabled: Boolean)

    @Query("UPDATE app_settings SET proxyEnabled = :enabled WHERE id = 1")
    suspend fun updateProxyEnabled(enabled: Boolean)

    @Query("UPDATE app_settings SET saveFileUri = :fileUri, saveFileFormat = :format, saveSeparator = :separator, saveColumns = :columnsJson, saveRemoveDuplicates = :removeDuplicates WHERE id = 1")
    suspend fun updateSaveConfig(
        fileUri: String,
        format: String,
        separator: String,
        columnsJson: String,
        removeDuplicates: Boolean
    )

    @Query("UPDATE app_settings SET privacyShieldEnabled = :enabled WHERE id = 1")
    suspend fun updatePrivacyShield(enabled: Boolean)

    @Query("UPDATE app_settings SET autoSignupEnabled = :enabled WHERE id = 1")
    suspend fun updateAutoSignup(enabled: Boolean)
}
