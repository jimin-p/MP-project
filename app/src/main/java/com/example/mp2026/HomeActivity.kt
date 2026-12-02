package com.example.mp2026

import android.Manifest
import android.animation.ValueAnimator
import android.content.Intent
import android.content.res.ColorStateList
import android.graphics.Color
import android.graphics.ColorMatrix
import android.graphics.ColorMatrixColorFilter
import android.os.Bundle
import android.text.InputType
import android.util.Log
import android.view.MotionEvent
import android.view.View
import android.view.ViewConfiguration
import android.view.animation.DecelerateInterpolator
import android.widget.Button
import android.widget.EditText
import android.widget.LinearLayout
import android.widget.TextView
import android.widget.Toast
import androidx.activity.result.contract.ActivityResultContracts
import androidx.appcompat.app.AlertDialog
import androidx.core.view.doOnLayout
import androidx.lifecycle.ViewModelProvider
import androidx.recyclerview.widget.LinearLayoutManager
import androidx.recyclerview.widget.RecyclerView
import com.example.mp2026.data.*
import com.example.mp2026.ui.AuthenticatedActivity
import org.osmdroid.config.Configuration
import org.osmdroid.tileprovider.tilesource.TileSourceFactory
import org.osmdroid.util.GeoPoint
import org.osmdroid.views.MapView
import org.osmdroid.views.CustomZoomButtonsController
import org.osmdroid.views.overlay.Marker
import java.io.File

class HomeActivity : AuthenticatedActivity() {
    private lateinit var viewModel: AcademyViewModel
    private lateinit var location: CurrentLocation
    private lateinit var map: MapView
    private var centerOnResults = true
    private var mappedItems: List<Academy> = emptyList()
    private var resultsExpanded = false
    private var handleOnly = false
    private val categories = mapOf(
        R.id.btnHomeAll to "전체",
        R.id.btnHomeEdu to "입시교육",
        R.id.btnHomeLang to "어학",
        R.id.btnHomeCert to "자격증",
        R.id.btnHomeArt to "예체능",
        R.id.btnHomeOneday to "원데이클래스"
    )
    private val locationPermission = registerForActivityResult(ActivityResultContracts.RequestMultiplePermissions()) { grants ->
        if (grants.values.any { it }) requestLocation()
        else toast("위치 권한 없이도 이름·카테고리로 검색할 수 있습니다.")
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        Configuration.getInstance().apply {
            userAgentValue = "ClassPot/1.0 (+https://github.com/jimin-p/MP-project)"
            osmdroidBasePath = File(cacheDir, "map")
            osmdroidTileCache = File(osmdroidBasePath, "tiles")
        }
        setContentView(R.layout.activity_home)
        handleOnly = savedInstanceState?.getBoolean("handleOnly") == true
        bindResultHandle(savedInstanceState?.getBoolean("resultsExpanded") == true)
        viewModel = ViewModelProvider(this)[AcademyViewModel::class.java]
        location = CurrentLocation(this)
        map = findViewById(R.id.academyMap)
        map.setTileSource(TileSourceFactory.MAPNIK)
        val tileColors = ColorMatrix().apply { setSaturation(0.82f) }
        tileColors.postConcat(ColorMatrix(floatArrayOf(
            0.89f, 0f, 0f, 0f, 39f,
            0f, 0.89f, 0f, 0f, 38f,
            0f, 0f, 0.89f, 0f, 36f,
            0f, 0f, 0f, 1f, 0f
        )))
        map.overlayManager.tilesOverlay.setColorFilter(ColorMatrixColorFilter(tileColors))
        map.zoomController.setVisibility(CustomZoomButtonsController.Visibility.NEVER)
        map.setMultiTouchControls(true)
        val origin = viewModel.search.origin
        centerOnResults = savedInstanceState == null && origin == null
        map.controller.setZoom(savedInstanceState?.getDouble("mapZoom") ?: 14.0)
        map.controller.setCenter(GeoPoint(
            savedInstanceState?.getDouble("mapLat") ?: origin?.latitude ?: 37.5665,
            savedInstanceState?.getDouble("mapLon") ?: origin?.longitude ?: 126.9780
        ))

        val homeAdapter = AcademyAdapter(emptyList()) { academy ->
            AcademyDetailActivity.start(this@HomeActivity, academy)
        }
        findViewById<RecyclerView>(R.id.rvHomeAcademies).apply {
            layoutManager = LinearLayoutManager(this@HomeActivity)
            adapter = homeAdapter
        }

        AcademyImageHelper.loadFromFirestore { success ->
            if (success) {
                homeAdapter.notifyDataSetChanged()
            }
        }

        findViewById<View>(R.id.searchBarLayout).setOnClickListener { searchDialog() }
        findViewById<View>(R.id.btnClearSearch).setOnClickListener {
            viewModel.updateSearch(viewModel.search.copy(keyword = ""))
        }
        categories.forEach { (id, category) ->
            findViewById<Button>(id).setOnClickListener {
                viewModel.updateSearch(viewModel.search.copy(category = category))
            }
        }
        findViewById<Button>(R.id.btnShowList).setOnClickListener {
            startActivity(Intent(this, AcademyListActivity::class.java))
        }
        findViewById<Button>(R.id.btnSearchNearby).setOnClickListener {
            locationPermission.launch(
                arrayOf(
                    Manifest.permission.ACCESS_FINE_LOCATION,
                    Manifest.permission.ACCESS_COARSE_LOCATION
                )
            )
        }
        findViewById<Button>(R.id.btnHomeFilter).setOnClickListener { filterDialog() }
        findViewById<TextView>(R.id.tvHomeSort).setOnClickListener { sortDialog() }
        findViewById<TextView>(R.id.tvHomeResultTitle).setOnClickListener {
            if (hasSession) viewModel.retry()
        }

        // 하단 내비게이션 바 연결 (홈 / 찜한 학원 / 마이페이지)
        val bottomSheet = findViewById<View>(R.id.bottomSheetLayout)
        if (savedInstanceState?.getBoolean("mapExpanded") == true) bottomSheet.visibility = View.GONE
        findViewById<View>(R.id.navHome).setOnClickListener {
            bottomSheet.visibility = View.VISIBLE
            toast("홈 화면입니다.")
        }
        findViewById<View>(R.id.navFavorites).setOnClickListener {
            startActivity(Intent(this, FavoritesActivity::class.java))
        }
        findViewById<View>(R.id.navMyPage).setOnClickListener {
            startActivity(Intent(this, MyPageActivity::class.java))
        }

        viewModel.state.observe(this, ::render)
        if (savedInstanceState == null) {
            val auth = AuthRepository()
            auth.currentUser?.let { user ->
                auth.syncProfile(user).addOnFailureListener(this) { error ->
                    Log.w("AuthBackend", "Profile sync failed; Authentication session remains valid", error)
                    toast("로그인은 완료됐지만 프로필을 저장하지 못했습니다. 다음 홈 진입 시 다시 시도합니다.")
                }
            }
        }
    }

