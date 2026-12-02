package com.example.mp2026

import android.util.Log
import android.widget.ImageView
import com.bumptech.glide.Glide
import com.google.firebase.firestore.FirebaseFirestore
import kotlin.math.abs

object AcademyImageHelper {

    private const val TAG = "AcademyImageHelper"

    @Volatile
    private var categoryImageUrls: Map<String, List<String>> = emptyMap()

    fun normalizeCategory(category: String): String = when (category.trim()) {
        "교육", "입시", "입시교육" -> "교육"
        "어학", "외국어" -> "어학"
        "자격증" -> "자격증"
        "예체능", "미술", "음악", "체육" -> "예체능"
        "원데이클래스", "공방", "클래스" -> "원데이클래스"
        else -> category.trim()
    }

    fun updateCategoryImages(newMap: Map<String, List<String>>) {
        val cleaned = mutableMapOf<String, List<String>>()
        for ((key, list) in newMap) {
            val validUrls = list.map { it.trim() }.filter {
                it.startsWith("http://") || it.startsWith("https://")
            }
            if (validUrls.isNotEmpty()) {
                cleaned[normalizeCategory(key)] = validUrls
            }
        }
        categoryImageUrls = cleaned
        Log.d(TAG, "Updated categories: ${cleaned.mapValues { it.value.size }}")
    }

    fun loadFromFirestore(
        db: FirebaseFirestore = FirebaseFirestore.getInstance(),
        onComplete: ((Boolean) -> Unit)? = null
    ) {
        db.collection("category_images")
            .get()
            .addOnSuccessListener { snapshot ->
                Log.d(TAG, "Firestore docs count=${snapshot.size()}, ids=${snapshot.documents.map { it.id }}")
                val map = mutableMapOf<String, List<String>>()
                for (doc in snapshot.documents) {
                    val rawList = doc.get("urls") as? List<*>
                    val urls = rawList?.mapNotNull { it?.toString()?.trim() }.orEmpty()
                    Log.d(TAG, "doc=${doc.id}, urls count=${urls.size}")
                    if (urls.isNotEmpty()) {
                        map[normalizeCategory(doc.id)] = urls
                    }
                }
                if (map.isNotEmpty()) {
                    updateCategoryImages(map)
                }
                onComplete?.invoke(map.isNotEmpty())
            }
            .addOnFailureListener { e ->
                Log.e(TAG, "Failed to load category_images", e)
                onComplete?.invoke(false)
            }
    }

    fun pickUrl(
        category: String,
        academyId: String = "",
        academyName: String = ""
    ): String? {
        val normalized = normalizeCategory(category)
        val list = categoryImageUrls[normalized]
            ?: categoryImageUrls["교육"].orEmpty()
        if (list.isEmpty()) return null
        val seed = academyId.ifBlank { academyName }.ifBlank { normalized }
        return list[abs(seed.hashCode()) % list.size]
    }

    fun loadAcademyImage(
        imageView: ImageView,
        rawImageUrl: String?,
        academyId: String = "",
        academyName: String = "",
        category: String = "",
        forceCategoryImage: Boolean = true
    ) {
        val trimmed = rawImageUrl?.trim().orEmpty()
        val isPicsum = trimmed.contains("picsum.photos", ignoreCase = true)
        val categoryUrl = pickUrl(category, academyId, academyName).orEmpty()

        val targetUrl = when {
            forceCategoryImage -> categoryUrl.ifEmpty {
                if (!isPicsum && (trimmed.startsWith("http://") || trimmed.startsWith("https://"))) trimmed else ""
            }
            trimmed.startsWith("http://") || trimmed.startsWith("https://") -> {
                if (isPicsum) categoryUrl else trimmed
            }
            else -> categoryUrl
        }

        Log.d(TAG, "name=$academyName, cat=$category -> pickedUrl=$targetUrl")

        val request = if (targetUrl.isNotEmpty()) {
            Glide.with(imageView.context).load(targetUrl)
        } else {
            Glide.with(imageView.context).load(R.drawable.img_1)
        }

        request
            .placeholder(R.drawable.img_1)
            .error(R.drawable.img_1)
            .centerCrop()
            .into(imageView)
    }
}