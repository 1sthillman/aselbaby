package com.atel.audio

import android.content.Context
import android.media.MediaPlayer
import android.media.MediaRecorder
import android.os.Build
import android.util.Log
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import java.io.File
import java.text.SimpleDateFormat
import java.util.*

/**
 * AudioRecorder - Ses kaydetme ve dinleme
 * 
 * Özellikler:
 * - Ses kaydetme (MP3/M4A)
 * - Kayıtları listeleme
 * - Kayıt dinleme
 * - Kayıt silme
 */
class AudioRecorder(private val context: Context) {
    
    private var mediaRecorder: MediaRecorder? = null
    private var mediaPlayer: MediaPlayer? = null
    
    private val _isRecording = MutableStateFlow(false)
    val isRecording: StateFlow<Boolean> = _isRecording.asStateFlow()
    
    private val _isPlaying = MutableStateFlow(false)
    val isPlaying: StateFlow<Boolean> = _isPlaying.asStateFlow()
    
    private val _recordingDuration = MutableStateFlow(0L)
    val recordingDuration: StateFlow<Long> = _recordingDuration.asStateFlow()
    
    private var currentRecordingFile: File? = null
    private var recordingStartTime: Long = 0
    
    companion object {
        private const val TAG = "AudioRecorder"
        private const val RECORDINGS_DIR = "voice_recordings"
    }
    
    /**
     * Kayıt klasörünü al/oluştur
     */
    private fun getRecordingsDir(): File {
        val dir = File(context.filesDir, RECORDINGS_DIR)
        if (!dir.exists()) {
            dir.mkdirs()
        }
        return dir
    }
    
    /**
     * Ses kaydı başlat
     */
    fun startRecording(): Boolean {
        try {
            if (_isRecording.value) {
                Log.w(TAG, "Already recording")
                return false
            }
            
            // Dosya oluştur
            val timestamp = SimpleDateFormat("yyyyMMdd_HHmmss", Locale.getDefault()).format(Date())
            val fileName = "kayit_$timestamp.m4a"
            currentRecordingFile = File(getRecordingsDir(), fileName)
            
            // MediaRecorder oluştur
            mediaRecorder = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
                MediaRecorder(context)
            } else {
                @Suppress("DEPRECATION")
                MediaRecorder()
            }.apply {
                setAudioSource(MediaRecorder.AudioSource.MIC)
                setOutputFormat(MediaRecorder.OutputFormat.MPEG_4)
                setAudioEncoder(MediaRecorder.AudioEncoder.AAC)
                setAudioEncodingBitRate(128000)
                setAudioSamplingRate(44100)
                setOutputFile(currentRecordingFile?.absolutePath)
                
                try {
                    prepare()
                    start()
                    _isRecording.value = true
                    recordingStartTime = System.currentTimeMillis()
                    Log.d(TAG, "Recording started: ${currentRecordingFile?.name}")
                    return true
                } catch (e: Exception) {
                    Log.e(TAG, "Error starting recording", e)
                    release()
                    mediaRecorder = null
                    return false
                }
            }
            
        } catch (e: Exception) {
            Log.e(TAG, "Error initializing recorder", e)
            return false
        }
    }
    
    /**
     * Ses kaydını durdur
     */
    fun stopRecording(): File? {
        try {
            if (!_isRecording.value) {
                Log.w(TAG, "Not recording")
                return null
            }
            
            mediaRecorder?.apply {
                stop()
                release()
            }
            mediaRecorder = null
            _isRecording.value = false
            
            val duration = System.currentTimeMillis() - recordingStartTime
            _recordingDuration.value = duration
            
            Log.d(TAG, "Recording stopped: ${currentRecordingFile?.name}, duration: ${duration}ms")
            return currentRecordingFile
            
        } catch (e: Exception) {
            Log.e(TAG, "Error stopping recording", e)
            return null
        }
    }
    
    /**
     * Tüm kayıtları listele
     */
    fun getRecordings(): List<RecordingInfo> {
        return getRecordingsDir().listFiles()
            ?.filter { it.extension == "m4a" || it.extension == "mp3" }
            ?.sortedByDescending { it.lastModified() }
            ?.map { file ->
                RecordingInfo(
                    file = file,
                    name = file.nameWithoutExtension,
                    duration = getAudioDuration(file),
                    date = Date(file.lastModified()),
                    size = file.length()
                )
            } ?: emptyList()
    }
    
    /**
     * Kayıt dinle
     */
    fun playRecording(file: File) {
        try {
            stopPlaying() // Önceki çalan varsa durdur
            
            mediaPlayer = MediaPlayer().apply {
                setDataSource(file.absolutePath)
                setOnPreparedListener {
                    start()
                    _isPlaying.value = true
                    Log.d(TAG, "Playing recording: ${file.name}")
                }
                setOnCompletionListener {
                    _isPlaying.value = false
                    Log.d(TAG, "Playback completed")
                }
                setOnErrorListener { _, what, extra ->
                    Log.e(TAG, "Playback error: what=$what, extra=$extra")
                    _isPlaying.value = false
                    true
                }
                prepareAsync()
            }
            
        } catch (e: Exception) {
            Log.e(TAG, "Error playing recording", e)
            _isPlaying.value = false
        }
    }
    
    /**
     * Çalmayı durdur
     */
    fun stopPlaying() {
        try {
            mediaPlayer?.apply {
                if (isPlaying) {
                    stop()
                }
                release()
            }
            mediaPlayer = null
            _isPlaying.value = false
            Log.d(TAG, "Playback stopped")
        } catch (e: Exception) {
            Log.e(TAG, "Error stopping playback", e)
        }
    }
    
    /**
     * Kaydı sil
     */
    fun deleteRecording(file: File): Boolean {
        return try {
            val deleted = file.delete()
            Log.d(TAG, "Recording deleted: ${file.name}, success: $deleted")
            deleted
        } catch (e: Exception) {
            Log.e(TAG, "Error deleting recording", e)
            false
        }
    }
    
    /**
     * Ses dosyasının uzunluğunu al (milisaniye)
     */
    private fun getAudioDuration(file: File): Long {
        var mp: MediaPlayer? = null
        return try {
            mp = MediaPlayer()
            mp.setDataSource(file.absolutePath)
            mp.prepare()
            mp.duration.toLong().coerceAtLeast(0L)
        } catch (e: Exception) {
            Log.e(TAG, "Error getting duration", e)
            0L
        } finally {
            runCatching { mp?.release() }
        }
    }
    
    /**
     * Temizlik
     */
    fun release() {
        if (_isRecording.value) {
            stopRecording()
        }
        stopPlaying()
    }
}

/**
 * Kayıt bilgisi data class
 */
data class RecordingInfo(
    val file: File,
    val name: String,
    val duration: Long, // milliseconds
    val date: Date,
    val size: Long // bytes
) {
    val durationFormatted: String
        get() {
            val seconds = duration / 1000
            val minutes = seconds / 60
            val secs = seconds % 60
            return String.format(Locale.getDefault(), "%d:%02d", minutes, secs)
        }
    
    val sizeFormatted: String
        get() {
            val kb = size / 1024
            return if (kb < 1024) {
                "$kb KB"
            } else {
                val mb = kb / 1024
                "$mb MB"
            }
        }
}
