package com.taka.auravinyl.media

import android.content.Context
import android.graphics.Bitmap
import android.media.AudioAttributes
import android.media.MediaPlayer
import android.net.Uri
import android.util.Log
import com.taka.auravinyl.data.CatalogTrack
import com.taka.auravinyl.data.MusicCatalogRepository
import com.taka.auravinyl.data.RemoteImageCache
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
)

/**
 * Built-in spatial direct full-song streaming engine.
 * Lets users search & play ANY song immediately inside Aura Music with ZERO popup or switching out
 * to the 2D phone Spotify app, complete with full track audio, seeking, queue auto-advance,
 * dynamic aurora cover art, and LRCLIB synced lyrics!
 */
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

    private var player: MediaPlayer? = null
    private var loadJob: Job? = null
    private var tickerJob: Job? = null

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
        val mp = player ?: return
        val cur = _state.value
        if (!cur.isActive) return
        if (cur.isPlaying) {
            runCatching { mp.pause() }
            _state.value = cur.copy(isPlaying = false)
        } else {
            onRequestPauseExternal()
            runCatching { mp.start() }
            _state.value = cur.copy(isPlaying = true)
            startTicker()
        }
    }

    fun pause() {
        player?.let { mp ->
            if (runCatching { mp.isPlaying }.getOrDefault(false)) {
                runCatching { mp.pause() }
            }
        }
        _state.value = _state.value.copy(isPlaying = false)
    }

    fun seekTo(ms: Long) {
        val mp = player ?: return
        val clamped = ms.coerceIn(0L, _state.value.durationMs.coerceAtLeast(1L))
        runCatching { mp.seekTo(clamped.toInt()) }
        _state.value = _state.value.copy(positionMs = clamped)
    }

    fun deactivate() {
        loadJob?.cancel()
        tickerJob?.cancel()
        releasePlayer()
        _state.value = DirectPlayerState(isActive = false)
    }

    private fun loadAndStart(track: CatalogTrack, queue: List<CatalogTrack>, index: Int) {
        loadJob?.cancel()
        tickerJob?.cancel()
        releasePlayer()
        onRequestPauseExternal()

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
            statusLabel = "正在缓冲无损音轨..."
        )

        loadJob = scope.launch {
            // Load crisp high-res artwork in parallel (resolves individual official Spotify cover if blank)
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

            // Resolve full-length high-bitrate stream first, fallback to preview if needed
            val resolved = MusicCatalogRepository.resolveFullAudioStream(track.title, track.artist)
            val streamUrl = resolved?.url ?: track.previewUrl
            val headers = resolved?.headers ?: emptyMap()
            val label = if (resolved != null) "Aura 空间直连 · 完整高清" else "Aura 空间直连 · 试听片段"

            if (streamUrl.isNullOrBlank()) {
                _state.value = _state.value.copy(
                    isLoading = false,
                    error = "未能找到该曲目的直连音源"
                )
                return@launch
            }

            Log.i(TAG, "Starting direct audio for '${track.title}': $label")
            val mp = MediaPlayer()
            player = mp
            runCatching {
                mp.setAudioAttributes(
                    AudioAttributes.Builder()
                        .setUsage(AudioAttributes.USAGE_MEDIA)
                        .setContentType(AudioAttributes.CONTENT_TYPE_MUSIC)
                        .build()
                )
                mp.setDataSource(appContext, Uri.parse(streamUrl), headers)
                mp.setOnPreparedListener { ready ->
                    onRequestPauseExternal()
                    val dur = ready.duration.toLong().takeIf { it > 1000L } ?: track.durationMs
                    ready.start()
                    _state.value = _state.value.copy(
                        isLoading = false,
                        isPlaying = true,
                        durationMs = dur,
                        positionMs = 0L,
                        statusLabel = label,
                        error = null
                    )
                    startTicker()
                }
                mp.setOnCompletionListener {
                    _state.value = _state.value.copy(isPlaying = false)
                    skipNext()
                }
                mp.setOnErrorListener { _, what, extra ->
                    Log.w(TAG, "Direct audio error what=$what extra=$extra")
                    _state.value = _state.value.copy(
                        isLoading = false,
                        isPlaying = false,
                        error = "音频流暂不可用，请重试或换一首"
                    )
                    true
                }
                mp.prepareAsync()
            }.onFailure { e ->
                Log.w(TAG, "Direct audio prepare failed", e)
                _state.value = _state.value.copy(isLoading = false, error = "播放初始化失败")
            }
        }
    }

    private fun startTicker() {
        tickerJob?.cancel()
        tickerJob = scope.launch(Dispatchers.Main) {
            while (true) {
                val mp = player ?: break
                val playing = runCatching { mp.isPlaying }.getOrDefault(false)
                if (playing) {
                    val pos = runCatching { mp.currentPosition.toLong() }.getOrDefault(_state.value.positionMs)
                    _state.value = _state.value.copy(positionMs = pos, isPlaying = true)
                }
                delay(220L)
            }
        }
    }

    private fun releasePlayer() {
        player?.let { old ->
            runCatching { old.stop() }
            runCatching { old.release() }
        }
        player = null
    }
}
