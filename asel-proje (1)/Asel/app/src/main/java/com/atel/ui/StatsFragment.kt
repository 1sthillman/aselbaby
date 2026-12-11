package com.atel.ui

import android.os.Bundle
import android.view.LayoutInflater
import android.view.View
import android.view.ViewGroup
import androidx.core.content.ContextCompat
import androidx.fragment.app.Fragment
import androidx.lifecycle.lifecycleScope
import com.atel.R
import com.atel.data.AselDatabase
import com.atel.databinding.FragmentStatsBinding
import com.github.mikephil.charting.components.XAxis
import com.github.mikephil.charting.data.BarData
import com.github.mikephil.charting.data.BarDataSet
import com.github.mikephil.charting.data.BarEntry
import com.github.mikephil.charting.data.Entry
import com.github.mikephil.charting.data.LineData
import com.github.mikephil.charting.data.LineDataSet
import com.github.mikephil.charting.formatter.IndexAxisValueFormatter
import com.google.android.material.color.MaterialColors
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.text.SimpleDateFormat
import java.util.Calendar
import java.util.Date
import java.util.Locale

class StatsFragment : Fragment() {

    private var _binding: FragmentStatsBinding? = null
    private val binding get() = _binding!!

    private lateinit var database: AselDatabase

    override fun onCreateView(
        inflater: LayoutInflater,
        container: ViewGroup?,
        savedInstanceState: Bundle?
    ): View {
        _binding = FragmentStatsBinding.inflate(inflater, container, false)
        return binding.root
    }

    override fun onViewCreated(view: View, savedInstanceState: Bundle?) {
        super.onViewCreated(view, savedInstanceState)
        database = AselDatabase.getInstance(requireContext())

        setupCharts()
        loadStats()
    }

    override fun onResume() {
        super.onResume()
        loadStats()
    }

