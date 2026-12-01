package com.example.gaja_prueba1.validation

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.util.Calendar

class ReservationValidatorTest {

    @Test
    fun fecha_pasada_se_rechaza_y_hoy_se_acepta() {
        val today = Calendar.getInstance().apply {
            set(Calendar.HOUR_OF_DAY, 12)
            set(Calendar.MINUTE, 0)
            set(Calendar.SECOND, 0)
            set(Calendar.MILLISECOND, 0)
        }
        val yesterday = (today.clone() as Calendar).apply { add(Calendar.DAY_OF_YEAR, -1) }
        val todayStart = ReservationValidator.startOfDay(today.timeInMillis).timeInMillis

        assertEquals(
            "La fecha no puede ser pasada",
            ReservationValidator.validateDate(yesterday.timeInMillis, today.timeInMillis)
        )
        assertNull(ReservationValidator.validateDate(todayStart, today.timeInMillis))
    }

    @Test
    fun fecha_mas_alla_del_limite_se_rechaza() {
        val now = Calendar.getInstance().timeInMillis
        val tooLate = (ReservationValidator.startOfDay(now)).apply {
            add(Calendar.DAY_OF_YEAR, ReservationValidator.MAX_DAYS_AHEAD + 1)
        }.timeInMillis

        assertEquals(
            "Solo puedes reservar hasta ${ReservationValidator.MAX_DAYS_AHEAD} días adelante",
            ReservationValidator.validateDate(tooLate, now)
        )
    }

    @Test
    fun fecha_nula_se_rechaza_y_el_ultimo_dia_permitido_se_acepta() {
        val now = Calendar.getInstance().apply {
            set(Calendar.HOUR_OF_DAY, 12)
            set(Calendar.MINUTE, 0)
            set(Calendar.SECOND, 0)
            set(Calendar.MILLISECOND, 0)
        }
        val lastAllowed = (ReservationValidator.startOfDay(now.timeInMillis)).apply {
            add(Calendar.DAY_OF_YEAR, ReservationValidator.MAX_DAYS_AHEAD)
        }.timeInMillis

        assertEquals("Selecciona una fecha", ReservationValidator.validateDate(null, now.timeInMillis))
        assertNull(ReservationValidator.validateDate(lastAllowed, now.timeInMillis))
    }

    @Test
    fun fecha_respeta_el_limite_configurable_recibido_del_servidor() {
        val now = Calendar.getInstance().timeInMillis
        val allowed = ReservationValidator.startOfDay(now).apply { add(Calendar.DAY_OF_YEAR, 3) }
        val rejected = ReservationValidator.startOfDay(now).apply { add(Calendar.DAY_OF_YEAR, 4) }

        assertNull(ReservationValidator.validateDate(allowed.timeInMillis, now, maxDaysAhead = 3))
        assertEquals(
            "Solo puedes reservar hasta 3 días adelante",
            ReservationValidator.validateDate(rejected.timeInMillis, now, maxDaysAhead = 3)
        )
    }

    @Test
    fun motivo_debe_tener_el_minimo_de_caracteres() {
        assertEquals(
            "El motivo es obligatorio",
            ReservationValidator.validateReason("   ")
        )
        assertEquals(
            "Describe el motivo (mínimo ${ReservationValidator.MIN_REASON_LENGTH} caracteres)",
            ReservationValidator.validateReason("Corto")
        )
        assertNull(ReservationValidator.validateReason("Entrenamiento"))
    }

    @Test
    fun rango_horario_se_formatea_y_detecta_solapamientos() {
        assertEquals("08:00 - 11:00", ReservationValidator.formatHourSlot(8, 3))
        assertTrue(ReservationValidator.overlaps("08:00 - 11:00", "10:00 - 12:00"))
        assertFalse(ReservationValidator.overlaps("08:00 - 10:00", "10:00 - 12:00"))
    }

    @Test
    fun duracion_rechaza_intervalo_invertido_o_mal_formado() {
        assertEquals(3, ReservationValidator.durationHours("08:00 - 11:00"))
        assertNull(ReservationValidator.durationHours("11:00 - 08:00"))
        assertNull(ReservationValidator.durationHours("horario inválido"))
    }

    @Test
    fun intervalos_mal_formados_no_se_consideran_solapados() {
        assertFalse(ReservationValidator.overlaps("texto", "08:00 - 09:00"))
        assertFalse(ReservationValidator.overlaps("08:00 - 09:00", "texto"))
    }
}
