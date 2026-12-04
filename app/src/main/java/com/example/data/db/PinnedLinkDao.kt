package com.example.data.db

import androidx.room.Dao
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.Query
import androidx.room.Update
import com.example.data.model.PinnedLink
import kotlinx.coroutines.flow.Flow

@Dao
interface PinnedLinkDao {
    @Query("SELECT * FROM pinned_links WHERE browserId = :browserId ORDER BY position ASC, id ASC")
    fun getLinksForBrowser(browserId: String): Flow<List<PinnedLink>>

    @Query("SELECT * FROM pinned_links WHERE browserId = :browserId ORDER BY position ASC, id ASC")
    suspend fun getLinksForBrowserSync(browserId: String): List<PinnedLink>

    @Query("SELECT * FROM pinned_links WHERE browserId = :browserId AND isDefaultOpen = 1 LIMIT 1")
    suspend fun getDefaultOpenLink(browserId: String): PinnedLink?

    @Query("SELECT COALESCE(MAX(position), -1) + 1 FROM pinned_links WHERE browserId = :browserId")
    suspend fun nextPosition(browserId: String): Int

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertLink(link: PinnedLink): Long

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertLinks(links: List<PinnedLink>)

    @Update
    suspend fun updateLink(link: PinnedLink)

    @Query("UPDATE pinned_links SET isDefaultOpen = 0 WHERE browserId = :browserId")
    suspend fun clearDefaultOpen(browserId: String)

    @Query("DELETE FROM pinned_links WHERE id = :id")
    suspend fun deleteLink(id: Int)

    @Query("DELETE FROM pinned_links WHERE browserId = :browserId")
    suspend fun deleteLinksForBrowser(browserId: String)
}
