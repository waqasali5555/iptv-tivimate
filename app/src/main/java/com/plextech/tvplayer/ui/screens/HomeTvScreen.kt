package com.plextech.tvplayer.ui.screens

import androidx.activity.compose.BackHandler
import androidx.compose.animation.animateContentSize
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.focusable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.ChevronLeft
import androidx.compose.material.icons.filled.ChevronRight
import androidx.compose.material.icons.filled.Fullscreen
import androidx.compose.material.icons.filled.GridView
import androidx.compose.material.icons.filled.LiveTv
import androidx.compose.material.icons.filled.Lock
import androidx.compose.material.icons.filled.LockOpen
import androidx.compose.material.icons.filled.Movie
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material.icons.filled.Search
import androidx.compose.material.icons.filled.Settings
import androidx.compose.material.icons.filled.Star
import androidx.compose.material.icons.filled.StarBorder
import androidx.compose.material.icons.filled.SwapHoriz
import androidx.compose.material.icons.filled.Tv
import androidx.compose.material.icons.filled.VideoLibrary
import androidx.compose.material3.AlertDialog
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
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.input.key.Key
import androidx.compose.ui.input.key.KeyEventType
import androidx.compose.ui.input.key.key
import androidx.compose.ui.input.key.onPreviewKeyEvent
import androidx.compose.ui.input.key.type
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import coil.compose.AsyncImage
import com.plextech.tvplayer.R
import com.plextech.tvplayer.config.BrandConfig
import com.plextech.tvplayer.data.local.CatalogType
import com.plextech.tvplayer.data.local.CategoryEntity
import com.plextech.tvplayer.data.local.ChannelEntity
import com.plextech.tvplayer.data.local.EpgProgramEntity
import com.plextech.tvplayer.data.model.PlaylistProfile
import com.plextech.tvplayer.data.repository.CatalogRepository
import com.plextech.tvplayer.data.repository.CatalogSyncState
import com.plextech.tvplayer.player.PlayerPlaybackState
import com.plextech.tvplayer.player.PlayerResizeMode
import com.plextech.tvplayer.player.VideoStreamInfo
import com.plextech.tvplayer.ui.components.EpgProgressBar
import com.plextech.tvplayer.ui.components.ExoPlayerSurface
import com.plextech.tvplayer.ui.components.PinPromptDialog
import com.plextech.tvplayer.ui.components.PlayerStatusBadgeOverlay
import com.plextech.tvplayer.ui.components.SettingsDialog
import com.plextech.tvplayer.ui.components.TiviFullscreenOsdOverlay
import com.plextech.tvplayer.ui.components.TrackSelectorDialog
import com.plextech.tvplayer.ui.components.formatEpgTimeRange
import com.plextech.tvplayer.ui.viewmodel.HomeSection
import com.plextech.tvplayer.ui.viewmodel.HomeUiState
import com.plextech.tvplayer.ui.viewmodel.HomeViewModel
import kotlinx.coroutines.delay

@Composable
fun HomeTvScreen(
    viewModel: HomeViewModel,
    playlistProfile: PlaylistProfile,
    workingDnsUrl: String,
    onOpenMultiView: () -> Unit,
    onSwitchPlaylist: () -> Unit,
    onExitApp: () -> Unit
) {
    LaunchedEffect(playlistProfile.slotNumber, workingDnsUrl) {
        viewModel.initSession(playlistProfile, workingDnsUrl)
    }

    val lifecycleOwner = LocalLifecycleOwner.current
    DisposableEffect(lifecycleOwner) {
        val observer = LifecycleEventObserver { _, event ->
            when (event) {
                Lifecycle.Event.ON_STOP -> viewModel.exoPlayerManager.pause()
                Lifecycle.Event.ON_START -> {
                    if (viewModel.uiState.value.selectedChannel != null) {
                        viewModel.exoPlayerManager.resume()
                    }
                }
                else -> Unit
            }
        }
        lifecycleOwner.lifecycle.addObserver(observer)
        onDispose {
            lifecycleOwner.lifecycle.removeObserver(observer)
            viewModel.exoPlayerManager.pause()
        }
    }

    val uiState by viewModel.uiState.collectAsStateWithLifecycle()
    val syncState by viewModel.syncState.collectAsStateWithLifecycle()
    val categories by viewModel.categories.collectAsStateWithLifecycle()
    val categoryCounts by viewModel.categoryChannelCounts.collectAsStateWithLifecycle()
    val channels by viewModel.channels.collectAsStateWithLifecycle()
    val currentProgramsMap by viewModel.currentProgramsByEpgId.collectAsStateWithLifecycle()
    val upcomingEpg by viewModel.selectedChannelUpcomingEpg.collectAsStateWithLifecycle()
    val nowMillis by viewModel.nowTickMillis.collectAsStateWithLifecycle()
    val isPinEnabled by viewModel.isPinEnabled.collectAsStateWithLifecycle()
    val unlockedCategoryIds by viewModel.unlockedCategoryIds.collectAsStateWithLifecycle()
    val activePinRequest by viewModel.activePinRequest.collectAsStateWithLifecycle()

    val playbackState by viewModel.exoPlayerManager.playbackState.collectAsStateWithLifecycle()
    val streamInfo by viewModel.exoPlayerManager.videoStreamInfo.collectAsStateWithLifecycle()
    val resizeMode by viewModel.exoPlayerManager.resizeMode.collectAsStateWithLifecycle()
    val isPaused by viewModel.exoPlayerManager.isPaused.collectAsStateWithLifecycle()

    var showTrackDialog by remember { mutableStateOf(false) }
    var showExitConfirmDialog by remember { mutableStateOf(false) }

    // Auto-hide fullscreen OSD after 6 seconds of inactivity
    LaunchedEffect(uiState.isFullscreenPlayer, uiState.isOsdVisible, uiState.selectedChannel?.id, showTrackDialog) {
        if (uiState.isFullscreenPlayer && uiState.isOsdVisible && !showTrackDialog) {
            delay(6_000L)
            viewModel.hideOsd()
        }
    }

    // Back key behavior
    BackHandler(enabled = true) {
        when {
            activePinRequest != null -> viewModel.dismissPinPrompt()
            uiState.showSettingsDialog -> viewModel.dismissSettingsDialog()
            showTrackDialog -> showTrackDialog = false
            uiState.isFullscreenPlayer -> viewModel.exitFullscreen()
            uiState.activeSection != HomeSection.LIVE -> viewModel.selectSection(HomeSection.LIVE)
            else -> showExitConfirmDialog = true
        }
    }

    if (uiState.isFullscreenPlayer && uiState.selectedChannel != null) {
        FullscreenPlayerView(
            viewModel = viewModel,
            channel = uiState.selectedChannel!!,
            currentProgramsMap = currentProgramsMap,
            upcomingEpg = upcomingEpg,
            nowMillis = nowMillis,
            isOsdVisible = uiState.isOsdVisible,
            isPaused = isPaused,
            playbackState = playbackState,
            streamInfo = streamInfo,
            resizeMode = resizeMode,
            onOpenTracks = { showTrackDialog = true }
        )
    } else {
        TiviGuideDashboard(
            uiState = uiState,
            syncState = syncState,
            categories = categories,
            categoryCounts = categoryCounts,
            channels = channels,
            unlockedCategoryIds = unlockedCategoryIds,
            isPinEnabled = isPinEnabled,
            currentProgramsMap = currentProgramsMap,
            upcomingEpg = upcomingEpg,
            nowMillis = nowMillis,
            playbackState = playbackState,
            streamInfo = streamInfo,
            resizeMode = resizeMode,
            viewModel = viewModel,
            onOpenMultiView = onOpenMultiView,
            onSwitchPlaylist = onSwitchPlaylist
        )
    }

    if (showTrackDialog) {
        TrackSelectorDialog(
            streamInfo = streamInfo,
            onSelectAudio = viewModel.exoPlayerManager::selectAudioTrack,
            onSelectSubtitle = viewModel.exoPlayerManager::selectSubtitleTrack,
            onDismiss = { showTrackDialog = false }
        )
    }

    if (uiState.showSettingsDialog) {
        SettingsDialog(
            deviceIdentity = viewModel.deviceIdentity,
            activeDnsUrl = uiState.workingDnsUrl,
            isPinEnabled = isPinEnabled,
            isSyncingAdmin = uiState.isSyncingAdmin,
            adminSyncMessage = uiState.adminSyncMessage,
            onSetPin = viewModel::requestSetPinFromSettings,
            onChangePin = viewModel::requestChangePinFromSettings,
            onDisablePin = viewModel::requestDisablePinFromSettings,
            onSyncAdminPlaylists = viewModel::syncAdminFromSettings,
            onDismiss = viewModel::dismissSettingsDialog
        )
    }

    activePinRequest?.let { req ->
        PinPromptDialog(
            mode = req.mode,
            title = req.title,
            subtitle = req.subtitle,
            onVerifyPin = viewModel.parentalControlManager::verifyPin,
            onSetNewPin = viewModel.parentalControlManager::setPin,
            onClearPin = viewModel.parentalControlManager::clearPin,
            onSuccess = viewModel::onPinPromptSuccess,
            onDismiss = viewModel::dismissPinPrompt
        )
    }

    if (showExitConfirmDialog) {
        AlertDialog(
            onDismissRequest = { showExitConfirmDialog = false },
            containerColor = BrandConfig.ThemeColors.Surface,
            titleContentColor = BrandConfig.ThemeColors.TextPrimary,
            textContentColor = BrandConfig.ThemeColors.TextSecondary,
            title = { Text("Leave ${BrandConfig.APP_NAME}?") },
            text = { Text("Switch playlist slots or exit the player.") },
            confirmButton = {
                OutlinedButton(
                    onClick = {
                        showExitConfirmDialog = false
                        onExitApp()
                    },
                    colors = ButtonDefaults.outlinedButtonColors(
                        contentColor = BrandConfig.ThemeColors.Error
                    )
                ) {
                    Text("Exit App")
                }
            },
            dismissButton = {
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    TextButton(onClick = {
                        showExitConfirmDialog = false
                        onSwitchPlaylist()
                    }) {
                        Text("Switch Playlist", color = BrandConfig.ThemeColors.Primary)
                    }
                    TextButton(onClick = { showExitConfirmDialog = false }) {
                        Text("Cancel", color = BrandConfig.ThemeColors.TextPrimary)
                    }
                }
            }
        )
    }
}

