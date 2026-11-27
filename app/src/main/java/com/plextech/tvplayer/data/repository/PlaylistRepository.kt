package com.plextech.tvplayer.data.repository

import android.content.Context
import com.google.gson.Gson
import com.google.gson.reflect.TypeToken
import com.plextech.tvplayer.config.BrandConfig
import com.plextech.tvplayer.data.model.AdminConfigResponse
import com.plextech.tvplayer.data.model.AdminSyncResult
import com.plextech.tvplayer.data.model.PlaylistProfile
import com.plextech.tvplayer.data.model.PlaylistType
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.withContext
import okhttp3.HttpUrl.Companion.toHttpUrlOrNull
import okhttp3.OkHttpClient
import okhttp3.Request
import java.util.concurrent.TimeUnit

/**
 * Local storage and Admin Panel sync repository for up to [BrandConfig.MAX_PLAYLISTS_PER_MAC]
 * IPTV playlist profiles per device MAC address.
 */
class PlaylistRepository(context: Context) {

    private val appContext = context.applicationContext
    private val prefs = appContext.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
    private val gson = Gson()

    private val httpClient: OkHttpClient = OkHttpClient.Builder()
        .connectTimeout(8, TimeUnit.SECONDS)
        .readTimeout(10, TimeUnit.SECONDS)
        .followRedirects(true)
        .followSslRedirects(true)
        .build()

    private val _playlists = MutableStateFlow(loadStoredPlaylists())
    val playlists: StateFlow<List<PlaylistProfile>> = _playlists.asStateFlow()

    private val _activePlaylist = MutableStateFlow(loadActivePlaylist(_playlists.value))
    val activePlaylist: StateFlow<PlaylistProfile?> = _activePlaylist.asStateFlow()

    init {
        val cachedDns = loadStoredRuntimeDns()
        if (cachedDns.isNotEmpty()) {
            BrandConfig.updateRuntimeDnsServers(cachedDns)
        }
    }

    fun getPlaylists(): List<PlaylistProfile> = _playlists.value

    fun getPlaylistForSlot(slotNumber: Int): PlaylistProfile? =
        _playlists.value.firstOrNull { it.slotNumber == slotNumber }

    fun savePlaylist(profile: PlaylistProfile): Result<PlaylistProfile> {
        if (profile.slotNumber !in 1..BrandConfig.MAX_PLAYLISTS_PER_MAC) {
            return Result.failure(
                IllegalArgumentException("Slot must be between 1 and ${BrandConfig.MAX_PLAYLISTS_PER_MAC}")
            )
        }
        val normalizedName = profile.name.trim().ifBlank { "Playlist ${profile.slotNumber}" }
        when (profile.type) {
            PlaylistType.XTREAM -> {
                if (profile.username.isBlank() || profile.password.isBlank()) {
                    return Result.failure(IllegalArgumentException("Username and password are required."))
                }
            }
            PlaylistType.M3U -> {
                if (profile.m3uUrl.isBlank()) {
                    return Result.failure(IllegalArgumentException("M3U playlist URL is required."))
                }
            }
        }

        val sanitized = profile.copy(
            name = normalizedName,
            dnsUrl = profile.dnsUrl.trim().trimEnd('/'),
            username = profile.username.trim(),
            password = profile.password.trim(),
            m3uUrl = profile.m3uUrl.trim(),
            resolvedDnsUrl = profile.resolvedDnsUrl.trim().trimEnd('/'),
            updatedAt = System.currentTimeMillis()
        )

        val updated = (_playlists.value.filterNot { it.slotNumber == sanitized.slotNumber } + sanitized)
            .sortedBy { it.slotNumber }
        persistPlaylists(updated)
        _playlists.value = updated

        if (_activePlaylist.value?.slotNumber == sanitized.slotNumber) {
            _activePlaylist.value = sanitized
        }
        return Result.success(sanitized)
    }

