package com.atel.ui

import android.view.LayoutInflater
import android.view.ViewGroup
import androidx.core.content.ContextCompat
import androidx.recyclerview.widget.DiffUtil
import androidx.recyclerview.widget.ListAdapter
import androidx.recyclerview.widget.RecyclerView
import com.atel.R
import com.atel.data.CryEvent
import com.atel.databinding.ItemCryEventBinding
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

class EventsAdapter : ListAdapter<CryEvent, EventsAdapter.EventViewHolder>(DiffCallback) {

    class EventViewHolder(val binding: ItemCryEventBinding) : RecyclerView.ViewHolder(binding.root)

    override fun onCreateViewHolder(parent: ViewGroup, viewType: Int): EventViewHolder {
        val binding = ItemCryEventBinding.inflate(LayoutInflater.from(parent.context), parent, false)
        return EventViewHolder(binding)
    }

    override fun onBindViewHolder(holder: EventViewHolder, position: Int) {
        val event = getItem(position)
        val ctx = holder.itemView.context

        val timeFormat = SimpleDateFormat("dd MMM • HH:mm", Locale("tr"))
        val durationMin = event.duration / 60
        val durationSec = event.duration % 60
        val durationText = if (durationMin > 0) "$durationMin dk $durationSec sn" else "$durationSec sn"

        holder.binding.tvEventTitle.text = "Ağlama Algılandı"
        holder.binding.tvEventDetail.text = "${timeFormat.format(Date(event.timestamp))} • $durationText"

        val prob = (event.probability * 100).toInt().coerceIn(0, 100)
        holder.binding.tvProbability.text = "%$prob"

        val tintColor = when {
            prob >= 80 -> ContextCompat.getColor(ctx, R.color.baby_crying)
            prob >= 60 -> ContextCompat.getColor(ctx, R.color.nursery_gold_deep)
            else -> ContextCompat.getColor(ctx, R.color.baby_sleeping)
        }
        holder.binding.ivEventIcon.setColorFilter(tintColor)
    }

    private object DiffCallback : DiffUtil.ItemCallback<CryEvent>() {
        override fun areItemsTheSame(oldItem: CryEvent, newItem: CryEvent) = oldItem.id == newItem.id
        override fun areContentsTheSame(oldItem: CryEvent, newItem: CryEvent) = oldItem == newItem
    }
}
