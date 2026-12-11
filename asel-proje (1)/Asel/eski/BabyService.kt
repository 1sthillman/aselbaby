package com.bebekizle

import android.app.*
import android.content.Intent
import android.content.pm.ServiceInfo
import android.media.*
import android.net.nsd.NsdManager
import android.net.nsd.NsdServiceInfo
import android.net.wifi.WifiManager
import android.os.BatteryManager
import android.os.IBinder
import android.os.PowerManager
import java.io.DataInputStream
import java.io.DataOutputStream
import java.net.InetSocketAddress
import java.net.ServerSocket

const val PORT = 47474
const val SVC = "_bebekizle._tcp."

/**
 * Bebeğin yanındaki telefon. HİÇ ses çıkarmaz (sessiz kanal, ses çalma yok).
 * Protokol (TCP, yerel ağ): 'H' kalp atışı/2sn, 'C'+float ağlama, 'M' mikrofon sustu; ebeveynden 'F'+byte geri bildirim.
 */
class BabyService : Service() {
    @Volatile private var run = false
    @Volatile private var out: DataOutputStream? = null
    private val lock = Any()
    private lateinit var det: CryDetector
    private lateinit var prof: BabyProfile
    private var yam: Yamnet? = null
    @Volatile private var lastEmb: FloatArray? = null
    private var ss: ServerSocket? = null
    private var wake: PowerManager.WakeLock? = null
    private var wifi: WifiManager.WifiLock? = null
    private var reg: NsdManager.RegistrationListener? = null

    override fun onBind(i: Intent?): IBinder? = null

    override fun onStartCommand(i: Intent?, f: Int, id: Int): Int {
        if (run) return START_STICKY
        run = true
        val nm = getSystemService(NotificationManager::class.java)
        nm.createNotificationChannel(NotificationChannel("baby", "Bebek dinleniyor", NotificationManager.IMPORTANCE_LOW)
            .apply { setSound(null, null); enableVibration(false) })
        val n = Notification.Builder(this, "baby").setSmallIcon(android.R.drawable.ic_btn_speak_now)
            .setContentTitle("Bebeği dinliyorum 🍼").setContentText("Ses çıkarmaz, sadece dinler").setOngoing(true).build()
        startForeground(1, n, ServiceInfo.FOREGROUND_SERVICE_TYPE_MICROPHONE)
        det = CryDetector(getSharedPreferences("baby", MODE_PRIVATE))
        prof = BabyProfile(getSharedPreferences("baby", MODE_PRIVATE))
        yam = Yamnet(this).takeIf { it.ok }   // assets/yamnet.tflite yoksa DSP dedektörüne düşer
        wake = (getSystemService(POWER_SERVICE) as PowerManager).newWakeLock(PowerManager.PARTIAL_WAKE_LOCK, "bebek:mic").apply { acquire() }
        @Suppress("DEPRECATION")
        wifi = (applicationContext.getSystemService(WIFI_SERVICE) as WifiManager)
            .createWifiLock(WifiManager.WIFI_MODE_FULL_HIGH_PERF, "bebek:wifi").apply { acquire() }
        Thread(::serve, "serve").start(); Thread(::capture, "mic").start(); Thread(::beat, "beat").start()
        return START_STICKY
    }

