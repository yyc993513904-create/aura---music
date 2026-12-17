package com.taka.auravinyl.media

import android.media.AudioAttributes
import android.media.AudioFormat
import android.media.AudioManager
import android.media.AudioTrack
import android.os.Process
import android.util.Log
import com.taka.auravinyl.data.SpatialPlaybackStateBus
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlin.math.PI
import kotlin.math.sin
import kotlin.random.Random

enum class AmbientScene(
    val shortLabel: String,
    val title: String,
    val subtitle: String,
) {
    OFF("关闭", "关闭氛围音", ""),
    RAIN("细雨", "窗外细雨", "柔和雨幕与窗沿雨滴"),
    FIREPLACE("壁炉", "深夜壁炉", "暖木低鸣与稀疏火星微响"),
    VINYL("黑胶", "黑胶暖噪", "模拟唱针微暖底噪"),
    NIGHT_WIND("夜风", "山谷夜风", "缓慢左右漂移的空间微风"),
}

data class AmbientSoundscapeState(
    val scene: AmbientScene = AmbientScene.OFF,
    val volume: Float = 0.36f,
)

/**
 * Pure-DSP real-time stereo spatial ambient focus synthesizer.
 *
 * - Zero copyright, zero network, zero APK bloat.
 * - Paul Kellet 3-pole pink noise + smooth random-walk organic modulation (no robotic sine loops).
 * - Automatic music sidechain ducking: ambient layer gently breathes around active music energy.
 * - Race-free single AudioTrack lifecycle with click-free fade-out and scene crossfades.
 */
object AmbientSoundscapeEngine {
    private const val TAG = "AuraAmbientDSP"
    private const val CHUNK_FRAMES = 1024

    private val _state = MutableStateFlow(AmbientSoundscapeState())
    val state: StateFlow<AmbientSoundscapeState> = _state.asStateFlow()

    @Volatile
    private var running = false

    @Volatile
    private var activeScene: AmbientScene = AmbientScene.OFF

    @Volatile
    private var lastAudibleScene: AmbientScene = AmbientScene.RAIN

    @Volatile
    private var targetVolume: Float = 0.36f

    @Volatile
    private var loopActive = false

    private var workerThread: Thread? = null

    @Synchronized
    fun selectScene(scene: AmbientScene) {
        activeScene = scene
        if (scene != AmbientScene.OFF) {
            lastAudibleScene = scene
        }
        _state.value = _state.value.copy(scene = scene)
        if (scene == AmbientScene.OFF) {
            running = false
        } else {
            ensureStarted()
        }
    }

    @Synchronized
    fun setVolume(vol: Float) {
        val clamped = vol.coerceIn(0f, 1f)
        targetVolume = clamped
        _state.value = _state.value.copy(volume = clamped)
    }

    @Synchronized
    fun stop() {
        activeScene = AmbientScene.OFF
        _state.value = _state.value.copy(scene = AmbientScene.OFF)
        running = false
    }

    private fun ensureStarted() {
        // Race-free guard: only reuse the existing thread if its synth loop is still active (not tearing down AudioTrack)
        if (loopActive && workerThread?.isAlive == true) {
            running = true
            return
        }
        running = true
        loopActive = true
        workerThread = Thread({ runSynthLoop() }, "aura-ambient-dsp").apply {
            isDaemon = true
            start()
        }
    }

