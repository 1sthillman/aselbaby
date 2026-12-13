package com.atel.service

import android.annotation.SuppressLint
import android.app.*
import android.content.Intent
import android.content.pm.ServiceInfo
import android.media.*
import android.net.nsd.NsdManager
import android.net.nsd.NsdServiceInfo
import android.os.*
import com.atel.MainActivity
import com.atel.audio.MusicManager
import com.atel.core.*
import com.atel.net.*
import com.atel.ui.MascotView.Mood
import java.io.File
import java.net.*

class ParentService : Service() {
    @Volatile private var run = false
    @Volatile private var found: String? = null
    @Volatile private var seen = 0L
    @Volatile private var everBeat = false
    @Volatile private var mutedUntil = 0L
    @Volatile private var channel: SecureChannel? = null
    private var socket: Socket? = null
    private var player: Ringtone? = null
    private var release: (() -> Unit)? = null
    private val log by lazy { EventLog(PrefsKV(this)) }
    private val settings by lazy { AselSettings(PrefsKV(this)) }
    private val musicManager by lazy { MusicManager.getInstance(this) }

    private val discovery = object : NsdManager.DiscoveryListener {
        override fun onServiceFound(i: NsdServiceInfo) {
            @Suppress("DEPRECATION")
            getSystemService(NsdManager::class.java).resolveService(i, object : NsdManager.ResolveListener {
                override fun onServiceResolved(r: NsdServiceInfo) { found = r.host.hostAddress }
                override fun onResolveFailed(r: NsdServiceInfo, e: Int) {}
            })
        }
        override fun onServiceLost(i: NsdServiceInfo) {}
        override fun onDiscoveryStarted(t: String) {}
        override fun onDiscoveryStopped(t: String) {}
        override fun onStartDiscoveryFailed(t: String, e: Int) {}
        override fun onStopDiscoveryFailed(t: String, e: Int) {}
    }

    override fun onBind(i: Intent?): IBinder? = null

    override fun onStartCommand(i: Intent?, flags: Int, id: Int): Int {
        when (i?.action) {
            "STOP_SERVICE" -> {
                settings.wantRunning = false
                stopSelf()
                return START_NOT_STICKY
            }
            "mute" -> quiet()
            "yes" -> answer(true)
            "no" -> answer(false)
            "sync_lullaby" -> Thread { syncPendingAudioIfNeeded() }.start()
            else -> if (!run) begin()
        }
        return START_STICKY
    }

    private fun begin() {
        val code = settings.code ?: return
        startForeground(2, notice("watch", "Asel Ebeveyn Modu", "Bebek telefonu aranıyor..."), ServiceInfo.FOREGROUND_SERVICE_TYPE_CONNECTED_DEVICE)
        run = true
        Hub.running = true
        seen = SystemClock.elapsedRealtime()
        release = stayAwake()
        Hub.set(Mood.LOST, "Bebek telefonu aranıyor", "İki telefon aynı Wi-Fi/Hotspot ağında olmalı.")
        getSystemService(NsdManager::class.java).discoverServices(SecureChannel.SERVICE, NsdManager.PROTOCOL_DNS_SD, discovery)
        Thread { connect(Pairing.deriveKey(code)) }.start()
        Thread {
            var warned = false
            val startTime = SystemClock.elapsedRealtime()
            while (run) {
                // K1 FIX: everBeat kontrolü eklendi
                val lost = everBeat && SystemClock.elapsedRealtime() - seen > 10_000
                val neverFound = !everBeat && SystemClock.elapsedRealtime() - startTime > 60_000
                
                if (lost && !warned) {
                    Hub.connected = false
                    Hub.set(Mood.LOST, "Bağlantı koptu", "Bebeğin yanındaki telefonu kontrol edin.")
                    log.add(AselEvent.Type.LOST, 0f)
                    ring("Bağlantı koptu")
                }
                
                if (neverFound && !warned) {
                    Hub.set(Mood.LOST, "Bebek telefonu bulunamadı", "İki telefon aynı Wi-Fi ağında olmalı.")
                    ring("Bebek telefonu bulunamadı")
                }
                
                warned = lost || neverFound
                Thread.sleep(1000)
            }
        }.start()
    }

