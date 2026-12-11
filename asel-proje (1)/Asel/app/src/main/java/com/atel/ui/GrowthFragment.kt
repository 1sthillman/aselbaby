package com.atel.ui

import android.app.DatePickerDialog
import android.os.Bundle
import android.view.LayoutInflater
import android.view.View
import android.view.ViewGroup
import android.widget.Toast
import androidx.appcompat.app.AlertDialog
import androidx.core.content.ContextCompat
import androidx.fragment.app.Fragment
import androidx.lifecycle.lifecycleScope
import androidx.recyclerview.widget.LinearLayoutManager
import com.atel.R
import com.atel.data.AselDatabase
import com.atel.data.BabyProfile
import com.atel.data.GrowthRecord
import com.atel.data.WHOGrowthStandards
import com.atel.databinding.FragmentGrowthBinding
import com.github.mikephil.charting.components.XAxis
import com.github.mikephil.charting.data.Entry
import com.github.mikephil.charting.data.LineData
import com.github.mikephil.charting.data.LineDataSet
import com.github.mikephil.charting.formatter.IndexAxisValueFormatter
import com.google.android.material.color.MaterialColors
import com.google.android.material.dialog.MaterialAlertDialogBuilder
import com.google.android.material.textfield.TextInputEditText
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.text.SimpleDateFormat
import java.util.*

class GrowthFragment : Fragment() {

    private var _binding: FragmentGrowthBinding? = null
    private val binding get() = _binding!!

    private lateinit var database: AselDatabase
    private lateinit var adapter: GrowthRecordAdapter
    private var babyProfile: BabyProfile? = null
    private val dateFormat = SimpleDateFormat("dd MMM yyyy", Locale("tr"))

    override fun onCreateView(
        inflater: LayoutInflater,
        container: ViewGroup?,
        savedInstanceState: Bundle?
    ): View {
        _binding = FragmentGrowthBinding.inflate(inflater, container, false)
        return binding.root
    }

    override fun onViewCreated(view: View, savedInstanceState: Bundle?) {
        super.onViewCreated(view, savedInstanceState)
        database = AselDatabase.getInstance(requireContext())

        setupRecyclerView()
        setupCharts()
        loadData()

        // FAB for adding new measurement (TODO: implement bottom sheet dialog)
        // binding.fabAddMeasurement.attachSpringPress { showAddMeasurementDialog() }
    }

    private fun setupRecyclerView() {
        adapter = GrowthRecordAdapter(
            records = emptyList(),
            isMale = babyProfile?.gender == "Erkek",
            onDelete = { record -> deleteRecord(record) }
        )
        binding.rvGrowthHistory.apply {
            layoutManager = LinearLayoutManager(requireContext())
            adapter = this@GrowthFragment.adapter
        }
    }

    private fun setupCharts() {
        val labelColor = MaterialColors.getColor(
            requireContext(),
            com.google.android.material.R.attr.colorOnSurfaceVariant,
            0xFF66638A.toInt()
        )
        val gridColor = MaterialColors.getColor(
            requireContext(),
            com.google.android.material.R.attr.colorOutlineVariant,
            0x3066638A
        )

        listOf(binding.chartWeight, binding.chartHeight).forEach { chart ->
            chart.apply {
                description.isEnabled = false
                setDrawGridBackground(false)
                legend.isEnabled = false
                setNoDataText("Henüz ölçüm kaydı yok")
                setNoDataTextColor(labelColor)

                xAxis.apply {
                    position = XAxis.XAxisPosition.BOTTOM
                    setDrawGridLines(false)
                    textColor = labelColor
                    granularity = 1f
                }
                axisLeft.apply {
                    setDrawGridLines(true)
                    this.gridColor = gridColor
                    textColor = labelColor
                    axisMinimum = 0f
                    granularity = 1f
                }
                axisRight.isEnabled = false
            }
        }
    }

