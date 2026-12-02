package com.example.mp2026

import android.os.Bundle
import android.util.Patterns
import com.google.android.gms.tasks.Tasks
import com.google.firebase.auth.EmailAuthProvider
import com.example.mp2026.data.BackendErrors
import android.widget.Button
import android.widget.EditText
import android.widget.ImageButton
import android.widget.TextView
import android.widget.Toast
import com.example.mp2026.data.AuthRepository
import com.example.mp2026.ui.AuthenticatedActivity

class ProfileSettingActivity : AuthenticatedActivity() {
    private val auth = AuthRepository()

    override fun onStart() {
        super.onStart()
        val user = auth.currentUser ?: return
        findViewById<TextView>(R.id.tvCurrentEmail).text = "현재 이메일: ${user.email.orEmpty()}"
        val label = findViewById<TextView>(R.id.tvCurrentUserId)
        label.text = "현재 아이디 조회 중…"
        auth.profileId(user).addOnSuccessListener(this) { label.text = "현재 아이디: $it" }
            .addOnFailureListener(this) { label.text = com.example.mp2026.data.BackendErrors.message(it) }
    }
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        setContentView(R.layout.activity_profile_setting)

        findViewById<ImageButton>(R.id.btnBackProfile).setOnClickListener {
            finish()
        }


        val etNewUserId = findViewById<EditText>(R.id.etNewUserId)
        val etCurrentPassword = findViewById<EditText>(R.id.etCurrentPassword)
        val etNewPassword = findViewById<EditText>(R.id.etNewPassword)
        val etConfirmPassword = findViewById<EditText>(R.id.etConfirmPassword)
        val etNewEmail = findViewById<EditText>(R.id.etNewEmail)

        findViewById<Button>(R.id.btnSaveProfile).setOnClickListener {
            val newId = etNewUserId.text.toString().trim()
            val currentPw = etCurrentPassword.text.toString()
            val newPw = etNewPassword.text.toString()
            val confirmPw = etConfirmPassword.text.toString()
            val newEmail = etNewEmail.text.toString().trim()
            val user = auth.currentUser ?: return@setOnClickListener
            val email = user.email ?: return@setOnClickListener
            val changeEmail = newEmail.isNotEmpty() && !newEmail.equals(email, ignoreCase = true)
            if (changeEmail && !Patterns.EMAIL_ADDRESS.matcher(newEmail).matches()) {
                etNewEmail.error = "올바른 이메일을 입력해 주세요."
                return@setOnClickListener
            }
            if ((changeEmail || newPw.isNotEmpty()) && currentPw.isEmpty()) {
                etCurrentPassword.error = "현재 비밀번호를 입력해 주세요."
                etCurrentPassword.requestFocus()
                return@setOnClickListener
            }

            if (newId.isNotEmpty() && !newId.matches(Regex("[A-Za-z0-9]{4,16}"))) {
                etNewUserId.error = "영문·숫자 4~16자로 입력해 주세요."
                return@setOnClickListener
            }

            if (newPw.isNotEmpty() || confirmPw.isNotEmpty()) {
                if (newPw.length < 6) {
                    etNewPassword.error = "새 비밀번호는 6자 이상 입력해 주세요."
                    return@setOnClickListener
                }
                if (newPw != confirmPw) {
                    etConfirmPassword.error = "새 비밀번호가 일치하지 않습니다."
                    Toast.makeText(this, "새 비밀번호가 일치하지 않습니다.", Toast.LENGTH_SHORT).show()
                    return@setOnClickListener
                }
            }

            if (newId.isEmpty() && newPw.isEmpty() && !changeEmail) {
                Toast.makeText(this, "변경할 내용을 입력해 주세요.", Toast.LENGTH_SHORT).show()
                return@setOnClickListener
            }
            val save = it
            save.isEnabled = false
            var pending = if (changeEmail || newPw.isNotEmpty())
                user.reauthenticate(EmailAuthProvider.getCredential(email, currentPw))
            else Tasks.forResult<Void>(null)
            val completed = mutableListOf<String>()
            if (newId.isNotEmpty()) {
                pending = pending.onSuccessTask { auth.syncProfile(user, newId).onSuccessTask {
                    completed.add("아이디 저장")
                    etNewUserId.text.clear()
                    Tasks.forResult<Void>(null)
                } }
            }
            if (newPw.isNotEmpty()) {
                pending = pending.onSuccessTask { user.updatePassword(newPw).onSuccessTask {
                    completed.add("비밀번호 변경")
                    etCurrentPassword.text.clear()
                    etNewPassword.text.clear()
                    etConfirmPassword.text.clear()
                    Tasks.forResult<Void>(null)
                } }
            }
            if (changeEmail) pending = pending.onSuccessTask { user.verifyBeforeUpdateEmail(newEmail) }
            pending.addOnCompleteListener { result ->
                if (isDestroyed || isFinishing) return@addOnCompleteListener
                save.isEnabled = true
                val message = if (result.isSuccessful) {
                    if (changeEmail) "새 이메일로 보낸 링크를 확인하면 이메일 변경이 완료됩니다."
                    else "변경 사항을 저장했습니다."
                } else {
                    completed.joinToString(", ", postfix = if (completed.isEmpty()) "" else " 완료. ") +
                        BackendErrors.message(result.exception ?: IllegalStateException())
                }
                Toast.makeText(this, message, Toast.LENGTH_LONG).show()
                if (result.isSuccessful) finish()
            }
        }
    }
}
