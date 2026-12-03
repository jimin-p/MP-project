package com.example.mp2026

import android.content.Context
import android.content.Intent
import android.graphics.Color
import android.os.Bundle
import android.util.Log
import android.view.View
import android.widget.Button
import android.widget.ImageButton
import android.widget.ImageView
import android.widget.LinearLayout
import android.widget.TextView
import android.widget.Toast
import androidx.core.widget.NestedScrollView
import com.example.mp2026.ui.AuthenticatedActivity
import com.google.firebase.auth.FirebaseAuth
import com.google.firebase.firestore.DocumentSnapshot
import com.google.firebase.firestore.FieldValue
import com.google.firebase.firestore.FirebaseFirestore
import com.google.firebase.firestore.ListenerRegistration
import java.text.NumberFormat
import java.text.SimpleDateFormat
import java.util.Locale

class AcademyDetailActivity : AuthenticatedActivity() {

    private val db: FirebaseFirestore by lazy { FirebaseFirestore.getInstance() }
    private val auth: FirebaseAuth by lazy { FirebaseAuth.getInstance() }

    private var isFavorite = false
    private var isUpdatingFavorite = false

    private var reviewListener: ListenerRegistration? = null
    private var reviewAcademyId = ""
    private var baseRating = 0.0
    private var shownRating = 0.0
    private var shownReviewCount = 0
    private var showAllReviews = false
    private var reviews: List<DocumentSnapshot> = emptyList()

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        setContentView(R.layout.activity_academy_detail)

        val rawId = intent.getStringExtra(EXTRA_ID).orEmpty().trim()
        val name = intent.getStringExtra(EXTRA_NAME).orEmpty().ifBlank { "학원 이름" }
        val category = intent.getStringExtra(EXTRA_CATEGORY).orEmpty().ifBlank { "기타" }
        val address = intent.getStringExtra(EXTRA_ADDRESS).orEmpty().ifBlank { "주소 정보 없음" }
        val latitude = intent.getDoubleExtra(EXTRA_LATITUDE, 0.0)
        val longitude = intent.getDoubleExtra(EXTRA_LONGITUDE, 0.0)
        val tuition = intent.getIntExtra(EXTRA_TUITION, 0)
        val rating = intent.getDoubleExtra(EXTRA_RATING, 0.0)
        val curriculum = intent.getStringExtra(EXTRA_CURRICULUM).orEmpty().ifBlank { "교육과정 안내가 준비 중입니다." }
        val price = intent.getStringExtra(EXTRA_PRICE).orEmpty()
        val image = intent.getStringExtra(EXTRA_IMAGE).orEmpty().trim()
        val reviewCount = intent.getIntExtra(EXTRA_REVIEW_COUNT, 0)
        val phone = intent.getStringExtra(EXTRA_PHONE).orEmpty().trim()

        val docId = if (rawId.isNotBlank()) {
            rawId
        } else {
            "${name}_${address}".replace(Regex("[.#$/\\[\\]]"), "_")
        }

        findViewById<ImageButton>(R.id.btnBack).setOnClickListener {
            finish()
        }

        val btnFavorite = findViewById<ImageButton>(R.id.btnFavorite)
        showStar(btnFavorite, false)

        val ivPhoto = findViewById<ImageView>(R.id.ivAcademyPhoto)
        ivPhoto.contentDescription = "$name 사진"
        AcademyImageHelper.loadAcademyImage(
            imageView = ivPhoto,
            rawImageUrl = image,
            academyId = docId,
            academyName = name,
            category = category
        )

        findViewById<TextView>(R.id.tvDetailCategory).text = category
        val target = targetLabel("$name $curriculum", category)
        findViewById<TextView>(R.id.tvDetailTarget).apply {
            text = target
            visibility = if (target.isEmpty()) View.GONE else View.VISIBLE
        }
        findViewById<TextView>(R.id.tvDetailName).text = name
        reviewAcademyId = docId
        baseRating = rating
        showRating(rating, reviewCount)
        findViewById<TextView>(R.id.tvDetailRatingMeta).setOnClickListener {
            val header = findViewById<TextView>(R.id.tvReviewHeader)
            findViewById<NestedScrollView>(R.id.scrollDetailContent).smoothScrollTo(0, header.top)
        }
        findViewById<TextView>(R.id.tvDetailAddress).text = address

        val formattedTuition = if (price.isNotBlank()) {
            price
        } else if (tuition > 0) {
            "월 ${NumberFormat.getNumberInstance(Locale.KOREA).format(tuition)}원"
        } else {
            "수강료 문의"
        }
        findViewById<TextView>(R.id.tvDetailTuition).text = formattedTuition
        findViewById<TextView>(R.id.tvDetailCurriculum).text = curriculum

        val uid = auth.currentUser?.uid
        val favDocRef = if (uid != null && docId.isNotBlank()) {
            db.collection("users").document(uid).collection("favorites").document(docId)
        } else {
            null
        }

