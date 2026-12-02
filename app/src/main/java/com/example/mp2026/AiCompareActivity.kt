package com.example.mp2026

import android.os.Bundle
import android.widget.Button
import com.example.mp2026.ui.AuthenticatedActivity

class AiCompareActivity : AuthenticatedActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        setContentView(R.layout.activity_ai_compare)

        findViewById<Button>(R.id.btnBackFromAiCompare).setOnClickListener {
            finish()
        }
    }
}