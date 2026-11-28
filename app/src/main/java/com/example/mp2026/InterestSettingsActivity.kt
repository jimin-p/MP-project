package com.example.mp2026

import android.os.Bundle
import android.view.View
import android.widget.Button
import android.widget.CheckBox
import android.widget.ImageButton
import android.widget.Toast
import androidx.appcompat.app.AppCompatActivity

class InterestSettingsActivity : AppCompatActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        setContentView(R.layout.activity_interest_settings)

        findViewById<ImageButton>(R.id.btnBackInterest).setOnClickListener {
            finish()
        }

        val rowsAndBoxes = listOf(
            R.id.rowInterestEntrance to R.id.cbInterestEntrance,
            R.id.rowInterestLanguage to R.id.cbInterestLanguage,
            R.id.rowInterestCertificate to R.id.cbInterestCertificate,
            R.id.rowInterestArtsSports to R.id.cbInterestArtsSports,
            R.id.rowInterestOneDay to R.id.cbInterestOneDay
        )

        val checkBoxes = rowsAndBoxes.map { (rowId, boxId) ->
            val checkBox = findViewById<CheckBox>(boxId)
            findViewById<View>(rowId).setOnClickListener {
                checkBox.isChecked = !checkBox.isChecked
            }
            checkBox
        }

        findViewById<Button>(R.id.btnSaveInterests).setOnClickListener {
            val count = checkBoxes.count { it.isChecked }
            Toast.makeText(this, "관심 분야 ${count}개가 저장되었습니다.", Toast.LENGTH_SHORT).show()
            finish()
        }
    }
}