package com.example.mp2026.data

import com.google.android.gms.tasks.Task
import com.google.android.gms.tasks.Tasks
import com.google.firebase.auth.AuthResult
import com.google.firebase.auth.FirebaseAuth
import com.google.firebase.auth.FirebaseUser
import com.google.firebase.firestore.FieldValue
import com.google.firebase.firestore.FirebaseFirestore

class AuthRepository(
    private val auth: FirebaseAuth = FirebaseAuth.getInstance(),
    private val db: FirebaseFirestore = FirebaseFirestore.getInstance()
) {
    val currentUser: FirebaseUser? get() = auth.currentUser

    fun signIn(email: String, password: String): Task<AuthResult> =
        auth.signInWithEmailAndPassword(email.trim(), password)

    fun signUp(email: String, password: String, phoneNumber: String): Task<AuthResult> =
        auth.createUserWithEmailAndPassword(email.trim(), password).onSuccessTask { result ->
            val user = requireNotNull(result.user)
            db.collection("phoneContacts").document(user.uid)
                .set(mapOf("phoneNumber" to phoneNumber, "email" to user.email))
                .continueWithTask { write ->
                    if (write.isSuccessful) Tasks.forResult(result)
                    else user.delete().continueWith<AuthResult> {
                        auth.signOut()
                        throw write.exception ?: IllegalStateException()
                    }
                }
        }

    fun resetPassword(email: String): Task<Void> = auth.sendPasswordResetEmail(email.trim())

    fun signOut() = auth.signOut()

    fun profileId(user: FirebaseUser): Task<String> =
        db.collection("users").document(user.uid).get().onSuccessTask { snapshot ->
            val id = snapshot.getString("displayName")
            if (id.isNullOrBlank()) syncProfile(user) else Tasks.forResult(id)
        }

    fun syncProfile(user: FirebaseUser, newId: String? = null): Task<String> {
        val reference = db.collection("users").document(user.uid)
        return db.runTransaction { transaction ->
            val existing = transaction.get(reference)
            val id = newId ?: existing.getString("displayName")?.takeIf { it.isNotBlank() }
                ?: "user" + java.util.UUID.nameUUIDFromBytes(user.uid.toByteArray()).toString().replace("-", "").take(12)
            val fields = mutableMapOf<String, Any>(
                "email" to user.email.orEmpty(), "updatedAt" to FieldValue.serverTimestamp()
            )
            fields["displayName"] = id
            if (!existing.exists()) {
                fields["createdAt"] = FieldValue.serverTimestamp()
                transaction.set(reference, fields)
            } else {
                transaction.update(reference, fields)
            }
            id
        }
    }
}
