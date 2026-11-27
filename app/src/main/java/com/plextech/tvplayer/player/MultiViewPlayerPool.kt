package com.plextech.tvplayer.player

import android.content.Context
import androidx.annotation.OptIn
import androidx.media3.common.MediaItem
import androidx.media3.common.PlaybackException
import androidx.media3.common.Player
import androidx.media3.common.util.UnstableApi
import androidx.media3.datasource.DefaultDataSource
import androidx.media3.datasource.DefaultHttpDataSource
import androidx.media3.exoplayer.DefaultLoadControl
import androidx.media3.exoplayer.ExoPlayer
import androidx.media3.exoplayer.source.DefaultMediaSourceFactory
import com.plextech.tvplayer.config.BrandConfig
import com.plextech.tvplayer.data.local.ChannelEntity
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update

data class MultiViewPaneState(
    val paneIndex: Int,
    val channel: ChannelEntity? = null,
    val playbackState: PlayerPlaybackState = PlayerPlaybackState.Idle,
    val isAudioActive: Boolean = paneIndex == 0
)

/**
 * Manages up to 4 independent Media3 [ExoPlayer] instances for TiviMate-style Multi-View
 * split screen (2-screen or 4-screen) with low-latency buffers and automatic audio focus
 * routing so only the focused pane outputs audio.
 */
@OptIn(UnstableApi::class)
class MultiViewPlayerPool(context: Context) {

    private val appContext = context.applicationContext

    private val httpDataSourceFactory = DefaultHttpDataSource.Factory()
        .setUserAgent(BrandConfig.APP_NAME)
        .setAllowCrossProtocolRedirects(true)
        .setConnectTimeoutMs(CONNECT_TIMEOUT_MS)
        .setReadTimeoutMs(READ_TIMEOUT_MS)

    private val dataSourceFactory = DefaultDataSource.Factory(appContext, httpDataSourceFactory)

    private val players = arrayOfNulls<ExoPlayer>(MAX_PANES)
    private val listeners = arrayOfNulls<Player.Listener>(MAX_PANES)
    private var isReleased = false

    private val _activeLayoutCount = MutableStateFlow(DEFAULT_LAYOUT_COUNT)
    val activeLayoutCount: StateFlow<Int> = _activeLayoutCount.asStateFlow()

    private val _focusedPaneIndex = MutableStateFlow(0)
    val focusedPaneIndex: StateFlow<Int> = _focusedPaneIndex.asStateFlow()

    private val _paneStates = MutableStateFlow(
        List(MAX_PANES) { idx -> MultiViewPaneState(paneIndex = idx, isAudioActive = idx == 0) }
    )
    val paneStates: StateFlow<List<MultiViewPaneState>> = _paneStates.asStateFlow()

    fun getPlayer(paneIndex: Int): ExoPlayer? {
        if (paneIndex !in 0 until MAX_PANES || isReleased) return null
        return players[paneIndex]
    }

    fun setLayoutCount(count: Int) {
        val target = if (count <= 2) 2 else 4
        _activeLayoutCount.value = target
        // Stop & release hidden panes (indices 2..3) when switching to 2-pane mode to free hardware decoders
        if (target < MAX_PANES) {
            for (idx in target until MAX_PANES) {
                releasePanePlayer(idx)
            }
            if (_focusedPaneIndex.value >= target) {
                setFocusedPane(0)
            }
        }
    }

    fun setFocusedPane(paneIndex: Int) {
        if (paneIndex !in 0 until _activeLayoutCount.value || isReleased) return
        _focusedPaneIndex.value = paneIndex
        for (idx in 0 until MAX_PANES) {
            players[idx]?.volume = if (idx == paneIndex) 1.0f else 0.0f
        }
        _paneStates.update { list ->
            list.map { it.copy(isAudioActive = it.paneIndex == paneIndex) }
        }
    }

    fun assignChannel(paneIndex: Int, channel: ChannelEntity) {
        if (paneIndex !in 0 until MAX_PANES || isReleased) return
        if (channel.streamUrl.isBlank()) return

        val player = getOrCreatePlayer(paneIndex)
        player.volume = if (paneIndex == _focusedPaneIndex.value) 1.0f else 0.0f

        updatePaneState(paneIndex) {
            it.copy(
                channel = channel,
                playbackState = PlayerPlaybackState.Buffering
            )
        }

        player.setMediaItem(MediaItem.fromUri(channel.streamUrl))
        player.prepare()
        player.playWhenReady = true
    }

