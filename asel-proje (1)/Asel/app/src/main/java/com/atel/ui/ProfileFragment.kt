package com.atel.ui

import android.app.DatePickerDialog
import android.os.Bundle
import android.view.LayoutInflater
import android.view.View
import android.view.ViewGroup
import android.widget.Toast
import androidx.fragment.app.Fragment
import androidx.lifecycle.lifecycleScope
import com.atel.R
import com.atel.data.AselDatabase
import com.atel.data.BabyProfile
import com.atel.databinding.FragmentProfileBinding
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.text.SimpleDateFormat
import java.util.Calendar
import java.util.Date
import java.util.Locale

class ProfileFragment : Fragment() {

    private var _binding: FragmentProfileBinding? = null
    private val binding get() = _binding!!

    private lateinit var database: AselDatabase
    private var selectedDate: Long? = null

    override fun onCreateView(
        inflater: LayoutInflater,
        container: ViewGroup?,
        savedInstanceState: Bundle?
    ): View {
        _binding = FragmentProfileBinding.inflate(inflater, container, false)
        return binding.root
    }

    override fun onViewCreated(view: View, savedInstanceState: Bundle?) {
        super.onViewCreated(view, savedInstanceState)
        database = AselDatabase.getInstance(requireContext())

        binding.etBirthDate.setOnClickListener { showDatePicker() }
        binding.btnSaveProfile.attachSpringPress { saveProfile() }

        loadProfile()
    }

    private fun showDatePicker() {
        val calendar = Calendar.getInstance().apply {
            selectedDate?.let { timeInMillis = it }
        }
        DatePickerDialog(
            requireContext(),
            { _, year, month, dayOfMonth ->
                calendar.set(year, month, dayOfMonth)
                selectedDate = calendar.timeInMillis
                val dateFormat = SimpleDateFormat("dd/MM/yyyy", Locale.getDefault())
                binding.etBirthDate.setText(dateFormat.format(calendar.time))
                updateAgeDisplay()
            },
            calendar.get(Calendar.YEAR),
            calendar.get(Calendar.MONTH),
            calendar.get(Calendar.DAY_OF_MONTH)
        ).show()
    }

    private fun saveProfile() {
        val name = binding.etBabyName.text?.toString()?.trim().orEmpty()
        val birthDate = selectedDate
        val gender = when (binding.radioGender.checkedRadioButtonId) {
            R.id.radioMale -> "Erkek"
            R.id.radioFemale -> "Kız"
            else -> ""
        }

        if (name.isEmpty()) {
            Toast.makeText(requireContext(), "Lütfen bebek ismini girin", Toast.LENGTH_SHORT).show()
            return
        }
        if (birthDate == null) {
            Toast.makeText(requireContext(), "Lütfen doğum tarihini seçin", Toast.LENGTH_SHORT).show()
            return
        }
        if (gender.isEmpty()) {
            Toast.makeText(requireContext(), "Lütfen cinsiyet seçin", Toast.LENGTH_SHORT).show()
            return
        }

        viewLifecycleOwner.lifecycleScope.launch {
            val profile = BabyProfile(
                id = 1,
                name = name,
                birthDate = birthDate,
                gender = gender
            )
            withContext(Dispatchers.IO) {
                database.babyProfileDao().insertProfile(profile)
            }
            if (_binding != null) {
                binding.tvBabyNameHeader.text = name
                updateAgeDisplay()
                Toast.makeText(requireContext(), "Profil kaydedildi", Toast.LENGTH_SHORT).show()
            }
        }
    }

    private fun loadProfile() {
        viewLifecycleOwner.lifecycleScope.launch {
            val profile = withContext(Dispatchers.IO) {
                database.babyProfileDao().getProfile()
            }
            if (_binding != null && profile != null) {
                binding.etBabyName.setText(profile.name)
                binding.tvBabyNameHeader.text = profile.name.ifBlank { "Minik Asel" }

                if (profile.birthDate > 0L) {
                    val dateFormat = SimpleDateFormat("dd/MM/yyyy", Locale.getDefault())
                    binding.etBirthDate.setText(dateFormat.format(Date(profile.birthDate)))
                    selectedDate = profile.birthDate
                    updateAgeDisplay()
                }

                when (profile.gender) {
                    "Erkek" -> binding.radioGender.check(R.id.radioMale)
                    "Kız" -> binding.radioGender.check(R.id.radioFemale)
                }
            }
        }
    }

    private fun updateAgeDisplay() {
        selectedDate?.let { birthDate ->
            val now = Calendar.getInstance()
            val birth = Calendar.getInstance().apply { timeInMillis = birthDate }

            var monthsDiff = (now.get(Calendar.YEAR) - birth.get(Calendar.YEAR)) * 12 +
                (now.get(Calendar.MONTH) - birth.get(Calendar.MONTH))
            if (now.get(Calendar.DAY_OF_MONTH) < birth.get(Calendar.DAY_OF_MONTH)) {
                monthsDiff = (monthsDiff - 1).coerceAtLeast(0)
            }

            val years = monthsDiff / 12
            val months = monthsDiff % 12
            val days = ((now.timeInMillis - birth.timeInMillis) / (1000L * 60 * 60 * 24)).toInt().coerceAtLeast(0)

            val ageText = when {
                years > 0 -> "$years Yaş $months Ay"
                months > 0 -> "$months Aylık"
                else -> "$days Günlük"
            }

            binding.tvAge.text = ageText
            binding.cardAgeInfo.visibility = View.VISIBLE
        }
    }

    override fun onDestroyView() {
        _binding = null
        super.onDestroyView()
    }
}
