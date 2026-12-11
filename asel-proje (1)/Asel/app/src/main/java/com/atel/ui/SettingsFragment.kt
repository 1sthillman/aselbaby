package com.atel.ui

import android.Manifest
import android.content.Intent
import android.content.pm.PackageManager
import android.os.Build
import android.os.Bundle
import android.view.LayoutInflater
import android.view.View
import android.view.ViewGroup
import android.widget.Toast
import androidx.activity.result.contract.ActivityResultContracts
import androidx.appcompat.app.AppCompatDelegate
import androidx.core.content.ContextCompat
import androidx.fragment.app.Fragment
import androidx.lifecycle.lifecycleScope
import com.atel.R
import com.atel.audio.BabyProfile
import com.atel.audio.CryDetector
import com.atel.audio.MusicManager
import com.atel.core.AselSettings
import com.atel.core.PrefsKV
import com.atel.core.Role
import com.atel.databinding.FragmentSettingsBinding
import com.atel.net.Link
import com.atel.net.Pairing
import com.atel.service.BabyService
import com.atel.service.Hub
import com.atel.service.ParentService
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch

class SettingsFragment : Fragment() {

    private var _binding: FragmentSettingsBinding? = null
    private val binding get() = _binding!!

    private val kv by lazy { PrefsKV(requireContext()) }
    private val settings by lazy { AselSettings(kv) }
    private val musicManager by lazy { MusicManager.getInstance(requireContext()) }

    private val permLauncher = registerForActivityResult(
        ActivityResultContracts.RequestMultiplePermissions()
    ) { results ->
        if (results.values.all { it }) {
            settings.wantRunning = true
            startSelectedService(settings.isBabyMode)
            Toast.makeText(context, "Servis başlatıldı", Toast.LENGTH_SHORT).show()
        } else {
            Toast.makeText(context, "Servis için gerekli izinleri onaylayın", Toast.LENGTH_SHORT).show()
        }
    }

    override fun onCreateView(
        inflater: LayoutInflater,
        container: ViewGroup?,
        savedInstanceState: Bundle?
    ): View {
        _binding = FragmentSettingsBinding.inflate(inflater, container, false)
        return binding.root
    }

    override fun onViewCreated(view: View, savedInstanceState: Bundle?) {
        super.onViewCreated(view, savedInstanceState)
        loadSettings()
        setupListeners()
    }

    override fun onResume() {
        super.onResume()
        loadSettings()
    }

    private fun loadSettings() {
        when (settings.role) {
            Role.BABY -> binding.radioMode.check(R.id.radioBabyMode)
            Role.PARENT -> binding.radioMode.check(R.id.radioParentMode)
            Role.NONE -> binding.radioMode.clearCheck()
        }

        binding.switchAutoLullaby.setOnCheckedChangeListener(null)
        binding.switchAutoLullaby.isChecked = settings.autoLullabyOnCry

        val sensPct = (settings.sensitivity * 100f).coerceIn(0f, 100f)
        val snapped = (kotlin.math.round(sensPct / 5f) * 5f).coerceIn(0f, 100f)
        binding.sliderSensitivity.value = snapped
        updateSensitivityText(snapped.toInt())

        binding.switchDarkMode.isChecked = settings.darkModeEnabled
        binding.switchNotifications.isChecked = settings.notificationsEnabled
        binding.switchSound.isChecked = settings.soundEnabled
        binding.switchVibration.isChecked = settings.vibrationEnabled
        binding.switchAutoListen.isChecked = settings.autoListenOnCry

        updateCardVisibility()
        setupAutoLullabyListener()
    }

    private fun updateCardVisibility() {
        // Auto Listen kartı sadece Ebeveyn modunda görünsün
        binding.cardAutoListen.visibility = if (settings.role == Role.PARENT) View.VISIBLE else View.GONE
    }

    private fun setupAutoLullabyListener() {
        binding.switchAutoLullaby.setOnCheckedChangeListener { _, isChecked ->
            settings.autoLullabyOnCry = isChecked
            musicManager.setAutoPlayEnabled(isChecked)
            if (Link.isConnected()) {
                viewLifecycleOwner.lifecycleScope.launch(Dispatchers.IO) {
                    Link.sendLullabyCommand(
                        play = false,
                        autoOnCry = isChecked,
                        volume = settings.lullabyVolume,
                        useCustom = settings.selectedLullabyType == "custom"
                    )
                }
            }
            Toast.makeText(
                context,
                if (isChecked) "Ağlayınca otomatik ninni açıldı" else "Ağlayınca otomatik ninni kapatıldı",
                Toast.LENGTH_SHORT
            ).show()
        }
    }

