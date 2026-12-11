package com.bebekizle

import android.app.*
import android.content.Intent
import android.content.pm.ServiceInfo
import android.media.*
import android.net.Uri
import android.net.nsd.NsdManager
import android.net.nsd.NsdServiceInfo
import android.net.wifi.WifiManager
import android.os.*
import java.io.DataInputStream
import java.io.IOException
import java.net.InetSocketAddress
import java.net.Socket
import java.util.concurrent.CountDownLatch
import java.util.concurrent.TimeUnit
import java.util.concurrent.atomic.AtomicReference

/**
 * Ebeveyn telefonu: bebek telefonunu bulur (mDNS → son IP → hotspot geçidi), bağlanır, kalp atışını izler.
 * Ağlama VEYA bağlantı kopması VEYA mikrofon sessizliği = kilit ekranında tam ekran + alarm kanalından yüksek sesli alarm.
 */
class ParentService : Service() {
    @Volatile private var run = false
    @Volatile private var lastHost: String? = null
    @Volatile private var lastSeen = 0L
    @Volatile private var lost = false
    private var sock: Socket? = null
    private var player: MediaPlayer? = null
    private var wake: PowerManager.WakeLock? = null
    private var wifi: WifiManager.WifiLock? = null
    private lateinit var nm: NotificationManager

    override fun onBind(i: Intent?): IBinder? = null

    override fun onStartCommand(i: Intent?, f: Int, id: Int): Int {
        when (i?.action) {
            "YES" -> { feedback(true); stopAlarm() }
            "NO" -> { feedback(false); stopAlarm() }
            "STOP" -> stopAlarm()
            else -> if (!run) boot()
        }
        return START_STICKY
    }

    private fun boot() {
        run = true; lastSeen = now()
        nm = getSystemService(NotificationManager::class.java)
        nm.createNotificationChannel(NotificationChannel("watch", "Bağlantı durumu", NotificationManager.IMPORTANCE_LOW))
        nm.createNotificationChannel(NotificationChannel("alarm", "Bebek alarmı", NotificationManager.IMPORTANCE_HIGH).apply {
            setSound(null, null); setBypassDnd(true); lockscreenVisibility = Notification.VISIBILITY_PUBLIC })
        startForeground(2, watch("Bebek telefonu aranıyor…"), ServiceInfo.FOREGROUND_SERVICE_TYPE_CONNECTED_DEVICE)
        wake = (getSystemService(POWER_SERVICE) as PowerManager).newWakeLock(PowerManager.PARTIAL_WAKE_LOCK, "bebek:link").apply { acquire() }
        @Suppress("DEPRECATION")
        wifi = (applicationContext.getSystemService(WIFI_SERVICE) as WifiManager)
            .createWifiLock(WifiManager.WIFI_MODE_FULL_HIGH_PERF, "bebek:wifi").apply { acquire() }
        Thread(::link, "link").start()
    }

    private fun now() = System.currentTimeMillis()

    private fun watch(t: String) = Notification.Builder(this, "watch").setSmallIcon(android.R.drawable.ic_lock_silent_mode_off)
        .setContentTitle("Bebeği izliyorum 🍼").setContentText(t).setOngoing(true).build()

    private fun status(t: String) = nm.notify(2, watch(t))

    private fun link() {
        val nsd = getSystemService(NsdManager::class.java)
        var fails = 0
        while (run) {
            val host = lastHost ?: discover(nsd) ?: gateway()
            try {
                if (host == null) throw IOException()
                Socket().use { s ->
                    s.connect(InetSocketAddress(host, PORT), 4000); s.soTimeout = 7000; s.tcpNoDelay = true
                    sock = s; lastHost = host; fails = 0; lastSeen = now(); lost = false
                    status("Bağlı 💚 bebek güvende, dinliyorum")
                    val inp = DataInputStream(s.getInputStream())
                    while (run) {
                        val t = inp.readByte().toInt().toChar()
                        lastSeen = now(); lost = false
                        when (t) {
                            'C' -> { inp.readFloat(); ring("Bebek ağlıyor!", true) }
                            'M' -> ring("Bebek telefonunun mikrofonu sustu!", false)
                            'B' -> ring("Bebek telefonunun şarjı bitmek üzere!", false)
                        }
                    }
                }
            } catch (_: Exception) { if (++fails > 3) lastHost = null }
            // Bekçi: 12 sn hiç sinyal yoksa "sessizlik = güvenli" yanılgısına düşmeden alarm ver
            if (now() - lastSeen > 12000 && !lost) { lost = true; ring("Bağlantı koptu! Bebek telefonuna ulaşılamıyor", false) }
            status("Yeniden bağlanılıyor…")
            Thread.sleep(1500)
        }
    }

