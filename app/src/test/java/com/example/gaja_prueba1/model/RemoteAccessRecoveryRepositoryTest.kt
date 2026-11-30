package com.example.gaja_prueba1.model

import com.example.gaja_prueba1.data.remote.RecuperarRequestDto
import com.example.gaja_prueba1.data.remote.RenovarResponseDto
import com.example.gaja_prueba1.data.remote.RestablecerRequestDto
import com.example.gaja_prueba1.data.remote.SeguridadApi
import java.io.IOException
import kotlinx.coroutines.runBlocking
import okhttp3.ResponseBody.Companion.toResponseBody
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import retrofit2.HttpException
import retrofit2.Response

class RemoteAccessRecoveryRepositoryTest {

    private class FakeSeguridadApi : SeguridadApi {
        var request: RecuperarRequestDto? = null
        var failure: Exception? = null

        override suspend fun recuperar(body: RecuperarRequestDto) {
            request = body
            failure?.let { throw it }
        }

        override suspend fun restablecer(body: RestablecerRequestDto) = error("No se usa en esta prueba")
        override suspend fun logout() = error("No se usa en esta prueba")
        override suspend fun renovar(): RenovarResponseDto = error("No se usa en esta prueba")
    }

    @Test
    fun envia_el_correo_normalizado_al_servicio() = runBlocking {
        val api = FakeSeguridadApi()
        val result = RemoteAccessRecoveryRepository(api).requestRecovery("  PERSONA@gaja.cl  ")

        assertEquals(RecoverAccessResult.Success, result)
        assertEquals(RecuperarRequestDto("persona@gaja.cl"), api.request)
    }

    @Test
    fun un_nombre_de_usuario_no_envia_una_solicitud_ni_confirma_envio() = runBlocking {
        val api = FakeSeguridadApi()
        val result = RemoteAccessRecoveryRepository(api).requestRecovery("persona")

        assertEquals(RecoverAccessResult.Error("Ingresa un correo válido"), result)
        assertNull(api.request)
    }

    @Test
    fun un_error_http_o_de_red_no_muestra_confirmacion() = runBlocking {
        val api = FakeSeguridadApi()
        val repository = RemoteAccessRecoveryRepository(api)

        for (code in listOf(400, 429, 503)) {
            api.failure = HttpException(Response.error<Any>(code, "".toResponseBody()))
            assertTrue(repository.requestRecovery("persona@gaja.cl") is RecoverAccessResult.Error)
        }
        api.failure = IOException()
        assertTrue(repository.requestRecovery("persona@gaja.cl") is RecoverAccessResult.Error)
    }
}
