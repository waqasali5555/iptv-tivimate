package com.plextech.tvplayer.config

import androidx.compose.ui.graphics.Color
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow

/**
 * Single-file White-Label Configuration for PlexTech TV Player.
 *
 * Rebrand the entire application from this file (alongside `applicationId` in `app/build.gradle.kts`
 * and `app_name` in `res/values/strings.xml` when generating new white-label builds).
 */
object BrandConfig {

    // -------------------------------------------------------------------------
    // 1. App Identity
    // -------------------------------------------------------------------------
    const val APP_NAME: String = "Plexo"
    const val PACKAGE_NAME: String = "com.plextech.tvplayer"
    const val APP_TAGLINE: String = "Live TV • EPG • VOD"

    // -------------------------------------------------------------------------
    // 2. Multi-DNS Failover & ISP Block Bypass (Minimum 4 Endpoints)
    // -------------------------------------------------------------------------
    val DNS_SERVERS: List<String> = listOf(
        "https://dns1.plextech-iptv.example.com",
        "https://dns2.plextech-iptv.example.com",
        "https://dns3.plextech-iptv.example.com",
        "https://dns4.plextech-iptv.example.com"
    )

    // -------------------------------------------------------------------------
    // 3. Device MAC Licensing & Playlist Limits
    // -------------------------------------------------------------------------
    const val MAX_PLAYLISTS_PER_MAC: Int = 3
    const val MAC_PREFIX: String = "00:1A:79"

    // -------------------------------------------------------------------------
    // 4. External PHP/MySQL Admin Panel API (Populated in Admin Integration)
    // -------------------------------------------------------------------------
    const val ADMIN_PANEL_URL: String = "https://panel.plextech.online"

    // Runtime DNS failover pool (populated from Admin Panel sync when configured;
    // falls back to static DNS_SERVERS above).
    private val _effectiveDnsServers = MutableStateFlow(DNS_SERVERS)
    val effectiveDnsServersFlow: StateFlow<List<String>> = _effectiveDnsServers.asStateFlow()

    fun getEffectiveDnsServers(): List<String> = _effectiveDnsServers.value

    fun updateRuntimeDnsServers(servers: List<String>) {
        val normalized = servers
            .map { it.trim().trimEnd('/') }
            .filter { it.isNotBlank() }
            .distinct()
        _effectiveDnsServers.value = normalized.ifEmpty { DNS_SERVERS }
    }

    // -------------------------------------------------------------------------
    // 5. White-Label TiviMate-Inspired Dark Theme Colors
    // -------------------------------------------------------------------------
    object ThemeColors {
        val Background = Color(0xFF0B0E14)
        val Surface = Color(0xFF121722)
        val SurfaceElevated = Color(0xFF1A2232)
        val NavRailBackground = Color(0xFF0E131D)

        val Primary = Color(0xFF2D8CFF)
        val Secondary = Color(0xFF00C2A8)
        val Accent = Color(0xFF56A3FF)
        val FocusBorder = Color(0xFF4DA3FF)
        val FocusSurface = Color(0xFF21314D)

        val TextPrimary = Color(0xFFF3F6FC)
        val TextSecondary = Color(0xFF9AA7BD)
        val Divider = Color(0xFF232D3F)

        val LiveBadge = Color(0xFFE53935)
        val Success = Color(0xFF2ECC71)
        val Warning = Color(0xFFF39C12)
        val Error = Color(0xFFEF5350)
    }
}
