package com.atel.ui

import android.Manifest
import android.app.NotificationManager
import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.graphics.Bitmap
import android.graphics.Color
import android.net.Uri
import android.os.Build
import android.os.Bundle
import android.os.Handler
import android.os.Looper
import android.os.PowerManager
import android.provider.Settings
import android.view.LayoutInflater
import android.view.View
import android.view.ViewGroup
import android.view.WindowInsetsController
import android.view.WindowManager
import android.webkit.JavascriptInterface
import android.webkit.WebChromeClient
import android.webkit.WebSettings
import android.webkit.WebView
import android.webkit.WebViewClient
import android.widget.FrameLayout
import android.widget.ImageView
import android.widget.TextView
import android.widget.Toast
import androidx.activity.result.contract.ActivityResultContracts
import androidx.core.content.ContextCompat
import androidx.fragment.app.Fragment
import androidx.lifecycle.lifecycleScope
import androidx.navigation.fragment.findNavController
import androidx.recyclerview.widget.LinearLayoutManager
import com.atel.R
import com.atel.audio.AudioRecorder
import com.atel.audio.MusicManager
import com.atel.core.AselSettings
import com.atel.core.PrefsKV
import com.atel.core.Role
import com.atel.data.AselDatabase
import com.atel.databinding.FragmentDashboardBinding
import com.atel.net.Link
import com.atel.net.Pairing
import com.atel.service.BabyService
import com.atel.service.Hub
import com.atel.service.ParentService
import com.google.android.material.button.MaterialButton
import com.google.android.material.dialog.MaterialAlertDialogBuilder
import com.google.android.material.slider.Slider
import com.google.android.material.switchmaterial.SwitchMaterial
import com.google.zxing.BarcodeFormat
import com.google.zxing.qrcode.QRCodeWriter
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.collectLatest
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.io.File

class DashboardFragment : Fragment() {

    private var _binding: FragmentDashboardBinding? = null
    private val binding get() = _binding!!

    private val settings by lazy { AselSettings(PrefsKV(requireContext())) }
    private lateinit var musicManager: MusicManager
    private lateinit var audioRecorder: AudioRecorder
    private lateinit var eventsAdapter: EventsAdapter

    private val uiHandler = Handler(Looper.getMainLooper())
    private val refreshTick = object : Runnable {
        override fun run() {
            if (_binding != null) {
                refreshLiveState()
                uiHandler.postDelayed(this, 350)
            }
        }
    }

    private val musicPicker = registerForActivityResult(ActivityResultContracts.OpenDocument()) { uri ->
        uri?.let { pickedUri ->
            runCatching {
                requireContext().contentResolver.takePersistableUriPermission(
                    pickedUri,
                    Intent.FLAG_GRANT_READ_URI_PERMISSION
                )
            }
            viewLifecycleOwner.lifecycleScope.launch {
                val cached = withContext(Dispatchers.IO) {
                    musicManager.cacheCustomAudioFromUri(pickedUri)
                }
                if (cached == null) {
                    Toast.makeText(context, "Ses dosyası yüklenemedi (maks. 15 MB)", Toast.LENGTH_SHORT).show()
                    return@launch
                }
                val (file, name) = cached
                Toast.makeText(context, "Ses seçildi: $name", Toast.LENGTH_SHORT).show()
                syncAudioToBabyIfConnected(file, name)
            }
        }
    }

    private val audioPermissionLauncher = registerForActivityResult(
        ActivityResultContracts.RequestPermission()
    ) { granted ->
        if (granted) startRecording()
        else Toast.makeText(context, "Ses kaydı için mikrofon izni gerekli", Toast.LENGTH_SHORT).show()
    }

    private val monitorPermissionsLauncher = registerForActivityResult(
        ActivityResultContracts.RequestMultiplePermissions()
    ) { results ->
        if (results.values.all { it }) {
            startMonitoringService()
        } else {
            Toast.makeText(context, "İzleme için gerekli izinleri onaylayın", Toast.LENGTH_LONG).show()
        }
    }

    override fun onCreateView(
        inflater: LayoutInflater,
        container: ViewGroup?,
        savedInstanceState: Bundle?
    ): View {
        _binding = FragmentDashboardBinding.inflate(inflater, container, false)
        return binding.root
    }

