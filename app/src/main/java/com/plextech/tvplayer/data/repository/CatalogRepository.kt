package com.plextech.tvplayer.data.repository

import com.plextech.tvplayer.data.api.StreamUrlBuilder
import com.plextech.tvplayer.data.api.XtreamCatalogService
import com.plextech.tvplayer.data.api.XtreamCategoryDto
import com.plextech.tvplayer.data.local.CatalogDao
import com.plextech.tvplayer.data.local.CatalogType
import com.plextech.tvplayer.data.local.CategoryEntity
import com.plextech.tvplayer.data.local.ChannelEntity
import com.plextech.tvplayer.data.local.EpgProgramEntity
import com.plextech.tvplayer.data.model.PlaylistProfile
import com.plextech.tvplayer.data.model.PlaylistType
import com.plextech.tvplayer.util.M3uParser
import com.plextech.tvplayer.util.XmltvEpgParser
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.async
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.withContext
import java.text.SimpleDateFormat
import java.util.Locale
import java.util.TimeZone

sealed interface CatalogSyncState {
    data object Idle : CatalogSyncState
    data class SyncingCategories(val message: String) : CatalogSyncState
    data class SyncingChannels(val message: String) : CatalogSyncState
    data class SyncingEpg(val message: String) : CatalogSyncState
    data class Ready(
        val playlistSlot: Int,
        val categoriesCount: Int,
        val channelsCount: Int,
        val programsCount: Int,
        val syncedAtMillis: Long
    ) : CatalogSyncState

    data class Error(val message: String) : CatalogSyncState
}

/**
 * Coordinates Live TV, VOD, Series, and XMLTV EPG syncing between remote Xtream/Dispatcharr
 * or M3U sources and the Room local cache ([CatalogDao]), scoped per `playlistSlot`.
 */
