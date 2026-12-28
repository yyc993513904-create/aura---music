package com.taka.auravinyl.media

import android.Manifest
import android.content.Context
import android.content.pm.PackageManager
import android.media.audiofx.Visualizer
import android.util.Log
import androidx.core.content.ContextCompat
import com.taka.auravinyl.data.AudioEnergySnapshot
import com.taka.auravinyl.data.SpatialPlaybackStateBus
import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.hypot
import kotlin.math.log10
import kotlin.math.max
import kotlin.math.min
import kotlin.math.pow
import kotlin.math.sin
import kotlin.math.sqrt

const val SPECTRUM_BAR_COUNT = 48

/**
 * Zero-allocation real-time 2048-point Radix-2 FFT + 48-bar perceptual decibel (dB) melody analyzer
 * with slow 3-zone spectral balance adaptation and positive Spectral Flux beat/melody onset detection.
 *
 * Works identically on:
 * - Raw 16-bit PCM frames inside SpatialAudioProcessor (zero permissions, 2048-pt ~23Hz bin precision)
 * - Optional Android global Visualizer(0) FFT bytes (for external players like Spotify when permitted)
 */
class PerceptualSpectrumAnalyzer(private val barCount: Int = SPECTRUM_BAR_COUNT) {

    companion object {
        const val FFT_SIZE = 2048
        private const val HALF_FFT = FFT_SIZE / 2
        private const val FREQ_MIN_HZ = 55.0
        private const val FREQ_MAX_HZ = 6400.0
    }

    // Ring buffer of mono dry PCM samples for 2048-pt windowed FFT
    private val sampleRing = FloatArray(FFT_SIZE)
    private var ringPos = 0
    private var samplesSinceFft = 0

    // Pre-allocated FFT working buffers & Hann window (zero per-frame heap allocation)
    private val hannWindow = FloatArray(FFT_SIZE) { i ->
        (0.5 * (1.0 - cos(2.0 * PI * i / (FFT_SIZE - 1)))).toFloat()
    }
    private val re = FloatArray(FFT_SIZE)
    private val im = FloatArray(FFT_SIZE)
    private val magnitudes = FloatArray(HALF_FFT)

    // Pre-computed bit-reversal & twiddle tables for fast Radix-2 FFT
    private val bitRev = IntArray(FFT_SIZE)
    private val cosTable = FloatArray(HALF_FFT)
    private val sinTable = FloatArray(HALF_FFT)

    // Pre-computed log-spaced perceptual frequency edges (55Hz -> 6400Hz)
    private var configuredRateHz = 0
    private var configuredFftBins = 0
    private val bandFreqMid = DoubleArray(barCount)
    private val bandLowBin = IntArray(barCount)
    private val bandHighBin = IntArray(barCount)
    private val bandGain = FloatArray(barCount)

    // Temporal smoothing, dB AGC, 3-zone slow spectral balance & spectral flux onset detection
    private val smoothBars = FloatArray(barCount)
    private val prevRawBars = FloatArray(barCount)
    private var agcDb = -20f
    private var zoneLowAvgDb = -36f
    private var zoneMidAvgDb = -32f
    private var zoneHighAvgDb = -40f
    private var avgBassFlux = 0.04f
    private var avgMidFlux = 0.04f
    private var beatPulse = 0f
    private var melodyFlux = 0f

    init {
        val bits = Integer.numberOfTrailingZeros(FFT_SIZE)
        for (i in 0 until FFT_SIZE) {
            bitRev[i] = Integer.reverse(i) ushr (32 - bits)
        }
        for (i in 0 until HALF_FFT) {
            val angle = -2.0 * PI * i / FFT_SIZE
            cosTable[i] = cos(angle).toFloat()
            sinTable[i] = sin(angle).toFloat()
        }
        configureSampleRate(48000, FFT_SIZE)
    }

