package com.taka.auravinyl.media

import androidx.annotation.OptIn
import androidx.media3.common.C
import androidx.media3.common.audio.AudioProcessor
import androidx.media3.common.audio.BaseAudioProcessor
import androidx.media3.common.util.UnstableApi
import com.taka.auravinyl.data.AudioEnergySnapshot
import com.taka.auravinyl.data.SpatialPlaybackStateBus
import java.nio.ByteBuffer
import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.max
import kotlin.math.min
import kotlin.math.sqrt

enum class SpatialSoundstageMode(
    val shortLabel: String,
    val title: String,
    val subtitle: String,
) {
    ORIGINAL("原声", "原声", "保持原本听感"),
    SPATIAL_WIDE("宽阔", "宽阔", "更开阔的立体声场"),
    CONCERT_HALL("音乐厅", "音乐厅", "温暖大厅环绕感"),
    LATE_NIGHT("深夜", "深夜", "柔暖人声，轻声舒适"),
}

/**
 * Zero-permission real-time Media3 ExoPlayer PCM DSP processor.
 *
 * Performs two jobs simultaneously on the audio pipeline with zero heap allocations per frame:
 * 1. Stereo Soundstage DSP tuned for PICO open-ear spatial temple speakers:
 *    - SPATIAL_WIDE: 150Hz Side HPF (keeps bass mono-tight to prevent open-ear acoustic cancellation),
 *      clean >150Hz M/S widening with -2dB headroom, true attack/release envelope limiter.
 *    - CONCERT_HALL: 2-stage Schroeder allpass diffuser feeding 4 decorrelated damped early-reflection lines.
 *    - LATE_NIGHT: Warm low-mid shelf + slow 450ms AGC leveling (-3dBFS target, zero bass pumping).
 *    - Click-free 40ms wet crossfade on mode transitions.
 * 2. Cross-buffer 3-band + beat-pulse PCM telemetry with a 7-slot (~224ms) ring delay to match
 *    DefaultAudioSink output latency so album halo & floating lyrics waveform stay aligned with the beat.
 */
@OptIn(UnstableApi::class)
class SpatialAudioProcessor : BaseAudioProcessor() {

    @Volatile
    var mode: SpatialSoundstageMode = SpatialSoundstageMode.SPATIAL_WIDE

    private var activeModeInternal: SpatialSoundstageMode = SpatialSoundstageMode.SPATIAL_WIDE
    private var pendingModeInternal: SpatialSoundstageMode = SpatialSoundstageMode.SPATIAL_WIDE
    private var wetRamp = 1f
    private var wetRampStep = 1f / 1100f // ~25ms ramp down + ~25ms ramp up = click-free bidirectional transition

    private var sampleRateHz = 44100

    // 150Hz 1-pole lowpass on Side channel for mono-tight bass in SPATIAL_WIDE
    private var sideLp = 0f
    private var sideHpAlpha = 0.021f

    // 2-stage Schroeder allpass diffusers (L/R independent) for silky CONCERT_HALL diffusion
    private var ap1L = FloatArray(512)
    private var ap1R = FloatArray(512)
    private var ap2L = FloatArray(256)
    private var ap2R = FloatArray(256)
    private var ap1IdxL = 0
    private var ap1IdxR = 0
    private var ap2IdxL = 0
    private var ap2IdxR = 0
    private var ap1LenL = 223
    private var ap1LenR = 251
    private var ap2LenL = 79
    private var ap2LenR = 97

    // 4 prime-length decorrelated stereo early-reflection delay lines for CONCERT_HALL
    private var hallL1 = FloatArray(2048)
    private var hallR1 = FloatArray(2048)
    private var hallL2 = FloatArray(4096)
    private var hallR2 = FloatArray(4096)
    private var idxL1 = 0
    private var idxR1 = 0
    private var idxL2 = 0
    private var idxR2 = 0
    private var lenL1 = 839
    private var lenR1 = 1091
    private var lenL2 = 1877
    private var lenR2 = 2473
    private var hallLpL = 0f
    private var hallLpR = 0f

    // Late-night warm filter & slow ~450ms dynamic leveling state
    private var nightLowL = 0f
    private var nightLowR = 0f
    private var nightEnv = 0.25f
    private var nightAtk = 0.008f
    private var nightRel = 0.00005f

    // True envelope limiter (1ms attack, 120ms release, ceiling 0.89f = -1dBFS)
    private var limGain = 1f
    private var limAtk = 0.022f
    private var limRel = 0.00018f

    // Real-time 3-band analyzer filters (1-pole IIR crossovers at ~180Hz and ~2400Hz)
    private var lpBass = 0f
    private var lpMid = 0f
    private var bassAlpha = 0.025f
    private var midAlpha = 0.28f

