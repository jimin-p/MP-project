package com.example.mp2026

import android.view.LayoutInflater
import android.view.View
import android.view.ViewGroup
import android.widget.ImageView
import android.widget.TextView
import androidx.recyclerview.widget.RecyclerView
import com.google.firebase.firestore.FirebaseFirestore
import java.util.Locale

class AcademyAdapter(
    private var academyList: List<Academy>,
    private val onItemClick: (Academy) -> Unit = {}
) : RecyclerView.Adapter<AcademyAdapter.AcademyViewHolder>() {

    private var reviewRatings: Map<String, List<Double>> = emptyMap()

    class AcademyViewHolder(itemView: View) : RecyclerView.ViewHolder(itemView) {
        val ivAcademyImage: ImageView = itemView.findViewById(R.id.ivAcademyImage)
        val tvAcademyName: TextView = itemView.findViewById(R.id.tvAcademyName)
        val tvCategoryDistance: TextView = itemView.findViewById(R.id.tvCategoryDistance)
        val tvSubjects: TextView = itemView.findViewById(R.id.tvSubjects)
        val tvRating: TextView = itemView.findViewById(R.id.tvRating)
        val tvPrice: TextView = itemView.findViewById(R.id.tvPrice)
    }

    override fun onCreateViewHolder(parent: ViewGroup, viewType: Int): AcademyViewHolder {
        val view = LayoutInflater.from(parent.context)
            .inflate(R.layout.item_academy_card, parent, false)
        return AcademyViewHolder(view)
    }

    override fun onBindViewHolder(holder: AcademyViewHolder, position: Int) {
        val academy = academyList[position]
        holder.tvAcademyName.text = academy.name
        holder.tvCategoryDistance.text = "${academy.category} · ${academy.address}"
        holder.tvSubjects.text = academy.curriculum
        holder.tvPrice.text = academy.price

        val ratings = reviewRatings[academy.id].orEmpty()
        val all = if (academy.rating > 0.0) ratings + academy.rating else ratings
        val average = if (all.isEmpty()) 0.0 else all.average()
        val count = if (ratings.isEmpty()) "" else " (${ratings.size})"
        holder.tvRating.text = String.format(Locale.KOREA, "★ %.1f", average) + count

        holder.ivAcademyImage.clearColorFilter()
        holder.ivAcademyImage.background = null
        AcademyImageHelper.loadAcademyImage(
            imageView = holder.ivAcademyImage,
            rawImageUrl = academy.image,
            academyId = academy.id,
            academyName = academy.name,
            category = academy.category,
            forceCategoryImage = true
        )

        holder.itemView.setOnClickListener {
            onItemClick(academy)
        }
    }

    override fun getItemCount(): Int = academyList.size

    fun updateList(newList: List<Academy>) {
        academyList = newList
        notifyDataSetChanged()
    }

    fun refreshRatings() {
        FirebaseFirestore.getInstance().collection("reviews").get()
            .addOnSuccessListener { snapshot ->
                reviewRatings = snapshot.documents
                    .mapNotNull { doc ->
                        val id = doc.getString("academyId") ?: return@mapNotNull null
                        val rating = (doc.get("rating") as? Number)?.toDouble()
                            ?: return@mapNotNull null
                        id to rating
                    }
                    .groupBy({ it.first }, { it.second })
                notifyDataSetChanged()
            }
    }
}
