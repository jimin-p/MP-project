package com.example.mp2026

import android.graphics.Color
import android.location.Location
import android.os.Bundle
import android.widget.ImageButton
import android.widget.TextView
import android.widget.Toast
import com.example.mp2026.data.Coordinates
import com.example.mp2026.data.CurrentLocation
import com.example.mp2026.ui.AuthenticatedActivity
import com.google.android.gms.tasks.Tasks
import com.google.android.material.button.MaterialButton
import com.google.firebase.auth.FirebaseAuth
import com.google.firebase.firestore.DocumentSnapshot
import com.google.firebase.firestore.FieldValue
import com.google.firebase.firestore.FirebaseFirestore
import java.text.NumberFormat
import java.util.Locale
import kotlin.math.abs
import kotlin.math.roundToInt
import android.view.View
import androidx.core.view.ViewCompat
import androidx.core.view.WindowInsetsCompat
import androidx.core.view.updatePadding

class AiCompareActivity : AuthenticatedActivity() {

    companion object {
        const val EXTRA_LEFT_ACADEMY_ID = "compare_academy_1_id"
        const val EXTRA_LEFT_ACADEMY_NAME = "compare_academy_1_name"
        const val EXTRA_RIGHT_ACADEMY_ID = "compare_academy_2_id"
        const val EXTRA_RIGHT_ACADEMY_NAME = "compare_academy_2_name"
    }

    private val db: FirebaseFirestore by lazy { FirebaseFirestore.getInstance() }
    private val auth: FirebaseAuth by lazy { FirebaseAuth.getInstance() }
    private val currentLocation by lazy { CurrentLocation(this) }

    private lateinit var tvAiCompareDesc: TextView

    private lateinit var tvLeftCategory: TextView
    private lateinit var tvLeftAcademyName: TextView
    private lateinit var tvLeftTagline: TextView
    private lateinit var tvLeftTuition: TextView
    private lateinit var tvLeftTuitionNote: TextView
    private lateinit var tvLeftCurriculum: TextView
    private lateinit var tvLeftRating: TextView
    private lateinit var tvLeftDistance: TextView
    private lateinit var tvLeftDistanceNote: TextView

    private lateinit var tvRightCategory: TextView
    private lateinit var tvRightAcademyName: TextView
    private lateinit var tvRightTagline: TextView
    private lateinit var tvRightTuition: TextView
    private lateinit var tvRightTuitionNote: TextView
    private lateinit var tvRightCurriculum: TextView
    private lateinit var tvRightRating: TextView
    private lateinit var tvRightDistance: TextView
    private lateinit var tvRightDistanceNote: TextView

    private lateinit var tvReportHeadline: TextView
    private lateinit var tvReportLeftBody: TextView
    private lateinit var tvReportRightBody: TextView
    private lateinit var btnSaveCompareResult: MaterialButton

    private var loadedLeft: Academy? = null
    private var loadedRight: Academy? = null
    private var currentCoords: Coordinates? = null

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        setContentView(R.layout.activity_ai_compare)

        bindViews()

        findViewById<ImageButton>(R.id.btnBackFromAiCompare).setOnClickListener {
            finish()
        }

        val id1 = intent.getStringExtra(EXTRA_LEFT_ACADEMY_ID).orEmpty()
        val name1 = intent.getStringExtra(EXTRA_LEFT_ACADEMY_NAME).orEmpty()
        val id2 = intent.getStringExtra(EXTRA_RIGHT_ACADEMY_ID).orEmpty()
        val name2 = intent.getStringExtra(EXTRA_RIGHT_ACADEMY_NAME).orEmpty()

        if (id1.isBlank() || id2.isBlank()) {
            Toast.makeText(this, "비교할 학원 2곳을 먼저 선택해 주세요.", Toast.LENGTH_SHORT).show()
            finish()
            return
        }

        tvLeftAcademyName.text = name1
        tvRightAcademyName.text = name2

        btnSaveCompareResult.setOnClickListener {
            saveCompareResult()
        }

