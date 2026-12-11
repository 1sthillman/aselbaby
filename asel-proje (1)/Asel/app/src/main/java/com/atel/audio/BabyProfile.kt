package com.atel.audio

import com.atel.core.KV
import java.nio.ByteBuffer
import java.util.Base64
import kotlin.math.max
import kotlin.math.sqrt

/** Bebeğe özel profil: onaylanan ve yanlış alarm denen seslerin özellik ortalamaları. */
class BabyProfile(private val kv: KV) {
    private var pos = load(K_POS)
    private var neg = load(K_NEG)
    private var posN = kv.getInt(K_POS_N, 0)
    private var negN = kv.getInt(K_NEG_N, 0)

    val negativeSamples get() = negN
    val positiveSamples get() = posN

    @Synchronized
    fun rejects(f: FloatArray, mlCry: Double): Boolean {
        val n = neg ?: return false
        if (negN < MIN_NEG || n.size != f.size || mlCry >= NEVER_REJECT_ABOVE) return false
        val cn = cosine(f, n)
        val cp = pos?.takeIf { it.size == f.size }?.let { cosine(f, it) } ?: 0.0
        return cn > REJECT_COS && cn > cp + MARGIN
    }

    @Synchronized
    fun learn(f: FloatArray, isCry: Boolean) {
        if (isCry) {
            pos = mix(pos, posN, f); posN++
            kv.putString(K_POS, encode(pos!!)); kv.putInt(K_POS_N, posN)
        } else {
            neg = mix(neg, negN, f); negN++
            kv.putString(K_NEG, encode(neg!!)); kv.putInt(K_NEG_N, negN)
        }
    }

    @Synchronized
    fun reset() {
        pos = null; neg = null; posN = 0; negN = 0
        kv.remove(K_POS); kv.remove(K_NEG); kv.remove(K_POS_N); kv.remove(K_NEG_N)
    }

    private fun mix(old: FloatArray?, n: Int, e: FloatArray): FloatArray {
        if (old == null || old.size != e.size) return e.copyOf()
        val a = max(MIN_ALPHA, 1f / (n + 1))
        return FloatArray(e.size) { (1 - a) * old[it] + a * e[it] }
    }

    private fun load(k: String): FloatArray? = try {
        kv.getString(k, null)?.let { s ->
            val bb = ByteBuffer.wrap(Base64.getDecoder().decode(s))
            FloatArray(bb.remaining() / 4) { bb.getFloat() }
        }
    } catch (_: Exception) {
        null
    }

    private fun encode(v: FloatArray): String {
        val bb = ByteBuffer.allocate(v.size * 4)
        for (f in v) bb.putFloat(f)
        return Base64.getEncoder().encodeToString(bb.array())
    }

    // TAMAMLANDI: mesajda kesilen kısım
    private fun cosine(a: FloatArray, b: FloatArray): Double {
        var d = 0.0; var x = 0.0; var y = 0.0
        for (i in a.indices) { d += a[i] * b[i]; x += a[i] * a[i]; y += b[i] * b[i] }
        return d / (sqrt(x * y) + 1e-9)
    }

    companion object {
        const val MIN_NEG = 2
        const val REJECT_COS = 0.90
        const val MARGIN = 0.05
        const val NEVER_REJECT_ABOVE = 0.85
        private const val MIN_ALPHA = 0.2f
        private const val K_POS = "prof.pos"
        private const val K_NEG = "prof.neg"
        private const val K_POS_N = "prof.posN"
        private const val K_NEG_N = "prof.negN"
    }
}