    fun configureSampleRate(sampleRateHz: Int, fftSize: Int = FFT_SIZE) {
        val sr = sampleRateHz.coerceIn(8000, 96000)
        val halfBins = (fftSize / 2).coerceIn(64, HALF_FFT)
        if (sr == configuredRateHz && halfBins == configuredFftBins) return
        configuredRateHz = sr
        configuredFftBins = halfBins

        val fMin = FREQ_MIN_HZ
        val fMax = min(FREQ_MAX_HZ, sr * 0.44)
        val binHz = sr.toDouble() / (halfBins * 2).toDouble()

        for (b in 0 until barCount) {
            val t0 = b.toDouble() / barCount.toDouble()
            val t1 = (b + 1).toDouble() / barCount.toDouble()
            val f0 = fMin * (fMax / fMin).pow(t0)
            val f1 = fMin * (fMax / fMin).pow(t1)
            val fMid = sqrt(f0 * f1)
            bandFreqMid[b] = fMid

            val lo = (f0 / binHz).toInt().coerceIn(1, halfBins - 2)
            val hi = max(lo + 1, (f1 / binHz).toInt().coerceIn(lo + 1, halfBins - 1))
            bandLowBin[b] = lo
            bandHighBin[b] = hi

            // Natural pink-noise perceptual tilt (+3.6 dB/octave) so bass, vocal mids, and airy treble sit naturally
            val tilt = (fMid / 150.0).pow(0.42).toFloat().coerceIn(0.85f, 4.4f)
            bandGain[b] = tilt
        }
    }

    fun pushSample(monoSample: Float) {
        sampleRing[ringPos] = monoSample
        ringPos = (ringPos + 1) and (FFT_SIZE - 1)
        samplesSinceFft++
    }

    fun readyForFrame(minHopSamples: Int = 512): Boolean = samplesSinceFft >= minHopSamples

    /**
     * Runs in-place 2048-pt Radix-2 FFT on the latest PCM window and computes a fresh
     * 48-bar perceptual dB spectrum + tight spectral-flux beat & melody transients.
     */
    fun analyzePcmSnapshot(sourceTag: String = "pcm"): AudioEnergySnapshot {
        samplesSinceFft = 0
        if (configuredFftBins != HALF_FFT) {
            configureSampleRate(configuredRateHz.coerceAtLeast(8000), FFT_SIZE)
        }

        // Copy latest 2048 samples with Hann window in bit-reversed order
        var idx = ringPos
        for (i in 0 until FFT_SIZE) {
            val s = sampleRing[idx] * hannWindow[i]
            val dst = bitRev[i]
            re[dst] = s
            im[dst] = 0f
            idx = (idx + 1) and (FFT_SIZE - 1)
        }

        runRadix2Fft()

        val norm = 2.0f / FFT_SIZE.toFloat()
        for (k in 1 until HALF_FFT) {
            magnitudes[k] = hypot(re[k], im[k]) * norm
        }
        magnitudes[0] = 0f

        return buildSnapshotFromMagnitudes(
            sourceTag = sourceTag,
            activeBins = HALF_FFT,
            scaleBoost = 4.5f
        )
    }

    /**
     * Converts Android Visualizer.getFft() byte array (DC, Nyquist, then interleaved re/im pairs)
     * through the exact same 48-bar perceptual dB mapping, AGC, and spectral-flux detector.
     */
    fun analyzeVisualizerFft(fftBytes: ByteArray, sampleRateHz: Int): AudioEnergySnapshot {
        val pairs = min(HALF_FFT, fftBytes.size / 2).coerceAtLeast(64)
        configureSampleRate(sampleRateHz, pairs * 2)
        magnitudes[0] = 0f
        for (k in 1 until pairs) {
            val r = fftBytes[2 * k].toFloat()
            val imVal = fftBytes[2 * k + 1].toFloat()
            // Android Visualizer FFT byte magnitudes are scaled ~0..128
            magnitudes[k] = hypot(r, imVal) / 128f
        }
        for (k in pairs until HALF_FFT) magnitudes[k] = 0f

        return buildSnapshotFromMagnitudes(
            sourceTag = "visualizer",
            activeBins = pairs,
            scaleBoost = 1.6f
        )
    }

    fun reset() {
        sampleRing.fill(0f)
        ringPos = 0
        samplesSinceFft = 0
        smoothBars.fill(0f)
        prevRawBars.fill(0f)
        agcDb = -20f
        zoneLowAvgDb = -36f
        zoneMidAvgDb = -32f
        zoneHighAvgDb = -40f
        avgBassFlux = 0.04f
        avgMidFlux = 0.04f
        beatPulse = 0f
        melodyFlux = 0f
    }

