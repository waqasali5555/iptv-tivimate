package com.plextech.tvplayer.ui.viewmodel

import android.app.Application
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import com.plextech.tvplayer.TvPlayerApp
import com.plextech.tvplayer.data.local.CatalogType
import com.plextech.tvplayer.data.local.CategoryEntity
import com.plextech.tvplayer.data.local.ChannelEntity
import com.plextech.tvplayer.data.local.EpgProgramEntity
import com.plextech.tvplayer.data.model.PlaylistProfile
import com.plextech.tvplayer.data.repository.CatalogRepository
import com.plextech.tvplayer.data.repository.CatalogSyncState
import com.plextech.tvplayer.player.ExoPlayerManager
import com.plextech.tvplayer.ui.components.PinPromptMode
import com.plextech.tvplayer.util.DeviceIdentity
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.flatMapLatest
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

enum class HomeSection(val label: String) {
    LIVE("Live TV"),
    VOD("Movies"),
    SERIES("Series"),
    FAVORITES("Favorites"),
    SEARCH("Search")
}

enum class PinActionType {
    UNLOCK_AND_OPEN_CATEGORY,
    SET_PIN_AND_LOCK_CATEGORY,
    PERMANENTLY_UNLOCK_CATEGORY,
    SETTINGS_SET_PIN,
    SETTINGS_CHANGE_PIN,
    SETTINGS_DISABLE_PIN
}

data class PinPromptRequest(
    val mode: PinPromptMode,
    val title: String,
    val subtitle: String? = null,
    val targetCategory: CategoryEntity? = null,
    val actionType: PinActionType
)

data class HomeUiState(
    val playlistProfile: PlaylistProfile? = null,
    val workingDnsUrl: String = "",
    val activeSection: HomeSection = HomeSection.LIVE,
    val selectedCategoryId: String = CatalogRepository.ALL_CATEGORIES_ID,
    val searchQuery: String = "",
    val selectedChannel: ChannelEntity? = null,
    val isFullscreenPlayer: Boolean = false,
    val isOsdVisible: Boolean = false,
    val isNavRailExpanded: Boolean = false,
    val showSettingsDialog: Boolean = false,
    val isSyncingAdmin: Boolean = false,
    val adminSyncMessage: String? = null,
    val infoMessage: String? = null
)

@OptIn(ExperimentalCoroutinesApi::class)
class HomeViewModel(application: Application) : AndroidViewModel(application) {

    private val app = application as TvPlayerApp
    private val catalogRepository = app.catalogRepository
    private val playlistRepository = app.playlistRepository
    val parentalControlManager = app.parentalControlManager
    private val deviceIdentityManager = app.deviceIdentityManager

    val exoPlayerManager = ExoPlayerManager(application)
    val syncState: StateFlow<CatalogSyncState> = catalogRepository.syncState
    val isPinEnabled: StateFlow<Boolean> = parentalControlManager.isPinEnabled

    val deviceIdentity: DeviceIdentity by lazy {
        deviceIdentityManager.getDeviceIdentity()
    }

    private val _uiState = MutableStateFlow(HomeUiState())
    val uiState: StateFlow<HomeUiState> = _uiState.asStateFlow()

    private val _unlockedCategoryIds = MutableStateFlow<Set<String>>(emptySet())
    val unlockedCategoryIds: StateFlow<Set<String>> = _unlockedCategoryIds.asStateFlow()

    private val _activePinRequest = MutableStateFlow<PinPromptRequest?>(null)
    val activePinRequest: StateFlow<PinPromptRequest?> = _activePinRequest.asStateFlow()

    private val _nowTickMillis = MutableStateFlow(System.currentTimeMillis())
    val nowTickMillis: StateFlow<Long> = _nowTickMillis.asStateFlow()

    private var previewFocusJob: Job? = null
    private var lastSyncedSlot: Int? = null

    init {
        viewModelScope.launch {
            while (true) {
                delay(30_000L)
                _nowTickMillis.value = System.currentTimeMillis()
            }
        }
    }

    private val slotAndTypeFlow = _uiState.map { state ->
        val slot = state.playlistProfile?.slotNumber ?: -1
        val type = when (state.activeSection) {
            HomeSection.VOD -> CatalogType.VOD
            HomeSection.SERIES -> CatalogType.SERIES
            else -> CatalogType.LIVE
        }
        slot to type
    }

