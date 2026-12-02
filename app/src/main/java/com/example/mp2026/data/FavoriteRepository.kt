package com.example.mp2026.data

import com.google.android.gms.tasks.Task
import com.google.firebase.auth.FirebaseAuth
import com.google.firebase.firestore.FirebaseFirestore
import com.google.firebase.firestore.QuerySnapshot

object FavoriteRepository {

    private val auth: FirebaseAuth
        get() = FirebaseAuth.getInstance()

    private val db: FirebaseFirestore
        get() = FirebaseFirestore.getInstance()

    private fun favoritesCollection(uid: String) =
        db.collection("users").document(uid).collection("favorites")

    fun isFavorite(academyId: String, onResult: (Boolean) -> Unit) {
        val uid = auth.currentUser?.uid
        if (uid.isNullOrBlank() || academyId.isBlank()) {
            onResult(false)
            return
        }
        favoritesCollection(uid).document(academyId).get()
            .addOnSuccessListener { doc -> onResult(doc.exists()) }
            .addOnFailureListener { onResult(false) }
    }

    fun toggleFavorite(
        academyId: String,
        academyName: String,
        category: String,
        imageUrl: String,
        onComplete: (Boolean, Boolean) -> Unit // (성공여부, 현재 찜 여부)
    ) {
        val uid = auth.currentUser?.uid
        if (uid.isNullOrBlank() || academyId.isBlank()) {
            onComplete(false, false)
            return
        }

        val docRef = favoritesCollection(uid).document(academyId)
        docRef.get()
            .addOnSuccessListener { doc ->
                if (doc.exists()) {
                    docRef.delete()
                        .addOnSuccessListener { onComplete(true, false) }
                        .addOnFailureListener { onComplete(false, true) }
                } else {
                    val data = mapOf(
                        "academyId" to academyId,
                        "name" to academyName,
                        "category" to category,
                        "image" to imageUrl,
                        "updatedAt" to System.currentTimeMillis()
                    )
                    docRef.set(data)
                        .addOnSuccessListener { onComplete(true, true) }
                        .addOnFailureListener { onComplete(false, false) }
                }
            }
            .addOnFailureListener { onComplete(false, false) }
    }

    fun getFavorites(): Task<QuerySnapshot>? {
        val uid = auth.currentUser?.uid ?: return null
        return favoritesCollection(uid).get()
    }
}