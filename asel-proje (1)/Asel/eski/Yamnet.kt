package com.bebekizle

import android.content.Context
import android.content.SharedPreferences
import org.tensorflow.lite.Interpreter
import java.nio.ByteBuffer
import java.nio.ByteOrder
import kotlin.math.sqrt

/**
 * YAMNet (assets/yamnet.tflite). Çıkış tensörlerini boyutuna göre bulur: 521 = sınıf skorları, 1024 = embedding.
 * Model yoksa/yüklenemezse ok=false olur ve uygulama DSP dedektörüne düşer.
 */
class Yamnet(ctx: Context) {
    class Out(val cry: Double, val emb: FloatArray?)

    private var tfl: Interpreter? = null
    private var sc = -1
    private var em = -1
    val ok get() = tfl != null && sc >= 0

    init {
        try {
            val bytes = ctx.assets.open("yamnet.tflite").use { it.readBytes() }
            val mb = ByteBuffer.allocateDirect(bytes.size).order(ByteOrder.nativeOrder()).apply { put(bytes); rewind() }
            val t = Interpreter(mb)
            for (i in 0 until t.outputTensorCount) when (t.getOutputTensor(i).shape().last()) {
                521 -> sc = i
                1024 -> em = i
            }
            tfl = t
        } catch (_: Exception) {}
    }

    /** 15600 örnek (0,975 sn, 16 kHz) işler. Ağlama skoru = max(Crying/sobbing 19, Baby cry 20, Whimper 21). */
    @Synchronized
    fun run(pcm: ShortArray): Out? {
        val t = tfl ?: return null
        if (pcm.size < 15600) return null
        val inp = ByteBuffer.allocateDirect(15600 * 4).order(ByteOrder.nativeOrder())
        for (i in 0 until 15600) inp.putFloat(pcm[i] / 32768f)
        inp.rewind()
        val outs = HashMap<Int, Any>()
        val bufs = (0 until t.outputTensorCount).map { i ->
            ByteBuffer.allocateDirect(t.getOutputTensor(i).numBytes()).order(ByteOrder.nativeOrder()).also { outs[i] = it }
        }
        return try {
            t.runForMultipleInputsOutputs(arrayOf<Any>(inp), outs)
            val s = FloatArray(521).also { bufs[sc].rewind(); bufs[sc].asFloatBuffer().get(it) }
            val e = if (em >= 0) FloatArray(1024).also { bufs[em].rewind(); bufs[em].asFloatBuffer().get(it) } else null
            Out(maxOf(s[19], s[20], s[21]).toDouble(), e)
        } catch (_: Exception) { null }
    }
}

/**
 * Bebeğe özel profil (few-shot, eğitim yok): ebeveynin "✅ Ağlıyor" dediği seslerin embedding ortalaması = pozitif prototip,
 * "❌ Yanlış alarm" dediklerinin ortalaması = negatif prototip. Güvenlik gereği YALNIZCA negatife çok benzeyen
 * ve pozitiften daha çok ona benzeyen sesler bastırılır; kaçırılan ağlama, yanlış alarmdan kötüdür.
 */
class BabyProfile(private val prefs: SharedPreferences) {
    private var pos = load("pos")
    private var neg = load("neg")

    private fun load(k: String) = prefs.getString(k, null)?.split(',')?.map { it.toFloat() }?.toFloatArray()

    private fun cos(a: FloatArray, b: FloatArray): Double {
        var d = 0.0; var x = 0.0; var y = 0.0
        for (i in a.indices) { d += a[i] * b[i]; x += a[i] * a[i]; y += b[i] * b[i] }
        return d / (sqrt(x * y) + 1e-9)
    }

    private fun ema(old: FloatArray?, e: FloatArray) =
        if (old == null) e.copyOf() else FloatArray(e.size) { 0.7f * old[it] + 0.3f * e[it] }

    @Synchronized
    fun rejects(e: FloatArray): Boolean {
        val n = neg ?: return false
        val cn = cos(e, n)
        val cp = pos?.let { cos(e, it) } ?: 0.0
        return cn > 0.85 && cn > cp
    }

    @Synchronized
    fun learn(e: FloatArray, isCry: Boolean) {
        if (isCry) pos = ema(pos, e) else neg = ema(neg, e)
        prefs.edit().putString(if (isCry) "pos" else "neg", (if (isCry) pos else neg)!!.joinToString(",")).apply()
    }
}
