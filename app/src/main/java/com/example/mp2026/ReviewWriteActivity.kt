package com.example.mp2026

import android.content.Context
import android.content.Intent
import android.content.res.ColorStateList
import android.graphics.Color
import android.net.Uri
import android.os.Bundle
import android.provider.OpenableColumns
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
import androidx.core.content.FileProvider
import com.bumptech.glide.Glide
import com.example.mp2026.ui.AuthenticatedActivity
import com.google.firebase.auth.FirebaseAuth
import com.google.firebase.firestore.FieldValue
import com.google.firebase.firestore.FirebaseFirestore
import java.io.File
import java.text.NumberFormat
import java.util.Locale

class ReviewWriteActivity : AuthenticatedActivity() {

    private val db: FirebaseFirestore by lazy { FirebaseFirestore.getInstance() }
    private val auth: FirebaseAuth by lazy { FirebaseAuth.getInstance() }

    private lateinit var tvReceiptStatusBadge: TextView
    private lateinit var layoutReceiptPreview: FrameLayout
    private lateinit var ivReceiptPreview: ImageView
    private lateinit var btnRemoveReceipt: TextView
    private lateinit var tvReceiptFileName: TextView
    private lateinit var tvReviewLockGuide: TextView
    private lateinit var etReviewContent: EditText
    private lateinit var tvReviewCharCount: TextView
    private lateinit var btnSubmitReview: Button
    private lateinit var tvRatingScoreText: TextView
    private lateinit var starViews: List<ImageView>

    private var selectedRating: Int = 0
    private var receiptUri: Uri? = null
    private var receiptFileName: String = ""
    private var pendingCameraUri: Uri? = null
    private var isSubmitting: Boolean = false
    private var isChecking: Boolean = true
    private var existingReviewId: String? = null

    private val pickReceiptLauncher =
        registerForActivityResult(ActivityResultContracts.GetContent()) { uri: Uri? ->
            if (uri != null) {
                setReceipt(uri, queryDisplayName(uri) ?: "영수증_파일")
            }
        }

    private val takePhotoLauncher =
        registerForActivityResult(ActivityResultContracts.TakePicture()) { success: Boolean ->
            val targetUri = pendingCameraUri
            if (success && targetUri != null) {
                setReceipt(targetUri, "영수증_촬영본.jpg")
            }
        }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        setContentView(R.layout.activity_review_write)

        val academyId = intent.getStringExtra(EXTRA_ACADEMY_ID).orEmpty().trim()
        val academyName = intent.getStringExtra(EXTRA_ACADEMY_NAME).orEmpty().ifBlank { "학원" }
        val category = intent.getStringExtra(EXTRA_CATEGORY).orEmpty().ifBlank { "기타" }

        findViewById<ImageButton>(R.id.btnBackReview).setOnClickListener {
            finish()
        }
        findViewById<TextView>(R.id.tvReviewAcademyCategory).text = category
        findViewById<TextView>(R.id.tvReviewAcademyName).text = academyName

        tvReceiptStatusBadge = findViewById(R.id.tvReceiptStatusBadge)
        layoutReceiptPreview = findViewById(R.id.layoutReceiptPreview)
        ivReceiptPreview = findViewById(R.id.ivReceiptPreview)
        btnRemoveReceipt = findViewById(R.id.btnRemoveReceipt)
        tvReceiptFileName = findViewById(R.id.tvReceiptFileName)
        tvReviewLockGuide = findViewById(R.id.tvReviewLockGuide)
        etReviewContent = findViewById(R.id.etReviewContent)
        tvReviewCharCount = findViewById(R.id.tvReviewCharCount)
        btnSubmitReview = findViewById(R.id.btnSubmitReview)
        tvRatingScoreText = findViewById(R.id.tvRatingScoreText)

        starViews = listOf(
            findViewById(R.id.ivStar1),
            findViewById(R.id.ivStar2),
            findViewById(R.id.ivStar3),
            findViewById(R.id.ivStar4),
            findViewById(R.id.ivStar5)
        )

        starViews.forEachIndexed { index, starView ->
            starView.setOnClickListener {
                selectedRating = index + 1
                updateStarUi()
                updateSubmitButtonState()
            }
        }

        findViewById<Button>(R.id.btnUploadReceiptFile).setOnClickListener {
            pickReceiptLauncher.launch("image/*")
        }

        findViewById<Button>(R.id.btnTakeReceiptPhoto).setOnClickListener {
            val uri = createTempImageUri()
            if (uri != null) {
                pendingCameraUri = uri
                takePhotoLauncher.launch(uri)
            } else {
                Toast.makeText(this, "카메라 파일을 준비할 수 없습니다.", Toast.LENGTH_SHORT).show()
            }
        }

        btnRemoveReceipt.setOnClickListener {
            clearReceipt()
        }

        etReviewContent.addTextChangedListener(object : TextWatcher {
            override fun beforeTextChanged(s: CharSequence?, start: Int, count: Int, after: Int) = Unit
            override fun onTextChanged(s: CharSequence?, start: Int, before: Int, count: Int) = Unit
            override fun afterTextChanged(s: Editable?) {
                val len = s?.length ?: 0
                val formattedLen = NumberFormat.getNumberInstance(Locale.KOREA).format(len)
                tvReviewCharCount.text = "$formattedLen / 2,000자"
                updateSubmitButtonState()
            }
        })

