package com.plextech.tvplayer.player

import android.content.Context
import androidx.annotation.OptIn
import androidx.media3.common.C
import androidx.media3.common.MediaItem
import androidx.media3.common.PlaybackException
import androidx.media3.common.Player
import androidx.media3.common.TrackGroup
import androidx.media3.common.TrackSelectionOverride
import androidx.media3.common.Tracks
import androidx.media3.common.VideoSize
import androidx.media3.common.util.UnstableApi
import androidx.media3.datasource.DefaultDataSource
import androidx.media3.datasource.DefaultHttpDataSource
import androidx.media3.exoplayer.DefaultLoadControl
import androidx.media3.exoplayer.ExoPlayer
import androidx.media3.exoplayer.source.DefaultMediaSourceFactory
import androidx.media3.ui.AspectRatioFrameLayout
import com.plextech.tvplayer.config.BrandConfig
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

enum class PlayerResizeMode(val label: String, val media3Mode: Int) {
    FIT("Fit", AspectRatioFrameLayout.RESIZE_MODE_FIT),
    FILL("Fill", AspectRatioFrameLayout.RESIZE_MODE_FILL),
    ZOOM("Zoom", AspectRatioFrameLayout.RESIZE_MODE_ZOOM);

    fun next(): PlayerResizeMode = when (this) {
        FIT -> FILL
        FILL -> ZOOM
        ZOOM -> FIT
    }
}

sealed interface PlayerPlaybackState {
    data object Idle : PlayerPlaybackState
    data object Buffering : PlayerPlaybackState
    data object Playing : PlayerPlaybackState
    data class Error(val message: String, val retryAttempt: Int) : PlayerPlaybackState
}

data class TrackOption(
    val id: String,
    val label: String,
    val language: String,
    val mediaTrackGroup: TrackGroup,
    val trackIndex: Int,
    val isSelected: Boolean
)

data class VideoStreamInfo(
    val width: Int = 0,
    val height: Int = 0,
    val resolutionBadge: String = "",
    val videoCodec: String = "",
    val audioTracks: List<TrackOption> = emptyList(),
    val subtitleTracks: List<TrackOption> = emptyList(),
    val subtitlesDisabled: Boolean = true
)

/**
 * Lifecycle-aware Media3 ExoPlayer manager configured for IPTV live streams
 * (HLS `.m3u8`, MPEG-TS `.ts`, DASH `.mpd`, RTSP) with fast live-edge buffering,
 * automatic reconnect on transient network errors, track switching, and resize modes.
 */
@OptIn(UnstableApi::class)
class ExoPlayerManager(context: Context) {

    private val appContext = context.applicationContext
    private val scope = CoroutineScope(Dispatchers.Main.immediate + SupervisorJob())
    private var reconnectJob: Job? = null
    private var currentStreamUrl: String = ""
    private var autoRetryCount: Int = 0
    private var isReleased: Boolean = false

    private val httpDataSourceFactory = DefaultHttpDataSource.Factory()
        .setUserAgent(BrandConfig.APP_NAME)
        .setAllowCrossProtocolRedirects(true)
        .setConnectTimeoutMs(CONNECT_TIMEOUT_MS)
        .setReadTimeoutMs(READ_TIMEOUT_MS)

    private val dataSourceFactory = DefaultDataSource.Factory(appContext, httpDataSourceFactory)

    private val loadControl = DefaultLoadControl.Builder()
        .setBufferDurationsMs(
            MIN_BUFFER_MS,
            MAX_BUFFER_MS,
            BUFFER_FOR_PLAYBACK_MS,
            BUFFER_FOR_REBUFFER_MS
        )
        .setPrioritizeTimeOverSizeThresholds(true)
        .build()

    val player: ExoPlayer = ExoPlayer.Builder(appContext)
        .setMediaSourceFactory(DefaultMediaSourceFactory(dataSourceFactory))
        .setLoadControl(loadControl)
        .build()

    private val _playbackState = MutableStateFlow<PlayerPlaybackState>(PlayerPlaybackState.Idle)
    val playbackState: StateFlow<PlayerPlaybackState> = _playbackState.asStateFlow()

    private val _videoStreamInfo = MutableStateFlow(VideoStreamInfo())
    val videoStreamInfo: StateFlow<VideoStreamInfo> = _videoStreamInfo.asStateFlow()

    private val _resizeMode = MutableStateFlow(PlayerResizeMode.FIT)
    val resizeMode: StateFlow<PlayerResizeMode> = _resizeMode.asStateFlow()

    private val _isPaused = MutableStateFlow(false)
    val isPaused: StateFlow<Boolean> = _isPaused.asStateFlow()

