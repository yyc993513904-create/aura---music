package com.taka.auravinyl.data

import android.graphics.Bitmap
import com.taka.auravinyl.media.AmbientPalette
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow

import com.taka.auravinyl.media.SPECTRUM_BAR_COUNT

enum class LightfieldIntensity(val shortLabel: String, val multiplier: Float) {
    SUBTLE("微光", 0.56f),
    STANDARD("标准", 1.0f),
    VIVID("浓郁", 1.48f),
}

private val EMPTY_SPECTRUM_BARS = FloatArray(SPECTRUM_BAR_COUNT)

/**
 * Live 48-bar perceptual FFT spectrum + 3-band + onset beat telemetry (~30Hz).
 * Drives the 48-bar foreground melody light filaments and the 360° room volumetric lightfield.
 */
data class AudioEnergySnapshot(
    val bass: Float = 0f,
    val mid: Float = 0f,
    val treble: Float = 0f,
    val energy: Float = 0f,
    val beatPulse: Float = 0f,
    val melodyFlux: Float = 0f,
    val bars: FloatArray = EMPTY_SPECTRUM_BARS,
    val isLivePcm: Boolean = false,
    val sourceTag: String = "none",
    val timestampMs: Long = 0L,
)

/**
 * Shared real-time playback & lyrics snapshot synchronized across PICO OS 6 Shared Space
 * multi-window containers (Main Aura Music Window + Detached Floating Spatial Lyrics Bar).
 */
data class SpatialNowPlayingSnapshot(
    val trackKey: String = "",
    val title: String = "星弦 · Aura",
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

    private val _lightfieldIntensity = MutableStateFlow(LightfieldIntensity.STANDARD)
    val lightfieldIntensity: StateFlow<LightfieldIntensity> = _lightfieldIntensity.asStateFlow()

    private val _showImmersiveLyrics = MutableStateFlow(true)
    val showImmersiveLyrics: StateFlow<Boolean> = _showImmersiveLyrics.asStateFlow()

    private val _showPortalWindow = MutableStateFlow(false)
    val showPortalWindow: StateFlow<Boolean> = _showPortalWindow.asStateFlow()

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

    fun setShowPortalWindow(show: Boolean) {
        _showPortalWindow.value = show
    }

    fun setLightfieldIntensity(intensity: LightfieldIntensity) {
        _lightfieldIntensity.value = intensity
    }

    fun cycleLightfieldIntensity() {
        val entries = LightfieldIntensity.entries
        val nextIdx = (entries.indexOf(_lightfieldIntensity.value) + 1) % entries.size
        _lightfieldIntensity.value = entries[nextIdx]
    }

    fun setShowImmersiveLyrics(show: Boolean) {
        _showImmersiveLyrics.value = show
    }
}
