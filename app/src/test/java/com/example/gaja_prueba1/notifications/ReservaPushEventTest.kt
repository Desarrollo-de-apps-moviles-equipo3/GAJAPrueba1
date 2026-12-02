package com.example.gaja_prueba1.notifications

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class ReservaPushEventTest {

    private val data = mapOf(
        "alertaId" to "31",
        "tipo" to "RECORDATORIO",
        "vinculo" to "sesion-actual",
        "vigenteHasta" to "3000"
    )

    @Test
    fun aceptaUnAvisoVigenteDelVinculoActual() {
        assertEquals(
            ReservaPushEvent(31, ReservaPushTipo.RECORDATORIO, 3000),
            ReservaPushEvent.forBinding(data, "sesion-actual", 2000)
        )
    }

    @Test
    fun descartaUnAvisoDeLaCuentaAnterior() {
        assertNull(ReservaPushEvent.forBinding(data, "sesion-nueva", 2000))
    }

    @Test
    fun descartaUnAvisoAlVencerLaVentanaDeEntrega() {
        assertNull(ReservaPushEvent.forBinding(data, "sesion-actual", 3000))
    }
}
