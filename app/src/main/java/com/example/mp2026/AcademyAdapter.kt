package com.example.mp2026

import android.view.LayoutInflater
import android.view.View
import android.view.ViewGroup
import android.widget.ImageButton
import android.widget.ImageView
import android.widget.TextView
import android.widget.Toast
import androidx.recyclerview.widget.RecyclerView
import com.google.firebase.auth.FirebaseAuth
import com.google.firebase.firestore.FieldValue
import com.google.firebase.firestore.FirebaseFirestore
import java.util.Locale

class AcademyAdapter(
    private var academyList: List<Academy>,
    private val onItemClick: (Academy) -> Unit = {}
) : RecyclerView.Adapter<AcademyAdapter.AcademyViewHolder>() {

    private var reviewRatings: Map<String, List<Double>> = emptyMap()
    private var favoriteIds: Set<String> = emptySet()
    private val updatingIds = mutableSetOf<String>()

    class AcademyViewHolder(itemView: View) : RecyclerView.ViewHolder(itemView) {
        val ivAcademyImage: ImageView = itemView.findViewById(R.id.ivAcademyImage)
        val tvAcademyName: TextView = itemView.findViewById(R.id.tvAcademyName)
        val tvCategoryDistance: TextView = itemView.findViewById(R.id.tvCategoryDistance)
        val tvSubjects: TextView = itemView.findViewById(R.id.tvSubjects)
        val tvRating: TextView = itemView.findViewById(R.id.tvRating)
        val tvPrice: TextView = itemView.findViewById(R.id.tvPrice)
        val btnFavorite: ImageButton = itemView.findViewById(R.id.btnCardFavorite)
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

        holder.btnFavorite.setImageResource(
            if (academy.id in favoriteIds) R.drawable.ic_star_filled else R.drawable.ic_star_outline
        )
        holder.btnFavorite.setOnClickListener {
            toggleFavorite(it, academy, average, ratings.size)
        }

        holder.itemView.setOnClickListener {
            onItemClick(academy)
        }
    }

    override fun getItemCount(): Int = academyList.size

    fun updateList(newList: List<Academy>) {
        academyList = newList
        notifyDataSetChanged()
    }

    private fun favoritesCollection() =
        FirebaseAuth.getInstance().currentUser?.uid?.let { uid ->
            FirebaseFirestore.getInstance()
                .collection("users").document(uid).collection("favorites")
        }

    private fun refreshFavorites() {
        favoritesCollection()?.get()?.addOnSuccessListener { snapshot ->
            favoriteIds = snapshot.documents.map { it.id }.toSet()
            notifyDataSetChanged()
        }
    }

    private fun toggleFavorite(view: View, academy: Academy, rating: Double, reviewCount: Int) {
        val context = view.context
        val collection = favoritesCollection()
        if (collection == null || academy.id.isBlank()) {
            Toast.makeText(context, "로그인 후 찜 기능을 사용할 수 있습니다.", Toast.LENGTH_SHORT).show()
            return
        }
        if (!updatingIds.add(academy.id)) return

        val wasFavorite = academy.id in favoriteIds
        val document = collection.document(academy.id)
        val task = if (wasFavorite) {
            document.delete()
        } else {
            document.set(
                mapOf(
                    "academyId" to academy.id,
                    "name" to academy.name,
                    "category" to academy.category,
                    "address" to academy.address,
                    "latitude" to academy.latitude,
                    "longitude" to academy.longitude,
                    "tuition" to academy.tuition,
                    "rating" to rating,
                    "curriculum" to academy.curriculum,
                    "price" to academy.price,
                    "image" to academy.image,
                    "reviewCount" to reviewCount,
                    "createdAt" to FieldValue.serverTimestamp()
                )
            )
        }

        favoriteIds = if (wasFavorite) favoriteIds - academy.id else favoriteIds + academy.id
        notifyDataSetChanged()

        task.addOnCompleteListener { result ->
            updatingIds.remove(academy.id)
            if (!result.isSuccessful) {
                favoriteIds = if (wasFavorite) favoriteIds + academy.id else favoriteIds - academy.id
                notifyDataSetChanged()
                Toast.makeText(context, "찜 변경에 실패했습니다.", Toast.LENGTH_SHORT).show()
            }
        }
    }

    fun refreshRatings() {
        refreshFavorites()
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