    private fun loadData() {
        viewLifecycleOwner.lifecycleScope.launch {
            babyProfile = withContext(Dispatchers.IO) {
                database.babyProfileDao().getProfile()
            }

            val records = withContext(Dispatchers.IO) {
                database.growthRecordDao().getAllRecords()
            }

            if (_binding == null) return@launch

            if (records.isEmpty()) {
                // Show empty state
                binding.cardLatestMeasurement.visibility = View.GONE
            } else {
                binding.cardLatestMeasurement.visibility = View.VISIBLE
                displayLatestMeasurement(records.first())
                updateCharts(records)
                adapter.updateData(records)
            }
        }
    }

    private fun displayLatestMeasurement(record: GrowthRecord) {
        binding.apply {
            tvLatestDate.text = dateFormat.format(Date(record.date))
            tvLatestWeight.text = "%.1f kg".format(record.weightKg)
            tvLatestHeight.text = "%.0f cm".format(record.heightCm)
            tvLatestHead.text = if (record.headCircumferenceCm > 0) {
                "%.0f cm".format(record.headCircumferenceCm)
            } else {
                "-"
            }

            // WHO Percentiles
            val ageInMonths = record.ageInDays / 30
            val isMale = babyProfile?.gender == "Erkek"

            val weightPercentile = WHOGrowthStandards.getWeightPercentile(
                record.weightKg, ageInMonths, isMale
            )
            tvWeightPercentile.text = "%.0f. persentil".format(weightPercentile)

            val heightPercentile = WHOGrowthStandards.getHeightPercentile(
                record.heightCm, ageInMonths, isMale
            )
            tvHeightPercentile.text = "%.0f. persentil".format(heightPercentile)
        }
    }

    private fun updateCharts(records: List<GrowthRecord>) {
        if (records.isEmpty()) return

        val sorted = records.reversed() // Oldest to newest
        val weightEntries = sorted.mapIndexed { index, record ->
            Entry(index.toFloat(), record.weightKg)
        }
        val heightEntries = sorted.mapIndexed { index, record ->
            Entry(index.toFloat(), record.heightCm)
        }
        val labels = sorted.map { dateFormat.format(Date(it.date)) }

        // Weight chart
        val weightColor = ContextCompat.getColor(requireContext(), R.color.md_theme_light_primary)
        val weightDataSet = LineDataSet(weightEntries, "Kilo").apply {
            color = weightColor
            setCircleColor(weightColor)
            lineWidth = 2.5f
            circleRadius = 4f
            mode = LineDataSet.Mode.CUBIC_BEZIER
            setDrawValues(true)
            valueTextSize = 10f
            setDrawFilled(true)
            fillColor = weightColor
            fillAlpha = 55
        }
        binding.chartWeight.apply {
            data = LineData(weightDataSet)
            xAxis.valueFormatter = IndexAxisValueFormatter(labels)
            animateX(450)
            invalidate()
        }

        // Height chart
        val heightColor = ContextCompat.getColor(requireContext(), R.color.md_theme_light_secondary)
        val heightDataSet = LineDataSet(heightEntries, "Boy").apply {
            color = heightColor
            setCircleColor(heightColor)
            lineWidth = 2.5f
            circleRadius = 4f
            mode = LineDataSet.Mode.CUBIC_BEZIER
            setDrawValues(true)
            valueTextSize = 10f
            setDrawFilled(true)
            fillColor = heightColor
            fillAlpha = 55
        }
        binding.chartHeight.apply {
            data = LineData(heightDataSet)
            xAxis.valueFormatter = IndexAxisValueFormatter(labels)
            animateX(450)
            invalidate()
        }
    }

    private fun deleteRecord(record: GrowthRecord) {
        MaterialAlertDialogBuilder(requireContext())
            .setTitle("Ölçüm kaydını sil?")
            .setMessage("Bu işlem geri alınamaz.")
            .setPositiveButton("Sil") { _, _ ->
                viewLifecycleOwner.lifecycleScope.launch {
                    withContext(Dispatchers.IO) {
                        database.growthRecordDao().deleteRecord(record)
                    }
                    loadData()
                    Toast.makeText(requireContext(), "Kayıt silindi", Toast.LENGTH_SHORT).show()
                }
            }
            .setNegativeButton("İptal", null)
            .show()
    }

    override fun onDestroyView() {
        _binding = null
        super.onDestroyView()
    }
}
