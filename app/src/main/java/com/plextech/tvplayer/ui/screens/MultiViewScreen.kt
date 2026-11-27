package com.plextech.tvplayer.ui.screens

import androidx.activity.compose.BackHandler
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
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
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.automirrored.filled.VolumeOff
import androidx.compose.material.icons.automirrored.filled.VolumeUp
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.ErrorOutline
import androidx.compose.material.icons.filled.Fullscreen
import androidx.compose.material.icons.filled.GridView
import androidx.compose.material.icons.filled.LiveTv
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material.icons.filled.Search
import androidx.compose.material.icons.filled.ViewColumn
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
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
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Dialog
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import coil.compose.AsyncImage
import com.plextech.tvplayer.config.BrandConfig
import com.plextech.tvplayer.data.local.CatalogType
import com.plextech.tvplayer.data.local.CategoryEntity
import com.plextech.tvplayer.data.local.ChannelEntity
import com.plextech.tvplayer.data.model.PlaylistProfile
import com.plextech.tvplayer.data.repository.CatalogRepository
import com.plextech.tvplayer.player.MultiViewPaneState
import com.plextech.tvplayer.player.MultiViewPlayerPool
import com.plextech.tvplayer.player.PlayerPlaybackState
import com.plextech.tvplayer.player.PlayerResizeMode
import com.plextech.tvplayer.ui.components.ExoPlayerSurface
import com.plextech.tvplayer.util.ParentalControlManager

private val MULTI_VIEW_CYAN = Color(0xFF00E5FF)

