package com.atel.ui

import android.view.LayoutInflater
import android.view.View
import android.view.ViewGroup
import androidx.recyclerview.widget.RecyclerView
import com.atel.data.GrowthRecord
import com.atel.data.WHOGrowthStandards
import com.atel.databinding.ItemGrowthRecordBinding
import java.text.SimpleDateFormat
import java.util.*

class GrowthRecordAdapter(
    private var records: List<GrowthRecord>,
    private val isMale: Boolean,
    private val onDelete: (GrowthRecord) -> Unit
) : RecyclerView.Adapter<GrowthRecordAdapter.ViewHolder>() {

    private val dateFormat = SimpleDateFormat("dd MMMM yyyy", Locale("tr"))

    inner class ViewHolder(private val binding: ItemGrowthRecordBinding) :
        RecyclerView.ViewHolder(binding.root) {

        fun bind(record: GrowthRecord) {
            binding.apply {
                tvRecordDate.text = dateFormat.format(Date(record.date))

                // Yaş
                val ageStr = when {
                    record.ageInDays < 30 -> "${record.ageInDays} günlük"
                    record.ageInDays < 365 -> "${record.ageInDays / 30} aylık"
                    else -> {
                        val years = record.ageInDays / 365
                        val months = (record.ageInDays % 365) / 30
                        "$years yaş $months ay"
                    }
                }
                tvRecordAge.text = ageStr

                // Kilo
                tvWeight.text = "%.1f kg".format(record.weightKg)
                val ageInMonths = record.ageInDays / 30
                val weightPercentile = WHOGrowthStandards.getWeightPercentile(
                    record.weightKg, ageInMonths, isMale
                )
                tvWeightPercentile.text = "%.0f%%".format(weightPercentile)

                // Boy
                tvHeight.text = "%.0f cm".format(record.heightCm)
                val heightPercentile = WHOGrowthStandards.getHeightPercentile(
                    record.heightCm, ageInMonths, isMale
                )
                tvHeightPercentile.text = "%.0f%%".format(heightPercentile)

                // Baş
                if (record.headCircumferenceCm > 0) {
                    tvHead.text = "%.0f cm".format(record.headCircumferenceCm)
                } else {
                    tvHead.text = "-"
                }

                // Notlar
                if (record.notes.isNotBlank()) {
                    tvNotes.text = record.notes
                    tvNotes.visibility = View.VISIBLE
                } else {
                    tvNotes.visibility = View.GONE
                }

                // Delete button
                btnDelete.setOnClickListener {
                    onDelete(record)
                }
            }
        }
    }

    override fun onCreateViewHolder(parent: ViewGroup, viewType: Int): ViewHolder {
        val binding = ItemGrowthRecordBinding.inflate(
            LayoutInflater.from(parent.context), parent, false
        )
        return ViewHolder(binding)
    }

    override fun onBindViewHolder(holder: ViewHolder, position: Int) {
        holder.bind(records[position])
    }

    override fun getItemCount() = records.size

    fun updateData(newRecords: List<GrowthRecord>) {
        records = newRecords
        notifyDataSetChanged()
    }
}
