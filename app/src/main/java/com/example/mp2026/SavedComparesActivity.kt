package com.example.mp2026

import android.os.Bundle
import android.view.LayoutInflater
import android.view.View
import android.view.ViewGroup
import android.widget.Button
import android.widget.ImageButton
import android.widget.TextView
import android.widget.Toast
import com.example.mp2026.ui.AuthenticatedActivity
import androidx.recyclerview.widget.LinearLayoutManager
import androidx.recyclerview.widget.RecyclerView
import com.google.firebase.auth.FirebaseAuth
import com.google.firebase.firestore.FirebaseFirestore
import com.google.firebase.firestore.ListenerRegistration
import java.text.SimpleDateFormat
import java.util.Locale

data class SavedCompareUi(
    val id: String,
    val academyIds: List<String>,
    val category: String,
    val savedDateText: String,
    val academiesTitle: String,
    val summaryText: String
)

class SavedComparesActivity : AuthenticatedActivity() {

    private val db: FirebaseFirestore by lazy { FirebaseFirestore.getInstance() }
    private val auth: FirebaseAuth by lazy { FirebaseAuth.getInstance() }
    private var comparesListener: ListenerRegistration? = null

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
            onViewDetailClick = { item -> openCompareDetail(item) }
        )

        rvSavedCompares = findViewById<RecyclerView>(R.id.rvSavedCompares).apply {
            layoutManager = LinearLayoutManager(this@SavedComparesActivity)
            adapter = this@SavedComparesActivity.adapter
        }

        findViewById<View>(R.id.startComparison).setOnClickListener { AiCompareActivity.start(this) }
    }

    override fun onStart() {
        super.onStart()
        observeSavedCompares()
    }

    override fun onStop() {
        comparesListener?.remove()
        comparesListener = null
        super.onStop()
    }

    private fun observeSavedCompares() {
        comparesListener?.remove()
        val uid = auth.currentUser?.uid
        if (uid == null) {
            savedCompares.clear()
            renderSavedComparesUi()
            return
        }

        comparesListener = db.collection("users")
            .document(uid)
            .collection("saved_compares")
            .addSnapshotListener { snapshot, error ->
                if (error != null || snapshot == null) {
                    Toast.makeText(this, "비교 내역을 불러오지 못했어요.", Toast.LENGTH_SHORT).show()
                    return@addSnapshotListener
                }

                val newestFirst = snapshot.documents.sortedByDescending {
                    it.getTimestamp("createdAt")?.seconds ?: Long.MAX_VALUE
                }

                val list = newestFirst.map { doc ->
                    val leftId = (doc.getString("leftAcademyId") ?: "").trim()
                    val rightId = (doc.getString("rightAcademyId") ?: "").trim()
                    val leftName = (doc.getString("leftAcademyName") ?: "학원 1").trim()
                    val rightName = (doc.getString("rightAcademyName") ?: "학원 2").trim()
                    val title = (doc.getString("academiesTitle") ?: "").trim()
                        .ifEmpty { "$leftName vs $rightName" }
                    val summary = (doc.getString("summaryText") ?: "AI 비교 리포트").trim()
                    val category = (doc.getString("category") ?: "AI 비교").trim().ifEmpty { "AI 비교" }
                    val dateText = doc.getTimestamp("createdAt")?.toDate()?.let {
                        SimpleDateFormat("yyyy.MM.dd HH:mm", Locale.KOREA).format(it)
                    } ?: "저장됨"

                    val savedIds = (doc.get("academyIds") as? List<*>)
                        ?.filterIsInstance<String>()
                        .orEmpty()
                    val academyIds = savedIds.ifEmpty { listOf(leftId, rightId) }
                        .filter { it.isNotBlank() }

                    SavedCompareUi(
                        id = doc.id,
                        academyIds = academyIds,
                        category = category,
                        savedDateText = dateText,
                        academiesTitle = title,
                        summaryText = summary
                    )
                }

                savedCompares.clear()
                savedCompares.addAll(list)
                renderSavedComparesUi()
            }
    }

    private fun openCompareDetail(item: SavedCompareUi) {
        if (item.academyIds.size < 2) {
            Toast.makeText(this, "비교할 학원 정보가 없어 리포트를 열 수 없습니다.", Toast.LENGTH_SHORT).show()
            return
        }

        AiCompareActivity.start(this, item.academyIds, item.id)
    }

    private fun deleteCompare(id: String) {
        val uid = auth.currentUser?.uid ?: return
        db.collection("users")
            .document(uid)
            .collection("saved_compares")
            .document(id)
            .delete()
            .addOnSuccessListener {
                Toast.makeText(this, "비교 내역을 삭제했습니다.", Toast.LENGTH_SHORT).show()
            }
            .addOnFailureListener {
                Toast.makeText(this, "삭제에 실패했습니다.", Toast.LENGTH_SHORT).show()
            }
    }

    private fun renderSavedComparesUi() {
        val count = savedCompares.size
        tvSavedCompareCount.visibility = if (count > 0) View.VISIBLE else View.GONE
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