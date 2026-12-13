package com.atel.service

import android.annotation.SuppressLint
import android.app.NotificationManager
import android.app.Service
import android.content.Intent
import android.content.pm.ServiceInfo
import android.media.*
import android.net.nsd.NsdManager
import android.net.nsd.NsdServiceInfo
import android.os.BatteryManager
import android.os.Handler
import android.os.IBinder
import android.os.Looper
import com.atel.audio.*
import com.atel.core.*
import com.atel.net.*
import com.atel.ui.MascotView.Mood
import java.io.ByteArrayInputStream
import java.io.DataInputStream
import java.io.File
import java.io.FileOutputStream
import java.net.*
import java.nio.ByteBuffer
import java.nio.ByteOrder
import java.util.concurrent.CopyOnWriteArrayList

class BabyService : Service() {
    @Volatile private var run = false
    // K4 FIX: Tek peer yerine liste - multiple parent connections
    private val peers = CopyOnWriteArrayList<Pair<Socket, SecureChannel>>()
    private var server: ServerSocket? = null
    private var audioServer: ServerSocket? = null
    private var syncServer: ServerSocket? = null
    private val audioListeners = CopyOnWriteArrayList<Pair<Socket, SecureChannel>>()
    // K6 FIX: Non-blocking audio queue - prevents Wi-Fi delays from blocking mic thread
    private val audioQueue = java.util.concurrent.LinkedBlockingQueue<ShortArray>(8)
    private var release: (() -> Unit)? = null
    private lateinit var musicManager: MusicManager
    private val mainHandler = Handler(Looper.getMainLooper())

    private val nsdListener = object : NsdManager.RegistrationListener {
        override fun onServiceRegistered(i: NsdServiceInfo) {}
        override fun onServiceUnregistered(i: NsdServiceInfo) {}
        override fun onRegistrationFailed(i: NsdServiceInfo, e: Int) {}
        override fun onUnregistrationFailed(i: NsdServiceInfo, e: Int) {}
    }

    override fun onBind(i: Intent?): IBinder? = null

    override fun onStartCommand(i: Intent?, flags: Int, id: Int): Int {
        if (i?.action == "STOP_SERVICE") {
            AselSettings(PrefsKV(this)).wantRunning = false
            stopSelf()
            return START_NOT_STICKY
        }

        if (run) return START_NOT_STICKY
        val kv = PrefsKV(this)
        val settings = AselSettings(kv)
        val code = settings.code ?: return START_NOT_STICKY

        musicManager = MusicManager.getInstance(this)

        // Bebek telefonu bildirimi her zaman sessiz ve titresimsiz (IMPORTANCE_LOW) olmalidir
        startForeground(
            1,
            notice("baby_silent", "Asel Bebek Modu", "Sessizce nöbet tutuluyor..."),
            ServiceInfo.FOREGROUND_SERVICE_TYPE_MICROPHONE
        )
        run = true
        Hub.running = true
        release = stayAwake()
        val engine = CryEngine(kv, YamnetClassifier.open(this)).apply {
            sensitivity = settings.sensitivityLevel
        }
        Thread { serve(code, engine, settings) }.start()
        Thread { serveAudio(code) }.start()
        Thread { serveAudioSync(code, settings) }.start()
        Thread { listen(engine, settings) }.start()
        // K6 FIX: Dedicated audio sender thread
        Thread { sendAudioLoop() }.start()
        return START_NOT_STICKY
    }

    private fun serve(code: String, engine: CryEngine, settings: AselSettings) = runCatching {
        val key = Pairing.deriveKey(code)
        val ss = ServerSocket().apply { reuseAddress = true; bind(InetSocketAddress(SecureChannel.PORT)) }
        server = ss
        getSystemService(NsdManager::class.java).registerService(NsdServiceInfo().apply {
            serviceName = "Atel"; serviceType = SecureChannel.SERVICE; port = SecureChannel.PORT
        }, NsdManager.PROTOCOL_DNS_SD, nsdListener)
        while (run) {
            val s = ss.accept()
            Thread {
                runCatching {
                    s.soTimeout = 5000
                    val ch = SecureChannel.open(s.getInputStream(), s.getOutputStream(), key, true)
                    s.soTimeout = 0
                    // K4 FIX: Yeni parent ekle, eski olanı kaldırma
                    val entry = s to ch
                    peers.add(entry)
                    Hub.connected = true
                    ch.send(Msg.LullabyState(musicManager.isPlaying.value))
                    while (run) {
                        when (val msg = ch.receive()) {
                            is Msg.Feedback -> engine.feedback(msg.cry)
                            is Msg.LullabyCmd -> handleLullabyCommand(msg, settings)
                            else -> Unit
                        }
                    }
                }.onFailure {
                    // Connection lost - remove this peer
                    peers.removeIf { it.first === s }
                    if (peers.isEmpty()) Hub.connected = false
                }
                runCatching { s.close() }
            }.start()
        }
    }

