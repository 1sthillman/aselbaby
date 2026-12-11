package com.atel.core

/** Küçük, platformdan bağımsız anahtar-değer deposu. Testlerde [MemoryKV] kullanılır. */
interface KV {
    fun getFloat(key: String, def: Float): Float
    fun putFloat(key: String, value: Float)
    fun getInt(key: String, def: Int): Int
    fun putInt(key: String, value: Int)
    fun getLong(key: String, def: Long): Long
    fun putLong(key: String, value: Long)
    fun getBoolean(key: String, def: Boolean): Boolean
    fun putBoolean(key: String, value: Boolean)
    fun getString(key: String, def: String?): String?
    fun putString(key: String, value: String?)
    fun remove(key: String)
}

/** Bellekte tutan uygulama; testler ve önizlemeler için. */
class MemoryKV : KV {
    private val m = HashMap<String, Any?>()

    @Synchronized private fun <T> get(k: String, d: T): T {
        @Suppress("UNCHECKED_CAST")
        return if (m.containsKey(k)) (m[k] as? T ?: d) else d
    }

    @Synchronized private fun put(k: String, v: Any?) { if (v == null) m.remove(k) else m[k] = v }

    override fun getFloat(key: String, def: Float) = get(key, def)
    override fun putFloat(key: String, value: Float) = put(key, value)
    override fun getInt(key: String, def: Int) = get(key, def)
    override fun putInt(key: String, value: Int) = put(key, value)
    override fun getLong(key: String, def: Long) = get(key, def)
    override fun putLong(key: String, value: Long) = put(key, value)
    override fun getBoolean(key: String, def: Boolean) = get(key, def)
    override fun putBoolean(key: String, value: Boolean) = put(key, value)
    override fun getString(key: String, def: String?) = get(key, def)
    override fun putString(key: String, value: String?) = put(key, value)
    @Synchronized override fun remove(key: String) { m.remove(key) }
}
