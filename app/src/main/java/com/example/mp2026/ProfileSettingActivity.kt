package com.example.mp2026

import android.content.res.ColorStateList
import android.graphics.Color
import android.os.Bundle
import androidx.activity.result.contract.ActivityResultContracts
import androidx.lifecycle.lifecycleScope
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import android.text.Editable
import android.text.TextWatcher
import com.google.android.gms.tasks.Tasks
import com.google.firebase.auth.EmailAuthProvider
import com.google.firebase.auth.FirebaseAuthInvalidCredentialsException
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
    private var passwordVerified = false
    private var isSaving = false
    private val pickPhoto = registerForActivityResult(ActivityResultContracts.GetContent()) { uri ->
        val uid = auth.currentUser?.uid
        if (uri != null && uid != null) lifecycleScope.launch {
            val photo = findViewById<android.widget.ImageView>(R.id.profilePhoto)
            val button = findViewById<Button>(R.id.changeProfilePhoto)
            photo.isEnabled = false
            button.isEnabled = false
            try {
                withContext(Dispatchers.IO) { ProfilePhoto.save(applicationContext, uid, uri) }
                if (auth.currentUser?.uid == uid) {
                    ProfilePhoto.show(photo, uid)
                    Toast.makeText(this@ProfileSettingActivity, "사진을 저장했어요.", Toast.LENGTH_SHORT).show()
                }
            } catch (e: CancellationException) {
                throw e
            } catch (_: Exception) {
                Toast.makeText(this@ProfileSettingActivity, "사진을 저장하지 못했어요. 다시 선택해 주세요.", Toast.LENGTH_LONG).show()
            } finally {
                photo.isEnabled = true
                button.isEnabled = true
            }
        }
    }

    override fun onStart() {
        super.onStart()
        val user = auth.currentUser ?: return
        ProfilePhoto.show(findViewById(R.id.profilePhoto), user.uid)
        val label = findViewById<TextView>(R.id.tvCurrentUserId)
        label.text = "현재 아이디 조회 중…"
        auth.profileId(user).addOnSuccessListener(this) { label.text = "현재 아이디: $it" }
            .addOnFailureListener(this) { label.text = com.example.mp2026.data.BackendErrors.message(it) }
    }
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        setContentView(R.layout.activity_profile_setting)
        findViewById<android.widget.ImageView>(R.id.profilePhoto).setOnClickListener { pickPhoto.launch("image/*") }
        findViewById<Button>(R.id.changeProfilePhoto).setOnClickListener { pickPhoto.launch("image/*") }

        findViewById<ImageButton>(R.id.btnBackProfile).setOnClickListener {
            finish()
        }


        val etNewUserId = findViewById<EditText>(R.id.etNewUserId)
        val etCurrentPassword = findViewById<EditText>(R.id.etCurrentPassword)
        val etNewPassword = findViewById<EditText>(R.id.etNewPassword)
        val etConfirmPassword = findViewById<EditText>(R.id.etConfirmPassword)

        val btnSave = findViewById<Button>(R.id.btnSaveProfile)
        val btnCheck = findViewById<TextView>(R.id.btnCheckPassword)
        val status = findViewById<TextView>(R.id.tvPasswordStatus)

        fun updateSaveButton() {
            val changed = etNewUserId.text.toString().trim().isNotEmpty() ||
                    (passwordVerified && etNewPassword.text.isNotEmpty())
            btnSave.isEnabled = changed && !isSaving
            btnSave.backgroundTintList = ColorStateList.valueOf(
                Color.parseColor(if (btnSave.isEnabled) "#2E7D32" else "#BDBDBD")
            )
        }

        fun setVerified(verified: Boolean) {
            passwordVerified = verified
            listOf(etNewPassword, etConfirmPassword).forEach {
                it.isEnabled = verified
                it.alpha = if (verified) 1f else 0.5f
                if (!verified) it.text.clear()
            }
            updateSaveButton()
        }

        fun showStatus(message: String, color: String) {
            status.text = message
            status.setTextColor(Color.parseColor(color))
        }

        fun watch(field: EditText, onChange: () -> Unit) {
            field.addTextChangedListener(object : TextWatcher {
                override fun beforeTextChanged(s: CharSequence?, start: Int, count: Int, after: Int) = Unit
                override fun onTextChanged(s: CharSequence?, start: Int, before: Int, count: Int) = Unit
                override fun afterTextChanged(s: Editable?) = onChange()
            })
        }

        watch(etNewUserId) { updateSaveButton() }
        watch(etNewPassword) { updateSaveButton() }
        watch(etCurrentPassword) {
            btnCheck.setTextColor(
                Color.parseColor(if (etCurrentPassword.text.isNotEmpty()) "#2E7D32" else "#9E9E9E")
            )
            if (passwordVerified && !isSaving) {
                setVerified(false)
                showStatus("비밀번호를 다시 확인해 주세요.", "#777777")
            }
        }
        setVerified(false)

        btnCheck.setOnClickListener {
            val user = auth.currentUser ?: return@setOnClickListener
            val email = user.email ?: return@setOnClickListener
            val password = etCurrentPassword.text.toString()
            if (password.isEmpty()) {
                showStatus("현재 비밀번호를 입력해 주세요.", "#C62828")
                return@setOnClickListener
            }
            btnCheck.isEnabled = false
            showStatus("확인 중…", "#777777")
            user.reauthenticate(EmailAuthProvider.getCredential(email, password))
                .addOnCompleteListener(this) { result ->
                    btnCheck.isEnabled = true
                    if (password != etCurrentPassword.text.toString()) {
                        showStatus("비밀번호를 다시 확인해 주세요.", "#777777")
                    } else if (result.isSuccessful) {
                        setVerified(true)
                        showStatus("확인됐어요. 새 비밀번호를 입력해 주세요.", "#2E7D32")
                        etNewPassword.requestFocus()
                    } else {
                        setVerified(false)
                        val error = result.exception
                        showStatus(
                            if (error is FirebaseAuthInvalidCredentialsException) {
                                "현재 비밀번호가 일치하지 않아요."
                            } else {
                                BackendErrors.message(error ?: IllegalStateException())
                            },
                            "#C62828"
                        )
                    }
                }
        }

        btnSave.setOnClickListener {
            val newId = etNewUserId.text.toString().trim()
            val currentPw = etCurrentPassword.text.toString()
            val newPw = etNewPassword.text.toString()
            val confirmPw = etConfirmPassword.text.toString()
            val user = auth.currentUser ?: return@setOnClickListener
            val email = user.email ?: return@setOnClickListener
            if (newPw.isNotEmpty() && !passwordVerified) {
                showStatus("현재 비밀번호를 먼저 확인해 주세요.", "#C62828")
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

            if (newId.isEmpty() && newPw.isEmpty()) {
                Toast.makeText(this, "변경할 내용을 입력해 주세요.", Toast.LENGTH_SHORT).show()
                return@setOnClickListener
            }
            val save = it
            isSaving = true
            save.isEnabled = false
            var pending = if (newPw.isNotEmpty())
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
            pending.addOnCompleteListener { result ->
                if (isDestroyed || isFinishing) return@addOnCompleteListener
                isSaving = false
                if (etCurrentPassword.text.isEmpty()) setVerified(false) else updateSaveButton()
                val message = if (result.isSuccessful) {
                    "변경 사항을 저장했습니다."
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
