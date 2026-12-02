package com.example.gaja_prueba1.model

import com.example.gaja_prueba1.data.remote.ApiClient
import com.example.gaja_prueba1.data.remote.ApiConfig
import com.example.gaja_prueba1.data.remote.RecuperarRequestDto
import com.example.gaja_prueba1.data.remote.RestablecerRequestDto
import com.example.gaja_prueba1.data.remote.SeguridadApi
import com.google.gson.JsonParser
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import retrofit2.HttpException
import java.io.IOException

/** Paso 1: pedir el código por correo. Usa el servicio de usuarios. */
class RemoteAccessRecoveryRepository(
    private val api: SeguridadApi = ApiClient.create(ApiConfig.USUARIOS_URL, SeguridadApi::class.java)
) : AccessRecoveryRepository {

    override suspend fun requestRecovery(email: String): RecoverAccessResult =
        withContext(Dispatchers.IO) {
            RecoverAccessValidator.validate(email)?.let {
                return@withContext RecoverAccessResult.Error(it)
            }
            try {
                api.recuperar(RecuperarRequestDto(email.trim().lowercase()))
                RecoverAccessResult.Success
            } catch (exception: CancellationException) {
                throw exception
            } catch (exception: IOException) {
                RecoverAccessResult.Error("Sin conexión. Revisa tu internet e inténtalo de nuevo.")
            } catch (exception: HttpException) {
                val message = when (exception.code()) {
                    400 -> "Revisa el correo e inténtalo de nuevo."
                    429 -> "Demasiadas solicitudes. Intenta más tarde."
                    else -> "No pudimos solicitar el código. Inténtalo de nuevo."
                }
                RecoverAccessResult.Error(message)
            }
        }
}

sealed class ResetPasswordResult {
    data object Success : ResetPasswordResult()
    data class Error(val message: String) : ResetPasswordResult()
}

object ResetPasswordValidator {
    const val MIN_PASSWORD = 5
    const val MAX_PASSWORD = 60

    fun validate(email: String, code: String, password: String, confirm: String): String? {
        val mail = email.trim()
        return when {
            RecoverAccessValidator.validate(mail) != null -> "Ingresa el correo con el que pediste el código"
            code.trim().isEmpty() -> "Ingresa el código que llegó a tu correo"
            code.trim().length > 20 -> "Revisa el código que llegó a tu correo"
            password.length < MIN_PASSWORD -> "La contraseña debe tener al menos $MIN_PASSWORD caracteres"
            password.length > MAX_PASSWORD -> "La contraseña no puede superar $MAX_PASSWORD caracteres"
            password != confirm -> "Las contraseñas no coinciden"
            else -> null
        }
    }
}

interface PasswordResetRepository {
    suspend fun reset(email: String, code: String, newPassword: String): ResetPasswordResult
}

/** Paso 2: cambiar la contraseña con el código recibido. */
class RemotePasswordResetRepository(
    private val api: SeguridadApi = ApiClient.create(ApiConfig.USUARIOS_URL, SeguridadApi::class.java)
) : PasswordResetRepository {

    override suspend fun reset(email: String, code: String, newPassword: String): ResetPasswordResult =
        withContext(Dispatchers.IO) {
            try {
                api.restablecer(RestablecerRequestDto(email.trim().lowercase(), code.trim(), newPassword))
                ResetPasswordResult.Success
            } catch (exception: CancellationException) {
                throw exception
            } catch (exception: HttpException) {
                ResetPasswordResult.Error(
                    exception.errorFromServer() ?: "No pudimos cambiar la contraseña (error ${exception.code()})"
                )
            } catch (exception: IOException) {
                ResetPasswordResult.Error("Sin conexión. Revisa tu internet e inténtalo de nuevo.")
            }
        }
}

/** El servicio responde los errores como {"error": "mensaje"}. */
private fun HttpException.errorFromServer(): String? {
    return try {
        val raw = response()?.errorBody()?.string() ?: return null
        JsonParser.parseString(raw).asJsonObject.get("error")?.asString
    } catch (e: Exception) {
        null
    }
}
