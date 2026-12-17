package com.taka.auravinyl.data

import android.graphics.Bitmap
import com.taka.auravinyl.media.AmbientPalette
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow

/**
 * Live 3-band + beat-pulse audio energy snapshot emitted by SpatialAudioProcessor (~30fps).
 * Drives stereoscopic Z-axis cover breathing, ambient halo pulse, and the floating lyrics light filament.
 */
data class AudioEnergySnapshot(
    val bass: Float = 0f,
    val mid: Float = 0f,
    val treble: Float = 0f,
    val energy: Float = 0f,
    val beatPulse: Float = 0f,
    val isLivePcm: Boolean = false,
    val timestampMs: Long = 0L,
)

/**
 * Shared real-time playback & lyrics snapshot synchronized across PICO OS 6 Shared Space
 * multi-window containers (Main Aura Music Window + Detached Floating Spatial Lyrics Bar).
 */
data class SpatialNowPlayingSnapshot(
    val trackKey: String = "",
    val title: String = "Aura Music",
    val artist: String = "等待播放曲目",
    val artwork: Bitmap? = null,
    val palette: AmbientPalette = AmbientPalette(),
    val isPlaying: Boolean = false,
    val isIdle: Boolean = true,
    val livePositionMs: Long = 0L,
    val durationMs: Long = 0L,
    val lyricsPayload: LyricsPayload? = null,
    val isLoadingLyrics: Boolean = false,
    val bilingualEnabled: Boolean = true,
    val isCinemaDimmed: Boolean = false,
)

object SpatialPlaybackStateBus {
    const val MAIN_WINDOW_ID = "AuraVinylMainWindow"
    const val FLOATING_LYRICS_WINDOW_ID = "AuraFloatingLyricsWindow"
    const val CINEMA_DIM_STAGE_ID = "AuraCinemaDimStage"

    private val _snapshot = MutableStateFlow(SpatialNowPlayingSnapshot())
    val snapshot: StateFlow<SpatialNowPlayingSnapshot> = _snapshot.asStateFlow()

    private val _audioEnergy = MutableStateFlow(AudioEnergySnapshot())
    val audioEnergy: StateFlow<AudioEnergySnapshot> = _audioEnergy.asStateFlow()

    private val _isFloatingLyricsOpen = MutableStateFlow(false)
    val isFloatingLyricsOpen: StateFlow<Boolean> = _isFloatingLyricsOpen.asStateFlow()

    private val _isCinemaDimmed = MutableStateFlow(false)
    val isCinemaDimmed: StateFlow<Boolean> = _isCinemaDimmed.asStateFlow()

    @Volatile
    var onTogglePlay: (() -> Unit)? = null

    @Volatile
    var onPrev: (() -> Unit)? = null

    @Volatile
    var onNext: (() -> Unit)? = null

    @Volatile
    var onToggleBilingual: (() -> Unit)? = null

    fun publish(snapshot: SpatialNowPlayingSnapshot) {
        _snapshot.value = snapshot
    }

    fun publishAudioEnergy(energy: AudioEnergySnapshot) {
        _audioEnergy.value = energy
    }

    fun setFloatingLyricsOpen(open: Boolean) {
        _isFloatingLyricsOpen.value = open
    }

    fun setCinemaDimmed(dimmed: Boolean) {
        _isCinemaDimmed.value = dimmed
    }
}
