package com.plextech.tvplayer.ui.screens

import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.Dns
import androidx.compose.material.icons.filled.Edit
import androidx.compose.material.icons.filled.ErrorOutline
import androidx.compose.material.icons.filled.Key
import androidx.compose.material.icons.filled.Link
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material.icons.filled.Router
import androidx.compose.material.icons.filled.Tv
import androidx.compose.material.icons.filled.Visibility
import androidx.compose.material.icons.filled.VisibilityOff
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.text.input.VisualTransformation
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.plextech.tvplayer.R
import com.plextech.tvplayer.config.BrandConfig
import com.plextech.tvplayer.data.model.DnsSessionStatus
import com.plextech.tvplayer.data.model.PlaylistProfile
import com.plextech.tvplayer.data.model.PlaylistType
import com.plextech.tvplayer.ui.viewmodel.LoginUiState
import com.plextech.tvplayer.ui.viewmodel.LoginViewModel

@Composable
fun LoginScreen(
    viewModel: LoginViewModel,
    onLoginSuccess: (PlaylistProfile, String) -> Unit
) {
    val uiState by viewModel.uiState.collectAsStateWithLifecycle()
    val playlists by viewModel.playlists.collectAsStateWithLifecycle()
    val dnsStatus by viewModel.dnsSessionStatus.collectAsStateWithLifecycle()

    BoxWithConstraints(
        modifier = Modifier
            .fillMaxSize()
            .background(BrandConfig.ThemeColors.Background)
    ) {
        val isWideScreen = maxWidth >= 720.dp

        if (isWideScreen) {
            Row(
                modifier = Modifier
                    .fillMaxSize()
                    .padding(24.dp),
                horizontalArrangement = Arrangement.spacedBy(24.dp)
            ) {
                LeftBrandAndDevicePanel(
                    uiState = uiState,
                    dnsStatus = dnsStatus,
                    onSyncClick = viewModel::syncFromAdminPanel,
                    modifier = Modifier
                        .weight(0.38f)
                        .fillMaxHeight()
                        .verticalScroll(rememberScrollState())
                )

                RightPlaylistsAndLoginPanel(
                    uiState = uiState,
                    playlists = playlists,
                    onSelectSlot = viewModel::selectSlot,
                    onConnectSaved = { profile ->
                        viewModel.connectSavedPlaylist(profile, onLoginSuccess)
                    },
                    onEditSaved = viewModel::loadProfileIntoForm,
                    onDeleteSaved = { profile -> viewModel.deleteSlot(profile.slotNumber) },
                    onTypeChange = viewModel::setPlaylistType,
                    onNameChange = viewModel::updatePlaylistName,
                    onUsernameChange = viewModel::updateUsername,
                    onPasswordChange = viewModel::updatePassword,
                    onCustomDnsChange = viewModel::updateCustomDnsUrl,
                    onM3uUrlChange = viewModel::updateM3uUrl,
                    onSubmitForm = { viewModel.submitFormAndConnect(onLoginSuccess) },
                    modifier = Modifier
                        .weight(0.62f)
                        .fillMaxHeight()
                        .verticalScroll(rememberScrollState())
                )
            }
        } else {
            Column(
                modifier = Modifier
                    .fillMaxSize()
                    .verticalScroll(rememberScrollState())
                    .padding(16.dp),
                verticalArrangement = Arrangement.spacedBy(16.dp)
            ) {
                LeftBrandAndDevicePanel(
                    uiState = uiState,
                    dnsStatus = dnsStatus,
                    onSyncClick = viewModel::syncFromAdminPanel,
                    modifier = Modifier.fillMaxWidth()
                )

                RightPlaylistsAndLoginPanel(
                    uiState = uiState,
                    playlists = playlists,
                    onSelectSlot = viewModel::selectSlot,
                    onConnectSaved = { profile ->
                        viewModel.connectSavedPlaylist(profile, onLoginSuccess)
                    },
                    onEditSaved = viewModel::loadProfileIntoForm,
                    onDeleteSaved = { profile -> viewModel.deleteSlot(profile.slotNumber) },
                    onTypeChange = viewModel::setPlaylistType,
                    onNameChange = viewModel::updatePlaylistName,
                    onUsernameChange = viewModel::updateUsername,
                    onPasswordChange = viewModel::updatePassword,
                    onCustomDnsChange = viewModel::updateCustomDnsUrl,
                    onM3uUrlChange = viewModel::updateM3uUrl,
                    onSubmitForm = { viewModel.submitFormAndConnect(onLoginSuccess) },
                    modifier = Modifier.fillMaxWidth()
                )
            }
        }
    }
}