    override fun onViewCreated(view: View, savedInstanceState: Bundle?) {
        super.onViewCreated(view, savedInstanceState)

        musicManager = MusicManager.getInstance(requireContext())
        audioRecorder = AudioRecorder(requireContext())

        setupWebViewMascot()
        setupRecyclerView()
        setupClickListeners()
        observeStates()
        loadProfileGreeting()
        loadRecentEvents()
        updateRoleSection()
        refreshLiveState()
    }

    override fun onResume() {
        super.onResume()
        musicManager.refreshFromSettings()
        updateRoleSection()
        loadProfileGreeting()
        loadRecentEvents()
        uiHandler.post(refreshTick)
    }

    override fun onPause() {
        uiHandler.removeCallbacks(refreshTick)
        super.onPause()
    }

    private fun setupRecyclerView() {
        eventsAdapter = EventsAdapter()
        binding.rvEvents.apply {
            layoutManager = LinearLayoutManager(context)
            adapter = eventsAdapter
        }
    }

    private fun setupWebViewMascot() {
        binding.webViewMascot.apply {
            settings.apply {
                javaScriptEnabled = true
                domStorageEnabled = true
                allowFileAccess = true
                allowContentAccess = true
                mediaPlaybackRequiresUserGesture = false
                mixedContentMode = WebSettings.MIXED_CONTENT_ALWAYS_ALLOW
                cacheMode = WebSettings.LOAD_NO_CACHE
                useWideViewPort = true
                loadWithOverviewMode = true
                layoutAlgorithm = WebSettings.LayoutAlgorithm.NORMAL
                builtInZoomControls = false
                displayZoomControls = false
                setSupportZoom(false)
                textZoom = 100
            }
            setBackgroundColor(Color.TRANSPARENT)
            setLayerType(WebView.LAYER_TYPE_HARDWARE, null)
            
            // Add JavaScript Interface for app state communication
            addJavascriptInterface(MascotBridge(), "AselApp")
            
            // WebChromeClient for fullscreen support from HTML
            webChromeClient = object : WebChromeClient() {
                private var customView: View? = null
                private var customViewCallback: CustomViewCallback? = null
                
                override fun onPermissionRequest(request: android.webkit.PermissionRequest?) {
                    // WebView getUserMedia() permission handling
                    request?.let { req ->
                        val hasRecordAudio = ContextCompat.checkSelfPermission(
                            requireContext(), 
                            Manifest.permission.RECORD_AUDIO
                        ) == PackageManager.PERMISSION_GRANTED
                        
                        if (hasRecordAudio) {
                            // Grant AUDIO_CAPTURE to WebView
                            req.grant(req.resources)
                        } else {
                            // Request permission from user
                            audioPermissionLauncher.launch(Manifest.permission.RECORD_AUDIO)
                            req.deny()
                        }
                    }
                }
                
                override fun onShowCustomView(view: View, callback: CustomViewCallback) {
                    if (customView != null) {
                        callback.onCustomViewHidden()
                        return
                    }
                    
                    customView = view
                    customViewCallback = callback
                    
                    // Enter immersive fullscreen
                    activity?.window?.let { window ->
                        window.addFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON)
                        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
                            window.setDecorFitsSystemWindows(false)
                            window.insetsController?.let { controller ->
                                controller.hide(
                                    android.view.WindowInsets.Type.statusBars() or
                                    android.view.WindowInsets.Type.navigationBars()
                                )
                                controller.systemBarsBehavior = WindowInsetsController.BEHAVIOR_SHOW_TRANSIENT_BARS_BY_SWIPE
                            }
                        } else {
                            @Suppress("DEPRECATION")
                            window.decorView.systemUiVisibility = (
                                View.SYSTEM_UI_FLAG_FULLSCREEN
                                or View.SYSTEM_UI_FLAG_HIDE_NAVIGATION
                                or View.SYSTEM_UI_FLAG_IMMERSIVE_STICKY
                                or View.SYSTEM_UI_FLAG_LAYOUT_STABLE
                                or View.SYSTEM_UI_FLAG_LAYOUT_FULLSCREEN
                                or View.SYSTEM_UI_FLAG_LAYOUT_HIDE_NAVIGATION
                            )
                        }
                    }
                    
                    // Add fullscreen view to activity
                    (view.parent as? ViewGroup)?.removeView(view)
                    activity?.window?.decorView?.let { decorView ->
                        (decorView as? FrameLayout)?.addView(view, ViewGroup.LayoutParams(
                            ViewGroup.LayoutParams.MATCH_PARENT,
                            ViewGroup.LayoutParams.MATCH_PARENT
                        ))
                    }
                }
                
                override fun onHideCustomView() {
                    customView?.let { view ->
                        (view.parent as? ViewGroup)?.removeView(view)
                    }
                    customView = null
                    customViewCallback?.onCustomViewHidden()
                    customViewCallback = null
                    
                    // Exit immersive fullscreen
                    activity?.window?.let { window ->
                        window.clearFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON)
                        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
                            window.setDecorFitsSystemWindows(true)
                            window.insetsController?.show(
                                android.view.WindowInsets.Type.statusBars() or
                                android.view.WindowInsets.Type.navigationBars()
                            )
                        } else {
                            @Suppress("DEPRECATION")
                            window.decorView.systemUiVisibility = View.SYSTEM_UI_FLAG_VISIBLE
                        }
                    }
                }
            }
            
            webViewClient = WebViewClient()
            
            loadUrl("file:///android_asset/asel_mascot.html")
        }
    }

    private fun openMascotFullscreen() {
        val intent = Intent(requireContext(), MascotFullscreenActivity::class.java)
        startActivity(intent)
    }

    // JavaScript Bridge to communicate app state to mascot
    inner class MascotBridge {
        @JavascriptInterface
        fun getAppState(): String {
            val role = settings.role
            val running = settings.wantRunning || Hub.running
            val mood = when (Hub.mood) {
                MascotView.Mood.ALERT -> "crying"
                MascotView.Mood.HAPPY -> "happy"
                MascotView.Mood.CALM -> "listening"
                MascotView.Mood.LOST -> "searching"
                MascotView.Mood.SLEEP -> "sleeping"
            }
            return """{"mood":"$mood","running":$running,"connected":${Hub.connected},"alarm":${Hub.alarm},"level":${Hub.level}}"""
        }
    }

    private fun updateMascotState() {
        val role = settings.role
        val running = settings.wantRunning || Hub.running
        val mood = when (Hub.mood) {
            MascotView.Mood.ALERT -> "crying"
            MascotView.Mood.HAPPY -> "happy"
            MascotView.Mood.CALM -> "listening"
            MascotView.Mood.LOST -> "searching"
            MascotView.Mood.SLEEP -> "sleeping"
        }
        
        // Send state update to mascot HTML
        val js = """
            if (window.updateBabyState) {
                window.updateBabyState({
                    mood: '$mood',
                    running: $running,
                    connected: ${Hub.connected},
                    alarm: ${Hub.alarm},
                    level: ${Hub.level}
                });
            }
        """.trimIndent()
        
        binding.webViewMascot.post {
            binding.webViewMascot.evaluateJavascript(js, null)
        }
    }

    private fun setupClickListeners() {
        binding.cardProfile.attachSpringPress {
            runCatching { findNavController().navigate(R.id.navigation_profile) }
        }

        binding.cardGrowthTracker.attachSpringPress {
            runCatching { findNavController().navigate(R.id.navigation_growth) }
        }

        binding.cardMilestones.attachSpringPress {
            runCatching { findNavController().navigate(R.id.navigation_milestones) }
        }

        binding.cardListen.attachSpringPress {
            runCatching { findNavController().navigate(R.id.navigation_listen) }
        }

        binding.cardLullaby.attachSpringPress {
            showMusicControlDialog()
        }

        binding.cardRecord.attachSpringPress {
            showRecordingDialog()
        }

        binding.cardPair.attachSpringPress {
            if (settings.role == Role.BABY && settings.code != null) {
                showQrCodeDialog(settings.code!!)
            } else {
                runCatching { findNavController().navigate(R.id.navigation_qr_scanner) }
            }
        }

        binding.btnRoleBaby.attachSpringPress {
            settings.role = Role.BABY
            if (settings.code == null) settings.code = Pairing.generate()
            updateRoleSection()
        }

        binding.btnRoleParent.attachSpringPress {
            settings.role = Role.PARENT
            updateRoleSection()
        }

        binding.btnConfirmPair.attachSpringPress {
            val raw = binding.etPairCode.text?.toString().orEmpty()
            val normalized = Pairing.normalize(raw)
            if (normalized == null) {
                binding.tilPairCode.error = "Kod 12 karakter olmalı"
            } else {
                binding.tilPairCode.error = null
                settings.code = normalized
                updateRoleSection()
                Toast.makeText(context, "Eşleştirme kodu kaydedildi", Toast.LENGTH_SHORT).show()
            }
        }

        binding.btnScanQrInline.attachSpringPress {
            runCatching { findNavController().navigate(R.id.navigation_qr_scanner) }
        }

        binding.btnPairBack.setOnClickListener {
            stopServices()
            settings.role = Role.NONE
            updateRoleSection()
        }

        binding.btnShowQr.setOnClickListener {
            val code = settings.code ?: return@setOnClickListener
            if (settings.role == Role.BABY) {
                showQrCodeDialog(code)
            } else {
                val cm = requireContext().getSystemService(Context.CLIPBOARD_SERVICE) as ClipboardManager
                cm.setPrimaryClip(ClipData.newPlainText("Asel Kodu", Pairing.format(code)))
                Toast.makeText(context, "Kod kopyalandı", Toast.LENGTH_SHORT).show()
            }
        }

        binding.btnToggleMonitor.attachSpringPress {
            if (settings.wantRunning || Hub.running) {
                stopServices()
                updateRoleSection()
            } else {
                requestPermissionsAndStart()
            }
        }

        binding.btnResetRole.setOnClickListener {
            stopServices()
            settings.role = Role.NONE
            settings.code = null
            updateRoleSection()
        }

        binding.btnAlarmMute.setOnClickListener { sendParentAction("mute") }
        binding.btnAlarmYes.setOnClickListener { sendParentAction("yes") }
        binding.btnAlarmNo.setOnClickListener { sendParentAction("no") }
    }

    private fun sendParentAction(action: String) {
        val intent = Intent(requireContext(), ParentService::class.java).setAction(action)
        runCatching { requireContext().startService(intent) }
    }

    private fun updateRoleSection() {
        val role = settings.role
        val code = settings.code

        binding.layoutRolePicker.visibility = View.GONE
        binding.layoutParentPair.visibility = View.GONE
        binding.layoutMonitorControls.visibility = View.GONE

        when {
            role == Role.NONE -> {
                binding.layoutRolePicker.visibility = View.VISIBLE
                binding.tvPairSubtitle.text = "Kamerayla bağlan"
            }
            role == Role.PARENT && code == null -> {
                binding.layoutParentPair.visibility = View.VISIBLE
                binding.tvPairSubtitle.text = "Kamerayla bağlan"
            }
            else -> {
                binding.layoutMonitorControls.visibility = View.VISIBLE
                val formatted = code?.let { Pairing.format(it) } ?: "----"
                binding.tvPairingCode.text = formatted
                binding.tvCodeLabel.text = if (role == Role.BABY) "Bebek Odası Kodu" else "Eşlenen Kod"
                binding.btnShowQr.text = if (role == Role.BABY) "QR Göster" else "Kopyala"
                binding.tvPairSubtitle.text = if (role == Role.BABY) "QR Kodu Göster" else "Yeniden tara"

                val running = settings.wantRunning || Hub.running
                binding.btnToggleMonitor.text = if (running) {
                    "İzlemeyi Durdur"
                } else {
                    if (role == Role.BABY) "Bebek Dinlemeyi Başlat" else "Nöbeti Başlat"
                }
            }
        }
    }

    private fun refreshLiveState() {
        // Update mascot with current app state
        updateMascotState()
        
        val role = settings.role
        val running = settings.wantRunning || Hub.running

        if (role == Role.NONE) {
            binding.tvStatus.text = "Merhaba, ben Asel"
            binding.tvStatusDetail.text = "Başlamak için cihazın görevini seçin"
            binding.tvSubtitle.text = "Kurulum bekleniyor"
        } else if (role == Role.PARENT && settings.code == null) {
            binding.tvStatus.text = "Telefonları Eşleştir"
            binding.tvStatusDetail.text = "Bebek telefonundaki kodu girin veya QR okutun"
            binding.tvSubtitle.text = "Eşleştirme bekleniyor"
        } else {
            binding.tvStatus.text = Hub.head
            binding.tvStatusDetail.text = Hub.sub
            binding.tvSubtitle.text = when {
                Hub.alarm -> "Acil ağlama alarmı!"
                Hub.connected -> "Canlı bağlantı aktif"
                running -> if (role == Role.BABY) "Bebek odası dinleniyor" else "Bebek telefonu aranıyor"
                else -> if (role == Role.BABY) "Bebek modu hazır" else "Ebeveyn modu hazır"
            }
        }

        val dotColor = when (Hub.mood) {
            MascotView.Mood.ALERT -> R.color.baby_crying
            MascotView.Mood.HAPPY, MascotView.Mood.CALM -> R.color.baby_sleeping
            MascotView.Mood.LOST -> R.color.nursery_gold
            MascotView.Mood.SLEEP -> R.color.md_theme_light_primary
        }
        binding.viewStatusDot.backgroundTintList = ContextCompat.getColorStateList(requireContext(), dotColor)

        if (running) {
            binding.layoutTelemetry.visibility = View.VISIBLE
            binding.tvSoundBadge.text = "Ses %${(Hub.level * 100).toInt()}"
            binding.tvBatteryBadge.visibility = if (Hub.battery >= 0) View.VISIBLE else View.GONE
            if (Hub.battery >= 0) {
                binding.tvBatteryBadge.text = if (Hub.charging) "Şarj %${Hub.battery} ⚡" else "Pil %${Hub.battery}"
            }
        } else {
            binding.layoutTelemetry.visibility = View.GONE
        }

        binding.cardAlarmBanner.visibility = if (Hub.alarm && role == Role.PARENT) View.VISIBLE else View.GONE

        // Update lullaby tile text if baby phone is playing remotely
        val activeLullaby = musicManager.isPlaying.value || (role == Role.PARENT && Hub.lullabyPlaying)
        binding.tvMusicStatus.text = if (activeLullaby) "Çalıyor ♪" else "Kapalı"
    }

    private fun requestPermissionsAndStart() {
        val wanted = mutableListOf<String>()
        if (settings.role == Role.BABY) wanted += Manifest.permission.RECORD_AUDIO
        if (Build.VERSION.SDK_INT >= 33) wanted += Manifest.permission.POST_NOTIFICATIONS
        // K7 FIX: Konum izni kaldırıldı (NSD için gerekli değil)

        val missing = wanted.filter {
            ContextCompat.checkSelfPermission(requireContext(), it) != PackageManager.PERMISSION_GRANTED
        }
        if (missing.isNotEmpty()) {
            monitorPermissionsLauncher.launch(missing.toTypedArray())
            return
        }
        startMonitoringService()
    }

    private fun startMonitoringService() {
        val ctx = requireContext()
        val pkg = Uri.parse("package:${ctx.packageName}")
        if (settings.role == Role.PARENT && Build.VERSION.SDK_INT >= 34 &&
            !ctx.getSystemService(NotificationManager::class.java).canUseFullScreenIntent()
        ) {
            Toast.makeText(ctx, "Tam ekran alarm izni verip tekrar Başlat'a dokunun", Toast.LENGTH_LONG).show()
            runCatching { startActivity(Intent(Settings.ACTION_MANAGE_APP_USE_FULL_SCREEN_INTENT, pkg)) }
            return
        }

        settings.wantRunning = true
        val svc = Intent(
            ctx,
            if (settings.role == Role.BABY) BabyService::class.java else ParentService::class.java
        )
        ctx.startForegroundService(svc)

        val pm = ctx.getSystemService(PowerManager::class.java)
        if (!pm.isIgnoringBatteryOptimizations(ctx.packageName)) {
            runCatching { startActivity(Intent(Settings.ACTION_REQUEST_IGNORE_BATTERY_OPTIMIZATIONS, pkg)) }
        }
        updateRoleSection()
    }

    private fun stopServices() {
        val ctx = requireContext()
        settings.wantRunning = false
        ctx.stopService(Intent(ctx, BabyService::class.java))
        ctx.stopService(Intent(ctx, ParentService::class.java))
        Hub.running = false
        Hub.connected = false
        Hub.lullabyPlaying = false
        Hub.alarm = false
        Hub.level = 0f
        Hub.set(MascotView.Mood.SLEEP, "Asel uyuyor", "İzlemeyi başlatmak için dokunun")
    }

    private fun showQrCodeDialog(code: String) {
        val size = (240 * resources.displayMetrics.density).toInt()
        val matrix = QRCodeWriter().encode(code, BarcodeFormat.QR_CODE, size, size)
        val bmp = Bitmap.createBitmap(size, size, Bitmap.Config.RGB_565)
        for (x in 0 until size) {
            for (y in 0 until size) {
                bmp.setPixel(x, y, if (matrix[x, y]) Color.parseColor("#23214A") else Color.WHITE)
            }
        }
        val iv = ImageView(requireContext()).apply {
            setImageBitmap(bmp)
            val pad = (20 * resources.displayMetrics.density).toInt()
            setPadding(pad, pad, pad, pad)
        }
        MaterialAlertDialogBuilder(requireContext())
            .setTitle("Bebek Odası QR Kodu")
            .setMessage("Ebeveyn telefonundan 'QR Eşle' ile bu kodu okutun:\n${Pairing.format(code)}")
            .setView(iv)
            .setPositiveButton("Kapat", null)
            .show()
    }

    private fun observeStates() {
        viewLifecycleOwner.lifecycleScope.launch {
            musicManager.isPlaying.collectLatest { isPlaying ->
                if (_binding != null) {
                    val active = isPlaying || (settings.role == Role.PARENT && Hub.lullabyPlaying)
                    binding.tvMusicStatus.text = if (active) "Çalıyor ♪" else "Kapalı"
                }
            }
        }
    }

    private fun showMusicControlDialog() {
        val layout = layoutInflater.inflate(R.layout.dialog_music_control, null)
        val tvActiveTrack = layout.findViewById<TextView>(R.id.tvActiveTrackName)
        val tvSyncStatus = layout.findViewById<TextView>(R.id.tvSyncStatus)
        val btnDefault = layout.findViewById<MaterialButton>(R.id.btnUseDefaultLullaby)
        val btnPickVoice = layout.findViewById<MaterialButton>(R.id.btnPickVoiceRecording)
        val btnPickFile = layout.findViewById<MaterialButton>(R.id.btnPickAudioFile)
        val tvVolumeVal = layout.findViewById<TextView>(R.id.tvLullabyVolumeValue)
        val slider = layout.findViewById<Slider>(R.id.sliderVolume)
        val switchAutoPlay = layout.findViewById<SwitchMaterial>(R.id.switchAutoPlay)

        fun updateLabels() {
            tvActiveTrack.text = settings.selectedLullabyName
            tvSyncStatus.text = when {
                settings.role == Role.BABY -> "Bebek telefonunda hazır"
                Link.isConnected() && !settings.pendingAudioSync -> "Bebek telefonu ile senkronize ✓"
                settings.pendingAudioSync -> "Bağlandığında otomatik gönderilecek"
                else -> "Yerel mod (eşleşince senkronize olur)"
            }
        }

        updateLabels()
        val initialVol = (kotlin.math.round((musicManager.volume.value * 100f) / 5f) * 5f).coerceIn(5f, 100f)
        slider.value = initialVol
        tvVolumeVal.text = "%${initialVol.toInt()}"
        switchAutoPlay.isChecked = settings.autoLullabyOnCry

        slider.addOnChangeListener { _, value, _ ->
            tvVolumeVal.text = "%${value.toInt()}"
            musicManager.setVolume(value / 100f)
        }

        switchAutoPlay.setOnCheckedChangeListener { _, checked ->
            musicManager.setAutoPlayEnabled(checked)
            if (Link.isConnected()) {
                viewLifecycleOwner.lifecycleScope.launch(Dispatchers.IO) {
                    Link.sendLullabyCommand(
                        play = Hub.lullabyPlaying,
                        autoOnCry = checked,
                        volume = musicManager.volume.value,
                        useCustom = settings.selectedLullabyType == "custom"
                    )
                }
            }
        }

        val dialog = MaterialAlertDialogBuilder(requireContext())
            .setTitle("Ninni & Ses Senkronizasyonu")
            .setView(layout)
            .setPositiveButton("Çal") { _, _ ->
                musicManager.setAutoPlayEnabled(switchAutoPlay.isChecked)
                if (settings.role == Role.PARENT && Link.isConnected()) {
                    viewLifecycleOwner.lifecycleScope.launch(Dispatchers.IO) {
                        val customFile = musicManager.getActiveCustomFile()
                        if (settings.selectedLullabyType == "custom" && settings.pendingAudioSync && customFile != null) {
                            val ok = Link.pushLullabyFile(customFile, settings.selectedLullabyName)
                            if (ok) settings.pendingAudioSync = false
                        }
                        Link.sendLullabyCommand(
                            play = true,
                            autoOnCry = switchAutoPlay.isChecked,
                            volume = musicManager.volume.value,
                            useCustom = settings.selectedLullabyType == "custom"
                        )
                    }
                    Toast.makeText(context, "Bebek telefonunda ninni başlatıldı", Toast.LENGTH_SHORT).show()
                } else {
                    musicManager.playActiveLullaby()
                }
            }
            .setNeutralButton("Durdur") { _, _ ->
                musicManager.setAutoPlayEnabled(switchAutoPlay.isChecked)
                if (settings.role == Role.PARENT && Link.isConnected()) {
                    viewLifecycleOwner.lifecycleScope.launch(Dispatchers.IO) {
                        Link.sendLullabyCommand(
                            play = false,
                            autoOnCry = switchAutoPlay.isChecked,
                            volume = musicManager.volume.value,
                            useCustom = settings.selectedLullabyType == "custom"
                        )
                    }
                }
                musicManager.stopMusic()
            }
            .setNegativeButton("Kapat", null)
            .show()

        btnDefault.setOnClickListener {
            musicManager.selectDefaultLullaby()
            settings.pendingAudioSync = false
            updateLabels()
            Toast.makeText(context, "Dahili ninni seçildi", Toast.LENGTH_SHORT).show()
        }

        btnPickVoice.setOnClickListener {
            dialog.dismiss()
            showVoiceSelectForLullaby()
        }

        btnPickFile.setOnClickListener {
            dialog.dismiss()
            musicPicker.launch(arrayOf("audio/*"))
        }
    }

    private fun showVoiceSelectForLullaby() {
        val recordings = audioRecorder.getRecordings()
        if (recordings.isEmpty()) {
            MaterialAlertDialogBuilder(requireContext())
                .setTitle("Ses Kaydı Bulunamadı")
                .setMessage("Henüz kaydedilmiş bir sesiniz yok. Şimdi sesinizi kaydedip bebeğinize ninni olarak gönderebilirsiniz.")
                .setPositiveButton("Ses Kaydet") { _, _ -> checkAudioPermissionAndRecord() }
                .setNegativeButton("Vazgeç", null)
                .show()
            return
        }
        val names = recordings.map { "🎙️ ${it.name} (${it.durationFormatted})" }.toTypedArray()
        MaterialAlertDialogBuilder(requireContext())
            .setTitle("Ninni Yapılacak Kaydı Seçin")
            .setItems(names) { _, idx ->
                val rec = recordings[idx]
                activateAndSyncVoiceRecording(rec.file, rec.name)
            }
            .setNegativeButton("İptal", null)
            .show()
    }

    private fun activateAndSyncVoiceRecording(sourceFile: File, displayName: String) {
        viewLifecycleOwner.lifecycleScope.launch {
            val cached = withContext(Dispatchers.IO) {
                musicManager.selectVoiceRecordingAsLullaby(sourceFile, displayName)
            }
            if (cached == null) {
                Toast.makeText(context, "Ses kaydı hazırlanamadı", Toast.LENGTH_SHORT).show()
                return@launch
            }
            Toast.makeText(context, "Aktif ninni güncellendi: $displayName", Toast.LENGTH_SHORT).show()
            syncAudioToBabyIfConnected(cached, displayName)
        }
    }

    private fun syncAudioToBabyIfConnected(file: File, displayName: String) {
        if (settings.role != Role.PARENT) return
        if (!Link.isConnected()) {
            Toast.makeText(context, "Bebek telefonu bağlandığında otomatik yüklenecek", Toast.LENGTH_LONG).show()
            return
        }
        viewLifecycleOwner.lifecycleScope.launch(Dispatchers.IO) {
            musicManager.setSyncStatus("Bebek telefonuna yükleniyor...")
            val ok = Link.pushLullabyFile(file, displayName)
            withContext(Dispatchers.Main) {
                if (ok) {
                    settings.pendingAudioSync = false
                    musicManager.setSyncStatus("Bebek telefonu ile senkronize ✓")
                    Toast.makeText(context, "Ses bebek telefonuna senkronize edildi ✓", Toast.LENGTH_SHORT).show()
                } else {
                    musicManager.setSyncStatus("Bağlantıda tekrar denenecek")
                    Toast.makeText(context, "Şimdi gönderilemedi, bağlantıda tekrar denenecek", Toast.LENGTH_SHORT).show()
                }
            }
        }
    }

    private fun showRecordingDialog() {
        val recordings = audioRecorder.getRecordings()
        val options = mutableListOf("🎙️ Yeni Ses Kaydı Yap")
        options.addAll(recordings.map { "🎵 ${it.name} (${it.durationFormatted})" })

        MaterialAlertDialogBuilder(requireContext())
            .setTitle("Ses Kayıtları")
            .setItems(options.toTypedArray()) { _, which ->
                if (which == 0) {
                    checkAudioPermissionAndRecord()
                } else {
                    val recording = recordings[which - 1]
                    showRecordingActions(recording.file, recording.name)
                }
            }
            .setNegativeButton("Kapat", null)
            .show()
    }

    private fun showRecordingActions(file: File, name: String) {
        val actions = arrayOf(
            "▶ Burada Dinle",
            "🌙 Bebeğe Gönder & Ninni Yap",
            "🗑️ Kaydı Sil"
        )
        MaterialAlertDialogBuilder(requireContext())
            .setTitle(name)
            .setItems(actions) { _, which ->
                when (which) {
                    0 -> {
                        audioRecorder.playRecording(file)
                        Toast.makeText(context, "Çalınıyor: $name", Toast.LENGTH_SHORT).show()
                    }
                    1 -> activateAndSyncVoiceRecording(file, name)
                    2 -> {
                        if (audioRecorder.deleteRecording(file)) {
                            Toast.makeText(context, "Kayıt silindi", Toast.LENGTH_SHORT).show()
                        }
                    }
                }
            }
            .setNegativeButton("İptal", null)
            .show()
    }

    private fun checkAudioPermissionAndRecord() {
        if (ContextCompat.checkSelfPermission(requireContext(), Manifest.permission.RECORD_AUDIO)
            == PackageManager.PERMISSION_GRANTED
        ) {
            startRecording()
        } else {
            audioPermissionLauncher.launch(Manifest.permission.RECORD_AUDIO)
        }
    }

    private fun startRecording() {
        if (audioRecorder.startRecording()) {
            MaterialAlertDialogBuilder(requireContext())
                .setTitle("🎙️ Kayıt Yapılıyor")
                .setMessage("Bebeğiniz için sesiniz kaydediliyor... Kaydı tamamladığınızda bebeğe ninni olarak da gönderebilirsiniz.")
                .setPositiveButton("Kaydet") { _, _ ->
                    val file = audioRecorder.stopRecording()
                    if (file != null) {
                        Toast.makeText(context, "Kayıt kaydedildi: ${file.nameWithoutExtension}", Toast.LENGTH_SHORT).show()
                        showRecordingActions(file, file.nameWithoutExtension)
                    }
                }
                .setNegativeButton("İptal") { _, _ ->
                    val file = audioRecorder.stopRecording()
                    file?.delete()
                }
                .setCancelable(false)
                .show()
        } else {
            Toast.makeText(context, "Kayıt başlatılamadı", Toast.LENGTH_SHORT).show()
        }
    }

    private fun loadProfileGreeting() {
        viewLifecycleOwner.lifecycleScope.launch {
            val profile = withContext(Dispatchers.IO) {
                runCatching { AselDatabase.getInstance(requireContext()).babyProfileDao().getProfile() }.getOrNull()
            }
            if (_binding != null) {
                binding.tvGreeting.text = if (!profile?.name.isNullOrBlank()) {
                    "Merhaba, ${profile!!.name} ✨"
                } else {
                    "Merhaba, Asel ✨"
                }
            }
        }
    }

    private fun loadRecentEvents() {
        viewLifecycleOwner.lifecycleScope.launch {
            val events = withContext(Dispatchers.IO) {
                runCatching { AselDatabase.getInstance(requireContext()).cryEventDao().getRecentEvents(10) }
                    .getOrDefault(emptyList())
            }
            if (_binding != null) {
                eventsAdapter.submitList(events)
                binding.cardEmptyEvents.visibility = if (events.isEmpty()) View.VISIBLE else View.GONE
                binding.rvEvents.visibility = if (events.isEmpty()) View.GONE else View.VISIBLE
            }
        }
    }

    override fun onDestroyView() {
        uiHandler.removeCallbacks(refreshTick)
        audioRecorder.stopPlaying()
        _binding = null
        super.onDestroyView()
    }
}