    val categories: StateFlow<List<CategoryEntity>> = slotAndTypeFlow
        .flatMapLatest { (slot, type) ->
            if (slot <= 0) flowOf(emptyList())
            else catalogRepository.observeCategories(slot, type)
        }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), emptyList())

    private val allSlotLockedCategoriesFlow = _uiState
        .map { it.playlistProfile?.slotNumber ?: -1 }
        .flatMapLatest { slot ->
            if (slot <= 0) {
                flowOf(emptyList())
            } else {
                combine(
                    catalogRepository.observeCategories(slot, CatalogType.LIVE),
                    catalogRepository.observeCategories(slot, CatalogType.VOD),
                    catalogRepository.observeCategories(slot, CatalogType.SERIES)
                ) { live, vod, series -> live + vod + series }
            }
        }

    val categoryChannelCounts: StateFlow<Map<String, Int>> = slotAndTypeFlow
        .flatMapLatest { (slot, type) ->
            if (slot <= 0) flowOf(emptyList())
            else catalogRepository.observeChannels(slot, type, CatalogRepository.ALL_CATEGORIES_ID)
        }
        .map { list ->
            list.groupingBy { it.categoryId }.eachCount()
        }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), emptyMap())

    private val rawChannelsFlow = _uiState
        .flatMapLatest { state ->
            val slot = state.playlistProfile?.slotNumber ?: -1
            if (slot <= 0) return@flatMapLatest flowOf(emptyList())

            when (state.activeSection) {
                HomeSection.FAVORITES -> catalogRepository.observeFavorites(slot)
                HomeSection.SEARCH -> {
                    if (state.searchQuery.isBlank()) {
                        catalogRepository.observeChannels(slot, CatalogType.LIVE, CatalogRepository.ALL_CATEGORIES_ID)
                    } else {
                        catalogRepository.searchChannels(slot, state.searchQuery)
                    }
                }
                HomeSection.VOD -> catalogRepository.observeChannels(slot, CatalogType.VOD, state.selectedCategoryId)
                HomeSection.SERIES -> catalogRepository.observeChannels(slot, CatalogType.SERIES, state.selectedCategoryId)
                HomeSection.LIVE -> catalogRepository.observeChannels(slot, CatalogType.LIVE, state.selectedCategoryId)
            }
        }

    // Automatically hide channels from locked categories unless unlocked in the current session
    val channels: StateFlow<List<ChannelEntity>> = combine(
        rawChannelsFlow,
        allSlotLockedCategoriesFlow,
        unlockedCategoryIds,
        isPinEnabled
    ) { rawChannels, allCategories, unlockedIds, pinEnabled ->
        if (!pinEnabled) {
            rawChannels
        } else {
            val hiddenKeys = allCategories
                .filter { it.isLocked && it.id !in unlockedIds }
                .map { it.type to it.categoryId }
                .toSet()
            if (hiddenKeys.isEmpty()) rawChannels
            else rawChannels.filterNot { (it.type to it.categoryId) in hiddenKeys }
        }
    }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), emptyList())

    val currentProgramsByEpgId: StateFlow<Map<String, EpgProgramEntity>> = combine(
        _uiState.map { it.playlistProfile?.slotNumber ?: -1 },
        _nowTickMillis
    ) { slot, nowMs -> slot to nowMs }
        .flatMapLatest { (slot, nowMs) ->
            if (slot <= 0) flowOf(emptyList())
            else catalogRepository.observeCurrentProgramsForSlot(slot, nowMs)
        }
        .map { programs ->
            programs.associateBy { it.epgChannelId }
        }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), emptyMap())

    val selectedChannelUpcomingEpg: StateFlow<List<EpgProgramEntity>> = combine(
        _uiState.map { state ->
            val slot = state.playlistProfile?.slotNumber ?: -1
            val ch = state.selectedChannel
            val epgKey = ch?.epgChannelId?.ifBlank { ch.streamId }.orEmpty()
            slot to epgKey
        },
        _nowTickMillis
    ) { (slot, epgKey), nowMs -> Triple(slot, epgKey, nowMs) }
        .flatMapLatest { (slot, epgKey, nowMs) ->
            if (slot <= 0 || epgKey.isBlank()) flowOf(emptyList())
            else catalogRepository.observeUpcomingPrograms(slot, epgKey, nowMs, limit = 6)
        }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), emptyList())

    fun initSession(profile: PlaylistProfile, workingDnsUrl: String) {
        val currentSlot = _uiState.value.playlistProfile?.slotNumber
        val currentDns = _uiState.value.workingDnsUrl
        if (currentSlot == profile.slotNumber && currentDns == workingDnsUrl && lastSyncedSlot == profile.slotNumber) {
            return
        }

        _unlockedCategoryIds.value = emptySet()
        _uiState.update {
            it.copy(
                playlistProfile = profile,
                workingDnsUrl = workingDnsUrl,
                selectedCategoryId = CatalogRepository.ALL_CATEGORIES_ID,
                selectedChannel = null,
                isFullscreenPlayer = false,
                isOsdVisible = false,
                infoMessage = null
            )
        }

        viewModelScope.launch {
            val cachedChannels = catalogRepository.observeChannels(
                profile.slotNumber,
                CatalogType.LIVE,
                CatalogRepository.ALL_CATEGORIES_ID
            ).first()

            lastSyncedSlot = profile.slotNumber
            if (cachedChannels.isEmpty()) {
                catalogRepository.syncPlaylist(profile, workingDnsUrl, includeEpg = true)
            } else {
                val liveCats = catalogRepository.observeCategories(profile.slotNumber, CatalogType.LIVE).first()
                val lockedCatIds = if (parentalControlManager.isPinSet()) {
                    liveCats.filter { it.isLocked }.map { it.categoryId }.toSet()
                } else emptySet()
                cachedChannels.firstOrNull { it.categoryId !in lockedCatIds }?.let { firstCh ->
                    selectAndPreviewChannel(firstCh, openFullscreen = false)
                }
            }
        }
    }

    fun refreshCatalog() {
        val state = _uiState.value
        val profile = state.playlistProfile ?: return
        viewModelScope.launch {
            catalogRepository.syncPlaylist(profile, state.workingDnsUrl, includeEpg = true)
        }
    }

    fun selectSection(section: HomeSection) {
        _uiState.update {
            it.copy(
                activeSection = section,
                selectedCategoryId = CatalogRepository.ALL_CATEGORIES_ID,
                infoMessage = null
            )
        }
    }

    fun selectCategory(categoryId: String) {
        _uiState.update { it.copy(selectedCategoryId = categoryId, infoMessage = null) }
    }

    fun onCategoryClicked(category: CategoryEntity) {
        if (category.isLocked &&
            parentalControlManager.isPinSet() &&
            category.id !in _unlockedCategoryIds.value
        ) {
            _activePinRequest.value = PinPromptRequest(
                mode = PinPromptMode.VERIFY_UNLOCK,
                title = "Unlock Category",
                subtitle = "Enter PIN to access \"${category.categoryName}\"",
                targetCategory = category,
                actionType = PinActionType.UNLOCK_AND_OPEN_CATEGORY
            )
        } else {
            selectCategory(category.categoryId)
        }
    }

    fun onToggleCategoryLockClicked(category: CategoryEntity) {
        if (!category.isLocked) {
            if (!parentalControlManager.isPinSet()) {
                _activePinRequest.value = PinPromptRequest(
                    mode = PinPromptMode.SET_NEW_PIN,
                    title = "Set Parental PIN",
                    subtitle = "Create a 4-digit PIN to lock \"${category.categoryName}\"",
                    targetCategory = category,
                    actionType = PinActionType.SET_PIN_AND_LOCK_CATEGORY
                )
            } else {
                viewModelScope.launch {
                    catalogRepository.toggleCategoryLock(category.id, currentlyLocked = false)
                    _unlockedCategoryIds.update { it - category.id }
                    _uiState.update {
                        it.copy(infoMessage = "Locked \"${category.categoryName}\".")
                    }
                }
            }
        } else {
            if (parentalControlManager.isPinSet()) {
                _activePinRequest.value = PinPromptRequest(
                    mode = PinPromptMode.VERIFY_UNLOCK,
                    title = "Remove Category Lock",
                    subtitle = "Enter PIN to unlock \"${category.categoryName}\"",
                    targetCategory = category,
                    actionType = PinActionType.PERMANENTLY_UNLOCK_CATEGORY
                )
            } else {
                viewModelScope.launch {
                    catalogRepository.toggleCategoryLock(category.id, currentlyLocked = true)
                    _uiState.update {
                        it.copy(infoMessage = "Unlocked \"${category.categoryName}\".")
                    }
                }
            }
        }
    }

    fun onPinPromptSuccess() {
        val request = _activePinRequest.value ?: return
        _activePinRequest.value = null
        val category = request.targetCategory

        when (request.actionType) {
            PinActionType.UNLOCK_AND_OPEN_CATEGORY -> {
                if (category != null) {
                    _unlockedCategoryIds.update { it + category.id }
                    selectCategory(category.categoryId)
                }
            }
            PinActionType.SET_PIN_AND_LOCK_CATEGORY -> {
                if (category != null) {
                    viewModelScope.launch {
                        catalogRepository.toggleCategoryLock(category.id, currentlyLocked = false)
                        _unlockedCategoryIds.update { it - category.id }
                        _uiState.update {
                            it.copy(infoMessage = "Parental PIN set & \"${category.categoryName}\" locked.")
                        }
                    }
                }
            }
            PinActionType.PERMANENTLY_UNLOCK_CATEGORY -> {
                if (category != null) {
                    viewModelScope.launch {
                        catalogRepository.toggleCategoryLock(category.id, currentlyLocked = true)
                        _unlockedCategoryIds.update { it + category.id }
                        _uiState.update {
                            it.copy(infoMessage = "Removed lock on \"${category.categoryName}\".")
                        }
                    }
                }
            }
            PinActionType.SETTINGS_SET_PIN -> {
                _uiState.update { it.copy(infoMessage = "Parental PIN enabled.") }
            }
            PinActionType.SETTINGS_CHANGE_PIN -> {
                _uiState.update { it.copy(infoMessage = "Parental PIN updated.") }
            }
            PinActionType.SETTINGS_DISABLE_PIN -> {
                _unlockedCategoryIds.value = emptySet()
                _uiState.update { it.copy(infoMessage = "Parental PIN disabled.") }
            }
        }
    }

    fun dismissPinPrompt() {
        _activePinRequest.value = null
    }

    // -------------------------------------------------------------------------
    // Settings Dialog Actions
    // -------------------------------------------------------------------------

    fun openSettingsDialog() {
        _uiState.update { it.copy(showSettingsDialog = true, adminSyncMessage = null) }
    }

    fun dismissSettingsDialog() {
        _uiState.update { it.copy(showSettingsDialog = false) }
    }

    fun requestSetPinFromSettings() {
        _activePinRequest.value = PinPromptRequest(
            mode = PinPromptMode.SET_NEW_PIN,
            title = "Set Parental PIN",
            actionType = PinActionType.SETTINGS_SET_PIN
        )
    }

    fun requestChangePinFromSettings() {
        _activePinRequest.value = PinPromptRequest(
            mode = PinPromptMode.CHANGE_PIN,
            title = "Change Parental PIN",
            actionType = PinActionType.SETTINGS_CHANGE_PIN
        )
    }

    fun requestDisablePinFromSettings() {
        _activePinRequest.value = PinPromptRequest(
            mode = PinPromptMode.DISABLE_PIN,
            title = "Disable Parental PIN",
            actionType = PinActionType.SETTINGS_DISABLE_PIN
        )
    }

    fun syncAdminFromSettings() {
        if (_uiState.value.isSyncingAdmin) return
        viewModelScope.launch {
            _uiState.update { it.copy(isSyncingAdmin = true, adminSyncMessage = null) }
            val result = playlistRepository.syncFromAdminPanel(
                mac = deviceIdentity.macAddress,
                key = deviceIdentity.deviceKey
            )
            _uiState.update {
                it.copy(isSyncingAdmin = false, adminSyncMessage = result.message)
            }
        }
    }

    fun updateSearchQuery(query: String) {
        _uiState.update { it.copy(searchQuery = query) }
    }

    fun toggleNavRailExpanded() {
        _uiState.update { it.copy(isNavRailExpanded = !it.isNavRailExpanded) }
    }

    fun onChannelFocused(channel: ChannelEntity) {
        if (channel.type != CatalogType.LIVE) return
        if (_uiState.value.selectedChannel?.id == channel.id) return

        previewFocusJob?.cancel()
        previewFocusJob = viewModelScope.launch {
            delay(400L)
            selectAndPreviewChannel(channel, openFullscreen = false)
        }
    }

    fun onChannelClicked(channel: ChannelEntity) {
        previewFocusJob?.cancel()
        when (channel.type) {
            CatalogType.LIVE -> {
                val alreadySelected = _uiState.value.selectedChannel?.id == channel.id
                selectAndPreviewChannel(channel, openFullscreen = alreadySelected)
            }
            CatalogType.VOD -> {
                selectAndPreviewChannel(channel, openFullscreen = true)
            }
            CatalogType.SERIES -> {
                if (channel.streamUrl.isNotBlank()) {
                    selectAndPreviewChannel(channel, openFullscreen = true)
                } else {
                    _uiState.update {
                        it.copy(
                            selectedChannel = channel,
                            infoMessage = "Series episodes view for \"${channel.name}\" arrives in a future module."
                        )
                    }
                }
            }
        }
    }

    fun selectChannelForFullscreen(channel: ChannelEntity) {
        previewFocusJob?.cancel()
        selectAndPreviewChannel(channel, openFullscreen = true)
    }

    fun openSelectedInFullscreen() {
        val current = _uiState.value.selectedChannel ?: return
        if (current.streamUrl.isNotBlank()) {
            _uiState.update { it.copy(isFullscreenPlayer = true, isOsdVisible = true) }
        }
    }

    fun exitFullscreen() {
        _uiState.update { it.copy(isFullscreenPlayer = false, isOsdVisible = false) }
    }

    fun showOsd() {
        _uiState.update { it.copy(isOsdVisible = true) }
    }

    fun hideOsd() {
        _uiState.update { it.copy(isOsdVisible = false) }
    }

    fun toggleOsd() {
        _uiState.update { it.copy(isOsdVisible = !it.isOsdVisible) }
    }

    fun zapNextChannel() {
        zapByOffset(1)
    }

    fun zapPreviousChannel() {
        zapByOffset(-1)
    }

    private fun zapByOffset(delta: Int) {
        val list = channels.value.filter { it.streamUrl.isNotBlank() }
        if (list.isEmpty()) return
        val currentIdx = list.indexOfFirst { it.id == _uiState.value.selectedChannel?.id }
        val nextIdx = if (currentIdx == -1) {
            0
        } else {
            (currentIdx + delta + list.size) % list.size
        }
        val target = list[nextIdx]
        selectAndPreviewChannel(target, openFullscreen = _uiState.value.isFullscreenPlayer)
        _uiState.update { it.copy(isOsdVisible = true) }
    }

    fun toggleFavorite(channel: ChannelEntity) {
        viewModelScope.launch {
            catalogRepository.toggleFavorite(channel.id, channel.isFavorite)
            if (_uiState.value.selectedChannel?.id == channel.id) {
                _uiState.update {
                    it.copy(selectedChannel = channel.copy(isFavorite = !channel.isFavorite))
                }
            }
        }
    }

    fun clearInfoMessage() {
        _uiState.update { it.copy(infoMessage = null) }
    }

    private fun selectAndPreviewChannel(channel: ChannelEntity, openFullscreen: Boolean) {
        _uiState.update {
            it.copy(
                selectedChannel = channel,
                isFullscreenPlayer = openFullscreen,
                isOsdVisible = openFullscreen,
                infoMessage = null
            )
        }
        if (channel.streamUrl.isNotBlank()) {
            exoPlayerManager.playStream(channel.streamUrl)
            viewModelScope.launch {
                catalogRepository.markWatched(channel.id)
            }
        }

        val profile = _uiState.value.playlistProfile
        val dns = _uiState.value.workingDnsUrl
        if (profile != null && channel.type == CatalogType.LIVE) {
            viewModelScope.launch {
                catalogRepository.refreshShortEpg(
                    profile = profile,
                    workingDnsUrl = dns,
                    streamId = channel.streamId,
                    epgChannelId = channel.epgChannelId
                )
            }
        }
    }

    override fun onCleared() {
        previewFocusJob?.cancel()
        exoPlayerManager.release()
        super.onCleared()
    }
}
