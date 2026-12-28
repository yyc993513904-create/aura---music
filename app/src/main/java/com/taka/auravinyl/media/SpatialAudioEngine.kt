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
import kotlinx.coroutines.isActive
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
    private val _ownedSession = MutableStateFlow(0)
    val ownedSession: StateFlow<Int> = _ownedSession.asStateFlow()
    private var loadJob: Job? = null
    private var tickerJob: Job? = null
    private var usingPreviewFallback = false
    private var consecutiveErrorCount = 0
    private var preparedBundle: List<CatalogTrack> = emptyList()

    // Called on the player thread, independently of the 220 ms desktop ticker.
    internal fun lyricPositionMs(): Long {
        val current = _state.value
        if (!current.isActive || current.isLoading || current.error != null) return -1L
        return exoPlayer?.currentPosition?.coerceAtLeast(0L) ?: current.positionMs
    }

    fun setSoundstageMode(mode: SpatialSoundstageMode) {
        spatialProcessor.mode = mode
        _state.value = _state.value.copy(soundstageMode = mode)
    }

    fun playTrack(track: CatalogTrack, queue: List<CatalogTrack> = listOf(track)) {
        // A discovery result may mix full local songs, eligible previews and unavailable titles.
        // Keep the actual transport queue playable for automatic, manual and journey skips alike.
        val playable = if (SourcePolicy.experimentalEnabled) queue else queue.filter {
            !it.localUri.isNullOrBlank() || !it.previewUrl.isNullOrBlank()
        }
        val list = if (playable.any { it.id == track.id }) playable else listOf(track) + playable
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
        scope.launch(Dispatchers.Main.immediate) {
            if (p !== exoPlayer || !_state.value.isActive ||
                _state.value.currentTrack?.id != cur.currentTrack?.id) return@launch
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
        val previous = exoPlayer
        val trackId = _state.value.currentTrack?.id
        scope.launch(Dispatchers.Main.immediate) {
            if (previous !== exoPlayer || !_state.value.isActive || _state.value.currentTrack?.id != trackId) return@launch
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
        val trackId = _state.value.currentTrack?.id
        scope.launch(Dispatchers.Main.immediate) {
            if (p !== exoPlayer || !_state.value.isActive || _state.value.currentTrack?.id != trackId) return@launch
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

        _ownedSession.value = player.audioSessionId
        player.addListener(object : Player.Listener {
            override fun onMediaItemTransition(mediaItem: MediaItem?, reason: Int) {
                val list = preparedBundle
                val index = player.currentMediaItemIndex
                val track = list.getOrNull(index) ?: return
                val current = _state.value
                if (exoPlayer !== player || !current.isActive || current.queue != list ||
                    track.id != mediaItem?.mediaId || current.queueIndex == index) return
                _state.value = current.copy(currentTrack = track, queueIndex = index, positionMs = 0L,
                    durationMs = track.durationMs, artwork = RemoteImageCache.get(track.artworkUrl),
                    isLoading = player.playbackState != Player.STATE_READY, error = null)
                scope.launch {
                    val image = RemoteImageCache.load(track.artworkUrl, maxDim = 900) ?: return@launch
                    if (_state.value.currentTrack?.id == track.id && _state.value.isActive)
                        _state.value = _state.value.copy(artwork = image)
                }
            }
            override fun onAudioSessionIdChanged(audioSessionId: Int) {
                if (exoPlayer === player) _ownedSession.value = audioSessionId
            }

            override fun onPlaybackStateChanged(playbackState: Int) {
                if (exoPlayer !== player || !_state.value.isActive) return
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
                if (exoPlayer !== player || !_state.value.isActive) return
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
                if (exoPlayer !== player || !_state.value.isActive) return
                Log.w(TAG, "ExoPlayer direct audio error: ${error.errorCodeName} fallback=$usingPreviewFallback")
                val currentTrack = _state.value.currentTrack
                // Fallback 1: If online stream failed and previewUrl exists, play preview seamlessly (never retry Bilibili for local tracks)
                if (!usingPreviewFallback && currentTrack != null && currentTrack.localUri.isNullOrBlank() && !currentTrack.previewUrl.isNullOrBlank()) {
                    usingPreviewFallback = true
                    Log.i(TAG, "Falling back to previewUrl")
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
                        if (exoPlayer === player && _state.value.isActive && !_state.value.isPlaying && _state.value.currentTrack?.id == failedTrackId) {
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
                val state = _state.value
                val list = state.queue
                // Keep the local album prepared across automatic transitions and
                // manual skips. Never create a second player or restart the XR scene.
                if (state.queueIndex in list.indices && list.all { it.source == "Bundled" && !it.localUri.isNullOrBlank() }) {
                    if (preparedBundle == list && player.mediaItemCount == list.size && player.playerError == null) {
                        player.seekTo(state.queueIndex, 0L)
                    } else {
                        val sources = list.map { song ->
                            val item = MediaItem.Builder().setUri(requireNotNull(song.localUri)).setMediaId(song.id).build()
                            ProgressiveMediaSource.Factory(DefaultDataSource.Factory(appContext)).createMediaSource(item)
                        }
                        preparedBundle = list
                        player.setMediaSources(sources, state.queueIndex, 0L)
                        player.repeatMode = Player.REPEAT_MODE_ALL
                    }
                    if (player.playbackState == Player.STATE_IDLE) player.prepare()
                    player.playWhenReady = true
                    _state.value = _state.value.copy(statusLabel = label, error = null,
                        isPlaying = player.isPlaying, isLoading = player.playbackState != Player.STATE_READY)
                    startTicker()
                    return@runCatching
                }
                preparedBundle = emptyList()
                player.repeatMode = Player.REPEAT_MODE_OFF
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
                label = if (track.source == "Bundled") "星弦精选" else "本地曲库"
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
                // Do not let an older, prepared media item play under the new title on retry.
                if (!isActive || _state.value.currentTrack?.id != track.id) return@launch
                releasePlayer()
                SpatialPlaybackStateBus.publishAudioEnergy(AudioEnergySnapshot())
                consecutiveErrorCount++
                _state.value = _state.value.copy(
                    isLoading = false,
                    isPlaying = false,
                    error = "该曲目暂无可用音源，可使用本地曲库或连接 Spotify"
                )
                return@launch
            }

            Log.i(TAG, "Starting ExoPlayer SpatialAudio (mode=$currentMode)")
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
        preparedBundle = emptyList()
        val released = exoPlayer
        exoPlayer = null
        released?.let { old ->
            runCatching { old.stop() }
            runCatching { old.release() }
        }
        _ownedSession.value = 0
    }
}
