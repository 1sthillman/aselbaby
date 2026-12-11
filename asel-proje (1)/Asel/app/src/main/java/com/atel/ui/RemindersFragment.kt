package com.atel.ui

import android.Manifest
import android.app.TimePickerDialog
import android.content.pm.PackageManager
import android.os.Build
import android.os.Bundle
import android.view.LayoutInflater
import android.view.View
import android.view.ViewGroup
import android.widget.TextView
import android.widget.Toast
import androidx.activity.result.contract.ActivityResultContracts
import androidx.core.content.ContextCompat
import androidx.fragment.app.Fragment
import androidx.lifecycle.lifecycleScope
import androidx.recyclerview.widget.LinearLayoutManager
import com.atel.R
import com.atel.data.AselDatabase
import com.atel.data.Reminder
import com.atel.databinding.FragmentRemindersBinding
import com.atel.reminder.ReminderWorker
import com.google.android.material.button.MaterialButton
import com.google.android.material.chip.Chip
import com.google.android.material.chip.ChipGroup
import com.google.android.material.dialog.MaterialAlertDialogBuilder
import com.google.android.material.textfield.TextInputEditText
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

class RemindersFragment : Fragment() {

    private var _binding: FragmentRemindersBinding? = null
    private val binding get() = _binding!!

    private lateinit var database: AselDatabase
    private lateinit var adapter: RemindersAdapter
    private lateinit var historyAdapter: ReminderHistoryAdapter
    private var currentTab = 0 // 0 = Aktif, 1 = Geçmiş

    private val notifPermLauncher = registerForActivityResult(
        ActivityResultContracts.RequestPermission()
    ) { granted ->
        if (!granted) {
            Toast.makeText(requireContext(), "Hatırlatma bildirimleri için izin gerekebilir", Toast.LENGTH_SHORT).show()
        }
        showReminderEditorDialog(existing = null)
    }

    override fun onCreateView(
        inflater: LayoutInflater,
        container: ViewGroup?,
        savedInstanceState: Bundle?
    ): View {
        _binding = FragmentRemindersBinding.inflate(inflater, container, false)
        return binding.root
    }

    override fun onViewCreated(view: View, savedInstanceState: Bundle?) {
        super.onViewCreated(view, savedInstanceState)

        database = AselDatabase.getInstance(requireContext())
        
        // Setup Reminder adapter
        binding.rvReminders.layoutManager = LinearLayoutManager(requireContext())
        adapter = RemindersAdapter(emptyList(), database, viewLifecycleOwner.lifecycleScope) { reminder ->
            showReminderActionsDialog(reminder)
        }
        binding.rvReminders.adapter = adapter

        // Setup History adapter
        binding.rvReminderHistory.layoutManager = LinearLayoutManager(requireContext())
        historyAdapter = ReminderHistoryAdapter(emptyList())
        binding.rvReminderHistory.adapter = historyAdapter

        // Setup tabs
        binding.tabLayout.addOnTabSelectedListener(object : com.google.android.material.tabs.TabLayout.OnTabSelectedListener {
            override fun onTabSelected(tab: com.google.android.material.tabs.TabLayout.Tab) {
                currentTab = tab.position
                when (tab.position) {
                    0 -> {
                        binding.rvReminders.visibility = View.VISIBLE
                        binding.rvReminderHistory.visibility = View.GONE
                        binding.fabAddReminder.visibility = View.VISIBLE
                        loadReminders()
                    }
                    1 -> {
                        binding.rvReminders.visibility = View.GONE
                        binding.rvReminderHistory.visibility = View.VISIBLE
                        binding.fabAddReminder.visibility = View.GONE
                        loadReminderHistory()
                    }
                }
            }

            override fun onTabUnselected(tab: com.google.android.material.tabs.TabLayout.Tab) {}
            override fun onTabReselected(tab: com.google.android.material.tabs.TabLayout.Tab) {}
        })

        binding.fabAddReminder.attachSpringPress {
            if (Build.VERSION.SDK_INT >= 33 &&
                ContextCompat.checkSelfPermission(requireContext(), Manifest.permission.POST_NOTIFICATIONS)
                != PackageManager.PERMISSION_GRANTED
            ) {
                notifPermLauncher.launch(Manifest.permission.POST_NOTIFICATIONS)
            } else {
                showReminderEditorDialog(existing = null)
            }
        }

        loadReminders()
    }

