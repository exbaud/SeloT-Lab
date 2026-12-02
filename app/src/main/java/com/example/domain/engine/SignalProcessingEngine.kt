package com.example.domain.engine

import com.example.domain.model.BenchWaveformType
import com.example.domain.model.ChannelFilterType
import com.example.domain.model.FftPeak
import com.example.domain.model.FftResult
import com.example.domain.model.FftWindowType
import com.example.domain.model.TelemetryChannel
import com.example.domain.model.TriggerConfig
import com.example.domain.model.TriggerMode
import com.example.domain.model.TriggerSlope
import com.example.domain.model.VirtualFormulaType
import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.ln
import kotlin.math.sin
import kotlin.math.sqrt
import kotlin.random.Random

object SignalProcessingEngine {

    /**
     * Applique calibration y = a*x + b et filtre numérique sur un nouvel échantillon.
     */
    fun processSample(
        raw: Float,
        channel: TelemetryChannel,
        gyroRateDegPerSec: Float = 0f,
        dtSec: Float = 0.0167f
    ): Pair<Float, Float> {
        val calibrated = channel.scaleA * raw + channel.offsetB
        val prevFiltered = channel.latestFiltered
        val alpha = channel.filterAlpha.coerceIn(0.01f, 0.99f)

        val filtered = when (channel.filterType) {
            ChannelFilterType.NONE -> calibrated
            ChannelFilterType.LOW_PASS_IIR -> {
                if (channel.samples.isEmpty()) calibrated
                else prevFiltered + alpha * (calibrated - prevFiltered)
            }
            ChannelFilterType.HIGH_PASS_IIR -> {
                val prevCal = channel.latestCalibrated
                if (channel.samples.isEmpty()) 0f
                else alpha * (prevFiltered + calibrated - prevCal)
            }
            ChannelFilterType.MOVING_AVERAGE -> {
                val win = (channel.samples.takeLast(7) + calibrated)
                win.sum() / win.size
            }
            ChannelFilterType.COMPLEMENTARY -> {
                val gyroIntegrated = prevFiltered + gyroRateDegPerSec * dtSec
                0.98f * gyroIntegrated + 0.02f * calibrated
            }
        }
        return calibrated to filtered
    }

    /**
     * Calcule la valeur d'un canal virtuel à partir de la carte des canaux actifs.
     */
    fun evaluateVirtualChannel(
        formula: VirtualFormulaType,
        channelsById: Map<String, TelemetryChannel>,
        prevEnergyJ: Float,
        dtSec: Float
    ): Float {
        val vBat = channelsById["V_BAT"]?.latestFiltered ?: 11.8f
        val iMot = channelsById["I_MOT"]?.latestFiltered ?: 1.4f
        val ax = channelsById["AX"]?.latestFiltered ?: 0f
        val ay = channelsById["AY"]?.latestFiltered ?: 0f
        val az = channelsById["AZ"]?.latestFiltered ?: 9.81f
        val pidOut = channelsById["PID_OUT"]?.latestFiltered ?: 0f
        val setpoint = channelsById["SETPOINT"]?.latestFiltered ?: 100f
        val enc = channelsById["ENC_L"]?.latestFiltered ?: 0f

        return when (formula) {
            VirtualFormulaType.POWER_VI -> vBat * iMot
            VirtualFormulaType.ENERGY_J -> prevEnergyJ + (vBat * iMot) * dtSec
            VirtualFormulaType.ACCEL_NORM -> sqrt(ax * ax + ay * ay + az * az)
            VirtualFormulaType.PID_ERROR -> setpoint - pidOut
            VirtualFormulaType.ENCODER_RPM -> (enc * 60f) / 360f
        }
    }

    /**
     * FFT Radix-2 Cooley-Tukey pure Kotlin (256 / 512 / 1024 points).
     */
    fun computeFft(
        input: List<Float>,
        fftSize: Int,
        sampleRateHz: Float,
        windowType: FftWindowType
    ): FftResult {
        val n = when {
            fftSize >= 1024 -> 1024
            fftSize >= 512 -> 512
            else -> 256
        }
        if (input.isEmpty() || sampleRateHz <= 0f) {
            return FftResult(sampleRateHz = sampleRateHz)
        }

        val re = DoubleArray(n)
        val im = DoubleArray(n)
        val src = if (input.size >= n) input.takeLast(n) else List(n - input.size) { input.firstOrNull() ?: 0f } + input
        val mean = src.average()

        for (i in 0 until n) {
            val w = when (windowType) {
                FftWindowType.RECTANGULAR -> 1.0
                FftWindowType.HANN -> 0.5 * (1.0 - cos(2.0 * PI * i / (n - 1)))
                FftWindowType.HAMMING -> 0.54 - 0.46 * cos(2.0 * PI * i / (n - 1))
            }
            re[i] = (src[i] - mean) * w
            im[i] = 0.0
        }

        // Bit-reversal permutation
        var j = 0
        for (i in 1 until n) {
            var bit = n shr 1
            while (j and bit != 0) {
                j = j xor bit
                bit = bit shr 1
            }
            j = j xor bit
            if (i < j) {
                val tr = re[i]; re[i] = re[j]; re[j] = tr
                val ti = im[i]; im[i] = im[j]; im[j] = ti
            }
        }

        // Cooley-Tukey butterflies
        var len = 2
        while (len <= n) {
            val ang = -2.0 * PI / len
            val wLenRe = cos(ang)
            val wLenIm = sin(ang)
            var i = 0
            while (i < n) {
                var wRe = 1.0
                var wIm = 0.0
                for (k in 0 until len / 2) {
                    val uRe = re[i + k]
                    val uIm = im[i + k]
                    val vRe = re[i + k + len / 2] * wRe - im[i + k + len / 2] * wIm
                    val vIm = re[i + k + len / 2] * wIm + im[i + k + len / 2] * wRe
                    re[i + k] = uRe + vRe
                    im[i + k] = uIm + vIm
                    re[i + k + len / 2] = uRe - vRe
                    im[i + k + len / 2] = uIm - vIm
                    val nextWRe = wRe * wLenRe - wIm * wLenIm
                    wIm = wRe * wLenIm + wIm * wLenRe
                    wRe = nextWRe
                }
                i += len
            }
            len = len shl 1
        }

        val half = n / 2
        val freqs = ArrayList<Float>(half)
        val mags = ArrayList<Float>(half)
        val candidates = ArrayList<FftPeak>(half)

        for (k in 1 until half) {
            val freq = (k * sampleRateHz) / n
            val mag = (2.0 * sqrt(re[k] * re[k] + im[k] * im[k]) / n).toFloat()
            freqs.add(freq)
            mags.add(mag)
            candidates.add(FftPeak(freq, mag))
        }

        // Trouve les 3 pics dominants espacés d'au moins 2 bins
        val sorted = candidates.sortedByDescending { it.magnitude }
        val topPeaks = mutableListOf<FftPeak>()
        for (p in sorted) {
            if (topPeaks.none { kotlin.math.abs(it.frequencyHz - p.frequencyHz) < (sampleRateHz / n) * 2.5f }) {
                topPeaks.add(p)
                if (topPeaks.size == 3) break
            }
        }

        return FftResult(
            frequencies = freqs,
            magnitudes = mags,
            peaks = topPeaks,
            sampleRateHz = sampleRateHz
        )
    }

