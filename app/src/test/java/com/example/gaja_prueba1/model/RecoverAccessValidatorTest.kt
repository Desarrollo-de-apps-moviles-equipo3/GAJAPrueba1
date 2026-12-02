package com.example.gaja_prueba1.model

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class RecoverAccessValidatorTest {

    @Test
    fun vacio_o_solo_espacios_pide_correo() {
        assertEquals("Ingresa tu correo institucional", RecoverAccessValidator.validate(""))
        assertEquals("Ingresa tu correo institucional", RecoverAccessValidator.validate("   "))
    }

    @Test
    fun exige_la_direccion_completa_sin_espacios_internos() {
        for (email in listOf("juan perez", "juan@duoc", "galcala")) {
            assertEquals("Ingresa un correo válido", RecoverAccessValidator.validate(email))
        }
    }

    @Test
    fun valida_limite_del_servicio() {
        assertEquals("Máximo 120 caracteres", RecoverAccessValidator.validate("a".repeat(121) + "@gaja.cl"))
    }

    @Test
    fun conserva_correos_validos_con_espacios_externos() {
        assertNull(RecoverAccessValidator.validate("  galcala@duoc.cl  "))
    }
}