    private fun connect(key: ByteArray) {
        while (run) {
            try {
                val host = found ?: error("aranıyor")
                Socket().use { s ->
                    socket = s
                    s.connect(InetSocketAddress(host, SecureChannel.PORT), 4000)
                    s.soTimeout = 7000
                    val ch = SecureChannel.open(s.getInputStream(), s.getOutputStream(), key, false)
                    channel = ch
                    Link.setChannel(ch, host, key)
                    Hub.connected = true

                    // Baglanti kurulur kurulmaz bekleyen ses/ninni dosyasini ve ayarlari senkronize et
                    Thread {
                        syncPendingAudioIfNeeded()
                        runCatching {
                            ch.send(
                                Msg.LullabyCmd(
                                    play = false,
                                    autoOnCry = settings.autoLullabyOnCry,
                                    volume = settings.lullabyVolume,
                                    useCustom = settings.selectedLullabyType == "custom"
                                )
                            )
                        }
                    }.start()

                    var micWarned = false
                    var lowWarned = false
                    while (run) {
                        val m = ch.receive()
                        // K1 FIX: seen yalnızca Beat mesajında güncellenir
                        if (m is Msg.Beat) {
                            seen = SystemClock.elapsedRealtime()
                            everBeat = true
                        }
                        if (m is Msg.LullabyState) {
                            Hub.lullabyPlaying = m.playing
                            continue
                        }
                        if (m is Msg.Cry) {
                            log.add(AselEvent.Type.CRY, m.prob)
                            recordCryEventToDb(m.prob)
                            // K5 FIX: Erteleme süresi kontrolü
                            if (SystemClock.elapsedRealtime() >= mutedUntil) {
                                ring("Bebek ağlıyor")
                            }
                            
                            // Otomatik dinleme ayarı aktifse -> Canlı ses akışı başlat
                            if (settings.autoListenOnCry) {
                                Thread {
                                    startAutoListening()
                                }.start()
                            }
                        }
                        if (m !is Msg.Beat) continue
                        Hub.level = m.level
                        Hub.battery = m.battery
                        Hub.charging = m.charging
                        Hub.micSilent = m.micSilent

                        if (m.micSilent) Hub.set(Mood.LOST, "Mikrofondan ses gelmiyor", "Bebek telefonunu kontrol edin.")
                        else if (m.crying) Hub.set(Mood.ALERT, "Bebek ağlıyor", "Şimdi kontrol edin")
                        else Hub.set(Mood.HAPPY, "Bağlı", "Bebek telefonu şarjı %${m.battery}")

                        val notifText = when {
                            m.micSilent -> "⚠️ Mikrofon sustu"
                            m.crying -> "🔴 Bebek ağlıyor!"
                            else -> "✅ Bağlı • Şarj: %${m.battery} • Ses: ${(m.level * 100).toInt()}%"
                        }
                        getSystemService(NotificationManager::class.java).notify(
                            2, notice("watch", "Asel nöbette", notifText)
                        )
                        if (m.micSilent && !micWarned) ring("Mikrofon sustu")
                        micWarned = m.micSilent
                        val low = m.battery < 15 && !m.charging
                        if (low && !lowWarned) ring("Bebek telefonunun şarjı azaldı")
                        lowWarned = low
                    }
                }
            } catch (e: AuthException) {
                Hub.set(Mood.LOST, "Kod eşleşmiyor", "Rolü sıfırlayıp kodu yeniden girin.")
            } catch (_: Exception) {
            }
            channel = null
            Link.setChannel(null)
            Hub.connected = false
            if (run) Thread.sleep(1500)
        }
    }

    private fun syncPendingAudioIfNeeded() {
        if (!settings.pendingAudioSync || !Link.isConnected()) return
        val path = settings.customLullabyPath ?: return
        val file = File(path)
        if (!file.exists() || file.length() <= 0L) return

        musicManager.setSyncStatus("Bebek telefonuna yükleniyor...")
        val ok = Link.pushLullabyFile(file, settings.selectedLullabyName)
        if (ok) {
            settings.pendingAudioSync = false
            musicManager.setSyncStatus("Bebek telefonu ile senkronize ✓")
        } else {
            musicManager.setSyncStatus("Bağlantıda tekrar denenecek")
        }
    }

