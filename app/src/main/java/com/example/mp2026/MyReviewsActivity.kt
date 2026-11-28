package com.example.mp2026

import android.os.Bundle
import android.view.LayoutInflater
import android.view.View
import android.view.ViewGroup
import android.widget.Button
import android.widget.ImageButton
import android.widget.TextView
import android.widget.Toast
import androidx.appcompat.app.AppCompatActivity
import androidx.recyclerview.widget.LinearLayoutManager
import androidx.recyclerview.widget.RecyclerView

data class MyReviewUi(
    val id: String,
    val isReceiptVerified: Boolean,
    val dateText: String,
    val academyName: String,
    val rating: Double,
    val content: String
)

class MyReviewsActivity : AppCompatActivity() {

    private lateinit var tvMyReviewCount: TextView
    private lateinit var rvMyReviews: RecyclerView
    private lateinit var tvEmptyMyReviews: TextView
    private lateinit var adapter: MyReviewAdapter

    private val reviews = mutableListOf<MyReviewUi>()

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        setContentView(R.layout.activity_my_reviews)

        findViewById<ImageButton>(R.id.btnBackMyReviews).setOnClickListener {
            finish()
        }

        tvMyReviewCount = findViewById(R.id.tvMyReviewCount)
        tvEmptyMyReviews = findViewById(R.id.tvEmptyMyReviews)

        adapter = MyReviewAdapter(
            items = emptyList(),
            onDeleteClick = { item -> deleteReview(item.id) },
            onGoAcademyClick = { item ->
                Toast.makeText(this, "${item.academyName} 상세 화면으로 이동합니다.", Toast.LENGTH_SHORT).show()
            }
        )

        rvMyReviews = findViewById<RecyclerView>(R.id.rvMyReviews).apply {
            layoutManager = LinearLayoutManager(this@MyReviewsActivity)
            adapter = this@MyReviewsActivity.adapter
        }

        // 프론트 UI 검증용 초기 데이터(실데이터 연동 시 교체)
        reviews.addAll(
            listOf(
                MyReviewUi(
                    id = "rev_1",
                    isReceiptVerified = true,
                    dateText = "2026.11.28",
                    academyName = "파이널체대입시 서초캠퍼스",
                    rating = 4.8,
                    content = "실기 종목별 피드백이 세심하고 체력 관리 루틴을 체계적으로 잡아줘서 준비하기 좋았어요."
                ),
                MyReviewUi(
                    id = "rev_2",
                    isReceiptVerified = false,
                    dateText = "2026.11.20",
                    academyName = "맥스터디학원",
                    rating = 4.6,
                    content = "국영수 내신과 수능 대비 커리큘럼이 깔끔하고 질문 피드백이 빨라서 만족스러웠습니다."
                )
            )
        )

        renderMyReviewsUi()
    }

    private fun deleteReview(id: String) {
        reviews.removeAll { it.id == id }
        renderMyReviewsUi()
        Toast.makeText(this, "후기를 삭제했습니다.", Toast.LENGTH_SHORT).show()
    }

    private fun renderMyReviewsUi() {
        val count = reviews.size
        tvMyReviewCount.text = "작성한 수강 후기 ${count}건"

        if (count == 0) {
            rvMyReviews.visibility = View.GONE
            tvEmptyMyReviews.visibility = View.VISIBLE
        } else {
            rvMyReviews.visibility = View.VISIBLE
            tvEmptyMyReviews.visibility = View.GONE
        }

        adapter.submitList(reviews.toList())
    }
}

private class MyReviewAdapter(
    private var items: List<MyReviewUi>,
    private val onDeleteClick: (MyReviewUi) -> Unit,
    private val onGoAcademyClick: (MyReviewUi) -> Unit
) : RecyclerView.Adapter<MyReviewAdapter.MyReviewViewHolder>() {

    fun submitList(newItems: List<MyReviewUi>) {
        items = newItems
        notifyDataSetChanged()
    }

    override fun onCreateViewHolder(parent: ViewGroup, viewType: Int): MyReviewViewHolder {
        val view = LayoutInflater.from(parent.context)
            .inflate(R.layout.item_my_review, parent, false)
        return MyReviewViewHolder(view)
    }

    override fun onBindViewHolder(holder: MyReviewViewHolder, position: Int) {
        holder.bind(items[position], onDeleteClick, onGoAcademyClick)
    }

    override fun getItemCount(): Int = items.size

    class MyReviewViewHolder(itemView: View) : RecyclerView.ViewHolder(itemView) {
        private val tvReviewReceiptBadge: TextView = itemView.findViewById(R.id.tvReviewReceiptBadge)
        private val tvMyReviewDate: TextView = itemView.findViewById(R.id.tvMyReviewDate)
        private val btnDeleteMyReview: TextView = itemView.findViewById(R.id.btnDeleteMyReview)
        private val tvMyReviewAcademyName: TextView = itemView.findViewById(R.id.tvMyReviewAcademyName)
        private val tvMyReviewStars: TextView = itemView.findViewById(R.id.tvMyReviewStars)
        private val tvMyReviewContent: TextView = itemView.findViewById(R.id.tvMyReviewContent)
        private val btnGoAcademyFromReview: Button = itemView.findViewById(R.id.btnGoAcademyFromReview)

        fun bind(
            item: MyReviewUi,
            onDeleteClick: (MyReviewUi) -> Unit,
            onGoAcademyClick: (MyReviewUi) -> Unit
        ) {
            tvReviewReceiptBadge.visibility = if (item.isReceiptVerified) View.VISIBLE else View.GONE
            tvMyReviewDate.text = item.dateText
            tvMyReviewAcademyName.text = item.academyName
            tvMyReviewStars.text = "★ ${String.format("%.1f", item.rating)}"
            tvMyReviewContent.text = item.content

            btnDeleteMyReview.setOnClickListener { onDeleteClick(item) }
            btnGoAcademyFromReview.setOnClickListener { onGoAcademyClick(item) }
            itemView.setOnClickListener { onGoAcademyClick(item) }
        }
    }
}