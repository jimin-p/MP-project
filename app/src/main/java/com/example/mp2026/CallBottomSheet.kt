package com.example.mp2026

import android.content.ActivityNotFoundException
import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import android.content.Intent
import android.graphics.Color
import android.graphics.Typeface
import android.net.Uri
import android.view.Gravity
import android.widget.LinearLayout
import android.widget.TextView
import android.widget.Toast
import com.google.android.material.bottomsheet.BottomSheetDialog
import com.google.android.material.button.MaterialButton

fun showCallBottomSheet(context: Context, academyName: String, phone: String) {
    val dialog = BottomSheetDialog(context)
    fun dp(value: Int) = (value * context.resources.displayMetrics.density).toInt()

    fun text(value: String, size: Float, color: String) = TextView(context).apply {
        text = value
        textSize = size
        setTextColor(Color.parseColor(color))
        gravity = Gravity.CENTER
    }

    fun copyNumber() {
        val clipboard = context.getSystemService(Context.CLIPBOARD_SERVICE) as ClipboardManager
        clipboard.setPrimaryClip(ClipData.newPlainText("전화번호", phone))
        Toast.makeText(context, "번호를 복사했어요.", Toast.LENGTH_SHORT).show()
    }

    val name = text(academyName, 14f, "#777777")

    val number = text(phone, 28f, "#1B1B1B").apply {
        typeface = Typeface.DEFAULT_BOLD
        setPadding(0, dp(6), 0, dp(4))
        setOnClickListener { copyNumber() }
    }

    val copy = text("번호 복사", 13f, "#2E7D32").apply {
        setPadding(dp(12), dp(8), dp(12), dp(8))
        setOnClickListener { copyNumber() }
    }

    val call = MaterialButton(context).apply {
        text = "전화 걸기"
        textSize = 16f
        setTextColor(Color.WHITE)
        backgroundTintList = android.content.res.ColorStateList.valueOf(Color.parseColor("#2E7D32"))
        cornerRadius = dp(8)
        setOnClickListener {
            copyNumber()
            val digits = phone.replace(Regex("[^0-9+]"), "")
            val dial = Intent(Intent.ACTION_DIAL, Uri.parse("tel:$digits"))
            try {
                try {
                    context.startActivity(Intent(dial).setPackage("com.samsung.android.dialer"))
                } catch (e: ActivityNotFoundException) {
                    context.startActivity(dial)
                }
                dialog.dismiss()
            } catch (e: ActivityNotFoundException) {
                Toast.makeText(context, "전화 앱을 열 수 없어 번호를 복사했어요.", Toast.LENGTH_SHORT).show()
            }
        }
    }

    val content = LinearLayout(context).apply {
        orientation = LinearLayout.VERTICAL
        gravity = Gravity.CENTER_HORIZONTAL
        setPadding(dp(24), dp(28), dp(24), dp(20))
        addView(name)
        addView(number)
        addView(copy, LinearLayout.LayoutParams(-2, -2))
        addView(call, LinearLayout.LayoutParams(-1, dp(56)).apply { topMargin = dp(16) })
    }

    dialog.setContentView(content)
    dialog.show()
}