        btnSubmitReview.setOnClickListener {
            if (isSubmitting || isChecking) return@setOnClickListener

            val currentUser = auth.currentUser
            val uid = currentUser?.uid
            if (currentUser == null || uid.isNullOrBlank()) {
                Toast.makeText(this, "로그인 후 후기를 작성할 수 있습니다.", Toast.LENGTH_SHORT).show()
                return@setOnClickListener
            }

            if (existingReviewId == null && receiptUri == null) {
                Toast.makeText(this, "결제 영수증을 먼저 인증해 주세요.", Toast.LENGTH_SHORT).show()
                return@setOnClickListener
            }

            if (selectedRating !in 1..5) {
                Toast.makeText(this, "별점을 선택해 주세요.", Toast.LENGTH_SHORT).show()
                return@setOnClickListener
            }

            val content = etReviewContent.text.toString().trim()
            if (content.isEmpty()) {
                etReviewContent.error = "후기 내용을 입력해 주세요."
                etReviewContent.requestFocus()
                return@setOnClickListener
            }

            val authorName = currentUser.displayName?.takeIf { it.isNotBlank() }
                ?: currentUser.email?.substringBefore("@").orEmpty().ifBlank { "회원" }

            isSubmitting = true
            updateSubmitButtonState()

            val reviewId = existingReviewId
            if (reviewId != null) {
                updateReview(reviewId, content)
                return@setOnClickListener
            }

            val reviewData = hashMapOf(
                "userId" to uid,
                "authorName" to authorName,
                "academyId" to academyId,
                "academyName" to academyName,
                "category" to category,
                "rating" to selectedRating.toDouble(),
                "content" to content,
                "receiptVerified" to true,
                "receiptFileName" to receiptFileName.ifBlank { "영수증_인증본.jpg" },
                "createdAt" to FieldValue.serverTimestamp()
            )

            db.collection("reviews")
                .document("${uid}_${academyId}")
                .set(reviewData)
                .addOnSuccessListener {
                    Toast.makeText(this, "후기가 등록되었습니다.", Toast.LENGTH_SHORT).show()
                    finish()
                }
                .addOnFailureListener { e ->
                    isSubmitting = false
                    updateSubmitButtonState()
                    val msg = e.localizedMessage ?: "알 수 없는 오류"
                    Toast.makeText(this, "후기 등록 실패: $msg", Toast.LENGTH_LONG).show()
                }
        }