    fun retryPane(paneIndex: Int) {
        val channel = _paneStates.value.getOrNull(paneIndex)?.channel ?: return
        assignChannel(paneIndex, channel)
    }

    fun clearPane(paneIndex: Int) {
        if (paneIndex !in 0 until MAX_PANES) return
        releasePanePlayer(paneIndex)
    }

    fun pauseAll() {
        for (idx in 0 until MAX_PANES) {
            players[idx]?.playWhenReady = false
        }
    }

    fun resumeAssigned() {
        if (isReleased) return
        for (idx in 0 until _activeLayoutCount.value) {
            if (_paneStates.value[idx].channel != null) {
                players[idx]?.playWhenReady = true
            }
        }
    }

    fun releaseAll() {
        if (isReleased) return
        isReleased = true
        for (idx in 0 until MAX_PANES) {
            listeners[idx]?.let { listener ->
                players[idx]?.removeListener(listener)
            }
            players[idx]?.release()
            players[idx] = null
            listeners[idx] = null
        }
    }

    private fun getOrCreatePlayer(paneIndex: Int): ExoPlayer {
        players[paneIndex]?.let { return it }

        val loadControl = DefaultLoadControl.Builder()
            .setBufferDurationsMs(
                MV_MIN_BUFFER_MS,
                MV_MAX_BUFFER_MS,
                MV_PLAYBACK_BUFFER_MS,
                MV_REBUFFER_MS
            )
            .setPrioritizeTimeOverSizeThresholds(true)
            .build()

        val created = ExoPlayer.Builder(appContext)
            .setMediaSourceFactory(DefaultMediaSourceFactory(dataSourceFactory))
            .setLoadControl(loadControl)
            .build()

        val listener = object : Player.Listener {
            override fun onPlaybackStateChanged(playbackState: Int) {
                val mapped = when (playbackState) {
                    Player.STATE_BUFFERING -> PlayerPlaybackState.Buffering
                    Player.STATE_READY -> PlayerPlaybackState.Playing
                    Player.STATE_IDLE, Player.STATE_ENDED -> PlayerPlaybackState.Idle
                    else -> PlayerPlaybackState.Idle
                }
                updatePaneState(paneIndex) { state ->
                    if (state.playbackState is PlayerPlaybackState.Error && playbackState == Player.STATE_IDLE) {
                        state
                    } else {
                        state.copy(playbackState = mapped)
                    }
                }
            }

            override fun onPlayerError(error: PlaybackException) {
                updatePaneState(paneIndex) {
                    it.copy(
                        playbackState = PlayerPlaybackState.Error(
                            message = error.localizedMessage ?: error.errorCodeName,
                            retryAttempt = 0
                        )
                    )
                }
            }
        }

        created.addListener(listener)
        created.playWhenReady = true
        created.volume = if (paneIndex == _focusedPaneIndex.value) 1.0f else 0.0f

        players[paneIndex] = created
        listeners[paneIndex] = listener
        return created
    }

    private fun releasePanePlayer(paneIndex: Int) {
        listeners[paneIndex]?.let { listener ->
            players[paneIndex]?.removeListener(listener)
        }
        players[paneIndex]?.release()
        players[paneIndex] = null
        listeners[paneIndex] = null

        updatePaneState(paneIndex) {
            it.copy(
                channel = null,
                playbackState = PlayerPlaybackState.Idle
            )
        }
    }

    private fun updatePaneState(
        paneIndex: Int,
        transform: (MultiViewPaneState) -> MultiViewPaneState
    ) {
        _paneStates.update { list ->
            list.map { if (it.paneIndex == paneIndex) transform(it) else it }
        }
    }

    companion object {
        const val MAX_PANES = 4
        const val DEFAULT_LAYOUT_COUNT = 4

        private const val CONNECT_TIMEOUT_MS = 8_000
        private const val READ_TIMEOUT_MS = 10_000
        private const val MV_MIN_BUFFER_MS = 2_500
        private const val MV_MAX_BUFFER_MS = 10_000
        private const val MV_PLAYBACK_BUFFER_MS = 1_000
        private const val MV_REBUFFER_MS = 1_500
    }
}