        favDocRef?.get()?.addOnSuccessListener { snapshot ->
            isFavorite = snapshot.exists()
            showStar(btnFavorite, isFavorite)
        }

        btnFavorite.setOnClickListener {
            val currentUid = auth.currentUser?.uid
            if (currentUid == null || favDocRef == null) {
                Toast.makeText(this, "로그인 후 찜 기능을 사용할 수 있습니다.", Toast.LENGTH_SHORT).show()
                return@setOnClickListener
            }
            if (isUpdatingFavorite) return@setOnClickListener
            isUpdatingFavorite = true

            if (!isFavorite) {
                val favoriteData = mapOf(
                    "academyId" to docId,
                    "name" to name,
                    "category" to category,
                    "address" to address,
                    "latitude" to latitude,
                    "longitude" to longitude,
                    "tuition" to tuition,
                    "rating" to shownRating,
                    "curriculum" to curriculum,
                    "price" to formattedTuition,
                    "image" to image,
                    "reviewCount" to shownReviewCount,
                    "createdAt" to FieldValue.serverTimestamp()
                )
                favDocRef.set(favoriteData)
                    .addOnSuccessListener {
                        isFavorite = true
                        showStar(btnFavorite, true)
                        isUpdatingFavorite = false
                        Toast.makeText(this, "$name 을(를) 찜했습니다.", Toast.LENGTH_SHORT).show()
                    }
                    .addOnFailureListener { e ->
                        isUpdatingFavorite = false
                        val reason = e.localizedMessage ?: "알 수 없는 오류"
                        Toast.makeText(this, "찜 저장 실패: $reason", Toast.LENGTH_LONG).show()
                    }
            } else {
                favDocRef.delete()
                    .addOnSuccessListener {
                        isFavorite = false
                        showStar(btnFavorite, false)
                        isUpdatingFavorite = false
                        Toast.makeText(this, "$name 찜을 해제했습니다.", Toast.LENGTH_SHORT).show()
                    }
                    .addOnFailureListener {
                        isUpdatingFavorite = false
                        Toast.makeText(this, "찜 해제에 실패했습니다.", Toast.LENGTH_SHORT).show()
                    }
            }
        }

