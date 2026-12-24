package com.example.planner.data.model

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test
import java.time.LocalDateTime

/**
 * Pruebas puras de RN-PLA-19/20: aviso 15 minutos después de la hora de fin
 * esperada y transición a INCOMPLETA 2 horas después del aviso mostrado.
 */
class SesionAvisoTest {

    private val finEsperado = LocalDateTime.of(2026, 12, 21, 11, 0)

    @Test
    fun `aviso se dispara exactamente 15 minutos despues de la hora de fin esperada`() {
        val sesion = Sesion(
            actividadId = 1L,
            estado = EstadoSesion.EN_MARCHA,
            horaFinEsperada = finEsperado
        )

        assertEquals(finEsperado.plusMinutes(15), sesion.fechaHoraAvisoFinalizacion())
    }

    @Test
    fun `no programa aviso sin hora de fin esperada o si ya hay un aviso pendiente`() {
        val enMarchaSinFin = Sesion(actividadId = 1L, estado = EstadoSesion.EN_MARCHA)
        val conAviso = Sesion(
            actividadId = 1L,
            estado = EstadoSesion.EN_MARCHA,
            horaFinEsperada = finEsperado,
            avisoFinalizacionEn = finEsperado.plusMinutes(15)
        )

        assertNull(enMarchaSinFin.fechaHoraAvisoFinalizacion())
        assertNull(conAviso.fechaHoraAvisoFinalizacion())
    }

    @Test
    fun `solo programa aviso para sesiones en marcha`() {
        for (estado in listOf(
            EstadoSesion.PENDIENTE,
            EstadoSesion.PAUSADA,
            EstadoSesion.FINALIZADA,
            EstadoSesion.INCOMPLETA
        )) {
            val sesion = Sesion(
                actividadId = 1L,
                estado = estado,
                horaFinEsperada = finEsperado
            )
            assertNull("No debe programar aviso en $estado", sesion.fechaHoraAvisoFinalizacion())
        }
    }

    @Test
    fun `incompleta por aviso se dispara exactamente 2 horas despues del aviso`() {
        val aviso = finEsperado.plusMinutes(15)
        val sesion = Sesion(
            actividadId = 1L,
            estado = EstadoSesion.EN_MARCHA,
            horaFinEsperada = finEsperado,
            avisoFinalizacionEn = aviso
        )

        assertEquals(aviso.plusHours(2), sesion.fechaHoraIncompletaPorAviso())
    }

    @Test
    fun `no programa incompleta por aviso sin aviso pendiente o si no esta en marcha`() {
        val sinAviso = Sesion(actividadId = 1L, estado = EstadoSesion.EN_MARCHA)
        val pausadaConAviso = Sesion(
            actividadId = 1L,
            estado = EstadoSesion.PAUSADA,
            avisoFinalizacionEn = finEsperado
        )

        assertNull(sinAviso.fechaHoraIncompletaPorAviso())
        assertNull(pausadaConAviso.fechaHoraIncompletaPorAviso())
    }
}
