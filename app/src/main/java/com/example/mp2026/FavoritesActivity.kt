package com.example.mp2026

import android.content.Intent
import android.os.Bundle
import android.view.LayoutInflater
import android.view.View
import android.view.ViewGroup
import android.widget.Button
import android.widget.CheckBox
import android.widget.ImageButton
import android.widget.ImageView
import android.widget.TextView
import android.widget.Toast
import androidx.appcompat.app.AlertDialog
import androidx.appcompat.app.AppCompatActivity
import androidx.recyclerview.widget.LinearLayoutManager
import androidx.recyclerview.widget.RecyclerView
import com.bumptech.glide.Glide
import com.google.android.gms.tasks.Tasks
import com.google.firebase.auth.FirebaseAuth
import com.google.firebase.firestore.FirebaseFirestore
import com.google.firebase.firestore.ListenerRegistration
import java.text.NumberFormat
import java.util.Locale

data class FavoriteAcademyUi(
    val id: String,
    val categoryTarget: String,
    val name: String,
    val rating: Double,
    val reviewCount: Int,
    val distanceText: String,
    val tuitionText: String,
    val scheduleText: String,
    val imageUrl: String? = null,
    val isSelectedForCompare: Boolean = false
)

class FavoritesActivity : AppCompatActivity() {

    private val db: FirebaseFirestore by lazy { FirebaseFirestore.getInstance() }
    private val auth: FirebaseAuth by lazy { FirebaseAuth.getInstance() }

    private lateinit var tvFavoriteTotalCount: TextView
    private lateinit var tvSelectedCount: TextView
    private lateinit var btnDeleteSelectedFavorites: TextView
    private lateinit var tvAiBannerGuide: TextView
    private lateinit var rvFavoriteAcademies: RecyclerView
    private lateinit var tvEmptyFavorites: TextView
    private lateinit var btnAiCompare: Button
    private lateinit var adapter: FavoriteAcademyAdapter

    private val favorites = mutableListOf<FavoriteAcademyUi>()
    private val selectedCompareIds = linkedSetOf<String>()
    private var favoritesListener: ListenerRegistration? = null

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        setContentView(R.layout.activity_favorites)

        findViewById<ImageButton?>(R.id.btnBackFavorites)?.setOnClickListener {
            finish()
        }

        tvFavoriteTotalCount = findViewById(R.id.tvFavoriteTotalCount)
        tvSelectedCount = findViewById(R.id.tvSelectedCount)
        btnDeleteSelectedFavorites = findViewById(R.id.btnDeleteSelectedFavorites)
        tvAiBannerGuide = findViewById(R.id.tvAiBannerGuide)
        tvEmptyFavorites = findViewById(R.id.tvEmptyFavorites)
        btnAiCompare = findViewById(R.id.btnAiCompare)

        adapter = FavoriteAcademyAdapter(
            items = emptyList(),
            onItemClick = { item -> toggleCompareSelection(item.id) }
        )

        rvFavoriteAcademies = findViewById<RecyclerView>(R.id.rvFavoriteAcademies).apply {
            layoutManager = LinearLayoutManager(this@FavoritesActivity)
            adapter = this@FavoritesActivity.adapter
        }

        btnDeleteSelectedFavorites.setOnClickListener {
            confirmDeleteSelected()
        }

        btnAiCompare.setOnClickListener {
            val selectedItems = favorites.filter { selectedCompareIds.contains(it.id) }
            if (selectedItems.size != 2) {
                Toast.makeText(this, "비교할 학원 2개를 선택해 주세요.", Toast.LENGTH_SHORT).show()
                return@setOnClickListener
            }

            val intent = Intent(this, AiCompareActivity::class.java).apply {
                putExtra("compare_academy_1_id", selectedItems[0].id)
                putExtra("compare_academy_1_name", selectedItems[0].name)
                putExtra("compare_academy_2_id", selectedItems[1].id)
                putExtra("compare_academy_2_name", selectedItems[1].name)
            }
            startActivity(intent)
        }

