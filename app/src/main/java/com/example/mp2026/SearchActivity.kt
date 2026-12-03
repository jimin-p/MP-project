package com.example.mp2026

import android.app.Activity
import android.content.Context
import android.content.Intent
import android.graphics.Color
import android.graphics.drawable.GradientDrawable
import android.os.Bundle
import android.text.Editable
import android.text.TextWatcher
import android.view.Gravity
import android.view.View
import android.view.inputmethod.EditorInfo
import android.view.inputmethod.InputMethodManager
import android.widget.Button
import android.widget.EditText
import android.widget.ImageButton
import android.widget.LinearLayout
import android.widget.TextView
import androidx.core.content.ContextCompat
import androidx.lifecycle.ViewModelProvider
import androidx.recyclerview.widget.LinearLayoutManager
import androidx.recyclerview.widget.RecyclerView
import com.example.mp2026.data.AcademyViewModel
import com.example.mp2026.ui.AuthenticatedActivity
import org.json.JSONArray

class SearchActivity : AuthenticatedActivity() {

    companion object {
        const val EXTRA_INITIAL_KEYWORD = "initial_keyword"
        const val EXTRA_RESULT_KEYWORD = "result_keyword"
        const val EXTRA_RESULT_CATEGORY = "result_category"

        private const val PREFS_NAME = "classpot_search_history"
        private const val KEY_RECENT_QUERIES = "recent_queries"
        private const val MAX_RECENT_COUNT = 8
    }

    private lateinit var viewModel: AcademyViewModel
    private lateinit var etSearchKeyword: EditText
    private lateinit var btnClearSearchInput: ImageButton
    private lateinit var layoutSearchSuggestions: View
    private lateinit var layoutSearchResults: View
    private lateinit var layoutRecentChips: LinearLayout
    private lateinit var scrollRecentKeywords: View
    private lateinit var tvEmptyRecentKeywords: TextView
    private lateinit var layoutRecommendedChips: LinearLayout
    private lateinit var tvSearchResultCount: TextView
    private lateinit var rvSearchResults: RecyclerView
    private lateinit var tvSearchEmpty: TextView
    private lateinit var resultAdapter: AcademyAdapter

    private var allAcademies: List<Academy> = emptyList()
    private val recentQueries = mutableListOf<String>()

    private val recommendedKeywords = listOf(
        "입시교육", "어학", "자격증", "예체능", "원데이클래스",
        "수학", "영어", "상도동", "내신", "코딩"
    )

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        setContentView(R.layout.activity_search)

        viewModel = ViewModelProvider(this)[AcademyViewModel::class.java]

        etSearchKeyword = findViewById(R.id.etSearchKeyword)
        btnClearSearchInput = findViewById(R.id.btnClearSearchInput)
        layoutSearchSuggestions = findViewById(R.id.layoutSearchSuggestions)
        layoutSearchResults = findViewById(R.id.layoutSearchResults)
        layoutRecentChips = findViewById(R.id.layoutRecentChips)
        scrollRecentKeywords = findViewById(R.id.scrollRecentKeywords)
        tvEmptyRecentKeywords = findViewById(R.id.tvEmptyRecentKeywords)
        layoutRecommendedChips = findViewById(R.id.layoutRecommendedChips)
        tvSearchResultCount = findViewById(R.id.tvSearchResultCount)
        tvSearchEmpty = findViewById(R.id.tvSearchEmpty)

        findViewById<ImageButton>(R.id.btnBackFromSearch).setOnClickListener {
            finish()
        }

        findViewById<Button>(R.id.btnApplySearch).setOnClickListener {
            applyKeywordAndReturn(etSearchKeyword.text.toString().trim())
        }

        findViewById<View>(R.id.btnClearAllRecent).setOnClickListener {
            recentQueries.clear()
            saveRecentQueries()
            renderRecentChips()
        }

        btnClearSearchInput.setOnClickListener {
            etSearchKeyword.setText("")
        }

        resultAdapter = AcademyAdapter(emptyList()) { academy ->
            val query = etSearchKeyword.text.toString().trim()
            if (query.isNotEmpty()) addRecentQuery(query)
            AcademyDetailActivity.start(this, academy)
        }

        rvSearchResults = findViewById<RecyclerView>(R.id.rvSearchResults).apply {
            layoutManager = LinearLayoutManager(this@SearchActivity)
            adapter = resultAdapter
        }

        AcademyImageHelper.loadFromFirestore { success ->
            if (success) {
                resultAdapter.notifyDataSetChanged()
            }
        }