@Composable
private fun FullscreenPlayerView(
    viewModel: HomeViewModel,
    channel: ChannelEntity,
    currentProgramsMap: Map<String, EpgProgramEntity>,
    upcomingEpg: List<EpgProgramEntity>,
    nowMillis: Long,
    isOsdVisible: Boolean,
    isPaused: Boolean,
    playbackState: PlayerPlaybackState,
    streamInfo: VideoStreamInfo,
    resizeMode: PlayerResizeMode,
    onOpenTracks: () -> Unit
) {
    val focusRequester = remember { FocusRequester() }
    LaunchedEffect(isOsdVisible) {
        if (!isOsdVisible) {
            runCatching { focusRequester.requestFocus() }
        }
    }

    val epgKey = channel.epgChannelId.ifBlank { channel.streamId }
    val currentProgram = currentProgramsMap[epgKey] ?: upcomingEpg.firstOrNull {
        it.startTimeMillis <= nowMillis && it.endTimeMillis > nowMillis
    }
    val nextProgram = upcomingEpg.firstOrNull { it.startTimeMillis > nowMillis }

    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(Color.Black)
            .focusRequester(focusRequester)
            .focusable()
            .clickable { viewModel.toggleOsd() }
            .onPreviewKeyEvent { keyEvent ->
                if (keyEvent.type != KeyEventType.KeyDown) return@onPreviewKeyEvent false
                when (keyEvent.key) {
                    Key.Info, Key.Menu -> {
                        viewModel.toggleOsd()
                        true
                    }
                    Key.ChannelUp -> {
                        viewModel.zapNextChannel()
                        true
                    }
                    Key.ChannelDown -> {
                        viewModel.zapPreviousChannel()
                        true
                    }
                    Key.MediaPlayPause -> {
                        viewModel.exoPlayerManager.togglePlayPause()
                        viewModel.showOsd()
                        true
                    }
                    Key.DirectionCenter, Key.Enter -> {
                        if (!isOsdVisible) {
                            viewModel.showOsd()
                            true
                        } else {
                            false
                        }
                    }
                    Key.DirectionUp -> {
                        if (!isOsdVisible) {
                            viewModel.zapPreviousChannel()
                            true
                        } else {
                            false
                        }
                    }
                    Key.DirectionDown -> {
                        if (!isOsdVisible) {
                            viewModel.zapNextChannel()
                            true
                        } else {
                            false
                        }
                    }
                    else -> false
                }
            }
    ) {
        ExoPlayerSurface(
            player = viewModel.exoPlayerManager.player,
            resizeMode = resizeMode,
            modifier = Modifier.fillMaxSize()
        )

        PlayerStatusBadgeOverlay(
            playbackState = playbackState,
            streamInfo = streamInfo,
            onRetry = viewModel.exoPlayerManager::retryCurrentStream
        )

        TiviFullscreenOsdOverlay(
            visible = isOsdVisible,
            channel = channel,
            currentProgram = currentProgram,
            nextProgram = nextProgram,
            nowMillis = nowMillis,
            isPaused = isPaused,
            streamInfo = streamInfo,
            resizeMode = resizeMode,
            onZapPrevious = viewModel::zapPreviousChannel,
            onZapNext = viewModel::zapNextChannel,
            onTogglePlayPause = {
                viewModel.exoPlayerManager.togglePlayPause()
                viewModel.showOsd()
            },
            onOpenTracks = {
                viewModel.showOsd()
                onOpenTracks()
            },
            onCycleResize = {
                viewModel.exoPlayerManager.cycleResizeMode()
                viewModel.showOsd()
            },
            onToggleFavorite = {
                viewModel.toggleFavorite(channel)
                viewModel.showOsd()
            },
            onRetry = {
                viewModel.exoPlayerManager.retryCurrentStream()
                viewModel.showOsd()
            },
            onExitFullscreen = viewModel::exitFullscreen
        )
    }
}