@Composable
private fun LeftBrandAndDevicePanel(
    uiState: LoginUiState,
    dnsStatus: DnsSessionStatus,
    onSyncClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    Column(
        modifier = modifier,
        verticalArrangement = Arrangement.spacedBy(16.dp)
    ) {
        // Brand Header
        Surface(
            color = BrandConfig.ThemeColors.Surface,
            shape = RoundedCornerShape(16.dp),
            border = BorderStroke(1.dp, BrandConfig.ThemeColors.Divider),
            modifier = Modifier.fillMaxWidth()
        ) {
            Row(
                modifier = Modifier.padding(18.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(14.dp)
            ) {
                Image(
                    painter = painterResource(id = R.drawable.ic_app_logo),
                    contentDescription = "${BrandConfig.APP_NAME} Logo",
                    modifier = Modifier
                        .size(56.dp)
                        .clip(RoundedCornerShape(12.dp))
                )
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = BrandConfig.APP_NAME,
                        color = BrandConfig.ThemeColors.TextPrimary,
                        fontSize = 24.sp,
                        fontWeight = FontWeight.Bold
                    )
                    Text(
                        text = BrandConfig.APP_TAGLINE,
                        color = BrandConfig.ThemeColors.Primary,
                        fontSize = 13.sp,
                        fontWeight = FontWeight.Medium
                    )
                }
            }
        }

        // Device MAC Address & Device Key Card
        Surface(
            color = BrandConfig.ThemeColors.Surface,
            shape = RoundedCornerShape(16.dp),
            border = BorderStroke(1.dp, BrandConfig.ThemeColors.Divider),
            modifier = Modifier.fillMaxWidth()
        ) {
            Column(
                modifier = Modifier.padding(18.dp),
                verticalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    Icon(
                        imageVector = Icons.Default.Tv,
                        contentDescription = null,
                        tint = BrandConfig.ThemeColors.Secondary,
                        modifier = Modifier.size(18.dp)
                    )
                    Text(
                        text = "DEVICE ACTIVATION",
                        color = BrandConfig.ThemeColors.Secondary,
                        fontSize = 12.sp,
                        fontWeight = FontWeight.Bold,
                        letterSpacing = 1.sp
                    )
                }

                IdentityBadgeRow(
                    icon = Icons.Default.Router,
                    label = "Device MAC Address",
                    value = uiState.deviceIdentity.macAddress
                )

                IdentityBadgeRow(
                    icon = Icons.Default.Key,
                    label = "Device Key",
                    value = uiState.deviceIdentity.deviceKey
                )

                Text(
                    text = uiState.deviceIdentity.deviceLabel,
                    color = BrandConfig.ThemeColors.TextSecondary,
                    fontSize = 12.sp
                )

                HorizontalDivider(color = BrandConfig.ThemeColors.Divider)

                FocusableActionButton(
                    text = if (uiState.isSyncingAdmin) "Syncing..." else "Refresh / Sync Playlists",
                    icon = Icons.Default.Refresh,
                    enabled = !uiState.isSyncingAdmin,
                    isPrimary = false,
                    onClick = onSyncClick,
                    modifier = Modifier.fillMaxWidth()
                )
            }
        }

        // Active Multi-DNS Failover Status Card
        DnsStatusCard(dnsStatus = dnsStatus)
    }
}

@Composable
private fun IdentityBadgeRow(
    icon: ImageVector,
    label: String,
    value: String
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .background(BrandConfig.ThemeColors.SurfaceElevated, RoundedCornerShape(10.dp))
            .padding(horizontal = 12.dp, vertical = 10.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(10.dp)
    ) {
        Icon(
            imageVector = icon,
            contentDescription = null,
            tint = BrandConfig.ThemeColors.Primary,
            modifier = Modifier.size(18.dp)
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
                fontSize = 17.sp,
                fontWeight = FontWeight.Bold,
                fontFamily = FontFamily.Monospace
            )
        }
    }
}

