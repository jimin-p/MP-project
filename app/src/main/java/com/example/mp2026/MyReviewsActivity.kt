package com.example.mp2026

import android.os.Bundle
import android.view.LayoutInflater
import android.view.View
import android.view.ViewGroup
import android.widget.Button
import android.widget.ImageButton
import android.widget.TextView
import android.widget.Toast
import androidx.recyclerview.widget.LinearLayoutManager
import androidx.recyclerview.widget.RecyclerView
import com.example.mp2026.data.AcademyMapper
import com.example.mp2026.ui.AuthenticatedActivity
import com.google.firebase.auth.FirebaseAuth
import com.google.firebase.firestore.DocumentSnapshot
import com.google.firebase.firestore.FirebaseFirestore
import com.google.firebase.firestore.ListenerRegistration
import java.text.SimpleDateFormat
import java.util.Locale

data class MyReviewItem(
    val id: String,
    val academyId: String,
    val academyName: String,
    val category: String,
    val rating: Double,
    val content: String,
    val dateText: String
)

class MyReviewsActivity : AuthenticatedActivity() {

    private val db: FirebaseFirestore by lazy { FirebaseFirestore.getInstance() }
    private val auth: FirebaseAuth by lazy { FirebaseAuth.getInstance() }

    private lateinit var tvMyReviewCount: TextView
    private lateinit var rvMyReviews: RecyclerView
    private lateinit var tvEmptyReviews: TextView
    private lateinit var adapter: MyReviewAdapter

    private val myReviews = mutableListOf<MyReviewItem>()
    private var reviewListener: ListenerRegistration? = null

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        setContentView(R.layout.activity_my_reviews)

        findViewById<ImageButton?>(R.id.btnBackMyReviews)?.setOnClickListener {
            finish()
        }

        tvMyReviewCount = findViewById(R.id.tvMyReviewCount)
        tvEmptyReviews = findViewById(R.id.tvEmptyMyReviews)
        adapter = MyReviewAdapter(
            items = emptyList(),
            onDeleteClick = { item -> deleteReview(item) },
            onDetailClick = { item ->
                openAcademy(item)
            }
        )

        rvMyReviews = findViewById<RecyclerView>(R.id.rvMyReviews).apply {
            layoutManager = LinearLayoutManager(this@MyReviewsActivity)
            adapter = this@MyReviewsActivity.adapter
        }

