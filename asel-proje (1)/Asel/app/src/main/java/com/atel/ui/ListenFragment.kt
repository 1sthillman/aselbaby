package com.atel.ui

import android.Manifest
import android.annotation.SuppressLint
import android.content.pm.PackageManager
import android.media.AudioAttributes
import android.media.AudioFormat
import android.media.AudioRecord
import android.media.AudioTrack
import android.media.MediaRecorder
import android.os.Bundle
import android.view.LayoutInflater
import android.view.View
import android.view.ViewGroup
import android.widget.Toast
import androidx.activity.result.contract.ActivityResultContracts
import androidx.core.content.ContextCompat
import androidx.fragment.app.Fragment
import androidx.lifecycle.lifecycleScope
import androidx.navigation.fragment.findNavController
import com.atel.R
import com.atel.audio.MusicManager
import com.atel.core.AselSettings
import com.atel.core.PrefsKV
import com.atel.core.Role
import com.atel.databinding.FragmentListenBinding
import com.atel.net.Link
import com.atel.service.Hub
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.collectLatest
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.net.Socket
import java.nio.ByteBuffer
import java.nio.ByteOrder
import kotlin.math.log10
import kotlin.math.sqrt

class ListenFragment : Fragment() {

    private var _binding: FragmentListenBinding? = null
    private val binding get() = _binding!!

    private var isListening = false
    private var listenJob: Job? = null
    private var audioTrack: AudioTrack? = null
    private var audioSocket: Socket? = null
    private var localRecord: AudioRecord? = null
    private var currentVolume = 0.8f

    private lateinit var musicManager: MusicManager

    private val micPermLauncher = registerForActivityResult(
        ActivityResultContracts.RequestPermission()
    ) { granted ->
        if (granted) {
            startListening()
        } else {
            Toast.makeText(context, "Yerel ses testi için mikrofon izni gerekli", Toast.LENGTH_SHORT).show()
        }
    }

    override fun onCreateView(
        inflater: LayoutInflater,
        container: ViewGroup?,
        savedInstanceState: Bundle?
    ): View {
        _binding = FragmentListenBinding.inflate(inflater, container, false)
        return binding.root
    }

    override fun onViewCreated(view: View, savedInstanceState: Bundle?) {
        super.onViewCreated(view, savedInstanceState)
        musicManager = MusicManager.getInstance(requireContext())

        binding.sliderVolume.addOnChangeListener { _, value, _ ->
            currentVolume = (value / 100f).coerceIn(0f, 1f)
            binding.tvVolumePercent.text = "%${value.toInt()}"
            runCatching { audioTrack?.setVolume(currentVolume) }
        }

        binding.btnToggleListen.attachSpringPress {
            if (isListening) stopListening() else startListening()
        }

        binding.btnQuickLullaby.attachSpringPress {
            val settings = AselSettings(PrefsKV(requireContext()))
            if (settings.role == Role.PARENT && Link.isConnected()) {
                val wantPlay = !Hub.lullabyPlaying
                viewLifecycleOwner.lifecycleScope.launch(Dispatchers.IO) {
                    Link.sendLullabyCommand(
                        play = wantPlay,
                        autoOnCry = settings.autoLullabyOnCry,
                        volume = settings.lullabyVolume,
                        useCustom = settings.selectedLullabyType == "custom"
                    )
                }
                binding.btnQuickLullaby.text = if (wantPlay) "Ninniyi Durdur" else "Ninni Çal"
            } else {
                musicManager.togglePlayPause()
            }
        }

        binding.btnPairShortcut.attachSpringPress {
            runCatching { findNavController().navigate(R.id.navigation_qr_scanner) }
        }

        viewLifecycleOwner.lifecycleScope.launch {
            musicManager.isPlaying.collectLatest { playing ->
                if (_binding != null) {
                    binding.btnQuickLullaby.text = if (playing) "Ninniyi Durdur" else "Ninni Çal"
                }
            }
        }

        refreshConnectionUi()
    }

    override fun onResume() {
        super.onResume()
        refreshConnectionUi()
    }