    fun deletePlaylist(slotNumber: Int) {
        val updated = _playlists.value.filterNot { it.slotNumber == slotNumber }
        persistPlaylists(updated)
        _playlists.value = updated

        if (_activePlaylist.value?.slotNumber == slotNumber) {
            prefs.edit().remove(KEY_ACTIVE_SLOT).apply()
            _activePlaylist.value = null
        }
    }

    fun setActivePlaylist(slotNumber: Int): PlaylistProfile? {
        val target = getPlaylistForSlot(slotNumber) ?: return null
        prefs.edit().putInt(KEY_ACTIVE_SLOT, slotNumber).apply()
        _activePlaylist.value = target
        return target
    }

    /**
     * Syncs failover DNS list and assigned playlists for [mac] and [key] from
     * `${BrandConfig.ADMIN_PANEL_URL}/api/get_config.php`.
     * Falls back cleanly to local mode when [BrandConfig.ADMIN_PANEL_URL] is blank.
     */
    suspend fun syncFromAdminPanel(mac: String, key: String): AdminSyncResult =
        withContext(Dispatchers.IO) {
            val rawAdminUrl = BrandConfig.ADMIN_PANEL_URL.trim().trimEnd('/')
            if (rawAdminUrl.isBlank()) {
                delay(450)
                val currentCount = _playlists.value.size
                return@withContext AdminSyncResult(
                    success = true,
                    isMockFallback = true,
                    syncedCount = currentCount,
                    message = "Local mode active (Admin Panel URL not set). MAC $mac • Key $key ready ($currentCount/${BrandConfig.MAX_PLAYLISTS_PER_MAC} slots)."
                )
            }

            val baseAdminUrl = if (rawAdminUrl.startsWith("http://", ignoreCase = true) ||
                rawAdminUrl.startsWith("https://", ignoreCase = true)
            ) {
                rawAdminUrl
            } else {
                "https://$rawAdminUrl"
            }

            val endpointUrl = "$baseAdminUrl/api/get_config.php".toHttpUrlOrNull()
                ?.newBuilder()
                ?.addQueryParameter("mac", mac.trim())
                ?.addQueryParameter("key", key.trim())
                ?.build()
                ?: return@withContext AdminSyncResult(
                    success = false,
                    isMockFallback = false,
                    syncedCount = _playlists.value.size,
                    message = "Invalid ADMIN_PANEL_URL: $baseAdminUrl"
                )

            runCatching {
                val request = Request.Builder()
                    .url(endpointUrl)
                    .header("Accept", "application/json")
                    .get()
                    .build()

                httpClient.newCall(request).execute().use { response ->
                    val rawBody = response.body?.string().orEmpty()
                    if (rawBody.isBlank()) {
                        error("Empty response (HTTP ${response.code})")
                    }

                    val parsed = gson.fromJson(rawBody, AdminConfigResponse::class.java)
                        ?: error("Invalid JSON response from Admin Panel")

                    // Update runtime DNS failover list whenever the panel returns active endpoints
                    val serverDns = parsed.dnsServers
                        .map { it.trim().trimEnd('/') }
                        .filter { it.isNotBlank() }
                        .distinct()
                    if (serverDns.isNotEmpty()) {
                        persistRuntimeDns(serverDns)
                        BrandConfig.updateRuntimeDnsServers(serverDns)
                    }

                    if (!response.isSuccessful && parsed.status.isBlank()) {
                        error("Admin Panel HTTP ${response.code}")
                    }

                    if (parsed.status.equals("active", ignoreCase = true)) {
                        val syncedProfiles = parsed.playlists
                            .filter { it.slotNumber in 1..BrandConfig.MAX_PLAYLISTS_PER_MAC }
                            .mapNotNull { dto ->
                                val type = if (dto.type.equals("m3u", ignoreCase = true)) {
                                    PlaylistType.M3U
                                } else {
                                    PlaylistType.XTREAM
                                }
                                val valid = when (type) {
                                    PlaylistType.XTREAM -> dto.username.isNotBlank() && dto.password.isNotBlank()
                                    PlaylistType.M3U -> dto.m3uUrl.isNotBlank()
                                }
                                if (!valid) return@mapNotNull null

                                PlaylistProfile(
                                    slotNumber = dto.slotNumber,
                                    name = dto.name.trim().ifBlank { "Playlist ${dto.slotNumber}" },
                                    type = type,
                                    dnsUrl = dto.dnsUrl.trim().trimEnd('/'),
                                    username = dto.username.trim(),
                                    password = dto.password.trim(),
                                    m3uUrl = dto.m3uUrl.trim(),
                                    updatedAt = System.currentTimeMillis()
                                )
                            }
                            .sortedBy { it.slotNumber }

                        persistPlaylists(syncedProfiles)
                        _playlists.value = syncedProfiles

                        val currentActiveSlot = _activePlaylist.value?.slotNumber
                        if (currentActiveSlot != null) {
                            _activePlaylist.value = syncedProfiles.firstOrNull { it.slotNumber == currentActiveSlot }
                        }

                        val msg = parsed.message?.takeIf { it.isNotBlank() }
                            ?: "Synced ${syncedProfiles.size} playlist(s) and ${serverDns.size} DNS server(s)."
                        AdminSyncResult(
                            success = true,
                            isMockFallback = false,
                            syncedCount = syncedProfiles.size,
                            message = msg
                        )
                    } else {
                        AdminSyncResult(
                            success = false,
                            isMockFallback = false,
                            syncedCount = 0,
                            message = parsed.message?.takeIf { it.isNotBlank() }
                                ?: "Device status: ${parsed.status.ifBlank { "inactive" }}"
                        )
                    }
                }
            }.getOrElse { error ->
                AdminSyncResult(
                    success = false,
                    isMockFallback = false,
                    syncedCount = _playlists.value.size,
                    message = "Admin sync failed: ${error.localizedMessage ?: "Network error"}"
                )
            }
        }

