package com.example.planner.data.model

import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import java.time.LocalDateTime

/**
 * Pruebas puras de la regla de superposición entre sesiones programadas.
 * Los intervalos se tratan como semiabiertos [inicio, fin): tocar el borde
 * (una termina justo cuando empieza la otra) NO es superposición.
 */
class SesionReglasTest {

    private fun sesion(
        inicio: LocalDateTime?,
        duracion: Int?
    ) = Sesion(
        actividadId = 1L,
        fechaHoraProgramada = inicio,
        duracionPlanificadaMinutos = duracion
    )

    private val base = LocalDateTime.of(2026, 12, 21, 10, 0)

    @Test
    fun `dos sesiones con intervalos parcialmente solapados se superponen`() {
        val a = sesion(base, 60) // 10:00 - 11:00
        val b = sesion(base.plusMinutes(30), 60) // 10:30 - 11:30
        assertTrue(a.seSuperponeCon(b))
        assertTrue(b.seSuperponeCon(a))
    }

    @Test
    fun `una sesion contenida dentro de otra se superpone`() {
        val larga = sesion(base, 90) // 10:00 - 11:30
        val corta = sesion(base.plusMinutes(15), 30) // 10:15 - 10:45
        assertTrue(larga.seSuperponeCon(corta))
        assertTrue(corta.seSuperponeCon(larga))
    }

    @Test
    fun `una sesion que termina justo cuando empieza la otra no se superpone`() {
        val a = sesion(base, 60) // 10:00 - 11:00
        val b = sesion(base.plusMinutes(60), 30) // 11:00 - 11:30
        assertFalse(a.seSuperponeCon(b))
        assertFalse(b.seSuperponeCon(a))
    }

    @Test
    fun `sesiones en dias distintos no se superponen`() {
        val a = sesion(base, 60)
        val b = sesion(base.plusDays(1), 60)
        assertFalse(a.seSuperponeCon(b))
    }

    @Test
    fun `sin fecha programada no se superpone con nada`() {
        val sinFecha = sesion(null, 60)
        val conFecha = sesion(base, 60)
        assertFalse(sinFecha.seSuperponeCon(conFecha))
        assertFalse(conFecha.seSuperponeCon(sinFecha))
    }

    @Test
    fun `sin duracion planificada no se superpone con nada`() {
        val sinDuracion = sesion(base, null)
        val conDuracion = sesion(base, 60)
        assertFalse(sinDuracion.seSuperponeCon(conDuracion))
        assertFalse(conDuracion.seSuperponeCon(sinDuracion))
    }

    @Test
    fun `una duracion no positiva no ocupa intervalo`() {
        val cero = sesion(base, 0)
        val conDuracion = sesion(base, 60)
        assertFalse(cero.seSuperponeCon(conDuracion))
        assertFalse(conDuracion.seSuperponeCon(cero))
    }
}