        etSearchKeyword.addTextChangedListener(object : TextWatcher {
            override fun beforeTextChanged(s: CharSequence?, start: Int, count: Int, after: Int) = Unit
            override fun onTextChanged(s: CharSequence?, start: Int, before: Int, count: Int) = Unit
            override fun afterTextChanged(s: Editable?) {
                val query = s?.toString().orEmpty()
                btnClearSearchInput.visibility = if (query.isNotEmpty()) View.VISIBLE else View.GONE
                updateSearchViewState(query.trim())
            }
        })

        etSearchKeyword.setOnEditorActionListener { _, actionId, _ ->
            if (actionId == EditorInfo.IME_ACTION_SEARCH || actionId == EditorInfo.IME_ACTION_DONE) {
                applyKeywordAndReturn(etSearchKeyword.text.toString().trim())
                true
            } else {
                false
            }
        }

        loadRecentQueries()
        renderRecentChips()
        layoutRecommendedChips.post { renderRecommendedChips() }

        val initialKeyword = intent.getStringExtra(EXTRA_INITIAL_KEYWORD).orEmpty()
        if (initialKeyword.isNotEmpty()) {
            etSearchKeyword.setText(initialKeyword)
            etSearchKeyword.setSelection(initialKeyword.length)
        }
        updateSearchViewState(etSearchKeyword.text.toString().trim())

        viewModel.state.observe(this) { state ->
            allAcademies = state.items
            updateSearchViewState(etSearchKeyword.text.toString().trim())
        }

