package com.plextech.tvplayer.ui.components

import android.view.ViewGroup
import android.widget.FrameLayout
import androidx.annotation.OptIn
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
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
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.AspectRatio
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.ClosedCaption
import androidx.compose.material.icons.filled.ErrorOutline
import androidx.compose.material.icons.filled.FullscreenExit
import androidx.compose.material.icons.filled.LiveTv
import androidx.compose.material.icons.filled.Pause
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material.icons.filled.SkipNext
import androidx.compose.material.icons.filled.SkipPrevious
import androidx.compose.material.icons.filled.Star
import androidx.compose.material.icons.filled.StarBorder
import androidx.compose.material.icons.filled.Subtitles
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
import androidx.compose.ui.draw.clip
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.compose.ui.window.Dialog
import androidx.media3.common.util.UnstableApi
import androidx.media3.exoplayer.ExoPlayer
import androidx.media3.ui.PlayerView
import coil.compose.AsyncImage
import com.plextech.tvplayer.config.BrandConfig
import com.plextech.tvplayer.data.local.CatalogType
import com.plextech.tvplayer.data.local.ChannelEntity
import com.plextech.tvplayer.data.local.EpgProgramEntity
import com.plextech.tvplayer.player.PlayerPlaybackState
import com.plextech.tvplayer.player.PlayerResizeMode
import com.plextech.tvplayer.player.TrackOption
import com.plextech.tvplayer.player.VideoStreamInfo
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

@OptIn(UnstableApi::class)
@Composable
fun ExoPlayerSurface(
    player: ExoPlayer,
    resizeMode: PlayerResizeMode,
    modifier: Modifier = Modifier
) {
    AndroidView(
        factory = { context ->
            PlayerView(context).apply {
                useController = false
                setShowBuffering(PlayerView.SHOW_BUFFERING_NEVER)
                layoutParams = FrameLayout.LayoutParams(
                    ViewGroup.LayoutParams.MATCH_PARENT,
                    ViewGroup.LayoutParams.MATCH_PARENT
                )
                this.player = player
                this.resizeMode = resizeMode.media3Mode
            }
        },
        update = { playerView ->
            if (playerView.player !== player) {
                playerView.player = player
            }
            if (playerView.resizeMode != resizeMode.media3Mode) {
                playerView.resizeMode = resizeMode.media3Mode
            }
        },
        modifier = modifier
    )
}

@Composable
fun EpgProgressBar(
    startTimeMillis: Long,
    endTimeMillis: Long,
    nowMillis: Long,
    modifier: Modifier = Modifier
) {
    val duration = (endTimeMillis - startTimeMillis).coerceAtLeast(1L)
    val progress = ((nowMillis - startTimeMillis).toFloat() / duration.toFloat()).coerceIn(0f, 1f)

    Box(
        modifier = modifier
            .fillMaxWidth()
            .height(4.dp)
            .clip(RoundedCornerShape(2.dp))
            .background(BrandConfig.ThemeColors.Divider)
    ) {
        Box(
            modifier = Modifier
                .fillMaxWidth(progress)
                .fillMaxHeight()
                .background(BrandConfig.ThemeColors.Primary)
        )
    }
}

fun formatEpgTimeRange(startMillis: Long, endMillis: Long): String {
    if (startMillis <= 0L || endMillis <= startMillis) return ""
    val fmt = SimpleDateFormat("HH:mm", Locale.getDefault())
    return "${fmt.format(Date(startMillis))} - ${fmt.format(Date(endMillis))}"
}

