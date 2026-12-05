package com.example.mp2026.data

import android.util.Log
import androidx.lifecycle.LiveData
import androidx.lifecycle.MutableLiveData
import androidx.lifecycle.ViewModel

data class AuthUiState(val busy: Boolean = false, val signedIn: Boolean = false, val message: String? = null, val recoveredEmail: String? = null)

class AuthViewModel : ViewModel() {
    private val repository = AuthRepository()
    private val mutableState = MutableLiveData(AuthUiState())
    val state: LiveData<AuthUiState> = mutableState
    fun authenticate(email: String, password: String, phoneNumber: String? = null) {
        if (mutableState.value!!.busy) return
        mutableState.value = AuthUiState(busy = true)
        val task = if (phoneNumber != null) repository.signUp(email, password, phoneNumber) else repository.signIn(email, password)
        task.addOnCompleteListener { result ->
            if (result.isSuccessful) {
                mutableState.value = AuthUiState(signedIn = true)
            } else {
                val error = result.exception ?: IllegalStateException("Authentication failed")
                Log.w("AuthBackend", "Authentication failed", error)
                mutableState.value = AuthUiState(message = BackendErrors.message(error))
            }
        }
    }
    fun findEmail(number: String) {
        if (mutableState.value!!.busy) return
        mutableState.value = AuthUiState(busy = true)
        PhoneAccounts.find(number).addOnCompleteListener { task ->
            mutableState.value = if (!task.isSuccessful) {
                AuthUiState(message = "가입 정보를 불러오지 못했어요.")
            } else {
                val matches = task.result.documents
                when (matches.size) {
                    0 -> AuthUiState(message = "이 기기에서 해당 번호로 가입한 기록이 없어요.")
                    1 -> AuthUiState(recoveredEmail = matches.first().getString("email"))
                    else -> AuthUiState(message = "같은 번호로 가입한 계정이 여러 개예요.")
                }
            }
        }
    }

    fun resetPassword(email: String) {
        if (mutableState.value!!.busy) return
        mutableState.value = AuthUiState(busy = true)
        repository.resetPassword(email).addOnCompleteListener { task ->
            mutableState.value = AuthUiState(message = if (task.isSuccessful)
                "가입된 이메일이라면 비밀번호 재설정 메일을 확인해 주세요."
            else BackendErrors.message(task.exception ?: IllegalStateException()))
        }
    }
    fun consumeMessage() { mutableState.value = mutableState.value!!.copy(message = null, recoveredEmail = null) }
}
