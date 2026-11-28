package com.example.mp2026

import android.content.Context
import android.content.Intent
import android.content.res.ColorStateList
import android.graphics.Color
import android.net.Uri
import android.os.Bundle
import android.text.Editable
import android.text.TextWatcher
import android.view.View
import android.widget.Button
import android.widget.EditText
import android.widget.FrameLayout
import android.widget.ImageButton
import android.widget.ImageView
import android.widget.TextView
import android.widget.Toast
import androidx.activity.result.contract.ActivityResultContracts
import com.example.mp2026.ui.AuthenticatedActivity

class ReviewWriteActivity : AuthenticatedActivity() {

    private var isReceiptVerified = false
    private var selectedRating = 0
    private var selectedReceiptUri: Uri? = null

    private lateinit var tvReceiptStatusBadge: TextView
    private lateinit var layoutReceiptPreview: FrameLayout
    private lateinit var ivReceiptPreview: ImageView
    private lateinit var tvReceiptFileName: TextView
    private lateinit var tvReviewLockGuide: TextView
    private lateinit var etReviewContent: EditText
    private lateinit var tvReviewCharCount: TextView
    private lateinit var tvRatingScoreText: TextView
    private lateinit var btnSubmitReview: Button
    private lateinit var starViews: List<ImageView>

    private val pickReceiptImageLauncher =
        registerForActivityResult(ActivityResultContracts.GetContent()) { uri: Uri? ->
            if (uri != null) {
                selectedReceiptUri = uri
                ivReceiptPreview.setImageURI(uri)
                layoutReceiptPreview.visibility = View.VISIBLE
                tvReceiptFileName.text = uri.lastPathSegment ?: "영수증 이미지 업로드 완료"
                setReceiptVerified(true)
            }
        }

    private val takeReceiptPhotoLauncher =
        registerForActivityResult(ActivityResultContracts.TakePicturePreview()) { bitmap ->
            if (bitmap != null) {
                selectedReceiptUri = null
                ivReceiptPreview.setImageBitmap(bitmap)
                layoutReceiptPreview.visibility = View.VISIBLE
                tvReceiptFileName.text = "촬영된 영수증 사진.jpg"
                setReceiptVerified(true)
            }
        }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        setContentView(R.layout.activity_review_write)

        val academyName = intent.getStringExtra(EXTRA_ACADEMY_NAME).orEmpty().ifBlank { "상도 바른수학학원" }
        val academyCategory = intent.getStringExtra(EXTRA_ACADEMY_CATEGORY).orEmpty().ifBlank { "입시교육" }

        findViewById<TextView>(R.id.tvReviewAcademyName).text = academyName
        findViewById<TextView>(R.id.tvReviewAcademyCategory).text = academyCategory

        tvReceiptStatusBadge = findViewById(R.id.tvReceiptStatusBadge)
        layoutReceiptPreview = findViewById(R.id.layoutReceiptPreview)
        ivReceiptPreview = findViewById(R.id.ivReceiptPreview)
        tvReceiptFileName = findViewById(R.id.tvReceiptFileName)
        tvReviewLockGuide = findViewById(R.id.tvReviewLockGuide)
        etReviewContent = findViewById(R.id.etReviewContent)
        tvReviewCharCount = findViewById(R.id.tvReviewCharCount)
        tvRatingScoreText = findViewById(R.id.tvRatingScoreText)
        btnSubmitReview = findViewById(R.id.btnSubmitReview)

        starViews = listOf(
            findViewById(R.id.ivStar1),
            findViewById(R.id.ivStar2),
            findViewById(R.id.ivStar3),
            findViewById(R.id.ivStar4),
            findViewById(R.id.ivStar5)
        )

        findViewById<ImageButton>(R.id.btnBackReview).setOnClickListener {
            finish()
        }

        findViewById<Button>(R.id.btnTakeReceiptPhoto).setOnClickListener {
            takeReceiptPhotoLauncher.launch(null)
        }

        findViewById<Button>(R.id.btnUploadReceiptFile).setOnClickListener {
            pickReceiptImageLauncher.launch("image/*")
        }

        findViewById<TextView>(R.id.btnRemoveReceipt).setOnClickListener {
            selectedReceiptUri = null
            ivReceiptPreview.setImageDrawable(null)
            layoutReceiptPreview.visibility = View.GONE
            tvReceiptFileName.text = "선택된 파일 없음"
            setReceiptVerified(false)
        }

