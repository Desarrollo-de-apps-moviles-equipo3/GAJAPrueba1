package com.example.gaja_prueba1.model

object RecoverAccessValidator {
    private const val MAX_EMAIL_LENGTH = 120
    private val emailRegex = Regex("^[^@\\s]+@[^@\\s]+\\.[^@\\s]+$")

    fun validate(email: String): String? {
        val value = email.trim()
        return when {
            value.isEmpty() -> "Ingresa tu correo institucional"
            value.length > MAX_EMAIL_LENGTH -> "Máximo $MAX_EMAIL_LENGTH caracteres"
            !emailRegex.matches(value) -> "Ingresa un correo válido"
            else -> null
        }
    }
}

sealed class RecoverAccessResult {
    data object Success : RecoverAccessResult()
    data class Error(val message: String) : RecoverAccessResult()
}

interface AccessRecoveryRepository {
    suspend fun requestRecovery(email: String): RecoverAccessResult
}
