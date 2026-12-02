package com.example.mp2026

import android.content.Intent
import android.os.Bundle
import android.view.View
import android.widget.Button
import android.widget.ImageButton
import android.widget.TextView
import android.widget.Toast
import androidx.appcompat.app.AlertDialog
import androidx.appcompat.widget.SwitchCompat
import com.example.mp2026.data.AuthRepository
import com.example.mp2026.ui.AuthenticatedActivity
import com.google.firebase.auth.FirebaseAuth
import com.google.firebase.firestore.FirebaseFirestore

class MyPageActivity : AuthenticatedActivity() {

    override fun onStart() {
        super.onStart()
        val auth = AuthRepository()
        val user = auth.currentUser ?: return
        val label = findViewById<TextView>(R.id.tvUserId)
        label.text = "불러오는 중…"
        auth.profileId(user).addOnSuccessListener(this) { label.text = it }
            .addOnFailureListener(this) { label.text = com.example.mp2026.data.BackendErrors.message(it) }
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        setContentView(R.layout.activity_mypage)

        findViewById<ImageButton>(R.id.btnBackToMain).setOnClickListener {
            finish()
        }

        findViewById<Button>(R.id.btnEditProfile).setOnClickListener {
            startActivity(Intent(this, ProfileSettingActivity::class.java))
        }

        findViewById<View>(R.id.btnFavoriteAcademies).setOnClickListener {
            startActivity(Intent(this, FavoritesActivity::class.java))
        }

        findViewById<View>(R.id.btnEnrollmentResult).setOnClickListener {
            startActivity(Intent(this, SavedComparesActivity::class.java))
        }

        findViewById<View>(R.id.btnReviewHistory).setOnClickListener {
            startActivity(Intent(this, MyReviewsActivity::class.java))
        }

        findViewById<SwitchCompat>(R.id.switchAcademyAlarm).setOnCheckedChangeListener { _, isChecked ->
            val msg = if (isChecked) "학원 알람이 켜졌습니다." else "학원 알람이 꺼졌습니다."
            Toast.makeText(this, msg, Toast.LENGTH_SHORT).show()
        }

        findViewById<TextView>(R.id.btnRegionInterest).setOnClickListener {
            startActivity(Intent(this, InterestSettingsActivity::class.java))
        }

        findViewById<Button>(R.id.btnLogout).setOnClickListener {
            AuthRepository().signOut()
        }

        findViewById<TextView>(R.id.tvWithdraw).setOnClickListener {
            showWithdrawConfirmDialog()
        }
    }

    private fun showWithdrawConfirmDialog() {
        AlertDialog.Builder(this)
            .setMessage("정말 배움을 찾는 클래스팟을 탈퇴하시나요?")
            .setPositiveButton("예") { _, _ ->
                performWithdraw()
            }
            .setNegativeButton("아니요") { dialog, _ ->
                dialog.dismiss()
            }
            .show()
    }

    private fun performWithdraw() {
        val firebaseAuth = FirebaseAuth.getInstance()
        val currentUser = firebaseAuth.currentUser
        val uid = currentUser?.uid

        if (currentUser == null || uid == null) {
            AuthRepository().signOut()
            moveToLoginScreen()
            return
        }

        val db = FirebaseFirestore.getInstance()
        db.collection("users").document(uid)
            .delete()
            .addOnCompleteListener {
                currentUser.delete()
                    .addOnSuccessListener {
                        Toast.makeText(this, "회원탈퇴가 완료되었습니다.", Toast.LENGTH_SHORT).show()
                        moveToLoginScreen()
                    }
                    .addOnFailureListener {
                        AuthRepository().signOut()
                        Toast.makeText(this, "탈퇴 처리 후 로그인 화면으로 이동합니다.", Toast.LENGTH_SHORT).show()
                        moveToLoginScreen()
                    }
            }
    }

    private fun moveToLoginScreen() {
        val intent = Intent(this, MainActivity::class.java).apply {
            flags = Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TASK
        }
        startActivity(intent)
        finish()
    }
}