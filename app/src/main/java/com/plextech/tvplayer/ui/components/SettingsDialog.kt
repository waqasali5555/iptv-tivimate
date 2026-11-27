package com.plextech.tvplayer.ui.components

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.Dns
import androidx.compose.material.icons.filled.Key
import androidx.compose.material.icons.filled.Lock
import androidx.compose.material.icons.filled.LockOpen
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material.icons.filled.Router
import androidx.compose.material.icons.filled.Settings
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Dialog
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.plextech.tvplayer.config.BrandConfig
import com.plextech.tvplayer.util.DeviceIdentity

/**
 * Settings & White-Label Info Dialog accessible from the Home Navigation Rail.
 * Manages 4-digit Parental PIN, displays Device MAC/Key & Active DNS Failover Pool,
 * and allows manually syncing playlists from the external Admin Panel.
 */
@Composable
fun SettingsDialog(
    deviceIdentity: DeviceIdentity,
    activeDnsUrl: String,
    isPinEnabled: Boolean,
    isSyncingAdmin: Boolean,
    adminSyncMessage: String?,
    onSetPin: () -> Unit,
    onChangePin: () -> Unit,
    onDisablePin: () -> Unit,
    onSyncAdminPlaylists: () -> Unit,
    onDismiss: () -> Unit
) {
    Dialog(onDismissRequest = onDismiss) {
        Surface(
            color = BrandConfig.ThemeColors.Surface,
            shape = RoundedCornerShape(18.dp),
            border = BorderStroke(1.dp, BrandConfig.ThemeColors.Divider),
            modifier = Modifier
                .fillMaxWidth()
                .heightIn(max = 580.dp)
        ) {
            Column(
                modifier = Modifier
                    .verticalScroll(rememberScrollState())
                    .padding(20.dp),
                verticalArrangement = Arrangement.spacedBy(14.dp)
            ) {
                // Header
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        Icon(
                            imageVector = Icons.Default.Settings,
                            contentDescription = null,
                            tint = BrandConfig.ThemeColors.Primary,
                            modifier = Modifier.size(22.dp)
                        )
                        Text(
                            text = "${BrandConfig.APP_NAME} Settings",
                            color = BrandConfig.ThemeColors.TextPrimary,
                            fontSize = 18.sp,
                            fontWeight = FontWeight.Bold
                        )
                    }
                    SettingsActionButton(
                        label = "Close",
                        icon = Icons.Default.Close,
                        onClick = onDismiss
                    )
                }

                HorizontalDivider(color = BrandConfig.ThemeColors.Divider)

                // Parental Control Section
                SettingsSectionHeader(title = "PARENTAL CONTROL")
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .background(BrandConfig.ThemeColors.SurfaceElevated, RoundedCornerShape(12.dp))
                        .padding(14.dp),
                    verticalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        Icon(
                            imageVector = if (isPinEnabled) Icons.Default.Lock else Icons.Default.LockOpen,
                            contentDescription = null,
                            tint = if (isPinEnabled) BrandConfig.ThemeColors.Warning else BrandConfig.ThemeColors.TextSecondary,
                            modifier = Modifier.size(18.dp)
                        )
                        Text(
                            text = if (isPinEnabled) {
                                "4-Digit Parental PIN is Enabled"
                            } else {
                                "Parental Control PIN is Disabled"
                            },
                            color = BrandConfig.ThemeColors.TextPrimary,
                            fontSize = 13.sp,
                            fontWeight = FontWeight.SemiBold
                        )
                    }

                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        if (!isPinEnabled) {
                            SettingsActionButton(
                                label = "Set 4-Digit PIN",
                                icon = Icons.Default.Lock,
                                accent = BrandConfig.ThemeColors.Primary,
                                onClick = onSetPin
                            )
                        } else {
                            SettingsActionButton(
                                label = "Change PIN",
                                icon = Icons.Default.Lock,
                                accent = BrandConfig.ThemeColors.Primary,
                                onClick = onChangePin
                            )
                            SettingsActionButton(
                                label = "Disable PIN",
                                icon = Icons.Default.LockOpen,
                                accent = BrandConfig.ThemeColors.Error,
                                onClick = onDisablePin
                            )
                        }
                    }
                }

                // Device & White-Label Info Section
                SettingsSectionHeader(title = "DEVICE & WHITE-LABEL INFO")
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .background(BrandConfig.ThemeColors.SurfaceElevated, RoundedCornerShape(12.dp))
                        .padding(14.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    SettingsInfoRow(
                        icon = Icons.Default.Router,
                        label = "Device MAC Address",
                        value = deviceIdentity.macAddress,
                        monospace = true
                    )
                    SettingsInfoRow(
                        icon = Icons.Default.Key,
                        label = "Device Key",
                        value = deviceIdentity.deviceKey,
                        monospace = true
                    )
                    val effectiveDnsServers by BrandConfig.effectiveDnsServersFlow.collectAsStateWithLifecycle()
                    SettingsInfoRow(
                        icon = Icons.Default.Dns,
                        label = "Active DNS / Endpoint",
                        value = activeDnsUrl.ifBlank { "Auto Multi-DNS (${effectiveDnsServers.size} endpoints)" },
                        monospace = true
                    )

                    HorizontalDivider(color = BrandConfig.ThemeColors.Divider)

                    Text(
                        text = "Configured Failover DNS Pool (${effectiveDnsServers.size})",
                        color = BrandConfig.ThemeColors.TextSecondary,
                        fontSize = 11.sp,
                        fontWeight = FontWeight.SemiBold
                    )
                    effectiveDnsServers.forEachIndexed { idx, dns ->
                        val isActive = activeDnsUrl.isNotBlank() &&
                            dns.trimEnd('/').equals(activeDnsUrl.trimEnd('/'), ignoreCase = true)
                        Text(
                            text = "${idx + 1}. $dns" + if (isActive) "  (ACTIVE)" else "",
                            color = if (isActive) BrandConfig.ThemeColors.Success else BrandConfig.ThemeColors.TextSecondary,
                            fontSize = 11.sp,
                            fontFamily = FontFamily.Monospace,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    }

                    HorizontalDivider(color = BrandConfig.ThemeColors.Divider)

                    Text(
                        text = "Admin Panel API: " + BrandConfig.ADMIN_PANEL_URL.ifBlank { "Not configured (Local Mode)" },
                        color = BrandConfig.ThemeColors.TextSecondary,
                        fontSize = 11.sp,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )

                    SettingsActionButton(
                        label = if (isSyncingAdmin) "Syncing..." else "Sync Playlists from Admin Panel",
                        icon = Icons.Default.Refresh,
                        accent = BrandConfig.ThemeColors.Secondary,
                        enabled = !isSyncingAdmin,
                        isLoading = isSyncingAdmin,
                        onClick = onSyncAdminPlaylists,
                        modifier = Modifier.fillMaxWidth()
                    )

                    if (!adminSyncMessage.isNullOrBlank()) {
                        Text(
                            text = adminSyncMessage,
                            color = BrandConfig.ThemeColors.Secondary,
                            fontSize = 12.sp
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun SettingsSectionHeader(title: String) {
    Text(
        text = title,
        color = BrandConfig.ThemeColors.Secondary,
        fontSize = 11.sp,
        fontWeight = FontWeight.Bold,
        letterSpacing = 0.8.sp
    )
}

@Composable
private fun SettingsInfoRow(
    icon: ImageVector,
    label: String,
    value: String,
    monospace: Boolean = false
) {
    Row(
        modifier = Modifier.fillMaxWidth(),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(10.dp)
    ) {
        Icon(
            imageVector = icon,
            contentDescription = null,
            tint = BrandConfig.ThemeColors.Primary,
            modifier = Modifier.size(16.dp)
        )
        Column(modifier = Modifier.weight(1f)) {
            Text(
                text = label,
                color = BrandConfig.ThemeColors.TextSecondary,
                fontSize = 11.sp
            )
            Text(
                text = value,
                color = BrandConfig.ThemeColors.TextPrimary,
                fontSize = 13.sp,
                fontWeight = FontWeight.SemiBold,
                fontFamily = if (monospace) FontFamily.Monospace else FontFamily.Default,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
        }
    }
}

@Composable
private fun SettingsActionButton(
    label: String,
    icon: ImageVector,
    accent: Color = BrandConfig.ThemeColors.TextPrimary,
    enabled: Boolean = true,
    isLoading: Boolean = false,
    onClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    var focused by remember { mutableStateOf(false) }
    Surface(
        onClick = onClick,
        enabled = enabled,
        color = if (focused) BrandConfig.ThemeColors.FocusSurface else accent.copy(alpha = 0.16f),
        shape = RoundedCornerShape(8.dp),
        border = BorderStroke(
            width = if (focused) 2.dp else 1.dp,
            color = if (focused) BrandConfig.ThemeColors.FocusBorder else accent.copy(alpha = 0.55f)
        ),
        modifier = modifier.onFocusChanged { focused = it.isFocused }
    ) {
        Row(
            modifier = Modifier.padding(horizontal = 12.dp, vertical = 9.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.Center
        ) {
            if (isLoading) {
                CircularProgressIndicator(
                    color = accent,
                    strokeWidth = 2.dp,
                    modifier = Modifier.size(15.dp)
                )
            } else {
                Icon(
                    imageVector = icon,
                    contentDescription = label,
                    tint = accent,
                    modifier = Modifier.size(16.dp)
                )
            }
            Spacer(modifier = Modifier.width(6.dp))
            Text(
                text = label,
                color = BrandConfig.ThemeColors.TextPrimary,
                fontSize = 12.sp,
                fontWeight = FontWeight.SemiBold
            )
        }
    }
}
