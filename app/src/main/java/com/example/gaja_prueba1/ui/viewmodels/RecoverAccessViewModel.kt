package com.example.gaja_prueba1.ui.viewmodels

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.example.gaja_prueba1.model.AccessRecoveryRepository
import com.example.gaja_prueba1.model.RemoteAccessRecoveryRepository
import com.example.gaja_prueba1.model.RecoverAccessResult
import com.example.gaja_prueba1.model.RecoverAccessValidator
import kotlinx.coroutines.Job
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

data class RecoverAccessUiState(
    val email: String = "",
    val fieldError: String? = null,
    val isLoading: Boolean = false,
    val sent: Boolean = false,
    val requestError: String? = null
)

class RecoverAccessViewModel(
    private val repository: AccessRecoveryRepository = RemoteAccessRecoveryRepository()
) : ViewModel() {

    private var request: Job? = null

    private val _uiState = MutableStateFlow(RecoverAccessUiState())
    val uiState: StateFlow<RecoverAccessUiState> = _uiState.asStateFlow()

    fun onEmailChange(value: String) {
        _uiState.update { it.copy(email = value, fieldError = null, requestError = null) }
    }

    fun reset() {
        request?.cancel()
        _uiState.value = RecoverAccessUiState()
    }

    fun onSubmit() {
        val current = _uiState.value
        if (current.isLoading || current.sent) return

        val error = RecoverAccessValidator.validate(current.email)
        if (error != null) {
            _uiState.update { it.copy(fieldError = error) }
            return
        }

        _uiState.update { it.copy(isLoading = true, requestError = null) }
        request = viewModelScope.launch {
            when (val result = repository.requestRecovery(current.email)) {
                RecoverAccessResult.Success ->
                    _uiState.update { it.copy(isLoading = false, sent = true) }
                is RecoverAccessResult.Error ->
                    _uiState.update { it.copy(isLoading = false, requestError = result.message) }
            }
        }
    }
}