    private fun serve() {
        val srv = ServerSocket().apply { reuseAddress = true; bind(InetSocketAddress(PORT)) }.also { ss = it }
        reg = object : NsdManager.RegistrationListener {
            override fun onRegistrationFailed(s: NsdServiceInfo, e: Int) {}
            override fun onUnregistrationFailed(s: NsdServiceInfo, e: Int) {}
            override fun onServiceRegistered(s: NsdServiceInfo) {}
            override fun onServiceUnregistered(s: NsdServiceInfo) {}
        }
        getSystemService(NsdManager::class.java).registerService(
            NsdServiceInfo().apply { serviceName = "Bebek"; serviceType = SVC; port = PORT }, NsdManager.PROTOCOL_DNS_SD, reg)
        while (run) try {
            val s = srv.accept().apply { tcpNoDelay = true; keepAlive = true }
            synchronized(lock) { out?.close(); out = DataOutputStream(s.getOutputStream().buffered()) }
            Thread {
                try {
                    val inp = DataInputStream(s.getInputStream())
                    while (run) if (inp.readByte() == 'F'.code.toByte()) {
                        val cry = inp.readByte().toInt() == 1
                        det.feedback(cry); lastEmb?.let { prof.learn(it, cry) }
                    }
                } catch (_: Exception) {}
            }.start()
        } catch (_: Exception) {}
    }

    private fun send(f: DataOutputStream.() -> Unit) {
        synchronized(lock) { try { out?.apply { f(); flush() } } catch (_: Exception) { out = null } }
    }

    private fun beat() {
        var i = 0
        val bm = getSystemService(BatteryManager::class.java)
        while (run) {
            send { writeByte('H'.code) }
            // Önleyici uyarı: şarj %15'in altındaysa ve şarjda değilse dakikada bir 'B'
            if (i++ % 30 == 0 && bm.getIntProperty(BatteryManager.BATTERY_PROPERTY_CAPACITY) in 1..14 && !bm.isCharging)
                send { writeByte('B'.code) }
            Thread.sleep(2000)
        }
    }

    private fun capture() {
        val am = getSystemService(AudioManager::class.java)
        val src = if (am.getProperty(AudioManager.PROPERTY_SUPPORT_AUDIO_SOURCE_UNPROCESSED) == "true")
            MediaRecorder.AudioSource.UNPROCESSED else MediaRecorder.AudioSource.VOICE_RECOGNITION
        val min = AudioRecord.getMinBufferSize(16000, AudioFormat.CHANNEL_IN_MONO, AudioFormat.ENCODING_PCM_16BIT)
        val rec = AudioRecord(src, 16000, AudioFormat.CHANNEL_IN_MONO, AudioFormat.ENCODING_PCM_16BIT, maxOf(min, 32000))
        rec.startRecording()
        val buf = ShortArray(16000)
        val hits = ArrayDeque<Boolean>()
        var lastAlert = 0L; var dead = 0
        while (run) {
            var got = 0
            while (got < buf.size && run) {
                val r = rec.read(buf, got, buf.size - got)
                if (r <= 0) { Thread.sleep(500); rec.stop(); rec.startRecording(); got = 0 } else got += r
            }
            if (!run) break
            // Başka uygulama mikrofonu kaparsa Android sıfır döndürür: ebeveyni uyar
            if (buf.all { it.toInt() == 0 }) { if (++dead % 20 == 0) send { writeByte('M'.code) } } else dead = 0
            val dsp = det.process(buf)
            val y = yam?.run(buf)
            // Model varsa birincil o; DSP çok eminse güvenlik ağı. Yanlış-alarm profiline çok benzeyen ses bastırılır.
            val hit = if (y == null) det.prob > 0.6
                else (y.cry > 0.4 || det.prob > 0.85) && !(y.emb != null && prof.rejects(y.emb))
            if (hit) y?.emb?.let { lastEmb = it }
            hits.addLast(hit); if (hits.size > 5) hits.removeFirst()
            val crying = if (y == null) dsp else hits.count { it } >= 3
            if (crying && System.currentTimeMillis() - lastAlert > 15000) {
                lastAlert = System.currentTimeMillis()
                val p = det.prob.toFloat()
                send { writeByte('C'.code); writeFloat(p) }
            }
        }
        rec.release()
    }

    override fun onDestroy() {
        run = false
        try { getSystemService(NsdManager::class.java).unregisterService(reg) } catch (_: Exception) {}
        try { ss?.close() } catch (_: Exception) {}
        wake?.release(); wifi?.release(); out?.close()
        super.onDestroy()
    }
}
