package com.example.planner.data.model

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test
import java.time.LocalDateTime

/**
 * Pruebas puras de RN-PLA-17: el disparo automático es exactamente
 * fechaHoraProgramada + 2 horas, solo para sesiones Pendiente con fecha, y la
 * duración planificada no participa.
 */
class SesionTransicionTest {

    private val programada = LocalDateTime.of(2026, 12, 21, 10, 0)

    @Test
    fun `dispara exactamente dos horas despues de la hora programada`() {
        val sesion = Sesion(actividadId = 1L, fechaHoraProgramada = programada)

        assertEquals(programada.plusHours(2), sesion.fechaHoraTransicionIncompleta())
    }

    @Test
    fun `la duracion planificada no altera el momento de la transicion`() {
        val sinDuracion = Sesion(actividadId = 1L, fechaHoraProgramada = programada)
        val conDuracionCorta = sinDuracion.copy(duracionPlanificadaMinutos = 30)
        val conDuracionLarga = sinDuracion.copy(duracionPlanificadaMinutos = 240)

        val esperado = programada.plusHours(2)
        assertEquals(esperado, sinDuracion.fechaHoraTransicionIncompleta())
        assertEquals(esperado, conDuracionCorta.fechaHoraTransicionIncompleta())
        assertEquals(esperado, conDuracionLarga.fechaHoraTransicionIncompleta())
    }

    @Test
    fun `sin fecha programada no se programa trabajo`() {
        val sesion = Sesion(actividadId = 1L, duracionPlanificadaMinutos = 60)

        assertNull(sesion.fechaHoraTransicionIncompleta())
    }

    @Test
    fun `solo las sesiones pendientes programan trabajo`() {
        for (estado in EstadoSesion.entries) {
            val sesion = Sesion(
                actividadId = 1L,
                fechaHoraProgramada = programada,
                estado = estado
            )
            if (estado == EstadoSesion.PENDIENTE) {
                assertEquals(programada.plusHours(2), sesion.fechaHoraTransicionIncompleta())
            } else {
                assertNull("No debe programar en estado $estado", sesion.fechaHoraTransicionIncompleta())
            }
        }
    }
}