@Composable
private fun DnsStatusCard(dnsStatus: DnsSessionStatus) {
    val effectiveDnsServers by BrandConfig.effectiveDnsServersFlow.collectAsStateWithLifecycle()
    val (dotColor, title, subtitle) = when (dnsStatus) {
        DnsSessionStatus.Idle -> Triple(
            BrandConfig.ThemeColors.Secondary,
            "Multi-DNS Failover Ready",
            "${effectiveDnsServers.size} DNS endpoints armed for automatic bypass"
        )
        is DnsSessionStatus.Probing -> Triple(
            BrandConfig.ThemeColors.Warning,
            "Probing DNS (${dnsStatus.index}/${dnsStatus.total})",
            dnsStatus.currentDns
        )
        is DnsSessionStatus.Connected -> Triple(
            BrandConfig.ThemeColors.Success,
            if (dnsStatus.isCustomOverride) "Connected (Custom Endpoint)" else "Connected (Auto Multi-DNS)",
            dnsStatus.activeDns
        )
        is DnsSessionStatus.Failed -> Triple(
            BrandConfig.ThemeColors.Error,
            "Connection Failed",
            dnsStatus.reason
        )
    }

    Surface(
        color = BrandConfig.ThemeColors.Surface,
        shape = RoundedCornerShape(16.dp),
        border = BorderStroke(1.dp, BrandConfig.ThemeColors.Divider),
        modifier = Modifier.fillMaxWidth()
    ) {
        Row(
            modifier = Modifier.padding(16.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            Box(
                modifier = Modifier
                    .size(10.dp)
                    .background(dotColor, CircleShape)
            )
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = title,
                    color = BrandConfig.ThemeColors.TextPrimary,
                    fontSize = 13.sp,
                    fontWeight = FontWeight.SemiBold
                )
                Text(
                    text = subtitle,
                    color = BrandConfig.ThemeColors.TextSecondary,
                    fontSize = 12.sp,
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis
                )
            }
            Icon(
                imageVector = Icons.Default.Dns,
                contentDescription = null,
                tint = dotColor,
                modifier = Modifier.size(18.dp)
            )
        }
    }
}

