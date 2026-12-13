package com.atel.audio

import com.atel.core.KV

class MlResult(val cry: Double, val joy: Double, val features: FloatArray)

interface MlClassifier : AutoCloseable {
    fun classify(pcm: ShortArray, n: Int): MlResult?
}

/** Karar motoru: DSP dedektörü + (varsa) YAMNet + bebeğe özel profil. */
class CryEngine(
    kv: KV,
    private val ml: MlClassifier?,
    val detector: CryDetector = CryDetector(kv),
    val profile: BabyProfile = BabyProfile(kv),
    private val clock: () -> Long = System::currentTimeMillis,
) : AutoCloseable {

    class Verdict(val crying: Boolean, val notify: Boolean, val prob: Float, val level: Float)

    val usesModel get() = ml != null

    var sensitivity: Int
        get() = detector.sensitivity
        set(v) { detector.sensitivity = v.coerceIn(0, 2) }

    private val hits = ArrayDeque<Boolean>()
    private var lastFeatures: FloatArray? = null
    private var lastNotify = 0L
    private var dspFired = false
    
    // K2 FIX: Lullaby flag - externally set when music is playing
    @Volatile
    var lullabyPlaying = false

    @Synchronized
    fun process(pcm: ShortArray, n: Int = pcm.size): Verdict {
        // K2 FIX: Lullaby aktifken crying detection devre dışı
        if (lullabyPlaying) {
            // Update level for meters but don't detect crying
            detector.process(pcm, n)
            return Verdict(crying = false, notify = false, prob = 0f, level = detector.level)
        }
        val dspCrying = detector.process(pcm, n)
        val r = ml?.classify(pcm, n)

        val crying: Boolean
        val shown: Double
        if (r == null) {
            crying = dspCrying
            shown = detector.prob
        } else {
            val mlHit = r.cry > mlThreshold() && r.cry > r.joy
            val dspSure = detector.prob > DSP_SURE
            val hit = (mlHit || dspSure) && !profile.rejects(r.features, r.cry)
            if (hit) { lastFeatures = r.features; dspFired = dspSure }
            hits.addLast(hit); if (hits.size > 5) hits.removeFirst()
            crying = hits.count { it } >= 3
            shown = maxOf(r.cry, detector.prob * 0.5)
        }

        val now = clock()
        val notify = crying && now - lastNotify > RENOTIFY_MS
        if (notify) lastNotify = now
        return Verdict(crying, notify, shown.toFloat().coerceIn(0f, 1f), detector.level)
    }

    @Synchronized
    fun feedback(cry: Boolean) {
        if (ml == null || dspFired) detector.feedback(cry)
        lastFeatures?.let { profile.learn(it, cry) }
    }

    @Synchronized
    fun resetLearning() {
        detector.resetLearning(); profile.reset(); lastFeatures = null
    }

    // TAMAMLANDI: mesajda kesilen kısım; eşikler başlangıç değeridir
    private fun mlThreshold() = when (sensitivity) { 0 -> 0.55; 2 -> 0.28; else -> 0.4 }

    override fun close() { ml?.close() }

    private companion object {
        const val DSP_SURE = 0.85
        const val RENOTIFY_MS = 15_000L
    }
}