    private fun handleLullabyCommand(cmd: Msg.LullabyCmd, settings: AselSettings) {
        mainHandler.post {
            settings.autoLullabyOnCry = cmd.autoOnCry
            musicManager.setAutoPlayEnabled(cmd.autoOnCry)
            musicManager.setVolume(cmd.volume)
            if (cmd.play) {
                if (cmd.useCustom && musicManager.getActiveCustomFile() != null) {
                    musicManager.playActiveLullaby()
                } else {
                    musicManager.playDefaultLullaby()
                }
            } else {
                musicManager.stopMusic()
            }
            Hub.lullabyPlaying = musicManager.isPlaying.value
            Thread { send(Msg.LullabyState(musicManager.isPlaying.value)) }.start()
        }
    }

    private fun serveAudio(code: String) = runCatching {
        val key = Pairing.deriveKey(code)
        val ss = ServerSocket().apply { reuseAddress = true; bind(InetSocketAddress(SecureChannel.AUDIO_PORT)) }
        audioServer = ss
        while (run) {
            val s = ss.accept()
            Thread {
                runCatching {
                    s.soTimeout = 5000
                    val ch = SecureChannel.open(s.getInputStream(), s.getOutputStream(), key, true)
                    s.soTimeout = 0
                    audioListeners.add(s to ch)
                }.onFailure {
                    runCatching { s.close() }
                }
            }.start()
        }
    }

    private fun serveAudioSync(code: String, settings: AselSettings) = runCatching {
        val key = Pairing.deriveKey(code)
        val ss = ServerSocket().apply { reuseAddress = true; bind(InetSocketAddress(SecureChannel.SYNC_PORT)) }
        syncServer = ss
        while (run) {
            val s = ss.accept()
            Thread {
                runCatching {
                    s.soTimeout = 10_000
                    val ch = SecureChannel.open(s.getInputStream(), s.getOutputStream(), key, true)
                    val meta = ch.receiveBytes()
                    val dis = DataInputStream(ByteArrayInputStream(meta))
                    val displayName = dis.readUTF()
                    val expectedSize = dis.readLong()
                    if (expectedSize <= 0L || expectedSize > 15L * 1024L * 1024L) {
                        s.close()
                        return@runCatching
                    }

                    val dir = musicManager.getCacheDir()
                    val tmpFile = File(dir, "synced_lullaby.tmp")
                    val targetFile = File(dir, "synced_lullaby.audio")
                    var receivedBytes = 0L
                    FileOutputStream(tmpFile).use { fos ->
                        while (run) {
                            val chunk = ch.receiveBytes()
                            if (chunk.isEmpty()) break
                            receivedBytes += chunk.size
                            if (receivedBytes > 15L * 1024L * 1024L) {
                                tmpFile.delete()
                                throw IllegalStateException("Dosya limiti aşıldı")
                            }
                            fos.write(chunk)
                        }
                    }

                    if (targetFile.exists()) targetFile.delete()
                    tmpFile.renameTo(targetFile)

                    settings.customLullabyPath = targetFile.absolutePath
                    settings.selectedLullabyType = "custom"
                    settings.selectedLullabyName = displayName
                    settings.pendingAudioSync = false
                    mainHandler.post { musicManager.refreshFromSettings() }

                    ch.sendBytes("OK".toByteArray(Charsets.UTF_8))
                }
                runCatching { s.close() }
            }.start()
        }
    }

    private fun broadcastAudio(pcm: ShortArray) {
        // K6 FIX: Non-blocking enqueue - drop oldest if full (prevents blocking mic thread)
        if (audioListeners.isEmpty()) return
        if (!audioQueue.offer(pcm)) {
            audioQueue.poll() // Drop oldest frame
            audioQueue.offer(pcm)
        }
    }
    
    // K6 FIX: Dedicated sender thread - handles slow network without blocking mic
    private fun sendAudioLoop() {
        while (run) {
            val pcm = audioQueue.poll(100, java.util.concurrent.TimeUnit.MILLISECONDS) ?: continue
            if (audioListeners.isEmpty()) continue
            
            val bytes = ByteArray(pcm.size * 2)
            ByteBuffer.wrap(bytes).order(ByteOrder.LITTLE_ENDIAN).asShortBuffer().put(pcm)
            val chunkSize = 3200
            
            for (entry in audioListeners) {
                runCatching {
                    var offset = 0
                    while (offset < bytes.size && run) {
                        val len = minOf(chunkSize, bytes.size - offset)
                        entry.second.sendBytes(bytes, offset, len)
                        offset += len
                    }
                }.onFailure {
                    audioListeners.remove(entry)
                    runCatching { entry.first.close() }
                }
            }
        }
    }

