package com.atel.ui

import android.Manifest
import android.content.Intent
import android.content.pm.PackageManager
import android.graphics.Bitmap
import android.net.Uri
import android.os.Build
import android.os.Bundle
import android.provider.MediaStore
import android.view.LayoutInflater
import android.view.View
import android.view.ViewGroup
import android.widget.ImageView
import android.widget.Toast
import androidx.activity.result.contract.ActivityResultContracts
import androidx.core.content.ContextCompat
import androidx.core.content.FileProvider
import androidx.fragment.app.Fragment
import androidx.lifecycle.lifecycleScope
import androidx.recyclerview.widget.GridLayoutManager
import androidx.recyclerview.widget.LinearLayoutManager
import androidx.recyclerview.widget.RecyclerView
import com.atel.R
import com.atel.data.AselDatabase
import com.atel.data.Milestone
import com.atel.data.PhotoManager
import com.atel.databinding.FragmentMilestonesBinding
import com.google.android.material.dialog.MaterialAlertDialogBuilder
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import org.json.JSONArray
import java.io.File

class MilestonesFragment : Fragment() {

    private var _binding: FragmentMilestonesBinding? = null
    private val binding get() = _binding!!

    private lateinit var database: AselDatabase
    private lateinit var adapter: MilestoneAdapter
    private var allMilestones = listOf<Milestone>()
    private var currentFilter: String? = null

    // Photo handling
    private var photoFileForCamera: File? = null
    private val photoFileNames = mutableListOf<String>()
    private var photoGridAdapter: MilestonePhotoAdapter? = null

    private val cameraLauncher = registerForActivityResult(ActivityResultContracts.TakePicture()) { success ->
        if (success && photoFileForCamera != null) {
            val uri = Uri.fromFile(photoFileForCamera)
            val fileName = PhotoManager.savePhotoFromUri(requireContext(), uri)
            if (fileName != null) {
                photoFileNames.add(fileName)
                photoGridAdapter?.notifyDataSetChanged()
                currentDialogPhotoGrid?.visibility = View.VISIBLE
            } else {
                Toast.makeText(requireContext(), "Fotoğraf kaydedilemedi", Toast.LENGTH_SHORT).show()
            }
            photoFileForCamera?.delete()
            photoFileForCamera = null
        }
    }

    private val galleryLauncher = registerForActivityResult(ActivityResultContracts.GetContent()) { uri ->
        uri?.let {
            val fileName = PhotoManager.savePhotoFromUri(requireContext(), it)
            if (fileName != null) {
                photoFileNames.add(fileName)
                photoGridAdapter?.notifyDataSetChanged()
                currentDialogPhotoGrid?.visibility = View.VISIBLE
            } else {
                Toast.makeText(requireContext(), "Fotoğraf kaydedilemedi", Toast.LENGTH_SHORT).show()
            }
        }
    }

    private val cameraPermissionLauncher = registerForActivityResult(ActivityResultContracts.RequestPermission()) { granted ->
        if (granted) {
            launchCamera()
        } else {
            Toast.makeText(requireContext(), "Kamera izni gerekli", Toast.LENGTH_SHORT).show()
        }
    }

    private val galleryPermissionLauncher = registerForActivityResult(ActivityResultContracts.RequestPermission()) { granted ->
        if (granted) {
            launchGallery()
        } else {
            Toast.makeText(requireContext(), "Galeri izni gerekli", Toast.LENGTH_SHORT).show()
        }
    }

    private var currentDialogPhotoGrid: RecyclerView? = null

    // Photo adapter
    private inner class MilestonePhotoAdapter : RecyclerView.Adapter<MilestonePhotoAdapter.PhotoViewHolder>() {
        
        inner class PhotoViewHolder(itemView: View) : RecyclerView.ViewHolder(itemView) {
            val ivPhoto: ImageView = itemView.findViewById(R.id.ivPhoto)
            val btnDeletePhoto: ImageView = itemView.findViewById(R.id.btnDeletePhoto)
        }

        override fun onCreateViewHolder(parent: ViewGroup, viewType: Int): PhotoViewHolder {
            val view = LayoutInflater.from(parent.context).inflate(R.layout.item_milestone_photo, parent, false)
            return PhotoViewHolder(view)
        }

        override fun onBindViewHolder(holder: PhotoViewHolder, position: Int) {
            val fileName = photoFileNames[position]
            
            // Load thumbnail
            lifecycleScope.launch(Dispatchers.IO) {
                val thumbnail = PhotoManager.loadThumbnail(requireContext(), fileName, 200)
                withContext(Dispatchers.Main) {
                    if (thumbnail != null && _binding != null) {
                        holder.ivPhoto.setImageBitmap(thumbnail)
                    }
                }
            }

            holder.btnDeletePhoto.setOnClickListener {
                deletePhotoAtIndex(position)
            }
        }

        override fun getItemCount(): Int = photoFileNames.size
    }

