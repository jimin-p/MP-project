package com.example.mp2026

import android.app.Activity
import android.content.Context
import android.content.Intent
import android.graphics.Color
import android.graphics.Typeface
import android.widget.LinearLayout
import android.widget.ScrollView
import android.widget.TextView
import com.google.android.material.bottomsheet.BottomSheetDialog
import com.google.android.material.button.MaterialButton
import com.google.firebase.auth.FirebaseAuth
import com.google.firebase.firestore.DocumentSnapshot
import com.google.firebase.firestore.FirebaseFirestore
import java.text.NumberFormat
import java.util.Locale

object AcademyAlertChecker {

    const val KEY_FAVORITE = "favorite_alarm"
    const val KEY_INTEREST = "interest_alarm"
    private const val PREFS = "classpot_alert_settings"
    private const val KEY_KNOWN = "known_academies"

    private fun prefs(context: Context) = context.getSharedPreferences(PREFS, Context.MODE_PRIVATE)

    fun isEnabled(context: Context, key: String, uid: String) =
        prefs(context).getBoolean("${key}_$uid", true)

    fun setEnabled(context: Context, key: String, uid: String, enabled: Boolean) {
        val editor = prefs(context).edit().putBoolean("${key}_$uid", enabled)
        if (key == KEY_INTEREST && enabled) editor.remove("${KEY_KNOWN}_$uid")
        editor.apply()
    }

    fun check(activity: Activity) {
        val uid = FirebaseAuth.getInstance().currentUser?.uid ?: return
        val db = FirebaseFirestore.getInstance()

        db.collection("academies").get().addOnSuccessListener { academies ->
            if (academies.isEmpty) return@addOnSuccessListener

            db.collection("users").document(uid).collection("favorites").get()
                .addOnSuccessListener { favorites ->
                    if (activity.isFinishing || activity.isDestroyed) return@addOnSuccessListener

                    val messages = mutableListOf<String>()
                    if (isEnabled(activity, KEY_FAVORITE, uid)) {
                        messages += favoriteChanges(favorites.documents, academies.documents)
                    }
                    if (isEnabled(activity, KEY_INTEREST, uid)) {
                        messages += newAcademies(activity, uid, academies.documents)
                    }
                    if (messages.isNotEmpty()) showSheet(activity, messages)
                }
        }
    }

    private fun favoriteChanges(
        favorites: List<DocumentSnapshot>,
        academies: List<DocumentSnapshot>
    ): List<String> {
        val messages = mutableListOf<String>()
        val format = NumberFormat.getNumberInstance(Locale.KOREA)

        favorites.forEach { favorite ->
            val oldName = favorite.getString("name").orEmpty().trim()
            val address = favorite.getString("address").orEmpty().trim()
            val academy = academies.find { it.id == favorite.id }
                ?: academies.find {
                    it.getString("name")?.trim() == oldName && it.getString("address")?.trim() == address
                }
                ?: return@forEach

            val newName = academy.getString("name").orEmpty().trim()
            val oldTuition = (favorite.get("tuition") as? Number)?.toLong() ?: 0L
            val newTuition = (academy.get("tuition") as? Number)?.toLong() ?: 0L
            val updates = mutableMapOf<String, Any>()

            if (newName.isNotEmpty() && newName != oldName) {
                messages += "이름 변경\n$oldName → $newName"
                updates["name"] = newName
            }
            if (oldTuition > 0 && newTuition > 0 && oldTuition != newTuition) {
                val name = newName.ifEmpty { oldName }
                messages += "$name 수강료 변경\n${format.format(oldTuition)}원 → ${format.format(newTuition)}원"
                updates["tuition"] = newTuition
                updates["price"] = "월 ${format.format(newTuition)}원"
            }
            if (updates.isNotEmpty()) favorite.reference.update(updates)
        }
        return messages
    }

    private fun newAcademies(
        context: Context,
        uid: String,
        academies: List<DocumentSnapshot>
    ): List<String> {
        val key = "${KEY_KNOWN}_$uid"
        val known = prefs(context).getStringSet(key, null)?.toSet()
        prefs(context).edit().putStringSet(key, academies.map { it.id }.toSet()).apply()
        if (known == null) return emptyList()

        val interests = context
            .getSharedPreferences("classpot_interest_settings", Context.MODE_PRIVATE)
            .all["selected_interests_$uid"]?.toString().orEmpty().lowercase()

        val added = academies.filter {
            it.id !in known && matchesInterest(it.getString("category").orEmpty(), interests)
        }

        val messages = added.take(5).map {
            "관심 분야 새 학원\n${it.getString("name").orEmpty()} · ${it.getString("category").orEmpty()}"
        }.toMutableList()
        if (added.size > 5) messages += "그 외 새 학원 ${added.size - 5}곳이 더 있어요."
        return messages
    }

    private fun matchesInterest(category: String, interests: String): Boolean {
        val groups = listOf(
            listOf("입시", "교육", "entrance"),
            listOf("어학", "language"),
            listOf("자격증", "certificate"),
            listOf("예체능", "art"),
            listOf("원데이", "oneday", "one_day")
        )
        return groups.any { words ->
            words.any { category.lowercase().contains(it) } && words.any { interests.contains(it) }
        }
    }

    private fun showSheet(activity: Activity, messages: List<String>) {
        val dialog = BottomSheetDialog(activity)
        fun dp(value: Int) = (value * activity.resources.displayMetrics.density).toInt()

        fun text(value: String, size: Float, color: String) = TextView(activity).apply {
            text = value
            textSize = size
            setTextColor(Color.parseColor(color))
        }

        val list = LinearLayout(activity).apply {
            orientation = LinearLayout.VERTICAL
            messages.forEach {
                addView(text(it, 14f, "#444444").apply { setPadding(0, dp(10), 0, dp(10)) })
            }
        }

        fun button(label: String, background: String, textColor: String, onClick: () -> Unit) =
            MaterialButton(activity).apply {
                text = label
                setTextColor(Color.parseColor(textColor))
                backgroundTintList =
                    android.content.res.ColorStateList.valueOf(Color.parseColor(background))
                cornerRadius = dp(8)
                setOnClickListener {
                    dialog.dismiss()
                    onClick()
                }
            }

        val buttons = LinearLayout(activity).apply {
            addView(
                button("닫기", "#F1F3F2", "#444444") {},
                LinearLayout.LayoutParams(0, dp(52), 1f).apply { marginEnd = dp(8) }
            )
            addView(
                button("찜한 학원 보기", "#2E7D32", "#FFFFFF") {
                    activity.startActivity(Intent(activity, FavoritesActivity::class.java))
                },
                LinearLayout.LayoutParams(0, dp(52), 1f)
            )
        }

        val content = LinearLayout(activity).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(dp(24), dp(24), dp(24), dp(20))
            addView(text("새로운 소식", 18f, "#1B1B1B").apply { typeface = Typeface.DEFAULT_BOLD })
            addView(
                ScrollView(activity).apply { addView(list) },
                LinearLayout.LayoutParams(-1, if (messages.size > 4) dp(280) else -2)
            )
            addView(buttons, LinearLayout.LayoutParams(-1, -2).apply { topMargin = dp(12) })
        }

        if (messages.none { it.contains("변경") }) buttons.getChildAt(1).visibility = android.view.View.GONE

        dialog.setContentView(content)
        dialog.show()
    }
}