package com.atel.audio

import android.content.Context
import android.media.AudioAttributes
import android.media.MediaPlayer
import android.net.Uri
import android.util.Log
import androidx.documentfile.provider.DocumentFile
import com.atel.core.AselSettings
import com.atel.core.PrefsKV
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch
import java.io.File
import java.io.FileOutputStream

/**
 * MusicManager - Bebek dostu yumuşak geçişli (fade-in) ninni ve özel ses yönetimi.
 */
class MusicManager(private val context: Context) {

    private val settings = AselSettings(PrefsKV(context))
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Main)

    private var mediaPlayer: MediaPlayer? = null
    private var fadeJob: Job? = null

    private val _isPlaying = MutableStateFlow(false)
    val isPlaying: StateFlow<Boolean> = _isPlaying.asStateFlow()

    private val _currentMusicName = MutableStateFlow(settings.selectedLullabyName)
    val currentMusicName: StateFlow<String> = _currentMusicName.asStateFlow()

    private val _volume = MutableStateFlow(settings.lullabyVolume)
    val volume: StateFlow<Float> = _volume.asStateFlow()

    private val _autoPlayEnabled = MutableStateFlow(settings.autoLullabyOnCry)
    val autoPlayEnabled: StateFlow<Boolean> = _autoPlayEnabled.asStateFlow()

    private val _syncStatus = MutableStateFlow(
        if (settings.pendingAudioSync) "Bağlantıda gönderilecek" else "Hazır"
    )
    val syncStatus: StateFlow<String> = _syncStatus.asStateFlow()

    companion object {
        private const val TAG = "MusicManager"
        private const val CACHE_DIR = "lullaby_cache"
        private const val MAX_SYNC_BYTES = 15L * 1024L * 1024L

        @Volatile
        private var instance: MusicManager? = null

        fun getInstance(context: Context): MusicManager {
            return instance ?: synchronized(this) {
                instance ?: MusicManager(context.applicationContext).also { instance = it }
            }
        }
    }

    fun getCacheDir(): File {
        val dir = File(context.filesDir, CACHE_DIR)
        if (!dir.exists()) dir.mkdirs()
        return dir
    }

    fun getActiveCustomFile(): File? {
        val path = settings.customLullabyPath ?: return null
        val f = File(path)
        return if (f.exists() && f.length() > 0L) f else null
    }

    fun refreshFromSettings() {
        _autoPlayEnabled.value = settings.autoLullabyOnCry
        _volume.value = settings.lullabyVolume
        _currentMusicName.value = settings.selectedLullabyName
    }

    fun setSyncStatus(status: String) {
        _syncStatus.value = status
    }

    /**
     * Seçilen ses dosyasını uygulama içi önbelleğe güvenli şekilde kopyalar (max 15 MB).
     */
    fun cacheCustomAudioFromUri(uri: Uri): Pair<File, String>? {
        return try {
            val doc = DocumentFile.fromSingleUri(context, uri)
            val displayName = doc?.name ?: "Özel Ninni"
            val outFile = File(getCacheDir(), "custom_lullaby.audio")
            val tmpFile = File(getCacheDir(), "custom_lullaby.tmp")

            context.contentResolver.openInputStream(uri)?.use { input ->
                FileOutputStream(tmpFile).use { output ->
                    val buf = ByteArray(8192)
                    var total = 0L
                    while (true) {
                        val read = input.read(buf)
                        if (read <= 0) break
                        total += read
                        if (total > MAX_SYNC_BYTES) {
                            tmpFile.delete()
                            return null
                        }
                        output.write(buf, 0, read)
                    }
                }
            } ?: return null

            if (outFile.exists()) outFile.delete()
            tmpFile.renameTo(outFile)

            settings.customLullabyPath = outFile.absolutePath
            settings.selectedLullabyType = "custom"
            settings.selectedLullabyName = displayName
            settings.pendingAudioSync = true
            _currentMusicName.value = displayName
            _syncStatus.value = "Senkronize edilmeye hazır"
            outFile to displayName
        } catch (e: Exception) {
            Log.e(TAG, "Error caching custom audio", e)
            null
        }
    }

    /**
     * Kaydedilmiş bir ses kaydını aktif ninni olarak ayarlar.
     */
    fun selectVoiceRecordingAsLullaby(sourceFile: File, displayName: String): File? {
        return try {
            if (!sourceFile.exists() || sourceFile.length() == 0L || sourceFile.length() > MAX_SYNC_BYTES) {
                return null
            }
            val outFile = File(getCacheDir(), "custom_lullaby.audio")
            val tmpFile = File(getCacheDir(), "custom_lullaby.tmp")
            sourceFile.copyTo(tmpFile, overwrite = true)
            if (outFile.exists()) outFile.delete()
            tmpFile.renameTo(outFile)

            settings.customLullabyPath = outFile.absolutePath
            settings.selectedLullabyType = "custom"
            settings.selectedLullabyName = displayName
            settings.pendingAudioSync = true
            _currentMusicName.value = displayName
            _syncStatus.value = "Senkronize edilmeye hazır"
            outFile
        } catch (e: Exception) {
            Log.e(TAG, "Error selecting voice recording", e)
            null
        }
    }

    fun selectDefaultLullaby() {
        settings.selectedLullabyType = "default"
        settings.selectedLullabyName = "Dahili Ninni"
        _currentMusicName.value = "Dahili Ninni"
    }

    /**
     * Aktif seçime göre (özel dosya varsa özel, yoksa dahili) yumuşak fade-in ile çalar.
     */
    fun playActiveLullaby() {
        val custom = getActiveCustomFile()
        if (settings.selectedLullabyType == "custom" && custom != null) {
            playFile(custom, settings.selectedLullabyName)
        } else {
            playDefaultLullaby()
        }
    }

    /**
     * Dahili ninni müziğini yumuşak fade-in ile çal.
     */
    fun playDefaultLullaby() {
        try {
            stopMusic()
            selectDefaultLullaby()

            val mp = MediaPlayer.create(context, com.atel.R.raw.lullaby)
            if (mp == null) {
                _isPlaying.value = false
                return
            }
            mediaPlayer = mp.apply {
                isLooping = true
                setAudioAttributes(
                    AudioAttributes.Builder()
                        .setUsage(AudioAttributes.USAGE_MEDIA)
                        .setContentType(AudioAttributes.CONTENT_TYPE_MUSIC)
                        .build()
                )
                setVolume(0.02f, 0.02f)
                setOnErrorListener { _, what, extra ->
                    Log.e(TAG, "MediaPlayer error: what=$what, extra=$extra")
                    _isPlaying.value = false
                    true
                }
                start()
            }
            _isPlaying.value = true
            startGentleFadeIn()
        } catch (e: Exception) {
            Log.e(TAG, "Error playing default lullaby", e)
            _isPlaying.value = false
        }
    }

    /**
     * Önbellekteki özel müzik / ses kaydı dosyasını yumuşak fade-in ile çalar.
     */
    fun playFile(file: File, displayName: String) {
        try {
            if (!file.exists() || file.length() == 0L) {
                playDefaultLullaby()
                return
            }
            stopMusic()
            mediaPlayer = MediaPlayer().apply {
                setAudioAttributes(
                    AudioAttributes.Builder()
                        .setUsage(AudioAttributes.USAGE_MEDIA)
                        .setContentType(AudioAttributes.CONTENT_TYPE_MUSIC)
                        .build()
                )
                setDataSource(file.absolutePath)
                isLooping = true
                setVolume(0.02f, 0.02f)
                setOnPreparedListener { mp ->
                    mp.start()
                    _isPlaying.value = true
                    _currentMusicName.value = displayName
                    startGentleFadeIn()
                }
                setOnErrorListener { _, what, extra ->
                    Log.e(TAG, "MediaPlayer error on file: what=$what, extra=$extra")
                    _isPlaying.value = false
                    playDefaultLullaby()
                    true
                }
                prepareAsync()
            }
        } catch (e: Exception) {
            Log.e(TAG, "Error playing file", e)
            playDefaultLullaby()
        }
    }

    fun playCustomMusic(uri: Uri) {
        val cached = cacheCustomAudioFromUri(uri)
        if (cached != null) {
            playFile(cached.first, cached.second)
        } else {
            playDefaultLullaby()
        }
    }

    private fun startGentleFadeIn() {
        fadeJob?.cancel()
        fadeJob = scope.launch {
            val steps = 12
            for (step in 1..steps) {
                val target = _volume.value.coerceIn(0.05f, 1f)
                val current = 0.02f + (target - 0.02f) * (step.toFloat() / steps)
                runCatching { mediaPlayer?.setVolume(current, current) }
                delay(200)
            }
        }
    }

    fun stopMusic() {
        fadeJob?.cancel()
        fadeJob = null
        try {
            mediaPlayer?.apply {
                if (isPlaying) stop()
                release()
            }
            mediaPlayer = null
            _isPlaying.value = false
        } catch (e: Exception) {
            Log.e(TAG, "Error stopping music", e)
            mediaPlayer = null
            _isPlaying.value = false
        }
    }

    fun pauseMusic() {
        fadeJob?.cancel()
        runCatching {
            mediaPlayer?.pause()
            _isPlaying.value = false
        }
    }

    fun resumeMusic() {
        runCatching {
            mediaPlayer?.start()
            _isPlaying.value = true
            startGentleFadeIn()
        }
    }

    fun togglePlayPause() {
        if (_isPlaying.value) {
            stopMusic()
        } else {
            playActiveLullaby()
        }
    }

    fun setVolume(volume: Float) {
        val clamped = volume.coerceIn(0.05f, 1f)
        _volume.value = clamped
        settings.lullabyVolume = clamped
        runCatching { mediaPlayer?.setVolume(clamped, clamped) }
    }

    fun setAutoPlayEnabled(enabled: Boolean) {
        _autoPlayEnabled.value = enabled
        settings.autoLullabyOnCry = enabled
    }

    /**
     * Bebek ağladığında çağrılır: yalnızca kullanıcı ayardan açtıysa (varsayılan kapalı) otomatik çalar.
     */
    fun onCryDetected() {
        if (settings.autoLullabyOnCry && !_isPlaying.value) {
            Log.d(TAG, "Cry detected, auto-playing active lullaby with gentle fade-in")
            playActiveLullaby()
        }
    }

    fun release() {
        stopMusic()
    }
}
