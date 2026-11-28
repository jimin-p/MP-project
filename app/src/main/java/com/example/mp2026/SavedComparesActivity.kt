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

data class SavedCompareUi(
    val id: String,
    val category: String,
    val savedDateText: String,
    val academiesTitle: String,
    val summaryText: String
)

class SavedComparesActivity : AppCompatActivity() {

    private lateinit var tvSavedCompareCount: TextView
    private lateinit var rvSavedCompares: RecyclerView
    private lateinit var tvEmptySavedCompares: TextView
    private lateinit var adapter: SavedCompareAdapter

    private val savedCompares = mutableListOf<SavedCompareUi>()

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        setContentView(R.layout.activity_saved_compares)

        findViewById<ImageButton>(R.id.btnBackSavedCompares).setOnClickListener {
            finish()
        }

        tvSavedCompareCount = findViewById(R.id.tvSavedCompareCount)
        tvEmptySavedCompares = findViewById(R.id.tvEmptySavedCompares)

        adapter = SavedCompareAdapter(
            items = emptyList(),
            onDeleteClick = { item -> deleteCompare(item.id) },
            onViewDetailClick = { item ->
                Toast.makeText(this, "${item.academiesTitle} 비교 리포트를 열어요.", Toast.LENGTH_SHORT).show()
            }
        )

        rvSavedCompares = findViewById<RecyclerView>(R.id.rvSavedCompares).apply {
            layoutManager = LinearLayoutManager(this@SavedComparesActivity)
            adapter = this@SavedComparesActivity.adapter
        }

        // 프론트 UI 검증용 초기 데이터(실데이터 연동 시 교체)
        savedCompares.addAll(
            listOf(
                SavedCompareUi(
                    id = "cmp_1",
                    category = "입시교육",
                    savedDateText = "2026.11.28 저장",
                    academiesTitle = "파이널체대입시 서초캠퍼스 vs 맥스터디학원",
                    summaryText = "✦ 평점·실기특화는 파이널체대입시, 수강료는 맥스터디 (월 5만원 차이)"
                ),
                SavedCompareUi(
                    id = "cmp_2",
                    category = "중등 수학",
                    savedDateText = "2026.11.25 저장",
                    academiesTitle = "상도 바른수학학원 vs 상도 한결수학학원",
                    summaryText = "✦ 비용·통학은 바른, 심화는 한결 (월 6만원 차이 · 420m 더 가까움)"
                )
            )
        )

        renderSavedComparesUi()
    }

    private fun deleteCompare(id: String) {
        savedCompares.removeAll { it.id == id }
        renderSavedComparesUi()
        Toast.makeText(this, "비교 내역을 삭제했습니다.", Toast.LENGTH_SHORT).show()
    }

    private fun renderSavedComparesUi() {
        val count = savedCompares.size
        tvSavedCompareCount.text = "저장된 AI 비교 리포트 ${count}건"

        if (count == 0) {
            rvSavedCompares.visibility = View.GONE
            tvEmptySavedCompares.visibility = View.VISIBLE
        } else {
            rvSavedCompares.visibility = View.VISIBLE
            tvEmptySavedCompares.visibility = View.GONE
        }

        adapter.submitList(savedCompares.toList())
    }
}

private class SavedCompareAdapter(
    private var items: List<SavedCompareUi>,
    private val onDeleteClick: (SavedCompareUi) -> Unit,
    private val onViewDetailClick: (SavedCompareUi) -> Unit
) : RecyclerView.Adapter<SavedCompareAdapter.SavedCompareViewHolder>() {

    fun submitList(newItems: List<SavedCompareUi>) {
        items = newItems
        notifyDataSetChanged()
    }

    override fun onCreateViewHolder(parent: ViewGroup, viewType: Int): SavedCompareViewHolder {
        val view = LayoutInflater.from(parent.context)
            .inflate(R.layout.item_saved_compare, parent, false)
        return SavedCompareViewHolder(view)
    }

    override fun onBindViewHolder(holder: SavedCompareViewHolder, position: Int) {
        holder.bind(items[position], onDeleteClick, onViewDetailClick)
    }

    override fun getItemCount(): Int = items.size

    class SavedCompareViewHolder(itemView: View) : RecyclerView.ViewHolder(itemView) {
        private val tvSavedCompareCategory: TextView = itemView.findViewById(R.id.tvSavedCompareCategory)
        private val tvSavedCompareDate: TextView = itemView.findViewById(R.id.tvSavedCompareDate)
        private val btnDeleteSavedCompare: TextView = itemView.findViewById(R.id.btnDeleteSavedCompare)
        private val tvSavedCompareAcademies: TextView = itemView.findViewById(R.id.tvSavedCompareAcademies)
        private val tvSavedCompareSummary: TextView = itemView.findViewById(R.id.tvSavedCompareSummary)
        private val btnViewSavedCompareDetail: Button = itemView.findViewById(R.id.btnViewSavedCompareDetail)

        fun bind(
            item: SavedCompareUi,
            onDeleteClick: (SavedCompareUi) -> Unit,
            onViewDetailClick: (SavedCompareUi) -> Unit
        ) {
            tvSavedCompareCategory.text = item.category
            tvSavedCompareDate.text = item.savedDateText
            tvSavedCompareAcademies.text = item.academiesTitle
            tvSavedCompareSummary.text = item.summaryText

            btnDeleteSavedCompare.setOnClickListener { onDeleteClick(item) }
            btnViewSavedCompareDetail.setOnClickListener { onViewDetailClick(item) }
            itemView.setOnClickListener { onViewDetailClick(item) }
        }
    }
}