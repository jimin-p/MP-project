package com.example.mp2026

import android.content.Intent
import android.os.Bundle
import com.google.android.material.button.MaterialButton
import androidx.appcompat.app.AlertDialog
import android.graphics.drawable.ColorDrawable
import android.graphics.drawable.GradientDrawable
import android.widget.LinearLayout
import android.view.Gravity
import android.graphics.Color
import android.content.res.ColorStateList
import android.view.LayoutInflater
import android.view.View
import android.view.ViewGroup
import android.widget.CheckBox
import android.widget.ImageButton
import android.widget.ImageView
import android.widget.TextView
import android.widget.Toast
import androidx.activity.OnBackPressedCallback
import androidx.appcompat.app.AppCompatActivity
import androidx.recyclerview.widget.LinearLayoutManager
import androidx.recyclerview.widget.RecyclerView
import com.example.mp2026.data.AcademyMapper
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
    val isSelected: Boolean = false,
    val category: String = ""
)

class FavoritesActivity : AppCompatActivity() {

    private val db: FirebaseFirestore by lazy { FirebaseFirestore.getInstance() }
    private val auth: FirebaseAuth by lazy { FirebaseAuth.getInstance() }

    private lateinit var tvFavoriteTotalCount: TextView
    private lateinit var tvSelectedCount: TextView
    private lateinit var btnDeleteSelectedFavorites: TextView
    private lateinit var rvFavoriteAcademies: RecyclerView
    private lateinit var tvEmptyFavorites: TextView
    private lateinit var adapter: FavoriteAcademyAdapter

    private val favorites = mutableListOf<FavoriteAcademyUi>()
    private val selectedIds = linkedSetOf<String>()
    private var favoritesListener: ListenerRegistration? = null
    private var isDeleteMode = false

    private val backCallback = object : OnBackPressedCallback(false) {
        override fun handleOnBackPressed() = setDeleteMode(false)
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        setContentView(R.layout.activity_favorites)

        findViewById<ImageButton?>(R.id.btnBackFavorites)?.setOnClickListener {
            if (isDeleteMode) setDeleteMode(false) else finish()
        }
        onBackPressedDispatcher.addCallback(this, backCallback)

        tvFavoriteTotalCount = findViewById(R.id.tvFavoriteTotalCount)
        tvSelectedCount = findViewById(R.id.tvSelectedCount)
        btnDeleteSelectedFavorites = findViewById(R.id.btnDeleteSelectedFavorites)
        tvEmptyFavorites = findViewById(R.id.tvEmptyFavorites)

        adapter = FavoriteAcademyAdapter(
            items = emptyList(),
            onItemClick = { item ->
                if (isDeleteMode) toggleSelection(item.id) else openAcademy(item.id)
            }
        )

        rvFavoriteAcademies = findViewById<RecyclerView>(R.id.rvFavoriteAcademies).apply {
            layoutManager = LinearLayoutManager(this@FavoritesActivity)
            adapter = this@FavoritesActivity.adapter
        }

        btnDeleteSelectedFavorites.setOnClickListener {
            when {
                !isDeleteMode -> setDeleteMode(true)
                selectedIds.isEmpty() -> setDeleteMode(false)
                else -> confirmDeleteSelected()
            }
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
            selectedIds.clear()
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
                        isSelected = selectedIds.contains(docId),
                        category = category
                    )
                }

                val validIds = loaded.map { it.id }.toSet()
                selectedIds.retainAll(validIds)