        renderReviewsUi()
    }

    override fun onStart() {
        super.onStart()
        observeMyReviews()
    }

    override fun onStop() {
        reviewListener?.remove()
        reviewListener = null
        super.onStop()
    }

    private fun observeMyReviews() {
        reviewListener?.remove()
        val uid = auth.currentUser?.uid
        if (uid == null) {
            myReviews.clear()
            tvEmptyReviews.text = "로그인 후 작성한 후기를 확인할 수 있습니다."
            renderReviewsUi()
            return
        }

        tvEmptyReviews.text = "아직 작성한 후기가 없어요.\n학원 상세 화면에서 영수증 인증 후 후기를 남겨보세요!"

        val formatter = SimpleDateFormat("yyyy.MM.dd", Locale.KOREA)

        reviewListener = db.collection("reviews")
            .whereEqualTo("userId", uid)
            .addSnapshotListener { snapshot, error ->
                if (error != null || snapshot == null) {
                    renderReviewsUi()
                    return@addSnapshotListener
                }

                val loaded = snapshot.documents.mapNotNull { doc ->
                    val academyName = (doc.getString("academyName") ?: "").trim()
                    val content = (doc.getString("content") ?: "").trim()
                    if (academyName.isEmpty() && content.isEmpty()) return@mapNotNull null

                    val academyId = (doc.getString("academyId") ?: "").trim()
                    val category = (doc.getString("category") ?: "기타").trim().ifEmpty { "기타" }
                    val rating = doc.getDouble("rating") ?: 5.0
                    val timestamp = doc.getTimestamp("createdAt")?.toDate()
                    val dateText = timestamp?.let { formatter.format(it) }.orEmpty()

                    MyReviewItem(
                        id = doc.id,
                        academyId = academyId,
                        academyName = academyName.ifEmpty { "학원" },
                        category = category,
                        rating = rating,
                        content = content,
                        dateText = dateText
                    )
                }

                myReviews.clear()
                myReviews.addAll(loaded)
                renderReviewsUi()
            }
    }

    private fun openAcademy(item: MyReviewItem) {
        val academies = db.collection("academies")

        fun findByName() {
            academies.whereEqualTo("name", item.academyName).limit(1).get()
                .addOnSuccessListener(this) { result ->
                    val doc = result.documents.firstOrNull()
                    if (doc != null) showAcademy(doc) else showOpenError()
                }
                .addOnFailureListener(this) { showOpenError() }
        }

        if (item.academyId.isBlank()) {
            findByName()
            return
        }

        academies.document(item.academyId).get()
            .addOnSuccessListener(this) { doc ->
                if (doc.exists()) showAcademy(doc) else findByName()
            }
            .addOnFailureListener(this) { showOpenError() }
    }

    private fun showAcademy(doc: DocumentSnapshot) {
        runCatching { AcademyMapper.fromFields(doc.id, doc.data.orEmpty()) }
            .onSuccess { AcademyDetailActivity.start(this, it) }
            .onFailure { showOpenError() }
    }

    private fun showOpenError() {
        Toast.makeText(this, "학원 정보를 불러오지 못했습니다.", Toast.LENGTH_SHORT).show()
    }

    private fun deleteReview(item: MyReviewItem) {
        db.collection("reviews").document(item.id)
            .delete()
            .addOnSuccessListener {
                Toast.makeText(this, "후기가 삭제되었습니다.", Toast.LENGTH_SHORT).show()
            }
            .addOnFailureListener { e ->
                val reason = e.localizedMessage ?: "알 수 없는 오류"
                Toast.makeText(this, "후기 삭제 실패: $reason", Toast.LENGTH_LONG).show()
            }
    }

    private fun renderReviewsUi() {
        tvMyReviewCount.text = "작성한 수강 후기 ${myReviews.size}건"
        if (myReviews.isEmpty()) {
            rvMyReviews.visibility = View.GONE
            tvEmptyReviews.visibility = View.VISIBLE
        } else {
            rvMyReviews.visibility = View.VISIBLE
            tvEmptyReviews.visibility = View.GONE
        }
        adapter.submitList(myReviews.toList())
    }
}

private class MyReviewAdapter(
    private var items: List<MyReviewItem>,
    private val onDeleteClick: (MyReviewItem) -> Unit,
    private val onDetailClick: (MyReviewItem) -> Unit
) : RecyclerView.Adapter<MyReviewAdapter.MyReviewViewHolder>() {

    fun submitList(newItems: List<MyReviewItem>) {
        items = newItems
        notifyDataSetChanged()
    }

    override fun onCreateViewHolder(parent: ViewGroup, viewType: Int): MyReviewViewHolder {
        val view = LayoutInflater.from(parent.context)
            .inflate(R.layout.item_my_review, parent, false)
        return MyReviewViewHolder(view)
    }

    override fun onBindViewHolder(holder: MyReviewViewHolder, position: Int) {
        holder.bind(items[position], onDeleteClick, onDetailClick)
    }

    override fun getItemCount(): Int = items.size

    class MyReviewViewHolder(itemView: View) : RecyclerView.ViewHolder(itemView) {
        private val tvDate: TextView = itemView.findViewById(R.id.tvMyReviewDate)
        private val btnDelete: TextView = itemView.findViewById(R.id.btnDeleteMyReview)
        private val tvAcademyName: TextView = itemView.findViewById(R.id.tvMyReviewAcademyName)
        private val tvStars: TextView = itemView.findViewById(R.id.tvMyReviewStars)
        private val tvContent: TextView = itemView.findViewById(R.id.tvMyReviewContent)
        private val btnGoAcademy: Button = itemView.findViewById(R.id.btnGoAcademyFromReview)

        fun bind(
            item: MyReviewItem,
            onDeleteClick: (MyReviewItem) -> Unit,
            onDetailClick: (MyReviewItem) -> Unit
        ) {
            tvDate.text = item.dateText
            tvAcademyName.text = item.academyName
            val filledCount = item.rating.toInt().coerceIn(0, 5)
            val starText = "★".repeat(filledCount) + "☆".repeat(5 - filledCount)
            tvStars.text = "$starText ${String.format(Locale.KOREA, "%.1f", item.rating)}"
            tvContent.text = item.content

            btnDelete.setOnClickListener { onDeleteClick(item) }
            btnGoAcademy.setOnClickListener { onDetailClick(item) }
        }
    }
}