@Composable
private fun RightPlaylistsAndLoginPanel(
    uiState: LoginUiState,
    playlists: List<PlaylistProfile>,
    onSelectSlot: (Int) -> Unit,
    onConnectSaved: (PlaylistProfile) -> Unit,
    onEditSaved: (PlaylistProfile) -> Unit,
    onDeleteSaved: (PlaylistProfile) -> Unit,
    onTypeChange: (PlaylistType) -> Unit,
    onNameChange: (String) -> Unit,
    onUsernameChange: (String) -> Unit,
    onPasswordChange: (String) -> Unit,
    onCustomDnsChange: (String) -> Unit,
    onM3uUrlChange: (String) -> Unit,
    onSubmitForm: () -> Unit,
    modifier: Modifier = Modifier
) {
    Column(
        modifier = modifier,
        verticalArrangement = Arrangement.spacedBy(16.dp)
    ) {
        // 3 Playlist Slots Section
        Surface(
            color = BrandConfig.ThemeColors.Surface,
            shape = RoundedCornerShape(16.dp),
            border = BorderStroke(1.dp, BrandConfig.ThemeColors.Divider),
            modifier = Modifier.fillMaxWidth()
        ) {
            Column(
                modifier = Modifier.padding(18.dp),
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(
                        text = "PLAYLIST SLOTS (${playlists.size}/${BrandConfig.MAX_PLAYLISTS_PER_MAC})",
                        color = BrandConfig.ThemeColors.TextPrimary,
                        fontSize = 13.sp,
                        fontWeight = FontWeight.Bold,
                        letterSpacing = 0.8.sp
                    )
                    Text(
                        text = "Up to ${BrandConfig.MAX_PLAYLISTS_PER_MAC} playlists per MAC",
                        color = BrandConfig.ThemeColors.TextSecondary,
                        fontSize = 12.sp
                    )
                }

                for (slot in 1..BrandConfig.MAX_PLAYLISTS_PER_MAC) {
                    val assigned = playlists.firstOrNull { it.slotNumber == slot }
                    PlaylistSlotRow(
                        slotNumber = slot,
                        profile = assigned,
                        isSelected = uiState.selectedSlot == slot,
                        isBusy = uiState.isSubmitting,
                        onSelectEmpty = { onSelectSlot(slot) },
                        onConnect = { assigned?.let(onConnectSaved) },
                        onEdit = { assigned?.let(onEditSaved) },
                        onDelete = { assigned?.let(onDeleteSaved) }
                    )
                }
            }
        }

        // Add / Login Playlist Form
        Surface(
            color = BrandConfig.ThemeColors.Surface,
            shape = RoundedCornerShape(16.dp),
            border = BorderStroke(1.dp, BrandConfig.ThemeColors.Divider),
            modifier = Modifier.fillMaxWidth()
        ) {
            Column(
                modifier = Modifier.padding(18.dp),
                verticalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(
                        text = "ADD / LOGIN PLAYLIST • SLOT ${uiState.selectedSlot}",
                        color = BrandConfig.ThemeColors.TextPrimary,
                        fontSize = 13.sp,
                        fontWeight = FontWeight.Bold,
                        letterSpacing = 0.8.sp
                    )
                }

                // Mode Switcher: Xtream Codes vs M3U URL
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    FocusableModeChip(
                        label = "Xtream Codes API",
                        icon = Icons.Default.Dns,
                        selected = uiState.playlistType == PlaylistType.XTREAM,
                        onClick = { onTypeChange(PlaylistType.XTREAM) },
                        modifier = Modifier.weight(1f)
                    )
                    FocusableModeChip(
                        label = "M3U / M3U8 URL",
                        icon = Icons.Default.Link,
                        selected = uiState.playlistType == PlaylistType.M3U,
                        onClick = { onTypeChange(PlaylistType.M3U) },
                        modifier = Modifier.weight(1f)
                    )
                }

                // Slot Picker Chips
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    for (slot in 1..BrandConfig.MAX_PLAYLISTS_PER_MAC) {
                        FocusableSlotChip(
                            label = "Slot $slot",
                            selected = uiState.selectedSlot == slot,
                            onClick = { onSelectSlot(slot) },
                            modifier = Modifier.weight(1f)
                        )
                    }
                }

                TiviTextField(
                    value = uiState.playlistName,
                    onValueChange = onNameChange,
                    label = "Playlist Name",
                    placeholder = "e.g. Living Room TV"
                )

                if (uiState.playlistType == PlaylistType.XTREAM) {
                    TiviTextField(
                        value = uiState.username,
                        onValueChange = onUsernameChange,
                        label = "Username",
                        placeholder = "Xtream username"
                    )

                    TiviPasswordField(
                        value = uiState.password,
                        onValueChange = onPasswordChange,
                        label = "Password",
                        placeholder = "Xtream password"
                    )

                    val effectiveDnsServers by BrandConfig.effectiveDnsServersFlow.collectAsStateWithLifecycle()
                    TiviTextField(
                        value = uiState.customDnsUrl,
                        onValueChange = onCustomDnsChange,
                        label = "Custom DNS Override (Optional)",
                        placeholder = "Auto Multi-DNS (${effectiveDnsServers.size} servers)"
                    )
                } else {
                    TiviTextField(
                        value = uiState.m3uUrl,
                        onValueChange = onM3uUrlChange,
                        label = "M3U / M3U8 Playlist URL",
                        placeholder = "http://server:port/get.php?username=...&type=m3u_plus"
                    )
                }

                if (!uiState.statusMessage.isNullOrBlank()) {
                    StatusFeedbackBanner(
                        message = uiState.statusMessage,
                        isError = uiState.isErrorStatus
                    )
                }

                if (uiState.dnsAttempts.isNotEmpty()) {
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .background(BrandConfig.ThemeColors.Background, RoundedCornerShape(10.dp))
                            .padding(10.dp),
                        verticalArrangement = Arrangement.spacedBy(4.dp)
                    ) {
                        Text(
                            text = "DNS Failover Trace:",
                            color = BrandConfig.ThemeColors.TextSecondary,
                            fontSize = 11.sp,
                            fontWeight = FontWeight.SemiBold
                        )
                        uiState.dnsAttempts.forEachIndexed { idx, log ->
                            val marker = if (log.success) "OK" else "FAIL"
                            val color = if (log.success) BrandConfig.ThemeColors.Success else BrandConfig.ThemeColors.Error
                            Text(
                                text = "${idx + 1}. [$marker] ${log.dnsUrl} — ${log.detail}",
                                color = color,
                                fontSize = 11.sp,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                        }
                    }
                }

                FocusableActionButton(
                    text = if (uiState.isSubmitting) "Connecting..." else "Connect & Save to Slot ${uiState.selectedSlot}",
                    icon = Icons.Default.PlayArrow,
                    enabled = !uiState.isSubmitting,
                    isPrimary = true,
                    onClick = onSubmitForm,
                    modifier = Modifier.fillMaxWidth()
                )
            }
        }
    }
}

