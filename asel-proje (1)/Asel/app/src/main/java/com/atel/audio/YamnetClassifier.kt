package com.atel.audio

import android.content.Context
import org.tensorflow.lite.Interpreter // LiteRT paketinde de aynı paket adı
import java.nio.ByteBuffer
import java.nio.ByteOrder

/** assets/yamnet.tflite üzerinde [MlClassifier]. Model yoksa [open] null döner, motor DSP ile çalışır. */
class YamnetClassifier private constructor(private val tfl: Interpreter, private val sc: Int, private val em: Int) : MlClassifier {
    private val input = buffer(SAMPLES * 4)
    private val outputs: Map<Int, ByteBuffer> =
        (0 until tfl.outputTensorCount).associateWith { buffer(tfl.getOutputTensor(it).numBytes()) }
    private var closed = false

    @Synchronized
    override fun classify(pcm: ShortArray, n: Int): MlResult? {
        val len = minOf(n, pcm.size)
        if (closed || len < SAMPLES) return null
        input.clear()
        for (i in len - SAMPLES until len) input.putFloat(pcm[i] / 32768f) // SON pencere
        input.rewind()
        outputs.values.forEach { it.clear() }
        return runCatching {
            tfl.runForMultipleInputsOutputs(arrayOf<Any>(input), HashMap<Int, Any>(outputs))
            val s = floats(sc, 521)
            MlResult(
                cry = maxOf(s[19], s[20], s[21]).toDouble(),
                joy = maxOf(s[4], s[13], s[14], s[15]).toDouble(), // agulama ve gülme
                features = if (em >= 0) floats(em, 1024) else s,
            )
        }.getOrNull()
    }

    private fun floats(i: Int, size: Int) = FloatArray(size).also {
        val b = outputs.getValue(i); b.rewind(); b.asFloatBuffer().get(it)
    }

    @Synchronized
    override fun close() { if (!closed) { closed = true; tfl.close() } }

    companion object {
        private const val SAMPLES = 15_600
        private fun buffer(bytes: Int) = ByteBuffer.allocateDirect(bytes).order(ByteOrder.nativeOrder())

        fun open(ctx: Context): YamnetClassifier? = runCatching {
            val bytes = ctx.assets.open("yamnet.tflite").use { it.readBytes() }
            val t = Interpreter(buffer(bytes.size).apply { put(bytes); rewind() })
            val sizes = (0 until t.outputTensorCount).map { t.getOutputTensor(it).shape().last() }
            val sc = sizes.indexOf(521)
            if (sc < 0) { t.close(); null } else YamnetClassifier(t, sc, sizes.indexOf(1024))
        }.getOrNull()
    }
}
