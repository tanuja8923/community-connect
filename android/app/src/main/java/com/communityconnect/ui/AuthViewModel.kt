package com.communityconnect.ui

import android.app.Application
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import com.communityconnect.data.*
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

data class AuthState(
    val loading: Boolean = false,
    val error: String? = null,
    val info: String? = null,
    val branches: List<Branch> = emptyList()
)

class AuthViewModel(app: Application) : AndroidViewModel(app) {
    private val api = Api.instance
    private val store = SessionStore(app)
    private val _state = MutableStateFlow(AuthState())
    val state = _state.asStateFlow()

    fun clearMessages() = _state.update { it.copy(error = null, info = null) }
    fun showError(text: String) = _state.update { it.copy(error = text, info = null) }

    private fun run(block: suspend () -> Unit) {
        if (_state.value.loading) return
        _state.update { it.copy(loading = true, error = null, info = null) }
        viewModelScope.launch {
            try {
                block()
            } catch (e: Exception) {
                if (e is kotlinx.coroutines.CancellationException) throw e
                _state.update { it.copy(error = e.userMessage()) }
            } finally {
                _state.update { it.copy(loading = false) }
            }
        }
    }

    fun loadBranches() = run {
        val list = api.branches()
        _state.update { it.copy(branches = list) }
    }

    fun login(email: String, password: String) = run {
        val result = api.login(LoginRequest(email.trim(), password))
        store.save(result.token, result.user)
    }

    fun register(request: RegisterRequest, onSent: () -> Unit) = run {
        api.register(request)
        onSent()
    }

    fun verify(email: String, otp: String, onDone: () -> Unit) = run {
        val result = api.verifyOtp(OtpRequest(email, otp))
        onDone()
        _state.update { it.copy(info = result.message) }
    }

    fun resend(email: String) = run {
        val result = api.resendOtp(EmailRequest(email))
        _state.update { it.copy(info = result.message) }
    }
}
