package com.example.mp2026

import android.content.Intent
import android.content.res.ColorStateList
import android.graphics.Color
import android.graphics.drawable.ColorDrawable
import android.graphics.drawable.GradientDrawable
import android.os.Bundle
import android.view.Gravity
import android.view.View
import android.widget.Button
import android.widget.FrameLayout
import android.widget.ImageButton
import android.widget.LinearLayout
import android.widget.TextView
import android.widget.Toast
import androidx.appcompat.app.AlertDialog
import androidx.appcompat.widget.SwitchCompat
import com.example.mp2026.data.AuthRepository
import com.example.mp2026.ui.AuthenticatedActivity
import com.google.android.material.button.MaterialButton
import com.google.firebase.auth.FirebaseAuth
import com.google.firebase.firestore.FirebaseFirestore
import com.google.firebase.firestore.ListenerRegistration

class MyPageActivity : AuthenticatedActivity() {

    private val db: FirebaseFirestore by lazy { FirebaseFirestore.getInstance() }
    private val firebaseAuth: FirebaseAuth by lazy { FirebaseAuth.getInstance() }

    private var favoritesListener: ListenerRegistration? = null
    private var savedComparesListener: ListenerRegistration? = null
    private var reviewsListener: ListenerRegistration? = null

    private var noticeView: View? = null
    private lateinit var tvFavoriteCount: TextView
    private lateinit var tvEnrollmentSummary: TextView
    private lateinit var tvReviewCount: TextView

    override fun onStart() {
        super.onStart()
        val authRepo = AuthRepository()
        val user = authRepo.currentUser ?: return
        ProfilePhoto.show(findViewById(R.id.myPagePhoto), user.uid)
        val label = findViewById<TextView>(R.id.tvUserId)
        label.text = "불러오는 중…"
        authRepo.profileId(user).addOnSuccessListener(this) { label.text = it }
            .addOnFailureListener(this) { label.text = com.example.mp2026.data.BackendErrors.message(it) }

        observeMyPageActivity()
    }

