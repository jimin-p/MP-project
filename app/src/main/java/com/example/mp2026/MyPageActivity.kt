package com.example.mp2026

import android.content.Intent
import android.graphics.Color
import android.os.Bundle
import android.view.View
import android.widget.Button
import android.widget.ImageButton
import android.widget.LinearLayout
import android.widget.TextView
import android.widget.Toast
import androidx.appcompat.app.AlertDialog
import androidx.appcompat.widget.SwitchCompat
import com.example.mp2026.data.AuthRepository
import com.example.mp2026.ui.AuthenticatedActivity
import com.google.firebase.auth.FirebaseAuth
import com.google.firebase.firestore.FirebaseFirestore
import com.google.firebase.firestore.ListenerRegistration
import com.google.firebase.firestore.Query
import java.text.NumberFormat
import java.text.SimpleDateFormat
import java.util.Locale

class MyPageActivity : AuthenticatedActivity() {

    private val db: FirebaseFirestore by lazy { FirebaseFirestore.getInstance() }
    private val firebaseAuth: FirebaseAuth by lazy { FirebaseAuth.getInstance() }

    private var favoritesListener: ListenerRegistration? = null
    private var savedComparesListener: ListenerRegistration? = null

    private lateinit var tvFavoriteCount: TextView
    private lateinit var tvEnrollmentSummary: TextView
    private lateinit var layoutMyPageFavorites: LinearLayout
    private lateinit var layoutMyPageSavedCompares: LinearLayout