    private val playerListener = object : Player.Listener {
        override fun onPlaybackStateChanged(playbackState: Int) {
            when (playbackState) {
                Player.STATE_IDLE -> {
                    if (_playbackState.value !is PlayerPlaybackState.Error) {
                        _playbackState.value = PlayerPlaybackState.Idle
                    }
                }
                Player.STATE_BUFFERING -> {
                    _playbackState.value = PlayerPlaybackState.Buffering
                }
                Player.STATE_READY -> {
                    autoRetryCount = 0
                    reconnectJob?.cancel()
                    _playbackState.value = PlayerPlaybackState.Playing
                }
                Player.STATE_ENDED -> {
                    // Live streams occasionally signal EOS on transient disconnects; attempt reconnect
                    if (currentStreamUrl.isNotBlank() && autoRetryCount < MAX_AUTO_RETRIES) {
                        scheduleReconnect("Stream ended unexpectedly")
                    } else {
                        _playbackState.value = PlayerPlaybackState.Idle
                    }
                }
            }
        }

        override fun onIsPlayingChanged(isPlaying: Boolean) {
            _isPaused.value = !player.playWhenReady
        }

        override fun onVideoSizeChanged(videoSize: VideoSize) {
            if (videoSize.width > 0 && videoSize.height > 0) {
                _videoStreamInfo.update { info ->
                    info.copy(
                        width = videoSize.width,
                        height = videoSize.height,
                        resolutionBadge = formatResolutionBadge(videoSize.width, videoSize.height)
                    )
                }
            }
        }

        override fun onTracksChanged(tracks: Tracks) {
            parseTracks(tracks)
        }

        override fun onPlayerError(error: PlaybackException) {
            val reason = error.localizedMessage ?: error.errorCodeName
            if (currentStreamUrl.isNotBlank() && autoRetryCount < MAX_AUTO_RETRIES) {
                scheduleReconnect(reason)
            } else {
                _playbackState.value = PlayerPlaybackState.Error(
                    message = "Playback failed: $reason",
                    retryAttempt = autoRetryCount
                )
            }
        }
    }

    init {
        player.addListener(playerListener)
        player.playWhenReady = true
    }

    fun playStream(url: String, forceRestart: Boolean = false) {
        if (isReleased) return
        val cleanUrl = url.trim()
        if (cleanUrl.isBlank()) {
            _playbackState.value = PlayerPlaybackState.Error("Empty stream URL", 0)
            return
        }

        if (!forceRestart &&
            cleanUrl == currentStreamUrl &&
            _playbackState.value !is PlayerPlaybackState.Error
        ) {
            if (!player.playWhenReady) {
                player.playWhenReady = true
                _isPaused.value = false
            }
            return
        }

        reconnectJob?.cancel()
        autoRetryCount = 0
        currentStreamUrl = cleanUrl
        _videoStreamInfo.value = VideoStreamInfo()
        _playbackState.value = PlayerPlaybackState.Buffering
        _isPaused.value = false

        player.setMediaItem(MediaItem.fromUri(cleanUrl))
        player.prepare()
        player.playWhenReady = true
    }

    fun retryCurrentStream() {
        if (currentStreamUrl.isNotBlank()) {
            playStream(currentStreamUrl, forceRestart = true)
        }
    }

    fun togglePlayPause() {
        if (isReleased) return
        val next = !player.playWhenReady
        player.playWhenReady = next
        _isPaused.value = !next
    }

    fun pause() {
        if (isReleased) return
        player.playWhenReady = false
        _isPaused.value = true
    }

    fun resume() {
        if (isReleased || currentStreamUrl.isBlank()) return
        player.playWhenReady = true
        _isPaused.value = false
    }

    fun stop() {
        if (isReleased) return
        reconnectJob?.cancel()
        currentStreamUrl = ""
        player.stop()
        player.clearMediaItems()
        _playbackState.value = PlayerPlaybackState.Idle
        _videoStreamInfo.value = VideoStreamInfo()
    }

    fun cycleResizeMode(): PlayerResizeMode {
        val next = _resizeMode.value.next()
        _resizeMode.value = next
        return next
    }

    fun selectAudioTrack(option: TrackOption) {
        if (isReleased) return
        val updated = player.trackSelectionParameters
            .buildUpon()
            .setTrackTypeDisabled(C.TRACK_TYPE_AUDIO, false)
            .setOverrideForType(
                TrackSelectionOverride(option.mediaTrackGroup, option.trackIndex)
            )
            .build()
        player.trackSelectionParameters = updated
    }

    fun selectSubtitleTrack(option: TrackOption?) {
        if (isReleased) return
        val builder = player.trackSelectionParameters.buildUpon()
        if (option == null) {
            builder.setTrackTypeDisabled(C.TRACK_TYPE_TEXT, true)
                .clearOverridesOfType(C.TRACK_TYPE_TEXT)
        } else {
            builder.setTrackTypeDisabled(C.TRACK_TYPE_TEXT, false)
                .setOverrideForType(
                    TrackSelectionOverride(option.mediaTrackGroup, option.trackIndex)
                )
        }
        player.trackSelectionParameters = builder.build()
    }

