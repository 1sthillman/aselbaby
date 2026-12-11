package com.atel.ui

import android.view.LayoutInflater
import android.view.ViewGroup
import androidx.lifecycle.LifecycleCoroutineScope
import androidx.recyclerview.widget.RecyclerView
import com.atel.R
import com.atel.data.AselDatabase
import com.atel.data.Reminder
import com.atel.databinding.ItemReminderBinding
import com.atel.reminder.ReminderWorker
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch

class RemindersAdapter(
    private var reminders: List<Reminder>,
    private val database: AselDatabase,
    private val lifecycleScope: LifecycleCoroutineScope,
    private val onItemClick: (Reminder) -> Unit
) : RecyclerView.Adapter<RemindersAdapter.ReminderViewHolder>() {

    class ReminderViewHolder(val binding: ItemReminderBinding) : RecyclerView.ViewHolder(binding.root)

    override fun onCreateViewHolder(parent: ViewGroup, viewType: Int): ReminderViewHolder {
        val binding = ItemReminderBinding.inflate(LayoutInflater.from(parent.context), parent, false)
        return ReminderViewHolder(binding)
    }

    override fun onBindViewHolder(holder: ReminderViewHolder, position: Int) {
        val reminder = reminders[position]
        val b = holder.binding

        b.tvReminderTitle.text = reminder.title
        b.tvReminderTime.text = reminder.time

        val dayNames = mapOf(
            '1' to "Pzt", '2' to "Sal", '3' to "Çar",
            '4' to "Per", '5' to "Cum", '6' to "Cmt", '7' to "Paz"
        )
        val activeDays = reminder.days.mapNotNull { dayNames[it] }
        val daysText = when {
            reminder.days.length == 7 -> "Her gün"
            activeDays.isEmpty() -> "Gün seçilmedi"
            else -> activeDays.joinToString(", ")
        }
        b.tvReminderDescription.text = if (reminder.description.isNotBlank()) {
            "$daysText • ${reminder.description}"
        } else {
            daysText
        }

        val iconRes = when (reminder.type) {
            "medicine" -> R.drawable.ic_cute_medicine
            "vitamin" -> R.drawable.ic_cute_vitamin
            "food" -> R.drawable.ic_cute_bottle
            "diaper" -> R.drawable.ic_cute_diaper
            else -> R.drawable.ic_cute_sparkle
        }
        b.ivReminderIcon.setImageResource(iconRes)

        b.switchReminderEnabled.setOnCheckedChangeListener(null)
        b.switchReminderEnabled.isChecked = reminder.enabled
        b.switchReminderEnabled.setOnCheckedChangeListener { _, isChecked ->
            val pos = holder.adapterPosition
            if (pos == RecyclerView.NO_POSITION) return@setOnCheckedChangeListener
            val current = reminders[pos]
            val updated = current.copy(enabled = isChecked)
            reminders = reminders.toMutableList().also { it[pos] = updated }
            lifecycleScope.launch(Dispatchers.IO) {
                database.reminderDao().updateReminder(updated)
                if (isChecked) {
                    ReminderWorker.schedule(holder.itemView.context, updated)
                } else {
                    ReminderWorker.cancel(holder.itemView.context, updated.id)
                }
            }
        }

        holder.itemView.setOnClickListener {
            onItemClick(reminder)
        }
    }

    override fun getItemCount() = reminders.size

    fun updateReminders(newReminders: List<Reminder>) {
        reminders = newReminders
        notifyDataSetChanged()
    }
}