        renderFavoritesUi()
    }

    override fun onStart() {
        super.onStart()
        observeFavorites()
    }

    override fun onStop() {
        favoritesListener?.remove()
        favoritesListener = null
        super.onStop()
    }

    private fun observeFavorites() {
        favoritesListener?.remove()
        val uid = auth.currentUser?.uid
        if (uid == null) {
            favorites.clear()
            selectedCompareIds.clear()
            tvEmptyFavorites.text = "로그인 후 찜한 학원을 확인할 수 있습니다."
            renderFavoritesUi()
            return
        }

        tvEmptyFavorites.text = "아직 찜한 학원이 없습니다.\n학원 화면에서 별을 눌러 찜해 보세요."
        favoritesListener = db.collection("users")
            .document(uid)
            .collection("favorites")
            .addSnapshotListener { snapshot, error ->
                if (error != null || snapshot == null) {
                    renderFavoritesUi()
                    return@addSnapshotListener
                }

                val loaded = snapshot.documents.mapNotNull { doc ->
                    val name = (doc.getString("name") ?: "").trim()
                    if (name.isEmpty()) return@mapNotNull null

                    val category = (doc.getString("category") ?: "학원").trim().ifEmpty { "학원" }
                    val curriculum = (doc.getString("curriculum") ?: "").trim()
                    val categoryTarget = if (curriculum.isNotEmpty()) {
                        "$category · $curriculum"
                    } else {
                        category
                    }

                    val address = (doc.getString("address") ?: "위치 정보 없음").trim().ifEmpty { "위치 정보 없음" }
                    val priceField = (doc.getString("price") ?: "").trim()
                    val tuitionNum = (doc.getLong("tuition") ?: -1L).toInt()
                    val tuitionText = when {
                        priceField.isNotEmpty() -> priceField
                        tuitionNum > 0 -> "월 ${NumberFormat.getNumberInstance(Locale.KOREA).format(tuitionNum)}원"
                        else -> "수강료 문의"
                    }

                    val rating = doc.getDouble("rating") ?: 0.0
                    val reviewCount = (doc.getLong("reviewCount") ?: 0L).toInt()
                    val imageUrl = (doc.getString("image") ?: "").trim().ifEmpty { null }
                    val docId = doc.id

                    FavoriteAcademyUi(
                        id = docId,
                        categoryTarget = categoryTarget,
                        name = name,
                        rating = rating,
                        reviewCount = reviewCount,
                        distanceText = address,
                        tuitionText = tuitionText,
                        scheduleText = "찜한 학원",
                        imageUrl = imageUrl,
                        isSelectedForCompare = selectedCompareIds.contains(docId)
                    )
                }

                val validIds = loaded.map { it.id }.toSet()
                selectedCompareIds.retainAll(validIds)

                favorites.clear()
                favorites.addAll(
                    loaded.map { it.copy(isSelectedForCompare = selectedCompareIds.contains(it.id)) }
                )
                renderFavoritesUi()
            }
    }

    private fun confirmDeleteSelected() {
        val targetIds = selectedCompareIds.toList()
        if (targetIds.isEmpty()) {
            Toast.makeText(this, "삭제할 학원을 선택해 주세요.", Toast.LENGTH_SHORT).show()
            return
        }

        val uid = auth.currentUser?.uid
        if (uid == null) {
            Toast.makeText(this, "로그인 후 이용할 수 있습니다.", Toast.LENGTH_SHORT).show()
            return
        }

        AlertDialog.Builder(this)
            .setMessage("선택한 학원 ${targetIds.size}곳을 찜 목록에서 삭제할까요?")
            .setPositiveButton("삭제") { _, _ ->
                deleteSelectedFavorites(uid, targetIds)
            }
            .setNegativeButton("취소", null)
            .show()
    }

    private fun deleteSelectedFavorites(uid: String, idsToDelete: List<String>) {
        btnDeleteSelectedFavorites.isEnabled = false
        val favCol = db.collection("users").document(uid).collection("favorites")
        val deleteTasks = idsToDelete.map { id -> favCol.document(id).delete() }

        Tasks.whenAllComplete(deleteTasks)
            .addOnSuccessListener {
                selectedCompareIds.removeAll(idsToDelete.toSet())
                Toast.makeText(this, "선택한 학원을 삭제했습니다.", Toast.LENGTH_SHORT).show()
                renderFavoritesUi()
            }
            .addOnFailureListener {
                Toast.makeText(this, "삭제 중 오류가 발생했습니다.", Toast.LENGTH_SHORT).show()
                renderFavoritesUi()
            }
    }

    fun toggleCompareSelection(targetId: String) {
        val index = favorites.indexOfFirst { it.id == targetId }
        if (index == -1) return

        val current = favorites[index]
        if (current.isSelectedForCompare) {
            selectedCompareIds.remove(targetId)
            favorites[index] = current.copy(isSelectedForCompare = false)
            renderFavoritesUi()
            return
        }

        if (selectedCompareIds.size >= 2) {
            tvAiBannerGuide.text = "비교할 학원을 바꾸려면 선택을 먼저 해제해 주세요."
            return
        }

        selectedCompareIds.add(targetId)
        favorites[index] = current.copy(isSelectedForCompare = true)
        renderFavoritesUi()
    }

    private fun renderFavoritesUi() {
        val total = favorites.size
        val selected = favorites.count { it.isSelectedForCompare }

        tvFavoriteTotalCount.text = "전체 $total"
        tvSelectedCount.text = "${selected}개 선택됨"

        btnDeleteSelectedFavorites.isEnabled = selected > 0
        btnDeleteSelectedFavorites.alpha = if (selected > 0) 1.0f else 0.4f

        btnAiCompare.text = "2개 학원 AI 비교하기 ($selected/2)"
        btnAiCompare.isEnabled = selected == 2
        btnAiCompare.alpha = if (selected == 2) 1.0f else 0.5f

        tvAiBannerGuide.text = when (selected) {
            2 -> "학원 2개가 선택되었습니다. AI 비교 리포트를 생성할 수 있어요."
            1 -> "AI 비교 리포트 생성까지 1개 더 선택해 주세요."
            else -> "학원을 2개 선택하면 AI 비교 리포트가 생성됩니다."
        }

        if (total == 0) {
            rvFavoriteAcademies.visibility = View.GONE
            tvEmptyFavorites.visibility = View.VISIBLE
        } else {
            rvFavoriteAcademies.visibility = View.VISIBLE
            tvEmptyFavorites.visibility = View.GONE
        }

        adapter.submitList(favorites.toList())
    }
}

