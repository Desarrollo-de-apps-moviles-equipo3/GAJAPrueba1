package com.example.gaja_prueba1.model

import com.example.gaja_prueba1.data.remote.AgendaReservaDto
import com.example.gaja_prueba1.data.remote.CalendarBookingsApi
import com.example.gaja_prueba1.data.remote.ReservaDto
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Test

class BookingsRepositoryTest {

    private fun reserva(id: Long, estado: String, horario: String = "08:00 - 10:00") = ReservaDto(
        id = id, usuarioEmail = "cadete@gaja.cl", espacio = "Cancha 1", fecha = "2026-11-26",
        horario = horario, motivo = "Entrenamiento", estado = estado
    )

    private class FakeApi(val items: List<ReservaDto>) : CalendarBookingsApi {
        override suspend fun agenda(desde: String, hasta: String) = items
            .filter { it.estado.uppercase() in setOf("PENDIENTE", "APROBADA") }
            .map { AgendaReservaDto(it.espacio, it.fecha, it.horario) }

        override suspend fun listarPorUsuario(email: String) = items
    }

    @Test
    fun solo_las_reservas_pendientes_y_aprobadas_ocupan_horario() = runBlocking {
        val api = FakeApi(
            listOf(
                reserva(1, "PENDIENTE"),
                reserva(2, "APROBADA", "10:00 - 12:00"),
                reserva(3, "RECHAZADA", "12:00 - 14:00"),
                reserva(4, "CANCELADA", "14:00 - 16:00")
            )
        )
        val active = RemoteBookingsRepository(api).getActive()
        assertEquals(listOf("08:00 - 10:00", "10:00 - 12:00"), active.map { it.timeSlot })
    }

    @Test
    fun convierte_la_reserva_del_servicio_en_un_horario_ocupado() = runBlocking {
        val booking = RemoteBookingsRepository(FakeApi(listOf(reserva(1, "aprobada")))).getActive().single()
        // La agenda entrega solo espacio, fecha y horario; no incluye el motivo.
        assertEquals(Booking("Cancha 1", "2026-11-26", "08:00 - 10:00", ""), booking)
    }
}
