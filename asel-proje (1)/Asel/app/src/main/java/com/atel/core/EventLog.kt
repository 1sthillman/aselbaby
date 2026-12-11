package com.atel.core

/** Gece günlüğündeki bir olay. */
data class AselEvent(val ts: Long, val type: Type, val prob: Int, val feedback: Feedback) {
    enum class Type { CRY, LOST, MIC, BATTERY }
    enum class Feedback { NONE, CONFIRMED, FALSE_ALARM }
}

/** Sınırlı boyutlu olay günlüğü. Tek satır = tek olay. */
class EventLog(private val kv: KV, private val cap: Int = 300) {

    @Synchronized
    fun add(type: AselEvent.Type, prob: Float, ts: Long = System.currentTimeMillis()): AselEvent {
        val e = AselEvent(ts, type, (prob * 100).toInt().coerceIn(0, 100), AselEvent.Feedback.NONE)
        val all = readAll().toMutableList().apply { add(e) }
        write(if (all.size > cap) all.subList(all.size - cap, all.size) else all)
        return e
    }

    @Synchronized
    fun setLatestCryFeedback(fb: AselEvent.Feedback) {
        val all = readAll().toMutableList()
        val i = all.indexOfLast { it.type == AselEvent.Type.CRY }
        if (i < 0) return
        all[i] = all[i].copy(feedback = fb)
        write(all)
    }

    @Synchronized
    fun list(): List<AselEvent> = readAll().asReversed()

    @Synchronized
    fun countSince(since: Long, type: AselEvent.Type = AselEvent.Type.CRY): Int =
        readAll().count { it.ts >= since && it.type == type && it.feedback != AselEvent.Feedback.FALSE_ALARM }

    @Synchronized
    fun clear() = kv.remove(KEY)

    private fun readAll(): List<AselEvent> {
        val raw = kv.getString(KEY, null) ?: return emptyList()
        return raw.lineSequence().mapNotNull { parse(it) }.toList()
    }

    private fun write(list: List<AselEvent>) =
        kv.putString(KEY, list.joinToString("\n") { "${it.ts},${it.type.name},${it.prob},${it.feedback.name}" })

    private fun parse(line: String): AselEvent? {
        val p = line.split(',')
        if (p.size != 4) return null
        return runCatching {
            AselEvent(p[0].toLong(), AselEvent.Type.valueOf(p[1]), p[2].toInt(), AselEvent.Feedback.valueOf(p[3]))
        }.getOrNull()
    }

    private companion object { const val KEY = "log.v1" }
}
