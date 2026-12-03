package com.example.mp2026

import android.content.res.ColorStateList
import android.graphics.Color
import android.os.Bundle
import android.widget.Button
import android.widget.ImageButton
import android.widget.TextView
import androidx.lifecycle.ViewModelProvider
import androidx.recyclerview.widget.LinearLayoutManager
import androidx.recyclerview.widget.RecyclerView
import com.example.mp2026.data.AcademyViewModel
import com.example.mp2026.ui.AuthenticatedActivity

class AcademyListActivity : AuthenticatedActivity() {
    private lateinit var viewModel: AcademyViewModel
    private lateinit var academyAdapter: AcademyAdapter

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        setContentView(R.layout.activity_academy_list)

        findViewById<ImageButton>(R.id.btnBackAcademyList).setOnClickListener {
            finish()
        }

        viewModel = ViewModelProvider(this)[AcademyViewModel::class.java]
        academyAdapter = AcademyAdapter(emptyList()) { academy ->
            AcademyDetailActivity.start(this@AcademyListActivity, academy)
        }
        findViewById<RecyclerView>(R.id.rvAcademyList).apply {
            layoutManager = LinearLayoutManager(this@AcademyListActivity)
            adapter = academyAdapter
        }

        AcademyImageHelper.loadFromFirestore { success ->
            if (success) {
                academyAdapter.notifyDataSetChanged()
            }
        }

        val count = findViewById<TextView>(R.id.tvAcademyCount)
        count.setOnClickListener { if (hasSession) viewModel.retry() }

        val categories = mapOf(
            R.id.btnCatAll to "전체",
            R.id.btnCatEdu to "입시교육",
            R.id.btnCatLang to "어학",
            R.id.btnCatCert to "자격증",
            R.id.btnCatArt to "예체능",
            R.id.btnCatOneday to "원데이클래스"
        )

        categories.forEach { (id, category) ->
            findViewById<Button>(id).setOnClickListener {
                viewModel.updateSearch(viewModel.search.copy(category = category))
            }
        }

        viewModel.state.observe(this) { state ->
            academyAdapter.updateList(state.items)
            count.text = when {
                state.error != null -> "${state.error}\n눌러서 다시 시도"
                state.loading -> "학원 정보를 불러오는 중…"
                else -> "우리 동네 학원 ${state.items.size}" + if (state.fromCache) " · 캐시" else ""
            }
            categories.forEach { (id, category) ->
                val selected = state.search.category == category
                findViewById<Button>(id).apply {
                    isSelected = selected
                    backgroundTintList = ColorStateList.valueOf(
                        if (selected) Color.rgb(46, 125, 50) else Color.rgb(241, 243, 242)
                    )
                    setTextColor(if (selected) Color.WHITE else Color.rgb(51, 51, 51))
                }
            }
        }
    }

    override fun onStart() {
        super.onStart()
        if (hasSession) viewModel.start()
    }

    override fun onResume() {
        super.onResume()
        if (hasSession) academyAdapter.refreshRatings()
    }

    override fun onStop() {
        viewModel.stop()
        super.onStop()
    }
}