    private fun refreshConnectionUi() {
        if (_binding == null) return
        val settings = AselSettings(PrefsKV(requireContext()))
        val role = settings.role
        val connected = Link.isConnected()
        val dotTint = if (connected) R.color.baby_sleeping else R.color.nursery_gold
        binding.viewConnDot.backgroundTintList = ContextCompat.getColorStateList(requireContext(), dotTint)

        // K8 FIX: Parent modda bağlantı yoksa uyar, lokal kaydı gizle
        if (role == Role.PARENT && !connected) {
            binding.tvConnectionStatus.text = "⚠️ Bebek telefonu bağlı değil"
            binding.tvListenHint.text = "Önce bebek telefonu ile eşleştirin ve izlemeyi başlatın"
            binding.btnToggleListen.isEnabled = false
            binding.btnToggleListen.alpha = 0.5f
            return
        }
        
        binding.btnToggleListen.isEnabled = true
        binding.btnToggleListen.alpha = 1.0f

        if (!isListening) {
            binding.tvConnectionStatus.text = if (connected) {
                "Bebek telefonu bağlı • Dinlemeye hazır"
            } else {
                "Bebek telefonu bağlı değil • Yerel test hazır"
            }
        }
    }

    private fun startListening() {
        if (isListening) return
        
        // K8 FIX: Parent modda bağlı değilse başlatma
        val settings = AselSettings(PrefsKV(requireContext()))
        if (settings.role == Role.PARENT && !Link.isConnected()) {
            Toast.makeText(context, "Önce bebek telefonu ile bağlantı kurun", Toast.LENGTH_SHORT).show()
            return
        }

        // If not connected remotely, check mic permission for local room monitor mode
        if (!Link.isConnected()) {
            val granted = ContextCompat.checkSelfPermission(
                requireContext(),
                Manifest.permission.RECORD_AUDIO
            ) == PackageManager.PERMISSION_GRANTED
            if (!granted) {
                micPermLauncher.launch(Manifest.permission.RECORD_AUDIO)
                return
            }
        }

        isListening = true
        binding.btnToggleListen.text = "Dinlemeyi Durdur"
        binding.audioWaveView.isActive = true

        if (Link.isConnected()) {
            startRemoteAudioStream()
        } else {
            startLocalMicMonitor()
        }
    }

    private fun startRemoteAudioStream() {
        binding.tvConnectionStatus.text = "Canlı bağlantı kuruluyor..."
        binding.tvListenStatus.text = "Bebek Odası Dinleniyor"
        binding.tvListenHint.text = "Şifreli canlı ses akışı aktif"

        listenJob = viewLifecycleOwner.lifecycleScope.launch(Dispatchers.IO) {
            try {
                val sampleRate = 16000
                val minBuf = AudioTrack.getMinBufferSize(
                    sampleRate,
                    AudioFormat.CHANNEL_OUT_MONO,
                    AudioFormat.ENCODING_PCM_16BIT
                ).coerceAtLeast(3200)

                val track = AudioTrack.Builder()
                    .setAudioAttributes(
                        AudioAttributes.Builder()
                            .setUsage(AudioAttributes.USAGE_MEDIA)
                            .setContentType(AudioAttributes.CONTENT_TYPE_SPEECH)
                            .build()
                    )
                    .setAudioFormat(
                        AudioFormat.Builder()
                            .setSampleRate(sampleRate)
                            .setEncoding(AudioFormat.ENCODING_PCM_16BIT)
                            .setChannelMask(AudioFormat.CHANNEL_OUT_MONO)
                            .build()
                    )
                    .setBufferSizeInBytes(minBuf * 2)
                    .setTransferMode(AudioTrack.MODE_STREAM)
                    .build()

                audioTrack = track
                track.setVolume(currentVolume)
                track.play()

                val stream = Link.openAudioStream()
                if (stream == null) {
                    withContext(Dispatchers.Main) {
                        if (_binding != null) {
                            Toast.makeText(context, "Canlı ses kanalına bağlanılamadı, Hub seviyesine geçildi", Toast.LENGTH_SHORT).show()
                            binding.tvConnectionStatus.text = "Bağlı (yalnızca seviye göstergesi)"
                        }
                    }
                    // Fallback to smooth Hub level display while connected
                    while (isActive && isListening && Link.isConnected()) {
                        val lvl = Hub.level
                        withContext(Dispatchers.Main) {
                            updateLevelUi(lvl)
                        }
                        delay(80)
                    }
                    return@launch
                }

                audioSocket = stream.first
                val ch = stream.second
                withContext(Dispatchers.Main) {
                    if (_binding != null) {
                        binding.tvConnectionStatus.text = "Canlı ses akışı aktif"
                    }
                }

                while (isActive && isListening) {
                    val bytes = ch.receiveBytes()
                    if (bytes.size >= 2) {
                        val shorts = ShortArray(bytes.size / 2)
                        ByteBuffer.wrap(bytes).order(ByteOrder.LITTLE_ENDIAN).asShortBuffer().get(shorts)
                        track.write(shorts, 0, shorts.size)
                        val normLevel = computeNormLevel(shorts, shorts.size)
                        withContext(Dispatchers.Main) {
                            updateLevelUi(normLevel)
                        }
                    }
                }
            } catch (e: Exception) {
                withContext(Dispatchers.Main) {
                    if (_binding != null && isListening) {
                        stopListening()
                    }
                }
            }
        }
    }

