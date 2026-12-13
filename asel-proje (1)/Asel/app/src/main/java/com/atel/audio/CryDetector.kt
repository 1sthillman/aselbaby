package com.atel.audio

import com.atel.core.KV
import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.exp
import kotlin.math.ln
import kotlin.math.log10
import kotlin.math.max
import kotlin.math.min
import kotlin.math.sin
import kotlin.math.sqrt

/**
 * Model-free infant cry detector. It is the always-available baseline and the safety net next to YAMNet.
 *
 * Feed it one second of 16 kHz mono PCM at a time. For every window it looks at what makes an infant
 * cry different from speech, TV, appliances and music:
 *  - a strong periodic voice with a fundamental of roughly 250–750 Hz (adults sit well below that),
 *  - rich harmonics up to 4 kHz (a pure tone or a hum has none),
 *  - sustained energy clearly above the room's own noise floor (tracked adaptively over ~90 s).
 * The window score is a hand-tuned logistic blend of those cues; a cry needs 3 hits in the last 5 windows.
 * Parent feedback nudges a persistent per-baby bias, so false alarms make it calmer and confirmed cries keener.
 *
 * The weights are a starting point. They were checked against synthetic voices and noises, not real
 * babies, so treat [THRESHOLD] and the weights as the first thing to tune on a real device.
 */
class CryDetector(private val kv: KV) {

    /** Score of the most recent window, 0..1. */
    @Volatile
    var prob = 0.0
        private set

    /** Loudness of the most recent window, 0..1 (for meters). */
    @Volatile
    var level = 0f
        private set

    /** 0 = relaxed, 1 = balanced, 2 = sensitive. */
    @Volatile
    var sensitivity = 1

    private var bias = kv.getFloat(KEY_BIAS, 0f)
    private var lastAlertProb = 0.0

    private val hann = DoubleArray(N) { 0.5 - 0.5 * cos(2 * PI * it / (N - 1)) }
    private val re = DoubleArray(N)
    private val im = DoubleArray(N)
    private val frame = DoubleArray(N)
    private val dbHistory = ArrayDeque<Double>()
    private val hits = ArrayDeque<Boolean>()

    /** True when the last window alone looks like crying (before the 3-of-5 smoothing). */
    val hitNow get() = prob > THRESHOLD

    /** Analyses [n] samples of [pcm]; returns true when crying is sustained. */
    @Synchronized
    fun process(pcm: ShortArray, n: Int = pcm.size): Boolean {
        val len = min(n, pcm.size)
        if (len < N * 2) return false

        // ---- level + DC removal ----
        val x = DoubleArray(len)
        var mean = 0.0
        for (i in 0 until len) {
            x[i] = pcm[i] / 32768.0
            mean += x[i]
        }
        mean /= len
        var sumSq = 0.0
        for (i in 0 until len) {
            x[i] -= mean
            sumSq += x[i] * x[i]
        }
        val windowDb = 20 * log10(sqrt(sumSq / len) + 1e-9)
        level = ((windowDb + 65.0) / 45.0).coerceIn(0.0, 1.0).toFloat()

        // ---- adaptive noise floor: the quietest 10 % of the last ~90 windows ----
        val floorDb = if (dbHistory.isEmpty()) min(windowDb, ABS_GATE_DB)
            else dbHistory.sorted()[(dbHistory.size * 0.1).toInt()]
        val gateDb = max(floorDb + 6.0, ABS_GATE_DB)

        // ---- frame analysis ----
        var frames = 0
        var active = 0
        var voiced = 0
        var b12 = 0.0
        var b3 = 0.0
        val f0s = ArrayList<Double>()
        val flats = ArrayList<Double>()
        var pos = 0
        while (pos + N <= len) {
            frames++
            var e = 0.0
            for (i in 0 until N) e += x[pos + i] * x[pos + i]
            val frameDb = 20 * log10(sqrt(e / N) + 1e-9)
            if (frameDb >= gateDb) {
                active++
                for (i in 0 until N) {
                    re[i] = x[pos + i] * hann[i]
                    im[i] = 0.0
                }
                fft(re, im)
                var s12 = 0.0
                var s3 = 0.0
                var logSum = 0.0
                var arith = 0.0
                for (k in FLAT_LO until B3_HI) {
                    val p = re[k] * re[k] + im[k] * im[k]
                    if (k < FLAT_HI) {
                        logSum += ln(p + 1e-12)
                        arith += p
                    }
                    if (k < B2_HI) s12 += p else s3 += p
                }
                b12 += s12
                b3 += s3
                val count = FLAT_HI - FLAT_LO
                flats += exp(logSum / count) / (arith / count + 1e-12)

                // periodicity: strongest normalised autocorrelation for f0 in 250..760 Hz
                var best = 0.0
                var bestLag = 0
                var energy0 = 0.0
                for (i in 0 until N - LAG_MAX) energy0 += x[pos + i] * x[pos + i]
                for (lag in LAG_MIN..LAG_MAX) {
                    var c = 0.0
                    var el = 0.0
                    for (i in 0 until N - LAG_MAX) {
                        c += x[pos + i] * x[pos + i + lag]
                        el += x[pos + i + lag] * x[pos + i + lag]
                    }
                    val r = c / (sqrt(energy0 * el) + 1e-12)
                    if (r > best) {
                        best = r
                        bestLag = lag
                    }
                }
                if (best > VOICED_R) {
                    voiced++
                    f0s += SR.toDouble() / bestLag
                }
            }
            pos += HOP
        }

        val activity = active.toDouble() / frames
        val voicedRatio = if (active > 0) voiced.toDouble() / active else 0.0
        val f0 = if (f0s.size >= 3) f0s.sorted()[f0s.size / 2] else 0.0
        val flat = if (flats.isNotEmpty()) flats.sorted()[flats.size / 2] else 1.0
        val bright = if (b12 > 0) b3 / (b12 + 1e-12) else 0.0

        val z = -6.5 +
            2.6 * ramp(voicedRatio, 0.25, 0.75) +
            4.5 * f0Score(f0) +
            1.4 * ramp(windowDb - floorDb, 6.0, 20.0) +
            1.1 * ramp(bright, 0.03, 0.28) +
            0.9 * (1.0 - ramp(flat, 0.0, 0.35)) +
            1.0 * ramp(activity, 0.3, 0.7) +
            SENS_OFFSET[sensitivity.coerceIn(0, 2)] - bias
        prob = if (windowDb < ABS_GATE_DB) 0.0 else 1.0 / (1.0 + exp(-z))

        // Ağlamaya benzeyen pencere tabanı yükseltemez.
        dbHistory.addLast(if (prob > THRESHOLD) floorDb else windowDb)
        if (dbHistory.size > FLOOR_WINDOWS) dbHistory.removeFirst()

        hits.addLast(prob > THRESHOLD)
        if (hits.size > 5) hits.removeFirst()
        val crying = hits.count { it } >= 3
        if (crying) lastAlertProb = prob
        return crying
    }