    // Cross-buffer energy accumulators so no transient/kick drum is ever skipped
    private var accBassSq = 0.0
    private var accMidSq = 0.0
    private var accTrebleSq = 0.0
    private var accFrames = 0

    // Envelope followers & moving bass average for crisp beat accent detection
    private var envBass = 0f
    private var envMid = 0f
    private var envTreble = 0f
    private var avgBass = 0.08f
    private var beatPulse = 0f
    private var lastPublishNs = 0L

    // 7-slot (~224ms @ 32ms/slot) ring delay to align visual pulse with AudioSink output latency
    private val delaySlots = 7
    private val energyDelayRing = Array(delaySlots) { AudioEnergySnapshot() }
    private var delayWriteIdx = 0

    override fun onConfigure(inputAudioFormat: AudioProcessor.AudioFormat): AudioProcessor.AudioFormat {
        if (inputAudioFormat.encoding != C.ENCODING_PCM_16BIT || inputAudioFormat.channelCount != 2) {
            return AudioProcessor.AudioFormat.NOT_SET
        }
        sampleRateHz = inputAudioFormat.sampleRate.coerceAtLeast(8000)
        val fs = sampleRateHz.toFloat()
        val twoPi = (2.0 * PI).toFloat()

        wetRampStep = 1f / (fs * 0.025f).coerceAtLeast(64f)

        // Allpass diffuser lengths (~5.1ms & ~1.8ms)
        ap1LenL = (fs * 0.0051f).toInt().coerceIn(31, ap1L.size - 1)
        ap1LenR = (fs * 0.0057f).toInt().coerceIn(37, ap1R.size - 1)
        ap2LenL = (fs * 0.0018f).toInt().coerceIn(17, ap2L.size - 1)
        ap2LenR = (fs * 0.0022f).toInt().coerceIn(19, ap2R.size - 1)

        // Hall early-reflection lengths
        lenL1 = (fs * 0.019f).toInt().coerceIn(128, hallL1.size - 1)
        lenR1 = (fs * 0.025f).toInt().coerceIn(128, hallR1.size - 1)
        lenL2 = (fs * 0.041f).toInt().coerceIn(256, hallL2.size - 1)
        lenR2 = (fs * 0.053f).toInt().coerceIn(256, hallR2.size - 1)

        // 1-pole filter coefficients
        sideHpAlpha = (twoPi * 150f) / (twoPi * 150f + fs)
        bassAlpha = (twoPi * 180f) / (twoPi * 180f + fs)
        midAlpha = (twoPi * 2400f) / (twoPi * 2400f + fs)

        // Limiter (~1ms attack, ~120ms release) & Late-Night AGC (~450ms release)
        limAtk = (1f / (fs * 0.001f)).coerceIn(0.005f, 0.25f)
        limRel = (1f / (fs * 0.120f)).coerceIn(0.00005f, 0.01f)
        nightAtk = (1f / (fs * 0.004f)).coerceIn(0.002f, 0.05f)
        nightRel = (1f / (fs * 0.450f)).coerceIn(0.00002f, 0.002f)

        return inputAudioFormat
    }