    @SuppressLint("MissingPermission")
    private fun startLocalMicMonitor() {
        binding.tvConnectionStatus.text = "Yerel mikrofon testi aktif"
        binding.tvListenStatus.text = "Ortam Sesi Ölçülüyor"
        binding.tvListenHint.text = "Bebek telefonu bağlandığında otomatik canlı sese geçer"

        listenJob = viewLifecycleOwner.lifecycleScope.launch(Dispatchers.IO) {
            try {
                val sampleRate = 16000
                val bufSize = AudioRecord.getMinBufferSize(
                    sampleRate,
                    AudioFormat.CHANNEL_IN_MONO,
                    AudioFormat.ENCODING_PCM_16BIT
                ).coerceAtLeast(3200)

                val rec = AudioRecord(
                    MediaRecorder.AudioSource.MIC,
                    sampleRate,
                    AudioFormat.CHANNEL_IN_MONO,
                    AudioFormat.ENCODING_PCM_16BIT,
                    bufSize
                )
                if (rec.state != AudioRecord.STATE_INITIALIZED) {
                    rec.release()
                    withContext(Dispatchers.Main) {
                        Toast.makeText(context, "Mikrofon başlatılamadı", Toast.LENGTH_SHORT).show()
                        stopListening()
                    }
                    return@launch
                }
                localRecord = rec
                rec.startRecording()
                val buf = ShortArray(1024)
                while (isActive && isListening) {
                    val read = rec.read(buf, 0, buf.size)
                    if (read > 0) {
                        val norm = computeNormLevel(buf, read)
                        withContext(Dispatchers.Main) {
                            updateLevelUi(norm)
                        }
                    }
                }
            } catch (e: Exception) {
                withContext(Dispatchers.Main) {
                    if (_binding != null && isListening) {
                        stopListening()
                    }
                }
            }
        }
    }

    private fun computeNormLevel(samples: ShortArray, count: Int): Float {
        if (count <= 0) return 0f
        var sumSq = 0.0
        for (i in 0 until count) {
            val s = samples[i].toDouble()
            sumSq += s * s
        }
        val rms = sqrt(sumSq / count)
        val db = if (rms > 1.0) 20.0 * log10(rms / 32768.0) else -60.0
        return ((db + 60.0) / 60.0).toFloat().coerceIn(0f, 1f)
    }

    private fun updateLevelUi(normLevel: Float) {
        if (_binding == null) return
        val pct = (normLevel * 100f).toInt().coerceIn(0, 100)
        val db = ((normLevel * 60f) - 60f).toInt().coerceIn(-60, 0)
        binding.audioWaveView.level = normLevel
        binding.progressSound.setProgressCompat(pct, true)
        binding.tvSoundLevel.text = "$db dB"
    }

    private fun stopListening() {
        isListening = false
        listenJob?.cancel()
        listenJob = null

        runCatching { audioSocket?.close() }
        audioSocket = null

        runCatching {
            audioTrack?.let { track ->
                if (track.state == AudioTrack.STATE_INITIALIZED && track.playState == AudioTrack.PLAYSTATE_PLAYING) {
                    track.stop()
                }
                track.release()
            }
        }
        audioTrack = null

        runCatching {
            localRecord?.let { rec ->
                if (rec.state == AudioRecord.STATE_INITIALIZED && rec.recordingState == AudioRecord.RECORDSTATE_RECORDING) {
                    rec.stop()
                }
                rec.release()
            }
        }
        localRecord = null

        if (_binding != null) {
            binding.btnToggleListen.text = "Dinlemeyi Başlat"
            binding.audioWaveView.isActive = false
            binding.audioWaveView.level = 0f
            binding.progressSound.setProgressCompat(0, true)
            binding.tvSoundLevel.text = "-60 dB"
            binding.tvListenStatus.text = "Dinlemeye Hazır"
            binding.tvListenHint.text = "Bebek odasındaki sesleri canlı olarak duyun"
            refreshConnectionUi()
        }
    }

    override fun onDestroyView() {
        stopListening()
        _binding = null
        super.onDestroyView()
    }
}
