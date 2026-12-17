package com.taka.auravinyl.media

import android.content.Context
import android.graphics.Bitmap
import android.net.Uri
import android.os.Handler
import android.os.Looper
import android.util.Log
import androidx.annotation.OptIn
import androidx.media3.common.AudioAttributes
import androidx.media3.common.C
import androidx.media3.common.MediaItem
import androidx.media3.common.PlaybackException
import androidx.media3.common.Player
import androidx.media3.common.util.UnstableApi
import androidx.media3.datasource.DefaultDataSource
import androidx.media3.datasource.DefaultHttpDataSource
import androidx.media3.exoplayer.DefaultRenderersFactory
import androidx.media3.exoplayer.ExoPlayer
import androidx.media3.exoplayer.audio.AudioSink
import androidx.media3.exoplayer.audio.DefaultAudioSink
import androidx.media3.exoplayer.source.ProgressiveMediaSource
import com.taka.auravinyl.data.AudioEnergySnapshot
import com.taka.auravinyl.data.CatalogTrack
import com.taka.auravinyl.data.MusicCatalogRepository
import com.taka.auravinyl.data.RemoteImageCache
import com.taka.auravinyl.data.SourcePolicy
import com.taka.auravinyl.data.SpatialPlaybackStateBus
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch

data class DirectPlayerState(
    val isActive: Boolean = false,
    val isLoading: Boolean = false,
    val isPlaying: Boolean = false,
    val currentTrack: CatalogTrack? = null,
    val artwork: Bitmap? = null,
    val positionMs: Long = 0L,
    val durationMs: Long = 0L,
    val queue: List<CatalogTrack> = emptyList(),
    val queueIndex: Int = -1,
    val statusLabel: String = "",
    val error: String? = null,
    val soundstageMode: SpatialSoundstageMode = SpatialSoundstageMode.SPATIAL_WIDE,
)

/**
 * Built-in spatial direct full-song streaming engine powered by Media3 ExoPlayer +
 * custom zero-permission SpatialAudioProcessor (Spatial Wide / Concert Hall / Late Night DSP +
 * real-time 3-band beat energy telemetry).
 */
