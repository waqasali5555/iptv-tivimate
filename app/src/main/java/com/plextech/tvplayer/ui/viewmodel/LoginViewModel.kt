package com.plextech.tvplayer.ui.viewmodel

import android.app.Application
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import com.plextech.tvplayer.TvPlayerApp
import com.plextech.tvplayer.config.BrandConfig
import com.plextech.tvplayer.data.model.DnsAttemptLog
import com.plextech.tvplayer.data.model.DnsSessionStatus
import com.plextech.tvplayer.data.model.PlaylistProfile
import com.plextech.tvplayer.data.model.PlaylistType
import com.plextech.tvplayer.data.model.XtreamLoginResult
import com.plextech.tvplayer.util.DeviceIdentity
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

data class LoginUiState(
    val deviceIdentity: DeviceIdentity,
    val formattedDeviceInfo: String,
    val selectedSlot: Int = 1,
    val playlistType: PlaylistType = PlaylistType.XTREAM,
    val playlistName: String = "",
    val username: String = "",
    val password: String = "",
    val customDnsUrl: String = "",
    val m3uUrl: String = "",
    val isSubmitting: Boolean = false,
    val isSyncingAdmin: Boolean = false,
    val statusMessage: String? = null,
    val isErrorStatus: Boolean = false,
    val dnsAttempts: List<DnsAttemptLog> = emptyList()
)

class LoginViewModel(application: Application) : AndroidViewModel(application) {

    private val app = application as TvPlayerApp
    private val identityManager = app.deviceIdentityManager
    private val playlistRepository = app.playlistRepository
    private val authService = app.xtreamAuthService

    val playlists: StateFlow<List<PlaylistProfile>> = playlistRepository.playlists
    val dnsSessionStatus: StateFlow<DnsSessionStatus> = authService.dnsSessionStatus

    private val _uiState = MutableStateFlow(createInitialState())
    val uiState: StateFlow<LoginUiState> = _uiState.asStateFlow()

    private fun createInitialState(): LoginUiState {
        val identity = identityManager.getDeviceIdentity()
        val stored = playlistRepository.getPlaylists()
        val firstEmptySlot = (1..BrandConfig.MAX_PLAYLISTS_PER_MAC)
            .firstOrNull { slot -> stored.none { it.slotNumber == slot } }
            ?: 1

        return LoginUiState(
            deviceIdentity = identity,
            formattedDeviceInfo = identityManager.formatDeviceInfoForDisplay(),
            selectedSlot = firstEmptySlot
        )
    }

    fun selectSlot(slotNumber: Int) {
        val existing = playlistRepository.getPlaylistForSlot(slotNumber)
        if (existing != null) {
            loadProfileIntoForm(existing)
        } else {
            _uiState.update {
                it.copy(
                    selectedSlot = slotNumber,
                    playlistName = "",
                    username = "",
                    password = "",
                    customDnsUrl = "",
                    m3uUrl = "",
                    statusMessage = null,
                    isErrorStatus = false,
                    dnsAttempts = emptyList()
                )
            }
        }
    }

    fun loadProfileIntoForm(profile: PlaylistProfile) {
        _uiState.update {
            it.copy(
                selectedSlot = profile.slotNumber,
                playlistType = profile.type,
                playlistName = profile.name,
                username = profile.username,
                password = profile.password,
                customDnsUrl = profile.dnsUrl,
                m3uUrl = profile.m3uUrl,
                statusMessage = "Editing Slot ${profile.slotNumber}: ${profile.name}",
                isErrorStatus = false,
                dnsAttempts = emptyList()
            )
        }
    }

    fun setPlaylistType(type: PlaylistType) {
        _uiState.update {
            it.copy(
                playlistType = type,
                statusMessage = null,
                isErrorStatus = false
            )
        }
    }

    fun updatePlaylistName(value: String) {
        _uiState.update { it.copy(playlistName = value) }
    }

    fun updateUsername(value: String) {
        _uiState.update { it.copy(username = value) }
    }

    fun updatePassword(value: String) {
        _uiState.update { it.copy(password = value) }
    }

    fun updateCustomDnsUrl(value: String) {
        _uiState.update { it.copy(customDnsUrl = value) }
    }

    fun updateM3uUrl(value: String) {
        _uiState.update { it.copy(m3uUrl = value) }
    }

    fun deleteSlot(slotNumber: Int) {
        playlistRepository.deletePlaylist(slotNumber)
        authService.resetStatus()
        _uiState.update {
            val shouldClearForm = it.selectedSlot == slotNumber
            it.copy(
                playlistName = if (shouldClearForm) "" else it.playlistName,
                username = if (shouldClearForm) "" else it.username,
                password = if (shouldClearForm) "" else it.password,
                customDnsUrl = if (shouldClearForm) "" else it.customDnsUrl,
                m3uUrl = if (shouldClearForm) "" else it.m3uUrl,
                statusMessage = "Removed playlist from Slot $slotNumber.",
                isErrorStatus = false,
                dnsAttempts = emptyList()
            )
        }
    }