@Composable
private fun TiviGuideDashboard(
    uiState: HomeUiState,
    syncState: CatalogSyncState,
    categories: List<CategoryEntity>,
    categoryCounts: Map<String, Int>,
    channels: List<ChannelEntity>,
    unlockedCategoryIds: Set<String>,
    isPinEnabled: Boolean,
    currentProgramsMap: Map<String, EpgProgramEntity>,
    upcomingEpg: List<EpgProgramEntity>,
    nowMillis: Long,
    playbackState: PlayerPlaybackState,
    streamInfo: VideoStreamInfo,
    resizeMode: PlayerResizeMode,
    viewModel: HomeViewModel,
    onOpenMultiView: () -> Unit,
    onSwitchPlaylist: () -> Unit
) {
    Row(
        modifier = Modifier
            .fillMaxSize()
            .background(BrandConfig.ThemeColors.Background)
    ) {
        // Left Collapsible Navigation Rail
        TiviNavigationRail(
            activeSection = uiState.activeSection,
            expanded = uiState.isNavRailExpanded,
            isSyncing = syncState is CatalogSyncState.SyncingCategories ||
                syncState is CatalogSyncState.SyncingChannels ||
                syncState is CatalogSyncState.SyncingEpg,
            onToggleExpand = viewModel::toggleNavRailExpanded,
            onSelectSection = viewModel::selectSection,
            onOpenMultiView = onOpenMultiView,
            onOpenSettings = viewModel::openSettingsDialog,
            onRefreshSync = viewModel::refreshCatalog,
            onSwitchPlaylist = onSwitchPlaylist
        )

        // Main Content Area
        Column(
            modifier = Modifier
                .weight(1f)
                .fillMaxHeight()
        ) {
            TopHeaderBar(
                uiState = uiState,
                syncState = syncState,
                onSearchChange = viewModel::updateSearchQuery,
                onDismissInfo = viewModel::clearInfoMessage
            )

            BoxWithConstraints(
                modifier = Modifier
                    .weight(1f)
                    .fillMaxWidth()
            ) {
                val isWide = maxWidth >= 800.dp
                val isVodOrSeries = uiState.activeSection == HomeSection.VOD ||
                    uiState.activeSection == HomeSection.SERIES

                if (isVodOrSeries) {
                    VodSeriesBrowserPane(
                        isWide = isWide,
                        categories = categories,
                        categoryCounts = categoryCounts,
                        selectedCategoryId = uiState.selectedCategoryId,
                        unlockedCategoryIds = unlockedCategoryIds,
                        isPinEnabled = isPinEnabled,
                        items = channels,
                        onSelectAllCategories = { viewModel.selectCategory(CatalogRepository.ALL_CATEGORIES_ID) },
                        onCategoryClicked = viewModel::onCategoryClicked,
                        onToggleCategoryLock = viewModel::onToggleCategoryLockClicked,
                        onItemClick = viewModel::onChannelClicked,
                        onToggleFavorite = viewModel::toggleFavorite
                    )
                } else {
                    LiveAndEpgSplitPane(
                        isWide = isWide,
                        showCategories = uiState.activeSection == HomeSection.LIVE,
                        categories = categories,
                        categoryCounts = categoryCounts,
                        selectedCategoryId = uiState.selectedCategoryId,
                        unlockedCategoryIds = unlockedCategoryIds,
                        isPinEnabled = isPinEnabled,
                        channels = channels,
                        selectedChannel = uiState.selectedChannel,
                        currentProgramsMap = currentProgramsMap,
                        upcomingEpg = upcomingEpg,
                        nowMillis = nowMillis,
                        playbackState = playbackState,
                        streamInfo = streamInfo,
                        resizeMode = resizeMode,
                        exoPlayerManager = viewModel.exoPlayerManager,
                        onSelectAllCategories = { viewModel.selectCategory(CatalogRepository.ALL_CATEGORIES_ID) },
                        onCategoryClicked = viewModel::onCategoryClicked,
                        onToggleCategoryLock = viewModel::onToggleCategoryLockClicked,
                        onChannelFocused = viewModel::onChannelFocused,
                        onChannelClicked = viewModel::onChannelClicked,
                        onToggleFavorite = viewModel::toggleFavorite,
                        onExpandFullscreen = viewModel::openSelectedInFullscreen
                    )
                }
            }
        }
    }
}

