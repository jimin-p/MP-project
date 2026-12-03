package com.example.mp2026

import android.content.Context
import android.os.Bundle
import android.view.View
import android.widget.Button
import android.widget.CheckBox
import android.widget.ImageButton
import android.widget.Toast
import androidx.appcompat.app.AppCompatActivity
import com.google.firebase.auth.FirebaseAuth

class InterestSettingsActivity : AppCompatActivity() {

    companion object {
        private const val PREFS_NAME = "classpot_interest_settings"
        private const val KEY_SELECTED_INTERESTS = "selected_interests"
    }

    private val auth: FirebaseAuth by lazy { FirebaseAuth.getInstance() }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        setContentView(R.layout.activity_interest_settings)

        findViewById<ImageButton>(R.id.btnBackInterest).setOnClickListener {
            finish()
        }

        val interestItems = listOf(
            InterestOption(R.id.rowInterestEntrance, R.id.cbInterestEntrance, "입시교육"),
            InterestOption(R.id.rowInterestLanguage, R.id.cbInterestLanguage, "어학"),
            InterestOption(R.id.rowInterestCertificate, R.id.cbInterestCertificate, "자격증"),
            InterestOption(R.id.rowInterestArtsSports, R.id.cbInterestArtsSports, "예체능"),
            InterestOption(R.id.rowInterestOneDay, R.id.cbInterestOneDay, "원데이클래스")
        )

        val boundItems = interestItems.map { option ->
            val checkBox = findViewById<CheckBox>(option.checkBoxId)
            findViewById<View>(option.rowId).setOnClickListener {
                checkBox.isChecked = !checkBox.isChecked
            }
            BoundInterest(option.label, checkBox)
        }

        val savedSet = loadSavedInterests()
        boundItems.forEach { item ->
            item.checkBox.isChecked = savedSet.contains(item.label)
        }

        findViewById<Button>(R.id.btnSaveInterests).setOnClickListener {
            val selected = boundItems
                .filter { it.checkBox.isChecked }
                .map { it.label }
                .toSet()

            saveInterests(selected)
            Toast.makeText(this, "관심 분야 ${selected.size}개가 저장되었습니다.", Toast.LENGTH_SHORT).show()
            finish()
        }
    }

    private fun prefsKey(): String {
        val uid = auth.currentUser?.uid
        return if (!uid.isNullOrBlank()) "${KEY_SELECTED_INTERESTS}_$uid" else KEY_SELECTED_INTERESTS
    }

    private fun loadSavedInterests(): Set<String> {
        val prefs = getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
        return prefs.getStringSet(prefsKey(), emptySet())?.toSet() ?: emptySet()
    }

    private fun saveInterests(selected: Set<String>) {
        val prefs = getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
        prefs.edit()
            .putStringSet(prefsKey(), selected.toSet())
            .apply()
    }

    private data class InterestOption(
        val rowId: Int,
        val checkBoxId: Int,
        val label: String
    )

    private data class BoundInterest(
        val label: String,
        val checkBox: CheckBox
    )
}