    override fun onStart() {
        super.onStart()
        val authRepo = AuthRepository()
        val user = authRepo.currentUser ?: return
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
        super.onStop()
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        setContentView(R.layout.activity_mypage)

        tvFavoriteCount = findViewById(R.id.tvFavoriteCount)
        tvEnrollmentSummary = findViewById(R.id.tvEnrollmentSummary)
        layoutMyPageFavorites = findViewById(R.id.layoutMyPageFavorites)
        layoutMyPageSavedCompares = findViewById(R.id.layoutMyPageSavedCompares)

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

    private fun observeMyPageActivity() {
        favoritesListener?.remove()
        savedComparesListener?.remove()

        val uid = firebaseAuth.currentUser?.uid
        if (uid == null) {
            tvFavoriteCount.text = "0곳 >"
            tvEnrollmentSummary.text = "0건 >"
            renderEmptyPreview(layoutMyPageFavorites, "로그인 후 찜한 학원을 볼 수 있어요.")
            renderEmptyPreview(layoutMyPageSavedCompares, "로그인 후 저장된 비교 내역을 볼 수 있어요.")
            return
        }

        // 1. 찜한 학원 구독
        favoritesListener = db.collection("users")
            .document(uid)
            .collection("favorites")
            .addSnapshotListener { snapshot, error ->
                if (error != null || snapshot == null) return@addSnapshotListener

                val totalCount = snapshot.size()
                tvFavoriteCount.text = "${totalCount}곳 >"

                val previewItems = snapshot.documents.take(3).mapNotNull { doc ->
                    val name = (doc.getString("name") ?: "").trim()
                    if (name.isEmpty()) return@mapNotNull null
                    val category = (doc.getString("category") ?: "학원").trim().ifEmpty { "학원" }
                    val price = (doc.getString("price") ?: "").trim()
                    val tuitionNum = (doc.getLong("tuition") ?: -1L).toInt()
                    val feeText = when {
                        price.isNotEmpty() -> price
                        tuitionNum > 0 -> "월 ${NumberFormat.getNumberInstance(Locale.KOREA).format(tuitionNum)}원"
                        else -> ""
                    }
                    val sub = if (feeText.isNotEmpty()) "$category · $feeText" else category
                    name to sub
                }

                renderPreviewList(
                    container = layoutMyPageFavorites,
                    items = previewItems,
                    emptyMessage = "아직 찜한 학원이 없습니다.",
                    onClick = { startActivity(Intent(this, FavoritesActivity::class.java)) }
                )
            }

        // 2. 비교 결과 저장 내역 구독
        savedComparesListener = db.collection("users")
            .document(uid)
            .collection("saved_compares")
            .orderBy("createdAt", Query.Direction.DESCENDING)
            .addSnapshotListener { snapshot, error ->
                if (error != null || snapshot == null) {
                    db.collection("users")
                        .document(uid)
                        .collection("saved_compares")
                        .get()
                        .addOnSuccessListener { fallbackSnap ->
                            bindSavedComparesPreview(
                                count = fallbackSnap.size(),
                                items = fallbackSnap.documents.take(3).map { doc ->
                                    val title = (doc.getString("academiesTitle") ?: "").trim().ifEmpty {
                                        val l = (doc.getString("leftAcademyName") ?: "학원 1").trim()
                                        val r = (doc.getString("rightAcademyName") ?: "학원 2").trim()
                                        "$l vs $r"
                                    }
                                    val summary = (doc.getString("summaryText") ?: "AI 비교 리포트").trim()
                                    val dateStr = doc.getTimestamp("createdAt")?.toDate()?.let {
                                        SimpleDateFormat("MM.dd", Locale.KOREA).format(it)
                                    } ?: "저장됨"
                                    title to "$dateStr · $summary"
                                }
                            )
                        }
                    return@addSnapshotListener
                }

                val items = snapshot.documents.take(3).map { doc ->
                    val title = (doc.getString("academiesTitle") ?: "").trim().ifEmpty {
                        val l = (doc.getString("leftAcademyName") ?: "학원 1").trim()
                        val r = (doc.getString("rightAcademyName") ?: "학원 2").trim()
                        "$l vs $r"
                    }
                    val summary = (doc.getString("summaryText") ?: "AI 비교 리포트").trim()
                    val dateStr = doc.getTimestamp("createdAt")?.toDate()?.let {
                        SimpleDateFormat("MM.dd", Locale.KOREA).format(it)
                    } ?: "저장됨"
                    title to "$dateStr · $summary"
                }
                bindSavedComparesPreview(count = snapshot.size(), items = items)
            }
    }

    private fun bindSavedComparesPreview(count: Int, items: List<Pair<String, String>>) {
        tvEnrollmentSummary.text = "${count}건 >"
        renderPreviewList(
            container = layoutMyPageSavedCompares,
            items = items,
            emptyMessage = "저장된 비교 결과가 없습니다.",
            onClick = { startActivity(Intent(this, SavedComparesActivity::class.java)) }
        )
    }

    private fun renderEmptyPreview(container: LinearLayout, message: String) {
        container.removeAllViews()
        val tv = TextView(this).apply {
            text = message
            setTextColor(Color.parseColor("#888888"))
            textSize = 13f
            setPadding(4, 4, 4, 4)
        }
        container.addView(tv)
    }

    private fun renderPreviewList(
        container: LinearLayout,
        items: List<Pair<String, String>>,
        emptyMessage: String,
        onClick: () -> Unit
    ) {
        container.removeAllViews()
        if (items.isEmpty()) {
            renderEmptyPreview(container, emptyMessage)
            return
        }

        items.forEachIndexed { idx, (title, subtitle) ->
            val row = LinearLayout(this).apply {
                orientation = LinearLayout.VERTICAL
                setPadding(6, 8, 6, 8)
                isClickable = true
                isFocusable = true
                setOnClickListener { onClick() }
            }

            val tvTitle = TextView(this).apply {
                text = title
                setTextColor(Color.parseColor("#1B1B1B"))
                textSize = 14f
                setTypeface(typeface, android.graphics.Typeface.BOLD)
            }

            val tvSub = TextView(this).apply {
                text = subtitle
                setTextColor(Color.parseColor("#555555"))
                textSize = 12f
                setPadding(0, 2, 0, 0)
            }

            row.addView(tvTitle)
            row.addView(tvSub)
            container.addView(row)

            if (idx < items.lastIndex) {
                val divider = View(this).apply {
                    layoutParams = LinearLayout.LayoutParams(
                        LinearLayout.LayoutParams.MATCH_PARENT,
                        1
                    ).apply {
                        topMargin = 2
                        bottomMargin = 2
                    }
                    setBackgroundColor(Color.parseColor("#E5EAE5"))
                }
                container.addView(divider)
            }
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