package com.example.gaja_prueba1.model

sealed class LoginResult {


    data class Success(
        val token: String,
        val userId: String,
        val role: String
    ) : LoginResult()

    data class Error(
        val exception: Exception
    ) : LoginResult()
}