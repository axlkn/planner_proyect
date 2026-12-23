package com.example.planner.data.model

import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import java.time.LocalDate

/**
 * Pruebas de la condición temporal "Vencida".
 * Se pasa "hoy" explícitamente para que el resultado no dependa de la fecha
 * en que se ejecuten las pruebas.
 */
class ActividadReglasTest {

    private val hoy = LocalDate.of(2026, 12, 21)

    private fun actividad(
        fechaLimite: LocalDate?,
        estado: EstadoActividad = EstadoActividad.PENDIENTE
    ) = Actividad(
        nombre = "Actividad de prueba",
        tipo = TipoActividad.TAREA,
        fechaLimite = fechaLimite,
        prioridad = PrioridadActividad.MEDIA,
        estado = estado
    )

    @Test
    fun `fecha limite pasada y pendiente es vencida`() {
        assertTrue(actividad(hoy.minusDays(1), EstadoActividad.PENDIENTE).estaVencida(hoy))
    }

    @Test
    fun `fecha limite pasada y en progreso es vencida`() {
        assertTrue(actividad(hoy.minusDays(1), EstadoActividad.EN_PROGRESO).estaVencida(hoy))
    }

    @Test
    fun `actividad completada nunca es vencida aunque la fecha haya pasado`() {
        assertFalse(actividad(hoy.minusDays(30), EstadoActividad.COMPLETADA).estaVencida(hoy))
    }

    @Test
    fun `el mismo dia de la fecha limite todavia no esta vencida`() {
        assertFalse(actividad(hoy, EstadoActividad.PENDIENTE).estaVencida(hoy))
    }

    @Test
    fun `fecha limite futura no esta vencida`() {
        assertFalse(actividad(hoy.plusDays(1), EstadoActividad.PENDIENTE).estaVencida(hoy))
    }

    @Test
    fun `sin fecha limite no esta vencida`() {
        assertFalse(actividad(null, EstadoActividad.PENDIENTE).estaVencida(hoy))
    }
}