@Composable
private fun TiviNavigationRail(
    activeSection: HomeSection,
    expanded: Boolean,
    isSyncing: Boolean,
    onToggleExpand: () -> Unit,
    onSelectSection: (HomeSection) -> Unit,
    onOpenMultiView: () -> Unit,
    onOpenSettings: () -> Unit,
    onRefreshSync: () -> Unit,
    onSwitchPlaylist: () -> Unit
) {
    val railWidth = if (expanded) 196.dp else 66.dp

    Column(
        modifier = Modifier
            .width(railWidth)
            .fillMaxHeight()
            .background(BrandConfig.ThemeColors.NavRailBackground)
            .animateContentSize()
            .padding(vertical = 14.dp, horizontal = 8.dp),
        horizontalAlignment = if (expanded) Alignment.Start else Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(8.dp)
    ) {
        // Brand Logo + Expand Toggle
        Surface(
            onClick = onToggleExpand,
            color = Color.Transparent,
            shape = RoundedCornerShape(10.dp),
            modifier = Modifier.fillMaxWidth()
        ) {
            Row(
                modifier = Modifier.padding(6.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                Image(
                    painter = painterResource(id = R.drawable.ic_app_logo),
                    contentDescription = BrandConfig.APP_NAME,
                    modifier = Modifier
                        .size(34.dp)
                        .clip(RoundedCornerShape(8.dp))
                )
                if (expanded) {
                    Text(
                        text = BrandConfig.APP_NAME,
                        color = BrandConfig.ThemeColors.TextPrimary,
                        fontSize = 16.sp,
                        fontWeight = FontWeight.Bold,
                        modifier = Modifier.weight(1f)
                    )
                    Icon(
                        imageVector = Icons.Default.ChevronLeft,
                        contentDescription = "Collapse Rail",
                        tint = BrandConfig.ThemeColors.TextSecondary,
                        modifier = Modifier.size(18.dp)
                    )
                } else {
                    Icon(
                        imageVector = Icons.Default.ChevronRight,
                        contentDescription = "Expand Rail",
                        tint = BrandConfig.ThemeColors.TextSecondary,
                        modifier = Modifier.size(14.dp)
                    )
                }
            }
        }

        HorizontalDivider(color = BrandConfig.ThemeColors.Divider)

        NavRailItem(
            icon = Icons.Default.Search,
            label = "Search",
            selected = activeSection == HomeSection.SEARCH,
            expanded = expanded,
            onClick = { onSelectSection(HomeSection.SEARCH) }
        )
        NavRailItem(
            icon = Icons.Default.LiveTv,
            label = "Live TV",
            selected = activeSection == HomeSection.LIVE,
            expanded = expanded,
            onClick = { onSelectSection(HomeSection.LIVE) }
        )
        NavRailItem(
            icon = Icons.Default.GridView,
            label = "Multi-View",
            selected = false,
            expanded = expanded,
            onClick = onOpenMultiView
        )
        NavRailItem(
            icon = Icons.Default.Movie,
            label = "Movies",
            selected = activeSection == HomeSection.VOD,
            expanded = expanded,
            onClick = { onSelectSection(HomeSection.VOD) }
        )
        NavRailItem(
            icon = Icons.Default.VideoLibrary,
            label = "Series",
            selected = activeSection == HomeSection.SERIES,
            expanded = expanded,
            onClick = { onSelectSection(HomeSection.SERIES) }
        )
        NavRailItem(
            icon = Icons.Default.Star,
            label = "Favorites",
            selected = activeSection == HomeSection.FAVORITES,
            expanded = expanded,
            onClick = { onSelectSection(HomeSection.FAVORITES) }
        )

        Spacer(modifier = Modifier.weight(1f))
        HorizontalDivider(color = BrandConfig.ThemeColors.Divider)

        NavRailItem(
            icon = Icons.Default.Refresh,
            label = if (isSyncing) "Syncing..." else "Refresh EPG",
            selected = false,
            expanded = expanded,
            enabled = !isSyncing,
            onClick = onRefreshSync
        )
        NavRailItem(
            icon = Icons.Default.Settings,
            label = "Settings",
            selected = false,
            expanded = expanded,
            onClick = onOpenSettings
        )
        NavRailItem(
            icon = Icons.Default.SwapHoriz,
            label = "Playlists",
            selected = false,
            expanded = expanded,
            onClick = onSwitchPlaylist
        )
    }
}

@Composable
private fun NavRailItem(
    icon: ImageVector,
    label: String,
    selected: Boolean,
    expanded: Boolean,
    enabled: Boolean = true,
    onClick: () -> Unit
) {
    var focused by remember { mutableStateOf(false) }
    val scale by animateFloatAsState(if (focused) 1.03f else 1.0f, label = "railItemScale")

    val bgColor = when {
        focused -> BrandConfig.ThemeColors.FocusSurface
        selected -> BrandConfig.ThemeColors.Primary.copy(alpha = 0.22f)
        else -> Color.Transparent
    }
    val border = when {
        focused -> BorderStroke(2.dp, BrandConfig.ThemeColors.FocusBorder)
        selected -> BorderStroke(1.dp, BrandConfig.ThemeColors.Primary.copy(alpha = 0.6f))
        else -> null
    }

    Surface(
        onClick = onClick,
        enabled = enabled,
        color = bgColor,
        shape = RoundedCornerShape(10.dp),
        border = border,
        modifier = Modifier
            .fillMaxWidth()
            .graphicsLayer {
                scaleX = scale
                scaleY = scale
            }
            .onFocusChanged { focused = it.isFocused }
    ) {
        Row(
            modifier = Modifier.padding(horizontal = 10.dp, vertical = 10.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = if (expanded) Arrangement.Start else Arrangement.Center
        ) {
            Icon(
                imageVector = icon,
                contentDescription = label,
                tint = when {
                    selected -> BrandConfig.ThemeColors.Primary
                    focused -> BrandConfig.ThemeColors.TextPrimary
                    else -> BrandConfig.ThemeColors.TextSecondary
                },
                modifier = Modifier.size(20.dp)
            )
            if (expanded) {
                Spacer(modifier = Modifier.width(12.dp))
                Text(
                    text = label,
                    color = if (selected || focused) BrandConfig.ThemeColors.TextPrimary else BrandConfig.ThemeColors.TextSecondary,
                    fontSize = 13.sp,
                    fontWeight = if (selected) FontWeight.Bold else FontWeight.Medium,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
            }
        }
    }
}

@Composable
private fun TopHeaderBar(
    uiState: HomeUiState,
    syncState: CatalogSyncState,
    onSearchChange: (String) -> Unit,
    onDismissInfo: () -> Unit
) {
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .background(BrandConfig.ThemeColors.Surface)
            .padding(horizontal = 16.dp, vertical = 10.dp),
        verticalArrangement = Arrangement.spacedBy(8.dp)
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween
        ) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                Text(
                    text = uiState.activeSection.label,
                    color = BrandConfig.ThemeColors.TextPrimary,
                    fontSize = 18.sp,
                    fontWeight = FontWeight.Bold
                )
                uiState.playlistProfile?.let { profile ->
                    Surface(
                        color = BrandConfig.ThemeColors.SurfaceElevated,
                        shape = RoundedCornerShape(6.dp)
                    ) {
                        Text(
                            text = "Slot ${profile.slotNumber} • ${profile.name}",
                            color = BrandConfig.ThemeColors.Secondary,
                            fontSize = 11.sp,
                            fontWeight = FontWeight.SemiBold,
                            modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp)
                        )
                    }
                }
            }

            SyncStatusChip(syncState = syncState)
        }

        if (uiState.activeSection == HomeSection.SEARCH) {
            OutlinedTextField(
                value = uiState.searchQuery,
                onValueChange = onSearchChange,
                singleLine = true,
                leadingIcon = {
                    Icon(
                        imageVector = Icons.Default.Search,
                        contentDescription = null,
                        tint = BrandConfig.ThemeColors.Primary
                    )
                },
                placeholder = {
                    Text(
                        text = "Search live channels, movies, or series...",
                        color = BrandConfig.ThemeColors.TextSecondary,
                        fontSize = 13.sp
                    )
                },
                colors = OutlinedTextFieldDefaults.colors(
                    focusedTextColor = BrandConfig.ThemeColors.TextPrimary,
                    unfocusedTextColor = BrandConfig.ThemeColors.TextPrimary,
                    focusedContainerColor = BrandConfig.ThemeColors.Background,
                    unfocusedContainerColor = BrandConfig.ThemeColors.Background,
                    focusedBorderColor = BrandConfig.ThemeColors.FocusBorder,
                    unfocusedBorderColor = BrandConfig.ThemeColors.Divider,
                    cursorColor = BrandConfig.ThemeColors.Primary
                ),
                shape = RoundedCornerShape(10.dp),
                modifier = Modifier.fillMaxWidth()
            )
        }

        if (!uiState.infoMessage.isNullOrBlank()) {
            Surface(
                onClick = onDismissInfo,
                color = BrandConfig.ThemeColors.Primary.copy(alpha = 0.16f),
                shape = RoundedCornerShape(8.dp),
                border = BorderStroke(1.dp, BrandConfig.ThemeColors.Primary.copy(alpha = 0.5f)),
                modifier = Modifier.fillMaxWidth()
            ) {
                Text(
                    text = uiState.infoMessage,
                    color = BrandConfig.ThemeColors.TextPrimary,
                    fontSize = 12.sp,
                    modifier = Modifier.padding(horizontal = 12.dp, vertical = 8.dp)
                )
            }
        }
    }
}

@Composable
private fun SyncStatusChip(syncState: CatalogSyncState) {
    when (syncState) {
        is CatalogSyncState.SyncingCategories,
        is CatalogSyncState.SyncingChannels,
        is CatalogSyncState.SyncingEpg -> {
            val msg = when (syncState) {
                is CatalogSyncState.SyncingCategories -> syncState.message
                is CatalogSyncState.SyncingChannels -> syncState.message
                is CatalogSyncState.SyncingEpg -> syncState.message
                else -> ""
            }
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                CircularProgressIndicator(
                    color = BrandConfig.ThemeColors.Primary,
                    strokeWidth = 2.dp,
                    modifier = Modifier.size(14.dp)
                )
                Text(
                    text = msg,
                    color = BrandConfig.ThemeColors.Primary,
                    fontSize = 12.sp,
                    fontWeight = FontWeight.Medium
                )
            }
        }
        is CatalogSyncState.Ready -> {
            Text(
                text = "${syncState.channelsCount} items • ${syncState.programsCount} EPG",
                color = BrandConfig.ThemeColors.TextSecondary,
                fontSize = 12.sp
            )
        }
        is CatalogSyncState.Error -> {
            Text(
                text = syncState.message,
                color = BrandConfig.ThemeColors.Error,
                fontSize = 12.sp,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
        }
        CatalogSyncState.Idle -> Unit
    }
}

