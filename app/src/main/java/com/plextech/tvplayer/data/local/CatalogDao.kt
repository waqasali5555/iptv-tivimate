package com.plextech.tvplayer.data.local

import androidx.room.Dao
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.Query
import androidx.room.Transaction
import kotlinx.coroutines.flow.Flow

data class ChannelUserState(
    val id: String,
    val isFavorite: Boolean,
    val lastWatchedAt: Long
)

data class CategoryLockState(
    val id: String,
    val isLocked: Boolean
)

@Dao
interface CatalogDao {

    // -------------------------------------------------------------------------
    // Categories
    // -------------------------------------------------------------------------

    @Query(
        """
        SELECT * FROM categories
        WHERE playlistSlot = :playlistSlot AND type = :type
        ORDER BY sortOrder ASC, categoryName ASC
        """
    )
    fun observeCategories(playlistSlot: Int, type: CatalogType): Flow<List<CategoryEntity>>

    @Query("SELECT id, isLocked FROM categories WHERE playlistSlot = :playlistSlot")
    suspend fun getCategoryLockStates(playlistSlot: Int): List<CategoryLockState>

    @Query("UPDATE categories SET isLocked = :isLocked WHERE id = :categoryId")
    suspend fun setCategoryLocked(categoryId: String, isLocked: Boolean)

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertCategories(categories: List<CategoryEntity>)

    @Query("DELETE FROM categories WHERE playlistSlot = :playlistSlot")
    suspend fun deleteCategoriesForSlot(playlistSlot: Int)

    @Transaction
    suspend fun replaceCategoriesForSlot(playlistSlot: Int, categories: List<CategoryEntity>) {
        deleteCategoriesForSlot(playlistSlot)
        if (categories.isNotEmpty()) {
            categories.chunked(BATCH_SIZE).forEach { batch ->
                insertCategories(batch)
            }
        }
    }

    // -------------------------------------------------------------------------
    // Channels / VOD / Series
    // -------------------------------------------------------------------------

    @Query(
        """
        SELECT * FROM channels
        WHERE playlistSlot = :playlistSlot AND type = :type AND categoryId = :categoryId
        ORDER BY streamNum ASC, name ASC
        """
    )
    fun observeChannelsByCategory(
        playlistSlot: Int,
        type: CatalogType,
        categoryId: String
    ): Flow<List<ChannelEntity>>

    @Query(
        """
        SELECT * FROM channels
        WHERE playlistSlot = :playlistSlot AND type = :type
        ORDER BY streamNum ASC, name ASC
        """
    )
    fun observeAllChannelsByType(
        playlistSlot: Int,
        type: CatalogType
    ): Flow<List<ChannelEntity>>

    @Query(
        """
        SELECT * FROM channels
        WHERE playlistSlot = :playlistSlot AND isFavorite = 1
        ORDER BY type ASC, name ASC
        """
    )
    fun observeFavorites(playlistSlot: Int): Flow<List<ChannelEntity>>

    @Query(
        """
        SELECT * FROM channels
        WHERE playlistSlot = :playlistSlot AND lastWatchedAt > 0
        ORDER BY lastWatchedAt DESC
        LIMIT :limit
        """
    )
    fun observeRecentlyWatched(playlistSlot: Int, limit: Int = 25): Flow<List<ChannelEntity>>

    @Query(
        """
        SELECT * FROM channels
        WHERE playlistSlot = :playlistSlot AND name LIKE '%' || :query || '%'
        ORDER BY type ASC, name ASC
        LIMIT :limit
        """
    )
    fun searchChannels(
        playlistSlot: Int,
        query: String,
        limit: Int = 100
    ): Flow<List<ChannelEntity>>

    @Query("SELECT id, isFavorite, lastWatchedAt FROM channels WHERE playlistSlot = :playlistSlot")
    suspend fun getChannelUserStates(playlistSlot: Int): List<ChannelUserState>