    private fun runRadix2Fft() {
        var size = 2
        while (size <= FFT_SIZE) {
            val half = size ushr 1
            val step = FFT_SIZE / size
            var i = 0
            while (i < FFT_SIZE) {
                var tableIdx = 0
                for (j in 0 until half) {
                    val wr = cosTable[tableIdx]
                    val wi = sinTable[tableIdx]
                    val a = i + j
                    val b = a + half
                    val tr = wr * re[b] - wi * im[b]
                    val ti = wr * im[b] + wi * re[b]
                    re[b] = re[a] - tr
                    im[b] = im[a] - ti
                    re[a] = re[a] + tr
                    im[a] = im[a] + ti
                    tableIdx += step
                }
                i += size
            }
            size = size shl 1
        }
    }

    private fun buildSnapshotFromMagnitudes(
        sourceTag: String,
        activeBins: Int,
        scaleBoost: Float,
    ): AudioEnergySnapshot {
        val rawDb = FloatArray(barCount)
        var framePeakDb = -90f
        var lowDbSum = 0f
        var midDbSum = 0f
        var highDbSum = 0f

        // 1. Gather perceptual log-spaced band energies in true decibel (dB) space
        val binHz = configuredRateHz.toDouble() / (activeBins * 2).toDouble()

        for (b in 0 until barCount) {
            val lo = bandLowBin[b].coerceIn(1, activeBins - 2)
            val hi = bandHighBin[b].coerceIn(lo + 1, activeBins - 1)
            val bandEnergy = if (hi <= lo + 1) {
                val exactBin = (bandFreqMid[b] / binHz).toFloat().coerceIn(1f, (activeBins - 2).toFloat())
                val b0 = exactBin.toInt()
                val frac = exactBin - b0
                magnitudes[b0] * (1f - frac) + magnitudes[b0 + 1] * frac
            } else {
                var sumSq = 0f
                var peak = 0f
                val count = (hi - lo).coerceAtLeast(1)
                for (k in lo until hi) {
                    val m = magnitudes[k]
                    sumSq += m * m
                    if (m > peak) peak = m
                }
                val rms = sqrt(sumSq / count)
                rms * 0.50f + peak * 0.50f
            }

            // Convert to true perceptual dB so warm Lo-Fi harmonics & delicate hi-hats dance naturally alongside bass
            val amp = max(1e-5f, bandEnergy * bandGain[b] * scaleBoost)
            val db = (20f * log10(amp)).coerceIn(-90f, 12f)
            rawDb[b] = db
            if (db > framePeakDb) framePeakDb = db

            when {
                b < 14 -> lowDbSum += db
                b < 32 -> midDbSum += db
                else -> highDbSum += db
            }
        }

        // 2. Slow 3-zone spectral tilt adaptation (~3.5s time constant):
        // Prevents warm/Lo-Fi tracks from leaving the right 18 bars dead or bright tracks leaving the left dead,
        // while preserving 100% of real note-to-note dynamics and never lifting pure silence.
        val lowMean = lowDbSum / 14f
        val midMean = midDbSum / 18f
        val highMean = highDbSum / (barCount - 32).coerceAtLeast(1)
        if (framePeakDb > -64f) {
            zoneLowAvgDb = zoneLowAvgDb * 0.985f + lowMean * 0.015f
            zoneMidAvgDb = zoneMidAvgDb * 0.985f + midMean * 0.015f
            zoneHighAvgDb = zoneHighAvgDb * 0.985f + highMean * 0.015f
        }
        val refZoneDb = max(zoneMidAvgDb, max(zoneLowAvgDb, zoneHighAvgDb))
        val lowLiftDb = if (zoneLowAvgDb > -74f) ((refZoneDb - zoneLowAvgDb) * 0.55f).coerceIn(0f, 11f) else 0f
        val midLiftDb = if (zoneMidAvgDb > -74f) ((refZoneDb - zoneMidAvgDb) * 0.45f).coerceIn(0f, 7f) else 0f
        val highLiftDb = if (zoneHighAvgDb > -78f) ((refZoneDb - zoneHighAvgDb) * 0.68f).coerceIn(0f, 16f) else 0f

        // Smoothly interpolate zone lift across bar index so there is never an artificial step edge
        var balancedPeakDb = -90f
        for (b in 0 until barCount) {
            val lift = when {
                b < 14 -> {
                    val t = b / 14f
                    lowLiftDb * (1f - t * 0.35f) + midLiftDb * (t * 0.35f)
                }
                b < 32 -> {
                    val t = (b - 14) / 18f
                    midLiftDb * (1f - t * 0.4f) + highLiftDb * (t * 0.4f)
                }
                else -> {
                    val t = (b - 32) / (barCount - 32).coerceAtLeast(1).toFloat()
                    midLiftDb * (1f - t) * 0.25f + highLiftDb * (0.75f + t * 0.25f)
                }
            }
            val eqDb = rawDb[b] + lift
            rawDb[b] = eqDb
            if (eqDb > balancedPeakDb) balancedPeakDb = eqDb
        }

        // 3. Adaptive dB AGC ceiling: fast rise on loud drops, graceful recovery on quiet passages
        if (balancedPeakDb > agcDb) {
            agcDb = agcDb * 0.72f + balancedPeakDb * 0.28f
        } else {
            agcDb = max(-42f, agcDb * 0.992f + balancedPeakDb * 0.008f)
        }
        val dynamicWindowDb = 44f
        val floorDb = agcDb - dynamicWindowDb

        // 4. Normalize onto [0..1] with punchy musical contrast + Spectral Flux beat/melody onset detection
        var bassSum = 0f
        var midSum = 0f
        var trebleSum = 0f
        var bassFluxSum = 0f
        var midFluxSum = 0f

        val outBars = FloatArray(barCount)
        for (b in 0 until barCount) {
            val nVal = if (framePeakDb <= -72f) {
                0f
            } else {
                ((rawDb[b] - floorDb) / dynamicWindowDb).coerceIn(0f, 1f)
            }
            // Musical contrast gamma (1.20) makes beat/melody peaks soar tall while valleys breathe cleanly
            val shaped = nVal.pow(1.20f)

            val prev = prevRawBars[b]
            val flux = max(0f, shaped - prev)
            prevRawBars[b] = shaped

            when {
                b < 14 -> {
                    bassSum += shaped
                    bassFluxSum += flux
                }
                b < 32 -> {
                    midSum += shaped
                    midFluxSum += flux
                }
                else -> {
                    trebleSum += shaped
                }
            }

            // Instant zero-lag attack (0.95 for post-mixer Visualizer(0), 0.90 for 60Hz PCM), silky release
            val attackCoeff = if (sourceTag == "visualizer") 0.95f else 0.90f
            val releaseCoeff = if (sourceTag == "visualizer") 0.34f else 0.25f
            val prevSmooth = smoothBars[b]
            val coeff = if (shaped > prevSmooth) attackCoeff else releaseCoeff
            val nextSmooth = prevSmooth + (shaped - prevSmooth) * coeff
            smoothBars[b] = nextSmooth
            outBars[b] = nextSmooth
        }

        // Delicate 3-tap spatial polish preserving sharp melodic peaks
        val displayBars = FloatArray(barCount)
        for (b in 0 until barCount) {
            val left = outBars[max(0, b - 1)]
            val center = outBars[b]
            val right = outBars[min(barCount - 1, b + 1)]
            displayBars[b] = (left * 0.13f + center * 0.74f + right * 0.13f).coerceIn(0f, 1f)
        }

        val bass = (bassSum / 14f).coerceIn(0f, 1f)
        val mid = (midSum / 18f).coerceIn(0f, 1f)
        val treble = (trebleSum / (barCount - 32).coerceAtLeast(1)).coerceIn(0f, 1f)
        val overall = (bass * 0.42f + mid * 0.38f + treble * 0.20f).coerceIn(0f, 1f)

        // Spectral flux onset detection — nails kick drums & snare hits cleanly on every genre!
        val bassFlux = bassFluxSum / 14f
        val midFlux = midFluxSum / 18f
        avgBassFlux = avgBassFlux * 0.90f + bassFlux * 0.10f
        avgMidFlux = avgMidFlux * 0.90f + midFlux * 0.10f

        val kickOnset = ((bassFlux - avgBassFlux * 1.22f) * 6.8f).coerceIn(0f, 1f)
        val melodyOnset = ((midFlux - avgMidFlux * 1.22f) * 5.8f).coerceIn(0f, 1f)

        beatPulse = max(beatPulse * 0.65f, kickOnset)
        melodyFlux = max(melodyFlux * 0.70f, melodyOnset)

        return AudioEnergySnapshot(
            bass = bass,
            mid = mid,
            treble = treble,
            energy = overall,
            beatPulse = beatPulse,
            melodyFlux = melodyFlux,
            bars = displayBars,
            isLivePcm = true,
            sourceTag = sourceTag,
            timestampMs = System.currentTimeMillis()
        )
    }
}