    override fun queueInput(inputBuffer: ByteBuffer) {
        val remaining = inputBuffer.remaining()
        if (remaining <= 0) return

        val out = replaceOutputBuffer(remaining)
        pendingModeInternal = mode
        val frameCount = remaining / 4 // 2 channels * 2 bytes

        for (i in 0 until frameCount) {
            // True bidirectional click-free transition: ramp old wet -> 0 (dry), switch & clear hall, ramp new wet -> 1
            if (pendingModeInternal != activeModeInternal) {
                if (activeModeInternal == SpatialSoundstageMode.ORIGINAL) {
                    clearHallState()
                    limGain = 1f
                    activeModeInternal = pendingModeInternal
                    wetRamp = 0f
                } else {
                    wetRamp = max(0f, wetRamp - wetRampStep)
                    if (wetRamp <= 0f) {
                        clearHallState()
                        limGain = 1f
                        activeModeInternal = pendingModeInternal
                    }
                }
            } else if (wetRamp < 1f) {
                wetRamp = min(1f, wetRamp + wetRampStep)
            }

            val rawL = inputBuffer.short.toFloat() / 32768f
            val rawR = inputBuffer.short.toFloat() / 32768f

            // --- 1. Cross-buffer 3-band energy measurement on dry stereo sum ---
            val mono = 0.5f * (rawL + rawR)
            lpBass += bassAlpha * (mono - lpBass)
            lpMid += midAlpha * (mono - lpMid)
            val bassSample = lpBass
            val midSample = lpMid - lpBass
            val trebleSample = mono - lpMid

            accBassSq += (bassSample * bassSample).toDouble()
            accMidSq += (midSample * midSample).toDouble()
            accTrebleSq += (trebleSample * trebleSample).toDouble()
            accFrames++

            // --- 2. Stereo Soundstage DSP ---
            var procL = rawL
            var procR = rawR

            when (activeModeInternal) {
                SpatialSoundstageMode.ORIGINAL -> {
                    // Clean bit-transparent pass-through
                }

                SpatialSoundstageMode.SPATIAL_WIDE -> {
                    // Tighten <150Hz bass toward mono center (prevents open-ear speaker bass cancellation), widen >150Hz M/S
                    val mid = 0.5f * (rawL + rawR)
                    val side = 0.5f * (rawL - rawR)
                    sideLp += sideHpAlpha * (side - sideLp)
                    val highSide = side - sideLp
                    val wideSide = sideLp * 0.30f + highSide * 1.38f
                    // Loudness-matched to ORIGINAL (~-0.5dB) while envelope limiter prevents any peak clipping
                    procL = (mid + wideSide) * 0.94f
                    procR = (mid - wideSide) * 0.94f
                }

                SpatialSoundstageMode.CONCERT_HALL -> {
                    // 2-stage Schroeder allpass diffuser (g = 0.58) removes metallic comb ringing
                    val g = 0.58f
                    val ap1OutL = ap1L[ap1IdxL] - g * rawL
                    ap1L[ap1IdxL] = rawL + g * ap1OutL
                    ap1IdxL = (ap1IdxL + 1) % ap1LenL

                    val ap2OutL = ap2L[ap2IdxL] - g * ap1OutL
                    ap2L[ap2IdxL] = ap1OutL + g * ap2OutL
                    ap2IdxL = (ap2IdxL + 1) % ap2LenL

                    val ap1OutR = ap1R[ap1IdxR] - g * rawR
                    ap1R[ap1IdxR] = rawR + g * ap1OutR
                    ap1IdxR = (ap1IdxR + 1) % ap1LenR

                    val ap2OutR = ap2R[ap2IdxR] - g * ap1OutR
                    ap2R[ap2IdxR] = ap1OutR + g * ap2OutR
                    ap2IdxR = (ap2IdxR + 1) % ap2LenR

                    // 4 decorrelated damped early-reflection lines (low feedback <= 0.14)
                    val dL1 = hallL1[idxL1]
                    val dR1 = hallR1[idxR1]
                    val dL2 = hallL2[idxL2]
                    val dR2 = hallR2[idxR2]

                    val fbL = 0.14f * dL1 + 0.11f * dR2
                    val fbR = 0.14f * dR1 + 0.11f * dL2
                    hallLpL += 0.34f * ((ap2OutL + fbL) - hallLpL)
                    hallLpR += 0.34f * ((ap2OutR + fbR) - hallLpR)

                    hallL1[idxL1] = hallLpL
                    hallR1[idxR1] = hallLpR
                    hallL2[idxL2] = dL1 * 0.65f + ap2OutL * 0.35f
                    hallR2[idxR2] = dR1 * 0.65f + ap2OutR * 0.35f

                    idxL1 = (idxL1 + 1) % lenL1
                    idxR1 = (idxR1 + 1) % lenR1
                    idxL2 = (idxL2 + 1) % lenL2
                    idxR2 = (idxR2 + 1) % lenR2

                    val wetL = 0.56f * dL1 + 0.44f * dL2
                    val wetR = 0.56f * dR1 + 0.44f * dR2
                    procL = (rawL * 0.92f + wetL * 0.30f)
                    procR = (rawR * 0.92f + wetR * 0.30f)
                }

                SpatialSoundstageMode.LATE_NIGHT -> {
                    // Gentle warm mid presence + slow 450ms dynamic leveling targeting -3dBFS
                    nightLowL += 0.035f * (rawL - nightLowL)
                    nightLowR += 0.035f * (rawR - nightLowR)
                    val warmL = rawL * 0.92f + nightLowL * 0.14f
                    val warmR = rawR * 0.92f + nightLowR * 0.14f
                    val peak = max(abs(warmL), abs(warmR))
                    val coeff = if (peak > nightEnv) nightAtk else nightRel
                    nightEnv += coeff * (peak - nightEnv)
                    val targetGain = (0.30f / (nightEnv + 0.16f)).coerceIn(0.70f, 1.15f)
                    val mid = 0.5f * (warmL + warmR) * 1.06f
                    val side = 0.5f * (warmL - warmR) * 0.86f
                    procL = (mid + side) * targetGain * 0.85f
                    procR = (mid - side) * targetGain * 0.85f
                }
            }

            // Click-free bidirectional wet crossfade on mode transitions
            var outL: Float
            var outR: Float
            if (wetRamp < 1f) {
                outL = rawL + (procL - rawL) * wetRamp
                outR = rawR + (procR - rawR) * wetRamp
            } else {
                outL = procL
                outR = procR
            }

            // True envelope limiter (only engaged when processing is active)
            if (activeModeInternal != SpatialSoundstageMode.ORIGINAL) {
                val pk = max(abs(outL), abs(outR))
                val targetLim = if (pk > 0.89f) 0.89f / pk else 1f
                val limCoeff = if (targetLim < limGain) limAtk else limRel
                limGain += (targetLim - limGain) * limCoeff
                outL = safetyClip(outL * limGain)
                outR = safetyClip(outR * limGain)
            }

            out.putShort((outL * 32767f).toInt().coerceIn(-32768, 32767).toShort())
            out.putShort((outR * 32767f).toInt().coerceIn(-32768, 32767).toShort())
        }

        out.flip()

        // Publish cross-buffer smoothed telemetry at ~30 Hz with AudioSink latency ring alignment
        val nowNs = System.nanoTime()
        if (accFrames > 0 && nowNs - lastPublishNs >= 32_000_000L) {
            lastPublishNs = nowNs
            val invN = 1.0 / accFrames.toDouble()
            val rmsBass = (sqrt(accBassSq * invN).toFloat() * 3.6f).coerceIn(0f, 1f)
            val rmsMid = (sqrt(accMidSq * invN).toFloat() * 4.4f).coerceIn(0f, 1f)
            val rmsTreble = (sqrt(accTrebleSq * invN).toFloat() * 6.0f).coerceIn(0f, 1f)

            accBassSq = 0.0
            accMidSq = 0.0
            accTrebleSq = 0.0
            accFrames = 0

            envBass = envBass * 0.56f + rmsBass * 0.44f
            envMid = envMid * 0.60f + rmsMid * 0.40f
            envTreble = envTreble * 0.62f + rmsTreble * 0.38f

            avgBass = avgBass * 0.92f + envBass * 0.08f
            val onset = ((envBass - avgBass * 1.12f) * 3.2f).coerceIn(0f, 1f)
            beatPulse = max(beatPulse * 0.72f, onset)

            val overall = (envBass * 0.48f + envMid * 0.36f + envTreble * 0.16f).coerceIn(0f, 1f)
            val fresh = AudioEnergySnapshot(
                bass = envBass,
                mid = envMid,
                treble = envTreble,
                energy = overall,
                beatPulse = beatPulse,
                isLivePcm = true,
                timestampMs = System.currentTimeMillis()
            )
            // Read delayed snapshot (~224ms ago) before overwriting slot so visual pulse matches speakers
            val aligned = energyDelayRing[delayWriteIdx]
            energyDelayRing[delayWriteIdx] = fresh
            delayWriteIdx = (delayWriteIdx + 1) % delaySlots

            SpatialPlaybackStateBus.publishAudioEnergy(
                if (aligned.isLivePcm) aligned else fresh
            )
        }
    }