    private fun analyzeAndShowInsights() {
        viewLifecycleOwner.lifecycleScope.launch {
            val last7Days = withContext(Dispatchers.IO) {
                database.dailyStatsDao().getRecentStats(7)
            }
            val previous7Days = withContext(Dispatchers.IO) {
                database.dailyStatsDao().getRecentStats(14).takeLast(7)
            }

            if (_binding == null || last7Days.isEmpty()) return@launch

            // Haftalık karşılaştırma analizi
            val thisWeekTotal = last7Days.sumOf { it.cryCount }
            val lastWeekTotal = previous7Days.sumOf { it.cryCount }

            val insight = when {
                thisWeekTotal == 0 -> "Harika! Bu hafta hiç ağlama kaydı yok."
                lastWeekTotal == 0 -> "Bu hafta $thisWeekTotal kez ağlama kaydedildi."
                thisWeekTotal < lastWeekTotal -> {
                    val decrease = ((lastWeekTotal - thisWeekTotal) * 100.0 / lastWeekTotal).toInt()
                    "Bu hafta geçen haftaya göre %$decrease daha az ağladı! Harika gelişme."
                }
                thisWeekTotal > lastWeekTotal -> {
                    val increase = ((thisWeekTotal - lastWeekTotal) * 100.0 / lastWeekTotal).toInt()
                    "Bu hafta geçen haftaya göre %$increase daha fazla ağladı. Daha fazla ilgi gerekebilir."
                }
                else -> "Bu hafta geçen hafta ile benzer bir dönem geçirdiniz."
            }

            // En yoğun saat analizi
            val busiestHours = last7Days.mapNotNull { 
                if (it.busiestHour >= 0) it.busiestHour else null 
            }
            if (busiestHours.isNotEmpty()) {
                val avgBusiestHour = busiestHours.average().toInt()
                val hourInsight = when (avgBusiestHour) {
                    in 0..5 -> "Bebeğiniz genellikle gece yarısı ($avgBusiestHour:00) ağlıyor. Gece rutini geliştirilebilir."
                    in 6..11 -> "Bebeğiniz genellikle sabah ($avgBusiestHour:00) huysuzlanıyor."
                    in 12..17 -> "Bebeğiniz genellikle öğleden sonra ($avgBusiestHour:00) ağlıyor."
                    else -> "Bebeğiniz genellikle akşam ($avgBusiestHour:00) ağlıyor. Akşam rutini oluşturun."
                }
                
                // TODO: Display insights in UI (can add a card in layout)
                android.util.Log.d("StatsInsight", "$insight\n$hourInsight")
            }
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

        binding.chartWeekly.apply {
            description.isEnabled = false
            setDrawGridBackground(false)
            setDrawBarShadow(false)
            setDrawValueAboveBar(true)
            setFitBars(true)
            legend.isEnabled = false
            setNoDataText("Henüz haftalık veri yok")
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

        binding.chartHourly.apply {
            description.isEnabled = false
            setDrawGridBackground(false)
            legend.isEnabled = false
            setNoDataText("Bugün henüz veri yok")
            setNoDataTextColor(labelColor)

            xAxis.apply {
                position = XAxis.XAxisPosition.BOTTOM
                setDrawGridLines(false)
                textColor = labelColor
                granularity = 4f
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

    private fun loadStats() {
        viewLifecycleOwner.lifecycleScope.launch {
            val todayStr = SimpleDateFormat("yyyy-MM-dd", Locale.getDefault()).format(Date())
            val todayStats = withContext(Dispatchers.IO) {
                database.dailyStatsDao().getStatsByDate(todayStr)
            }

            if (_binding == null) return@launch
            if (todayStats != null) {
                binding.tvTodayCryCount.text = todayStats.cryCount.toString()
                binding.tvTodayDuration.text = "${todayStats.totalDurationMinutes}dk"
                binding.tvTodayAvgDuration.text = "${todayStats.averageDurationMinutes}dk"
            } else {
                binding.tvTodayCryCount.text = "0"
                binding.tvTodayDuration.text = "0dk"
                binding.tvTodayAvgDuration.text = "0dk"
            }

            loadWeeklyStats()
            loadHourlyStats()
            analyzeAndShowInsights()
        }
    }

    private suspend fun loadWeeklyStats() {
        val dbFormat = SimpleDateFormat("yyyy-MM-dd", Locale.getDefault())
        val labelFormat = SimpleDateFormat("EEE", Locale("tr"))

        val result = withContext(Dispatchers.IO) {
            val calendar = Calendar.getInstance()
            calendar.add(Calendar.DAY_OF_YEAR, -6)
            val entries = mutableListOf<BarEntry>()
            val labels = mutableListOf<String>()
            for (i in 0..6) {
                val dateKey = dbFormat.format(calendar.time)
                val stats = database.dailyStatsDao().getStatsByDate(dateKey)
                entries.add(BarEntry(i.toFloat(), stats?.cryCount?.toFloat() ?: 0f))
                labels.add(labelFormat.format(calendar.time))
                calendar.add(Calendar.DAY_OF_YEAR, 1)
            }
            entries to labels
        }

        if (_binding == null) return
        val primaryColor = MaterialColors.getColor(
            requireContext(),
            androidx.appcompat.R.attr.colorPrimary,
            ContextCompat.getColor(requireContext(), R.color.md_theme_light_primary)
        )
        val textColor = MaterialColors.getColor(
            requireContext(),
            com.google.android.material.R.attr.colorOnSurface,
            0xFF23214A.toInt()
        )

        val dataSet = BarDataSet(result.first, "Ağlama").apply {
            color = primaryColor
            valueTextColor = textColor
            valueTextSize = 11f
        }

        binding.chartWeekly.apply {
            data = BarData(dataSet).apply { barWidth = 0.55f }
            xAxis.valueFormatter = IndexAxisValueFormatter(result.second)
            animateY(450)
            invalidate()
        }
    }

    private suspend fun loadHourlyStats() {
        val hourCounts = withContext(Dispatchers.IO) {
            val calendar = Calendar.getInstance().apply {
                set(Calendar.HOUR_OF_DAY, 0)
                set(Calendar.MINUTE, 0)
                set(Calendar.SECOND, 0)
                set(Calendar.MILLISECOND, 0)
            }
            val startTime = calendar.timeInMillis
            val endTime = startTime + 24L * 60L * 60L * 1000L
            val events = database.cryEventDao().getEventsBetween(startTime, endTime)
            val counts = IntArray(24)
            events.forEach { event ->
                val hour = Calendar.getInstance().apply { timeInMillis = event.timestamp }
                    .get(Calendar.HOUR_OF_DAY)
                if (hour in 0..23) counts[hour]++
            }
            counts
        }

        if (_binding == null) return
        val entries = (0..23).map { Entry(it.toFloat(), hourCounts[it].toFloat()) }
        val pinkColor = ContextCompat.getColor(requireContext(), R.color.baby_awake)
        val textColor = MaterialColors.getColor(
            requireContext(),
            com.google.android.material.R.attr.colorOnSurface,
            0xFF23214A.toInt()
        )

        val dataSet = LineDataSet(entries, "Saatlik").apply {
            color = pinkColor
            setCircleColor(pinkColor)
            lineWidth = 2.6f
            circleRadius = 3.5f
            mode = LineDataSet.Mode.CUBIC_BEZIER
            setDrawValues(false)
            valueTextColor = textColor
            setDrawFilled(true)
            fillColor = pinkColor
            fillAlpha = 55
        }

        binding.chartHourly.apply {
            data = LineData(dataSet)
            xAxis.valueFormatter = IndexAxisValueFormatter((0..23).map { String.format("%02d", it) })
            animateX(450)
            invalidate()
        }
    }

    override fun onDestroyView() {
        _binding = null
        super.onDestroyView()
    }
}
