package com.example.gaja_prueba1.ui.viewmodels

import com.example.gaja_prueba1.model.AccessRecoveryRepository
import com.example.gaja_prueba1.model.PasswordResetRepository
import com.example.gaja_prueba1.model.RecoverAccessResult
import com.example.gaja_prueba1.model.ResetPasswordResult
import kotlinx.coroutines.CompletableDeferred
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test

class AccessRecoveryViewModelsTest {

    @get:Rule
    val mainRule = MainDispatcherRule()

    @Test
    fun correoInvalidoNoSolicitaCodigo() {
        val vm = RecoverAccessViewModel(recoveryRepository {
            error("Un correo inválido no debe llegar al servicio")
        })
        vm.onEmailChange("sin-arroba")

        vm.onSubmit()

        assertEquals("Ingresa un correo válido", vm.uiState.value.fieldError)
        assertFalse(vm.uiState.value.isLoading)
    }

    @Test
    fun solicitudDeCodigoEnCursoIgnoraElSegundoEnvio() {
        val pending = CompletableDeferred<RecoverAccessResult>()
        val emails = mutableListOf<String>()
        val vm = RecoverAccessViewModel(recoveryRepository { email ->
            emails.add(email)
            pending.await()
        })
        vm.onEmailChange("usuario@example.com")

        vm.onSubmit()
        vm.onSubmit()

        assertEquals(listOf("usuario@example.com"), emails)
        assertTrue(vm.uiState.value.isLoading)
        assertFalse(vm.uiState.value.sent)

        pending.complete(RecoverAccessResult.Success)

        assertFalse(vm.uiState.value.isLoading)
        assertTrue(vm.uiState.value.sent)
    }

    @Test
    fun salirDeRecuperacionDescartaLaSolicitudPendiente() {
        val pending = CompletableDeferred<RecoverAccessResult>()
        val vm = RecoverAccessViewModel(recoveryRepository { pending.await() })
        vm.onEmailChange("usuario@example.com")
        vm.onSubmit()
        assertTrue(vm.uiState.value.isLoading)

        vm.reset()
        pending.complete(RecoverAccessResult.Success)

        assertEquals(RecoverAccessUiState(), vm.uiState.value)
    }

    @Test
    fun confirmacionDistintaImpideRestablecerLaContrasena() {
        val vm = ResetPasswordViewModel(object : PasswordResetRepository {
            override suspend fun reset(email: String, code: String, newPassword: String): ResetPasswordResult =
                error("Una confirmación distinta no debe llegar al servicio")
        })
        vm.prefillEmail("usuario@example.com")
        vm.onCodeChange("654321")
        vm.onPasswordChange("ClaveDePrueba")
        vm.onConfirmChange("OtraClave")

        vm.onSubmit()

        assertEquals("Las contraseñas no coinciden", vm.uiState.value.error)
        assertFalse(vm.uiState.value.isLoading)
        assertFalse(vm.uiState.value.done)
    }

    @Test
    fun codigoRechazadoPermiteCorregirloYUnExitoLimpiaLasClaves() {
        val codes = mutableListOf<String>()
        val vm = ResetPasswordViewModel(object : PasswordResetRepository {
            override suspend fun reset(email: String, code: String, newPassword: String): ResetPasswordResult {
                assertEquals("usuario@example.com", email)
                assertEquals("ClaveDePrueba", newPassword)
                codes.add(code)
                return if (code == "123456") ResetPasswordResult.Error("Código inválido")
                else ResetPasswordResult.Success
            }
        })
        vm.prefillEmail("usuario@example.com")
        vm.onCodeChange("123456")
        vm.onPasswordChange("ClaveDePrueba")
        vm.onConfirmChange("ClaveDePrueba")

        vm.onSubmit()

        assertEquals("Código inválido", vm.uiState.value.error)
        assertFalse(vm.uiState.value.done)
        assertFalse(vm.uiState.value.isLoading)

        vm.onCodeChange("654321")
        vm.onSubmit()

        val state = vm.uiState.value
        assertEquals(listOf("123456", "654321"), codes)
        assertTrue(state.done)
        assertFalse(state.isLoading)
        assertNull(state.error)
        assertEquals("", state.password)
        assertEquals("", state.confirm)
    }

    private fun recoveryRepository(request: suspend (String) -> RecoverAccessResult): AccessRecoveryRepository =
        object : AccessRecoveryRepository {
            override suspend fun requestRecovery(email: String) = request(email)
        }
}