        currentLocation.request { coords ->
            currentCoords = coords
            val left = loadedLeft
            val right = loadedRight
            if (left != null && right != null) {
                bindComparison(left, right)
            }
        }

        loadAcademies(id1, name1, id2, name2)
    }

    override fun onStop() {
        currentLocation.cancel()
        super.onStop()
    }

    private fun bindViews() {
        tvAiCompareDesc = findViewById(R.id.tvAiCompareDesc)

        tvLeftCategory = findViewById(R.id.tvLeftCategory)
        tvLeftAcademyName = findViewById(R.id.tvLeftAcademyName)
        tvLeftTagline = findViewById(R.id.tvLeftTagline)
        tvLeftTuition = findViewById(R.id.tvLeftTuition)
        tvLeftTuitionNote = findViewById(R.id.tvLeftTuitionNote)
        tvLeftCurriculum = findViewById(R.id.tvLeftCurriculum)
        tvLeftRating = findViewById(R.id.tvLeftRating)
        tvLeftDistance = findViewById(R.id.tvLeftDistance)
        tvLeftDistanceNote = findViewById(R.id.tvLeftDistanceNote)

        tvRightCategory = findViewById(R.id.tvRightCategory)
        tvRightAcademyName = findViewById(R.id.tvRightAcademyName)
        tvRightTagline = findViewById(R.id.tvRightTagline)
        tvRightTuition = findViewById(R.id.tvRightTuition)
        tvRightTuitionNote = findViewById(R.id.tvRightTuitionNote)
        tvRightCurriculum = findViewById(R.id.tvRightCurriculum)
        tvRightRating = findViewById(R.id.tvRightRating)
        tvRightDistance = findViewById(R.id.tvRightDistance)
        tvRightDistanceNote = findViewById(R.id.tvRightDistanceNote)

        tvReportHeadline = findViewById(R.id.tvReportHeadline)
        tvReportLeftBody = findViewById(R.id.tvReportLeftBody)
        tvReportRightBody = findViewById(R.id.tvReportRightBody)
        btnSaveCompareResult = findViewById(R.id.btnSaveCompareResult)
    }

    private fun loadAcademies(id1: String, fallbackName1: String, id2: String, fallbackName2: String) {
        val uid = auth.currentUser?.uid
        val acadTask1 = db.collection("academies").document(id1).get()
        val acadTask2 = db.collection("academies").document(id2).get()

        Tasks.whenAllComplete(acadTask1, acadTask2).addOnSuccessListener {
            val doc1 = if (acadTask1.isSuccessful) acadTask1.result else null
            val doc2 = if (acadTask2.isSuccessful) acadTask2.result else null

            if (doc1 != null && doc1.exists() && doc2 != null && doc2.exists()) {
                val left = docToAcademy(doc1, id1, fallbackName1)
                val right = docToAcademy(doc2, id2, fallbackName2)
                loadedLeft = left
                loadedRight = right
                bindComparison(left, right)
            } else if (uid != null) {
                val favTask1 = db.collection("users").document(uid).collection("favorites").document(id1).get()
                val favTask2 = db.collection("users").document(uid).collection("favorites").document(id2).get()
                Tasks.whenAllComplete(favTask1, favTask2).addOnSuccessListener {
                    val fDoc1 = if (favTask1.isSuccessful) favTask1.result else null
                    val fDoc2 = if (favTask2.isSuccessful) favTask2.result else null
                    val left = docToAcademy(fDoc1, id1, fallbackName1)
                    val right = docToAcademy(fDoc2, id2, fallbackName2)
                    loadedLeft = left
                    loadedRight = right
                    bindComparison(left, right)
                }
            } else {
                val left = docToAcademy(doc1, id1, fallbackName1)
                val right = docToAcademy(doc2, id2, fallbackName2)
                loadedLeft = left
                loadedRight = right
                bindComparison(left, right)
            }
        }.addOnFailureListener {
            Toast.makeText(this, "학원 정보를 불러오는 중 오류가 발생했습니다.", Toast.LENGTH_SHORT).show()
        }
    }

    private fun docToAcademy(doc: DocumentSnapshot?, id: String, fallbackName: String): Academy {
        val name = (doc?.getString("name") ?: fallbackName).trim().ifEmpty { fallbackName }
        val category = (doc?.getString("category") ?: "학원").trim().ifEmpty { "학원" }
        val address = (doc?.getString("address") ?: "").trim()
        val latitude = doc?.getDouble("latitude") ?: 0.0
        val longitude = doc?.getDouble("longitude") ?: 0.0
        val tuition = (doc?.getLong("tuition") ?: 0L).toInt()
        val rating = doc?.getDouble("rating") ?: 0.0
        val curriculum = (doc?.getString("curriculum") ?: "상세 커리큘럼 문의").trim().ifEmpty { "상세 커리큘럼 문의" }
        val price = (doc?.getString("price") ?: "").trim()
        val image = (doc?.getString("image") ?: "").trim()
        val reviewCount = (doc?.getLong("reviewCount") ?: 0L).toInt()
        val phone = (doc?.getString("phone") ?: "").trim()

        return Academy(
            name = name,
            category = category,
            address = address,
            latitude = latitude,
            longitude = longitude,
            tuition = tuition,
            rating = rating,
            curriculum = curriculum,
            price = price,
            image = image,
            id = id,
            reviewCount = reviewCount,
            phone = phone
        )
    }

    private fun bindComparison(left: Academy, right: Academy) {
        val green = Color.parseColor("#16A34A")
        val dark = Color.parseColor("#111827")
        val gray = Color.parseColor("#6B7280")

        val dong = extractDong(left.address).ifEmpty { extractDong(right.address) }
        val headerPrefix = if (dong.isNotEmpty()) "선택하신 $dong · " else "선택하신 "
        tvAiCompareDesc.text = "${headerPrefix}${left.category} 학원 2곳을 비교했어요"

        tvLeftCategory.text = left.category
        tvLeftAcademyName.text = left.name
        tvLeftTagline.text = left.curriculum.lineSequence().firstOrNull()?.take(14) ?: left.category

        tvRightCategory.text = right.category
        tvRightAcademyName.text = right.name
        tvRightTagline.text = right.curriculum.lineSequence().firstOrNull()?.take(14) ?: right.category

        val leftFee = resolveTuition(left)
        val rightFee = resolveTuition(right)
        tvLeftTuition.text = formatTuition(leftFee, left.price)
        tvRightTuition.text = formatTuition(rightFee, right.price)

        if (leftFee > 0 && rightFee > 0 && leftFee != rightFee) {
            val diffMan = abs(leftFee - rightFee) / 10000
            val diffLabel = if (diffMan >= 1) "${diffMan}만원 저렴해요" else "${formatNumber(abs(leftFee - rightFee))}원 저렴해요"
            if (leftFee < rightFee) {
                tvLeftTuition.setTextColor(green)
                tvLeftTuitionNote.setTextColor(green)
                tvLeftTuitionNote.text = diffLabel
                tvRightTuition.setTextColor(dark)
                tvRightTuitionNote.setTextColor(gray)
                tvRightTuitionNote.text = "교재비 별도 문의"
            } else {
                tvRightTuition.setTextColor(green)
                tvRightTuitionNote.setTextColor(green)
                tvRightTuitionNote.text = diffLabel
                tvLeftTuition.setTextColor(dark)
                tvLeftTuitionNote.setTextColor(gray)
                tvLeftTuitionNote.text = "교재비 별도 문의"
            }
        } else {
            tvLeftTuition.setTextColor(dark)
            tvRightTuition.setTextColor(dark)
            tvLeftTuitionNote.setTextColor(gray)
            tvRightTuitionNote.setTextColor(gray)
            tvLeftTuitionNote.text = "수강료 동일"
            tvRightTuitionNote.text = "수강료 동일"
        }

        tvLeftCurriculum.text = left.curriculum
        tvRightCurriculum.text = right.curriculum

        tvLeftRating.text = String.format(Locale.KOREA, "★ %.1f (후기 %d개)", left.rating, left.reviewCount)
        tvRightRating.text = String.format(Locale.KOREA, "★ %.1f (후기 %d개)", right.rating, right.reviewCount)

        val leftDist = calcDistanceMeters(left)
        val rightDist = calcDistanceMeters(right)
        if (leftDist != null && rightDist != null) {
            tvLeftDistance.text = formatDistance(leftDist)
            tvRightDistance.text = formatDistance(rightDist)
            val distDiff = abs(leftDist - rightDist)
            if (distDiff >= 10) {
                if (leftDist < rightDist) {
                    tvLeftDistance.setTextColor(green)
                    tvLeftDistanceNote.setTextColor(green)
                    tvLeftDistanceNote.text = "${formatDistance(distDiff)} 더 가까워요"
                    tvRightDistance.setTextColor(dark)
                    tvRightDistanceNote.setTextColor(gray)
                    tvRightDistanceNote.text = "현재 위치 기준"
                } else {
                    tvRightDistance.setTextColor(green)
                    tvRightDistanceNote.setTextColor(green)
                    tvRightDistanceNote.text = "${formatDistance(distDiff)} 더 가까워요"
                    tvLeftDistance.setTextColor(dark)
                    tvLeftDistanceNote.setTextColor(gray)
                    tvLeftDistanceNote.text = "현재 위치 기준"
                }
            } else {
                tvLeftDistance.setTextColor(dark)
                tvRightDistance.setTextColor(dark)
                tvLeftDistanceNote.setTextColor(gray)
                tvRightDistanceNote.setTextColor(gray)
                tvLeftDistanceNote.text = "현재 위치 기준"
                tvRightDistanceNote.setTextColor(gray)
                tvRightDistanceNote.text = "현재 위치 기준"
            }
        } else {
            tvLeftDistance.setTextColor(dark)
            tvRightDistance.setTextColor(dark)
            tvLeftDistance.text = left.address.ifEmpty { "위치 정보 없음" }
            tvRightDistance.text = right.address.ifEmpty { "위치 정보 없음" }
            tvLeftDistanceNote.setTextColor(gray)
            tvRightDistanceNote.setTextColor(gray)
            tvLeftDistanceNote.text = "주소 기준"
            tvRightDistanceNote.setTextColor(gray)
            tvRightDistanceNote.text = "주소 기준"
        }

        bindAiReport(left, right, leftFee, rightFee, leftDist, rightDist)
    }

    private fun bindAiReport(
        left: Academy,
        right: Academy,
        leftFee: Int,
        rightFee: Int,
        leftDist: Int?,
        rightDist: Int?
    ) {
        val leftShort = left.name.removeSuffix("학원").trim().ifEmpty { left.name }
        val rightShort = right.name.removeSuffix("학원").trim().ifEmpty { right.name }

        val headline = when {
            leftFee > 0 && rightFee > 0 && leftFee < rightFee && right.rating > left.rating ->
                "비용은 $leftShort, 평점은 $rightShort"
            leftFee > 0 && rightFee > 0 && rightFee < leftFee && left.rating > right.rating ->
                "비용은 $rightShort, 평점은 $leftShort"
            leftDist != null && rightDist != null && leftDist < rightDist ->
                "통학 거리는 $leftShort, 커리큘럼 비교 추천"
            leftDist != null && rightDist != null && rightDist < leftDist ->
                "통학 거리는 $rightShort, 커리큘럼 비교 추천"
            else ->
                "$leftShort vs $rightShort 핵심 비교"
        }
        tvReportHeadline.text = headline

        val leftSummaryParts = mutableListOf<String>()
        if (leftFee > 0 && rightFee > 0 && leftFee < rightFee) {
            val diffMan = abs(leftFee - rightFee) / 10000
            if (diffMan >= 1) leftSummaryParts.add("월 ${diffMan}만원 저렴하고")
        }
        if (leftDist != null && rightDist != null && leftDist < rightDist) {
            leftSummaryParts.add("${formatDistance(rightDist - leftDist)} 더 가까워요.")
        }
        val leftFirstLine = if (leftSummaryParts.isNotEmpty()) {
            "${leftShort}은 ${leftSummaryParts.joinToString(" ")}"
        } else {
            "${leftShort}은 ${formatTuition(leftFee, left.price)}에 수강할 수 있어요."
        }
        tvReportLeftBody.text = "$leftFirstLine\n${left.curriculum} 과정 중심으로 운영돼요."

        val rightSummaryParts = mutableListOf<String>()
        if (leftFee > 0 && rightFee > 0 && rightFee < leftFee) {
            val diffMan = abs(leftFee - rightFee) / 10000
            if (diffMan >= 1) rightSummaryParts.add("월 ${diffMan}만원 저렴하고")
        }
        if (leftDist != null && rightDist != null && rightDist < leftDist) {
            rightSummaryParts.add("${formatDistance(leftDist - rightDist)} 더 가까워요.")
        }
        val rightFirstLine = if (rightSummaryParts.isNotEmpty()) {
            "${rightShort}은 ${rightSummaryParts.joinToString(" ")}"
        } else {
            "${rightShort}은 평점 ★ ${String.format(Locale.KOREA, "%.1f", right.rating)}(후기 ${right.reviewCount}개)예요."
        }
        tvReportRightBody.text = "$rightFirstLine\n${right.curriculum} 과정을 제공해요."
    }

    private fun saveCompareResult() {
        val left = loadedLeft
        val right = loadedRight
        if (left == null || right == null) {
            Toast.makeText(this, "학원 정보를 아직 불러오는 중입니다. 잠시 후 다시 눌러 주세요.", Toast.LENGTH_SHORT).show()
            return
        }

        val uid = auth.currentUser?.uid
        if (uid == null) {
            Toast.makeText(this, "로그인 후 비교 결과를 저장할 수 있습니다.", Toast.LENGTH_SHORT).show()
            return
        }

        btnSaveCompareResult.isEnabled = false
        val payload = hashMapOf(
            "leftAcademyId" to left.id,
            "leftAcademyName" to left.name,
            "rightAcademyId" to right.id,
            "rightAcademyName" to right.name,
            "academiesTitle" to "${left.name} vs ${right.name}",
            "summaryText" to tvReportHeadline.text.toString(),
            "createdAt" to FieldValue.serverTimestamp()
        )

        db.collection("users")
            .document(uid)
            .collection("saved_compares")
            .add(payload)
            .addOnSuccessListener {
                Toast.makeText(this, "비교 결과가 저장되었습니다.", Toast.LENGTH_SHORT).show()
                btnSaveCompareResult.text = "저장 완료"
            }
            .addOnFailureListener { e ->
                btnSaveCompareResult.isEnabled = true
                Toast.makeText(this, "저장 실패: ${e.localizedMessage ?: "권한 또는 네트워크를 확인해 주세요."}", Toast.LENGTH_LONG).show()
            }
    }

    private fun resolveTuition(academy: Academy): Int {
        if (academy.tuition > 0) return academy.tuition
        val digits = academy.price.filter { it.isDigit() }
        return digits.toIntOrNull() ?: 0
    }

    private fun formatTuition(fee: Int, rawPrice: String): String {
        if (fee > 0) return "${formatNumber(fee)}원"
        return rawPrice.ifEmpty { "수강료 문의" }
    }

    private fun formatNumber(value: Int): String =
        NumberFormat.getNumberInstance(Locale.KOREA).format(value)

    private fun calcDistanceMeters(academy: Academy): Int? {
        if (academy.latitude == 0.0 || academy.longitude == 0.0) return null
        val cur = currentCoords ?: return null
        val result = FloatArray(1)
        Location.distanceBetween(cur.latitude, cur.longitude, academy.latitude, academy.longitude, result)
        return result[0].roundToInt()
    }

    private fun formatDistance(meters: Int): String =
        if (meters >= 1000) String.format(Locale.KOREA, "%.1fkm", meters / 1000.0) else "${meters}m"

    private fun extractDong(address: String): String {
        val token = address.split(" ").firstOrNull { it.endsWith("동") || it.endsWith("읍") || it.endsWith("면") }
        return token ?: ""
    }
}