    @Query("UPDATE channels SET isFavorite = :isFavorite WHERE id = :channelId")
    suspend fun setFavorite(channelId: String, isFavorite: Boolean)

    @Query("UPDATE channels SET lastWatchedAt = :timestampMillis WHERE id = :channelId")
    suspend fun updateLastWatched(channelId: String, timestampMillis: Long)

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertChannels(channels: List<ChannelEntity>)

    @Query("DELETE FROM channels WHERE playlistSlot = :playlistSlot")
    suspend fun deleteChannelsForSlot(playlistSlot: Int)

    @Transaction
    suspend fun replaceChannelsForSlot(playlistSlot: Int, channels: List<ChannelEntity>) {
        deleteChannelsForSlot(playlistSlot)
        if (channels.isNotEmpty()) {
            channels.chunked(BATCH_SIZE).forEach { batch ->
                insertChannels(batch)
            }
        }
    }

    // -------------------------------------------------------------------------
    // EPG Programs
    // -------------------------------------------------------------------------

    @Query(
        """
        SELECT * FROM epg_programs
        WHERE playlistSlot = :playlistSlot
          AND epgChannelId = :epgChannelId
          AND startTimeMillis <= :nowMillis
          AND endTimeMillis > :nowMillis
        ORDER BY startTimeMillis ASC
        LIMIT 1
        """
    )
    fun observeCurrentProgram(
        playlistSlot: Int,
        epgChannelId: String,
        nowMillis: Long
    ): Flow<EpgProgramEntity?>

    @Query(
        """
        SELECT * FROM epg_programs
        WHERE playlistSlot = :playlistSlot
          AND epgChannelId = :epgChannelId
          AND endTimeMillis > :nowMillis
        ORDER BY startTimeMillis ASC
        LIMIT :limit
        """
    )
    fun observeUpcomingPrograms(
        playlistSlot: Int,
        epgChannelId: String,
        nowMillis: Long,
        limit: Int = 6
    ): Flow<List<EpgProgramEntity>>

    @Query(
        """
        SELECT * FROM epg_programs
        WHERE playlistSlot = :playlistSlot
          AND startTimeMillis <= :nowMillis
          AND endTimeMillis > :nowMillis
        ORDER BY startTimeMillis ASC
        """
    )
    fun observeCurrentProgramsForSlot(
        playlistSlot: Int,
        nowMillis: Long
    ): Flow<List<EpgProgramEntity>>

    @Query(
        """
        SELECT * FROM epg_programs
        WHERE playlistSlot = :playlistSlot
          AND endTimeMillis > :windowStartMillis
          AND startTimeMillis < :windowEndMillis
        ORDER BY epgChannelId ASC, startTimeMillis ASC
        """
    )
    fun observeEpgWindow(
        playlistSlot: Int,
        windowStartMillis: Long,
        windowEndMillis: Long
    ): Flow<List<EpgProgramEntity>>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertEpgPrograms(programs: List<EpgProgramEntity>)

    @Query("DELETE FROM epg_programs WHERE playlistSlot = :playlistSlot")
    suspend fun deleteEpgForSlot(playlistSlot: Int)

    @Query("DELETE FROM epg_programs WHERE playlistSlot = :playlistSlot AND epgChannelId = :epgChannelId")
    suspend fun deleteEpgForChannel(playlistSlot: Int, epgChannelId: String)

    @Transaction
    suspend fun replaceEpgForChannel(
        playlistSlot: Int,
        epgChannelId: String,
        programs: List<EpgProgramEntity>
    ) {
        deleteEpgForChannel(playlistSlot, epgChannelId)
        if (programs.isNotEmpty()) {
            insertEpgPrograms(programs)
        }
    }

    @Transaction
    suspend fun clearSlotData(playlistSlot: Int) {
        deleteCategoriesForSlot(playlistSlot)
        deleteChannelsForSlot(playlistSlot)
        deleteEpgForSlot(playlistSlot)
    }

    companion object {
        private const val BATCH_SIZE = 500
    }
}