    private fun send(m: Msg) {
        // K4 FIX: Tüm connected parent'lara broadcast
        if (peers.isEmpty()) return
        for (entry in peers) {
            runCatching {
                entry.second.send(m)
            }.onFailure {
                peers.remove(entry)
                runCatching { entry.first.close() }
                if (peers.isEmpty()) Hub.connected = false
            }
        }
    }

    @SuppressLint("MissingPermission")
    private fun listen(engine: CryEngine, settings: AselSettings) {
        val battery = getSystemService(BatteryManager::class.java)
        var rec: AudioRecord? = null
        try {
            val r = AudioRecord(
                MediaRecorder.AudioSource.VOICE_RECOGNITION, 16000,
                AudioFormat.CHANNEL_IN_MONO, AudioFormat.ENCODING_PCM_16BIT, 64000
            )
            rec = r
            r.startRecording()
            val buf = ShortArray(16000)
            var silent = 0
            while (run) {
                var got = 0
                while (got < buf.size && run) {
                    val n = r.read(buf, got, buf.size - got)
                    check(n > 0)
                    got += n
                }
                if (!run) break

                broadcastAudio(buf)
                engine.sensitivity = settings.sensitivityLevel
                // K2 FIX: Lullaby durumunu CryEngine'e bildir
                engine.lullabyPlaying = musicManager.isPlaying.value

                silent = if (buf.all { it.toInt() == 0 }) silent + 1 else 0
                val v = engine.process(buf)
                Hub.level = v.level
                val cap = battery.getIntProperty(BatteryManager.BATTERY_PROPERTY_CAPACITY)
                Hub.battery = cap
                Hub.charging = battery.isCharging
                Hub.micSilent = silent >= 5
                Hub.lullabyPlaying = musicManager.isPlaying.value

                if (v.crying) {
                    Hub.set(Mood.ALERT, "Ağlama duyuyorum", "Ebeveyne bildirim gönderildi")
                    // Otomatik ninni yalnizca kullanici ayarlardan actiysa calar (varsayilan kapali)
                    mainHandler.post {
                        musicManager.onCryDetected()
                        Hub.lullabyPlaying = musicManager.isPlaying.value
                    }
                    if (v.notify) {
                        recordCryEventToDb(v.prob)
                    }
                } else {
                    // K4 FIX: peers.isNotEmpty() kontrolü
                    Hub.set(
                        if (peers.isNotEmpty()) Mood.HAPPY else Mood.CALM,
                        "Dinliyorum",
                        if (peers.isEmpty()) "Ebeveyn telefonu bekleniyor" else "Ebeveyn telefonu bağlı (${peers.size}) • Şarj %$cap"
                    )
                }

                // Bebek telefonunda ASLA sesli/titresimli bildirim gonderilmez, sadece sessiz durum guncellenir
                val notifText = when {
                    v.crying -> "🔴 Ağlama algılandı (ebeveyn uyarılıyor)"
                    peers.isEmpty() -> "⏳ Ebeveyn bekleniyor • Ses: ${(v.level * 100).toInt()}%"
                    else -> "✅ Dinliyorum • Ses: ${(v.level * 100).toInt()}% • Şarj: %$cap"
                }
                getSystemService(NotificationManager::class.java).notify(
                    1, notice("baby_silent", "Asel bebeği dinliyor", notifText)
                )

                send(Msg.Beat(v.level, v.crying, cap, battery.isCharging, silent >= 5))
                if (v.notify) send(Msg.Cry(v.prob))
            }
        } catch (e: Exception) {
            if (run) {
                Hub.set(Mood.LOST, "Mikrofon durdu", "Durdurup yeniden başlatın.")
                stopSelf()
            }
        } finally {
            runCatching { rec?.release() }
            engine.close()
        }
    }

    override fun onDestroy() {
        run = false
        Hub.running = false
        Hub.connected = false
        Hub.lullabyPlaying = false
        Hub.level = 0f
        Hub.set(Mood.SLEEP, "Asel uyuyor", "İzlemeyi başlatmak için dokunun")
        runCatching { musicManager.stopMusic() }
        runCatching { getSystemService(NsdManager::class.java).unregisterService(nsdListener) }
        // K4 FIX: Close all peers
        runCatching { server?.close(); audioServer?.close(); syncServer?.close() }
        peers.forEach { runCatching { it.first.close() } }
        peers.clear()
        audioListeners.forEach { runCatching { it.first.close() } }
        audioListeners.clear()
        release?.invoke()
        super.onDestroy()
    }
}
