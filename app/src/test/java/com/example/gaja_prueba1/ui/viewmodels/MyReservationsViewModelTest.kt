package com.example.gaja_prueba1.ui.viewmodels

import com.example.gaja_prueba1.data.remote.ReservationResponse
import com.example.gaja_prueba1.model.RemoteReservationsRepository
import com.example.gaja_prueba1.model.ReservationRules
import com.example.gaja_prueba1.testutil.MainDispatcherRule
import io.mockk.coEvery
import io.mockk.coVerify
import io.mockk.every
import io.mockk.mockk
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.test.advanceUntilIdle
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Rule
import org.junit.Test
import retrofit2.HttpException

@OptIn(ExperimentalCoroutinesApi::class)
class MyReservationsViewModelTest {
    @get:Rule
    val mainDispatcherRule = MainDispatcherRule()

    @Test
    fun carga_lista_y_regla_de_cancelacion_desde_el_repositorio() = runTest {
        val repository = mockk<RemoteReservationsRepository>()
        val reservation = reservation(id = 7, createdAt = "2026-11-20T10:00:00")
        coEvery { repository.listarPorUsuario("cadete@gaja.cl") } returns listOf(reservation)
        coEvery { repository.reglas() } returns ReservationRules(7, 4)
        val viewModel = MyReservationsViewModel(repository)

        viewModel.loadReservations("  cadete@gaja.cl  ")
        advanceUntilIdle()

        assertEquals(listOf(reservation), viewModel.reservations.value)
        assertEquals(4, viewModel.uiState.value.cancellationLimitHours)
        assertFalse(viewModel.uiState.value.isLoadingCancellationRules)
        assertNull(viewModel.uiState.value.error)
        coVerify(exactly = 1) { repository.listarPorUsuario("cadete@gaja.cl") }
    }

    @Test
    fun cancelacion_confirmada_actualiza_estado_y_muestra_confirmacion() = runTest {
        val repository = mockk<RemoteReservationsRepository>()
        val original = reservation(id = 8, status = "APROBADA")
        val cancelled = original.copy(estado = "CANCELADA")
        coEvery { repository.listarPorUsuario("cadete@gaja.cl") } returnsMany
                listOf(listOf(original), listOf(cancelled))
        coEvery { repository.reglas() } returns ReservationRules(7, 2)
        coEvery { repository.cancelarReserva(8, "cadete@gaja.cl") } returns cancelled
        val viewModel = MyReservationsViewModel(repository)

        viewModel.loadReservations("cadete@gaja.cl")
        advanceUntilIdle()
        viewModel.cancelReservation(8, "cadete@gaja.cl")
        advanceUntilIdle()

        assertEquals(listOf(cancelled), viewModel.reservations.value)
        assertEquals(true, viewModel.uiState.value.cancellationCompleted)
        assertEquals(cancelled, viewModel.uiState.value.cancelledReservation)
        coVerify(exactly = 1) { repository.cancelarReserva(8, "cadete@gaja.cl") }
    }

    @Test
    fun error_409_menciona_el_plazo_vigente_de_la_regla() = runTest {
        val repository = mockk<RemoteReservationsRepository>()
        val conflict = mockk<HttpException>()
        every { conflict.code() } returns 409
        coEvery { repository.listarPorUsuario("cadete@gaja.cl") } returns emptyList()
        coEvery { repository.reglas() } returns ReservationRules(7, 5)
        coEvery { repository.cancelarReserva(9, "cadete@gaja.cl") } throws conflict
        val viewModel = MyReservationsViewModel(repository)

        viewModel.loadReservations("cadete@gaja.cl")
        advanceUntilIdle()
        viewModel.cancelReservation(9, "cadete@gaja.cl")
        advanceUntilIdle()

        assertEquals(
            "No se puede cancelar: debes hacerlo con al menos 5 horas de anticipación.",
            viewModel.uiState.value.cancelError
        )
        assertFalse(viewModel.uiState.value.cancellationCompleted)
    }

    @Test
    fun ocultar_reserva_confirmada_la_quita_solo_de_la_lista_local() = runTest {
        val repository = mockk<RemoteReservationsRepository>()
        val reservation = reservation(id = 10, status = "RECHAZADA")
        coEvery { repository.listarPorUsuario("cadete@gaja.cl") } returns listOf(reservation)
        coEvery { repository.reglas() } returns ReservationRules(7, 2)
        coEvery { repository.ocultarParaUsuario(10, "cadete@gaja.cl") } returns reservation.copy(ocultaParaUsuario = true)
        val viewModel = MyReservationsViewModel(repository)

        viewModel.loadReservations("cadete@gaja.cl")
        advanceUntilIdle()
        viewModel.hideReservation(10, "cadete@gaja.cl")
        advanceUntilIdle()

        assertEquals(emptyList<ReservationResponse>(), viewModel.reservations.value)
        assertNull(viewModel.uiState.value.hideError)
        assertNull(viewModel.uiState.value.hidingReservationId)
        coVerify(exactly = 1) { repository.ocultarParaUsuario(10, "cadete@gaja.cl") }
    }

    private fun reservation(
        id: Long,
        status: String = "PENDIENTE",
        createdAt: String = "2026-11-27T09:00:00"
    ) = ReservationResponse(
        id = id,
        usuarioEmail = "cadete@gaja.cl",
        espacio = "Cancha A",
        fecha = "2026-11-28",
        horario = "09:00 - 10:00",
        motivo = "Entrenamiento",
        estado = status,
        creadaEn = createdAt
    )
}
