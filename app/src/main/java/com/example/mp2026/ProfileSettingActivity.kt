package com.example.mp2026

import android.os.Bundle
import android.widget.Button
import android.widget.EditText
import android.widget.ImageButton
import android.widget.TextView
import android.widget.Toast
import androidx.appcompat.app.AppCompatActivity

class ProfileSettingActivity : AppCompatActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        setContentView(R.layout.activity_profile_setting)

        findViewById<ImageButton>(R.id.btnBackProfile).setOnClickListener {
            finish()
        }

        val tvCurrentUserId = findViewById<TextView>(R.id.tvCurrentUserId)
        val tvCurrentEmail = findViewById<TextView>(R.id.tvCurrentEmail)
        val tvCurrentPhone = findViewById<TextView>(R.id.tvCurrentPhone)

        val etNewUserId = findViewById<EditText>(R.id.etNewUserId)
        val etCurrentPassword = findViewById<EditText>(R.id.etCurrentPassword)
        val etNewPassword = findViewById<EditText>(R.id.etNewPassword)
        val etConfirmPassword = findViewById<EditText>(R.id.etConfirmPassword)
        val etNewEmail = findViewById<EditText>(R.id.etNewEmail)
        val etNewPhone = findViewById<EditText>(R.id.etNewPhone)

        findViewById<Button>(R.id.btnSaveProfile).setOnClickListener {
            val newId = etNewUserId.text.toString().trim()
            val currentPw = etCurrentPassword.text.toString()
            val newPw = etNewPassword.text.toString()
            val confirmPw = etConfirmPassword.text.toString()
            val newEmail = etNewEmail.text.toString().trim()
            val newPhone = etNewPhone.text.toString().trim()

            if (newId.isNotEmpty() && newId.length < 4) {
                etNewUserId.error = "아이디는 4자 이상 입력해 주세요."
                return@setOnClickListener
            }

            if (newPw.isNotEmpty() || confirmPw.isNotEmpty()) {
                if (currentPw.isEmpty()) {
                    etCurrentPassword.error = "현재 비밀번호를 입력해 주세요."
                    return@setOnClickListener
                }
                if (newPw.length < 8) {
                    etNewPassword.error = "새 비밀번호는 8자 이상 입력해 주세요."
                    return@setOnClickListener
                }
                if (newPw != confirmPw) {
                    etConfirmPassword.error = "새 비밀번호가 일치하지 않습니다."
                    Toast.makeText(this, "새 비밀번호가 일치하지 않습니다.", Toast.LENGTH_SHORT).show()
                    return@setOnClickListener
                }
            }

            if (newId.isNotEmpty()) {
                tvCurrentUserId.text = "현재 아이디: $newId"
            }
            if (newEmail.isNotEmpty()) {
                tvCurrentEmail.text = "현재 이메일: $newEmail"
            }
            if (newPhone.isNotEmpty()) {
                tvCurrentPhone.text = "현재 전화번호: $newPhone"
            }

            Toast.makeText(this, "프로필 변경 내용이 저장되었습니다.", Toast.LENGTH_SHORT).show()
            finish()
        }
    }
}