    private fun showReminderEditorDialog(existing: Reminder?) {
        val dialog = com.google.android.material.bottomsheet.BottomSheetDialog(requireContext())
        dialog.behavior.state = com.google.android.material.bottomsheet.BottomSheetBehavior.STATE_EXPANDED
        dialog.behavior.skipCollapsed = true
        
        val dialogView = layoutInflater.inflate(R.layout.bottom_sheet_add_reminder, null)
        dialog.setContentView(dialogView)

        val etTitle = dialogView.findViewById<TextInputEditText>(R.id.etReminderTitle)
        val etDescription = dialogView.findViewById<TextInputEditText>(R.id.etReminderDescription)
        val chipGroupCategory = dialogView.findViewById<ChipGroup>(R.id.chipGroupCategory)
        val tvTime = dialogView.findViewById<TextView>(R.id.tvSelectedTime)
        val btnSelectTime = dialogView.findViewById<MaterialButton>(R.id.btnSelectTime)
        val switchRandomSound = dialogView.findViewById<com.google.android.material.switchmaterial.SwitchMaterial>(R.id.switchRandomSound)
        val tvSelectedSound = dialogView.findViewById<TextView>(R.id.tvSelectedSound)
        val btnSelectSound = dialogView.findViewById<MaterialButton>(R.id.btnSelectSound)
        val dayChips = listOf<Chip>(
            dialogView.findViewById(R.id.cbMonday),
            dialogView.findViewById(R.id.cbTuesday),
            dialogView.findViewById(R.id.cbWednesday),
            dialogView.findViewById(R.id.cbThursday),
            dialogView.findViewById(R.id.cbFriday),
            dialogView.findViewById(R.id.cbSaturday),
            dialogView.findViewById(R.id.cbSunday)
        )

        var selectedHour = existing?.hour ?: 9
        var selectedMinute = existing?.minute ?: 0
        var selectedSound = existing?.notificationSound ?: "default"
        var randomSound = existing?.randomSound ?: false

        if (existing != null) {
            etTitle.setText(existing.title)
            etDescription.setText(existing.description)
            val chipId = when (existing.type) {
                "medicine" -> R.id.chipCatMedicine
                "vitamin" -> R.id.chipCatVitamin
                "food" -> R.id.chipCatFood
                "diaper" -> R.id.chipCatDiaper
                else -> R.id.chipCatOther
            }
            chipGroupCategory.check(chipId)
            dayChips.forEachIndexed { index, chip ->
                chip.isChecked = existing.days.contains((index + 1).toString())
            }
        }

        tvTime.text = String.format("%02d:%02d", selectedHour, selectedMinute)
        switchRandomSound.isChecked = randomSound
        updateSoundLabel(tvSelectedSound, selectedSound)

        btnSelectTime.setOnClickListener {
            TimePickerDialog(requireContext(), { _, hour, minute ->
                selectedHour = hour
                selectedMinute = minute
                tvTime.text = String.format("%02d:%02d", hour, minute)
            }, selectedHour, selectedMinute, true).show()
        }

        switchRandomSound.setOnCheckedChangeListener { _, isChecked ->
            randomSound = isChecked
            btnSelectSound.isEnabled = !isChecked
        }
        btnSelectSound.isEnabled = !randomSound

        btnSelectSound.setOnClickListener {
            showSoundPickerDialog { sound ->
                selectedSound = sound
                updateSoundLabel(tvSelectedSound, sound)
                // Ses önizleme - seçilen sesi çal
                playSound(sound)
            }
        }

        val tvDialogTitle = dialogView.findViewById<TextView>(R.id.tvDialogTitle)
        tvDialogTitle.text = if (existing == null) "Yeni Hatırlatma" else "Hatırlatmayı Düzenle"

        val btnCancel = dialogView.findViewById<MaterialButton>(R.id.btnCancel)
        val btnSave = dialogView.findViewById<MaterialButton>(R.id.btnSave)

        btnCancel.setOnClickListener {
            dialog.dismiss()
        }

        btnSave.setOnClickListener {
            val title = etTitle.text?.toString()?.trim().orEmpty()
            if (title.isEmpty()) {
                Toast.makeText(requireContext(), "Lütfen başlık girin", Toast.LENGTH_SHORT).show()
                return@setOnClickListener
            }

            val selectedDays = dayChips.mapIndexedNotNull { index, chip ->
                if (chip.isChecked) (index + 1).toString() else null
            }.joinToString("")

            if (selectedDays.isEmpty()) {
                Toast.makeText(requireContext(), "Lütfen en az bir gün seçin", Toast.LENGTH_SHORT).show()
                return@setOnClickListener
            }

            val (typeKey, typeIcon) = when (chipGroupCategory.checkedChipId) {
                R.id.chipCatMedicine -> "medicine" to "💊"
                R.id.chipCatVitamin -> "vitamin" to "☀️"
                R.id.chipCatFood -> "food" to "🍼"
                R.id.chipCatDiaper -> "diaper" to "👶"
                else -> "other" to "⭐"
            }

            val reminder = (existing ?: Reminder()).copy(
                title = title,
                description = etDescription.text?.toString()?.trim().orEmpty(),
                type = typeKey,
                icon = typeIcon,
                hour = selectedHour,
                minute = selectedMinute,
                time = String.format("%02d:%02d", selectedHour, selectedMinute),
                days = selectedDays,
                enabled = existing?.enabled ?: true,
                notificationSound = selectedSound,
                randomSound = randomSound
            )

            viewLifecycleOwner.lifecycleScope.launch {
                val saved = withContext(Dispatchers.IO) {
                    if (existing == null) {
                        val id = database.reminderDao().insertReminder(reminder)
                        reminder.copy(id = id)
                    } else {
                        database.reminderDao().updateReminder(reminder)
                        reminder
                    }
                }
                ReminderWorker.schedule(requireContext(), saved)
                loadReminders()
                Toast.makeText(
                    requireContext(),
                    if (existing == null) "Hatırlatma eklendi" else "Hatırlatma güncellendi",
                    Toast.LENGTH_SHORT
                ).show()
                dialog.dismiss()
            }
        }

        dialog.show()
    }

