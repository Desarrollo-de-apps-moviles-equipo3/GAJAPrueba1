package com.example.gaja_prueba1.model

import java.util.Calendar
import java.util.TimeZone
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class ReportPeriodTest {

    // Miércoles 2 de diciembre de 2026, 12:00 hora de Santiago.
    private val now = Calendar.getInstance(TimeZone.getTimeZone("America/Santiago")).apply {
        clear()
        set(2026, Calendar.DECEMBER, 2, 12, 0)
    }.timeInMillis

    @Test
    fun calcula_el_rango_de_cada_periodo() {
        assertNull(ReportPeriod.TODOS.range(now))
        assertEquals("2026-12-02" to "2026-12-02", ReportPeriod.DIARIO.range(now))
        assertEquals("2026-11-30" to "2026-12-06", ReportPeriod.SEMANAL.range(now))
        assertEquals("2026-12-01" to "2026-12-31", ReportPeriod.MENSUAL.range(now))
        assertEquals("2026-01-01" to "2026-12-31", ReportPeriod.ANUAL.range(now))
    }

    @Test
    fun contains_filtra_por_fecha() {
        assertTrue(ReportPeriod.TODOS.contains("2020-01-01", now))
        assertTrue(ReportPeriod.MENSUAL.contains("2026-12-15", now))
        assertFalse(ReportPeriod.MENSUAL.contains("2026-11-30", now))
        assertFalse(ReportPeriod.SEMANAL.contains("2026-12-07", now))
    }
}