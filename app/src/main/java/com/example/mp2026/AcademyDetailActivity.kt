package com.example.mp2026

import android.content.Context
import android.content.Intent
import android.os.Bundle
import android.widget.Button
import android.widget.ImageButton
import android.widget.ImageView
import android.widget.TextView
import android.widget.Toast
import com.example.mp2026.ui.AuthenticatedActivity
import java.text.NumberFormat
import java.util.Locale

class AcademyDetailActivity : AuthenticatedActivity() {

    private var isFavorite = false

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        setContentView(R.layout.activity_academy_detail)

        val id = intent.getStringExtra(EXTRA_ID).orEmpty()
        val name = intent.getStringExtra(EXTRA_NAME).orEmpty().ifBlank { "학원 이름" }
        val category = intent.getStringExtra(EXTRA_CATEGORY).orEmpty().ifBlank { "기타" }
        val address = intent.getStringExtra(EXTRA_ADDRESS).orEmpty().ifBlank { "주소 정보 없음" }
        val tuition = intent.getIntExtra(EXTRA_TUITION, 0)
        val rating = intent.getDoubleExtra(EXTRA_RATING, 0.0)
        val curriculum = intent.getStringExtra(EXTRA_CURRICULUM).orEmpty().ifBlank { "교육과정 안내가 준비 중입니다." }
        val price = intent.getStringExtra(EXTRA_PRICE).orEmpty()
        val reviewCount = intent.getIntExtra(EXTRA_REVIEW_COUNT, 0)

        findViewById<ImageButton>(R.id.btnBack).setOnClickListener {
            finish()
        }

        val btnFavorite = findViewById<ImageButton>(R.id.btnFavorite)
        btnFavorite.setOnClickListener {
            isFavorite = !isFavorite
            btnFavorite.alpha = if (isFavorite) 1.0f else 0.45f
            Toast.makeText(
                this,
                if (isFavorite) "$name 을(를) 찜했습니다." else "$name 찜을 해제했습니다.",
                Toast.LENGTH_SHORT
            ).show()
        }

        findViewById<ImageView>(R.id.ivAcademyPhoto).contentDescription = "$name 사진"
        findViewById<TextView>(R.id.tvDetailCategory).text = category
        findViewById<TextView>(R.id.tvDetailTarget).text = "전 대상"
        findViewById<TextView>(R.id.tvDetailName).text = name
        findViewById<TextView>(R.id.tvDetailRatingMeta).text =
            "★ ${String.format(Locale.KOREA, "%.1f", rating)}  리뷰 ${reviewCount}개"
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

        findViewById<TextView>(R.id.btnViewMap).setOnClickListener {
            Toast.makeText(this, "$address 위치 확인 기능은 준비 중입니다.", Toast.LENGTH_SHORT).show()
        }
        findViewById<Button>(R.id.btnKakaoConsult).setOnClickListener {
            Toast.makeText(this, "$name 전화 상담 연결 준비 중입니다.", Toast.LENGTH_SHORT).show()
        }
        findViewById<Button>(R.id.btnInquiry).setOnClickListener {
            Toast.makeText(this, "$name 수강 문의 화면 준비 중입니다.", Toast.LENGTH_SHORT).show()
        }
        findViewById<Button>(R.id.btnWriteReview).setOnClickListener {
            ReviewWriteActivity.start(this, id, name, category)
        }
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
            }
            context.startActivity(intent)
        }
    }
}