@Composable
fun MultiViewScreen(
    playlistProfile: PlaylistProfile,
    catalogRepository: CatalogRepository,
    parentalControlManager: ParentalControlManager,
    unlockedCategoryIds: Set<String>,
    initialChannel: ChannelEntity?,
    onExpandFullscreen: (ChannelEntity) -> Unit,
    onBackToGuide: () -> Unit
) {
    val context = LocalContext.current
    val playerPool = remember(playlistProfile.slotNumber) {
        MultiViewPlayerPool(context)
    }

    LaunchedEffect(initialChannel?.id) {
        if (initialChannel != null && initialChannel.type == CatalogType.LIVE && initialChannel.streamUrl.isNotBlank()) {
            playerPool.assignChannel(0, initialChannel)
            playerPool.setFocusedPane(0)
        }
    }

    val lifecycleOwner = LocalLifecycleOwner.current
    DisposableEffect(lifecycleOwner, playerPool) {
        val observer = LifecycleEventObserver { _, event ->
            when (event) {
                Lifecycle.Event.ON_STOP -> playerPool.pauseAll()
                Lifecycle.Event.ON_START -> playerPool.resumeAssigned()
                else -> Unit
            }
        }
        lifecycleOwner.lifecycle.addObserver(observer)
        onDispose {
            lifecycleOwner.lifecycle.removeObserver(observer)
            playerPool.releaseAll()
        }
    }

    val layoutCount by playerPool.activeLayoutCount.collectAsStateWithLifecycle()
    val focusedPaneIndex by playerPool.focusedPaneIndex.collectAsStateWithLifecycle()
    val paneStates by playerPool.paneStates.collectAsStateWithLifecycle()

    val isPinEnabled by parentalControlManager.isPinEnabled.collectAsStateWithLifecycle()
    val liveCategories by catalogRepository
        .observeCategories(playlistProfile.slotNumber, CatalogType.LIVE)
        .collectAsStateWithLifecycle(initialValue = emptyList())
    val allLiveChannels by catalogRepository
        .observeChannels(playlistProfile.slotNumber, CatalogType.LIVE, CatalogRepository.ALL_CATEGORIES_ID)
        .collectAsStateWithLifecycle(initialValue = emptyList())
    val favorites by catalogRepository
        .observeFavorites(playlistProfile.slotNumber)
        .collectAsStateWithLifecycle(initialValue = emptyList())

    // Respect parental-locked categories in the channel picker unless already unlocked
    val hiddenLockedCategoryRawIds = remember(liveCategories, isPinEnabled, unlockedCategoryIds) {
        if (!isPinEnabled) emptySet()
        else liveCategories
            .filter { it.isLocked && it.id !in unlockedCategoryIds }
            .map { it.categoryId }
            .toSet()
    }
    val visibleCategories = remember(liveCategories, hiddenLockedCategoryRawIds) {
        liveCategories.filterNot { it.categoryId in hiddenLockedCategoryRawIds }
    }
    val visibleLiveChannels = remember(allLiveChannels, hiddenLockedCategoryRawIds) {
        allLiveChannels.filter { it.categoryId !in hiddenLockedCategoryRawIds && it.streamUrl.isNotBlank() }
    }
    val visibleFavorites = remember(favorites, hiddenLockedCategoryRawIds) {
        favorites.filter { it.type == CatalogType.LIVE && it.categoryId !in hiddenLockedCategoryRawIds && it.streamUrl.isNotBlank() }
    }

    var pickerTargetPane by remember { mutableStateOf<Int?>(null) }

    BackHandler(enabled = true) {
        if (pickerTargetPane != null) {
            pickerTargetPane = null
        } else {
            playerPool.releaseAll()
            onBackToGuide()
        }
    }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(BrandConfig.ThemeColors.Background)
    ) {
        // Multi-View Top Toolbar
        MultiViewTopBar(
            layoutCount = layoutCount,
            focusedPaneIndex = focusedPaneIndex,
            activeChannelName = paneStates.getOrNull(focusedPaneIndex)?.channel?.name,
            onSelectLayout = playerPool::setLayoutCount,
            onBack = {
                playerPool.releaseAll()
                onBackToGuide()
            }
        )

        // Video Panes Grid
        BoxWithConstraints(
            modifier = Modifier
                .weight(1f)
                .fillMaxWidth()
                .padding(8.dp)
        ) {
            val isWide = maxWidth >= 680.dp

            if (layoutCount == 2) {
                if (isWide) {
                    Row(
                        modifier = Modifier.fillMaxSize(),
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        for (idx in 0 until 2) {
                            MultiViewPaneCard(
                                paneState = paneStates[idx],
                                playerPool = playerPool,
                                isAudioFocused = focusedPaneIndex == idx,
                                onFocusAudio = { playerPool.setFocusedPane(idx) },
                                onClickPane = { pickerTargetPane = idx },
                                modifier = Modifier
                                    .weight(1f)
                                    .fillMaxHeight()
                            )
                        }
                    }
                } else {
                    Column(
                        modifier = Modifier.fillMaxSize(),
                        verticalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        for (idx in 0 until 2) {
                            MultiViewPaneCard(
                                paneState = paneStates[idx],
                                playerPool = playerPool,
                                isAudioFocused = focusedPaneIndex == idx,
                                onFocusAudio = { playerPool.setFocusedPane(idx) },
                                onClickPane = { pickerTargetPane = idx },
                                modifier = Modifier
                                    .weight(1f)
                                    .fillMaxWidth()
                            )
                        }
                    }
                }
            } else {
                // 2x2 Quad Grid
                Column(
                    modifier = Modifier.fillMaxSize(),
                    verticalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    Row(
                        modifier = Modifier
                            .weight(1f)
                            .fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        for (idx in 0 until 2) {
                            MultiViewPaneCard(
                                paneState = paneStates[idx],
                                playerPool = playerPool,
                                isAudioFocused = focusedPaneIndex == idx,
                                onFocusAudio = { playerPool.setFocusedPane(idx) },
                                onClickPane = { pickerTargetPane = idx },
                                modifier = Modifier
                                    .weight(1f)
                                    .fillMaxHeight()
                            )
                        }
                    }
                    Row(
                        modifier = Modifier
                            .weight(1f)
                            .fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        for (idx in 2 until 4) {
                            MultiViewPaneCard(
                                paneState = paneStates[idx],
                                playerPool = playerPool,
                                isAudioFocused = focusedPaneIndex == idx,
                                onFocusAudio = { playerPool.setFocusedPane(idx) },
                                onClickPane = { pickerTargetPane = idx },
                                modifier = Modifier
                                    .weight(1f)
                                    .fillMaxHeight()
                            )
                        }
                    }
                }
            }
        }
    }

    pickerTargetPane?.let { targetIndex ->
        val currentChannel = paneStates.getOrNull(targetIndex)?.channel
        MultiViewChannelPickerDialog(
            paneNumber = targetIndex + 1,
            currentChannel = currentChannel,
            categories = visibleCategories,
            liveChannels = visibleLiveChannels,
            favoriteChannels = visibleFavorites,
            onAssignChannel = { channel ->
                playerPool.assignChannel(targetIndex, channel)
                playerPool.setFocusedPane(targetIndex)
                pickerTargetPane = null
            },
            onExpandFullscreen = { channel ->
                pickerTargetPane = null
                playerPool.releaseAll()
                onExpandFullscreen(channel)
            },
            onRetryPane = {
                playerPool.retryPane(targetIndex)
                pickerTargetPane = null
            },
            onClearPane = {
                playerPool.clearPane(targetIndex)
                pickerTargetPane = null
            },
            onDismiss = { pickerTargetPane = null }
        )
    }
}

