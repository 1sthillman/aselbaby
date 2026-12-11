package com.atel.core

enum class Role { NONE, BABY, PARENT }

class AselSettings(private val kv: KV) {
    var role: Role
        get() = runCatching { Role.valueOf(kv.getString("role", null)!!) }.getOrDefault(Role.NONE)
        set(v) = kv.putString("role", v.name)

    var code: String?
        get() = kv.getString("code", null)
        set(v) = kv.putString("code", v)

    var wantRunning: Boolean
        get() = kv.getBoolean("run", false)
        set(v) = kv.putBoolean("run", v)

    val autoStart get() = kv.getBoolean("auto", true)

    val isBabyMode: Boolean
        get() = role == Role.BABY

    var sensitivity: Float
        get() = kv.getFloat("sensitivity", 0.5f)
        set(v) = kv.putFloat("sensitivity", v.coerceIn(0f, 1f))

    val sensitivityLevel: Int
        get() = when {
            sensitivity < 0.34f -> 0
            sensitivity < 0.67f -> 1
            else -> 2
        }

    var notificationsEnabled: Boolean
        get() = kv.getBoolean("notifications", true)
        set(v) = kv.putBoolean("notifications", v)

    var soundEnabled: Boolean
        get() = kv.getBoolean("sound", true)
        set(v) = kv.putBoolean("sound", v)

    var vibrationEnabled: Boolean
        get() = kv.getBoolean("vibration", true)
        set(v) = kv.putBoolean("vibration", v)

    var darkModeEnabled: Boolean
        get() = kv.getBoolean("dark_mode", false)
        set(v) = kv.putBoolean("dark_mode", v)

    /** Varsayılan KAPALI: bebek ağladığında otomatik ninni çalma */
    var autoLullabyOnCry: Boolean
        get() = kv.getBoolean("auto_lullaby_on_cry", false)
        set(v) = kv.putBoolean("auto_lullaby_on_cry", v)

    var lullabyVolume: Float
        get() = kv.getFloat("lullaby_volume", 0.55f)
        set(v) = kv.putFloat("lullaby_volume", v.coerceIn(0.05f, 1f))

    /** "default" veya "custom" */
    var selectedLullabyType: String
        get() = kv.getString("lullaby_type", "default") ?: "default"
        set(v) = kv.putString("lullaby_type", v)

    var selectedLullabyName: String
        get() = kv.getString("lullaby_name", "Dahili Ninni") ?: "Dahili Ninni"
        set(v) = kv.putString("lullaby_name", v)

    var customLullabyPath: String?
        get() = kv.getString("custom_lullaby_path", null)
        set(v) = kv.putString("custom_lullaby_path", v)

    var pendingAudioSync: Boolean
        get() = kv.getBoolean("pending_audio_sync", false)
        set(v) = kv.putBoolean("pending_audio_sync", v)

    /** Ağlama algılandığında otomatik canlı dinleme başlat */
    var autoListenOnCry: Boolean
        get() = kv.getBoolean("auto_listen_on_cry", true)
        set(v) = kv.putBoolean("auto_listen_on_cry", v)
}