@Composable
private fun PlaylistSlotRow(
    slotNumber: Int,
    profile: PlaylistProfile?,
    isSelected: Boolean,
    isBusy: Boolean,
    onSelectEmpty: () -> Unit,
    onConnect: () -> Unit,
    onEdit: () -> Unit,
    onDelete: () -> Unit
) {
    var rowFocused by remember { mutableStateOf(false) }
    val scale by animateFloatAsState(if (rowFocused) 1.01f else 1.0f, label = "slotScale")

    val borderColor = when {
        rowFocused -> BrandConfig.ThemeColors.FocusBorder
        isSelected -> BrandConfig.ThemeColors.Primary
        else -> BrandConfig.ThemeColors.Divider
    }
    val containerColor = when {
        rowFocused -> BrandConfig.ThemeColors.FocusSurface
        isSelected -> BrandConfig.ThemeColors.SurfaceElevated
        else -> BrandConfig.ThemeColors.Background
    }

    if (profile == null) {
        Surface(
            onClick = onSelectEmpty,
            color = containerColor,
            shape = RoundedCornerShape(12.dp),
            border = BorderStroke(if (rowFocused || isSelected) 2.dp else 1.dp, borderColor),
            modifier = Modifier
                .fillMaxWidth()
                .graphicsLayer {
                    scaleX = scale
                    scaleY = scale
                }
                .onFocusChanged { rowFocused = it.isFocused }
        ) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 14.dp, vertical = 12.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Text(
                    text = "Slot $slotNumber • Empty (Select to add playlist)",
                    color = BrandConfig.ThemeColors.TextSecondary,
                    fontSize = 13.sp
                )
                Text(
                    text = "+ Add",
                    color = BrandConfig.ThemeColors.Primary,
                    fontSize = 12.sp,
                    fontWeight = FontWeight.Bold
                )
            }
        }
    } else {
        Surface(
            color = containerColor,
            shape = RoundedCornerShape(12.dp),
            border = BorderStroke(if (isSelected) 1.5.dp else 1.dp, borderColor),
            modifier = Modifier.fillMaxWidth()
        ) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 12.dp, vertical = 10.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                Column(modifier = Modifier.weight(1f)) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        Text(
                            text = "#$slotNumber ${profile.name}",
                            color = BrandConfig.ThemeColors.TextPrimary,
                            fontSize = 14.sp,
                            fontWeight = FontWeight.SemiBold,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                        Text(
                            text = profile.type.name,
                            color = BrandConfig.ThemeColors.Secondary,
                            fontSize = 10.sp,
                            fontWeight = FontWeight.Bold,
                            modifier = Modifier
                                .background(
                                    BrandConfig.ThemeColors.Secondary.copy(alpha = 0.15f),
                                    RoundedCornerShape(4.dp)
                                )
                                .padding(horizontal = 6.dp, vertical = 2.dp)
                        )
                    }
                    Text(
                        text = profile.effectiveDnsLabel(),
                        color = BrandConfig.ThemeColors.TextSecondary,
                        fontSize = 11.sp,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }

                FocusableSmallButton(
                    label = "Connect",
                    icon = Icons.Default.PlayArrow,
                    tint = BrandConfig.ThemeColors.Primary,
                    enabled = !isBusy,
                    onClick = onConnect
                )
                FocusableSmallIconButton(
                    icon = Icons.Default.Edit,
                    contentDescription = "Edit Slot $slotNumber",
                    tint = BrandConfig.ThemeColors.TextPrimary,
                    enabled = !isBusy,
                    onClick = onEdit
                )
                FocusableSmallIconButton(
                    icon = Icons.Default.Delete,
                    contentDescription = "Delete Slot $slotNumber",
                    tint = BrandConfig.ThemeColors.Error,
                    enabled = !isBusy,
                    onClick = onDelete
                )
            }
        }
    }
}