class CatalogRepository(
    private val catalogDao: CatalogDao,
    private val catalogService: XtreamCatalogService
) {

    private val _syncState = MutableStateFlow<CatalogSyncState>(CatalogSyncState.Idle)
    val syncState: StateFlow<CatalogSyncState> = _syncState.asStateFlow()

    // -------------------------------------------------------------------------
    // Reactive Room Catalog Queries
    // -------------------------------------------------------------------------

    fun observeCategories(playlistSlot: Int, type: CatalogType): Flow<List<CategoryEntity>> =
        catalogDao.observeCategories(playlistSlot, type)

    fun observeChannels(
        playlistSlot: Int,
        type: CatalogType,
        categoryId: String? = null
    ): Flow<List<ChannelEntity>> = if (categoryId.isNullOrBlank() || categoryId == ALL_CATEGORIES_ID) {
        catalogDao.observeAllChannelsByType(playlistSlot, type)
    } else {
        catalogDao.observeChannelsByCategory(playlistSlot, type, categoryId)
    }

    fun observeFavorites(playlistSlot: Int): Flow<List<ChannelEntity>> =
        catalogDao.observeFavorites(playlistSlot)

    fun observeRecentlyWatched(playlistSlot: Int, limit: Int = 25): Flow<List<ChannelEntity>> =
        catalogDao.observeRecentlyWatched(playlistSlot, limit)

    fun searchChannels(playlistSlot: Int, query: String): Flow<List<ChannelEntity>> =
        catalogDao.searchChannels(playlistSlot, query.trim())

    fun observeCurrentProgram(
        playlistSlot: Int,
        epgChannelId: String,
        nowMillis: Long = System.currentTimeMillis()
    ): Flow<EpgProgramEntity?> =
        catalogDao.observeCurrentProgram(playlistSlot, epgChannelId, nowMillis)

    fun observeUpcomingPrograms(
        playlistSlot: Int,
        epgChannelId: String,
        nowMillis: Long = System.currentTimeMillis(),
        limit: Int = 6
    ): Flow<List<EpgProgramEntity>> =
        catalogDao.observeUpcomingPrograms(playlistSlot, epgChannelId, nowMillis, limit)

    fun observeCurrentProgramsForSlot(
        playlistSlot: Int,
        nowMillis: Long = System.currentTimeMillis()
    ): Flow<List<EpgProgramEntity>> =
        catalogDao.observeCurrentProgramsForSlot(playlistSlot, nowMillis)

    fun observeEpgWindow(
        playlistSlot: Int,
        windowStartMillis: Long,
        windowEndMillis: Long
    ): Flow<List<EpgProgramEntity>> =
        catalogDao.observeEpgWindow(playlistSlot, windowStartMillis, windowEndMillis)

    // -------------------------------------------------------------------------
    // User Actions (Favorites, History, Parental Locks)
    // -------------------------------------------------------------------------

    suspend fun toggleFavorite(channelId: String, currentlyFavorite: Boolean) =
        withContext(Dispatchers.IO) {
            catalogDao.setFavorite(channelId, !currentlyFavorite)
        }

    suspend fun markWatched(channelId: String, watchedAtMillis: Long = System.currentTimeMillis()) =
        withContext(Dispatchers.IO) {
            catalogDao.updateLastWatched(channelId, watchedAtMillis)
        }

    suspend fun toggleCategoryLock(categoryId: String, currentlyLocked: Boolean) =
        withContext(Dispatchers.IO) {
            catalogDao.setCategoryLocked(categoryId, !currentlyLocked)
        }

    suspend fun clearSlot(playlistSlot: Int) = withContext(Dispatchers.IO) {
        catalogDao.clearSlotData(playlistSlot)
    }

    // -------------------------------------------------------------------------
    // Full Playlist Synchronization (Xtream / Dispatcharr / M3U + XMLTV)
    // -------------------------------------------------------------------------

    suspend fun syncPlaylist(
        profile: PlaylistProfile,
        workingDnsUrl: String,
        includeEpg: Boolean = true
    ): Result<CatalogSyncState.Ready> = withContext(Dispatchers.IO) {
        runCatching {
            val slot = profile.slotNumber
            val lockMap = catalogDao.getCategoryLockStates(slot)
                .associate { it.id to it.isLocked }
            val userStateMap = catalogDao.getChannelUserStates(slot)
                .associateBy { it.id }

            when (profile.type) {
                PlaylistType.XTREAM -> syncXtreamPlaylist(
                    profile = profile,
                    workingDnsUrl = workingDnsUrl,
                    includeEpg = includeEpg,
                    lockMap = lockMap,
                    userStateMap = userStateMap.mapValues { it.value.isFavorite to it.value.lastWatchedAt }
                )

                PlaylistType.M3U -> syncM3uPlaylist(
                    profile = profile,
                    includeEpg = includeEpg,
                    lockMap = lockMap,
                    userStateMap = userStateMap.mapValues { it.value.isFavorite to it.value.lastWatchedAt }
                )
            }
        }.onSuccess { readyState ->
            _syncState.value = readyState
        }.onFailure { error ->
            _syncState.value = CatalogSyncState.Error(
                error.localizedMessage ?: "Failed to sync playlist."
            )
        }
    }

    private suspend fun syncXtreamPlaylist(
        profile: PlaylistProfile,
        workingDnsUrl: String,
        includeEpg: Boolean,
        lockMap: Map<String, Boolean>,
        userStateMap: Map<String, Pair<Boolean, Long>>
    ): CatalogSyncState.Ready {
        val slot = profile.slotNumber
        val effectiveDns = StreamUrlBuilder.normalizeDns(
            workingDnsUrl
                .ifBlank { profile.resolvedDnsUrl }
                .ifBlank { profile.dnsUrl }
        )
        require(effectiveDns.isNotBlank()) { "No working DNS URL available for Xtream sync." }

        _syncState.value = CatalogSyncState.SyncingCategories("Loading categories...")
        val categories = coroutineScope {
            val liveCatDeferred = async {
                catalogService.fetchLiveCategories(effectiveDns, profile.username, profile.password)
            }
            val vodCatDeferred = async {
                runCatching {
                    catalogService.fetchVodCategories(effectiveDns, profile.username, profile.password)
                }.getOrDefault(emptyList())
            }
            val seriesCatDeferred = async {
                runCatching {
                    catalogService.fetchSeriesCategories(effectiveDns, profile.username, profile.password)
                }.getOrDefault(emptyList())
            }

            buildList {
                addAll(mapCategories(slot, CatalogType.LIVE, liveCatDeferred.await(), lockMap))
                addAll(mapCategories(slot, CatalogType.VOD, vodCatDeferred.await(), lockMap))
                addAll(mapCategories(slot, CatalogType.SERIES, seriesCatDeferred.await(), lockMap))
            }
        }
        catalogDao.replaceCategoriesForSlot(slot, categories)

        _syncState.value = CatalogSyncState.SyncingChannels("Loading channels & VOD...")
        val channels = coroutineScope {
            val liveDeferred = async {
                catalogService.fetchLiveStreams(effectiveDns, profile.username, profile.password)
            }
            val vodDeferred = async {
                runCatching {
                    catalogService.fetchVodStreams(effectiveDns, profile.username, profile.password)
                }.getOrDefault(emptyList())
            }
            val seriesDeferred = async {
                runCatching {
                    catalogService.fetchSeries(effectiveDns, profile.username, profile.password)
                }.getOrDefault(emptyList())
            }

            val allChannels = ArrayList<ChannelEntity>(1024)

            liveDeferred.await().forEachIndexed { index, dto ->
                val streamId = dto.streamId?.trim().orEmpty()
                if (streamId.isNotEmpty()) {
                    val entityId = ChannelEntity.buildId(slot, CatalogType.LIVE, streamId)
                    val savedState = userStateMap[entityId]
                    val ext = dto.containerExtension?.trim().orEmpty().ifBlank { "ts" }
                    val categoryId = dto.categoryId?.trim().orEmpty()
                        .ifBlank { dto.categoryIds?.firstOrNull().orEmpty() }
                    allChannels.add(
                        ChannelEntity(
                            id = entityId,
                            playlistSlot = slot,
                            streamId = streamId,
                            name = dto.name?.trim().orEmpty().ifBlank { "Channel $streamId" },
                            streamIcon = dto.streamIcon?.trim().orEmpty(),
                            epgChannelId = dto.epgChannelId?.trim().orEmpty(),
                            categoryId = categoryId,
                            streamUrl = StreamUrlBuilder.buildLiveStreamUrl(
                                effectiveDns, profile.username, profile.password, streamId, ext
                            ),
                            type = CatalogType.LIVE,
                            isFavorite = savedState?.first ?: false,
                            lastWatchedAt = savedState?.second ?: 0L,
                            containerExtension = ext,
                            streamNum = dto.num?.trim()?.toIntOrNull() ?: (index + 1),
                            tvArchive = dto.tvArchive?.trim()?.toIntOrNull() ?: 0,
                            tvArchiveDuration = dto.tvArchiveDuration?.trim()?.toIntOrNull() ?: 0
                        )
                    )
                }
            }

            vodDeferred.await().forEachIndexed { index, dto ->
                val streamId = dto.streamId?.trim().orEmpty()
                if (streamId.isNotEmpty()) {
                    val entityId = ChannelEntity.buildId(slot, CatalogType.VOD, streamId)
                    val savedState = userStateMap[entityId]
                    val ext = dto.containerExtension?.trim().orEmpty().ifBlank { "mp4" }
                    val categoryId = dto.categoryId?.trim().orEmpty()
                        .ifBlank { dto.categoryIds?.firstOrNull().orEmpty() }
                    allChannels.add(
                        ChannelEntity(
                            id = entityId,
                            playlistSlot = slot,
                            streamId = streamId,
                            name = dto.name?.trim().orEmpty().ifBlank { "Movie $streamId" },
                            streamIcon = dto.streamIcon?.trim().orEmpty(),
                            categoryId = categoryId,
                            streamUrl = StreamUrlBuilder.buildVodStreamUrl(
                                effectiveDns, profile.username, profile.password, streamId, ext
                            ),
                            type = CatalogType.VOD,
                            isFavorite = savedState?.first ?: false,
                            lastWatchedAt = savedState?.second ?: 0L,
                            containerExtension = ext,
                            streamNum = dto.num?.trim()?.toIntOrNull() ?: (index + 1)
                        )
                    )
                }
            }

            seriesDeferred.await().forEachIndexed { index, dto ->
                val seriesId = dto.seriesId?.trim().orEmpty()
                if (seriesId.isNotEmpty()) {
                    val entityId = ChannelEntity.buildId(slot, CatalogType.SERIES, seriesId)
                    val savedState = userStateMap[entityId]
                    val categoryId = dto.categoryId?.trim().orEmpty()
                        .ifBlank { dto.categoryIds?.firstOrNull().orEmpty() }
                    allChannels.add(
                        ChannelEntity(
                            id = entityId,
                            playlistSlot = slot,
                            streamId = seriesId,
                            name = dto.name?.trim().orEmpty().ifBlank { "Series $seriesId" },
                            streamIcon = dto.cover?.trim().orEmpty(),
                            categoryId = categoryId,
                            streamUrl = "",
                            type = CatalogType.SERIES,
                            isFavorite = savedState?.first ?: false,
                            lastWatchedAt = savedState?.second ?: 0L,
                            streamNum = dto.num?.trim()?.toIntOrNull() ?: (index + 1)
                        )
                    )
                }
            }

            allChannels
        }
        catalogDao.replaceChannelsForSlot(slot, channels)

        var programsCount = 0
        if (includeEpg) {
            _syncState.value = CatalogSyncState.SyncingEpg("Syncing XMLTV EPG guide...")
            val xmltvUrl = StreamUrlBuilder.buildXmltvUrl(effectiveDns, profile.username, profile.password)
            programsCount = syncXmltvFromUrl(slot, xmltvUrl)
        }

        return CatalogSyncState.Ready(
            playlistSlot = slot,
            categoriesCount = categories.size,
            channelsCount = channels.size,
            programsCount = programsCount,
            syncedAtMillis = System.currentTimeMillis()
        )
    }

    private suspend fun syncM3uPlaylist(
        profile: PlaylistProfile,
        includeEpg: Boolean,
        lockMap: Map<String, Boolean>,
        userStateMap: Map<String, Pair<Boolean, Long>>
    ): CatalogSyncState.Ready {
        val slot = profile.slotNumber
        _syncState.value = CatalogSyncState.SyncingChannels("Downloading & parsing M3U...")

        val parsed = catalogService.openRawStream(profile.m3uUrl).use { body ->
            M3uParser.parse(body.byteStream(), slot)
        }

        val categories = parsed.categories.map { cat ->
            cat.copy(isLocked = lockMap[cat.id] ?: false)
        }
        val channels = parsed.channels.map { ch ->
            val savedState = userStateMap[ch.id]
            ch.copy(
                isFavorite = savedState?.first ?: false,
                lastWatchedAt = savedState?.second ?: 0L
            )
        }

        catalogDao.replaceCategoriesForSlot(slot, categories)
        catalogDao.replaceChannelsForSlot(slot, channels)

        var programsCount = 0
        val epgUrl = parsed.epgUrl
        if (includeEpg && !epgUrl.isNullOrBlank()) {
            _syncState.value = CatalogSyncState.SyncingEpg("Syncing XMLTV EPG guide...")
            programsCount = syncXmltvFromUrl(slot, epgUrl)
        }

        return CatalogSyncState.Ready(
            playlistSlot = slot,
            categoriesCount = categories.size,
            channelsCount = channels.size,
            programsCount = programsCount,
            syncedAtMillis = System.currentTimeMillis()
        )
    }

    private suspend fun syncXmltvFromUrl(playlistSlot: Int, xmltvUrl: String): Int {
        return runCatching {
            catalogService.openRawStream(xmltvUrl).use { body ->
                catalogDao.deleteEpgForSlot(playlistSlot)
                XmltvEpgParser.parseStreaming(
                    rawStream = body.byteStream(),
                    playlistSlot = playlistSlot
                ) { batch ->
                    catalogDao.insertEpgPrograms(batch)
                }
            }
        }.getOrDefault(0)
    }

    /**
     * Fetches short EPG (`get_short_epg`) for a single channel and caches it in Room
     * for instant Now/Next display.
     */
    suspend fun refreshShortEpg(
        profile: PlaylistProfile,
        workingDnsUrl: String,
        streamId: String,
        epgChannelId: String
    ): List<EpgProgramEntity> = withContext(Dispatchers.IO) {
        if (profile.type != PlaylistType.XTREAM) return@withContext emptyList()
        val effectiveDns = StreamUrlBuilder.normalizeDns(
            workingDnsUrl
                .ifBlank { profile.resolvedDnsUrl }
                .ifBlank { profile.dnsUrl }
        )
        if (effectiveDns.isBlank()) return@withContext emptyList()

        val items = runCatching {
            catalogService.fetchShortEpg(
                baseDns = effectiveDns,
                username = profile.username,
                password = profile.password,
                streamId = streamId
            )
        }.getOrDefault(emptyList())

        val targetChannelKey = epgChannelId.ifBlank { streamId }
        val entities = items.mapNotNull { item ->
            val startMs = parseShortEpgTime(item.startTimestamp, item.start)
            val endMs = parseShortEpgTime(item.stopTimestamp, item.end)
            val title = XtreamCatalogService.decodeXtreamText(item.title)
            if (startMs > 0L && endMs > startMs && title.isNotEmpty()) {
                EpgProgramEntity(
                    playlistSlot = profile.slotNumber,
                    epgChannelId = targetChannelKey,
                    title = title,
                    description = XtreamCatalogService.decodeXtreamText(item.description),
                    startTimeMillis = startMs,
                    endTimeMillis = endMs
                )
            } else {
                null
            }
        }

        if (entities.isNotEmpty()) {
            catalogDao.replaceEpgForChannel(profile.slotNumber, targetChannelKey, entities)
        }
        entities
    }

    private fun mapCategories(
        playlistSlot: Int,
        type: CatalogType,
        dtos: List<XtreamCategoryDto>,
        lockMap: Map<String, Boolean>
    ): List<CategoryEntity> = dtos.mapIndexedNotNull { index, dto ->
        val catId = dto.categoryId?.trim().orEmpty()
        if (catId.isEmpty()) return@mapIndexedNotNull null
        val id = CategoryEntity.buildId(playlistSlot, type, catId)
        CategoryEntity(
            id = id,
            playlistSlot = playlistSlot,
            categoryId = catId,
            categoryName = dto.categoryName?.trim().orEmpty().ifBlank { "Category $catId" },
            type = type,
            isLocked = lockMap[id] ?: false,
            sortOrder = index
        )
    }

    private fun parseShortEpgTime(timestampSec: String?, dateStr: String?): Long {
        val epochSec = timestampSec?.trim()?.toLongOrNull()
        if (epochSec != null && epochSec > 0L) {
            return epochSec * 1000L
        }
        if (!dateStr.isNullOrBlank()) {
            val parsed = runCatching {
                SimpleDateFormat("yyyy-MM-dd HH:mm:ss", Locale.US).apply {
                    timeZone = TimeZone.getTimeZone("UTC")
                }.parse(dateStr.trim())?.time
            }.getOrNull()
            if (parsed != null) return parsed
        }
        return 0L
    }

    companion object {
        const val ALL_CATEGORIES_ID = "__ALL__"
    }
}
