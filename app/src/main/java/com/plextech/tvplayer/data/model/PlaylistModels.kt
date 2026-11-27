package com.plextech.tvplayer.data.model

import com.google.gson.annotations.SerializedName
import com.plextech.tvplayer.config.BrandConfig

enum class PlaylistType {
    XTREAM,
    M3U
}

/**
 * Represents one of the up to [BrandConfig.MAX_PLAYLISTS_PER_MAC] playlist profiles
 * associated with this device's virtual MAC address.
 */
data class PlaylistProfile(
    val slotNumber: Int,
    val name: String,
    val type: PlaylistType,
    val dnsUrl: String = "",
    val username: String = "",
    val password: String = "",
    val m3uUrl: String = "",
    val resolvedDnsUrl: String = "",
    val updatedAt: Long = System.currentTimeMillis()
) {
    init {
        require(slotNumber in 1..BrandConfig.MAX_PLAYLISTS_PER_MAC) {
            "slotNumber must be between 1 and ${BrandConfig.MAX_PLAYLISTS_PER_MAC}"
        }
    }

    fun effectiveDnsLabel(): String = when (type) {
        PlaylistType.XTREAM -> when {
            dnsUrl.isNotBlank() -> dnsUrl
            resolvedDnsUrl.isNotBlank() -> "$resolvedDnsUrl (Auto)"
            else -> "Auto Multi-DNS (${BrandConfig.getEffectiveDnsServers().size} servers)"
        }
        PlaylistType.M3U -> m3uUrl
    }
}

// -----------------------------------------------------------------------------
// Xtream Codes API (`player_api.php`) Response Models
// -----------------------------------------------------------------------------

data class XtreamAuthResponse(
    @SerializedName("user_info")
    val userInfo: XtreamUserInfo? = null,
    @SerializedName("server_info")
    val serverInfo: XtreamServerInfo? = null
)

data class XtreamUserInfo(
    @SerializedName("username")
    val username: String? = null,
    @SerializedName("password")
    val password: String? = null,
    @SerializedName("message")
    val message: String? = null,
    @SerializedName("auth")
    val auth: Int = 0,
    @SerializedName("status")
    val status: String? = null,
    @SerializedName("exp_date")
    val expDate: String? = null,
    @SerializedName("is_trial")
    val isTrial: String? = null,
    @SerializedName("active_cons")
    val activeCons: String? = null,
    @SerializedName("created_at")
    val createdAt: String? = null,
    @SerializedName("max_connections")
    val maxConnections: String? = null,
    @SerializedName("allowed_output_formats")
    val allowedOutputFormats: List<String>? = null
)

data class XtreamServerInfo(
    @SerializedName("url")
    val url: String? = null,
    @SerializedName("port")
    val port: String? = null,
    @SerializedName("https_port")
    val httpsPort: String? = null,
    @SerializedName("server_protocol")
    val serverProtocol: String? = null,
    @SerializedName("rtmp_port")
    val rtmpPort: String? = null,
    @SerializedName("timezone")
    val timezone: String? = null,
    @SerializedName("timestamp_now")
    val timestampNow: Long? = null,
    @SerializedName("time_now")
    val timeNow: String? = null
)

// -----------------------------------------------------------------------------
// Failover & Admin Panel Sync Status Models
// -----------------------------------------------------------------------------

data class DnsAttemptLog(
    val dnsUrl: String,
    val success: Boolean,
    val detail: String
)

sealed interface XtreamLoginResult {
    data class Success(
        val workingDnsUrl: String,
        val authResponse: XtreamAuthResponse,
        val attempts: List<DnsAttemptLog>
    ) : XtreamLoginResult

    data class Failure(
        val message: String,
        val attempts: List<DnsAttemptLog>
    ) : XtreamLoginResult
}

sealed interface DnsSessionStatus {
    data object Idle : DnsSessionStatus
    data class Probing(val currentDns: String, val index: Int, val total: Int) : DnsSessionStatus
    data class Connected(val activeDns: String, val isCustomOverride: Boolean) : DnsSessionStatus
    data class Failed(val reason: String) : DnsSessionStatus
}

data class AdminSyncResult(
    val success: Boolean,
    val isMockFallback: Boolean,
    val syncedCount: Int,
    val message: String
)

// -----------------------------------------------------------------------------
// External PHP/MySQL Admin Panel (`api/get_config.php`) DTOs
// -----------------------------------------------------------------------------

data class AdminConfigResponse(
    @SerializedName("success")
    val success: Boolean = false,
    @SerializedName("status")
    val status: String = "",
    @SerializedName("registered")
    val registered: Boolean = false,
    @SerializedName("mac_address")
    val macAddress: String = "",
    @SerializedName("device_key")
    val deviceKey: String = "",
    @SerializedName("expiry_date")
    val expiryDate: String? = null,
    @SerializedName("customer_note")
    val customerNote: String? = null,
    @SerializedName("dns_servers")
    val dnsServers: List<String> = emptyList(),
    @SerializedName("playlists")
    val playlists: List<AdminPlaylistDto> = emptyList(),
    @SerializedName("message")
    val message: String? = null
)

data class AdminPlaylistDto(
    @SerializedName("slot_number")
    val slotNumber: Int = 0,
    @SerializedName("name")
    val name: String = "",
    @SerializedName("type")
    val type: String = "xtream",
    @SerializedName("dns_url")
    val dnsUrl: String = "",
    @SerializedName("username")
    val username: String = "",
    @SerializedName("password")
    val password: String = "",
    @SerializedName("m3u_url")
    val m3uUrl: String = ""
)