@Composable
private fun FocusableModeChip(
    label: String,
    icon: ImageVector,
    selected: Boolean,
    onClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    var focused by remember { mutableStateOf(false) }
    val scale by animateFloatAsState(if (focused) 1.02f else 1.0f, label = "modeScale")
    val borderColor = when {
        focused -> BrandConfig.ThemeColors.FocusBorder
        selected -> BrandConfig.ThemeColors.Primary
        else -> BrandConfig.ThemeColors.Divider
    }
    val bgColor = when {
        focused -> BrandConfig.ThemeColors.FocusSurface
        selected -> BrandConfig.ThemeColors.Primary.copy(alpha = 0.2f)
        else -> BrandConfig.ThemeColors.SurfaceElevated
    }

    Surface(
        onClick = onClick,
        color = bgColor,
        shape = RoundedCornerShape(10.dp),
        border = BorderStroke(if (focused || selected) 2.dp else 1.dp, borderColor),
        modifier = modifier
            .graphicsLayer {
                scaleX = scale
                scaleY = scale
            }
            .onFocusChanged { focused = it.isFocused }
    ) {
        Row(
            modifier = Modifier.padding(horizontal = 12.dp, vertical = 10.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.Center
        ) {
            Icon(
                imageVector = icon,
                contentDescription = null,
                tint = if (selected) BrandConfig.ThemeColors.Primary else BrandConfig.ThemeColors.TextSecondary,
                modifier = Modifier.size(16.dp)
            )
            Spacer(modifier = Modifier.width(6.dp))
            Text(
                text = label,
                color = BrandConfig.ThemeColors.TextPrimary,
                fontSize = 12.sp,
                fontWeight = if (selected) FontWeight.Bold else FontWeight.Medium,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
        }
    }
}

@Composable
private fun FocusableSlotChip(
    label: String,
    selected: Boolean,
    onClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    var focused by remember { mutableStateOf(false) }
    val borderColor = when {
        focused -> BrandConfig.ThemeColors.FocusBorder
        selected -> BrandConfig.ThemeColors.Secondary
        else -> BrandConfig.ThemeColors.Divider
    }
    Surface(
        onClick = onClick,
        color = if (selected) BrandConfig.ThemeColors.Secondary.copy(alpha = 0.18f) else BrandConfig.ThemeColors.Background,
        shape = RoundedCornerShape(8.dp),
        border = BorderStroke(if (focused || selected) 1.5.dp else 1.dp, borderColor),
        modifier = modifier.onFocusChanged { focused = it.isFocused }
    ) {
        Box(
            modifier = Modifier.padding(vertical = 8.dp),
            contentAlignment = Alignment.Center
        ) {
            Text(
                text = label,
                color = if (selected) BrandConfig.ThemeColors.Secondary else BrandConfig.ThemeColors.TextSecondary,
                fontSize = 12.sp,
                fontWeight = FontWeight.SemiBold
            )
        }
    }
}

@Composable
private fun FocusableActionButton(
    text: String,
    icon: ImageVector,
    enabled: Boolean,
    isPrimary: Boolean,
    onClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    var focused by remember { mutableStateOf(false) }
    val scale by animateFloatAsState(if (focused) 1.02f else 1.0f, label = "btnScale")

    if (isPrimary) {
        Button(
            onClick = onClick,
            enabled = enabled,
            shape = RoundedCornerShape(10.dp),
            colors = ButtonDefaults.buttonColors(
                containerColor = BrandConfig.ThemeColors.Primary,
                contentColor = BrandConfig.ThemeColors.TextPrimary
            ),
            contentPadding = PaddingValues(horizontal = 16.dp, vertical = 12.dp),
            modifier = modifier
                .graphicsLayer {
                    scaleX = scale
                    scaleY = scale
                }
                .then(
                    if (focused) {
                        Modifier.border(2.dp, BrandConfig.ThemeColors.TextPrimary, RoundedCornerShape(10.dp))
                    } else {
                        Modifier
                    }
                )
                .onFocusChanged { focused = it.isFocused }
        ) {
            if (!enabled) {
                CircularProgressIndicator(
                    color = BrandConfig.ThemeColors.TextPrimary,
                    strokeWidth = 2.dp,
                    modifier = Modifier.size(18.dp)
                )
            } else {
                Icon(imageVector = icon, contentDescription = null, modifier = Modifier.size(18.dp))
            }
            Spacer(modifier = Modifier.width(8.dp))
            Text(text = text, fontSize = 14.sp, fontWeight = FontWeight.Bold)
        }
    } else {
        OutlinedButton(
            onClick = onClick,
            enabled = enabled,
            shape = RoundedCornerShape(10.dp),
            border = BorderStroke(
                width = if (focused) 2.dp else 1.dp,
                color = if (focused) BrandConfig.ThemeColors.FocusBorder else BrandConfig.ThemeColors.Divider
            ),
            colors = ButtonDefaults.outlinedButtonColors(
                containerColor = if (focused) BrandConfig.ThemeColors.FocusSurface else BrandConfig.ThemeColors.SurfaceElevated,
                contentColor = BrandConfig.ThemeColors.TextPrimary
            ),
            contentPadding = PaddingValues(horizontal = 14.dp, vertical = 10.dp),
            modifier = modifier
                .graphicsLayer {
                    scaleX = scale
                    scaleY = scale
                }
                .onFocusChanged { focused = it.isFocused }
        ) {
            Icon(imageVector = icon, contentDescription = null, modifier = Modifier.size(16.dp))
            Spacer(modifier = Modifier.width(8.dp))
            Text(text = text, fontSize = 13.sp, fontWeight = FontWeight.SemiBold)
        }
    }
}

@Composable
private fun FocusableSmallButton(
    label: String,
    icon: ImageVector,
    tint: Color,
    enabled: Boolean,
    onClick: () -> Unit
) {
    var focused by remember { mutableStateOf(false) }
    val scale by animateFloatAsState(if (focused) 1.04f else 1.0f, label = "smallBtnScale")

    Surface(
        onClick = onClick,
        enabled = enabled,
        color = if (focused) BrandConfig.ThemeColors.FocusSurface else tint.copy(alpha = 0.16f),
        shape = RoundedCornerShape(8.dp),
        border = BorderStroke(if (focused) 2.dp else 1.dp, if (focused) BrandConfig.ThemeColors.FocusBorder else tint.copy(alpha = 0.5f)),
        modifier = Modifier
            .graphicsLayer {
                scaleX = scale
                scaleY = scale
            }
            .onFocusChanged { focused = it.isFocused }
    ) {
        Row(
            modifier = Modifier.padding(horizontal = 10.dp, vertical = 6.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(4.dp)
        ) {
            Icon(imageVector = icon, contentDescription = null, tint = tint, modifier = Modifier.size(15.dp))
            Text(text = label, color = BrandConfig.ThemeColors.TextPrimary, fontSize = 12.sp, fontWeight = FontWeight.SemiBold)
        }
    }
}

@Composable
private fun FocusableSmallIconButton(
    icon: ImageVector,
    contentDescription: String,
    tint: Color,
    enabled: Boolean,
    onClick: () -> Unit
) {
    var focused by remember { mutableStateOf(false) }
    Surface(
        onClick = onClick,
        enabled = enabled,
        color = if (focused) BrandConfig.ThemeColors.FocusSurface else BrandConfig.ThemeColors.SurfaceElevated,
        shape = RoundedCornerShape(8.dp),
        border = BorderStroke(if (focused) 2.dp else 1.dp, if (focused) BrandConfig.ThemeColors.FocusBorder else BrandConfig.ThemeColors.Divider),
        modifier = Modifier.onFocusChanged { focused = it.isFocused }
    ) {
        Box(modifier = Modifier.padding(7.dp), contentAlignment = Alignment.Center) {
            Icon(imageVector = icon, contentDescription = contentDescription, tint = tint, modifier = Modifier.size(16.dp))
        }
    }
}

@Composable
private fun TiviTextField(
    value: String,
    onValueChange: (String) -> Unit,
    label: String,
    placeholder: String
) {
    var focused by remember { mutableStateOf(false) }
    OutlinedTextField(
        value = value,
        onValueChange = onValueChange,
        singleLine = true,
        label = { Text(label, fontSize = 12.sp) },
        placeholder = { Text(placeholder, color = BrandConfig.ThemeColors.TextSecondary, fontSize = 13.sp) },
        keyboardOptions = KeyboardOptions(imeAction = ImeAction.Next),
        colors = OutlinedTextFieldDefaults.colors(
            focusedTextColor = BrandConfig.ThemeColors.TextPrimary,
            unfocusedTextColor = BrandConfig.ThemeColors.TextPrimary,
            focusedContainerColor = BrandConfig.ThemeColors.Background,
            unfocusedContainerColor = BrandConfig.ThemeColors.Background,
            focusedBorderColor = BrandConfig.ThemeColors.FocusBorder,
            unfocusedBorderColor = BrandConfig.ThemeColors.Divider,
            focusedLabelColor = BrandConfig.ThemeColors.FocusBorder,
            unfocusedLabelColor = BrandConfig.ThemeColors.TextSecondary,
            cursorColor = BrandConfig.ThemeColors.Primary
        ),
        shape = RoundedCornerShape(10.dp),
        modifier = Modifier
            .fillMaxWidth()
            .onFocusChanged { focused = it.isFocused }
    )
}

@Composable
private fun TiviPasswordField(
    value: String,
    onValueChange: (String) -> Unit,
    label: String,
    placeholder: String
) {
    var visible by remember { mutableStateOf(false) }
    OutlinedTextField(
        value = value,
        onValueChange = onValueChange,
        singleLine = true,
        label = { Text(label, fontSize = 12.sp) },
        placeholder = { Text(placeholder, color = BrandConfig.ThemeColors.TextSecondary, fontSize = 13.sp) },
        visualTransformation = if (visible) VisualTransformation.None else PasswordVisualTransformation(),
        keyboardOptions = KeyboardOptions(
            keyboardType = KeyboardType.Password,
            imeAction = ImeAction.Next
        ),
        trailingIcon = {
            IconButton(onClick = { visible = !visible }) {
                Icon(
                    imageVector = if (visible) Icons.Default.VisibilityOff else Icons.Default.Visibility,
                    contentDescription = if (visible) "Hide password" else "Show password",
                    tint = BrandConfig.ThemeColors.TextSecondary
                )
            }
        },
        colors = OutlinedTextFieldDefaults.colors(
            focusedTextColor = BrandConfig.ThemeColors.TextPrimary,
            unfocusedTextColor = BrandConfig.ThemeColors.TextPrimary,
            focusedContainerColor = BrandConfig.ThemeColors.Background,
            unfocusedContainerColor = BrandConfig.ThemeColors.Background,
            focusedBorderColor = BrandConfig.ThemeColors.FocusBorder,
            unfocusedBorderColor = BrandConfig.ThemeColors.Divider,
            focusedLabelColor = BrandConfig.ThemeColors.FocusBorder,
            unfocusedLabelColor = BrandConfig.ThemeColors.TextSecondary,
            cursorColor = BrandConfig.ThemeColors.Primary
        ),
        shape = RoundedCornerShape(10.dp),
        modifier = Modifier.fillMaxWidth()
    )
}

@Composable
private fun StatusFeedbackBanner(
    message: String,
    isError: Boolean
) {
    val accent = if (isError) BrandConfig.ThemeColors.Error else BrandConfig.ThemeColors.Success
    Surface(
        color = accent.copy(alpha = 0.14f),
        shape = RoundedCornerShape(10.dp),
        border = BorderStroke(1.dp, accent.copy(alpha = 0.5f)),
        modifier = Modifier.fillMaxWidth()
    ) {
        Row(
            modifier = Modifier.padding(12.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            Icon(
                imageVector = if (isError) Icons.Default.ErrorOutline else Icons.Default.CheckCircle,
                contentDescription = null,
                tint = accent,
                modifier = Modifier.size(18.dp)
            )
            Text(
                text = message,
                color = BrandConfig.ThemeColors.TextPrimary,
                fontSize = 12.sp
            )
        }
    }
}
