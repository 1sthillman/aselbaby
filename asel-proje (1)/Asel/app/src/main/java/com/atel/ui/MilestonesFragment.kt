package com.atel.ui

import android.content.Intent
import android.os.Bundle
import android.view.LayoutInflater
import android.view.View
import android.view.ViewGroup
import android.widget.Toast
import androidx.fragment.app.Fragment
import androidx.lifecycle.lifecycleScope
import androidx.recyclerview.widget.LinearLayoutManager
import com.atel.R
import com.atel.data.AselDatabase
import com.atel.data.Milestone
import com.atel.databinding.FragmentMilestonesBinding
import com.google.android.material.dialog.MaterialAlertDialogBuilder
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

class MilestonesFragment : Fragment() {

    private var _binding: FragmentMilestonesBinding? = null
    private val binding get() = _binding!!

    private lateinit var database: AselDatabase
    private lateinit var adapter: MilestoneAdapter
    private var allMilestones = listOf<Milestone>()
    private var currentFilter: String? = null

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
            // TODO: Show add milestone bottom sheet dialog
            Toast.makeText(requireContext(), "Milestone ekleme yakında!", Toast.LENGTH_SHORT).show()
        }
    }

    private fun setupRecyclerView() {
        adapter = MilestoneAdapter(
            milestones = emptyList(),
            onEdit = { milestone -> editMilestone(milestone) },
            onShare = { milestone -> shareMilestone(milestone) }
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