private class FavoriteAcademyAdapter(
    private var items: List<FavoriteAcademyUi>,
    private val onItemClick: (FavoriteAcademyUi) -> Unit
) : RecyclerView.Adapter<FavoriteAcademyAdapter.FavoriteViewHolder>() {

    fun submitList(newItems: List<FavoriteAcademyUi>) {
        items = newItems
        notifyDataSetChanged()
    }

    override fun onCreateViewHolder(parent: ViewGroup, viewType: Int): FavoriteViewHolder {
        val view = LayoutInflater.from(parent.context)
            .inflate(R.layout.item_favorite_academy, parent, false)
        return FavoriteViewHolder(view)
    }

    override fun onBindViewHolder(holder: FavoriteViewHolder, position: Int) {
        holder.bind(items[position], onItemClick)
    }

    override fun getItemCount(): Int = items.size

    class FavoriteViewHolder(itemView: View) : RecyclerView.ViewHolder(itemView) {
        private val cbSelectFavorite: CheckBox = itemView.findViewById(R.id.cbSelectFavorite)
        private val tvFavCategoryTarget: TextView = itemView.findViewById(R.id.tvFavCategoryTarget)
        private val tvFavAcademyName: TextView = itemView.findViewById(R.id.tvFavAcademyName)
        private val tvFavRatingDistance: TextView = itemView.findViewById(R.id.tvFavRatingDistance)
        private val tvFavTuition: TextView = itemView.findViewById(R.id.tvFavTuition)
        private val ivFavThumbnail: ImageView = itemView.findViewById(R.id.ivFavThumbnail)
        private val tvFavSchedule: TextView = itemView.findViewById(R.id.tvFavSchedule)

        fun bind(item: FavoriteAcademyUi, onItemClick: (FavoriteAcademyUi) -> Unit) {
            cbSelectFavorite.setOnCheckedChangeListener(null)
            cbSelectFavorite.isChecked = item.isSelectedForCompare
            tvFavCategoryTarget.text = item.categoryTarget
            tvFavAcademyName.text = item.name
            tvFavRatingDistance.text = "★ ${String.format(Locale.KOREA, "%.1f", item.rating)} (${item.reviewCount}) · ${item.distanceText}"
            tvFavTuition.text = item.tuitionText
            tvFavSchedule.text = item.scheduleText

            val url = item.imageUrl?.trim().orEmpty()
            if (url.startsWith("http://") || url.startsWith("https://")) {
                Glide.with(itemView.context)
                    .load(url)
                    .placeholder(R.drawable.ic_launcher_foreground)
                    .error(R.drawable.ic_launcher_foreground)
                    .centerCrop()
                    .into(ivFavThumbnail)
            } else {
                ivFavThumbnail.setImageResource(R.drawable.ic_launcher_foreground)
            }

            itemView.setOnClickListener { onItemClick(item) }
            cbSelectFavorite.setOnClickListener { onItemClick(item) }
        }
    }
}