@Composable
private fun LiveAndEpgSplitPane(
    isWide: Boolean,
    showCategories: Boolean,
    categories: List<CategoryEntity>,
    categoryCounts: Map<String, Int>,
    selectedCategoryId: String,
    unlockedCategoryIds: Set<String>,
    isPinEnabled: Boolean,
    channels: List<ChannelEntity>,
    selectedChannel: ChannelEntity?,
    currentProgramsMap: Map<String, EpgProgramEntity>,
    upcomingEpg: List<EpgProgramEntity>,
    nowMillis: Long,
    playbackState: PlayerPlaybackState,
    streamInfo: VideoStreamInfo,
    resizeMode: PlayerResizeMode,
    exoPlayerManager: com.plextech.tvplayer.player.ExoPlayerManager,
    onSelectAllCategories: () -> Unit,
    onCategoryClicked: (CategoryEntity) -> Unit,
    onToggleCategoryLock: (CategoryEntity) -> Unit,
    onChannelFocused: (ChannelEntity) -> Unit,
    onChannelClicked: (ChannelEntity) -> Unit,
    onToggleFavorite: (ChannelEntity) -> Unit,
    onExpandFullscreen: () -> Unit
) {
    if (isWide) {
        Row(
            modifier = Modifier
                .fillMaxSize()
                .padding(12.dp),
            horizontalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            if (showCategories) {
                CategoryListPane(
                    categories = categories,
                    categoryCounts = categoryCounts,
                    selectedCategoryId = selectedCategoryId,
                    unlockedCategoryIds = unlockedCategoryIds,
                    isPinEnabled = isPinEnabled,
                    onSelectAll = onSelectAllCategories,
                    onCategoryClicked = onCategoryClicked,
                    onToggleCategoryLock = onToggleCategoryLock,
                    modifier = Modifier
                        .weight(0.24f)
                        .fillMaxHeight()
                )
            }

            ChannelListPane(
                channels = channels,
                selectedChannelId = selectedChannel?.id,
                currentProgramsMap = currentProgramsMap,
                nowMillis = nowMillis,
                onChannelFocused = onChannelFocused,
                onChannelClicked = onChannelClicked,
                onToggleFavorite = onToggleFavorite,
                modifier = Modifier
                    .weight(if (showCategories) 0.40f else 0.56f)
                    .fillMaxHeight()
            )

            LivePreviewAndEpgPane(
                selectedChannel = selectedChannel,
                currentProgramsMap = currentProgramsMap,
                upcomingEpg = upcomingEpg,
                nowMillis = nowMillis,
                playbackState = playbackState,
                streamInfo = streamInfo,
                resizeMode = resizeMode,
                exoPlayerManager = exoPlayerManager,
                onExpandFullscreen = onExpandFullscreen,
                modifier = Modifier
                    .weight(if (showCategories) 0.36f else 0.44f)
                    .fillMaxHeight()
            )
        }
    } else {
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(10.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            if (selectedChannel != null) {
                LivePreviewCard(
                    channel = selectedChannel,
                    playbackState = playbackState,
                    streamInfo = streamInfo,
                    resizeMode = resizeMode,
                    exoPlayerManager = exoPlayerManager,
                    onExpandFullscreen = onExpandFullscreen,
                    modifier = Modifier
                        .fillMaxWidth()
                        .aspectRatio(16f / 9f)
                )
            }

            if (showCategories && categories.isNotEmpty()) {
                CategoryChipRow(
                    categories = categories,
                    categoryCounts = categoryCounts,
                    selectedCategoryId = selectedCategoryId,
                    onSelectAll = onSelectAllCategories,
                    onCategoryClicked = onCategoryClicked
                )
            }

            ChannelListPane(
                channels = channels,
                selectedChannelId = selectedChannel?.id,
                currentProgramsMap = currentProgramsMap,
                nowMillis = nowMillis,
                onChannelFocused = onChannelFocused,
                onChannelClicked = onChannelClicked,
                onToggleFavorite = onToggleFavorite,
                modifier = Modifier
                    .weight(1f)
                    .fillMaxWidth()
            )
        }
    }
}

@Composable
private fun CategoryListPane(
    categories: List<CategoryEntity>,
    categoryCounts: Map<String, Int>,
    selectedCategoryId: String,
    unlockedCategoryIds: Set<String>,
    isPinEnabled: Boolean,
    onSelectAll: () -> Unit,
    onCategoryClicked: (CategoryEntity) -> Unit,
    onToggleCategoryLock: (CategoryEntity) -> Unit,
    modifier: Modifier = Modifier
) {
    val totalCount = categoryCounts.values.sum()

    Surface(
        color = BrandConfig.ThemeColors.Surface,
        shape = RoundedCornerShape(14.dp),
        border = BorderStroke(1.dp, BrandConfig.ThemeColors.Divider),
        modifier = modifier
    ) {
        LazyColumn(
            contentPadding = PaddingValues(8.dp),
            verticalArrangement = Arrangement.spacedBy(4.dp)
        ) {
            item(key = CatalogRepository.ALL_CATEGORIES_ID) {
                CategoryRowItem(
                    name = "All Channels",
                    count = totalCount,
                    isLocked = false,
                    showLockAction = false,
                    isSessionUnlocked = true,
                    selected = selectedCategoryId == CatalogRepository.ALL_CATEGORIES_ID,
                    onClick = onSelectAll,
                    onToggleLock = {}
                )
            }

            items(categories, key = { it.id }) { cat ->
                CategoryRowItem(
                    name = cat.categoryName,
                    count = categoryCounts[cat.categoryId] ?: 0,
                    isLocked = cat.isLocked,
                    showLockAction = true,
                    isSessionUnlocked = !isPinEnabled || cat.id in unlockedCategoryIds,
                    selected = selectedCategoryId == cat.categoryId,
                    onClick = { onCategoryClicked(cat) },
                    onToggleLock = { onToggleCategoryLock(cat) }
                )
            }
        }
    }
}

@Composable
private fun CategoryRowItem(
    name: String,
    count: Int,
    isLocked: Boolean,
    showLockAction: Boolean,
    isSessionUnlocked: Boolean,
    selected: Boolean,
    onClick: () -> Unit,
    onToggleLock: () -> Unit
) {
    var focused by remember { mutableStateOf(false) }
    val bgColor = when {
        focused -> BrandConfig.ThemeColors.FocusSurface
        selected -> BrandConfig.ThemeColors.Primary.copy(alpha = 0.2f)
        else -> Color.Transparent
    }
    val borderColor = when {
        focused -> BrandConfig.ThemeColors.FocusBorder
        selected -> BrandConfig.ThemeColors.Primary
        else -> Color.Transparent
    }

    Row(
        modifier = Modifier.fillMaxWidth(),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(4.dp)
    ) {
        Surface(
            onClick = onClick,
            color = bgColor,
            shape = RoundedCornerShape(8.dp),
            border = if (borderColor != Color.Transparent) BorderStroke(1.5.dp, borderColor) else null,
            modifier = Modifier
                .weight(1f)
                .onFocusChanged { focused = it.isFocused }
        ) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 10.dp, vertical = 9.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                    modifier = Modifier.weight(1f)
                ) {
                    if (isLocked) {
                        Icon(
                            imageVector = if (isSessionUnlocked) Icons.Default.LockOpen else Icons.Default.Lock,
                            contentDescription = "Locked",
                            tint = if (isSessionUnlocked) BrandConfig.ThemeColors.Secondary else BrandConfig.ThemeColors.Warning,
                            modifier = Modifier.size(13.dp)
                        )
                    }
                    Text(
                        text = name,
                        color = if (selected || focused) BrandConfig.ThemeColors.TextPrimary else BrandConfig.ThemeColors.TextSecondary,
                        fontSize = 13.sp,
                        fontWeight = if (selected) FontWeight.Bold else FontWeight.Medium,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }
                Text(
                    text = count.toString(),
                    color = BrandConfig.ThemeColors.TextSecondary,
                    fontSize = 11.sp
                )
            }
        }

        if (showLockAction) {
            var lockFocused by remember { mutableStateOf(false) }
            Surface(
                onClick = onToggleLock,
                color = if (lockFocused) BrandConfig.ThemeColors.FocusSurface else Color.Transparent,
                shape = RoundedCornerShape(6.dp),
                border = if (lockFocused) BorderStroke(1.5.dp, BrandConfig.ThemeColors.FocusBorder) else null,
                modifier = Modifier.onFocusChanged { lockFocused = it.isFocused }
            ) {
                Box(
                    modifier = Modifier.padding(6.dp),
                    contentAlignment = Alignment.Center
                ) {
                    Icon(
                        imageVector = if (isLocked) Icons.Default.Lock else Icons.Default.LockOpen,
                        contentDescription = if (isLocked) "Unlock Category" else "Lock Category",
                        tint = if (isLocked) BrandConfig.ThemeColors.Warning else BrandConfig.ThemeColors.TextSecondary.copy(alpha = 0.6f),
                        modifier = Modifier.size(15.dp)
                    )
                }
            }
        }
    }
}