    private fun launchCamera() {
        try {
            val photosDir = File(requireContext().filesDir, "milestones")
            if (!photosDir.exists()) {
                photosDir.mkdirs()
            }

            val tempFile = File(photosDir, "temp_${System.currentTimeMillis()}.jpg")
            photoFileForCamera = tempFile

            val photoUri = FileProvider.getUriForFile(
                requireContext(),
                "com.atel.fileprovider",
                tempFile
            )

            cameraLauncher.launch(photoUri)
        } catch (e: Exception) {
            e.printStackTrace()
            Toast.makeText(requireContext(), "Kamera başlatılamadı", Toast.LENGTH_SHORT).show()
        }
    }

    private fun launchGallery() {
        galleryLauncher.launch("image/*")
    }

    private fun deletePhotoAtIndex(index: Int) {
        if (index < 0 || index >= photoFileNames.size) return

        MaterialAlertDialogBuilder(requireContext())
            .setTitle("Fotoğrafı Sil")
            .setMessage("Bu fotoğrafı silmek istediğinize emin misiniz?")
            .setPositiveButton("Sil") { _, _ ->
                val fileName = photoFileNames[index]
                PhotoManager.deletePhoto(requireContext(), fileName)
                photoFileNames.removeAt(index)
                photoGridAdapter?.notifyItemRemoved(index)
                
                if (photoFileNames.isEmpty()) {
                    currentDialogPhotoGrid?.visibility = View.GONE
                }
            }
            .setNegativeButton("İptal", null)
            .show()
    }

    override fun onCreateView(
        inflater: LayoutInflater,
        container: ViewGroup?,
        savedInstanceState: Bundle?
    ): View {
        _binding = FragmentMilestonesBinding.inflate(inflater, container, false)
        return binding.root
    }

    override fun onViewCreated(view: View, savedInstanceState: Bundle?) {
        super.onViewCreated(view, savedInstanceState)
        database = AselDatabase.getInstance(requireContext())

        setupRecyclerView()
        setupFilters()
        loadMilestones()

        binding.fabAddMilestone.attachSpringPress {
            showAddMilestoneDialog()
        }
    }

    private fun showAddMilestoneDialog() {
        val dialog = com.google.android.material.bottomsheet.BottomSheetDialog(requireContext())
        dialog.behavior.state = com.google.android.material.bottomsheet.BottomSheetBehavior.STATE_EXPANDED
        dialog.behavior.skipCollapsed = true

        val dialogView = layoutInflater.inflate(R.layout.bottom_sheet_add_milestone, null)
        dialog.setContentView(dialogView)

        val etDate = dialogView.findViewById<com.google.android.material.textfield.TextInputEditText>(R.id.etMilestoneDate)
        val chipGroup = dialogView.findViewById<com.google.android.material.chip.ChipGroup>(R.id.chipGroupMilestoneType)
        val etTitle = dialogView.findViewById<com.google.android.material.textfield.TextInputEditText>(R.id.etMilestoneTitle)
        val etDescription = dialogView.findViewById<com.google.android.material.textfield.TextInputEditText>(R.id.etMilestoneDescription)
        val btnCancel = dialogView.findViewById<com.google.android.material.button.MaterialButton>(R.id.btnCancel)
        val btnSave = dialogView.findViewById<com.google.android.material.button.MaterialButton>(R.id.btnSave)
        val btnAddPhotoCamera = dialogView.findViewById<com.google.android.material.card.MaterialCardView>(R.id.btnAddPhotoCamera)
        val btnAddPhotoGallery = dialogView.findViewById<com.google.android.material.card.MaterialCardView>(R.id.btnAddPhotoGallery)
        val rvPhotos = dialogView.findViewById<RecyclerView>(R.id.rvPhotos)

        // Setup photo grid
        photoFileNames.clear()
        photoGridAdapter = MilestonePhotoAdapter()
        currentDialogPhotoGrid = rvPhotos
        rvPhotos.layoutManager = GridLayoutManager(requireContext(), 4)
        rvPhotos.adapter = photoGridAdapter

        btnAddPhotoCamera.setOnClickListener {
            if (ContextCompat.checkSelfPermission(requireContext(), Manifest.permission.CAMERA) == PackageManager.PERMISSION_GRANTED) {
                launchCamera()
            } else {
                cameraPermissionLauncher.launch(Manifest.permission.CAMERA)
            }
        }

        btnAddPhotoGallery.setOnClickListener {
            val permission = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
                Manifest.permission.READ_MEDIA_IMAGES
            } else {
                Manifest.permission.READ_EXTERNAL_STORAGE
            }

            if (ContextCompat.checkSelfPermission(requireContext(), permission) == PackageManager.PERMISSION_GRANTED) {
                launchGallery()
            } else {
                galleryPermissionLauncher.launch(permission)
            }
        }