    private fun loadStoredPlaylists(): List<PlaylistProfile> {
        val json = prefs.getString(KEY_PLAYLISTS_JSON, null) ?: return emptyList()
        return runCatching {
            val type = object : TypeToken<List<PlaylistProfile>>() {}.type
            val parsed: List<PlaylistProfile> = gson.fromJson(json, type) ?: emptyList()
            parsed
                .filter { it.slotNumber in 1..BrandConfig.MAX_PLAYLISTS_PER_MAC }
                .sortedBy { it.slotNumber }
        }.getOrElse { emptyList() }
    }

    private fun loadActivePlaylist(list: List<PlaylistProfile>): PlaylistProfile? {
        val activeSlot = prefs.getInt(KEY_ACTIVE_SLOT, -1)
        return list.firstOrNull { it.slotNumber == activeSlot }
    }

    private fun persistPlaylists(list: List<PlaylistProfile>) {
        prefs.edit()
            .putString(KEY_PLAYLISTS_JSON, gson.toJson(list))
            .apply()
    }

    private fun loadStoredRuntimeDns(): List<String> {
        val json = prefs.getString(KEY_RUNTIME_DNS_JSON, null) ?: return emptyList()
        return runCatching {
            val type = object : TypeToken<List<String>>() {}.type
            val parsed: List<String> = gson.fromJson(json, type) ?: emptyList()
            parsed.map { it.trim().trimEnd('/') }.filter { it.isNotBlank() }.distinct()
        }.getOrElse { emptyList() }
    }

    private fun persistRuntimeDns(servers: List<String>) {
        prefs.edit()
            .putString(KEY_RUNTIME_DNS_JSON, gson.toJson(servers))
            .apply()
    }

    companion object {
        private const val PREFS_NAME = "plexo_playlists"
        private const val KEY_PLAYLISTS_JSON = "playlists_json"
        private const val KEY_ACTIVE_SLOT = "active_slot"
        private const val KEY_RUNTIME_DNS_JSON = "runtime_dns_json"
    }
}
