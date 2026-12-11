package com.atel.ui

import android.graphics.Bitmap
import android.view.LayoutInflater
import android.view.View
import android.view.ViewGroup
import android.widget.ImageView
import androidx.lifecycle.LifecycleCoroutineScope
import androidx.recyclerview.widget.GridLayoutManager
import androidx.recyclerview.widget.RecyclerView
import com.atel.R
import com.atel.data.Milestone
import com.atel.data.PhotoManager
import com.atel.databinding.ItemMilestoneBinding
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import org.json.JSONArray
import java.text.SimpleDateFormat
import java.util.*

class MilestoneAdapter(
    private var milestones: List<Milestone>,
    private val onEdit: (Milestone) -> Unit,
    private val onShare: (Milestone) -> Unit,
    private val lifecycleScope: LifecycleCoroutineScope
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

                // Photos
                val photoFileNames = try {
                    val jsonArray = JSONArray(milestone.photos)
                    (0 until jsonArray.length()).map { jsonArray.getString(it) }
                } catch (e: Exception) {
                    emptyList()
                }

                if (photoFileNames.isEmpty()) {
                    rvMilestonePhotos.visibility = View.GONE
                } else {
                    rvMilestonePhotos.visibility = View.VISIBLE
                    rvMilestonePhotos.layoutManager = GridLayoutManager(itemView.context, 4)
                    rvMilestonePhotos.adapter = MilestonePhotoDisplayAdapter(photoFileNames, lifecycleScope, itemView.context)
                }
            }
        }
    }

    // Inner adapter for displaying photos in milestone items
    private class MilestonePhotoDisplayAdapter(
        private val photoFileNames: List<String>,
        private val lifecycleScope: LifecycleCoroutineScope,
        private val context: android.content.Context
    ) : RecyclerView.Adapter<MilestonePhotoDisplayAdapter.PhotoViewHolder>() {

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
            
            // Hide delete button in display mode
            holder.btnDeletePhoto.visibility = View.GONE

            // Load thumbnail
            lifecycleScope.launch(Dispatchers.IO) {
                val thumbnail = PhotoManager.loadThumbnail(context, fileName, 200)
                withContext(Dispatchers.Main) {
                    if (thumbnail != null) {
                        holder.ivPhoto.setImageBitmap(thumbnail)
                    }
                }
            }
        }

        override fun getItemCount(): Int = photoFileNames.size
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