@Composable
private fun MultiViewTopBar(
    layoutCount: Int,
    focusedPaneIndex: Int,
    activeChannelName: String?,
    onSelectLayout: (Int) -> Unit,
    onBack: () -> Unit
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .background(BrandConfig.ThemeColors.Surface)
            .padding(horizontal = 14.dp, vertical = 10.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.SpaceBetween
    ) {
        Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            MultiViewBarButton(
                label = "Guide",
                icon = Icons.AutoMirrored.Filled.ArrowBack,
                selected = false,
                onClick = onBack
            )
            Text(
                text = "Multi-View",
                color = BrandConfig.ThemeColors.TextPrimary,
                fontSize = 17.sp,
                fontWeight = FontWeight.Bold
            )
            Surface(
                color = MULTI_VIEW_CYAN.copy(alpha = 0.14f),
                shape = RoundedCornerShape(6.dp),
                border = BorderStroke(1.dp, MULTI_VIEW_CYAN.copy(alpha = 0.45f))
            ) {
                Row(
                    modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(5.dp)
                ) {
                    Icon(
                        imageVector = Icons.AutoMirrored.Filled.VolumeUp,
                        contentDescription = null,
                        tint = MULTI_VIEW_CYAN,
                        modifier = Modifier.size(14.dp)
                    )
                    Text(
                        text = if (!activeChannelName.isNullOrBlank()) {
                            "Pane ${focusedPaneIndex + 1}: $activeChannelName"
                        } else {
                            "Audio: Pane ${focusedPaneIndex + 1}"
                        },
                        color = BrandConfig.ThemeColors.TextPrimary,
                        fontSize = 11.sp,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }
            }
        }

        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            MultiViewBarButton(
                label = "2 Screens",
                icon = Icons.Default.ViewColumn,
                selected = layoutCount == 2,
                onClick = { onSelectLayout(2) }
            )
            MultiViewBarButton(
                label = "4 Screens",
                icon = Icons.Default.GridView,
                selected = layoutCount == 4,
                onClick = { onSelectLayout(4) }
            )
        }
    }
}