        starViews.forEachIndexed { index, starView ->
            starView.setOnClickListener {
                updateStarRating(index + 1)
            }
        }

        etReviewContent.addTextChangedListener(object : TextWatcher {
            override fun beforeTextChanged(s: CharSequence?, start: Int, count: Int, after: Int) = Unit
            override fun onTextChanged(s: CharSequence?, start: Int, before: Int, count: Int) {
                val length = s?.length ?: 0
                tvReviewCharCount.text = "${length} / 2,000자"
                updateSubmitButtonState()
            }
            override fun afterTextChanged(s: Editable?) = Unit
        })

        btnSubmitReview.setOnClickListener {
            val content = etReviewContent.text.toString().trim()
            if (!isReceiptVerified) {
                Toast.makeText(this, "결제 영수증 인증을 먼저 완료해 주세요.", Toast.LENGTH_SHORT).show()
                return@setOnClickListener
            }
            if (selectedRating == 0) {
                Toast.makeText(this, "별점을 선택해 주세요.", Toast.LENGTH_SHORT).show()
                return@setOnClickListener
            }
            if (content.isEmpty()) {
                Toast.makeText(this, "수강 후기 내용을 입력해 주세요.", Toast.LENGTH_SHORT).show()
                return@setOnClickListener
            }

            Toast.makeText(this, "$academyName 수강 후기가 등록되었습니다.", Toast.LENGTH_SHORT).show()
            finish()
        }

        updateSubmitButtonState()
    }

    private fun setReceiptVerified(verified: Boolean) {
        isReceiptVerified = verified
        if (verified) {
            tvReceiptStatusBadge.text = "인증완료"
            tvReceiptStatusBadge.setTextColor(Color.parseColor("#2E7D32"))
            tvReceiptStatusBadge.setBackgroundColor(Color.parseColor("#E8F5E9"))
            tvReviewLockGuide.text = "✓ 영수증 인증이 완료되어 후기를 작성할 수 있습니다."
            tvReviewLockGuide.setTextColor(Color.parseColor("#2E7D32"))
            etReviewContent.isEnabled = true
        } else {
            tvReceiptStatusBadge.text = "미인증"
            tvReceiptStatusBadge.setTextColor(Color.parseColor("#777777"))
            tvReceiptStatusBadge.setBackgroundColor(Color.parseColor("#F1F3F4"))
            tvReviewLockGuide.text = "※ 영수증 업로드 완료 후 후기 입력이 활성화됩니다."
            tvReviewLockGuide.setTextColor(Color.parseColor("#D97706"))
            etReviewContent.isEnabled = false
        }
        updateSubmitButtonState()
    }

    private fun updateStarRating(rating: Int) {
        selectedRating = rating
        starViews.forEachIndexed { index, imageView ->
            val starRes = if (index < rating) {
                android.R.drawable.btn_star_big_on
            } else {
                android.R.drawable.btn_star_big_off
            }
            imageView.setImageResource(starRes)
        }
        tvRatingScoreText.text = "선택한 별점 (${rating} / 5)"
        updateSubmitButtonState()
    }

    private fun updateSubmitButtonState() {
        val hasContent = etReviewContent.text.toString().trim().isNotEmpty()
        val ready = isReceiptVerified && selectedRating > 0 && hasContent

        btnSubmitReview.isEnabled = ready
        btnSubmitReview.text = if (isReceiptVerified) "후기 등록하기" else "영수증 인증 후 후기 등록하기"
        btnSubmitReview.backgroundTintList = ColorStateList.valueOf(
            Color.parseColor(if (ready) "#2E7D32" else "#9E9E9E")
        )
    }

    companion object {
        private const val EXTRA_ACADEMY_ID = "extra_academy_id"
        private const val EXTRA_ACADEMY_NAME = "extra_academy_name"
        private const val EXTRA_ACADEMY_CATEGORY = "extra_academy_category"

        fun start(context: Context, academyId: String, academyName: String, academyCategory: String) {
            val intent = Intent(context, ReviewWriteActivity::class.java).apply {
                putExtra(EXTRA_ACADEMY_ID, academyId)
                putExtra(EXTRA_ACADEMY_NAME, academyName)
                putExtra(EXTRA_ACADEMY_CATEGORY, academyCategory)
            }
            context.startActivity(intent)
        }
    }
}