        val dateFormat = java.text.SimpleDateFormat("dd MMM yyyy", java.util.Locale("tr"))
        var selectedDate = System.currentTimeMillis()
        etDate.setText("Bugün")

        etDate.setOnClickListener {
            val calendar = java.util.Calendar.getInstance()
            calendar.timeInMillis = selectedDate

            android.app.DatePickerDialog(
                requireContext(),
                { _, year, month, dayOfMonth ->
                    calendar.set(year, month, dayOfMonth)
                    selectedDate = calendar.timeInMillis
                    etDate.setText(dateFormat.format(java.util.Date(selectedDate)))
                },
                calendar.get(java.util.Calendar.YEAR),
                calendar.get(java.util.Calendar.MONTH),
                calendar.get(java.util.Calendar.DAY_OF_MONTH)
            ).show()
        }

        // Update title based on selected category
        chipGroup.setOnCheckedStateChangeListener { _, checkedIds ->
            if (checkedIds.isNotEmpty()) {
                val title = when (checkedIds.first()) {
                    R.id.chipTypeSmile -> "İlk Gülümseme"
                    R.id.chipTypeRoll -> "İlk Dönme"
                    R.id.chipTypeSit -> "İlk Oturma"
                    R.id.chipTypeCrawl -> "İlk Emekleme"
                    R.id.chipTypeStand -> "İlk Ayakta Durma"
                    R.id.chipTypeWalk -> "İlk Adım"
                    R.id.chipTypeWord -> "İlk Kelime"
                    R.id.chipTypeTooth -> "İlk Diş"
                    else -> "İlk An"
                }
                etTitle.setText(title)
            }
        }

        btnCancel.setOnClickListener {
            dialog.dismiss()
        }

        btnSave.setOnClickListener {
            val title = etTitle.text?.toString()?.trim()
            val description = etDescription.text?.toString()?.trim()

            if (title.isNullOrEmpty()) {
                Toast.makeText(requireContext(), "Lütfen başlık girin", Toast.LENGTH_SHORT).show()
                return@setOnClickListener
            }

            val type = when (chipGroup.checkedChipId) {
                R.id.chipTypeSmile -> "smile"
                R.id.chipTypeRoll -> "roll"
                R.id.chipTypeSit -> "sit"
                R.id.chipTypeCrawl -> "crawl"
                R.id.chipTypeStand -> "stand"
                R.id.chipTypeWalk -> "walk"
                R.id.chipTypeWord -> "word"
                R.id.chipTypeTooth -> "tooth"
                else -> "smile"
            }

            // Calculate age in days from baby profile
            viewLifecycleOwner.lifecycleScope.launch {
                val profile = withContext(Dispatchers.IO) {
                    database.babyProfileDao().getProfile()
                }

                val ageInDays = if (profile != null && profile.birthDate > 0) {
                    ((selectedDate - profile.birthDate) / (1000L * 60 * 60 * 24)).toInt().coerceAtLeast(0)
                } else {
                    0
                }

                // Convert photo filenames to JSON array
                val photosJson = JSONArray(photoFileNames).toString()

                val milestone = Milestone(
                    type = type,
                    title = title,
                    description = description ?: "",
                    date = selectedDate,
                    ageInDays = ageInDays,
                    photos = photosJson,
                    celebrated = false
                )

                withContext(Dispatchers.IO) {
                    database.milestoneDao().insertMilestone(milestone)
                }

                if (_binding != null) {
                    loadMilestones()
                    Toast.makeText(requireContext(), "İlk an kaydedildi", Toast.LENGTH_SHORT).show()
                }

                dialog.dismiss()
            }
        }