@OptIn(UnstableApi::class)
class SpatialAudioEngine(
    private val appContext: Context,
    private val scope: CoroutineScope,
    private val onRequestPauseExternal: () -> Unit,
) {
    companion object {
        private const val TAG = "AuraDirectAudio"
    }

    private val _state = MutableStateFlow(DirectPlayerState())
    val state: StateFlow<DirectPlayerState> = _state.asStateFlow()

    private val spatialProcessor = SpatialAudioProcessor()
    private var exoPlayer: ExoPlayer? = null
    private var loadJob: Job? = null
    private var tickerJob: Job? = null
    private var usingPreviewFallback = false
    private var consecutiveErrorCount = 0

    fun setSoundstageMode(mode: SpatialSoundstageMode) {
        spatialProcessor.mode = mode
        _state.value = _state.value.copy(soundstageMode = mode)
    }

    fun playTrack(track: CatalogTrack, queue: List<CatalogTrack> = listOf(track)) {
        val list = if (queue.any { it.id == track.id }) queue else listOf(track) + queue
        val idx = list.indexOfFirst { it.id == track.id }.coerceAtLeast(0)
        loadAndStart(track, list, idx)
    }

    fun playQueueIndex(index: Int) {
        val list = _state.value.queue
        if (index !in list.indices) return
        loadAndStart(list[index], list, index)
    }

    fun skipNext() {
        val cur = _state.value
        if (cur.queue.isEmpty()) return
        val next = (cur.queueIndex + 1) % cur.queue.size
        loadAndStart(cur.queue[next], cur.queue, next)
    }

    fun skipPrevious() {
        val cur = _state.value
        if (cur.queue.isEmpty()) return
        if (cur.positionMs > 4000L) {
            seekTo(0L)
            return
        }
        val prev = if (cur.queueIndex > 0) cur.queueIndex - 1 else cur.queue.lastIndex
        loadAndStart(cur.queue[prev], cur.queue, prev)
    }

    fun togglePlayPause() {
        val cur = _state.value
        if (!cur.isActive) return
        val p = exoPlayer
        if (p == null) {
            val track = cur.currentTrack ?: return
            loadAndStart(track, cur.queue, cur.queueIndex)
            return
        }
        scope.launch(Dispatchers.Main) {
            if (cur.isPlaying) {
                runCatching { p.pause() }
                _state.value = _state.value.copy(isPlaying = false)
                SpatialPlaybackStateBus.publishAudioEnergy(AudioEnergySnapshot())
            } else {
                onRequestPauseExternal()
                val pbState = runCatching { p.playbackState }.getOrDefault(Player.STATE_IDLE)
                if (pbState == Player.STATE_IDLE || pbState == Player.STATE_ENDED) {
                    if (runCatching { p.mediaItemCount }.getOrDefault(0) > 0) {
                        if (pbState == Player.STATE_ENDED) runCatching { p.seekTo(0L) }
                        runCatching { p.prepare() }
                    } else {
                        val track = _state.value.currentTrack
                        if (track != null) {
                            loadAndStart(track, _state.value.queue, _state.value.queueIndex)
                            return@launch
                        }
                    }
                }
                runCatching { p.play() }
                _state.value = _state.value.copy(isPlaying = true, error = null)
                startTicker()
            }
        }
    }

    fun pause() {
        scope.launch(Dispatchers.Main) {
            exoPlayer?.let { p ->
                if (runCatching { p.isPlaying }.getOrDefault(false)) {
                    runCatching { p.pause() }
                }
            }
            _state.value = _state.value.copy(isPlaying = false)
            SpatialPlaybackStateBus.publishAudioEnergy(AudioEnergySnapshot())
        }
    }

    fun seekTo(ms: Long) {
        val p = exoPlayer ?: return
        val clamped = ms.coerceIn(0L, _state.value.durationMs.coerceAtLeast(1L))
        scope.launch(Dispatchers.Main) {
            runCatching { p.seekTo(clamped) }
            _state.value = _state.value.copy(positionMs = clamped)
        }
    }

    fun deactivate() {
        loadJob?.cancel()
        tickerJob?.cancel()
        // CRITICAL: Synchronously release ExoPlayer on Main thread (or post to Main Looper, NEVER on
        // Compose's rememberCoroutineScope which gets cancelled in the same onDispose frame!).
        if (Looper.myLooper() == Looper.getMainLooper()) {
            releasePlayer()
        } else {
            Handler(Looper.getMainLooper()).post { releasePlayer() }
        }
        SpatialPlaybackStateBus.publishAudioEnergy(AudioEnergySnapshot())
        _state.value = DirectPlayerState(
            isActive = false,
            soundstageMode = _state.value.soundstageMode
        )
    }

    private fun ensurePlayerOnMain(): ExoPlayer {
        exoPlayer?.let { return it }

        val renderersFactory = object : DefaultRenderersFactory(appContext) {
            override fun buildAudioSink(
                context: Context,
                enableFloatOutput: Boolean,
                enableAudioTrackPlaybackParams: Boolean,
            ): AudioSink {
                return DefaultAudioSink.Builder(context)
                    .setAudioProcessors(arrayOf(spatialProcessor))
                    .build()
            }
        }

        val attrs = AudioAttributes.Builder()
            .setUsage(C.USAGE_MEDIA)
            .setContentType(C.AUDIO_CONTENT_TYPE_MUSIC)
            .build()

        // NOTE (PICO OS 6 Hardware Quirk): PICO OS 6 runs an External AudioFocus Policy that silently
        // suppresses ExoPlayer at 0:00 in Shared Space when handleAudioFocus=true. We keep it false
        // and explicitly pause external Spotify sessions via onRequestPauseExternal() before playback.
        val player = ExoPlayer.Builder(appContext, renderersFactory)
            .setAudioAttributes(attrs, /* handleAudioFocus = */ false)
            .setHandleAudioBecomingNoisy(true)
            .build()
        // Audio-only playback: disable video track decoding to save headset CPU & thermals on MP4 streams
        player.trackSelectionParameters = player.trackSelectionParameters
            .buildUpon()
            .setTrackTypeDisabled(C.TRACK_TYPE_VIDEO, true)
            .build()

        player.addListener(object : Player.Listener {
            override fun onPlaybackStateChanged(playbackState: Int) {
                Log.i(TAG, "ExoPlayer state=$playbackState isPlaying=${player.isPlaying} pos=${player.currentPosition} dur=${player.duration} suppress=${player.playbackSuppressionReason}")
                when (playbackState) {
                    Player.STATE_READY -> {
                        consecutiveErrorCount = 0
                        val dur = player.duration.takeIf { it > 1000L } ?: _state.value.durationMs
                        _state.value = _state.value.copy(
                            isLoading = false,
                            isPlaying = player.isPlaying,
                            durationMs = dur,
                            error = null
                        )
                        if (player.isPlaying) startTicker()
                    }
                    Player.STATE_ENDED -> {
                        _state.value = _state.value.copy(isPlaying = false)
                        SpatialPlaybackStateBus.publishAudioEnergy(AudioEnergySnapshot())
                        skipNext()
                    }
                    else -> {}
                }
            }

            override fun onIsPlayingChanged(isPlaying: Boolean) {
                if (_state.value.isActive) {
                    _state.value = _state.value.copy(isPlaying = isPlaying)
                    if (!isPlaying) {
                        SpatialPlaybackStateBus.publishAudioEnergy(AudioEnergySnapshot())
                    } else {
                        startTicker()
                    }
                }
            }

            override fun onPlayerError(error: PlaybackException) {
                Log.w(TAG, "ExoPlayer direct audio error: ${error.errorCodeName} fallback=$usingPreviewFallback", error)
                val currentTrack = _state.value.currentTrack
                // Fallback 1: If online stream failed and previewUrl exists, play preview seamlessly (never retry Bilibili for local tracks)
                if (!usingPreviewFallback && currentTrack != null && currentTrack.localUri.isNullOrBlank() && !currentTrack.previewUrl.isNullOrBlank()) {
                    usingPreviewFallback = true
                    Log.i(TAG, "Falling back to previewUrl for '${currentTrack.title}'")
                    startStreamOnMain(
                        streamUrl = currentTrack.previewUrl,
                        headers = emptyMap(),
                        label = "试听片段"
                    )
                    return
                }
                // Fallback 2: Surface clear error and auto-skip up to 2 consecutive failures
                consecutiveErrorCount++
                SpatialPlaybackStateBus.publishAudioEnergy(AudioEnergySnapshot())
                if (consecutiveErrorCount <= 2 && _state.value.queue.size > 1) {
                    val failedTrackId = currentTrack?.id
                    _state.value = _state.value.copy(
                        isLoading = false,
                        isPlaying = false,
                        error = "当前音源暂不可用，已自动切换下一首"
                    )
                    scope.launch(Dispatchers.Main) {
                        delay(700L)
                        if (_state.value.isActive && !_state.value.isPlaying && _state.value.currentTrack?.id == failedTrackId) {
                            skipNext()
                        }
                    }
                } else {
                    _state.value = _state.value.copy(
                        isLoading = false,
                        isPlaying = false,
                        error = "当前音源暂不可用，请检查网络或换一首"
                    )
                }
            }
        })

        exoPlayer = player
        return player
    }

    private fun startStreamOnMain(
        streamUrl: String,
        headers: Map<String, String>,
        label: String,
    ) {
        val expectedTrackId = _state.value.currentTrack?.id
        scope.launch(Dispatchers.Main) {
            if (!_state.value.isActive || _state.value.currentTrack?.id != expectedTrackId) return@launch
            runCatching {
                onRequestPauseExternal()
                val player = ensurePlayerOnMain()
                val httpFactory = DefaultHttpDataSource.Factory()
                    .setAllowCrossProtocolRedirects(true)
                    .setConnectTimeoutMs(12_000)
                    .setReadTimeoutMs(15_000)
                if (headers.isNotEmpty()) {
                    httpFactory.setDefaultRequestProperties(headers)
                }
                val dataSourceFactory = DefaultDataSource.Factory(appContext, httpFactory)
                val mediaSource = ProgressiveMediaSource.Factory(dataSourceFactory)
                    .createMediaSource(MediaItem.fromUri(Uri.parse(streamUrl)))

                player.stop()
                player.clearMediaItems()
                player.setMediaSource(mediaSource)
                player.prepare()
                player.playWhenReady = true
                _state.value = _state.value.copy(
                    statusLabel = label,
                    error = null
                )
                startTicker()
            }.onFailure { e ->
                Log.w(TAG, "ExoPlayer prepare failed", e)
                _state.value = _state.value.copy(
                    isLoading = false,
                    isPlaying = false,
                    error = "音频初始化失败，请重试"
                )
            }
        }
    }

    private fun loadAndStart(track: CatalogTrack, queue: List<CatalogTrack>, index: Int) {
        loadJob?.cancel()
        tickerJob?.cancel()
        onRequestPauseExternal()
        usingPreviewFallback = false

        val currentMode = _state.value.soundstageMode
        spatialProcessor.mode = currentMode

        _state.value = DirectPlayerState(
            isActive = true,
            isLoading = true,
            isPlaying = false,
            currentTrack = track,
            artwork = RemoteImageCache.get(track.artworkUrl),
            positionMs = 0L,
            durationMs = track.durationMs,
            queue = queue,
            queueIndex = index,
            statusLabel = "缓冲中...",
            soundstageMode = currentMode
        )

        loadJob = scope.launch {
            // Load crisp high-res artwork in parallel
            launch {
                val baseUrl = track.artworkUrl.ifBlank {
                    MusicCatalogRepository.resolveSpotifyTrackArtwork(track.spotifyUri).orEmpty()
                }
                val hdUrl = baseUrl.replace("600x600bb", "1000x1000bb")
                val bmp = RemoteImageCache.load(hdUrl, maxDim = 900)
                    ?: RemoteImageCache.load(baseUrl, maxDim = 600)
                if (bmp != null && _state.value.currentTrack?.id == track.id) {
                    _state.value = _state.value.copy(artwork = bmp)
                }
            }

            // Pluggable 4-tier audio source resolution:
            // 1. Local/Bundled asset:/// or content:// (full Spatial DSP)
            // 2. Experimental Bilibili stream (compile-time disabled in Release)
            // 3. Official 30s previewUrl (full Spatial DSP)
            // 4. Clear error guiding to Local / Spotify / Qishui Music
            var streamUrl: String? = null
            var headers: Map<String, String> = emptyMap()
            var label = "试听片段"

            if (!track.localUri.isNullOrBlank()) {
                streamUrl = track.localUri
                label = if (track.source == "Bundled") "Aura 精选" else "本地曲库"
                usingPreviewFallback = false
            } else {
                val resolved = if (SourcePolicy.experimentalEnabled) {
                    MusicCatalogRepository.resolveFullAudioStream(track.title, track.artist)
                } else {
                    null
                }
                if (resolved != null) {
                    streamUrl = resolved.url
                    headers = resolved.headers
                    label = "B站（实验）"
                    usingPreviewFallback = false
                } else if (!track.previewUrl.isNullOrBlank()) {
                    streamUrl = track.previewUrl
                    label = "试听片段"
                    usingPreviewFallback = true
                }
            }

            if (streamUrl.isNullOrBlank()) {
                consecutiveErrorCount++
                _state.value = _state.value.copy(
                    isLoading = false,
                    error = "该曲目暂无可用音源，可使用本地曲库或连接 Spotify"
                )
                return@launch
            }

            Log.i(TAG, "Starting ExoPlayer SpatialAudio for '${track.title}': $label (mode=$currentMode)")
            startStreamOnMain(streamUrl = streamUrl, headers = headers, label = label)
        }
    }

    private fun startTicker() {
        tickerJob?.cancel()
        tickerJob = scope.launch(Dispatchers.Main) {
            while (true) {
                val p = exoPlayer ?: break
                val playing = runCatching { p.isPlaying }.getOrDefault(false)
                if (playing) {
                    val pos = runCatching { p.currentPosition.coerceAtLeast(0L) }.getOrDefault(_state.value.positionMs)
                    val dur = runCatching { p.duration.takeIf { it > 1000L } }.getOrNull() ?: _state.value.durationMs
                    _state.value = _state.value.copy(positionMs = pos, durationMs = dur, isPlaying = true)
                }
                delay(220L)
            }
        }
    }

    private fun releasePlayer() {
        exoPlayer?.let { old ->
            runCatching { old.stop() }
            runCatching { old.release() }
        }
        exoPlayer = null
    }
}