                favorites.clear()
                favorites.addAll(
                    loaded.map { it.copy(isSelected = selectedIds.contains(it.id)) }
                )
                renderFavoritesUi()
            }
    }

    private fun confirmDeleteSelected() {
        val targetIds = selectedIds.toList()
        if (targetIds.isEmpty()) return

        val uid = auth.currentUser?.uid
        if (uid == null) {
            Toast.makeText(this, "로그인 후 이용할 수 있습니다.", Toast.LENGTH_SHORT).show()
            return
        }

        val message = "선택한 클래스팟 ${targetIds.size}곳을 모두 삭제할까요?"
        showDeleteDialog(message) { deleteSelectedFavorites(uid, targetIds) }
    }

    private fun showDeleteDialog(message: String, onDelete: () -> Unit) {
        val dialog = AlertDialog.Builder(this).create()
        fun dp(value: Int) = (value * resources.displayMetrics.density).toInt()

        fun button(label: String, background: String, textColor: String, action: () -> Unit) =
            MaterialButton(this).apply {
                text = label
                textSize = 15f
                setTextColor(Color.parseColor(textColor))
                backgroundTintList = ColorStateList.valueOf(Color.parseColor(background))
                cornerRadius = dp(8)
                setOnClickListener {
                    dialog.dismiss()
                    action()
                }
            }

        val title = TextView(this).apply {
            text = message
            textSize = 17f
            setTextColor(Color.parseColor("#1B1B1B"))
            gravity = Gravity.CENTER
        }

        val buttons = LinearLayout(this).apply {
            addView(
                button("취소", "#F1F3F2", "#333333") {},
                LinearLayout.LayoutParams(0, dp(52), 1f).apply { marginEnd = dp(8) }
            )
            addView(
                button("삭제", "#2E7D32", "#FFFFFF", onDelete),
                LinearLayout.LayoutParams(0, dp(52), 1f)
            )
        }

        val content = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(dp(20), dp(28), dp(20), dp(20))
            background = GradientDrawable().apply {
                setColor(Color.WHITE)
                cornerRadius = dp(16).toFloat()
            }
            addView(title)
            addView(buttons, LinearLayout.LayoutParams(-1, -2).apply { topMargin = dp(24) })
        }

        dialog.setView(content)
        dialog.window?.setBackgroundDrawable(ColorDrawable(Color.TRANSPARENT))
        dialog.show()
    }

    private fun deleteSelectedFavorites(uid: String, idsToDelete: List<String>) {
        btnDeleteSelectedFavorites.isEnabled = false
        val favCol = db.collection("users").document(uid).collection("favorites")
        val deleteTasks = idsToDelete.map { id -> favCol.document(id).delete() }

        Tasks.whenAllComplete(deleteTasks)
            .addOnSuccessListener {
                selectedIds.removeAll(idsToDelete.toSet())
                setDeleteMode(false)
                Toast.makeText(this, "학원 ${idsToDelete.size}곳을 삭제했습니다.", Toast.LENGTH_SHORT).show()
                renderFavoritesUi()
            }
            .addOnFailureListener {
                Toast.makeText(this, "삭제 중 오류가 발생했습니다.", Toast.LENGTH_SHORT).show()
                renderFavoritesUi()
            }
    }

    private fun openAcademy(academyId: String) {
        db.collection("academies").document(academyId).get()
            .addOnSuccessListener { doc ->
                val data = doc.data
                if (data == null) {
                    showOpenError()
                    return@addOnSuccessListener
                }
                runCatching { AcademyMapper.fromFields(doc.id, data) }
                    .onSuccess { AcademyDetailActivity.start(this, it) }
                    .onFailure { showOpenError() }
            }
            .addOnFailureListener { showOpenError() }
    }

    private fun showOpenError() {
        Toast.makeText(this, "학원 정보를 불러오지 못했습니다.", Toast.LENGTH_SHORT).show()
    }

    private fun setDeleteMode(enabled: Boolean) {
        isDeleteMode = enabled
        backCallback.isEnabled = enabled
        if (!enabled) {
            selectedIds.clear()
            favorites.indices.forEach { favorites[it] = favorites[it].copy(isSelected = false) }
        }
        renderFavoritesUi()
    }

    private fun toggleSelection(targetId: String) {
        val index = favorites.indexOfFirst { it.id == targetId }
        if (index == -1) return

        if (!selectedIds.remove(targetId)) selectedIds.add(targetId)
        favorites[index] = favorites[index].copy(isSelected = targetId in selectedIds)
        renderFavoritesUi()
    }

    private fun renderFavoritesUi() {
        val total = favorites.size
        val selected = selectedIds.size

        tvFavoriteTotalCount.text = "전체 $total"
        tvSelectedCount.text = "${selected}개 선택됨"
        tvSelectedCount.visibility = if (isDeleteMode) View.VISIBLE else View.GONE

        btnDeleteSelectedFavorites.text = if (selected > 0) "전체삭제" else "삭제"
        btnDeleteSelectedFavorites.setTextColor(
            Color.parseColor(if (selected > 0) "#C62828" else "#9E9E9E")
        )
        btnDeleteSelectedFavorites.isEnabled = total > 0

        if (total == 0) {
            rvFavoriteAcademies.visibility = View.GONE
            tvEmptyFavorites.visibility = View.VISIBLE
        } else {
            rvFavoriteAcademies.visibility = View.VISIBLE
            tvEmptyFavorites.visibility = View.GONE
        }

        adapter.submitList(favorites.toList(), isDeleteMode)
    }
}

private class FavoriteAcademyAdapter(
    private var items: List<FavoriteAcademyUi>,
    private val onItemClick: (FavoriteAcademyUi) -> Unit
) : RecyclerView.Adapter<FavoriteAcademyAdapter.FavoriteViewHolder>() {

    private var showCheckBox = false

    fun submitList(newItems: List<FavoriteAcademyUi>, deleteMode: Boolean) {
        items = newItems
        showCheckBox = deleteMode
        notifyDataSetChanged()
    }

    override fun onCreateViewHolder(parent: ViewGroup, viewType: Int): FavoriteViewHolder {
        val view = LayoutInflater.from(parent.context)
            .inflate(R.layout.item_favorite_academy, parent, false)
        return FavoriteViewHolder(view)
    }

    override fun onBindViewHolder(holder: FavoriteViewHolder, position: Int) {
        holder.bind(items[position], showCheckBox, onItemClick)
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

        fun bind(item: FavoriteAcademyUi, showCheckBox: Boolean, onItemClick: (FavoriteAcademyUi) -> Unit) {
            cbSelectFavorite.visibility = if (showCheckBox) View.VISIBLE else View.GONE
            cbSelectFavorite.isChecked = item.isSelected
            tvFavCategoryTarget.text = item.categoryTarget
            tvFavAcademyName.text = item.name
            tvFavRatingDistance.text = "★ ${String.format(Locale.KOREA, "%.1f", item.rating)} (${item.reviewCount}) · ${item.distanceText}"
            tvFavTuition.text = item.tuitionText
            tvFavSchedule.text = item.scheduleText

            AcademyImageHelper.loadAcademyImage(
                imageView = ivFavThumbnail,
                rawImageUrl = item.imageUrl,
                academyId = item.id,
                academyName = item.name,
                category = item.category
            )

            itemView.setOnClickListener { onItemClick(item) }
        }
    }
}