package com.example.planner.data.preferencias

import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class ModoTemaTest {

    @Test
    fun `automatico sigue el tema del sistema`() {
        assertTrue(ModoTema.AUTOMATICO.esOscuro(sistemaOscuro = true))
        assertFalse(ModoTema.AUTOMATICO.esOscuro(sistemaOscuro = false))
    }

    @Test
    fun `claro y oscuro ignoran el tema del sistema`() {
        assertFalse(ModoTema.CLARO.esOscuro(sistemaOscuro = true))
        assertFalse(ModoTema.CLARO.esOscuro(sistemaOscuro = false))
        assertTrue(ModoTema.OSCURO.esOscuro(sistemaOscuro = true))
        assertTrue(ModoTema.OSCURO.esOscuro(sistemaOscuro = false))
    }
}
