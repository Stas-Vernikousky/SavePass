package com.example.savepass.ui.unlock

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.example.savepass.R
import com.example.savepass.core.crypto.VaultCrypto
import dagger.hilt.android.lifecycle.HiltViewModel
import javax.inject.Inject
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch

@HiltViewModel
class UnlockViewModel @Inject constructor(
    private val vaultCrypto: VaultCrypto,
) : ViewModel() {

    private val _password = MutableStateFlow("")
    val password: StateFlow<String> = _password.asStateFlow()

    private val _errorRes = MutableStateFlow<Int?>(null)
    val errorRes: StateFlow<Int?> = _errorRes.asStateFlow()

    private val _busy = MutableStateFlow(false)
    val busy: StateFlow<Boolean> = _busy.asStateFlow()

    fun onPasswordChange(value: String) {
        _password.value = value
        _errorRes.value = null
    }

    fun unlockWithPassword() {
        viewModelScope.launch {
            _busy.value = true
            val result = vaultCrypto.unlockWithPassword(_password.value.toCharArray())
            _busy.value = false
            if (result.isFailure) {
                _errorRes.value = R.string.unlock_wrong_password
            }
        }
    }

    /** Called after BiometricPrompt success. Falls back to the password field if the local key copy is gone. */
    fun onBiometricSuccess() {
        viewModelScope.launch {
            val unlocked = vaultCrypto.unlockAfterBiometric()
            if (!unlocked) {
                _errorRes.value = R.string.unlock_wrong_password
            }
        }
    }
}