    override fun onStart() {
        super.onStart()
        if (hasSession) viewModel.start()
    }

    override fun onStop() {
        location.cancel()
        viewModel.stop()
        super.onStop()
    }

    private fun bindResultHandle(initiallyExpanded: Boolean) {
        val sheet = findViewById<View>(R.id.bottomSheetLayout)
        val handle = findViewById<View>(R.id.resultHandle)
        val parent = sheet.parent as View
        val divider = findViewById<View>(R.id.bottomNavDivider)
        val searchBar = findViewById<View>(R.id.searchBarLayout)
        val preferredHeight = sheet.layoutParams.height
        val handleHeight = handle.layoutParams.height + sheet.paddingBottom
        val slop = ViewConfiguration.get(this).scaledTouchSlop
        var animation: ValueAnimator? = null
        fun maxHeight(): Int {
            return (divider.top - searchBar.bottom).coerceAtLeast(1)
        }
        fun resize(height: Int) {
            if (sheet.layoutParams.height != height) {
                sheet.layoutParams = sheet.layoutParams.apply { this.height = height }
            }
        }
        fun settle(expanded: Boolean, animate: Boolean = true) {
            resultsExpanded = expanded
            handle.contentDescription = if (expanded) "검색 결과 접고 지도 보기" else "검색 결과 펼치기"
            val limit = maxHeight()
            val target = when {
                expanded -> limit
                handleOnly -> minOf(handleHeight, limit)
                else -> minOf(preferredHeight, limit)
            }
            animation?.cancel()
            if (animate && sheet.layoutParams.height != target) {
                animation = ValueAnimator.ofInt(sheet.layoutParams.height, target).apply {
                    duration = 240
                    interpolator = DecelerateInterpolator()
                    addUpdateListener { resize(it.animatedValue as Int) }
                    start()
                }
            } else {
                resize(target)
            }
        }
        parent.doOnLayout { settle(initiallyExpanded, false) }
        divider.addOnLayoutChangeListener { _, _, top, _, _, _, oldTop, _, _ ->
            if (oldTop != 0 && top != oldTop) settle(resultsExpanded, false)
        }
        handle.setOnClickListener {
            handleOnly = false
            settle(!resultsExpanded)
        }
        var startY = 0f
        var startHeight = 0
        var limit = 0
        var dragging = false
        handle.setOnTouchListener { view, event ->
            when (event.actionMasked) {
                MotionEvent.ACTION_DOWN -> {
                    animation?.cancel()
                    startY = event.rawY
                    startHeight = sheet.layoutParams.height
                    limit = maxHeight()
                    dragging = false
                }
                MotionEvent.ACTION_MOVE -> {
                    val travel = startY - event.rawY
                    if (kotlin.math.abs(travel) > slop) dragging = true
                    if (dragging) resize((startHeight + travel).toInt().coerceIn(minOf(handleHeight, limit), limit))
                }
                MotionEvent.ACTION_UP -> {
                    if (event.rawY - startY > slop * 2) {
                        handleOnly = true
                        settle(false)
                    } else if (handleOnly && startY - event.rawY > slop) {
                        handleOnly = false
                        settle(true)
                    } else if (dragging) {
                        settle(sheet.layoutParams.height >= (minOf(preferredHeight, limit) + limit) / 2)
                    } else view.performClick()
                }
                MotionEvent.ACTION_CANCEL -> settle(resultsExpanded)
            }
            true
        }
    }

