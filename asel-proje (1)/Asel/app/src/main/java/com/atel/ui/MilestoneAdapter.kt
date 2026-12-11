package com.atel.ui

import android.view.LayoutInflater
import android.view.View
import android.view.ViewGroup
import androidx.recyclerview.widget.RecyclerView
import com.atel.data.Milestone
import com.atel.databinding.ItemMilestoneBinding
import java.text.SimpleDateFormat
import java.util.*

class MilestoneAdapter(
    private var milestones: List<Milestone>,
    private val onEdit: (Milestone) -> Unit,
    private val onShare: (Milestone) -> Unit
) : RecyclerView.Adapter<MilestoneAdapter.ViewHolder>() {

    private val dateFormat = SimpleDateFormat("dd MMM yyyy", Locale("tr"))

    inner class ViewHolder(private val binding: ItemMilestoneBinding) :
        RecyclerView.ViewHolder(binding.root) {

        fun bind(milestone: Milestone, isLast: Boolean) {
            binding.apply {
                tvMilestoneTitle.text = milestone.title
                tvMilestoneDescription.text = milestone.description

                // Date ve yaş
                val dateStr = dateFormat.format(Date(milestone.date))
                val ageStr = when {
                    milestone.ageInDays < 30 -> "${milestone.ageInDays} günlük"
                    milestone.ageInDays < 365 -> "${milestone.ageInDays / 30} aylık"
                    else -> {
                        val years = milestone.ageInDays / 365
                        val months = (milestone.ageInDays % 365) / 30
                        "$years yaş $months ay"
                    }
                }
                tvMilestoneDate.text = "$dateStr • $ageStr"

                // Icon
                val iconRes = when (milestone.type) {
                    "smile" -> com.atel.R.drawable.ic_star
                    "roll" -> com.atel.R.drawable.ic_star
                    "sit" -> com.atel.R.drawable.ic_star
                    "crawl" -> com.atel.R.drawable.ic_star
                    "stand" -> com.atel.R.drawable.ic_star
                    "walk" -> com.atel.R.drawable.ic_star
                    "word" -> com.atel.R.drawable.ic_star
                    "tooth" -> com.atel.R.drawable.ic_star
                    else -> com.atel.R.drawable.ic_star
                }
                ivMilestoneIcon.setImageResource(iconRes)

                // Celebration badge
                ivCelebrated.visibility = if (milestone.celebrated) View.VISIBLE else View.GONE

                // Timeline line (son itemda gizle)
                viewTimelineLine.visibility = if (isLast) View.GONE else View.VISIBLE

                // Buttons
                btnEdit.attachSpringPress { onEdit(milestone) }
                btnShare.attachSpringPress { onShare(milestone) }

                // Photos (TODO: implement photo grid)
                rvMilestonePhotos.visibility = View.GONE
            }
        }
    }

    override fun onCreateViewHolder(parent: ViewGroup, viewType: Int): ViewHolder {
        val binding = ItemMilestoneBinding.inflate(
            LayoutInflater.from(parent.context), parent, false
        )
        return ViewHolder(binding)
    }

    override fun onBindViewHolder(holder: ViewHolder, position: Int) {
        holder.bind(milestones[position], position == milestones.size - 1)
    }

    override fun getItemCount() = milestones.size

    fun updateData(newMilestones: List<Milestone>) {
        milestones = newMilestones
        notifyDataSetChanged()
    }
}
