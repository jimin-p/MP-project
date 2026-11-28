package com.example.mp2026

import android.os.Bundle
import android.view.LayoutInflater
import android.view.View
import android.view.ViewGroup
import android.widget.CheckBox
import android.widget.ImageButton
import android.widget.ImageView
import android.widget.TextView
import androidx.appcompat.app.AppCompatActivity
import androidx.recyclerview.widget.LinearLayoutManager
import androidx.recyclerview.widget.RecyclerView
import org.json.JSONArray
import java.io.IOException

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

    private lateinit var tvFavoriteTotalCount: TextView
    private lateinit var tvSelectedCount: TextView
    private lateinit var tvAiBannerGuide: TextView
    private lateinit var rvFavoriteAcademies: RecyclerView
    private lateinit var tvEmptyFavorites: TextView
    private lateinit var adapter: FavoriteAcademyAdapter

    private val favorites = mutableListOf<FavoriteAcademyUi>()

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        setContentView(R.layout.activity_favorites)

        findViewById<ImageButton?>(R.id.btnBackFavorites)?.setOnClickListener {
            finish()
        }

        tvFavoriteTotalCount = findViewById(R.id.tvFavoriteTotalCount)
        tvSelectedCount = findViewById(R.id.tvSelectedCount)
        tvAiBannerGuide = findViewById(R.id.tvAiBannerGuide)
        tvEmptyFavorites = findViewById(R.id.tvEmptyFavorites)

        adapter = FavoriteAcademyAdapter(
            items = emptyList(),
            onItemClick = { item -> toggleCompareSelection(item.id) }
        )

        rvFavoriteAcademies = findViewById<RecyclerView>(R.id.rvFavoriteAcademies).apply {
            layoutManager = LinearLayoutManager(this@FavoritesActivity)
            adapter = this@FavoritesActivity.adapter
        }

        favorites.clear()
        favorites.addAll(loadInitialFavoritesFromJsonOrFallback())
        renderFavoritesUi()
    }

    private fun loadInitialFavoritesFromJsonOrFallback(): List<FavoriteAcademyUi> {
        val rawJson = readAcademiesJsonFromAssets()
        val parsed = if (rawJson != null) parseAcademiesJson(rawJson) else emptyList()

        if (parsed.isNotEmpty()) {
            // 찜 화면 초기 검증용으로 상위 항목을 가져오고 앞 2개를 기본 선택 상태로 둡니다.
            return parsed.take(3).mapIndexed { index, item ->
                item.copy(isSelectedForCompare = index < 2)
            }
        }

        return listOf(
            FavoriteAcademyUi(
                id = "academy_0",
                categoryTarget = "입시교육 · 체육대학 입시 실기 및 체형 관리",
                name = "파이널체대입시 서초캠퍼스",
                rating = 4.8,
                reviewCount = 0,
                distanceText = "서울 동작구 동작대로27가길 44 지하층",
                tuitionText = "월 300,000원",
                scheduleText = "상담 문의",
                imageUrl = "https://picsum.photos/seed/edu1/400/300",
                isSelectedForCompare = true
            ),
            FavoriteAcademyUi(
                id = "academy_1",
                categoryTarget = "입시교육 · 중고등 내신 대비 및 수능 국영수",
                name = "맥스터디학원",
                rating = 4.6,
                reviewCount = 0,
                distanceText = "서울 동작구 만양로 16 3층",
                tuitionText = "월 250,000원",
                scheduleText = "상담 문의",
                imageUrl = "https://picsum.photos/seed/edu2/400/300",
                isSelectedForCompare = true
            )
        )
    }

    private fun readAcademiesJsonFromAssets(): String? {
        return try {
            assets.open("academies.json").bufferedReader(Charsets.UTF_8).use { it.readText() }
        } catch (_: IOException) {
            null
        }
    }

    private fun parseAcademiesJson(jsonText: String): List<FavoriteAcademyUi> {
        return try {
            val array = JSONArray(jsonText)
            buildList {
                for (i in 0 until array.length()) {
                    val obj = array.optJSONObject(i) ?: continue
                    val name = obj.optString("name").trim()
                    if (name.isEmpty()) continue

                    val category = obj.optString("category").trim().ifEmpty { "학원" }
                    val curriculum = obj.optString("curriculum").trim()
                    val categoryTarget = if (curriculum.isNotEmpty()) {
                        "$category · $curriculum"
                    } else {
                        category
                    }

                    val address = obj.optString("address").trim().ifEmpty { "위치 정보 없음" }
                    val priceLabel = obj.optString("가격").trim()
                    val tuitionNum = obj.optInt("tuition", -1)
                    val tuitionText = when {
                        priceLabel.isNotEmpty() -> priceLabel
                        tuitionNum >= 0 -> "월 ${String.format("%,d", tuitionNum)}원"
                        else -> "수강료 문의"
                    }

                    val rating = obj.optDouble("rating", 0.0)
                    val imageUrl = obj.optString("이미지").trim().ifEmpty { null }

                    add(
                        FavoriteAcademyUi(
                            id = "academy_$i",
                            categoryTarget = categoryTarget,
                            name = name,
                            rating = rating,
                            reviewCount = 0,
                            distanceText = address,
                            tuitionText = tuitionText,
                            scheduleText = "상세 확인",
                            imageUrl = imageUrl,
                            isSelectedForCompare = false
                        )
                    )
                }
            }
        } catch (_: Exception) {
            emptyList()
        }
    }

    fun toggleCompareSelection(targetId: String) {
        val index = favorites.indexOfFirst { it.id == targetId }
        if (index == -1) return

        val current = favorites[index]
        val currentSelectedCount = favorites.count { it.isSelectedForCompare }

        if (!current.isSelectedForCompare && currentSelectedCount >= 2) {
            tvAiBannerGuide.text = "비교할 학원을 바꾸려면 선택을 먼저 해제해 주세요."
            return
        }

        favorites[index] = current.copy(isSelectedForCompare = !current.isSelectedForCompare)
        renderFavoritesUi()
    }

    private fun renderFavoritesUi() {
        val total = favorites.size
        val selected = favorites.count { it.isSelectedForCompare }

        tvFavoriteTotalCount.text = "전체 $total"
        tvSelectedCount.text = "${selected}개 선택됨"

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
            cbSelectFavorite.isChecked = item.isSelectedForCompare
            tvFavCategoryTarget.text = item.categoryTarget
            tvFavAcademyName.text = item.name
            tvFavRatingDistance.text = "★ ${item.rating} (${item.reviewCount}) · ${item.distanceText}"
            tvFavTuition.text = item.tuitionText
            tvFavSchedule.text = item.scheduleText

            itemView.setOnClickListener { onItemClick(item) }
        }
    }
}