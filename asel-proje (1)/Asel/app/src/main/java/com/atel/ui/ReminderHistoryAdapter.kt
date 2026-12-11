package com.atel.ui

import android.graphics.Color
import android.view.LayoutInflater
import android.view.View
import android.view.ViewGroup
import androidx.core.content.ContextCompat
import androidx.recyclerview.widget.RecyclerView
import com.atel.R
import com.atel.data.ReminderHistory
import com.atel.databinding.ItemReminderHistoryBinding
import java.text.SimpleDateFormat
import java.util.*

class ReminderHistoryAdapter(
    private var history: List<ReminderHistory>
) : RecyclerView.Adapter<ReminderHistoryAdapter.ViewHolder>() {

    private val dateFormat = SimpleDateFormat("dd MMM", Locale("tr"))
    private val timeFormat = SimpleDateFormat("HH:mm", Locale("tr"))

    inner class ViewHolder(private val binding: ItemReminderHistoryBinding) :
        RecyclerView.ViewHolder(binding.root) {

        fun bind(item: ReminderHistory) {
            binding.apply {
                tvHistoryTitle.text = item.reminderTitle

                // Zaman ve durum
                val timeStr = timeFormat.format(Date(item.scheduledTime))
                val dateStr = dateFormat.format(Date(item.scheduledTime))
                val statusStr = when (item.status) {
                    "completed" -> "Tamamlandı"
                    "skipped" -> "Atlandı"
                    "missed" -> "Kaçırıldı"
                    else -> item.status
                }
                
                val today = SimpleDateFormat("dd MMM", Locale("tr")).format(Date())
                val displayDate = if (dateStr == today) "Bugün" else dateStr
                
                tvHistoryTime.text = "$displayDate $timeStr • $statusStr"

                // Status icon ve renk
                val (iconRes, iconTint) = when (item.status) {
                    "completed" -> R.drawable.ic_check_circle to R.color.reminder_completed
                    "skipped" -> R.drawable.ic_skip_next to R.color.reminder_skipped
                    "missed" -> R.drawable.ic_cancel to R.color.reminder_missed
                    else -> R.drawable.ic_check_circle to R.color.reminder_completed
                }
                ivStatusIcon.setImageResource(iconRes)
                ivStatusIcon.setColorFilter(ContextCompat.getColor(root.context, iconTint))

                // Type badge color
                val badgeColor = when (item.reminderType) {
                    "medicine" -> ContextCompat.getColor(root.context, R.color.category_medicine_stroke)
                    "vitamin" -> ContextCompat.getColor(root.context, R.color.category_vitamin_stroke)
                    "food" -> ContextCompat.getColor(root.context, R.color.category_food_stroke)
                    "diaper" -> ContextCompat.getColor(root.context, R.color.category_diaper_stroke)
                    else -> ContextCompat.getColor(root.context, R.color.category_other_stroke)
                }
                viewTypeBadge.setBackgroundColor(badgeColor)

                // Notes
                if (item.notes.isNotBlank()) {
                    tvHistoryNotes.text = item.notes
                    tvHistoryNotes.visibility = View.VISIBLE
                } else {
                    tvHistoryNotes.visibility = View.GONE
                }
            }
        }
    }

    override fun onCreateViewHolder(parent: ViewGroup, viewType: Int): ViewHolder {
        val binding = ItemReminderHistoryBinding.inflate(
            LayoutInflater.from(parent.context), parent, false
        )
        return ViewHolder(binding)
    }

    override fun onBindViewHolder(holder: ViewHolder, position: Int) {
        holder.bind(history[position])
    }

    override fun getItemCount() = history.size

    fun updateData(newHistory: List<ReminderHistory>) {
        history = newHistory
        notifyDataSetChanged()
    }
}
