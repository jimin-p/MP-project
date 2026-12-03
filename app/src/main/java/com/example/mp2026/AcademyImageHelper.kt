package com.example.mp2026

import android.content.Context
import android.util.Log
import android.widget.ImageView
import com.bumptech.glide.Glide
import com.google.firebase.firestore.FirebaseFirestore

object AcademyImageHelper {

    private const val TAG = "AcademyImageHelper"

    private val FOLDERS = listOf("교육", "어학", "예체능", "원데이클래스", "자격증")

    private var cache: Map<String, List<String>>? = null

    private val RULES = mapOf(
        "교육" to listOf(
            "체대|체육대학" to "pe_exam",
            "수학|수리" to "math",
            "과학" to "science",
            "국어|문해|독해" to "korean",
            "영어" to "english"
        ),
        "어학" to listOf(
            "중국어|hsk" to "chinese",
            "일본어|jlpt" to "japanese",
            "프랑스" to "french",
            "스페인" to "spanish",
            "토익|toeic|toefl" to "eng_test",
            "유아|초등|유초등|파닉스" to "eng_kids",
            "회화|스피킹|발표" to "eng_talk"
        ),
        "원데이클래스" to listOf(
            "화과자|떡|앙금" to "ricecake|baking",
            "베이킹|구움|마카롱|타르트|아이프" to "baking",
            "잼" to "jam|baking",
            "테라리움" to "terrarium|flower",
            "스테인드|유리공예|글라스" to "glass|stained_glass",
            "캔들|향수" to "candle|leather",
            "비누" to "soap|leather",
            "플라워|꽃" to "flower",
            "시리얼" to "cereal bowl painting|pottery|drawing",
            "도자기|물레" to "pottery|cereal bowl painting",
            "드로잉|파스텔|캔버스" to "drawing|flower",
            "터프팅" to "tufting|sewing",
            "가죽" to "leather",
            "목공|도마|우드" to "woodwork",
            "자수|인형|바이카나" to "sewing",
            "라탄" to "ratan|rattan",
            "은공예|반지" to "silversmithing|jewelry",
            "비즈|악세서리|묵주" to "jewelry|silversmithing",
            "실크스크린" to "silkscreen|woodwork"
        ),
        "자격증" to listOf(
            "간호|요양" to "nursing",
            "코딩" to "coding|computer",
            "컴활|컴퓨터|정보처리" to "computer",
            "3d" to "3d_printer|computer",
            "드론" to "drone",
            "스쿠버" to "scuba",
            "애견|반려" to "pet|pet_grooming",
            "바리스타" to "barista",
            "떡|조리" to "cooking",
            "피부" to "skincare",
            "네일" to "nail|skincare",
            "메이크업" to "makeup|skincare",
            "사회복지" to "social_worker|office_study",
            "독서" to "reading_teacher|calligraphy",
            "캘리|pop|서예" to "calligraphy",
            "종이접기" to "origami",
            "정리수납" to "organizing|origami"
        ),
        "예체능" to listOf(
            "검도" to "kumdo",
            "태권도" to "taekwondo",
            "줄넘기" to "jumprope",
            "펜싱" to "fencing",
            "축구|풋볼|풋살" to "soccer",
            "뮤지컬" to "musical",
            "발레" to "ballet",
            "댄스" to "dance",
            "해금" to "haegeum|gayageum",
            "가야금" to "gayageum",
            "미디|midi" to "midi|drum",
            "드럼" to "drum",
            "클라리넷|플루트" to "wind|drum",
            "바이올린|첼로" to "strings",
            "기타|보컬|우쿨렐레" to "guitar_vocal",
            "피아노" to "piano",
            "음악" to "music_academy",
            "미술|드로잉|수채" to "art"
        )
    )

    private val DEFAULT_TOPICS = mapOf(
        "교육" to "study|academy",
        "어학" to "eng_general|english",
        "원데이클래스" to "flower|drawing|baking",
        "자격증" to "office_study"
    )

    fun normalizeCategory(category: String): String = when (category.trim()) {
        "교육", "입시", "입시교육" -> "교육"
        "어학", "외국어" -> "어학"
        "자격증" -> "자격증"
        "예체능", "미술", "음악", "체육" -> "예체능"
        "원데이클래스", "공방", "클래스" -> "원데이클래스"
        else -> category.trim()
    }

    private fun topicsOf(fileName: String): List<String> =
        fileName.substringBeforeLast('.')
            .lowercase()
            .split(',')
            .map { it.trim().removePrefix("academy_").replace(Regex("[_ ]?\\d+$"), "") }
            .map { if (it == "students studying" || it == "academy") "study" else it }
            .filter { it.isNotEmpty() }

    private fun images(context: Context): Map<String, List<String>> =
        cache ?: FOLDERS
            .flatMap { folder ->
                context.assets.list(folder).orEmpty().map { "$folder/$it" }
            }
            .sorted()
            .flatMap { path ->
                topicsOf(path.substringAfterLast('/')).map { topic -> topic to path }
            }
            .groupBy({ it.first }, { it.second })
            .also {
                cache = it
                Log.d(TAG, "topics: ${it.mapValues { entry -> entry.value.size }}")
            }

    fun loadFromFirestore(
        db: FirebaseFirestore = FirebaseFirestore.getInstance(),
        onComplete: ((Boolean) -> Unit)? = null
    ) {
        onComplete?.invoke(true)
    }

    fun loadAcademyImage(
        imageView: ImageView,
        rawImageUrl: String?,
        academyId: String = "",
        academyName: String = "",
        category: String = "",
        forceCategoryImage: Boolean = true,
        curriculum: String = ""
    ) {
        val context = imageView.context
        val normalized = normalizeCategory(category)
        val text = "$academyName $curriculum".lowercase()
        val candidates = RULES[normalized]
            ?.firstOrNull { (keywords, _) -> keywords.split('|').any { text.contains(it) } }
            ?.second
        val fallback = DEFAULT_TOPICS[normalized]

        val files = listOfNotNull(candidates, fallback)
            .flatMap { it.split('|') }
            .firstNotNullOfOrNull { images(context)[it] }
            .orEmpty()

        val seed = academyName.trim()
        val local = if (files.isEmpty()) null else
            "file:///android_asset/" + files[Math.floorMod(seed.hashCode(), files.size)]

        val ownUrl = rawImageUrl?.trim()
            ?.takeIf { it.startsWith("http") && !it.contains("picsum.photos") }
        val target = if (forceCategoryImage) local ?: ownUrl else ownUrl ?: local

        Log.d(TAG, "name=$academyName, cat=$category -> $target")

        Glide.with(context)
            .load(target ?: R.drawable.img_1)
            .placeholder(R.drawable.img_1)
            .error(R.drawable.img_1)
            .centerCrop()
            .into(imageView)
    }
}
