package com.atel.audio

import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.cos
import kotlin.math.exp
import kotlin.math.ln
import kotlin.math.log10
import kotlin.math.log2
import kotlin.math.max
import kotlin.math.min
import kotlin.math.pow
import kotlin.math.sin
import kotlin.math.sqrt

/** Bir pencerenin (≈1 sn) özet ölçümleri. */
class Analysis(
    val windowDb: Double,
    /** Eşiği geçen çerçevelerin oranı. */
    val activity: Double,
    /** Aktif çerçeveler içinde belirgin perdeli (sesli) olanların oranı. */
    val voicedRatio: Double,
    /** Medyan temel frekans (Hz); yoksa 0. */
    val f0: Double,
    /** Pencere içindeki f0 oynaması (yarım ton, standart sapma). */
    val f0Spread: Double,
    /** Spektral düzlük (0 = çok tonal, 1 = gürültü). */
    val flatness: Double,
    /** 1.7–4.5 kHz enerjisinin 0.25–1.7 kHz'e oranı. */
    val brightness: Double,
    /** Aktif çerçevelerde ortalama özilinti tepe değeri. */
    val harmonicity: Double,
    /** Ortalama güç spektrumundan 24 bantlık, ortalaması çıkarılmış log-mel (ses şiddetinden bağımsız). */
    val mel: FloatArray,
)

/**
 * Çerçeve tabanlı ses analizi. Platformdan bağımsızdır (JVM'de test edilir).
 * 16 kHz tek kanal PCM bekler. Tek iş parçacığından kullanın.
 */
class FeatureExtractor {
    private val hann = DoubleArray(N) { 0.5 - 0.5 * cos(2 * PI * it / (N - 1)) }
    private val re = DoubleArray(N)
    private val im = DoubleArray(N)

    /** [x] DC'si alınmış, -1..1 aralığında örnekler. [gateDb] altındaki çerçeveler sessiz sayılır. */
    fun analyse(x: DoubleArray, len: Int, windowDb: Double, gateDb: Double): Analysis {
        var frames = 0
        var active = 0
        var voiced = 0
        var b12 = 0.0
        var b3 = 0.0
        var rSum = 0.0
        val f0s = ArrayList<Double>()
        val flats = ArrayList<Double>()
        val meanPow = DoubleArray(N / 2 + 1)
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
                for (k in 0..N / 2) {
                    val p = re[k] * re[k] + im[k] * im[k]
                    meanPow[k] += p
                    if (k in FLAT_LO until FLAT_HI) {
                        logSum += ln(p + 1e-12)
                        arith += p
                    }
                    if (k in B1_LO until B2_HI) s12 += p else if (k in B2_HI until B3_HI) s3 += p
                }
                b12 += s12
                b3 += s3
                val count = FLAT_HI - FLAT_LO
                flats += exp(logSum / count) / (arith / count + 1e-12)

                // Periyodiklik: 250–762 Hz arası f0 için normalleştirilmiş özilinti.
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
                rSum += best
                if (best > VOICED_R) {
                    voiced++
                    f0s += SR.toDouble() / bestLag
                }
            }
            pos += HOP
        }

        val f0 = if (f0s.size >= 3) f0s.sorted()[f0s.size / 2] else 0.0
        var spread = 0.0
        if (f0s.size >= 3 && f0 > 0) {
            val st = f0s.map { 12 * log2(it / f0) }
            val m = st.average()
            spread = sqrt(st.sumOf { (it - m) * (it - m) } / st.size)
        }
        return Analysis(
            windowDb = windowDb,
            activity = if (frames > 0) active.toDouble() / frames else 0.0,
            voicedRatio = if (active > 0) voiced.toDouble() / active else 0.0,
            f0 = f0,
            f0Spread = spread,
            flatness = if (flats.isNotEmpty()) flats.sorted()[flats.size / 2] else 1.0,
            brightness = if (b12 > 0) b3 / (b12 + 1e-12) else 0.0,
            harmonicity = if (active > 0) rSum / active else 0.0,
            mel = if (active > 0) logMel(meanPow, active) else FloatArray(MEL_BANDS),
        )
    }

    private fun logMel(power: DoubleArray, frames: Int): FloatArray {
        val out = FloatArray(MEL_BANDS)
        var mean = 0.0
        for (b in 0 until MEL_BANDS) {
            val lo = MEL_EDGES[b]
            val mid = MEL_EDGES[b + 1]
            val hi = MEL_EDGES[b + 2]
            var s = 0.0
            var wsum = 0.0
            for (k in lo..hi) {
                val w = if (k <= mid) (k - lo + 1.0) / (mid - lo + 1.0) else (hi - k + 1.0) / (hi - mid + 1.0)
                s += w * power[k] / frames
                wsum += w
            }
            val v = ln(s / max(wsum, 1e-9) + 1e-10)
            out[b] = v.toFloat()
            mean += v
        }
        mean /= MEL_BANDS
        for (b in 0 until MEL_BANDS) out[b] = (out[b] - mean).toFloat()
        return out
    }

    companion object {
        const val SR = 16_000
        const val N = 512                 // 32 ms, FFT bin = 31.25 Hz
        const val HOP = 256
        const val LAG_MIN = 21            // 762 Hz
        const val LAG_MAX = 64            // 250 Hz
        const val VOICED_R = 0.45
        const val B1_LO = 8               // 250 Hz
        const val B2_HI = 54              // 1.7 kHz
        const val B3_HI = 144             // 4.5 kHz
        const val FLAT_LO = 8
        const val FLAT_HI = 128           // 4 kHz
        const val MEL_BANDS = 24

        private val MEL_EDGES: IntArray = run {
            fun mel(f: Double) = 2595 * log10(1 + f / 700)
            fun inv(m: Double) = 700 * (10.0.pow(m / 2595) - 1)
            val lo = mel(125.0)
            val hi = mel(7500.0)
            IntArray(MEL_BANDS + 2) {
                val f = inv(lo + (hi - lo) * it / (MEL_BANDS + 1))
                (f / (SR.toDouble() / N)).toInt().coerceIn(1, N / 2)
            }.also { for (i in 1 until it.size) if (it[i] <= it[i - 1]) it[i] = min(it[i - 1] + 1, N / 2) }
        }

        fun cosine(a: FloatArray, b: FloatArray): Double {
            var d = 0.0
            var x = 0.0
            var y = 0.0
            for (i in a.indices) { d += a[i] * b[i]; x += a[i] * a[i]; y += b[i] * b[i] }
            return d / (sqrt(x * y) + 1e-9)
        }

        /** Yerinde radix-2 FFT. */
        fun fft(re: DoubleArray, im: DoubleArray) {
            val n = re.size
            var j = 0
            for (i in 1 until n) {
                var bit = n shr 1
                while (j and bit != 0) { j = j xor bit; bit = bit shr 1 }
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