@Composable
fun PlayerStatusBadgeOverlay(
    playbackState: PlayerPlaybackState,
    streamInfo: VideoStreamInfo,
    onRetry: () -> Unit,
    modifier: Modifier = Modifier
) {
    Box(modifier = modifier.fillMaxSize()) {
        // Top-right Resolution / Codec badge
        val badgeText = listOf(streamInfo.resolutionBadge, streamInfo.videoCodec)
            .filter { it.isNotBlank() }
            .joinToString(" • ")

        if (badgeText.isNotBlank()) {
            Surface(
                color = Color.Black.copy(alpha = 0.65f),
                shape = RoundedCornerShape(6.dp),
                border = BorderStroke(1.dp, BrandConfig.ThemeColors.Divider),
                modifier = Modifier
                    .align(Alignment.TopEnd)
                    .padding(10.dp)
            ) {
                Text(
                    text = badgeText,
                    color = BrandConfig.ThemeColors.Secondary,
                    fontSize = 11.sp,
                    fontWeight = FontWeight.Bold,
                    modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp)
                )
            }
        }

        when (playbackState) {
            PlayerPlaybackState.Buffering -> {
                CircularProgressIndicator(
                    color = BrandConfig.ThemeColors.Primary,
                    strokeWidth = 3.dp,
                    modifier = Modifier
                        .size(36.dp)
                        .align(Alignment.Center)
                )
            }
            is PlayerPlaybackState.Error -> {
                Surface(
                    color = Color.Black.copy(alpha = 0.82f),
                    shape = RoundedCornerShape(12.dp),
                    border = BorderStroke(1.dp, BrandConfig.ThemeColors.Error),
                    modifier = Modifier
                        .align(Alignment.Center)
                        .padding(16.dp)
                ) {
                    Column(
                        modifier = Modifier.padding(16.dp),
                        horizontalAlignment = Alignment.CenterHorizontally,
                        verticalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        Icon(
                            imageVector = Icons.Default.ErrorOutline,
                            contentDescription = null,
                            tint = BrandConfig.ThemeColors.Error,
                            modifier = Modifier.size(28.dp)
                        )
                        Text(
                            text = playbackState.message,
                            color = BrandConfig.ThemeColors.TextPrimary,
                            fontSize = 12.sp,
                            maxLines = 2,
                            overflow = TextOverflow.Ellipsis
                        )
                        OsdPillButton(
                            label = "Retry Stream",
                            icon = Icons.Default.Refresh,
                            onClick = onRetry
                        )
                    }
                }
            }
            else -> Unit
        }
    }
}

