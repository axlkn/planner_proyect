package com.example.planner.ui.components

import org.junit.Assert.assertEquals
import org.junit.Test

/** Verifica las bandas de mensaje de la barra de progreso grande. */
class BarraProgresoMensajeTest {

    @Test
    fun `mensaje por bandas de avance`() {
        assertEquals("Aún sin empezar", mensajeProgreso(-5))
        assertEquals("Aún sin empezar", mensajeProgreso(0))
        assertEquals("¡Buen comienzo!", mensajeProgreso(1))
        assertEquals("¡Buen comienzo!", mensajeProgreso(24))
        assertEquals("Vas avanzando", mensajeProgreso(25))
        assertEquals("Vas avanzando", mensajeProgreso(49))
        assertEquals("¡Ya pasaste la mitad!", mensajeProgreso(50))
        assertEquals("¡Ya pasaste la mitad!", mensajeProgreso(74))
        assertEquals("¡Casi listo!", mensajeProgreso(75))
        assertEquals("¡Casi listo!", mensajeProgreso(99))
        assertEquals("¡Completado!", mensajeProgreso(100))
        assertEquals("¡Completado!", mensajeProgreso(150))
    }
}
