package com.example.gaja_prueba1.model

import com.example.gaja_prueba1.data.remote.BloqueoDto
import java.util.Calendar
import java.util.GregorianCalendar
import java.util.TimeZone
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Test

class SpaceSearchAvailabilityTest {
    private val field = Space("a", "Cancha A", "Fútbol", "", 12, true, "#2F6B4F")
    private val closed = field.copy(id = "b", name = "Cancha B", available = false)

    @Test
    fun solo_cuenta_horarios_futuros_que_no_se_cruzan_con_reservas_ni_bloqueos() = runBlocking {
        val search = SpaceSearchAvailability(
            rules = { ReservationRules(7, 2, openingHour = 8, closingHour = 12) },
            blocks = { listOf(BloqueoDto(1, "a", "2026-11-30", "10:30 - 11:15")) },
            occupied = { date, space ->
                assertEquals("Cancha A", space)
                if (date == "2026-11-30") setOf("09:00 - 10:00") else emptySet()
            }
        )
        val now = chileTime(Calendar.NOVEMBER, 30, 8)

        assertEquals(
            emptyMap<String, String>(),
            search.firstAvailableDays(listOf(field, closed), AvailabilityPeriod.Today, BookingSeason.All, now)
        )
        assertEquals(
            mapOf("a" to "2026-12-01"),
            search.firstAvailableDays(listOf(field, closed), AvailabilityPeriod.ThisWeek, BookingSeason.All, now)
        )
    }

    @Test
    fun esta_semana_termina_el_domingo_y_cualquier_dia_respeta_el_plazo() {
        val now = chileTime(Calendar.NOVEMBER, 29, 10)
        assertEquals(listOf("2026-11-29"), bookingDays(AvailabilityPeriod.ThisWeek, BookingSeason.All, 7, now))
        assertEquals(
            listOf("2026-11-29", "2026-11-30", "2026-12-01"),
            bookingDays(AvailabilityPeriod.AnyDay, BookingSeason.All, 2, now)
        )
    }

    @Test
    fun selecciona_solo_fechas_de_la_epoca_traspasando_el_cambio_de_mes() {
        val now = chileTime(Calendar.FEBRUARY, 28, 10)
        assertEquals(
            listOf("2026-03-01", "2026-03-02"),
            bookingDays(AvailabilityPeriod.AnyDay, BookingSeason.AutumnWinter, 2, now)
        )
        assertEquals(
            listOf("2026-02-28"),
            bookingDays(AvailabilityPeriod.AnyDay, BookingSeason.SpringSummer, 2, now)
        )
    }

    private fun chileTime(month: Int, day: Int, hour: Int): Long =
        GregorianCalendar(TimeZone.getTimeZone("America/Santiago")).apply {
            clear()
            set(2026, month, day, hour, 0)
        }.timeInMillis
}