@Composable
private fun CategoryChipRow(
    categories: List<CategoryEntity>,
    categoryCounts: Map<String, Int>,
    selectedCategoryId: String,
    onSelectAll: () -> Unit,
    onCategoryClicked: (CategoryEntity) -> Unit
) {
    LazyRow(
        horizontalArrangement = Arrangement.spacedBy(8.dp),
        contentPadding = PaddingValues(horizontal = 2.dp)
    ) {
        item(key = CatalogRepository.ALL_CATEGORIES_ID) {
            CategoryChip(
                label = "All (${categoryCounts.values.sum()})",
                selected = selectedCategoryId == CatalogRepository.ALL_CATEGORIES_ID,
                onClick = onSelectAll
            )
        }
        items(categories, key = { it.id }) { cat ->
            val lockPrefix = if (cat.isLocked) "🔒 " else ""
            CategoryChip(
                label = "$lockPrefix${cat.categoryName} (${categoryCounts[cat.categoryId] ?: 0})",
                selected = selectedCategoryId == cat.categoryId,
                onClick = { onCategoryClicked(cat) }
            )
        }
    }
}

@Composable
private fun CategoryChip(
    label: String,
    selected: Boolean,
    onClick: () -> Unit
) {
    Surface(
        onClick = onClick,
        color = if (selected) BrandConfig.ThemeColors.Primary else BrandConfig.ThemeColors.Surface,
        shape = RoundedCornerShape(8.dp),
        border = BorderStroke(1.dp, if (selected) BrandConfig.ThemeColors.Primary else BrandConfig.ThemeColors.Divider)
    ) {
        Text(
            text = label,
            color = BrandConfig.ThemeColors.TextPrimary,
            fontSize = 12.sp,
            fontWeight = if (selected) FontWeight.Bold else FontWeight.Medium,
            modifier = Modifier.padding(horizontal = 12.dp, vertical = 7.dp)
        )
    }
}

@Composable
private fun ChannelListPane(
    channels: List<ChannelEntity>,
    selectedChannelId: String?,
    currentProgramsMap: Map<String, EpgProgramEntity>,
    nowMillis: Long,
    onChannelFocused: (ChannelEntity) -> Unit,
    onChannelClicked: (ChannelEntity) -> Unit,
    onToggleFavorite: (ChannelEntity) -> Unit,
    modifier: Modifier = Modifier
) {
    Surface(
        color = BrandConfig.ThemeColors.Surface,
        shape = RoundedCornerShape(14.dp),
        border = BorderStroke(1.dp, BrandConfig.ThemeColors.Divider),
        modifier = modifier
    ) {
        if (channels.isEmpty()) {
            Box(
                modifier = Modifier.fillMaxSize(),
                contentAlignment = Alignment.Center
            ) {
                Text(
                    text = "No channels available in this view.",
                    color = BrandConfig.ThemeColors.TextSecondary,
                    fontSize = 14.sp
                )
            }
        } else {
            LazyColumn(
                contentPadding = PaddingValues(8.dp),
                verticalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                items(channels, key = { it.id }) { channel ->
                    val epgKey = channel.epgChannelId.ifBlank { channel.streamId }
                    val currentProgram = currentProgramsMap[epgKey]
                    ChannelRowItem(
                        channel = channel,
                        currentProgram = currentProgram,
                        nowMillis = nowMillis,
                        isSelected = channel.id == selectedChannelId,
                        onFocused = { onChannelFocused(channel) },
                        onClick = { onChannelClicked(channel) },
                        onToggleFavorite = { onToggleFavorite(channel) }
                    )
                }
            }
        }
    }
}