    /**
     * Trouve l'indice de déclenchement Trigger dans un buffer d'échantillons.
     */
    fun findTriggerIndex(samples: List<Float>, config: TriggerConfig, windowSize: Int): Pair<Int, Boolean> {
        if (samples.size < windowSize + 2) {
            return (samples.size - windowSize).coerceAtLeast(0) to true
        }
        val searchEnd = samples.size - 2
        val searchStart = (samples.size - windowSize * 2).coerceAtLeast(1)
        for (i in searchEnd downTo searchStart) {
            val prev = samples[i - 1]
            val curr = samples[i]
            val hit = when (config.slope) {
                TriggerSlope.RISING -> prev < config.level && curr >= config.level
                TriggerSlope.FALLING -> prev > config.level && curr <= config.level
            }
            if (hit) {
                val startIdx = (i - windowSize / 4).coerceIn(0, samples.size - windowSize)
                return startIdx to true
            }
        }
        return when (config.mode) {
            TriggerMode.AUTO -> (samples.size - windowSize).coerceAtLeast(0) to false
            TriggerMode.NORMAL, TriggerMode.SINGLE -> 0 to false
        }
    }

    /**
     * Générateur de formes d'ondes et scénarios de pannes pour le banc d'essai.
     */
    fun generateBenchSample(
        waveform: BenchWaveformType,
        tSec: Double,
        freqHz: Double,
        amplitude: Double,
        faultIntensity: Double
    ): Float {
        val phase = 2.0 * PI * freqHz * tSec
        val v = when (waveform) {
            BenchWaveformType.SINE -> amplitude * sin(phase)
            BenchWaveformType.SQUARE -> if (sin(phase) >= 0.0) amplitude else -amplitude
            BenchWaveformType.TRIANGLE -> {
                val p = (tSec * freqHz) % 1.0
                amplitude * (4.0 * kotlin.math.abs(p - 0.5) - 1.0)
            }
            BenchWaveformType.RAMP -> {
                val p = (tSec * freqHz) % 1.0
                amplitude * (2.0 * p - 1.0)
            }
            BenchWaveformType.WHITE_NOISE -> {
                // Box-Muller simplifié
                val u1 = Random.nextDouble(0.001, 1.0)
                val u2 = Random.nextDouble(0.0, 1.0)
                amplitude * 0.4 * sqrt(-2.0 * ln(u1)) * cos(2.0 * PI * u2)
            }
            BenchWaveformType.BUTTON_BOUNCE -> {
                val cycle = tSec % 2.0
                when {
                    cycle < 0.08 -> if (((cycle * 180.0).toInt() % 2) == 0) amplitude else 0.0
                    cycle < 1.0 -> amplitude
                    cycle < 1.07 -> if (((cycle * 210.0).toInt() % 2) == 0) 0.0 else amplitude
                    else -> 0.0
                }
            }
            BenchWaveformType.THERMAL_DRIFT -> {
                25.0 + amplitude * 0.25 * (1.0 - kotlin.math.exp(-tSec * 0.08)) +
                    0.4 * sin(phase * 0.3) + faultIntensity * (Random.nextDouble(-0.4, 0.4))
            }
            BenchWaveformType.LIPO_BROWNOUT -> {
                val base = 12.2 - (tSec % 30.0) * 0.04
                val motorSpike = ((tSec % 4.0) in 1.2..1.75)
                val drop = if (motorSpike) (1.8 + 1.4 * faultIntensity) else 0.0
                base - drop + Random.nextDouble(-0.04, 0.04)
            }
            BenchWaveformType.PACKET_LOSS -> {
                val drop = Random.nextDouble() < (0.15 + 0.35 * faultIntensity)
                if (drop) Float.NaN.toDouble() else amplitude * sin(phase)
            }
        }
        return v.toFloat()
    }
}
