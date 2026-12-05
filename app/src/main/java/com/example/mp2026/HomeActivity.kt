package com.example.mp2026

import android.Manifest
import android.animation.ValueAnimator
import android.app.Activity
import android.content.Context
import android.content.Intent
import android.content.res.ColorStateList
import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.ColorMatrix
import android.graphics.ColorMatrixColorFilter
import android.graphics.Paint
import android.graphics.Typeface
import android.graphics.drawable.BitmapDrawable
import android.graphics.drawable.Drawable
import android.graphics.drawable.GradientDrawable
import android.os.Bundle
import android.text.InputType
import android.util.Log
import android.view.Gravity
import android.view.MotionEvent
import android.view.View
import android.view.ViewConfiguration
import android.view.animation.DecelerateInterpolator
import android.widget.Button
import android.widget.EditText
import android.widget.ImageView
import com.google.android.material.bottomsheet.BottomSheetDialog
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
import com.google.firebase.auth.FirebaseAuth
import com.google.firebase.firestore.FirebaseFirestore
import com.google.firebase.firestore.ListenerRegistration
import org.osmdroid.config.Configuration
import org.osmdroid.events.MapListener
import org.osmdroid.events.ScrollEvent
import org.osmdroid.events.ZoomEvent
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
    private var isFilterDialogOpen = false
    private var collapseResults: () -> Unit = {}
    private var showHalfResults: () -> Unit = {}
    private var focusMarker: Marker? = null
    private var labelsShown = false
    private var favoriteIds: Set<String> = emptySet()
    private var favoriteListener: ListenerRegistration? = null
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
    private val searchLauncher = registerForActivityResult(ActivityResultContracts.StartActivityForResult()) { result ->
        if (result.resultCode == Activity.RESULT_OK) {
            val data = result.data ?: return@registerForActivityResult
            val keyword = data.getStringExtra(SearchActivity.EXTRA_RESULT_KEYWORD).orEmpty()
            val category = data.getStringExtra(SearchActivity.EXTRA_RESULT_CATEGORY)
            val nextCategory = category
                ?: if (keyword.isNotBlank()) "전체" else viewModel.search.category
            viewModel.updateSearch(viewModel.search.copy(keyword = keyword, category = nextCategory))
            showHalfResults()
        }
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
        if (savedInstanceState == null) {
            viewModel.updateSearch(
                AcademySearch(
                    category = "전체",
                    maxTuition = null,
                    minRating = 0.0,
                    radiusKm = null
                )
            )
        }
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
        map.addMapListener(object : MapListener {
            override fun onScroll(event: ScrollEvent?): Boolean = false

            override fun onZoom(event: ZoomEvent?): Boolean {
                map.post {
                    if ((map.zoomLevelDouble >= LABEL_ZOOM) != labelsShown) drawMarkers()
                }
                return false
            }
        })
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

        findViewById<View>(R.id.searchBarLayout).setOnClickListener {
            searchLauncher.launch(
                Intent(this, SearchActivity::class.java).apply {
                    putExtra(SearchActivity.EXTRA_INITIAL_KEYWORD, viewModel.search.keyword)
                }
            )
        }
        findViewById<View>(R.id.btnClearSearch).setOnClickListener {
            viewModel.updateSearch(viewModel.search.copy(keyword = ""))
        }
        categories.forEach { (id, category) ->
            findViewById<Button>(id).setOnClickListener {
                viewModel.updateSearch(viewModel.search.copy(category = category))
                showHalfResults()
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

        val bottomSheet = findViewById<View>(R.id.bottomSheetLayout)
        if (savedInstanceState?.getBoolean("mapExpanded") == true) bottomSheet.visibility = View.GONE
        findViewById<View>(R.id.navHome).setOnClickListener {
            bottomSheet.visibility = View.VISIBLE
            toast("홈 화면입니다.")
        }
        findViewById<View>(R.id.navAiCompare).setOnClickListener {
            startActivity(Intent(this, SavedComparesActivity::class.java))
        }
        findViewById<View>(R.id.navFavorites).setOnClickListener {
            startActivity(Intent(this, FavoritesActivity::class.java))
        }
        findViewById<View>(R.id.navMyPage).setOnClickListener {
            startActivity(Intent(this, MyPageActivity::class.java))
        }

        viewModel.state.observe(this, ::render)
        if (savedInstanceState == null) focusFrom(intent)
        if (savedInstanceState == null) {
            AcademyAlertChecker.check(this)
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
        if (hasSession) {
            viewModel.start()
            observeFavorites()
        }
    }

    override fun onStop() {
        location.cancel()
        viewModel.stop()
        favoriteListener?.remove()
        favoriteListener = null
        super.onStop()
    }

    private fun observeFavorites() {
        val uid = FirebaseAuth.getInstance().currentUser?.uid ?: return
        favoriteListener?.remove()
        favoriteListener = FirebaseFirestore.getInstance()
            .collection("users").document(uid).collection("favorites")
            .addSnapshotListener { snapshot, error ->
                if (error != null || snapshot == null) return@addSnapshotListener
                val ids = snapshot.documents.map { it.id }.toSet()
                if (ids != favoriteIds) {
                    favoriteIds = ids
                    drawMarkers()
                }
            }
    }

    private fun drawMarkers() {
        map.overlays.removeAll(map.overlays.filterIsInstance<Marker>().toSet())
        val normalIcon = getDrawable(R.drawable.ic_academy_pin)
        val favoriteIcon = favoritePin()
        labelsShown = map.zoomLevelDouble >= LABEL_ZOOM

        mappedItems.sortedBy { it.id in favoriteIds }.forEach { academy ->
            val pin = if (academy.id in favoriteIds) favoriteIcon else normalIcon
            val labeled = if (labelsShown && pin != null) labeledPin(pin, academy.name) else null
            val marker = Marker(map).apply {
                icon = labeled ?: pin
                position = GeoPoint(academy.latitude, academy.longitude)
                val anchorY = if (labeled != null && pin != null) {
                    pin.intrinsicHeight.toFloat() / labeled.bitmap.height
                } else {
                    Marker.ANCHOR_BOTTOM
                }
                setAnchor(Marker.ANCHOR_CENTER, anchorY)
                title = academy.name
                setOnMarkerClickListener { _, _ ->
                    AcademyDetailActivity.start(this@HomeActivity, academy)
                    true
                }
            }
            map.overlays.add(marker)
        }
        focusMarker?.let { map.overlays.add(it) }
        map.invalidate()
    }

    private fun favoritePin(): Drawable? {
        val pin = getDrawable(R.drawable.ic_academy_pin)?.mutate() ?: return null
        val width = pin.intrinsicWidth
        val height = pin.intrinsicHeight
        val bitmap = Bitmap.createBitmap(width, height, Bitmap.Config.ARGB_8888)
        pin.setBounds(0, 0, width, height)
        pin.draw(Canvas(bitmap))

        val pixels = IntArray(width * height)
        bitmap.getPixels(pixels, 0, width, 0, 0, width, height)
        val yellow = Color.parseColor("#FFC107")
        for (i in pixels.indices) {
            val pixel = pixels[i]
            val red = Color.red(pixel)
            val green = Color.green(pixel)
            val blue = Color.blue(pixel)
            val white = ((minOf(red, green, blue) - 80) / 175f).coerceIn(0f, 1f)
            if (white == 0f) continue
            fun mix(channel: Int, target: Int) =
                (channel + white * (target - 255)).toInt().coerceIn(0, 255)
            pixels[i] = Color.argb(
                Color.alpha(pixel),
                mix(red, Color.red(yellow)),
                mix(green, Color.green(yellow)),
                mix(blue, Color.blue(yellow))
            )
        }
        bitmap.setPixels(pixels, 0, width, 0, 0, width, height)
        return BitmapDrawable(resources, bitmap)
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
        collapseResults = {
            handleOnly = true
            settle(false)
        }
        showHalfResults = {
            sheet.visibility = View.VISIBLE
            handleOnly = false
            settle(false)
        }
        handle.setOnClickListener {
            if (handleOnly) {
                handleOnly = false
                settle(false)
            } else {
                settle(!resultsExpanded)
            }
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
                    if (dragging) {
                        val height = sheet.layoutParams.height
                        val low = minOf(handleHeight, limit)
                        val half = minOf(preferredHeight, limit)
                        val moved = height - startHeight
                        val target = when {
                            height > half && moved > slop * 2 -> limit
                            height < half && moved < -slop * 2 -> low
                            height > low && height < half && moved > slop * 2 -> half
                            height > half && moved < -slop * 2 -> half
                            else -> listOf(low, half, limit)
                                .minByOrNull { kotlin.math.abs(it - height) } ?: half
                        }
                        handleOnly = target == low && low < half
                        settle(target == limit && limit > half)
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

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        focusFrom(intent)
    }

    private fun focusFrom(intent: Intent) {
        if (!intent.hasExtra(EXTRA_FOCUS_LAT)) return
        val point = GeoPoint(
            intent.getDoubleExtra(EXTRA_FOCUS_LAT, 0.0),
            intent.getDoubleExtra(EXTRA_FOCUS_LON, 0.0)
        )
        val name = intent.getStringExtra(EXTRA_FOCUS_NAME).orEmpty()
        intent.removeExtra(EXTRA_FOCUS_LAT)
        centerOnResults = false

        focusMarker?.let { map.overlays.remove(it) }
        val isFavorite = mappedItems.any { it.name == name && it.id in favoriteIds }
        val pin = (if (isFavorite) favoritePin() else getDrawable(R.drawable.ic_academy_pin)) ?: return
        val labeled = labeledPin(pin, name)
        val marker = Marker(map).apply {
            icon = labeled
            position = point
            infoWindow = null
            setAnchor(Marker.ANCHOR_CENTER, pin.intrinsicHeight.toFloat() / labeled.bitmap.height)
            setOnMarkerClickListener { _, _ -> false }
        }
        focusMarker = marker
        map.overlays.add(marker)

        findViewById<View>(R.id.bottomSheetLayout).visibility = View.VISIBLE
        map.post {
            collapseResults()
            map.controller.setZoom(17.0)
            map.controller.setCenter(point)
            map.invalidate()
        }
    }

    private fun labeledPin(pin: Drawable, name: String): BitmapDrawable {
        val paint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            textSize = dp(13).toFloat()
            textAlign = Paint.Align.CENTER
            typeface = Typeface.DEFAULT_BOLD
        }
        val pinWidth = pin.intrinsicWidth
        val pinHeight = pin.intrinsicHeight
        val width = maxOf(pinWidth, paint.measureText(name).toInt() + dp(8))
        val height = pinHeight + dp(20)
        val bitmap = Bitmap.createBitmap(width, height, Bitmap.Config.ARGB_8888)
        bitmap.density = resources.displayMetrics.densityDpi
        val canvas = Canvas(bitmap)

        val left = (width - pinWidth) / 2
        pin.setBounds(left, 0, left + pinWidth, pinHeight)
        pin.draw(canvas)

        val x = width / 2f
        val y = pinHeight + dp(15).toFloat()
        paint.style = Paint.Style.STROKE
        paint.strokeWidth = dp(3).toFloat()
        paint.color = Color.WHITE
        canvas.drawText(name, x, y, paint)
        paint.style = Paint.Style.FILL
        paint.color = Color.parseColor("#1B1B1B")
        canvas.drawText(name, x, y, paint)

        return BitmapDrawable(resources, bitmap)
    }

    private fun render(state: AcademyUiState) {
        if (mappedItems != state.items) {
            mappedItems = state.items
            drawMarkers()
            if (centerOnResults && mappedItems.isNotEmpty()) {
                val first = mappedItems.first()
                map.controller.setCenter(GeoPoint(first.latitude, first.longitude))
                centerOnResults = false
            }
            map.invalidate()
        }
        (findViewById<RecyclerView>(R.id.rvHomeAcademies).adapter as AcademyAdapter).updateList(state.items)
        findViewById<TextView>(R.id.tvSearchQuery).text = state.search.keyword.ifBlank { "클래스팟에서 내 클래스 찾기" }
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
        updateChipHighlightUi(state.search)
    }

    private fun updateChipHighlightUi(search: AcademySearch = viewModel.search) {
        val hasFilterCondition = search.maxTuition != null ||
                search.minRating > 0.0 ||
                search.radiusKm != null
        val filterActive = isFilterDialogOpen || hasFilterCondition

        categories.forEach { (id, category) ->
            findViewById<Button>(id).apply {
                val selected = search.category == category
                isSelected = selected
                backgroundTintList = ColorStateList.valueOf(if (selected) Color.rgb(46, 125, 50) else Color.WHITE)
                setTextColor(if (selected) Color.WHITE else Color.rgb(51, 51, 51))
            }
        }
        findViewById<Button>(R.id.btnHomeFilter).apply {
            isSelected = filterActive
            backgroundTintList = ColorStateList.valueOf(if (filterActive) Color.rgb(46, 125, 50) else Color.WHITE)
            setTextColor(if (filterActive) Color.WHITE else Color.rgb(51, 51, 51))
        }
    }

    private fun dp(value: Int): Int = (value * resources.displayMetrics.density).toInt()

    private fun styledInput(
        hintText: String,
        initialValue: String,
        inputTypeFlag: Int
    ): EditText = EditText(this).apply {
        hint = hintText
        inputType = inputTypeFlag
        setText(initialValue)
        setTextColor(Color.parseColor("#1B1B1B"))
        setHintTextColor(Color.parseColor("#9E9E9E"))
        textSize = 14f
        setSingleLine(true)
        setPadding(dp(14), dp(11), dp(14), dp(11))
        background = GradientDrawable().apply {
            cornerRadius = dp(10).toFloat()
            setColor(Color.parseColor("#F5F7F6"))
            setStroke(dp(1), Color.parseColor("#DCE3DF"))
        }
    }

    private fun sectionLabel(title: String, subtitle: String? = null): LinearLayout =
        LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            layoutParams = LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT,
                LinearLayout.LayoutParams.WRAP_CONTENT
            ).apply {
                topMargin = dp(12)
                bottomMargin = dp(6)
            }
            addView(TextView(this@HomeActivity).apply {
                text = title
                setTextColor(Color.parseColor("#1B1B1B"))
                textSize = 13f
                setTypeface(typeface, Typeface.BOLD)
            })
            if (subtitle != null) {
                addView(TextView(this@HomeActivity).apply {
                    text = subtitle
                    setTextColor(Color.parseColor("#777777"))
                    textSize = 11f
                    topMarginCompat(dp(2))
                })
            }
        }

    private fun View.topMarginCompat(margin: Int) {
        layoutParams = (layoutParams as? LinearLayout.LayoutParams ?: LinearLayout.LayoutParams(
            LinearLayout.LayoutParams.MATCH_PARENT,
            LinearLayout.LayoutParams.WRAP_CONTENT
        )).apply { topMargin = margin }
    }

    private fun filterDialog() {
        val search = viewModel.search
        val root = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(dp(20), dp(8), dp(20), dp(4))
        }

        root.addView(sectionLabel("최대 월 수강료", "예: 300000 (비우면 제한 없음)"))
        val tuition = styledInput(
            hintText = "금액 입력 (원)",
            initialValue = search.maxTuition?.toString().orEmpty(),
            inputTypeFlag = InputType.TYPE_CLASS_NUMBER
        )
        root.addView(tuition)

        root.addView(sectionLabel("최소 평점", "빠른 선택 또는 직접 입력 (0 ~ 5.0)"))
        val rating = styledInput(
            hintText = "최소 평점 (예: 4.0)",
            initialValue = if (search.minRating > 0.0) search.minRating.toString() else "",
            inputTypeFlag = InputType.TYPE_CLASS_NUMBER or InputType.TYPE_NUMBER_FLAG_DECIMAL
        )

        val ratingPresets = listOf("전체" to null, "3.5↑" to 3.5, "4.0↑" to 4.0, "4.5↑" to 4.5)
        val chipRow = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
            layoutParams = LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT,
                LinearLayout.LayoutParams.WRAP_CONTENT
            ).apply { bottomMargin = dp(8) }
        }
        val chipViews = mutableListOf<Pair<TextView, Double?>>()

        fun refreshRatingChips(currentValue: Double?) {
            chipViews.forEach { (tv, presetVal) ->
                val active = (currentValue == null && presetVal == null) ||
                        (currentValue != null && presetVal != null && kotlin.math.abs(currentValue - presetVal) < 0.05)
                tv.setTextColor(Color.parseColor(if (active) "#FFFFFF" else "#2E7D32"))
                tv.setTypeface(tv.typeface, if (active) Typeface.BOLD else Typeface.NORMAL)
                tv.background = GradientDrawable().apply {
                    cornerRadius = dp(16).toFloat()
                    setColor(Color.parseColor(if (active) "#2E7D32" else "#E8F5E9"))
                }
            }
        }

        ratingPresets.forEachIndexed { idx, (label, value) ->
            val chip = TextView(this).apply {
                text = label
                textSize = 12f
                setPadding(dp(12), dp(6), dp(12), dp(6))
                layoutParams = LinearLayout.LayoutParams(
                    LinearLayout.LayoutParams.WRAP_CONTENT,
                    LinearLayout.LayoutParams.WRAP_CONTENT
                ).apply {
                    if (idx > 0) marginStart = dp(8)
                }
                setOnClickListener {
                    rating.setText(value?.toString().orEmpty())
                    rating.error = null
                    refreshRatingChips(value)
                }
            }
            chipViews.add(chip to value)
            chipRow.addView(chip)
        }
        refreshRatingChips(if (search.minRating > 0.0) search.minRating else null)
        root.addView(chipRow)
        root.addView(rating)

        root.addView(sectionLabel("검색 반경", "기준 위치 설정 시 사용 가능 (비우면 제한 없음)"))
        val radius = styledInput(
            hintText = "반경 입력 (km)",
            initialValue = search.radiusKm?.toString().orEmpty(),
            inputTypeFlag = InputType.TYPE_CLASS_NUMBER or InputType.TYPE_NUMBER_FLAG_DECIMAL
        )
        root.addView(radius)

        val dialog = AlertDialog.Builder(this)
            .setTitle("검색 필터")
            .setView(root)
            .setNegativeButton("취소", null)
            .setNeutralButton("초기화") { _, _ ->
                viewModel.updateSearch(search.copy(maxTuition = null, minRating = 0.0, radiusKm = null))
            }
            .setPositiveButton("적용", null)
            .create()

        isFilterDialogOpen = true
        updateChipHighlightUi(search)
        dialog.setOnDismissListener {
            isFilterDialogOpen = false
            updateChipHighlightUi()
        }

        dialog.setOnShowListener {
            dialog.getButton(AlertDialog.BUTTON_POSITIVE).apply {
                setTextColor(Color.parseColor("#2E7D32"))
                setTypeface(typeface, Typeface.BOLD)
                setOnClickListener {
                    val max = tuition.text.toString().trim().let { if (it.isEmpty()) null else it.toIntOrNull() }
                    val minRaw = rating.text.toString().trim()
                    val min = if (minRaw.isEmpty()) 0.0 else minRaw.toDoubleOrNull()
                    val km = radius.text.toString().trim().let { if (it.isEmpty()) null else it.toDoubleOrNull() }
                    when {
                        tuition.text.isNotBlank() && (max == null || max < 0) ->
                            tuition.error = "0 이상의 정수를 입력해 주세요."
                        min == null || !min.isFinite() || min !in 0.0..5.0 ->
                            rating.error = "0~5 사이의 평점을 입력해 주세요."
                        radius.text.isNotBlank() && (km == null || !km.isFinite() || km <= 0) ->
                            radius.error = "0보다 큰 거리를 입력해 주세요."
                        km != null && search.origin == null ->
                            radius.error = "내 위치로 검색을 먼저 눌러 기준 위치를 설정해 주세요."
                        else -> {
                            viewModel.updateSearch(search.copy(maxTuition = max, minRating = min!!, radiusKm = km))
                            dialog.dismiss()
                        }
                    }
                }
            }
            dialog.getButton(AlertDialog.BUTTON_NEUTRAL).setTextColor(Color.parseColor("#666666"))
            dialog.getButton(AlertDialog.BUTTON_NEGATIVE).setTextColor(Color.parseColor("#666666"))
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
        val labels = listOf("이름순", "평점순", "후기순", "거리순", "수강료 낮은순")
        val dialog = BottomSheetDialog(this)
        val content = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(dp(24), dp(24), dp(24), dp(16))
            addView(TextView(context).apply {
                text = "정렬"
                textSize = 17f
                setTextColor(Color.parseColor("#1B1B1B"))
                typeface = Typeface.DEFAULT_BOLD
                setPadding(0, 0, 0, dp(8))
            })
        }

        sorts.forEachIndexed { index, sort ->
            val selected = viewModel.search.sort == sort
            val row = LinearLayout(this).apply {
                gravity = Gravity.CENTER_VERTICAL
                minimumHeight = dp(50)
                isClickable = true
                isFocusable = true
                setOnClickListener {
                    dialog.dismiss()
                    if (sort == AcademySort.DISTANCE && viewModel.search.origin == null) {
                        locationPermission.launch(
                            arrayOf(
                                Manifest.permission.ACCESS_FINE_LOCATION,
                                Manifest.permission.ACCESS_COARSE_LOCATION
                            )
                        )
                    } else {
                        viewModel.updateSearch(viewModel.search.copy(sort = sort))
                    }
                }
            }
            row.addView(TextView(this).apply {
                text = labels[index]
                textSize = 15f
                setTextColor(Color.parseColor(if (selected) "#2E7D32" else "#333333"))
            }, LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f))
            row.addView(ImageView(this).apply {
                setImageResource(
                    if (selected) R.drawable.ic_checkbox_checked
                    else R.drawable.ic_checkbox_unchecked
                )
                contentDescription = if (selected) "선택됨" else "선택 안 됨"
            }, LinearLayout.LayoutParams(dp(22), dp(22)))
            content.addView(row)
        }

        dialog.setContentView(content)
        dialog.show()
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
        if (hasSession) {
            (findViewById<RecyclerView>(R.id.rvHomeAcademies).adapter as? AcademyAdapter)?.refreshRatings()
        }
    }

    override fun onPause() {
        map.onPause()
        super.onPause()
    }

    private fun toast(message: String) = Toast.makeText(this, message, Toast.LENGTH_LONG).show()

    companion object {
        private const val LABEL_ZOOM = 19
        private const val EXTRA_FOCUS_LAT = "extra_focus_lat"
        private const val EXTRA_FOCUS_LON = "extra_focus_lon"
        private const val EXTRA_FOCUS_NAME = "extra_focus_name"

        fun showOnMap(context: Context, name: String, latitude: Double, longitude: Double) {
            context.startActivity(
                Intent(context, HomeActivity::class.java).apply {
                    addFlags(Intent.FLAG_ACTIVITY_CLEAR_TOP or Intent.FLAG_ACTIVITY_SINGLE_TOP)
                    putExtra(EXTRA_FOCUS_NAME, name)
                    putExtra(EXTRA_FOCUS_LAT, latitude)
                    putExtra(EXTRA_FOCUS_LON, longitude)
                }
            )
        }
    }
}