    override fun onSaveInstanceState(outState: Bundle) {
        super.onSaveInstanceState(outState)
        outState.putDouble("mapLat", map.mapCenter.latitude)
        outState.putDouble("mapLon", map.mapCenter.longitude)
        outState.putDouble("mapZoom", map.zoomLevelDouble)
        outState.putBoolean("mapExpanded", findViewById<View>(R.id.bottomSheetLayout).visibility == View.GONE)
        outState.putBoolean("resultsExpanded", resultsExpanded)
        outState.putBoolean("handleOnly", handleOnly)
    }

    private fun render(state: AcademyUiState) {
        if (mappedItems != state.items) {
            mappedItems = state.items
            map.overlays.clear()
            for (academy in mappedItems) {
                val marker = Marker(map).apply {
                    icon = getDrawable(R.drawable.ic_academy_pin)
                    position = GeoPoint(academy.latitude, academy.longitude)
                    setAnchor(Marker.ANCHOR_CENTER, Marker.ANCHOR_BOTTOM)
                    title = academy.name
                    setOnMarkerClickListener { _, _ ->
                        AcademyDetailActivity.start(this@HomeActivity, academy)
                        true
                    }
                }
                map.overlays.add(marker)
            }
            if (centerOnResults && mappedItems.isNotEmpty()) {
                val first = mappedItems.first()
                map.controller.setCenter(GeoPoint(first.latitude, first.longitude))
                centerOnResults = false
            }
            map.invalidate()
        }
        (findViewById<RecyclerView>(R.id.rvHomeAcademies).adapter as AcademyAdapter).updateList(state.items)
        findViewById<TextView>(R.id.tvSearchQuery).text = state.search.keyword.ifBlank { "학원명·지역·관심 분야 검색" }
        findViewById<TextView>(R.id.tvHomeResultTitle).text = when {
            state.error != null -> "조회 실패 · 눌러서 재시도"
            state.loading -> "학원을 불러오는 중…"
            else -> "검색 결과 ${state.items.size}곳" + if (state.fromCache) " · 캐시" else ""
        }
        findViewById<TextView>(R.id.tvHomeSort).text = when (state.search.sort) {
            AcademySort.NAME -> "이름순 ▾"
            AcademySort.RATING -> "평점순 ▾"
            AcademySort.REVIEW_COUNT -> "후기순 ▾"
            AcademySort.DISTANCE -> "거리순 ▾"
            AcademySort.TUITION -> "수강료순 ▾"
        }
        categories.forEach { (id, category) ->
            findViewById<Button>(id).apply {
                isSelected = state.search.category == category
                backgroundTintList = ColorStateList.valueOf(if (isSelected) Color.rgb(46, 125, 50) else Color.WHITE)
                setTextColor(if (isSelected) Color.WHITE else Color.rgb(51, 51, 51))
            }
        }
    }