        findViewById<TextView>(R.id.btnViewMap).setOnClickListener {
            openMap(name, latitude, longitude)
        }
        findViewById<Button>(R.id.btnKakaoConsult).setOnClickListener {
            val cleanedPhone = phone.replace(Regex("[^0-9+]"), "")
            Log.d("AcademyDetail", "dial phone=$phone, cleaned=$cleanedPhone")
            if (cleanedPhone.isBlank()) {
                Toast.makeText(this, "전화번호가 비어 있습니다.", Toast.LENGTH_SHORT).show()
                return@setOnClickListener
            }

            showCallBottomSheet(this, name, phone)
        }
        findViewById<Button>(R.id.btnWriteReview).setOnClickListener {
            ReviewWriteActivity.start(this, docId, name, category)
        }
    }

    override fun onStart() {
        super.onStart()
        if (auth.currentUser == null || reviewAcademyId.isBlank()) return
        reviewListener = db.collection("reviews")
            .whereEqualTo("academyId", reviewAcademyId)
            .addSnapshotListener { snapshot, error ->
                if (error != null || snapshot == null) return@addSnapshotListener
                reviews = snapshot.documents.sortedByDescending {
                    it.getTimestamp("createdAt")?.seconds ?: Long.MAX_VALUE
                }
                val ratings = reviews.mapNotNull { (it.get("rating") as? Number)?.toDouble() }
                val allRatings = if (baseRating > 0.0) ratings + baseRating else ratings
                val average = if (allRatings.isEmpty()) 0.0 else allRatings.average()
                showRating(average, reviews.size)
                renderReviews()
                val hasMine = reviews.any { it.getString("userId") == auth.currentUser?.uid }
                findViewById<Button>(R.id.btnWriteReview).text =
                    if (hasMine) "내 후기 수정" else "후기 작성하기"
            }
    }

    override fun onStop() {
        reviewListener?.remove()
        reviewListener = null
        super.onStop()
    }

    private fun showRating(rating: Double, count: Int) {
        shownRating = rating
        shownReviewCount = count
        findViewById<TextView>(R.id.tvDetailRatingMeta).text =
            "★ ${String.format(Locale.KOREA, "%.1f", rating)}  리뷰 ${count}개 ›"
    }

    private fun renderReviews() {
        findViewById<TextView>(R.id.tvReviewHeader).text = "수강 후기 ${reviews.size}"
        val container = findViewById<LinearLayout>(R.id.layoutDetailReviews)
        container.removeAllViews()
        val density = resources.displayMetrics.density
        fun dp(value: Int) = (value * density).toInt()

        fun text(value: String, size: Float, color: String, top: Int) = TextView(this).apply {
            text = value
            textSize = size
            setTextColor(Color.parseColor(color))
            setPadding(0, dp(top), 0, 0)
        }

        if (reviews.isEmpty()) {
            container.addView(text("아직 작성된 후기가 없어요.", 14f, "#888888", 10))
            return
        }

        val formatter = SimpleDateFormat("yyyy.MM.dd", Locale.KOREA)
        val visible = if (showAllReviews) reviews else reviews.take(3)

        visible.forEach { doc ->
            val stars = ((doc.get("rating") as? Number)?.toInt() ?: 0).coerceIn(0, 5)
            val author = doc.getString("authorName").orEmpty().ifBlank { "회원" }.take(2) + "***"
            val date = doc.getTimestamp("createdAt")?.toDate()?.let { formatter.format(it) }.orEmpty()

            container.addView(text("★".repeat(stars) + "☆".repeat(5 - stars), 13f, "#FFB300", 14))
            container.addView(text(doc.getString("content").orEmpty(), 14f, "#333333", 4))
            container.addView(text("$author  $date", 12f, "#999999", 4))
        }

        if (!showAllReviews && reviews.size > visible.size) {
            container.addView(text("후기 전체 보기", 14f, "#2E7D32", 16).apply {
                setOnClickListener {
                    showAllReviews = true
                    renderReviews()
                }
            })
        }
    }

    private fun openMap(name: String, latitude: Double, longitude: Double) {
        if (latitude == 0.0 || longitude == 0.0) {
            Toast.makeText(this, "위치 정보가 없는 학원입니다.", Toast.LENGTH_SHORT).show()
            return
        }
        HomeActivity.showOnMap(this, name, latitude, longitude)
    }

    private fun showStar(button: ImageButton, filled: Boolean) {
        button.imageTintList = null
        button.setImageResource(if (filled) R.drawable.ic_star_filled else R.drawable.ic_star_outline)
    }

    private fun targetLabel(text: String, category: String): String {
        fun has(pattern: String) = Regex(pattern, RegexOption.IGNORE_CASE).containsMatchIn(text)

        if (category == "자격증") {
            return when {
                has("공인중개사|사회복지사|요양보호사|직업상담사|지도사|지도자|강사") -> "성인"
                has("컴퓨터|컴활|코딩|한자|종이접기") -> "전 대상"
                else -> "학생 · 성인"
            }
        }
        if (has("토익|토스|TOEIC")) return "학생 · 성인"

        val targets = mutableListOf<String>()
        if (has("유아|유치|유초등")) targets.add("유아")
        if (has("초등|초중|아동|어린이|유소년|예중")) targets.add("초등")
        if (has("중등|초중|중고|예고")) targets.add("중등")
        if (has("고등|중고|고3|수능")) targets.add("고등")
        if (has("N수|재수")) targets.add("N수")
        if (has("(?<!음)성인|대학생")) targets.add("성인")
        if (targets.isEmpty() && category == "원데이클래스") return "전 대상"
        return targets.joinToString(" · ")
    }

    companion object {
        private const val EXTRA_ID = "extra_id"
        private const val EXTRA_NAME = "extra_name"
        private const val EXTRA_CATEGORY = "extra_category"
        private const val EXTRA_ADDRESS = "extra_address"
        private const val EXTRA_LATITUDE = "extra_latitude"
        private const val EXTRA_LONGITUDE = "extra_longitude"
        private const val EXTRA_TUITION = "extra_tuition"
        private const val EXTRA_RATING = "extra_rating"
        private const val EXTRA_CURRICULUM = "extra_curriculum"
        private const val EXTRA_PRICE = "extra_price"
        private const val EXTRA_IMAGE = "extra_image"
        private const val EXTRA_REVIEW_COUNT = "extra_review_count"
        private const val EXTRA_PHONE = "extra_phone"

        fun start(context: Context, academy: Academy) {
            val intent = Intent(context, AcademyDetailActivity::class.java).apply {
                putExtra(EXTRA_ID, academy.id)
                putExtra(EXTRA_NAME, academy.name)
                putExtra(EXTRA_CATEGORY, academy.category)
                putExtra(EXTRA_ADDRESS, academy.address)
                putExtra(EXTRA_LATITUDE, academy.latitude)
                putExtra(EXTRA_LONGITUDE, academy.longitude)
                putExtra(EXTRA_TUITION, academy.tuition)
                putExtra(EXTRA_RATING, academy.rating)
                putExtra(EXTRA_CURRICULUM, academy.curriculum)
                putExtra(EXTRA_PRICE, academy.price)
                putExtra(EXTRA_IMAGE, academy.image)
                putExtra(EXTRA_REVIEW_COUNT, academy.reviewCount)
                putExtra(EXTRA_PHONE, academy.phone)
            }
            context.startActivity(intent)
        }
    }
}