    fun syncFromAdminPanel() {
        if (_uiState.value.isSyncingAdmin) return
        val identity = _uiState.value.deviceIdentity
        viewModelScope.launch {
            _uiState.update {
                it.copy(
                    isSyncingAdmin = true,
                    statusMessage = "Syncing playlists for MAC ${identity.macAddress}...",
                    isErrorStatus = false
                )
            }
            val result = playlistRepository.syncFromAdminPanel(
                mac = identity.macAddress,
                key = identity.deviceKey
            )
            _uiState.update {
                it.copy(
                    isSyncingAdmin = false,
                    statusMessage = result.message,
                    isErrorStatus = !result.success
                )
            }
        }
    }

    fun connectSavedPlaylist(
        profile: PlaylistProfile,
        onConnected: (PlaylistProfile, String) -> Unit
    ) {
        loadProfileIntoForm(profile)
        authenticateAndConnect(profile, onConnected)
    }

    fun submitFormAndConnect(onConnected: (PlaylistProfile, String) -> Unit) {
        val state = _uiState.value
        val name = state.playlistName.trim().ifBlank { "Playlist ${state.selectedSlot}" }
        val draftProfile = PlaylistProfile(
            slotNumber = state.selectedSlot,
            name = name,
            type = state.playlistType,
            dnsUrl = state.customDnsUrl.trim(),
            username = state.username.trim(),
            password = state.password.trim(),
            m3uUrl = state.m3uUrl.trim()
        )
        authenticateAndConnect(draftProfile, onConnected)
    }

    private fun authenticateAndConnect(
        profile: PlaylistProfile,
        onConnected: (PlaylistProfile, String) -> Unit
    ) {
        if (_uiState.value.isSubmitting) return

        viewModelScope.launch {
            _uiState.update {
                it.copy(
                    isSubmitting = true,
                    statusMessage = when (profile.type) {
                        PlaylistType.XTREAM ->
                            if (profile.dnsUrl.isBlank()) "Testing ${BrandConfig.getEffectiveDnsServers().size} DNS servers..."
                            else "Connecting to ${profile.dnsUrl}..."
                        PlaylistType.M3U -> "Validating M3U playlist..."
                    },
                    isErrorStatus = false,
                    dnsAttempts = emptyList()
                )
            }

            when (profile.type) {
                PlaylistType.XTREAM -> {
                    when (
                        val result = authService.authenticateWithFailover(
                            username = profile.username,
                            password = profile.password,
                            customDnsUrl = profile.dnsUrl
                        )
                    ) {
                        is XtreamLoginResult.Success -> {
                            val updatedProfile = profile.copy(
                                resolvedDnsUrl = result.workingDnsUrl
                            )
                            val saved = playlistRepository.savePlaylist(updatedProfile)
                            if (saved.isSuccess) {
                                val finalProfile = saved.getOrThrow()
                                playlistRepository.setActivePlaylist(finalProfile.slotNumber)
                                _uiState.update {
                                    it.copy(
                                        isSubmitting = false,
                                        statusMessage = "Connected via ${result.workingDnsUrl}",
                                        isErrorStatus = false,
                                        dnsAttempts = result.attempts
                                    )
                                }
                                onConnected(finalProfile, result.workingDnsUrl)
                            } else {
                                _uiState.update {
                                    it.copy(
                                        isSubmitting = false,
                                        statusMessage = saved.exceptionOrNull()?.message ?: "Failed to save playlist.",
                                        isErrorStatus = true,
                                        dnsAttempts = result.attempts
                                    )
                                }
                            }
                        }

                        is XtreamLoginResult.Failure -> {
                            _uiState.update {
                                it.copy(
                                    isSubmitting = false,
                                    statusMessage = result.message,
                                    isErrorStatus = true,
                                    dnsAttempts = result.attempts
                                )
                            }
                        }
                    }
                }

                PlaylistType.M3U -> {
                    val validation = authService.validateM3uUrl(profile.m3uUrl)
                    validation.fold(
                        onSuccess = { validUrl ->
                            val updatedProfile = profile.copy(resolvedDnsUrl = validUrl)
                            val saved = playlistRepository.savePlaylist(updatedProfile)
                            if (saved.isSuccess) {
                                val finalProfile = saved.getOrThrow()
                                playlistRepository.setActivePlaylist(finalProfile.slotNumber)
                                _uiState.update {
                                    it.copy(
                                        isSubmitting = false,
                                        statusMessage = "Connected M3U playlist.",
                                        isErrorStatus = false
                                    )
                                }
                                onConnected(finalProfile, validUrl)
                            } else {
                                _uiState.update {
                                    it.copy(
                                        isSubmitting = false,
                                        statusMessage = saved.exceptionOrNull()?.message ?: "Failed to save M3U.",
                                        isErrorStatus = true
                                    )
                                }
                            }
                        },
                        onFailure = { error ->
                            _uiState.update {
                                it.copy(
                                    isSubmitting = false,
                                    statusMessage = error.message ?: "Unable to connect M3U URL.",
                                    isErrorStatus = true
                                )
                            }
                        }
                    )
                }
            }
        }
    }
}