    override fun onStop() {
        favoritesListener?.remove()
        favoritesListener = null
        savedComparesListener?.remove()
        savedComparesListener = null
        reviewsListener?.remove()
        reviewsListener = null
        super.onStop()
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        setContentView(R.layout.activity_mypage)

        tvFavoriteCount = findViewById(R.id.tvFavoriteCount)
        tvEnrollmentSummary = findViewById(R.id.tvEnrollmentSummary)
        tvReviewCount = findViewById(R.id.tvReviewCount)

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

        setupAlarmSwitch(R.id.switchFavoriteAlarm, AcademyAlertChecker.KEY_FAVORITE, "찜한 학원 변경 알림")
        setupAlarmSwitch(R.id.switchInterestAlarm, AcademyAlertChecker.KEY_INTEREST, "관심 분야 새 학원 알림")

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

    private fun showCenterNotice(message: String) {
        val root = findViewById<FrameLayout>(android.R.id.content)
        noticeView?.let { root.removeView(it) }
        fun dp(value: Int) = (value * resources.displayMetrics.density).toInt()

        val notice = TextView(this).apply {
            text = message
            textSize = 13f
            setTextColor(Color.WHITE)
            gravity = Gravity.CENTER
            setPadding(dp(16), dp(10), dp(16), dp(10))
            background = GradientDrawable().apply {
                setColor(Color.parseColor("#E61F4D2B"))
                cornerRadius = dp(20).toFloat()
            }
        }
        val params = FrameLayout.LayoutParams(
            FrameLayout.LayoutParams.WRAP_CONTENT,
            FrameLayout.LayoutParams.WRAP_CONTENT,
            Gravity.CENTER
        ).apply {
            marginStart = dp(32)
            marginEnd = dp(32)
        }

        noticeView = notice
        notice.alpha = 0f
        root.addView(notice, params)
        notice.animate().alpha(1f).setDuration(180).start()
        notice.postDelayed({
            notice.animate().alpha(0f).setDuration(250)
                .withEndAction { root.removeView(notice) }
                .start()
        }, 1200)
    }

    private fun setupAlarmSwitch(viewId: Int, key: String, label: String) {
        val switch = findViewById<SwitchCompat>(viewId)
        val uid = firebaseAuth.currentUser?.uid.orEmpty()
        val states = arrayOf(intArrayOf(android.R.attr.state_checked), intArrayOf())
        switch.thumbTintList = ColorStateList(
            states, intArrayOf(Color.parseColor("#2E7D32"), Color.parseColor("#FAFAFA"))
        )
        switch.trackTintList = ColorStateList(
            states, intArrayOf(Color.parseColor("#A5D6A7"), Color.parseColor("#CCCCCC"))
        )
        switch.isChecked = AcademyAlertChecker.isEnabled(this, key, uid)
        switch.setOnCheckedChangeListener { _, isChecked ->
            AcademyAlertChecker.setEnabled(this, key, uid, isChecked)
            val state = if (isChecked) "켰어요" else "껐어요"
            showCenterNotice("${label}을 $state.")
        }
    }

    private fun observeMyPageActivity() {
        favoritesListener?.remove()
        savedComparesListener?.remove()
        reviewsListener?.remove()

        val uid = firebaseAuth.currentUser?.uid
        if (uid == null) {
            tvFavoriteCount.text = "0곳 >"
            tvEnrollmentSummary.text = "0건 >"
            tvReviewCount.text = "0건 >"
            return
        }

        val userRef = db.collection("users").document(uid)

        favoritesListener = userRef.collection("favorites")
            .addSnapshotListener { snapshot, error ->
                if (error != null || snapshot == null) return@addSnapshotListener
                tvFavoriteCount.text = "${snapshot.size()}곳 >"
            }

        savedComparesListener = userRef.collection("saved_compares")
            .addSnapshotListener { snapshot, error ->
                if (error != null || snapshot == null) return@addSnapshotListener
                tvEnrollmentSummary.text = "${snapshot.size()}건 >"
            }

        reviewsListener = db.collection("reviews")
            .whereEqualTo("userId", uid)
            .addSnapshotListener { snapshot, error ->
                if (error != null || snapshot == null) return@addSnapshotListener
                val count = snapshot.documents.count { doc ->
                    !doc.getString("academyName").isNullOrBlank() || !doc.getString("content").isNullOrBlank()
                }
                tvReviewCount.text = "${count}건 >"
            }
    }

    private fun showWithdrawConfirmDialog() {
        val dialog = AlertDialog.Builder(this).create()
        fun dp(value: Int) = (value * resources.displayMetrics.density).toInt()

        fun button(label: String, background: String, textColor: String, action: () -> Unit) =
            MaterialButton(this).apply {
                text = label
                textSize = 15f
                setTextColor(Color.parseColor(textColor))
                backgroundTintList = ColorStateList.valueOf(Color.parseColor(background))
                cornerRadius = dp(8)
                setOnClickListener {
                    dialog.dismiss()
                    action()
                }
            }

        val title = TextView(this).apply {
            text = "정말 배움을 찾는 클래스팟을\n탈퇴하시나요?"
            textSize = 17f
            setTextColor(Color.parseColor("#1B1B1B"))
            gravity = Gravity.CENTER
        }

        val buttons = LinearLayout(this).apply {
            addView(
                button("아니요", "#F1F3F2", "#333333") {},
                LinearLayout.LayoutParams(0, dp(52), 1f).apply { marginEnd = dp(8) }
            )
            addView(
                button("예", "#2E7D32", "#FFFFFF") { performWithdraw() },
                LinearLayout.LayoutParams(0, dp(52), 1f)
            )
        }

        val content = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(dp(20), dp(28), dp(20), dp(20))
            background = GradientDrawable().apply {
                setColor(Color.WHITE)
                cornerRadius = dp(16).toFloat()
            }
            addView(title)
            addView(buttons, LinearLayout.LayoutParams(-1, -2).apply { topMargin = dp(24) })
        }

        dialog.setView(content)
        dialog.window?.setBackgroundDrawable(ColorDrawable(Color.TRANSPARENT))
        dialog.show()
    }

    private fun performWithdraw() {
        val currentUser = firebaseAuth.currentUser
        val uid = currentUser?.uid

        if (currentUser == null || uid == null) {
            AuthRepository().signOut()
            moveToLoginScreen()
            return
        }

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