@Composable
fun TiviFullscreenOsdOverlay(
    visible: Boolean,
    channel: ChannelEntity,
    currentProgram: EpgProgramEntity?,
    nextProgram: EpgProgramEntity?,
    nowMillis: Long,
    isPaused: Boolean,
    streamInfo: VideoStreamInfo,
    resizeMode: PlayerResizeMode,
    onZapPrevious: () -> Unit,
    onZapNext: () -> Unit,
    onTogglePlayPause: () -> Unit,
    onOpenTracks: () -> Unit,
    onCycleResize: () -> Unit,
    onToggleFavorite: () -> Unit,
    onRetry: () -> Unit,
    onExitFullscreen: () -> Unit
) {
    AnimatedVisibility(
        visible = visible,
        enter = fadeIn(),
        exit = fadeOut()
    ) {
        Box(modifier = Modifier.fillMaxSize()) {
            // Top Gradient Bar
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .align(Alignment.TopCenter)
                    .background(
                        Brush.verticalGradient(
                            colors = listOf(Color.Black.copy(alpha = 0.85f), Color.Transparent)
                        )
                    )
                    .padding(horizontal = 24.dp, vertical = 18.dp),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    if (channel.type == CatalogType.LIVE) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(6.dp),
                            modifier = Modifier
                                .background(BrandConfig.ThemeColors.LiveBadge, RoundedCornerShape(6.dp))
                                .padding(horizontal = 8.dp, vertical = 4.dp)
                        ) {
                            Box(
                                modifier = Modifier
                                    .size(6.dp)
                                    .background(Color.White, CircleShape)
                            )
                            Text(
                                text = "LIVE",
                                color = Color.White,
                                fontSize = 11.sp,
                                fontWeight = FontWeight.Bold
                            )
                        }
                    }

                    val qualityText = listOf(streamInfo.resolutionBadge, streamInfo.videoCodec)
                        .filter { it.isNotBlank() }
                        .joinToString(" • ")
                    if (qualityText.isNotBlank()) {
                        Surface(
                            color = BrandConfig.ThemeColors.SurfaceElevated.copy(alpha = 0.85f),
                            shape = RoundedCornerShape(6.dp),
                            border = BorderStroke(1.dp, BrandConfig.ThemeColors.Divider)
                        ) {
                            Text(
                                text = qualityText,
                                color = BrandConfig.ThemeColors.Secondary,
                                fontSize = 11.sp,
                                fontWeight = FontWeight.Bold,
                                modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp)
                            )
                        }
                    }

                    Surface(
                        color = BrandConfig.ThemeColors.SurfaceElevated.copy(alpha = 0.85f),
                        shape = RoundedCornerShape(6.dp)
                    ) {
                        Text(
                            text = "Aspect: ${resizeMode.label}",
                            color = BrandConfig.ThemeColors.TextSecondary,
                            fontSize = 11.sp,
                            modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp)
                        )
                    }
                }

                OsdPillButton(
                    label = "Exit Fullscreen",
                    icon = Icons.Default.FullscreenExit,
                    onClick = onExitFullscreen
                )
            }

            // Bottom Translucent OSD Bar
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .align(Alignment.BottomCenter)
                    .background(
                        Brush.verticalGradient(
                            colors = listOf(Color.Transparent, Color.Black.copy(alpha = 0.92f))
                        )
                    )
                    .padding(horizontal = 24.dp, vertical = 20.dp),
                verticalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(16.dp)
                ) {
                    // Channel Logo
                    Box(
                        modifier = Modifier
                            .size(56.dp)
                            .clip(RoundedCornerShape(10.dp))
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
                                    .padding(4.dp)
                            )
                        } else {
                            Icon(
                                imageVector = Icons.Default.LiveTv,
                                contentDescription = null,
                                tint = BrandConfig.ThemeColors.Primary,
                                modifier = Modifier.size(28.dp)
                            )
                        }
                    }

                    // Channel Title & EPG Now/Next
                    Column(
                        modifier = Modifier.weight(1f),
                        verticalArrangement = Arrangement.spacedBy(4.dp)
                    ) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            if (channel.streamNum > 0) {
                                Text(
                                    text = "#${channel.streamNum}",
                                    color = BrandConfig.ThemeColors.Primary,
                                    fontSize = 15.sp,
                                    fontWeight = FontWeight.Bold
                                )
                            }
                            Text(
                                text = channel.name,
                                color = BrandConfig.ThemeColors.TextPrimary,
                                fontSize = 19.sp,
                                fontWeight = FontWeight.Bold,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                        }

                        if (currentProgram != null) {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Text(
                                    text = "Now: ${currentProgram.title}",
                                    color = BrandConfig.ThemeColors.TextPrimary,
                                    fontSize = 13.sp,
                                    fontWeight = FontWeight.Medium,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis,
                                    modifier = Modifier.weight(1f)
                                )
                                Spacer(modifier = Modifier.width(10.dp))
                                Text(
                                    text = formatEpgTimeRange(
                                        currentProgram.startTimeMillis,
                                        currentProgram.endTimeMillis
                                    ),
                                    color = BrandConfig.ThemeColors.Secondary,
                                    fontSize = 12.sp
                                )
                            }
                            EpgProgressBar(
                                startTimeMillis = currentProgram.startTimeMillis,
                                endTimeMillis = currentProgram.endTimeMillis,
                                nowMillis = nowMillis
                            )
                        } else {
                            Text(
                                text = "Now: ${channel.name}",
                                color = BrandConfig.ThemeColors.TextSecondary,
                                fontSize = 13.sp
                            )
                        }

                        if (nextProgram != null) {
                            Text(
                                text = "Next (${formatEpgTimeRange(nextProgram.startTimeMillis, nextProgram.endTimeMillis)}): ${nextProgram.title}",
                                color = BrandConfig.ThemeColors.TextSecondary,
                                fontSize = 12.sp,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                        }
                    }
                }

                // Quick OSD Control Strip
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    if (channel.type == CatalogType.LIVE) {
                        OsdPillButton(
                            label = "CH -",
                            icon = Icons.Default.SkipPrevious,
                            onClick = onZapPrevious
                        )
                        OsdPillButton(
                            label = "CH +",
                            icon = Icons.Default.SkipNext,
                            onClick = onZapNext
                        )
                    }

                    OsdPillButton(
                        label = if (isPaused) "Resume" else "Pause",
                        icon = if (isPaused) Icons.Default.PlayArrow else Icons.Default.Pause,
                        onClick = onTogglePlayPause
                    )

                    OsdPillButton(
                        label = "Audio / Subs",
                        icon = Icons.Default.Subtitles,
                        onClick = onOpenTracks
                    )

                    OsdPillButton(
                        label = resizeMode.label,
                        icon = Icons.Default.AspectRatio,
                        onClick = onCycleResize
                    )

                    OsdPillButton(
                        label = if (channel.isFavorite) "Favorited" else "Favorite",
                        icon = if (channel.isFavorite) Icons.Default.Star else Icons.Default.StarBorder,
                        tint = if (channel.isFavorite) BrandConfig.ThemeColors.Warning else BrandConfig.ThemeColors.TextPrimary,
                        onClick = onToggleFavorite
                    )

                    OsdPillButton(
                        label = "Reconnect",
                        icon = Icons.Default.Refresh,
                        onClick = onRetry
                    )
                }
            }
        }
    }
}

@Composable
private fun OsdPillButton(
    label: String,
    icon: ImageVector,
    tint: Color = BrandConfig.ThemeColors.TextPrimary,
    onClick: () -> Unit
) {
    var focused by remember { mutableStateOf(false) }
    Surface(
        onClick = onClick,
        color = if (focused) BrandConfig.ThemeColors.FocusSurface else BrandConfig.ThemeColors.Surface.copy(alpha = 0.88f),
        shape = RoundedCornerShape(8.dp),
        border = BorderStroke(
            width = if (focused) 2.dp else 1.dp,
            color = if (focused) BrandConfig.ThemeColors.FocusBorder else BrandConfig.ThemeColors.Divider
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
                tint = tint,
                modifier = Modifier.size(16.dp)
            )
            Text(
                text = label,
                color = BrandConfig.ThemeColors.TextPrimary,
                fontSize = 12.sp,
                fontWeight = FontWeight.Medium,
                maxLines = 1
            )
        }
    }
}

