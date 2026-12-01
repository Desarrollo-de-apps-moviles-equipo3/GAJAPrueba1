package com.example.gaja_prueba1.model

import com.example.gaja_prueba1.data.remote.ReglasReservaDto
import com.example.gaja_prueba1.data.remote.CreateReservationRequest
import com.example.gaja_prueba1.data.remote.ReservationResponse
import com.example.gaja_prueba1.data.remote.ReservasApi
import io.mockk.coEvery
import io.mockk.coVerify
import io.mockk.mockk
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Test

class RemoteReservationsRepositoryTest {

    @Test
    fun reglas_remotas_se_convierten_al_modelo_de_la_app() = runTest {
        val api = mockk<ReservasApi>()
        coEvery { api.obtenerReglas() } returns ReglasReservaDto(
            maxDiasAdelante = 10,
            horasLimiteCancelacion = 3,
            horaApertura = 8,
            horaCierre = 23
        )

        val rules = RemoteReservationsRepository(api).reglas()

        assertEquals(ReservationRules(10, 3, 8, 23), rules)
    }

    @Test
    fun horarios_ocupados_se_devuelven_sin_duplicados() = runTest {
        val api = mockk<ReservasApi>()
        coEvery { api.horariosOcupados("2026-11-27", "Cancha A") } returns
            listOf("09:00 - 10:00", "09:00 - 10:00", "11:00 - 12:00")

        val occupied = RemoteReservationsRepository(api)
            .horariosOcupados("2026-11-27", "Cancha A")

        assertEquals(setOf("09:00 - 10:00", "11:00 - 12:00"), occupied)
    }

    @Test
    fun crear_cancelar_y_ocultar_delegan_las_operaciones_al_api() = runTest {
        val api = mockk<ReservasApi>()
        val request = CreateReservationRequest(
            usuarioEmail = "cadete@gaja.cl",
            espacio = "Cancha A",
            fecha = "2026-11-28",
            horario = "09:00 - 11:00",
            motivo = "Entrenamiento"
        )
        val creada = reserva(20, "PENDIENTE")
        val cancelada = reserva(20, "CANCELADA")
        val oculta = cancelada.copy(ocultaParaUsuario = true)
        coEvery { api.crearReserva(request) } returns creada
        coEvery { api.cancelarReserva(20, "cadete@gaja.cl") } returns cancelada
        coEvery { api.ocultarParaUsuario(20, "cadete@gaja.cl") } returns oculta
        val repository = RemoteReservationsRepository(api)

        assertEquals(creada, repository.crearReserva(request))
        assertEquals(cancelada, repository.cancelarReserva(20, "cadete@gaja.cl"))
        assertEquals(oculta, repository.ocultarParaUsuario(20, "cadete@gaja.cl"))

        coVerify(exactly = 1) { api.crearReserva(request) }
        coVerify(exactly = 1) { api.cancelarReserva(20, "cadete@gaja.cl") }
        coVerify(exactly = 1) { api.ocultarParaUsuario(20, "cadete@gaja.cl") }
    }

    private fun reserva(id: Long, estado: String) = ReservationResponse(
        id = id,
        usuarioEmail = "cadete@gaja.cl",
        espacio = "Cancha A",
        fecha = "2026-11-28",
        horario = "09:00 - 11:00",
        motivo = "Entrenamiento",
        estado = estado,
        creadaEn = "2026-11-27T10:00:00"
    )
}