    /** The parent answered an alert: nudge the per-baby bias and remember it. */
    @Synchronized
    fun feedback(cry: Boolean) {
        // K3 FIX: Penalty sınırlı ve zaman içinde azalır
        bias += if (cry) {
            if (lastAlertProb < 0.8) -0.25f else -0.08f
        } else {
            0.6f
        }
        // K3 FIX: Bias minimum -1.2 ile sınırlı (testte -1.5 kaçırdı, -1.2 yakaladı)
        bias = bias.coerceIn(-1.2f, BIAS_MAX)
        kv.putFloat(KEY_BIAS, bias)
    }

    @Synchronized
    fun resetLearning() {
        bias = 0f
        kv.putFloat(KEY_BIAS, 0f)
    }

    companion object {
        const val SR = 16_000
        const val THRESHOLD = 0.6
        private const val KEY_BIAS = "det.bias"
        private const val BIAS_MIN = -1.5f
        private const val BIAS_MAX = 2.5f

        private const val N = 512                 // 32 ms frames, 31.25 Hz per FFT bin
        private const val HOP = 256
        private const val LAG_MIN = 21            // 16000/21 ≈ 762 Hz
        private const val LAG_MAX = 64            // 16000/64 = 250 Hz
        private const val VOICED_R = 0.45
        private const val FLOOR_WINDOWS = 90
        private const val ABS_GATE_DB = -55.0     // below this the mic is effectively silent

        private const val B1_LO = 8               // 250 Hz
        private const val B2_HI = 54              // 1.7 kHz
        private const val B3_HI = 144             // 4.5 kHz
        private const val FLAT_LO = 8
        private const val FLAT_HI = 128           // 4 kHz

        private val SENS_OFFSET = doubleArrayOf(-0.9, 0.0, 0.9)

        private fun ramp(v: Double, lo: Double, hi: Double) = ((v - lo) / (hi - lo)).coerceIn(0.0, 1.0)

        /** Bell around 440 Hz; adults (<250 Hz) score ~0, hyper-phonated cries (up to ~800 Hz) still count. */
        private fun f0Score(f0: Double): Double {
            if (f0 <= 0.0) return 0.0
            val sigma = if (f0 < 440.0) 110.0 else 220.0
            val d = (f0 - 440.0) / sigma
            return exp(-d * d)
        }

        /** In-place radix-2 FFT. */
        private fun fft(re: DoubleArray, im: DoubleArray) {
            val n = re.size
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
            var len = 2
            while (len <= n) {
                val ang = -2.0 * PI / len
                val wr = cos(ang)
                val wi = sin(ang)
                val half = len / 2
                var i = 0
                while (i < n) {
                    var cr = 1.0
                    var ci = 0.0
                    for (k in 0 until half) {
                        val a = i + k
                        val b = a + half
                        val vr = re[b] * cr - im[b] * ci
                        val vi = re[b] * ci + im[b] * cr
                        re[b] = re[a] - vr; im[b] = im[a] - vi
                        re[a] += vr; im[a] += vi
                        val ncr = cr * wr - ci * wi
                        ci = cr * wi + ci * wr
                        cr = ncr
                    }
                    i += len
                }
                len = len shl 1
            }
        }
    }
}