    private fun discover(nsd: NsdManager): String? {
        val got = AtomicReference<String?>(null)
        val latch = CountDownLatch(1)
        val l = object : NsdManager.DiscoveryListener {
            override fun onServiceFound(i: NsdServiceInfo) {
                nsd.resolveService(i, object : NsdManager.ResolveListener {
                    override fun onResolveFailed(i: NsdServiceInfo, e: Int) {}
                    override fun onServiceResolved(i: NsdServiceInfo) { got.set(i.host.hostAddress); latch.countDown() }
                })
            }
            override fun onServiceLost(i: NsdServiceInfo) {}
            override fun onDiscoveryStarted(t: String) {}
            override fun onDiscoveryStopped(t: String) {}
            override fun onStartDiscoveryFailed(t: String, e: Int) { latch.countDown() }
            override fun onStopDiscoveryFailed(t: String, e: Int) {}
        }
        nsd.discoverServices(SVC, NsdManager.PROTOCOL_DNS_SD, l)
        latch.await(10, TimeUnit.SECONDS)
        try { nsd.stopServiceDiscovery(l) } catch (_: Exception) {}
        return got.get()
    }

    /** Bebek telefonu hotspot ise, geçit adresi = bebek telefonunun IP'si. */
    @Suppress("DEPRECATION")
    private fun gateway() = (applicationContext.getSystemService(WIFI_SERVICE) as WifiManager).dhcpInfo.gateway
        .takeIf { it != 0 }?.let { android.text.format.Formatter.formatIpAddress(it) }

    @Synchronized
    private fun ring(msg: String, cry: Boolean) {
        if (player != null) return
        val am = getSystemService(AudioManager::class.java)
        am.setStreamVolume(AudioManager.STREAM_ALARM, am.getStreamMaxVolume(AudioManager.STREAM_ALARM), 0)
        // res/raw/bebek_alarm.ogg (bebek/ninni tınılı kendi sesiniz) varsa onu, yoksa sistem alarmını çalar
        val id = resources.getIdentifier("bebek_alarm", "raw", packageName)
        val uri = if (id != 0) Uri.parse("android.resource://$packageName/$id") else RingtoneManager.getDefaultUri(RingtoneManager.TYPE_ALARM)
        player = runCatching {
            MediaPlayer().apply {
                setAudioAttributes(AudioAttributes.Builder().setUsage(AudioAttributes.USAGE_ALARM)
                    .setContentType(AudioAttributes.CONTENT_TYPE_SONIFICATION).build())
                setDataSource(this@ParentService, uri); isLooping = true; prepare(); start()
            }
        }.getOrNull()
        getSystemService(Vibrator::class.java).vibrate(VibrationEffect.createWaveform(longArrayOf(0, 700, 400), 0))
        val open = PendingIntent.getActivity(this, 0, Intent(this, MainActivity::class.java), PendingIntent.FLAG_IMMUTABLE)
        fun act(a: String, l: String) = Notification.Action.Builder(0, l,
            PendingIntent.getService(this, a.hashCode(), Intent(this, ParentService::class.java).setAction(a), PendingIntent.FLAG_IMMUTABLE)).build()
        val b = Notification.Builder(this, "alarm").setSmallIcon(android.R.drawable.ic_dialog_alert).setContentTitle("👶 $msg")
            .setCategory(Notification.CATEGORY_ALARM).setFullScreenIntent(open, true).setContentIntent(open).setOngoing(true)
            .setVisibility(Notification.VISIBILITY_PUBLIC).addAction(act("STOP", "🔕 Sustur"))
        if (cry) b.addAction(act("YES", "✅ Ağlıyor")).addAction(act("NO", "❌ Yanlış alarm"))
        nm.notify(3, b.build())
    }

    @Synchronized
    private fun stopAlarm() {
        player?.release(); player = null
        getSystemService(Vibrator::class.java).cancel()
        nm.cancel(3)
    }

    /** Geri bildirim bebek telefonuna gider; orada model bu bebeğe göre kendini günceller. */
    private fun feedback(y: Boolean) = Thread {
        try { sock?.getOutputStream()?.apply { write(byteArrayOf('F'.code.toByte(), if (y) 1 else 0)); flush() } } catch (_: Exception) {}
    }.start()

    override fun onDestroy() {
        run = false; stopAlarm()
        try { sock?.close() } catch (_: Exception) {}
        wake?.release(); wifi?.release()
        super.onDestroy()
    }
}
