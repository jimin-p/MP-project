package com.example.mp2026

import android.content.Intent
import android.os.Bundle
import android.util.Patterns
import android.widget.Button
import android.widget.EditText
import android.widget.TextView
import android.widget.Toast
import androidx.activity.enableEdgeToEdge
import androidx.appcompat.app.AlertDialog
import androidx.appcompat.app.AppCompatActivity
import androidx.core.view.ViewCompat
import androidx.core.view.WindowInsetsCompat
import androidx.lifecycle.ViewModelProvider
import com.example.mp2026.data.AuthRepository
import com.example.mp2026.data.AuthViewModel

class MainActivity : AppCompatActivity() {
    private lateinit var viewModel: AuthViewModel
    private lateinit var email: EditText
    private lateinit var password: EditText
    private var navigating = false
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        setContentView(R.layout.activity_login)
        ViewCompat.setOnApplyWindowInsetsListener(findViewById(R.id.main)) { view, insets ->
            val bars = insets.getInsets(WindowInsetsCompat.Type.systemBars() or WindowInsetsCompat.Type.ime())
            view.setPadding(bars.left, bars.top, bars.right, bars.bottom)
            insets
        }
        viewModel = ViewModelProvider(this)[AuthViewModel::class.java]
        email = findViewById(R.id.etEmail)
        email.imeHintLocales = android.os.LocaleList(java.util.Locale.ENGLISH)
        password = findViewById(R.id.etPassword)
        val login = findViewById<Button>(R.id.btnLogin)
        val signup = findViewById<TextView>(R.id.tvSignUp)
        val reset = findViewById<TextView>(R.id.tvFindPassword)
        login.setOnClickListener {
            if (validate()) viewModel.authenticate(email.text.toString(), password.text.toString())
        }
        signup.setOnClickListener {
            startActivity(Intent(this, SignUpActivity::class.java))
        }
        reset.setOnClickListener { showPasswordReset() }
        val findEmail = findViewById<TextView>(R.id.tvFindEmail)
        findEmail.setOnClickListener { showEmailLookup() }
        viewModel.state.observe(this) { state ->
            findEmail.isEnabled = !state.busy
            state.recoveredEmail?.let { address ->
                val dialog = recoveryDialog("가입 이메일", address, "이메일 복사") { dialog, _ ->
                    getSystemService(android.content.ClipboardManager::class.java)
                        .setPrimaryClip(android.content.ClipData.newPlainText("가입 이메일", address))
                    dialog.dismiss()
                    email.requestFocus()
                }
                dialog.findViewById<EditText>(R.id.recoveryInput)?.visibility = android.view.View.GONE
                dialog.setOnDismissListener { if (!isChangingConfigurations) viewModel.consumeMessage() }
            }
            login.isEnabled = !state.busy
            signup.isEnabled = !state.busy
            reset.isEnabled = !state.busy
            login.text = if (state.busy) "처리 중…" else "로그인"
            state.message?.let { toast(it); viewModel.consumeMessage() }
            if (state.signedIn) openHome()
        }
    }
    override fun onStart() {
        super.onStart()
        if (AuthRepository().currentUser != null) openHome()
    }
    private fun recoveryDialog(
        title: String, message: String, action: String,
        submit: (AlertDialog, EditText) -> Unit
    ): AlertDialog {
        val content = layoutInflater.inflate(R.layout.dialog_account_recovery, null)
        val dialog = AlertDialog.Builder(this).setView(content).create()
        val field = content.findViewById<EditText>(R.id.recoveryInput)
        content.findViewById<TextView>(R.id.recoveryTitle).text = title
        content.findViewById<TextView>(R.id.recoveryMessage).text = message
        content.findViewById<Button>(R.id.closeRecovery).setOnClickListener { dialog.dismiss() }
        content.findViewById<Button>(R.id.recoveryAction).apply {
            text = action
            setOnClickListener { submit(dialog, field) }
        }
        dialog.show()
        return dialog
    }

    private fun showEmailLookup() {
        val dialog = recoveryDialog("이메일 찾기", "이 기기에서 가입한 전화번호를 입력해 주세요.", "이메일 찾기") { dialog, field ->
            val number = com.example.mp2026.data.PhoneAccounts.number(field.text.toString())
            if (number == null) field.error = "전화번호를 확인해 주세요."
            else {
                dialog.dismiss()
                viewModel.findEmail(number)
            }
        }
        dialog.findViewById<EditText>(R.id.recoveryInput)?.apply {
            inputType = android.text.InputType.TYPE_CLASS_PHONE
            hint = "휴대전화 번호"
        }
    }

    private fun showPasswordReset() {
        val dialog = recoveryDialog("비밀번호 찾기", "가입한 이메일로 비밀번호 재설정 링크를 보내드려요.", "재설정 메일 보내기") { dialog, field ->
            val value = field.text.toString().trim()
            if (!Patterns.EMAIL_ADDRESS.matcher(value).matches()) {
                field.error = "올바른 이메일을 입력해 주세요."
                field.requestFocus()
            } else {
                email.setText(value)
                dialog.dismiss()
                viewModel.resetPassword(value)
            }
        }
        dialog.findViewById<EditText>(R.id.recoveryInput)?.apply {
            setText(email.text.toString().trim())
            setSelection(length())
        }
    }

    private fun validateEmail(): Boolean {
        if (!Patterns.EMAIL_ADDRESS.matcher(email.text.toString().trim()).matches()) {
            email.error = "올바른 이메일을 입력해 주세요."
            email.requestFocus()
            return false
        }
        return true
    }
    private fun validate(): Boolean {
        if (!validateEmail()) return false
        if (password.text.isEmpty()) {
            password.error = "비밀번호를 입력해 주세요."
            password.requestFocus()
            return false
        }
        return true
    }
    private fun openHome() {
        if (navigating) return
        navigating = true
        password.text.clear()
        startActivity(Intent(this, HomeActivity::class.java)
            .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TASK))
        finish()
    }
    private fun toast(message: String) = Toast.makeText(this, message, Toast.LENGTH_LONG).show()
}
