package com.atel.service

import android.app.*
import android.content.Context
import android.content.Intent
import android.net.wifi.WifiManager
import android.os.PowerManager
import com.atel.MainActivity
import com.atel.data.AselDatabase
import com.atel.data.CryEvent
import com.atel.data.DailyStats
import com.atel.ui.MascotView.Mood
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.launch
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

/** Servisin ekrana bildirdiği anlık durum. */
object Hub {
    @Volatile var mood = Mood.SLEEP
    @Volatile var head = "Asel uyuyor"
    @Volatile var sub = "İzlemeyi başlatmak için dokunun"
    @Volatile var level = 0f
    @Volatile var alarm = false
    @Volatile var connected = false
    @Volatile var battery = -1
    @Volatile var charging = false
    @Volatile var micSilent = false
    @Volatile var running = false
    @Volatile var lullabyPlaying = false
    @Volatile var autoListening = false // Otomatik dinleme aktif mi?

    fun set(m: Mood, h: String, s: String = "") {
        mood = m
        head = h
        sub = s
    }
}

private val dbScope = CoroutineScope(SupervisorJob() + Dispatchers.IO)

/** Ağlama olayını Room veritabanına ve günlük istatistiklere kaydeder. */
fun Context.recordCryEventToDb(probability: Float, durationSec: Int = 15) {
    val appCtx = applicationContext
    dbScope.launch {
        runCatching {
            val db = AselDatabase.getInstance(appCtx)
            db.cryEventDao().insertEvent(
                CryEvent(
                    timestamp = System.currentTimeMillis(),
                    probability = probability.coerceIn(0f, 1f),
                    duration = durationSec
                )
            )
            val today = SimpleDateFormat("yyyy-MM-dd", Locale.getDefault()).format(Date())
            val existing = db.dailyStatsDao().getStatsByDate(today)
            val newCount = (existing?.cryCount ?: 0) + 1
            val newTotalSec = (existing?.totalCryDuration ?: 0) + durationSec
            val avgSec = if (newCount > 0) newTotalSec / newCount else 0
            db.dailyStatsDao().insertStats(
                DailyStats(
                    date = today,
                    cryCount = newCount,
                    totalCryDuration = newTotalSec,
                    totalDurationMinutes = (newTotalSec / 60).coerceAtLeast(if (newTotalSec > 0) 1 else 0),
                    averageCryDuration = avgSec,
                    averageDurationMinutes = (avgSec / 60).coerceAtLeast(if (avgSec > 0) 1 else 0),
                    longestCryDuration = maxOf(existing?.longestCryDuration ?: 0, durationSec)
                )
            )
        }
    }
}

fun Service.notice(
    channel: String,
    title: String,
    text: String = "",
    fullScreenIntent: PendingIntent? = null
): Notification {
    val notificationManager = getSystemService(NotificationManager::class.java)

    val importance = if (channel == "baby_cry") {
        NotificationManager.IMPORTANCE_HIGH
    } else {
        NotificationManager.IMPORTANCE_LOW
    }

    notificationManager.createNotificationChannel(
        NotificationChannel(channel, "ASEL Servis", importance).apply {
            description = "ASEL bebek monitörü servis bildirimleri"
            setShowBadge(channel == "baby_cry")
            if (channel == "baby_cry") {
                enableVibration(true)
                enableLights(true)
                lightColor = android.graphics.Color.RED
            }
        }
    )

    val openIntent = Intent(this, MainActivity::class.java).apply {
        flags = Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP
    }
    val openPendingIntent = PendingIntent.getActivity(
        this, 0, openIntent, PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT
    )

    val stopIntent = Intent(this, this::class.java).apply {
        action = "STOP_SERVICE"
    }
    val stopPendingIntent = PendingIntent.getService(
        this, 1, stopIntent, PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT
    )

    return Notification.Builder(this, channel)
        .setSmallIcon(android.R.drawable.ic_lock_idle_alarm)
        .setContentTitle(title)
        .setContentText(if (text.isNotEmpty()) text else "ASEL çalışıyor")
        .setContentIntent(openPendingIntent)
        .setOngoing(channel != "baby_cry")
        .addAction(
            Notification.Action.Builder(
                null,
                "Durdur",
                stopPendingIntent
            ).build()
        )
        .setStyle(Notification.BigTextStyle().bigText(if (text.isNotEmpty()) text else "ASEL çalışıyor"))
        .apply {
            fullScreenIntent?.let {
                setFullScreenIntent(it, true)
                setPriority(Notification.PRIORITY_HIGH)
                setCategory(Notification.CATEGORY_ALARM)
            }
        }
        .build()
}

/** Gece boyunca işlemci ve Wi-Fi uyanık kalır; dönen işlev kilitleri bırakır. */
@Suppress("DEPRECATION")
fun Context.stayAwake(): () -> Unit {
    val cpu = getSystemService(PowerManager::class.java).newWakeLock(PowerManager.PARTIAL_WAKE_LOCK, "atel:cpu")
    val wifi = applicationContext.getSystemService(WifiManager::class.java)
        .createWifiLock(WifiManager.WIFI_MODE_FULL_HIGH_PERF, "atel:wifi")
    cpu.acquire(); wifi.acquire()
    return { cpu.release(); wifi.release() }
}