    private fun searchDialog() {
        val field = EditText(this).apply {
            hint = "학원명, 지역 또는 관심 분야"
            setSingleLine(true)
            setText(viewModel.search.keyword)
        }
        AlertDialog.Builder(this).setTitle("학원 검색").setView(field)
            .setNegativeButton("취소", null)
            .setPositiveButton("검색") { _, _ ->
                viewModel.updateSearch(viewModel.search.copy(keyword = field.text.toString().trim()))
            }
            .show()
    }

    private fun filterDialog() {
        val search = viewModel.search
        val fields = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            val padding = (20 * resources.displayMetrics.density).toInt()
            setPadding(padding, 0, padding, 0)
        }
        fun input(hintText: String, value: String): EditText = EditText(this).apply {
            hint = hintText
            inputType = InputType.TYPE_CLASS_NUMBER or InputType.TYPE_NUMBER_FLAG_DECIMAL
            setText(value)
            fields.addView(this)
        }
        val tuition = input("최대 월 수강료 (원, 비우면 제한 없음)", search.maxTuition?.toString().orEmpty())
        val rating = input("최소 평점 (0~5)", search.minRating.toString())
        val radius = input("검색 반경 (km, 비우면 제한 없음)", search.radiusKm?.toString().orEmpty())
        val dialog = AlertDialog.Builder(this).setTitle("검색 필터").setView(fields)
            .setNegativeButton("취소", null)
            .setNeutralButton("초기화") { _, _ -> viewModel.updateSearch(AcademySearch(origin = search.origin)) }
            .setPositiveButton("적용", null).create()
        dialog.setOnShowListener {
            dialog.getButton(AlertDialog.BUTTON_POSITIVE).setOnClickListener {
                val max = tuition.text.toString().trim().let { if (it.isEmpty()) null else it.toIntOrNull() }
                val min = rating.text.toString().trim().ifEmpty { "0" }.toDoubleOrNull()
                val km = radius.text.toString().trim().let { if (it.isEmpty()) null else it.toDoubleOrNull() }
                when {
                    tuition.text.isNotBlank() && (max == null || max < 0) -> tuition.error = "0 이상의 정수를 입력해 주세요."
                    min == null || !min.isFinite() || min !in 0.0..5.0 -> rating.error = "0~5 사이의 평점을 입력해 주세요."
                    radius.text.isNotBlank() && (km == null || !km.isFinite() || km <= 0) -> radius.error = "0보다 큰 거리를 입력해 주세요."
                    km != null && search.origin == null -> radius.error = "홈의 위치 검색 버튼으로 기준 위치를 먼저 설정해 주세요."
                    else -> {
                        viewModel.updateSearch(search.copy(maxTuition = max, minRating = min!!, radiusKm = km))
                        dialog.dismiss()
                    }
                }
            }
        }
        dialog.show()
    }

    private fun sortDialog() {
        val sorts = arrayOf(
            AcademySort.NAME,
            AcademySort.RATING,
            AcademySort.REVIEW_COUNT,
            AcademySort.DISTANCE,
            AcademySort.TUITION
        )
        AlertDialog.Builder(this).setTitle("정렬")
            .setSingleChoiceItems(
                arrayOf("이름순", "평점순", "후기순", "거리순", "수강료 낮은순"),
                sorts.indexOf(viewModel.search.sort)
            ) { dialog, index ->
                if (sorts[index] == AcademySort.DISTANCE && viewModel.search.origin == null) {
                    toast("홈의 위치 검색 버튼으로 기준 위치를 먼저 설정해 주세요.")
                } else {
                    viewModel.updateSearch(viewModel.search.copy(sort = sorts[index]))
                }
                dialog.dismiss()
            }
            .setNegativeButton("취소", null)
            .show()
    }

    private fun requestLocation() {
        toast("현재 위치를 확인하고 있습니다.")
        location.request { point ->
            if (point == null) toast("현재 위치를 찾지 못했습니다. 위치 설정을 확인하고 다시 시도해 주세요.")
            else {
                centerOnResults = false
                map.controller.animateTo(GeoPoint(point.latitude, point.longitude))
                viewModel.updateSearch(viewModel.search.copy(origin = point, sort = AcademySort.DISTANCE))
            }
        }
    }

    override fun onResume() {
        super.onResume()
        map.onResume()
    }

    override fun onPause() {
        map.onPause()
        super.onPause()
    }

    private fun toast(message: String) = Toast.makeText(this, message, Toast.LENGTH_LONG).show()
}