        dialog.show()
    }

    private fun setupRecyclerView() {
        adapter = MilestoneAdapter(
            milestones = emptyList(),
            onEdit = { milestone -> editMilestone(milestone) },
            onShare = { milestone -> shareMilestone(milestone) },
            lifecycleScope = viewLifecycleOwner.lifecycleScope
        )
        binding.rvMilestones.apply {
            layoutManager = LinearLayoutManager(requireContext())
            adapter = this@MilestonesFragment.adapter
        }
    }

    private fun setupFilters() {
        binding.chipGroupFilter.setOnCheckedStateChangeListener { _, checkedIds ->
            if (checkedIds.isEmpty()) {
                currentFilter = null
            } else {
                currentFilter = when (checkedIds.first()) {
                    R.id.chipSmile -> "smile"
                    R.id.chipRoll -> "roll"
                    R.id.chipSit -> "sit"
                    R.id.chipCrawl -> "crawl"
                    R.id.chipStand -> "stand"
                    R.id.chipWalk -> "walk"
                    R.id.chipWord -> "word"
                    R.id.chipTooth -> "tooth"
                    else -> null
                }
            }
            filterMilestones()
        }
    }

    private fun loadMilestones() {
        viewLifecycleOwner.lifecycleScope.launch {
            allMilestones = withContext(Dispatchers.IO) {
                database.milestoneDao().getAllMilestones()
            }

            if (_binding == null) return@launch

            if (allMilestones.isEmpty()) {
                binding.layoutEmpty.visibility = View.VISIBLE
                binding.rvMilestones.visibility = View.GONE
            } else {
                binding.layoutEmpty.visibility = View.GONE
                binding.rvMilestones.visibility = View.VISIBLE
                filterMilestones()
            }
        }
    }

    private fun filterMilestones() {
        val filtered = if (currentFilter == null) {
            allMilestones
        } else {
            allMilestones.filter { it.type == currentFilter }
        }

        adapter.updateData(filtered)

        if (filtered.isEmpty() && allMilestones.isNotEmpty()) {
            binding.layoutEmpty.visibility = View.VISIBLE
            binding.rvMilestones.visibility = View.GONE
        } else {
            binding.layoutEmpty.visibility = View.GONE
            binding.rvMilestones.visibility = View.VISIBLE
        }
    }

    private fun editMilestone(milestone: Milestone) {
        // TODO: Show edit dialog
        Toast.makeText(requireContext(), "Düzenleme yakında!", Toast.LENGTH_SHORT).show()
    }

    private fun shareMilestone(milestone: Milestone) {
        val shareText = """
            ${milestone.title}
            
            ${milestone.description}
            
            Tarih: ${java.text.SimpleDateFormat("dd MMMM yyyy", java.util.Locale("tr")).format(java.util.Date(milestone.date))}
            Yaş: ${getAgeString(milestone.ageInDays)}
            
            #ASEL #BabyMonitor #İlkAnlar
        """.trimIndent()

        val shareIntent = Intent().apply {
            action = Intent.ACTION_SEND
            type = "text/plain"
            putExtra(Intent.EXTRA_TEXT, shareText)
        }
        startActivity(Intent.createChooser(shareIntent, "Paylaş"))
    }

    private fun getAgeString(ageInDays: Int): String {
        return when {
            ageInDays < 30 -> "$ageInDays günlük"
            ageInDays < 365 -> "${ageInDays / 30} aylık"
            else -> {
                val years = ageInDays / 365
                val months = (ageInDays % 365) / 30
                "$years yaş $months ay"
            }
        }
    }

    override fun onDestroyView() {
        _binding = null
        super.onDestroyView()
    }
}