    fun release() {
        if (isReleased) return
        isReleased = true
        reconnectJob?.cancel()
        scope.cancel()
        player.removeListener(playerListener)
        player.release()
    }

    private fun scheduleReconnect(reason: String) {
        reconnectJob?.cancel()
        autoRetryCount += 1
        val attempt = autoRetryCount
        val backoffMs = RETRY_BASE_DELAY_MS * attempt
        _playbackState.value = PlayerPlaybackState.Buffering

        reconnectJob = scope.launch {
            delay(backoffMs)
            if (!isReleased && currentStreamUrl.isNotBlank()) {
                player.setMediaItem(MediaItem.fromUri(currentStreamUrl))
                player.prepare()
                player.playWhenReady = true
            }
        }
    }

    private fun parseTracks(tracks: Tracks) {
        val audioList = mutableListOf<TrackOption>()
        val subtitleList = mutableListOf<TrackOption>()
        var detectedCodec = _videoStreamInfo.value.videoCodec
        var width = _videoStreamInfo.value.width
        var height = _videoStreamInfo.value.height

        for (group in tracks.groups) {
            val mediaGroup = group.mediaTrackGroup
            when (group.type) {
                C.TRACK_TYPE_VIDEO -> {
                    for (i in 0 until mediaGroup.length) {
                        if (group.isTrackSelected(i)) {
                            val fmt = mediaGroup.getFormat(i)
                            if (fmt.width > 0 && fmt.height > 0) {
                                width = fmt.width
                                height = fmt.height
                            }
                            detectedCodec = mapVideoCodec(fmt.sampleMimeType)
                            break
                        }
                    }
                }

                C.TRACK_TYPE_AUDIO -> {
                    for (i in 0 until mediaGroup.length) {
                        val fmt = mediaGroup.getFormat(i)
                        val lang = fmt.language?.uppercase()?.takeIf { it.isNotBlank() && it != "UND" } ?: "Track ${audioList.size + 1}"
                        val label = fmt.label?.takeIf { it.isNotBlank() } ?: lang
                        audioList.add(
                            TrackOption(
                                id = "aud_${audioList.size}_$i",
                                label = label,
                                language = lang,
                                mediaTrackGroup = mediaGroup,
                                trackIndex = i,
                                isSelected = group.isTrackSelected(i)
                            )
                        )
                    }
                }

                C.TRACK_TYPE_TEXT -> {
                    for (i in 0 until mediaGroup.length) {
                        val fmt = mediaGroup.getFormat(i)
                        val lang = fmt.language?.uppercase()?.takeIf { it.isNotBlank() && it != "UND" } ?: "Sub ${subtitleList.size + 1}"
                        val label = fmt.label?.takeIf { it.isNotBlank() } ?: lang
                        subtitleList.add(
                            TrackOption(
                                id = "sub_${subtitleList.size}_$i",
                                label = label,
                                language = lang,
                                mediaTrackGroup = mediaGroup,
                                trackIndex = i,
                                isSelected = group.isTrackSelected(i)
                            )
                        )
                    }
                }
            }
        }

        val subtitlesDisabled = player.trackSelectionParameters.disabledTrackTypes.contains(C.TRACK_TYPE_TEXT) ||
            subtitleList.none { it.isSelected }

        _videoStreamInfo.value = VideoStreamInfo(
            width = width,
            height = height,
            resolutionBadge = if (width > 0 && height > 0) formatResolutionBadge(width, height) else "",
            videoCodec = detectedCodec,
            audioTracks = audioList,
            subtitleTracks = subtitleList,
            subtitlesDisabled = subtitlesDisabled
        )
    }

    private fun formatResolutionBadge(width: Int, height: Int): String = when {
        height >= 2160 || width >= 3840 -> "4K"
        height >= 1440 -> "QHD"
        height >= 1080 -> "1080p"
        height >= 720 -> "720p"
        else -> "SD"
    }

    private fun mapVideoCodec(mimeType: String?): String = when (mimeType?.lowercase()) {
        "video/hevc", "video/h265" -> "HEVC"
        "video/avc", "video/h264" -> "H.264"
        "video/av01" -> "AV1"
        "video/x-vnd.on2.vp9" -> "VP9"
        "video/mp2t", "video/mpeg2" -> "MPEG-2"
        else -> ""
    }

    companion object {
        private const val CONNECT_TIMEOUT_MS = 8_000
        private const val READ_TIMEOUT_MS = 10_000
        private const val MIN_BUFFER_MS = 4_000
        private const val MAX_BUFFER_MS = 20_000
        private const val BUFFER_FOR_PLAYBACK_MS = 1_500
        private const val BUFFER_FOR_REBUFFER_MS = 2_500
        private const val MAX_AUTO_RETRIES = 3
        private const val RETRY_BASE_DELAY_MS = 1_500L
    }
}
