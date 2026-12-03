package com.example.mp2026.data

import com.example.mp2026.Academy
import kotlin.math.*

data class Coordinates(val latitude: Double, val longitude: Double) {
    init {
        require(latitude.isFinite() && latitude in -90.0..90.0)
        require(longitude.isFinite() && longitude in -180.0..180.0)
    }
}

enum class AcademySort { NAME, RATING, REVIEW_COUNT, DISTANCE, TUITION }

data class AcademySearch(
    val keyword: String = "",
    val category: String = "전체",
    val maxTuition: Int? = null,
    val minRating: Double = 0.0,
    val radiusKm: Double? = null,
    val origin: Coordinates? = null,
    val sort: AcademySort = AcademySort.NAME
) {
    init {
        require(maxTuition == null || maxTuition >= 0)
        require(minRating.isFinite() && minRating in 0.0..5.0)
        require(radiusKm == null || (radiusKm.isFinite() && radiusKm > 0))
    }

    fun applyTo(
        academies: List<Academy>,
        reviewRatings: Map<String, List<Double>> = emptyMap()
    ): List<Academy> {
        fun shownRating(academy: Academy): Double {
            val ratings = reviewRatings[academy.id].orEmpty()
            val all = if (academy.rating > 0.0) ratings + academy.rating else ratings
            val average = if (all.isEmpty()) 0.0 else all.average()
            return (average * 10).roundToInt() / 10.0
        }
        fun reviewCount(academy: Academy) = reviewRatings[academy.id]?.size ?: 0

        val words = keyword.trim().split(Regex("\\s+"))
            .map { normalizeText(it).removeSuffix("학원") }
            .filter { it.isNotEmpty() }

        val scores = mutableMapOf<Academy, Int>()

        val filtered = academies.filter { academy ->
            val score = words.sumOf { score(academy, it) }
            scores[academy] = score

            (words.isEmpty() || score > 0) &&
                    (category == "전체" || academy.category == normalizeCategory(category)) &&
                    (maxTuition == null || academy.tuition <= maxTuition) &&
                    shownRating(academy) >= minRating &&
                    (radiusKm == null || (origin != null && distanceKm(origin, academy) <= radiusKm))
        }

        val comparator = when (sort) {
            AcademySort.NAME -> compareBy<Academy> { it.name }
            AcademySort.RATING ->
                compareByDescending<Academy> { shownRating(it) }.thenByDescending { reviewCount(it) }
            AcademySort.REVIEW_COUNT -> compareByDescending { reviewCount(it) }
            AcademySort.TUITION -> compareBy { it.tuition }
            AcademySort.DISTANCE -> compareBy { origin?.let { point -> distanceKm(point, it) } ?: Double.MAX_VALUE }
        }

        return filtered.sortedWith(
            compareByDescending<Academy> { scores[it] }
                .then(comparator)
                .thenBy { it.name }
                .thenBy { it.id }
        )
    }

    private fun score(academy: Academy, word: String): Int {
        val mainFields = listOf(academy.name, academy.curriculum, academy.category)
            .map { normalizeText(it) }
        fun found(term: String) = mainFields.any { it.contains(term) }

        if (found(word) || normalizeText(academy.address).contains(word)) return 100

        val longest = TOPICS.flatMap { it.triggers }
            .filter { word.contains(it) }
            .maxOfOrNull { it.length } ?: return 0
        val topics = TOPICS.filter { topic ->
            topic.triggers.any { it.length == longest && word.contains(it) }
        }

        return when {
            topics.any { topic -> topic.related.any { found(it) } } -> 10
            topics.any { it.category == academy.category } -> 1
            else -> 0
        }
    }

    private class Topic(
        val category: String?,
        val triggers: List<String>,
        val related: List<String>
    )

    companion object {
        private val TOPICS = listOf(
            Topic("어학",
                listOf("영어", "토익", "toeic", "토플", "toefl", "텝스", "오픽", "opic", "아이엘츠", "ielts", "english"),
                listOf("영어", "토익", "toeic", "토플", "toefl", "텝스", "오픽", "opic", "아이엘츠", "ielts", "english", "잉글리시")),
            Topic("어학",
                listOf("중국어", "hsk"), listOf("중국어", "hsk")),
            Topic("어학",
                listOf("일본어", "jlpt"), listOf("일본어", "jlpt")),
            Topic("어학",
                listOf("외국어", "어학", "회화"), listOf("회화", "영어", "중국어", "일본어")),
            Topic("입시교육",
                listOf("수능", "내신", "입시", "교육", "국어", "수학", "과학", "논술", "국영수", "초등", "중등", "고등"),
                listOf("수능", "내신", "입시", "국영수", "수학", "논술")),
            Topic("예체능",
                listOf("음악", "악기", "피아노", "바이올린", "플루트", "클라리넷", "드럼", "보컬", "노래"),
                listOf("음악", "악기", "피아노", "바이올린", "플루트", "클라리넷", "드럼", "보컬")),
            Topic("예체능",
                listOf("미술", "그림", "드로잉", "디자인"), listOf("미술", "드로잉", "디자인")),
            Topic("예체능",
                listOf("춤", "댄스", "무용", "발레"), listOf("댄스", "무용", "발레")),
            Topic("예체능",
                listOf("운동", "체육", "스포츠", "태권도", "수영", "펜싱", "체대"),
                listOf("체육", "스포츠", "태권도", "수영", "펜싱", "체대")),
            Topic("자격증",
                listOf("자격증", "코딩", "컴퓨터", "프로그래밍", "컴활"),
                listOf("코딩", "컴퓨터", "프로그래밍", "컴활")),
            Topic("원데이클래스",
                listOf("원데이", "체험", "취미", "공방", "베이킹", "요리", "공예"),
                listOf("원데이", "취미", "공방", "베이킹", "요리", "공예"))
        )

        private fun normalizeText(text: String) =
            text.lowercase().replace(Regex("\\s+"), "")

        fun normalizeCategory(category: String) = if (category == "교육") "입시교육" else category

        fun distanceKm(origin: Coordinates, academy: Academy): Double {
            val lat1 = Math.toRadians(origin.latitude)
            val lat2 = Math.toRadians(academy.latitude)
            val deltaLat = lat2 - lat1
            val deltaLon = Math.toRadians(academy.longitude - origin.longitude)
            val a = (sin(deltaLat / 2).pow(2) + cos(lat1) * cos(lat2) * sin(deltaLon / 2).pow(2))
                .coerceIn(0.0, 1.0)
            return 6371.0088 * 2 * atan2(sqrt(a), sqrt(1 - a))
        }
    }
}