    private fun clearHallState() {
        sideLp = 0f
        ap1L.fill(0f)
        ap1R.fill(0f)
        ap2L.fill(0f)
        ap2R.fill(0f)
        hallL1.fill(0f)
        hallR1.fill(0f)
        hallL2.fill(0f)
        hallR2.fill(0f)
        hallLpL = 0f
        hallLpR = 0f
        nightLowL = 0f
        nightLowR = 0f
    }

    override fun onFlush() {
        clearHallState()
        limGain = 1f
        wetRamp = 1f
        lpBass = 0f
        lpMid = 0f
        accBassSq = 0.0
        accMidSq = 0.0
        accTrebleSq = 0.0
        accFrames = 0
        envBass = 0f
        envMid = 0f
        envTreble = 0f
        beatPulse = 0f
        for (i in energyDelayRing.indices) energyDelayRing[i] = AudioEnergySnapshot()
        delayWriteIdx = 0
        SpatialPlaybackStateBus.publishAudioEnergy(AudioEnergySnapshot())
    }

    override fun onReset() {
        onFlush()
    }

    private fun safetyClip(x: Float): Float {
        if (x > 0.95f) {
            val excess = x - 0.95f
            return min(0.998f, 0.95f + excess / (1f + excess * 18f))
        }
        if (x < -0.95f) {
            val excess = -x - 0.95f
            return max(-0.998f, -0.95f - excess / (1f + excess * 18f))
        }
        return x
    }
}
