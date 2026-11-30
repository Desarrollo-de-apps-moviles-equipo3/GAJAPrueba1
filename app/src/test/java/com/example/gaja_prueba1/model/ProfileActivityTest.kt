package com.example.gaja_prueba1.model

import com.example.gaja_prueba1.data.remote.ReservationResponse
import java.util.GregorianCalendar
import java.util.TimeZone
import org.junit.Assert.assertEquals
import org.junit.Test

class ProfileActivityTest {

    @Test
    fun cuenta_solo_reservas_visibles_y_distingue_usadas_por_hora_de_termino() {
        val now = GregorianCalendar(TimeZone.getTimeZone("America/Santiago")).apply {
            clear()
            set(2026, 10, 30, 12, 0)
        }.timeInMillis
        val reservations = listOf(
            reservation(1, "APROBADA", "11:00 - 12:00"),
            reservation(2, "APROBADA", "12:00 - 13:00"),
            reservation(3, "CANCELADA", "13:00 - 14:00"),
            reservation(4, "RECHAZADA", "09:00 - 10:00"),
            reservation(5, "PENDIENTE", "08:00 - 09:00"),
            reservation(6, "APROBADA", "horario previo inválido"),
            reservation(7, "PASADA", "08:00 - 09:00"),
            reservation(8, "CANCELADA", "15:00 - 16:00").copy(ocultaParaUsuario = true)
        )

        val activity = ProfileActivity.from(reservations, now)

        assertEquals(7, activity.requests)
        assertEquals(2, activity.used)
        assertEquals(1, activity.cancelled)
        assertEquals(1, activity.rejected)
        assertEquals(listOf(3L, 1L, 4L, 7L), activity.history.map { it.reservation.id })
    }

    private fun reservation(id: Long, state: String, slot: String) = ReservationResponse(
        id, "usuario@gaja.cl", "Cancha 1", "2026-11-30", slot, "Entrenamiento", state, ""
    )
}