@Composable
private fun ChannelRowItem(
    channel: ChannelEntity,
    currentProgram: EpgProgramEntity?,
    nowMillis: Long,
    isSelected: Boolean,
    onFocused: () -> Unit,
    onClick: () -> Unit,
    onToggleFavorite: () -> Unit
) {
    var focused by remember { mutableStateOf(false) }
    val scale by animateFloatAsState(if (focused) 1.01f else 1.0f, label = "chScale")

    val bgColor = when {
        focused -> BrandConfig.ThemeColors.FocusSurface
        isSelected -> BrandConfig.ThemeColors.SurfaceElevated
        else -> BrandConfig.ThemeColors.Background
    }
    val borderColor = when {
        focused -> BrandConfig.ThemeColors.FocusBorder
        isSelected -> BrandConfig.ThemeColors.Primary
        else -> BrandConfig.ThemeColors.Divider
    }

    Surface(
        onClick = onClick,
        color = bgColor,
        shape = RoundedCornerShape(10.dp),
        border = BorderStroke(if (focused || isSelected) 1.5.dp else 1.dp, borderColor),
        modifier = Modifier
            .fillMaxWidth()
            .graphicsLayer {
                scaleX = scale
                scaleY = scale
            }
            .onFocusChanged {
                focused = it.isFocused
                if (it.isFocused) onFocused()
            }
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 10.dp, vertical = 9.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            if (channel.streamNum > 0) {
                Text(
                    text = channel.streamNum.toString(),
                    color = if (isSelected) BrandConfig.ThemeColors.Primary else BrandConfig.ThemeColors.TextSecondary,
                    fontSize = 12.sp,
                    fontWeight = FontWeight.Bold,
                    modifier = Modifier.width(34.dp)
                )
            }

            Box(
                modifier = Modifier
                    .size(40.dp)
                    .clip(RoundedCornerShape(8.dp))
                    .background(BrandConfig.ThemeColors.SurfaceElevated),
                contentAlignment = Alignment.Center
            ) {
                if (channel.streamIcon.isNotBlank()) {
                    AsyncImage(
                        model = channel.streamIcon,
                        contentDescription = channel.name,
                        contentScale = ContentScale.Fit,
                        modifier = Modifier
                            .fillMaxSize()
                            .padding(3.dp)
                    )
                } else {
                    Icon(
                        imageVector = Icons.Default.Tv,
                        contentDescription = null,
                        tint = BrandConfig.ThemeColors.TextSecondary,
                        modifier = Modifier.size(20.dp)
                    )
                }
            }

            Column(
                modifier = Modifier.weight(1f),
                verticalArrangement = Arrangement.spacedBy(3.dp)
            ) {
                Text(
                    text = channel.name,
                    color = BrandConfig.ThemeColors.TextPrimary,
                    fontSize = 14.sp,
                    fontWeight = FontWeight.SemiBold,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )

                if (currentProgram != null) {
                    Text(
                        text = currentProgram.title,
                        color = BrandConfig.ThemeColors.Secondary,
                        fontSize = 11.sp,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                    EpgProgressBar(
                        startTimeMillis = currentProgram.startTimeMillis,
                        endTimeMillis = currentProgram.endTimeMillis,
                        nowMillis = nowMillis
                    )
                } else {
                    Text(
                        text = if (isSelected) "Playing • Click again for Fullscreen" else "No EPG info",
                        color = BrandConfig.ThemeColors.TextSecondary,
                        fontSize = 11.sp,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }
            }

            IconButton(
                onClick = onToggleFavorite,
                modifier = Modifier.size(32.dp)
            ) {
                Icon(
                    imageVector = if (channel.isFavorite) Icons.Default.Star else Icons.Default.StarBorder,
                    contentDescription = "Toggle Favorite",
                    tint = if (channel.isFavorite) BrandConfig.ThemeColors.Warning else BrandConfig.ThemeColors.TextSecondary,
                    modifier = Modifier.size(18.dp)
                )
            }
        }
    }
}

@Composable
private fun LivePreviewAndEpgPane(
    selectedChannel: ChannelEntity?,
    currentProgramsMap: Map<String, EpgProgramEntity>,
    upcomingEpg: List<EpgProgramEntity>,
    nowMillis: Long,
    playbackState: PlayerPlaybackState,
    streamInfo: VideoStreamInfo,
    resizeMode: PlayerResizeMode,
    exoPlayerManager: com.plextech.tvplayer.player.ExoPlayerManager,
    onExpandFullscreen: () -> Unit,
    modifier: Modifier = Modifier
) {
    Column(
        modifier = modifier,
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        LivePreviewCard(
            channel = selectedChannel,
            playbackState = playbackState,
            streamInfo = streamInfo,
            resizeMode = resizeMode,
            exoPlayerManager = exoPlayerManager,
            onExpandFullscreen = onExpandFullscreen,
            modifier = Modifier
                .fillMaxWidth()
                .aspectRatio(16f / 9f)
        )

        // Detailed Current & Next EPG Program Guide Card
        Surface(
            color = BrandConfig.ThemeColors.Surface,
            shape = RoundedCornerShape(14.dp),
            border = BorderStroke(1.dp, BrandConfig.ThemeColors.Divider),
            modifier = Modifier
                .weight(1f)
                .fillMaxWidth()
        ) {
            if (selectedChannel == null) {
                Box(
                    modifier = Modifier.fillMaxSize(),
                    contentAlignment = Alignment.Center
                ) {
                    Text(
                        text = "Select a channel to preview live video and EPG guide.",
                        color = BrandConfig.ThemeColors.TextSecondary,
                        fontSize = 13.sp,
                        modifier = Modifier.padding(16.dp)
                    )
                }
            } else {
                val epgKey = selectedChannel.epgChannelId.ifBlank { selectedChannel.streamId }
                val currentProgram = currentProgramsMap[epgKey] ?: upcomingEpg.firstOrNull {
                    it.startTimeMillis <= nowMillis && it.endTimeMillis > nowMillis
                }
                val nextPrograms = upcomingEpg.filter { it.startTimeMillis > nowMillis }

                LazyColumn(
                    contentPadding = PaddingValues(14.dp),
                    verticalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    item {
                        Text(
                            text = selectedChannel.name,
                            color = BrandConfig.ThemeColors.TextPrimary,
                            fontSize = 16.sp,
                            fontWeight = FontWeight.Bold
                        )
                    }

                    item {
                        if (currentProgram != null) {
                            Column(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .background(BrandConfig.ThemeColors.SurfaceElevated, RoundedCornerShape(10.dp))
                                    .padding(12.dp),
                                verticalArrangement = Arrangement.spacedBy(6.dp)
                            ) {
                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    horizontalArrangement = Arrangement.SpaceBetween
                                ) {
                                    Text(
                                        text = "ON NOW",
                                        color = BrandConfig.ThemeColors.Primary,
                                        fontSize = 10.sp,
                                        fontWeight = FontWeight.Bold
                                    )
                                    Text(
                                        text = formatEpgTimeRange(
                                            currentProgram.startTimeMillis,
                                            currentProgram.endTimeMillis
                                        ),
                                        color = BrandConfig.ThemeColors.Secondary,
                                        fontSize = 11.sp
                                    )
                                }
                                Text(
                                    text = currentProgram.title,
                                    color = BrandConfig.ThemeColors.TextPrimary,
                                    fontSize = 14.sp,
                                    fontWeight = FontWeight.SemiBold
                                )
                                EpgProgressBar(
                                    startTimeMillis = currentProgram.startTimeMillis,
                                    endTimeMillis = currentProgram.endTimeMillis,
                                    nowMillis = nowMillis
                                )
                                if (currentProgram.description.isNotBlank()) {
                                    Text(
                                        text = currentProgram.description,
                                        color = BrandConfig.ThemeColors.TextSecondary,
                                        fontSize = 12.sp,
                                        maxLines = 3,
                                        overflow = TextOverflow.Ellipsis
                                    )
                                }
                            }
                        } else {
                            Text(
                                text = "Program guide unavailable for this channel.",
                                color = BrandConfig.ThemeColors.TextSecondary,
                                fontSize = 12.sp
                            )
                        }
                    }

                    if (nextPrograms.isNotEmpty()) {
                        item {
                            Text(
                                text = "UP NEXT",
                                color = BrandConfig.ThemeColors.TextSecondary,
                                fontSize = 11.sp,
                                fontWeight = FontWeight.Bold
                            )
                        }
                        items(nextPrograms) { prog ->
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .background(BrandConfig.ThemeColors.Background, RoundedCornerShape(8.dp))
                                    .padding(horizontal = 10.dp, vertical = 8.dp),
                                horizontalArrangement = Arrangement.spacedBy(10.dp),
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Text(
                                    text = formatEpgTimeRange(prog.startTimeMillis, prog.endTimeMillis),
                                    color = BrandConfig.ThemeColors.Secondary,
                                    fontSize = 11.sp,
                                    fontWeight = FontWeight.SemiBold
                                )
                                Text(
                                    text = prog.title,
                                    color = BrandConfig.ThemeColors.TextPrimary,
                                    fontSize = 12.sp,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis,
                                    modifier = Modifier.weight(1f)
                                )
                            }
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun LivePreviewCard(
    channel: ChannelEntity?,
    playbackState: PlayerPlaybackState,
    streamInfo: VideoStreamInfo,
    resizeMode: PlayerResizeMode,
    exoPlayerManager: com.plextech.tvplayer.player.ExoPlayerManager,
    onExpandFullscreen: () -> Unit,
    modifier: Modifier = Modifier
) {
    var focused by remember { mutableStateOf(false) }

    Surface(
        onClick = { if (channel != null) onExpandFullscreen() },
        color = Color.Black,
        shape = RoundedCornerShape(14.dp),
        border = BorderStroke(
            width = if (focused) 2.dp else 1.dp,
            color = if (focused) BrandConfig.ThemeColors.FocusBorder else BrandConfig.ThemeColors.Divider
        ),
        modifier = modifier.onFocusChanged { focused = it.isFocused }
    ) {
        Box(modifier = Modifier.fillMaxSize()) {
            if (channel != null && channel.streamUrl.isNotBlank()) {
                ExoPlayerSurface(
                    player = exoPlayerManager.player,
                    resizeMode = resizeMode,
                    modifier = Modifier.fillMaxSize()
                )
                PlayerStatusBadgeOverlay(
                    playbackState = playbackState,
                    streamInfo = streamInfo,
                    onRetry = exoPlayerManager::retryCurrentStream
                )
                Surface(
                    color = Color.Black.copy(alpha = 0.65f),
                    shape = CircleShape,
                    modifier = Modifier
                        .align(Alignment.BottomEnd)
                        .padding(10.dp)
                ) {
                    Row(
                        modifier = Modifier.padding(horizontal = 10.dp, vertical = 5.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(4.dp)
                    ) {
                        Icon(
                            imageVector = Icons.Default.Fullscreen,
                            contentDescription = "Fullscreen",
                            tint = BrandConfig.ThemeColors.TextPrimary,
                            modifier = Modifier.size(16.dp)
                        )
                        Text(
                            text = "Fullscreen",
                            color = BrandConfig.ThemeColors.TextPrimary,
                            fontSize = 11.sp,
                            fontWeight = FontWeight.SemiBold
                        )
                    }
                }
            } else {
                Column(
                    modifier = Modifier.align(Alignment.Center),
                    horizontalAlignment = Alignment.CenterHorizontally,
                    verticalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    Icon(
                        imageVector = Icons.Default.LiveTv,
                        contentDescription = null,
                        tint = BrandConfig.ThemeColors.TextSecondary,
                        modifier = Modifier.size(34.dp)
                    )
                    Text(
                        text = "Live Preview Window",
                        color = BrandConfig.ThemeColors.TextSecondary,
                        fontSize = 12.sp
                    )
                }
            }
        }
    }
}

@Composable
private fun VodSeriesBrowserPane(
    isWide: Boolean,
    categories: List<CategoryEntity>,
    categoryCounts: Map<String, Int>,
    selectedCategoryId: String,
    unlockedCategoryIds: Set<String>,
    isPinEnabled: Boolean,
    items: List<ChannelEntity>,
    onSelectAllCategories: () -> Unit,
    onCategoryClicked: (CategoryEntity) -> Unit,
    onToggleCategoryLock: (CategoryEntity) -> Unit,
    onItemClick: (ChannelEntity) -> Unit,
    onToggleFavorite: (ChannelEntity) -> Unit
) {
    if (isWide) {
        Row(
            modifier = Modifier
                .fillMaxSize()
                .padding(12.dp),
            horizontalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            CategoryListPane(
                categories = categories,
                categoryCounts = categoryCounts,
                selectedCategoryId = selectedCategoryId,
                unlockedCategoryIds = unlockedCategoryIds,
                isPinEnabled = isPinEnabled,
                onSelectAll = onSelectAllCategories,
                onCategoryClicked = onCategoryClicked,
                onToggleCategoryLock = onToggleCategoryLock,
                modifier = Modifier
                    .weight(0.24f)
                    .fillMaxHeight()
            )

            VodGrid(
                items = items,
                onItemClick = onItemClick,
                onToggleFavorite = onToggleFavorite,
                modifier = Modifier
                    .weight(0.76f)
                    .fillMaxHeight()
            )
        }
    } else {
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(10.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            if (categories.isNotEmpty()) {
                CategoryChipRow(
                    categories = categories,
                    categoryCounts = categoryCounts,
                    selectedCategoryId = selectedCategoryId,
                    onSelectAll = onSelectAllCategories,
                    onCategoryClicked = onCategoryClicked
                )
            }
            VodGrid(
                items = items,
                onItemClick = onItemClick,
                onToggleFavorite = onToggleFavorite,
                modifier = Modifier
                    .weight(1f)
                    .fillMaxWidth()
            )
        }
    }
}

@Composable
private fun VodGrid(
    items: List<ChannelEntity>,
    onItemClick: (ChannelEntity) -> Unit,
    onToggleFavorite: (ChannelEntity) -> Unit,
    modifier: Modifier = Modifier
) {
    Surface(
        color = BrandConfig.ThemeColors.Surface,
        shape = RoundedCornerShape(14.dp),
        border = BorderStroke(1.dp, BrandConfig.ThemeColors.Divider),
        modifier = modifier
    ) {
        if (items.isEmpty()) {
            Box(modifier = Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                Text(
                    text = "No movies or series available in this category.",
                    color = BrandConfig.ThemeColors.TextSecondary,
                    fontSize = 14.sp
                )
            }
        } else {
            LazyVerticalGrid(
                columns = GridCells.Adaptive(minSize = 148.dp),
                contentPadding = PaddingValues(12.dp),
                verticalArrangement = Arrangement.spacedBy(12.dp),
                horizontalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                items(items, key = { it.id }) { media ->
                    VodPosterCard(
                        item = media,
                        onClick = { onItemClick(media) },
                        onToggleFavorite = { onToggleFavorite(media) }
                    )
                }
            }
        }
    }
}

@Composable
private fun VodPosterCard(
    item: ChannelEntity,
    onClick: () -> Unit,
    onToggleFavorite: () -> Unit
) {
    var focused by remember { mutableStateOf(false) }
    val scale by animateFloatAsState(if (focused) 1.03f else 1.0f, label = "vodScale")

    Surface(
        onClick = onClick,
        color = if (focused) BrandConfig.ThemeColors.FocusSurface else BrandConfig.ThemeColors.Background,
        shape = RoundedCornerShape(12.dp),
        border = BorderStroke(
            width = if (focused) 2.dp else 1.dp,
            color = if (focused) BrandConfig.ThemeColors.FocusBorder else BrandConfig.ThemeColors.Divider
        ),
        modifier = Modifier
            .fillMaxWidth()
            .graphicsLayer {
                scaleX = scale
                scaleY = scale
            }
            .onFocusChanged { focused = it.isFocused }
    ) {
        Column {
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .aspectRatio(2f / 3f)
                    .background(BrandConfig.ThemeColors.SurfaceElevated)
            ) {
                if (item.streamIcon.isNotBlank()) {
                    AsyncImage(
                        model = item.streamIcon,
                        contentDescription = item.name,
                        contentScale = ContentScale.Crop,
                        modifier = Modifier.fillMaxSize()
                    )
                } else {
                    Icon(
                        imageVector = if (item.type == CatalogType.SERIES) Icons.Default.VideoLibrary else Icons.Default.Movie,
                        contentDescription = null,
                        tint = BrandConfig.ThemeColors.TextSecondary,
                        modifier = Modifier
                            .size(36.dp)
                            .align(Alignment.Center)
                    )
                }

                if (item.containerExtension.isNotBlank()) {
                    Surface(
                        color = Color.Black.copy(alpha = 0.72f),
                        shape = RoundedCornerShape(4.dp),
                        modifier = Modifier
                            .align(Alignment.TopStart)
                            .padding(6.dp)
                    ) {
                        Text(
                            text = item.containerExtension.uppercase(),
                            color = BrandConfig.ThemeColors.Secondary,
                            fontSize = 10.sp,
                            fontWeight = FontWeight.Bold,
                            modifier = Modifier.padding(horizontal = 5.dp, vertical = 2.dp)
                        )
                    }
                }

                IconButton(
                    onClick = onToggleFavorite,
                    modifier = Modifier
                        .align(Alignment.TopEnd)
                        .padding(2.dp)
                        .size(30.dp)
                ) {
                    Icon(
                        imageVector = if (item.isFavorite) Icons.Default.Star else Icons.Default.StarBorder,
                        contentDescription = "Favorite",
                        tint = if (item.isFavorite) BrandConfig.ThemeColors.Warning else Color.White,
                        modifier = Modifier.size(18.dp)
                    )
                }
            }

            Text(
                text = item.name,
                color = BrandConfig.ThemeColors.TextPrimary,
                fontSize = 12.sp,
                fontWeight = FontWeight.SemiBold,
                maxLines = 2,
                overflow = TextOverflow.Ellipsis,
                modifier = Modifier.padding(horizontal = 8.dp, vertical = 8.dp)
            )
        }
    }
}