        updateStarUi()
        updateReceiptUi()
        updateSubmitButtonState()
        loadMyReview(academyId)
    }

    private fun loadMyReview(academyId: String) {
        val uid = auth.currentUser?.uid
        if (uid == null || academyId.isBlank()) {
            isChecking = false
            updateSubmitButtonState()
            return
        }

        db.collection("reviews")
            .whereEqualTo("userId", uid)
            .get()
            .addOnSuccessListener(this) { snapshot ->
                val mine = snapshot.documents
                    .filter { it.getString("academyId") == academyId }
                    .maxByOrNull { it.getTimestamp("createdAt")?.seconds ?: 0L }
                isChecking = false
                if (mine != null) {
                    existingReviewId = mine.id
                    selectedRating = (mine.get("rating") as? Number)?.toInt() ?: 0
                    updateStarUi()
                    updateReceiptUi()
                    etReviewContent.setText(mine.getString("content").orEmpty())
                    etReviewContent.setSelection(etReviewContent.text.length)
                }
                updateSubmitButtonState()
            }
            .addOnFailureListener(this) {
                Toast.makeText(this, "후기 정보를 불러오지 못했습니다.", Toast.LENGTH_SHORT).show()
                finish()
            }
    }

    private fun updateReview(reviewId: String, content: String) {
        db.collection("reviews").document(reviewId)
            .update(mapOf("rating" to selectedRating.toDouble(), "content" to content))
            .addOnSuccessListener {
                Toast.makeText(this, "후기가 수정되었습니다.", Toast.LENGTH_SHORT).show()
                finish()
            }
            .addOnFailureListener { e ->
                isSubmitting = false
                updateSubmitButtonState()
                val msg = e.localizedMessage ?: "알 수 없는 오류"
                Toast.makeText(this, "후기 수정 실패: $msg", Toast.LENGTH_LONG).show()
            }
    }

    private fun setReceipt(uri: Uri, fileName: String) {
        receiptUri = uri
        receiptFileName = fileName
        updateReceiptUi()
        updateSubmitButtonState()
    }

    private fun clearReceipt() {
        receiptUri = null
        receiptFileName = ""
        pendingCameraUri = null
        updateReceiptUi()
        updateSubmitButtonState()
    }

    private fun updateReceiptUi() {
        if (existingReviewId != null) {
            tvReceiptStatusBadge.text = "인증 완료"
            tvReceiptStatusBadge.setBackgroundColor(Color.parseColor("#E8F5E9"))
            tvReceiptStatusBadge.setTextColor(Color.parseColor("#2E7D32"))
            layoutReceiptPreview.visibility = View.GONE
            findViewById<View>(R.id.btnUploadReceiptFile).visibility = View.GONE
            findViewById<View>(R.id.btnTakeReceiptPhoto).visibility = View.GONE
            tvReceiptFileName.visibility = View.GONE
            tvReviewLockGuide.text = "이미 작성한 후기를 수정하고 있어요."
            tvReviewLockGuide.setTextColor(Color.parseColor("#2E7D32"))
            etReviewContent.isEnabled = true
            return
        }

        val currentUri = receiptUri
        if (currentUri != null) {
            tvReceiptStatusBadge.text = "인증 완료"
            tvReceiptStatusBadge.setBackgroundColor(Color.parseColor("#E8F5E9"))
            tvReceiptStatusBadge.setTextColor(Color.parseColor("#2E7D32"))

            layoutReceiptPreview.visibility = View.VISIBLE
            Glide.with(this)
                .load(currentUri)
                .centerCrop()
                .into(ivReceiptPreview)

            tvReceiptFileName.text = "선택된 파일: $receiptFileName"
            tvReviewLockGuide.text = "영수증 인증이 완료되었습니다. 수강 후기를 작성해 주세요."
            tvReviewLockGuide.setTextColor(Color.parseColor("#2E7D32"))
            etReviewContent.isEnabled = true
        } else {
            tvReceiptStatusBadge.text = "미인증"
            tvReceiptStatusBadge.setBackgroundColor(Color.parseColor("#F1F3F4"))
            tvReceiptStatusBadge.setTextColor(Color.parseColor("#777777"))

            layoutReceiptPreview.visibility = View.GONE
            ivReceiptPreview.setImageDrawable(null)
            tvReceiptFileName.text = "선택된 파일 없음"
            tvReviewLockGuide.text = "※ 영수증 업로드 완료 후 후기 입력이 활성화됩니다."
            tvReviewLockGuide.setTextColor(Color.parseColor("#D97706"))
            etReviewContent.isEnabled = false
        }
    }

    private fun updateStarUi() {
        starViews.forEachIndexed { index, starView ->
            val filled = index < selectedRating
            starView.setImageResource(
                if (filled) R.drawable.ic_star_filled
                else R.drawable.ic_star_outline
            )
        }
        tvRatingScoreText.text = if (selectedRating > 0) {
            "선택한 별점: ${selectedRating}점 ($selectedRating / 5)"
        } else {
            "별점을 선택해 주세요 (0 / 5)"
        }
    }

    private fun updateSubmitButtonState() {
        val isEdit = existingReviewId != null
        val hasReceipt = isEdit || receiptUri != null
        val hasRating = selectedRating in 1..5
        val hasContent = etReviewContent.text.toString().trim().isNotEmpty()
        val canSubmit = !isChecking && !isSubmitting && hasReceipt && hasRating && hasContent

        btnSubmitReview.isEnabled = canSubmit
        when {
            !hasReceipt -> {
                btnSubmitReview.text = "영수증 인증 후 후기 등록하기"
                btnSubmitReview.backgroundTintList = ColorStateList.valueOf(Color.parseColor("#9E9E9E"))
            }
            canSubmit -> {
                btnSubmitReview.text = if (isEdit) "후기 수정하기" else "후기 등록하기"
                btnSubmitReview.backgroundTintList = ColorStateList.valueOf(Color.parseColor("#2E7D32"))
            }
            else -> {
                btnSubmitReview.text = if (isEdit) "후기 수정하기" else "후기 등록하기"
                btnSubmitReview.backgroundTintList = ColorStateList.valueOf(Color.parseColor("#9E9E9E"))
            }
        }
    }

    private fun createTempImageUri(): Uri? {
        return try {
            val dir = File(cacheDir, "receipts").apply { mkdirs() }
            val file = File(dir, "receipt_${System.currentTimeMillis()}.jpg")
            FileProvider.getUriForFile(this, "${packageName}.fileprovider", file)
        } catch (_: Exception) {
            null
        }
    }

    private fun queryDisplayName(uri: Uri): String? {
        contentResolver.query(uri, null, null, null, null)?.use { cursor ->
            val nameIndex = cursor.getColumnIndex(OpenableColumns.DISPLAY_NAME)
            if (nameIndex >= 0 && cursor.moveToFirst()) {
                return cursor.getString(nameIndex)
            }
        }
        return uri.lastPathSegment
    }

    companion object {
        private const val EXTRA_ACADEMY_ID = "extra_academy_id"
        private const val EXTRA_ACADEMY_NAME = "extra_academy_name"
        private const val EXTRA_CATEGORY = "extra_category"

        fun start(context: Context, academyId: String, academyName: String, category: String) {
            val intent = Intent(context, ReviewWriteActivity::class.java).apply {
                putExtra(EXTRA_ACADEMY_ID, academyId)
                putExtra(EXTRA_ACADEMY_NAME, academyName)
                putExtra(EXTRA_CATEGORY, category)
            }
            context.startActivity(intent)
        }
    }
}