    private fun showReminderActionsDialog(reminder: Reminder) {
        val options = arrayOf("Düzenle", "Sil")
        MaterialAlertDialogBuilder(requireContext())
            .setTitle("${reminder.icon} ${reminder.title}")
            .setItems(options) { _, which ->
                when (which) {
                    0 -> showReminderEditorDialog(existing = reminder)
                    1 -> {
                        MaterialAlertDialogBuilder(requireContext())
                            .setTitle("Hatırlatmayı Sil")
                            .setMessage("${reminder.title} hatırlatmasını silmek istediğinize emin misiniz?")
                            .setPositiveButton("Sil") { _, _ ->
                                viewLifecycleOwner.lifecycleScope.launch {
                                    withContext(Dispatchers.IO) {
                                        database.reminderDao().deleteReminder(reminder)
                                    }
                                    ReminderWorker.cancel(requireContext(), reminder.id)
                                    loadReminders()
                                    Toast.makeText(requireContext(), "Hatırlatma silindi", Toast.LENGTH_SHORT).show()
                                }
                            }
                            .setNegativeButton("İptal", null)
                            .show()
                    }
                }
            }
            .show()
    }

    private fun loadReminders() {
        viewLifecycleOwner.lifecycleScope.launch {
            val reminders = withContext(Dispatchers.IO) {
                database.reminderDao().getAllReminders()
            }
            if (_binding == null) return@launch
            if (reminders.isEmpty()) {
                binding.rvReminders.visibility = View.GONE
                binding.layoutEmpty.visibility = View.VISIBLE
            } else {
                binding.rvReminders.visibility = View.VISIBLE
                binding.layoutEmpty.visibility = View.GONE
                adapter.updateReminders(reminders)
            }
        }
    }

    private fun loadReminderHistory() {
        viewLifecycleOwner.lifecycleScope.launch {
            val history = withContext(Dispatchers.IO) {
                database.reminderHistoryDao().getRecentHistory(100)
            }

            if (_binding == null) return@launch

            historyAdapter.updateData(history)
        }
    }

    private fun showSoundPickerDialog(onSoundSelected: (String) -> Unit) {
        val sounds = listOf(
            "default" to "Telefon Varsayılanı",
            "notif_baby_papa" to "Baby Papa",
            "notif_patrick" to "Patrick Jane",
            "notif_horror" to "Horror Meme",
            "notif_meow" to "Meow",
            "notif_kante" to "Kanté",
            "notif_caresiz" to "Çaresiz",
            "notif_yarab" to "Ya Rab",
            "notif_ne_diyo" to "Ne Diyo",
            "notif_sweet" to "Sweet Cigaret"
        )

        MaterialAlertDialogBuilder(requireContext())
            .setTitle("Bildirim Sesi Seç")
            .setItems(sounds.map { it.second }.toTypedArray()) { _, which ->
                onSoundSelected(sounds[which].first)
            }
            .setNegativeButton("İptal", null)
            .show()
    }

    private fun updateSoundLabel(textView: TextView, soundKey: String) {
        val label = when (soundKey) {
            "default" -> "Telefon Varsayılanı"
            "notif_baby_papa" -> "Baby Papa"
            "notif_patrick" -> "Patrick Jane"
            "notif_horror" -> "Horror Meme"
            "notif_meow" -> "Meow"
            "notif_kante" -> "Kanté"
            "notif_caresiz" -> "Çaresiz"
            "notif_yarab" -> "Ya Rab"
            "notif_ne_diyo" -> "Ne Diyo"
            "notif_sweet" -> "Sweet Cigaret"
            else -> "Telefon Varsayılanı"
        }
        textView.text = "Seçili: $label"
    }

    private var mediaPlayer: android.media.MediaPlayer? = null

    private fun playSound(soundKey: String) {
        try {
            // Önceki ses varsa durdur
            mediaPlayer?.release()
            mediaPlayer = null

            if (soundKey == "default") {
                // Default notification ses
                val defaultUri = android.media.RingtoneManager.getDefaultUri(android.media.RingtoneManager.TYPE_NOTIFICATION)
                val ringtone = android.media.RingtoneManager.getRingtone(requireContext(), defaultUri)
                ringtone?.play()
            } else {
                // Custom sound
                val resId = resources.getIdentifier(soundKey, "raw", requireContext().packageName)
                if (resId != 0) {
                    mediaPlayer = android.media.MediaPlayer.create(requireContext(), resId)
                    mediaPlayer?.setOnCompletionListener {
                        it.release()
                        mediaPlayer = null
                    }
                    mediaPlayer?.start()
                }
            }
        } catch (e: Exception) {
            e.printStackTrace()
        }
    }

    override fun onDestroyView() {
        mediaPlayer?.release()
        mediaPlayer = null
        _binding = null
        super.onDestroyView()
    }
}
