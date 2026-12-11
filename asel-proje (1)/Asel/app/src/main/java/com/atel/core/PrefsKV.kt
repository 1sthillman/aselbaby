package com.atel.core

import android.content.Context

class PrefsKV(context: Context) : KV {
    private val p = context.applicationContext.getSharedPreferences("atel", Context.MODE_PRIVATE)
    override fun getFloat(key: String, def: Float) = p.getFloat(key, def)
    override fun putFloat(key: String, value: Float) = p.edit().putFloat(key, value).apply()
    override fun getInt(key: String, def: Int) = p.getInt(key, def)
    override fun putInt(key: String, value: Int) = p.edit().putInt(key, value).apply()
    override fun getLong(key: String, def: Long) = p.getLong(key, def)
    override fun putLong(key: String, value: Long) = p.edit().putLong(key, value).apply()
    override fun getBoolean(key: String, def: Boolean) = p.getBoolean(key, def)
    override fun putBoolean(key: String, value: Boolean) = p.edit().putBoolean(key, value).apply()
    override fun getString(key: String, def: String?) = p.getString(key, def)
    override fun putString(key: String, value: String?) = p.edit().putString(key, value).apply()
    override fun remove(key: String) = p.edit().remove(key).apply()
}