    private fun setupListeners() {
        binding.radioMode.setOnCheckedChangeListener { _, checkedId ->
            val newRole = when (checkedId) {
                R.id.radioBabyMode -> Role.BABY
                R.id.radioParentMode -> Role.PARENT
                else -> return@setOnCheckedChangeListener
            }
            if (settings.role != newRole) {
                settings.role = newRole
                if (newRole == Role.BABY && settings.code == null) {
                    settings.code = Pairing.generate()
                }
                if (settings.wantRunning) {
                    startSelectedService(newRole == Role.BABY)
                }
                updateCardVisibility()
            }
        }

        binding.sliderSensitivity.addOnChangeListener { _, value, fromUser ->
            updateSensitivityText(value.toInt())
            if (fromUser) {
                settings.sensitivity = value / 100f
            }
        }

        binding.btnResetLearning.setOnClickListener {
            CryDetector(kv).resetLearning()
            BabyProfile(kv).reset()
            Toast.makeText(context, "Öğrenme profili sıfırlandı", Toast.LENGTH_SHORT).show()
        }

        binding.switchDarkMode.setOnCheckedChangeListener { _, isChecked ->
            if (settings.darkModeEnabled != isChecked) {
                settings.darkModeEnabled = isChecked
                AppCompatDelegate.setDefaultNightMode(
                    if (isChecked) AppCompatDelegate.MODE_NIGHT_YES
                    else AppCompatDelegate.MODE_NIGHT_NO
                )
            }
        }

        binding.switchNotifications.setOnCheckedChangeListener { _, isChecked ->
            settings.notificationsEnabled = isChecked
        }

        binding.switchSound.setOnCheckedChangeListener { _, isChecked ->
            settings.soundEnabled = isChecked
        }

        binding.switchVibration.setOnCheckedChangeListener { _, isChecked ->
            settings.vibrationEnabled = isChecked
        }

        binding.switchAutoListen.setOnCheckedChangeListener { _, isChecked ->
            settings.autoListenOnCry = isChecked
            Toast.makeText(
                context,
                if (isChecked) "Ağlama algılandığında otomatik dinleme açıldı" else "Otomatik dinleme kapatıldı",
                Toast.LENGTH_SHORT
            ).show()
        }

        binding.btnStartService.attachSpringPress {
            if (settings.role == Role.NONE) {
                Toast.makeText(context, "Önce cihaz modunu seçin", Toast.LENGTH_SHORT).show()
                return@attachSpringPress
            }
            if (settings.code == null) {
                if (settings.role == Role.BABY) {
                    settings.code = Pairing.generate()
                } else {
                    Toast.makeText(context, "Önce ana sayfadan eşleştirme kodunu girin", Toast.LENGTH_SHORT).show()
                    return@attachSpringPress
                }
            }

            val wanted = mutableListOf<String>()
            if (settings.role == Role.BABY) wanted += Manifest.permission.RECORD_AUDIO
            if (Build.VERSION.SDK_INT >= 33) wanted += Manifest.permission.POST_NOTIFICATIONS
            if (Build.VERSION.SDK_INT >= 29) wanted += Manifest.permission.ACCESS_FINE_LOCATION
            val missing = wanted.filter {
                ContextCompat.checkSelfPermission(requireContext(), it) != PackageManager.PERMISSION_GRANTED
            }
            if (missing.isNotEmpty()) {
                permLauncher.launch(missing.toTypedArray())
                return@attachSpringPress
            }

            settings.wantRunning = true
            startSelectedService(settings.isBabyMode)
            Toast.makeText(context, "Servis başlatıldı", Toast.LENGTH_SHORT).show()
        }

        binding.btnStopService.attachSpringPress {
            stopAllServices()
            Toast.makeText(context, "Servis durduruldu", Toast.LENGTH_SHORT).show()
        }
    }

    private fun updateSensitivityText(progress: Int) {
        binding.tvSensitivityValue.text = when {
            progress < 34 -> "Rahat"
            progress < 67 -> "Dengeli"
            else -> "Hassas"
        }
    }

    private fun startSelectedService(isBabyMode: Boolean) {
        val ctx = requireContext()
        ctx.stopService(Intent(ctx, BabyService::class.java))
        ctx.stopService(Intent(ctx, ParentService::class.java))
        val target = if (isBabyMode) BabyService::class.java else ParentService::class.java
        runCatching { ctx.startForegroundService(Intent(ctx, target)) }
    }

    private fun stopAllServices() {
        val ctx = requireContext()
        settings.wantRunning = false
        ctx.stopService(Intent(ctx, BabyService::class.java))
        ctx.stopService(Intent(ctx, ParentService::class.java))
        Hub.running = false
        Hub.connected = false
        Hub.lullabyPlaying = false
        Hub.level = 0f
        Hub.set(MascotView.Mood.SLEEP, "Asel uyuyor", "İzlemeyi başlatmak için dokunun")
    }

    override fun onDestroyView() {
        _binding = null
        super.onDestroyView()
    }
}