@Composable
private fun MultiViewBarButton(
    label: String,
    icon: ImageVector,
    selected: Boolean,
    onClick: () -> Unit
) {
    var focused by remember { mutableStateOf(false) }
    Surface(
        onClick = onClick,
        color = when {
            focused -> BrandConfig.ThemeColors.FocusSurface
            selected -> BrandConfig.ThemeColors.Primary.copy(alpha = 0.22f)
            else -> BrandConfig.ThemeColors.SurfaceElevated
        },
        shape = RoundedCornerShape(8.dp),
        border = BorderStroke(
            width = if (focused || selected) 1.5.dp else 1.dp,
            color = when {
                focused -> MULTI_VIEW_CYAN
                selected -> BrandConfig.ThemeColors.Primary
                else -> BrandConfig.ThemeColors.Divider
            }
        ),
        modifier = Modifier.onFocusChanged { focused = it.isFocused }
    ) {
        Row(
            modifier = Modifier.padding(horizontal = 10.dp, vertical = 7.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(5.dp)
        ) {
            Icon(
                imageVector = icon,
                contentDescription = label,
                tint = if (selected || focused) MULTI_VIEW_CYAN else BrandConfig.ThemeColors.TextPrimary,
                modifier = Modifier.size(16.dp)
            )
            Text(
                text = label,
                color = BrandConfig.ThemeColors.TextPrimary,
                fontSize = 12.sp,
                fontWeight = if (selected) FontWeight.Bold else FontWeight.Medium
            )
        }
    }
}

@Composable
private fun MultiViewPaneCard(
    paneState: MultiViewPaneState,
    playerPool: MultiViewPlayerPool,
    isAudioFocused: Boolean,
    onFocusAudio: () -> Unit,
    onClickPane: () -> Unit,
    modifier: Modifier = Modifier
) {
    var focused by remember { mutableStateOf(false) }
    val scale by animateFloatAsState(if (focused) 1.01f else 1.0f, label = "mvPaneScale")

    val borderColor = when {
        focused || isAudioFocused -> MULTI_VIEW_CYAN
        else -> BrandConfig.ThemeColors.Divider
    }
    val borderWidth = if (focused || isAudioFocused) 3.dp else 1.dp

    Surface(
        onClick = onClickPane,
        color = Color.Black,
        shape = RoundedCornerShape(12.dp),
        border = BorderStroke(borderWidth, borderColor),
        modifier = modifier
            .graphicsLayer {
                scaleX = scale
                scaleY = scale
            }
            .onFocusChanged {
                focused = it.isFocused
                if (it.isFocused) {
                    onFocusAudio()
                }
            }
    ) {
        Box(modifier = Modifier.fillMaxSize()) {
            val player = playerPool.getPlayer(paneState.paneIndex)
            val channel = paneState.channel

            if (channel != null && player != null) {
                ExoPlayerSurface(
                    player = player,
                    resizeMode = PlayerResizeMode.FIT,
                    modifier = Modifier.fillMaxSize()
                )

                when (paneState.playbackState) {
                    PlayerPlaybackState.Buffering -> {
                        CircularProgressIndicator(
                            color = MULTI_VIEW_CYAN,
                            strokeWidth = 2.5.dp,
                            modifier = Modifier
                                .size(28.dp)
                                .align(Alignment.Center)
                        )
                    }
                    is PlayerPlaybackState.Error -> {
                        Surface(
                            color = Color.Black.copy(alpha = 0.78f),
                            shape = RoundedCornerShape(8.dp),
                            modifier = Modifier.align(Alignment.Center)
                        ) {
                            Row(
                                modifier = Modifier.padding(horizontal = 10.dp, vertical = 6.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(6.dp)
                            ) {
                                Icon(
                                    imageVector = Icons.Default.ErrorOutline,
                                    contentDescription = null,
                                    tint = BrandConfig.ThemeColors.Error,
                                    modifier = Modifier.size(16.dp)
                                )
                                Text(
                                    text = "Stream Error • Press OK",
                                    color = BrandConfig.ThemeColors.TextPrimary,
                                    fontSize = 11.sp
                                )
                            }
                        }
                    }
                    else -> Unit
                }

                // Bottom-left channel & audio indicator
                Surface(
                    color = Color.Black.copy(alpha = 0.7f),
                    shape = RoundedCornerShape(8.dp),
                    modifier = Modifier
                        .align(Alignment.BottomStart)
                        .padding(8.dp)
                ) {
                    Row(
                        modifier = Modifier.padding(horizontal = 8.dp, vertical = 5.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        Icon(
                            imageVector = if (isAudioFocused) {
                                Icons.AutoMirrored.Filled.VolumeUp
                            } else {
                                Icons.AutoMirrored.Filled.VolumeOff
                            },
                            contentDescription = null,
                            tint = if (isAudioFocused) MULTI_VIEW_CYAN else BrandConfig.ThemeColors.TextSecondary,
                            modifier = Modifier.size(14.dp)
                        )
                        Text(
                            text = "P${paneState.paneIndex + 1} • ${channel.name}",
                            color = BrandConfig.ThemeColors.TextPrimary,
                            fontSize = 11.sp,
                            fontWeight = FontWeight.SemiBold,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                }
            } else {
                // Empty Slot Placeholder
                Column(
                    modifier = Modifier
                        .align(Alignment.Center)
                        .padding(12.dp),
                    horizontalAlignment = Alignment.CenterHorizontally,
                    verticalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    Icon(
                        imageVector = Icons.Default.Add,
                        contentDescription = null,
                        tint = if (focused || isAudioFocused) MULTI_VIEW_CYAN else BrandConfig.ThemeColors.TextSecondary,
                        modifier = Modifier.size(32.dp)
                    )
                    Text(
                        text = "Pane ${paneState.paneIndex + 1} • Select Channel",
                        color = BrandConfig.ThemeColors.TextSecondary,
                        fontSize = 12.sp,
                        fontWeight = FontWeight.Medium
                    )
                }
            }
        }
    }
}

@Composable
private fun MultiViewChannelPickerDialog(
    paneNumber: Int,
    currentChannel: ChannelEntity?,
    categories: List<CategoryEntity>,
    liveChannels: List<ChannelEntity>,
    favoriteChannels: List<ChannelEntity>,
    onAssignChannel: (ChannelEntity) -> Unit,
    onExpandFullscreen: (ChannelEntity) -> Unit,
    onRetryPane: () -> Unit,
    onClearPane: () -> Unit,
    onDismiss: () -> Unit
) {
    var selectedFilter by remember { mutableStateOf(PICKER_ALL) }
    var searchQuery by remember { mutableStateOf("") }

    val filteredChannels = remember(selectedFilter, searchQuery, liveChannels, favoriteChannels) {
        val base = when (selectedFilter) {
            PICKER_FAVORITES -> favoriteChannels
            PICKER_ALL -> liveChannels
            else -> liveChannels.filter { it.categoryId == selectedFilter }
        }
        if (searchQuery.isBlank()) base
        else base.filter { it.name.contains(searchQuery.trim(), ignoreCase = true) }
    }

    Dialog(onDismissRequest = onDismiss) {
        Surface(
            color = BrandConfig.ThemeColors.Surface,
            shape = RoundedCornerShape(16.dp),
            border = BorderStroke(1.dp, BrandConfig.ThemeColors.Divider),
            modifier = Modifier
                .fillMaxWidth()
                .heightIn(max = 540.dp)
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
                        text = "Pane $paneNumber • Select Live Channel",
                        color = BrandConfig.ThemeColors.TextPrimary,
                        fontSize = 17.sp,
                        fontWeight = FontWeight.Bold
                    )
                    MultiViewBarButton(
                        label = "Close",
                        icon = Icons.Default.Close,
                        selected = false,
                        onClick = onDismiss
                    )
                }

                if (currentChannel != null) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        MultiViewBarButton(
                            label = "Fullscreen",
                            icon = Icons.Default.Fullscreen,
                            selected = true,
                            onClick = { onExpandFullscreen(currentChannel) }
                        )
                        MultiViewBarButton(
                            label = "Retry",
                            icon = Icons.Default.Refresh,
                            selected = false,
                            onClick = onRetryPane
                        )
                        MultiViewBarButton(
                            label = "Clear Pane",
                            icon = Icons.Default.Delete,
                            selected = false,
                            onClick = onClearPane
                        )
                    }
                }

                OutlinedTextField(
                    value = searchQuery,
                    onValueChange = { searchQuery = it },
                    singleLine = true,
                    leadingIcon = {
                        Icon(
                            imageVector = Icons.Default.Search,
                            contentDescription = null,
                            tint = BrandConfig.ThemeColors.Primary
                        )
                    },
                    placeholder = {
                        Text("Filter channels...", color = BrandConfig.ThemeColors.TextSecondary, fontSize = 12.sp)
                    },
                    colors = OutlinedTextFieldDefaults.colors(
                        focusedTextColor = BrandConfig.ThemeColors.TextPrimary,
                        unfocusedTextColor = BrandConfig.ThemeColors.TextPrimary,
                        focusedContainerColor = BrandConfig.ThemeColors.Background,
                        unfocusedContainerColor = BrandConfig.ThemeColors.Background,
                        focusedBorderColor = MULTI_VIEW_CYAN,
                        unfocusedBorderColor = BrandConfig.ThemeColors.Divider
                    ),
                    shape = RoundedCornerShape(10.dp),
                    modifier = Modifier.fillMaxWidth()
                )

                // Category & Favorites filter chips
                LazyRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    item(key = PICKER_ALL) {
                        PickerFilterChip(
                            label = "All (${liveChannels.size})",
                            selected = selectedFilter == PICKER_ALL,
                            onClick = { selectedFilter = PICKER_ALL }
                        )
                    }
                    item(key = PICKER_FAVORITES) {
                        PickerFilterChip(
                            label = "Favorites (${favoriteChannels.size})",
                            selected = selectedFilter == PICKER_FAVORITES,
                            onClick = { selectedFilter = PICKER_FAVORITES }
                        )
                    }
                    items(categories, key = { it.id }) { cat ->
                        PickerFilterChip(
                            label = cat.categoryName,
                            selected = selectedFilter == cat.categoryId,
                            onClick = { selectedFilter = cat.categoryId }
                        )
                    }
                }

                HorizontalDivider(color = BrandConfig.ThemeColors.Divider)

                LazyColumn(
                    verticalArrangement = Arrangement.spacedBy(6.dp),
                    contentPadding = PaddingValues(vertical = 4.dp),
                    modifier = Modifier.weight(1f, fill = false)
                ) {
                    if (filteredChannels.isEmpty()) {
                        item {
                            Text(
                                text = "No matching live channels found.",
                                color = BrandConfig.ThemeColors.TextSecondary,
                                fontSize = 13.sp,
                                modifier = Modifier.padding(12.dp)
                            )
                        }
                    } else {
                        items(filteredChannels, key = { it.id }) { channel ->
                            PickerChannelRow(
                                channel = channel,
                                isSelected = currentChannel?.id == channel.id,
                                onClick = { onAssignChannel(channel) }
                            )
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun PickerFilterChip(
    label: String,
    selected: Boolean,
    onClick: () -> Unit
) {
    var focused by remember { mutableStateOf(false) }
    Surface(
        onClick = onClick,
        color = when {
            focused -> BrandConfig.ThemeColors.FocusSurface
            selected -> BrandConfig.ThemeColors.Primary.copy(alpha = 0.25f)
            else -> BrandConfig.ThemeColors.Background
        },
        shape = RoundedCornerShape(8.dp),
        border = BorderStroke(
            width = if (focused || selected) 1.5.dp else 1.dp,
            color = when {
                focused -> MULTI_VIEW_CYAN
                selected -> BrandConfig.ThemeColors.Primary
                else -> BrandConfig.ThemeColors.Divider
            }
        ),
        modifier = Modifier.onFocusChanged { focused = it.isFocused }
    ) {
        Text(
            text = label,
            color = BrandConfig.ThemeColors.TextPrimary,
            fontSize = 11.sp,
            fontWeight = if (selected) FontWeight.Bold else FontWeight.Medium,
            modifier = Modifier.padding(horizontal = 10.dp, vertical = 6.dp)
        )
    }
}

@Composable
private fun PickerChannelRow(
    channel: ChannelEntity,
    isSelected: Boolean,
    onClick: () -> Unit
) {
    var focused by remember { mutableStateOf(false) }
    Surface(
        onClick = onClick,
        color = when {
            focused -> BrandConfig.ThemeColors.FocusSurface
            isSelected -> BrandConfig.ThemeColors.SurfaceElevated
            else -> BrandConfig.ThemeColors.Background
        },
        shape = RoundedCornerShape(10.dp),
        border = BorderStroke(
            width = if (focused || isSelected) 1.5.dp else 1.dp,
            color = when {
                focused -> MULTI_VIEW_CYAN
                isSelected -> BrandConfig.ThemeColors.Primary
                else -> BrandConfig.ThemeColors.Divider
            }
        ),
        modifier = Modifier
            .fillMaxWidth()
            .onFocusChanged { focused = it.isFocused }
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 10.dp, vertical = 8.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            Box(
                modifier = Modifier
                    .size(34.dp)
                    .clip(RoundedCornerShape(6.dp))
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
                            .padding(2.dp)
                    )
                } else {
                    Icon(
                        imageVector = Icons.Default.LiveTv,
                        contentDescription = null,
                        tint = BrandConfig.ThemeColors.TextSecondary,
                        modifier = Modifier.size(16.dp)
                    )
                }
            }

            Text(
                text = if (channel.streamNum > 0) "${channel.streamNum}. ${channel.name}" else channel.name,
                color = BrandConfig.ThemeColors.TextPrimary,
                fontSize = 13.sp,
                fontWeight = if (isSelected) FontWeight.Bold else FontWeight.Medium,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
                modifier = Modifier.weight(1f)
            )
        }
    }
}

private const val PICKER_ALL = "__ALL__"
private const val PICKER_FAVORITES = "__FAV__"