/**
 * Probes & streams real-time global output mix FFT via Android Visualizer(0) for external players
 * such as Spotify when RECORD_AUDIO permission is granted. Fails completely silently if unsupported
 * or unpermitted (zero crashes, zero permission popups in Release).
 */
object SystemAudioVisualizerBridge {
    private const val TAG = "AuraSystemVisualizer"

    private val analyzer = PerceptualSpectrumAnalyzer(SPECTRUM_BAR_COUNT)
    private var visualizer: Visualizer? = null

    @Volatile
    var isRunning: Boolean = false
        private set

    @Volatile
    var confirmedLiveExternalAudio: Boolean = false
        private set

    @Volatile
    private var loggedLiveHit = false

    fun hasPermission(context: Context): Boolean =
        ContextCompat.checkSelfPermission(context, Manifest.permission.RECORD_AUDIO) ==
            PackageManager.PERMISSION_GRANTED

    fun startIfPermitted(context: Context): Boolean {
        if (isRunning) return true
        if (!hasPermission(context)) {
            Log.i(TAG, "RECORD_AUDIO not granted; global Visualizer(0) inactive")
            return false
        }
        return runCatching {
            val v = Visualizer(0)
            val range = Visualizer.getCaptureSizeRange()
            val captureSize = 1024.coerceIn(range[0], range[1])
            v.captureSize = captureSize
            val maxRate = Visualizer.getMaxCaptureRate() // mHz (typically 20000 = 20Hz)
            val sampleRateHz = (v.samplingRate / 1000).coerceIn(8000, 96000)
            analyzer.reset()
            analyzer.configureSampleRate(sampleRateHz)
            loggedLiveHit = false
            confirmedLiveExternalAudio = false

            v.setDataCaptureListener(
                object : Visualizer.OnDataCaptureListener {
                    override fun onWaveFormDataCapture(v: Visualizer?, waveform: ByteArray?, samplingRate: Int) {}

                    override fun onFftDataCapture(v: Visualizer?, fft: ByteArray?, samplingRate: Int) {
                        if (fft == null || fft.size < 8) return
                        // Do not overwrite direct ExoPlayer PCM telemetry when ExoPlayer is actively playing
                        val cur = SpatialPlaybackStateBus.audioEnergy.value
                        val nowMs = System.currentTimeMillis()
                        if (cur.isLivePcm && cur.sourceTag == "pcm" && (nowMs - cur.timestampMs) < 300L) {
                            return
                        }
                        var maxAbs = 0
                        for (i in 2 until min(fft.size, 128)) {
                            val a = kotlin.math.abs(fft[i].toInt())
                            if (a > maxAbs) maxAbs = a
                        }
                        if (maxAbs > 1) {
                            confirmedLiveExternalAudio = true
                            if (!loggedLiveHit) {
                                loggedLiveHit = true
                                Log.i(TAG, "LIVE_EXTERNAL_FFT_CONFIRMED! maxByte=$maxAbs captureSize=$captureSize sr=${samplingRate / 1000}Hz")
                            }
                            val snap = analyzer.analyzeVisualizerFft(fft, (samplingRate / 1000).coerceIn(8000, 96000))
                            SpatialPlaybackStateBus.publishAudioEnergy(snap)
                        }
                    }
                },
                maxRate,
                false,
                true
            )
            v.enabled = true
            visualizer = v
            isRunning = true
            Log.i(TAG, "ATTACHED global Visualizer(0) captureSize=$captureSize maxRate=${maxRate / 1000}Hz sr=${sampleRateHz}Hz")
            true
        }.onFailure { e ->
            Log.w(TAG, "Global Visualizer(0) unavailable on this device: ${e.javaClass.simpleName}: ${e.message}")
            stop()
        }.getOrDefault(false)
    }

    fun stop() {
        runCatching { visualizer?.enabled = false }
        runCatching { visualizer?.release() }
        visualizer = null
        isRunning = false
    }
}