    private fun runSynthLoop() {
        runCatching { Process.setThreadPriority(Process.THREAD_PRIORITY_AUDIO) }

        val sampleRate = runCatching {
            AudioTrack.getNativeOutputSampleRate(AudioManager.STREAM_MUSIC)
        }.getOrDefault(48000).coerceIn(44100, 48000)

        val minBuf = AudioTrack.getMinBufferSize(
            sampleRate,
            AudioFormat.CHANNEL_OUT_STEREO,
            AudioFormat.ENCODING_PCM_16BIT
        ).coerceAtLeast(CHUNK_FRAMES * 4)

        val track = try {
            AudioTrack.Builder()
                .setAudioAttributes(
                    AudioAttributes.Builder()
                        .setUsage(AudioAttributes.USAGE_MEDIA)
                        .setContentType(AudioAttributes.CONTENT_TYPE_MUSIC)
                        .build()
                )
                .setAudioFormat(
                    AudioFormat.Builder()
                        .setEncoding(AudioFormat.ENCODING_PCM_16BIT)
                        .setSampleRate(sampleRate)
                        .setChannelMask(AudioFormat.CHANNEL_OUT_STEREO)
                        .build()
                )
                .setBufferSizeInBytes(minBuf * 4)
                .setTransferMode(AudioTrack.MODE_STREAM)
                .build()
        } catch (e: Throwable) {
            Log.w(TAG, "AudioTrack init failed", e)
            running = false
            return
        }

        val pcm = ShortArray(CHUNK_FRAMES * 2)
        val rng = Random(System.nanoTime())
        val twoPi = (2.0 * PI).toFloat()

        // Paul Kellet economy 3-pole pink noise states (L/R independent)
        var b0L = 0f; var b1L = 0f; var b2L = 0f
        var b0R = 0f; var b1R = 0f; var b2R = 0f
        var brownL = 0f; var brownR = 0f
        var lpL = 0f; var lpR = 0f
        var hpL = 0f; var hpR = 0f
        var bpLowL = 0f; var bpHighL = 0f
        var bpLowR = 0f; var bpHighR = 0f

        // Smooth random-walk organic modulators (no mechanical sine loops)
        var walkL = 0.5f; var walkTargetL = 0.5f
        var walkR = 0.5f; var walkTargetR = 0.5f
        var walkCounter = 0

        // Rain micro-droplet bursts + rare heavy pitch-chirp drop
        var microDropL = 0f; var microDropR = 0f
        var heavyDropEnv = 0f; var heavyDropPhase = 0f; var heavyDropFreq = 900f; var heavyDropPanL = 0.5f

        // Fireplace clustered wood crackle bursts (3–7 micro-pops per cluster)
        var crackleBurstLeft = 0; var crackleWait = 0; var cracklePanL = 0.5f
        var crackleEnvL = 0f; var crackleEnvR = 0f
        var crackleBpL = 0f; var crackleBpR = 0f

        // Smooth gain & scene crossfade state
        var smoothGain = 0f
        var renderScene = lastAudibleScene
        var sceneFade = 1f
        var sampleClock = 0L

        val rainHpAlpha = (twoPi * 380f) / (twoPi * 380f + sampleRate)
        val crackleLpAlpha = (twoPi * 3400f) / (twoPi * 3400f + sampleRate)
        val crackleHpAlpha = (twoPi * 900f) / (twoPi * 900f + sampleRate)

        try {
            track.play()
            while (true) {
                if (!running && smoothGain <= 0.0015f) {
                    val shouldExit = synchronized(this) {
                        if (!running) {
                            if (workerThread === Thread.currentThread()) {
                                loopActive = false
                            }
                            true
                        } else {
                            false
                        }
                    }
                    if (shouldExit) break
                }
                val requested = activeScene
                // Read music energy once per ~21ms chunk for subtle sidechain ducking
                val energySnap = SpatialPlaybackStateBus.audioEnergy.value
                val musicDuck = if (energySnap.isLivePcm) {
                    (1f - 0.35f * energySnap.energy.coerceIn(0f, 1f)).coerceIn(0.62f, 1f)
                } else 1f
                val goalGain = if (running && requested != AmbientScene.OFF) targetVolume * musicDuck else 0f

                for (i in 0 until CHUNK_FRAMES) {
                    // Smooth ~220ms fade-in/out (zero clicks on toggle or sidechain)
                    val gainCoeff = if (goalGain < smoothGain) 0.00045f else 0.00032f
                    smoothGain += (goalGain - smoothGain) * gainCoeff

                    // Smooth crossfade when switching between two audible scenes
                    val desiredAudible = if (requested != AmbientScene.OFF) requested else renderScene
                    if (desiredAudible != renderScene) {
                        sceneFade -= 0.0006f
                        if (sceneFade <= 0f) {
                            sceneFade = 0f
                            renderScene = desiredAudible
                        }
                    } else if (sceneFade < 1f) {
                        sceneFade = (sceneFade + 0.0006f).coerceAtMost(1f)
                    }

                    // Update organic random-walk targets every ~0.35s
                    if (++walkCounter >= sampleRate / 3) {
                        walkCounter = 0
                        walkTargetL = 0.25f + rng.nextFloat() * 0.75f
                        walkTargetR = 0.25f + rng.nextFloat() * 0.75f
                    }
                    walkL += (walkTargetL - walkL) * 0.00008f
                    walkR += (walkTargetR - walkR) * 0.00008f

                    val tSec = sampleClock.toDouble() / sampleRate.toDouble()
                    sampleClock++

                    val wL = rng.nextFloat() * 2f - 1f
                    val wR = rng.nextFloat() * 2f - 1f

                    // Paul Kellet economy 3-pole pink noise
                    b0L = 0.99765f * b0L + wL * 0.0990460f
                    b1L = 0.96300f * b1L + wL * 0.2965164f
                    b2L = 0.57000f * b2L + wL * 1.0526913f
                    val pinkL = (b0L + b1L + b2L + wL * 0.1848f) * 0.11f

                    b0R = 0.99765f * b0R + wR * 0.0990460f
                    b1R = 0.96300f * b1R + wR * 0.2965164f
                    b2R = 0.57000f * b2R + wR * 1.0526913f
                    val pinkR = (b0R + b1R + b2R + wR * 0.1848f) * 0.11f

                    brownL = (brownL + wL * 0.014f) * 0.9945f
                    brownR = (brownR + wR * 0.014f) * 0.9945f

                    var outL = 0f
                    var outR = 0f

                    when (renderScene) {
                        AmbientScene.RAIN -> {
                            // 380Hz high-passed airy rainfall wash (crisp, not muddy)
                            hpL += rainHpAlpha * (pinkL - hpL)
                            hpR += rainHpAlpha * (pinkR - hpR)
                            val washL = (pinkL - hpL) * (0.78f + 0.32f * walkL)
                            val washR = (pinkR - hpR) * (0.78f + 0.32f * walkR)

                            // Dense soft noise-burst micro-droplets (~70 drops/sec, randomized stereo pan)
                            if (rng.nextFloat() < 0.0016f) {
                                val pan = rng.nextFloat()
                                val amp = 0.045f + rng.nextFloat() * 0.075f
                                microDropL += amp * (1f - pan)
                                microDropR += amp * pan
                            }
                            microDropL *= 0.985f
                            microDropR *= 0.985f
                            val microL = wL * microDropL
                            val microR = wR * microDropR

                            // Rare natural upward-chirping heavy raindrop on glass (~1.5/sec)
                            if (heavyDropEnv < 0.005f && rng.nextFloat() < 0.000035f) {
                                heavyDropEnv = 0.08f + rng.nextFloat() * 0.07f
                                heavyDropFreq = 700f + rng.nextFloat() * 750f
                                heavyDropPhase = 0f
                                heavyDropPanL = 0.15f + rng.nextFloat() * 0.70f
                            }
                            var heavyL = 0f
                            var heavyR = 0f
                            if (heavyDropEnv > 0.001f) {
                                val chirpFreq = heavyDropFreq * (1f + 0.45f * (1f - heavyDropEnv * 6f).coerceIn(0f, 1f))
                                heavyDropPhase += twoPi * chirpFreq / sampleRate
                                val s = sin(heavyDropPhase.toDouble()).toFloat() * heavyDropEnv
                                heavyL = s * heavyDropPanL
                                heavyR = s * (1f - heavyDropPanL)
                                heavyDropEnv *= 0.991f
                            }

                            outL = washL * 2.15f + microL * 0.95f + heavyL * 0.55f
                            outR = washR * 2.15f + microR * 0.95f + heavyR * 0.55f
                        }

                        AmbientScene.FIREPLACE -> {
                            // Deep organic hearth rumble with random-walk flame flicker
                            lpL += 0.032f * (brownL * 2.5f - lpL)
                            lpR += 0.032f * (brownR * 2.5f - lpR)
                            val flameL = 0.70f + 0.45f * walkL
                            val flameR = 0.70f + 0.45f * walkR

                            // Clustered 1–3.4kHz bandpassed wood crackles (3–7 micro-pops per burst)
                            if (crackleBurstLeft <= 0 && rng.nextFloat() < 0.000055f) {
                                crackleBurstLeft = 3 + rng.nextInt(5)
                                crackleWait = 0
                                cracklePanL = 0.15f + rng.nextFloat() * 0.70f
                            }
                            if (crackleBurstLeft > 0) {
                                if (crackleWait <= 0) {
                                    val pop = 0.18f + rng.nextFloat() * 0.28f
                                    crackleEnvL += pop * cracklePanL
                                    crackleEnvR += pop * (1f - cracklePanL)
                                    crackleBurstLeft--
                                    crackleWait = (sampleRate * (0.006f + rng.nextFloat() * 0.024f)).toInt()
                                } else {
                                    crackleWait--
                                }
                            }
                            crackleEnvL *= 0.965f
                            crackleEnvR *= 0.965f
                            val rawCrackleL = wL * crackleEnvL
                            val rawCrackleR = wR * crackleEnvR
                            bpLowL += crackleLpAlpha * (rawCrackleL - bpLowL)
                            bpHighL += crackleHpAlpha * (bpLowL - bpHighL)
                            crackleBpL = bpLowL - bpHighL
                            bpLowR += crackleLpAlpha * (rawCrackleR - bpLowR)
                            bpHighR += crackleHpAlpha * (bpLowR - bpHighR)
                            crackleBpR = bpLowR - bpHighR

                            outL = lpL * 1.95f * flameL + crackleBpL * 1.45f
                            outR = lpR * 1.95f * flameR + crackleBpR * 1.45f
                        }

                        AmbientScene.VINYL -> {
                            // Subtle analog warm vinyl floor & 33⅓ RPM soft rotation breath + filtered dust ticks
                            val rpmBreath = (0.91 + 0.09 * sin(tSec * twoPi * (33.33 / 60.0))).toFloat()
                            lpL += 0.20f * (pinkL * 1.15f - lpL)
                            lpR += 0.20f * (pinkR * 1.15f - lpR)
                            if (rng.nextFloat() < 0.00010f) {
                                val tick = 0.14f + rng.nextFloat() * 0.20f
                                crackleEnvL = tick
                                crackleEnvR = tick * 0.78f
                            }
                            crackleEnvL *= 0.92f
                            crackleEnvR *= 0.92f
                            outL = lpL * rpmBreath + wL * crackleEnvL * 0.42f
                            outR = lpR * rpmBreath + wR * crackleEnvR * 0.42f
                        }

                        AmbientScene.NIGHT_WIND -> {
                            // Smooth organic wandering breeze drifting softly between left & right ears
                            val cutoffL = 0.012f + 0.055f * walkL
                            val cutoffR = 0.012f + 0.055f * walkR
                            lpL += cutoffL * (pinkL * 2.2f - lpL)
                            lpR += cutoffR * (pinkR * 2.2f - lpR)
                            outL = lpL * (0.60f + 0.65f * walkL)
                            outR = lpR * (0.60f + 0.65f * walkR)
                        }

                        AmbientScene.OFF -> {
                            outL = 0f
                            outR = 0f
                        }
                    }

                    val g = smoothGain * sceneFade * 0.56f
                    pcm[i * 2] = (outL * g * 32767f).toInt().coerceIn(-32768, 32767).toShort()
                    pcm[i * 2 + 1] = (outR * g * 32767f).toInt().coerceIn(-32768, 32767).toShort()
                }

                track.write(pcm, 0, pcm.size)
            }
        } catch (e: Throwable) {
            Log.w(TAG, "Ambient DSP loop interrupted", e)
        } finally {
            synchronized(this) {
                if (workerThread === Thread.currentThread()) {
                    loopActive = false
                }
            }
            runCatching { track.stop() }
            runCatching { track.release() }
        }
    }
}