@Composable
fun TrackSelectorDialog(
    streamInfo: VideoStreamInfo,
    onSelectAudio: (TrackOption) -> Unit,
    onSelectSubtitle: (TrackOption?) -> Unit,
    onDismiss: () -> Unit
) {
    Dialog(onDismissRequest = onDismiss) {
        Surface(
            color = BrandConfig.ThemeColors.Surface,
            shape = RoundedCornerShape(16.dp),
            border = BorderStroke(1.dp, BrandConfig.ThemeColors.Divider),
            modifier = Modifier
                .fillMaxWidth()
                .heightIn(max = 460.dp)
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
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        Icon(
                            imageVector = Icons.Default.ClosedCaption,
                            contentDescription = null,
                            tint = BrandConfig.ThemeColors.Primary
                        )
                        Text(
                            text = "Audio & Subtitle Tracks",
                            color = BrandConfig.ThemeColors.TextPrimary,
                            fontSize = 17.sp,
                            fontWeight = FontWeight.Bold
                        )
                    }
                    OsdPillButton(
                        label = "Close",
                        icon = Icons.Default.Close,
                        onClick = onDismiss
                    )
                }

                HorizontalDivider(color = BrandConfig.ThemeColors.Divider)

                LazyColumn(
                    verticalArrangement = Arrangement.spacedBy(8.dp),
                    modifier = Modifier.weight(1f, fill = false)
                ) {
                    item {
                        Text(
                            text = "AUDIO TRACKS",
                            color = BrandConfig.ThemeColors.Secondary,
                            fontSize = 11.sp,
                            fontWeight = FontWeight.Bold
                        )
                    }

                    if (streamInfo.audioTracks.isEmpty()) {
                        item {
                            Text(
                                text = "Default audio stream active",
                                color = BrandConfig.ThemeColors.TextSecondary,
                                fontSize = 12.sp
                            )
                        }
                    } else {
                        items(streamInfo.audioTracks, key = { it.id }) { track ->
                            TrackOptionRow(
                                label = "${track.label} (${track.language})",
                                selected = track.isSelected,
                                onClick = {
                                    onSelectAudio(track)
                                    onDismiss()
                                }
                            )
                        }
                    }

                    item {
                        Spacer(modifier = Modifier.height(6.dp))
                        Text(
                            text = "SUBTITLES",
                            color = BrandConfig.ThemeColors.Secondary,
                            fontSize = 11.sp,
                            fontWeight = FontWeight.Bold
                        )
                    }

                    item {
                        TrackOptionRow(
                            label = "Off (Disabled)",
                            selected = streamInfo.subtitlesDisabled,
                            onClick = {
                                onSelectSubtitle(null)
                                onDismiss()
                            }
                        )
                    }

                    items(streamInfo.subtitleTracks, key = { it.id }) { track ->
                        TrackOptionRow(
                            label = "${track.label} (${track.language})",
                            selected = !streamInfo.subtitlesDisabled && track.isSelected,
                            onClick = {
                                onSelectSubtitle(track)
                                onDismiss()
                            }
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun TrackOptionRow(
    label: String,
    selected: Boolean,
    onClick: () -> Unit
) {
    var focused by remember { mutableStateOf(false) }
    Surface(
        onClick = onClick,
        color = when {
            focused -> BrandConfig.ThemeColors.FocusSurface
            selected -> BrandConfig.ThemeColors.Primary.copy(alpha = 0.18f)
            else -> BrandConfig.ThemeColors.Background
        },
        shape = RoundedCornerShape(10.dp),
        border = BorderStroke(
            width = if (focused || selected) 1.5.dp else 1.dp,
            color = when {
                focused -> BrandConfig.ThemeColors.FocusBorder
                selected -> BrandConfig.ThemeColors.Primary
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
                .padding(horizontal = 12.dp, vertical = 10.dp),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Text(
                text = label,
                color = BrandConfig.ThemeColors.TextPrimary,
                fontSize = 13.sp,
                fontWeight = if (selected) FontWeight.Bold else FontWeight.Normal
            )
            if (selected) {
                Icon(
                    imageVector = Icons.Default.Check,
                    contentDescription = "Selected",
                    tint = BrandConfig.ThemeColors.Primary,
                    modifier = Modifier.size(18.dp)
                )
            }
        }
    }
}