    @Synchronized
    private fun ring(text: String) {
        if (!run) return
        Hub.alarm = true
        val nm = getSystemService(NotificationManager::class.java)
        nm.createNotificationChannel(NotificationChannel("alarm", "Bebek alarmı", NotificationManager.IMPORTANCE_HIGH).apply { setSound(null, null) })
        if (settings.notificationsEnabled) {
            val open = PendingIntent.getActivity(this, 0, Intent(this, MainActivity::class.java), PendingIntent.FLAG_IMMUTABLE)
            val mute = PendingIntent.getService(this, 1, Intent(this, javaClass).setAction("mute"), PendingIntent.FLAG_IMMUTABLE)
            nm.notify(3, Notification.Builder(this, "alarm").setSmallIcon(android.R.drawable.ic_dialog_alert)
                .setContentTitle(text).setCategory(Notification.CATEGORY_ALARM).setContentIntent(open).setFullScreenIntent(open, true)
                .addAction(Notification.Action.Builder(null, "Sustur", mute).build()).build())
        }
        if (settings.soundEnabled && player == null) {
            runCatching {
                val am = getSystemService(AudioManager::class.java)
                am.setStreamVolume(AudioManager.STREAM_ALARM, am.getStreamMaxVolume(AudioManager.STREAM_ALARM), 0)
            }
            player = RingtoneManager.getRingtone(this, RingtoneManager.getDefaultUri(RingtoneManager.TYPE_ALARM))?.apply {
                audioAttributes = AudioAttributes.Builder().setUsage(AudioAttributes.USAGE_ALARM).build()
                isLooping = true
                play()
            }
        }
        if (settings.vibrationEnabled) {
            getSystemService(Vibrator::class.java).vibrate(VibrationEffect.createWaveform(longArrayOf(0, 700, 400), 0))
        }
    }

    @Synchronized
    private fun quiet() {
        // K5 FIX: 2 dakika erteleme
        mutedUntil = SystemClock.elapsedRealtime() + 120_000
        Hub.alarm = false
        runCatching { player?.stop() }
        player = null
        runCatching { getSystemService(Vibrator::class.java).cancel() }
        runCatching { getSystemService(NotificationManager::class.java).cancel(3) }
    }

    private fun answer(cry: Boolean) {
        quiet()
        log.setLatestCryFeedback(if (cry) AselEvent.Feedback.CONFIRMED else AselEvent.Feedback.FALSE_ALARM)
        Thread { runCatching { channel?.send(Msg.Feedback(cry)) } }.start()
    }

    /**
     * Ağlama algılandığında otomatik olarak canlı ses akışı başlatır.
     * Ses akışını 30 saniye boyunca dinler, sonra otomatik kapatır.
     */
    @SuppressLint("MissingPermission")
    private fun startAutoListening() {
        if (Hub.autoListening) return // Zaten dinleniyor
        
        try {
            val stream = Link.openAudioStream() ?: return
            Hub.autoListening = true
            
            val track = AudioTrack(
                AudioAttributes.Builder()
                    .setUsage(AudioAttributes.USAGE_MEDIA)
                    .setContentType(AudioAttributes.CONTENT_TYPE_SPEECH)
                    .build(),
                AudioFormat.Builder()
                    .setEncoding(AudioFormat.ENCODING_PCM_16BIT)
                    .setSampleRate(16000)
                    .setChannelMask(AudioFormat.CHANNEL_OUT_MONO)
                    .build(),
                32000,
                AudioTrack.MODE_STREAM,
                AudioManager.AUDIO_SESSION_ID_GENERATE
            )
            
            track.setVolume(1.0f)
            track.play()
            
            val startTime = System.currentTimeMillis()
            val maxDuration = 30_000L // 30 saniye otomatik dinleme
            
            while (Hub.autoListening && System.currentTimeMillis() - startTime < maxDuration) {
                try {
                    val chunk = stream.second.receiveBytes()
                    if (chunk.size < 32) break
                    
                    val shorts = ShortArray(chunk.size / 2)
                    java.nio.ByteBuffer.wrap(chunk)
                        .order(java.nio.ByteOrder.LITTLE_ENDIAN)
                        .asShortBuffer()
                        .get(shorts)
                    
                    track.write(shorts, 0, shorts.size)
                } catch (e: Exception) {
                    break
                }
            }
            
            track.stop()
            track.release()
            stream.first.close()
        } catch (e: Exception) {
            // Hata durumunda sessizce dön
        } finally {
            Hub.autoListening = false
        }
    }

    override fun onDestroy() {
        run = false
        Hub.running = false
        Hub.connected = false
        Hub.lullabyPlaying = false
        Hub.autoListening = false
        Hub.level = 0f
        Hub.set(Mood.SLEEP, "Asel uyuyor", "İzlemeyi başlatmak için dokunun")
        Link.setChannel(null)
        quiet()
        runCatching { getSystemService(NsdManager::class.java).stopServiceDiscovery(discovery) }
        runCatching { socket?.close() }
        release?.invoke()
        super.onDestroy()
    }
}