        showKeyboardForSearch()
    }

    override fun onStart() {
        super.onStart()
        if (hasSession) viewModel.start()
    }

    override fun onStop() {
        viewModel.stop()
        super.onStop()
    }

    private fun updateSearchViewState(query: String) {
        if (query.isEmpty()) {
            layoutSearchSuggestions.visibility = View.VISIBLE
            layoutSearchResults.visibility = View.GONE
            return
        }

        layoutSearchSuggestions.visibility = View.GONE
        layoutSearchResults.visibility = View.VISIBLE

        val lower = query.lowercase()
        val matched = allAcademies.filter { academy ->
            academy.name.lowercase().contains(lower) ||
                    academy.category.lowercase().contains(lower) ||
                    academy.address.lowercase().contains(lower) ||
                    academy.curriculum.lowercase().contains(lower)
        }

        tvSearchResultCount.text = "검색 결과 ${matched.size}곳"
        resultAdapter.updateList(matched)

        if (matched.isEmpty()) {
            rvSearchResults.visibility = View.GONE
            tvSearchEmpty.visibility = View.VISIBLE
        } else {
            rvSearchResults.visibility = View.VISIBLE
            tvSearchEmpty.visibility = View.GONE
        }
    }

    private fun applyKeywordAndReturn(query: String) {
        if (query.isNotEmpty()) {
            addRecentQuery(query)
        }
        val matchedCategory = when (query) {
            "입시교육", "어학", "자격증", "예체능", "원데이클래스" -> query
            else -> null
        }
        val data = Intent().apply {
            putExtra(EXTRA_RESULT_KEYWORD, query)
            if (matchedCategory != null) {
                putExtra(EXTRA_RESULT_CATEGORY, matchedCategory)
            }
        }
        setResult(Activity.RESULT_OK, data)
        finish()
    }

    private fun renderRecentChips() {
        layoutRecentChips.removeAllViews()
        if (recentQueries.isEmpty()) {
            scrollRecentKeywords.visibility = View.GONE
            tvEmptyRecentKeywords.visibility = View.VISIBLE
            return
        }

        scrollRecentKeywords.visibility = View.VISIBLE
        tvEmptyRecentKeywords.visibility = View.GONE

        recentQueries.forEach { keyword ->
            val chip = LinearLayout(this).apply {
                orientation = LinearLayout.HORIZONTAL
                gravity = Gravity.CENTER_VERTICAL
                background = GradientDrawable().apply {
                    cornerRadius = dpToPx(18).toFloat()
                    setColor(Color.parseColor("#F2F5F3"))
                }
                setPadding(dpToPx(12), dpToPx(6), dpToPx(8), dpToPx(6))
                val lp = LinearLayout.LayoutParams(
                    LinearLayout.LayoutParams.WRAP_CONTENT,
                    LinearLayout.LayoutParams.WRAP_CONTENT
                ).apply {
                    marginEnd = dpToPx(8)
                }
                layoutParams = lp
            }

            val tvText = TextView(this).apply {
                text = keyword
                setTextColor(Color.parseColor("#1B1B1B"))
                textSize = 13f
                setOnClickListener {
                    etSearchKeyword.setText(keyword)
                    etSearchKeyword.setSelection(keyword.length)
                    applyKeywordAndReturn(keyword)
                }
            }

            val tvDelete = TextView(this).apply {
                text = " ×"
                setTextColor(Color.parseColor("#777777"))
                textSize = 14f
                setPadding(dpToPx(4), 0, dpToPx(2), 0)
                setOnClickListener {
                    recentQueries.remove(keyword)
                    saveRecentQueries()
                    renderRecentChips()
                }
            }

            chip.addView(tvText)
            chip.addView(tvDelete)
            layoutRecentChips.addView(chip)
        }
    }

    private fun renderRecommendedChips() {
        layoutRecommendedChips.removeAllViews()
        val availableWidth = layoutRecommendedChips.width.takeIf { it > 0 }
            ?: (resources.displayMetrics.widthPixels - dpToPx(64)).coerceAtLeast(dpToPx(200))
        val gap = dpToPx(8)

        fun newRow(isFirst: Boolean): LinearLayout = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
            layoutParams = LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT,
                LinearLayout.LayoutParams.WRAP_CONTENT
            ).apply {
                if (!isFirst) topMargin = gap
            }
        }

        var currentRow = newRow(true)
        var usedWidth = 0
        layoutRecommendedChips.addView(currentRow)

        recommendedKeywords.forEach { tag ->
            val badge = TextView(this).apply {
                text = "#$tag"
                setTextColor(Color.parseColor("#2E7D32"))
                textSize = 13f
                maxLines = 1
                setTypeface(typeface, android.graphics.Typeface.BOLD)
                background = GradientDrawable().apply {
                    cornerRadius = dpToPx(16).toFloat()
                    setColor(Color.parseColor("#E8F5E9"))
                }
                setPadding(dpToPx(12), dpToPx(7), dpToPx(12), dpToPx(7))
                setOnClickListener {
                    etSearchKeyword.setText(tag)
                    etSearchKeyword.setSelection(tag.length)
                    applyKeywordAndReturn(tag)
                }
            }

            badge.measure(
                View.MeasureSpec.makeMeasureSpec(availableWidth, View.MeasureSpec.AT_MOST),
                View.MeasureSpec.makeMeasureSpec(0, View.MeasureSpec.UNSPECIFIED)
            )
            val badgeWidth = badge.measuredWidth
            val neededWidth = if (currentRow.childCount == 0) badgeWidth else usedWidth + gap + badgeWidth

            if (currentRow.childCount > 0 && neededWidth > availableWidth) {
                currentRow = newRow(false)
                layoutRecommendedChips.addView(currentRow)
                usedWidth = 0
            }

            val lp = LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.WRAP_CONTENT,
                LinearLayout.LayoutParams.WRAP_CONTENT
            ).apply {
                if (currentRow.childCount > 0) marginStart = gap
            }
            badge.layoutParams = lp
            currentRow.addView(badge)
            usedWidth = if (usedWidth == 0) badgeWidth else usedWidth + gap + badgeWidth
        }
    }

    private fun addRecentQuery(query: String) {
        recentQueries.remove(query)
        recentQueries.add(0, query)
        if (recentQueries.size > MAX_RECENT_COUNT) {
            recentQueries.subList(MAX_RECENT_COUNT, recentQueries.size).clear()
        }
        saveRecentQueries()
        renderRecentChips()
    }

    private fun loadRecentQueries() {
        recentQueries.clear()
        val raw = getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
            .getString(KEY_RECENT_QUERIES, null) ?: return
        runCatching {
            val arr = JSONArray(raw)
            for (i in 0 until arr.length()) {
                val item = arr.optString(i).trim()
                if (item.isNotEmpty() && !recentQueries.contains(item)) {
                    recentQueries.add(item)
                }
            }
        }
    }

    private fun saveRecentQueries() {
        val arr = JSONArray()
        recentQueries.forEach { arr.put(it) }
        getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
            .edit()
            .putString(KEY_RECENT_QUERIES, arr.toString())
            .apply()
    }

    private fun showKeyboardForSearch() {
        etSearchKeyword.requestFocus()
        etSearchKeyword.postDelayed({
            val imm = ContextCompat.getSystemService(this, InputMethodManager::class.java)
            imm?.showSoftInput(etSearchKeyword, InputMethodManager.SHOW_IMPLICIT)
        }, 120)
    }

    private fun dpToPx(dp: Int): Int = (dp * resources.displayMetrics.density).toInt()
}