package com.example.planner.data.model

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.time.LocalDate
import java.time.LocalDateTime
import java.time.LocalTime

/**
 * Pruebas puras de los avisos de vencimiento de Actividad: momento exacto de
 * vencimiento, avisos que corresponden según fecha/hora límite y hora actual,
 * omisión de disparos pasados, exclusión de COMPLETADAS, nombres únicos y
 * textos de notificación.
 */
class ActividadVencimientoTest {

    private val fecha = LocalDate.of(2026, 12, 22)
    private val hora = LocalTime.of(10, 0)
    private val vencimiento = LocalDateTime.of(fecha, hora)

    private fun actividad(
        fechaLimite: LocalDate? = fecha,
        horaLimite: LocalTime? = null,
        estado: EstadoActividad = EstadoActividad.PENDIENTE
    ) = Actividad(
        nombre = "Informe de laboratorio",
        tipo = TipoActividad.TAREA,
        fechaLimite = fechaLimite,
        horaLimite = horaLimite,
        prioridad = PrioridadActividad.MEDIA,
        estado = estado
    )

    @Test
    fun `con hora limite el momento de vencimiento es fecha mas hora`() {
        assertEquals(vencimiento, actividad(horaLimite = hora).momentoVencimiento())
    }

    @Test
    fun `sin hora limite el vencimiento es al final del dia 23 59 59`() {
        assertEquals(
            LocalDateTime.of(fecha, LocalTime.of(23, 59, 59)),
            actividad().momentoVencimiento()
        )
    }

    @Test
    fun `sin fecha limite no hay momento de vencimiento`() {
        assertNull(actividad(fechaLimite = null).momentoVencimiento())
    }

    @Test
    fun `con hora programa 24h 12h 15min y vencida en sus momentos exactos`() {
        val ahora = vencimiento.minusDays(2)

        val avisos = actividad(horaLimite = hora).avisosVencimientoProgramables(ahora)

        assertEquals(
            listOf(
                TipoAvisoActividad.VEINTICUATRO_HORAS to vencimiento.minusHours(24),
                TipoAvisoActividad.DOCE_HORAS to vencimiento.minusHours(12),
                TipoAvisoActividad.QUINCE_MINUTOS to vencimiento.minusMinutes(15),
                TipoAvisoActividad.VENCIDA to vencimiento
            ),
            avisos.map { it.tipo to it.fechaHoraDisparo }
        )
        assertTrue(avisos.all { it.fechaLimite == fecha && it.horaLimite == hora })
    }

    @Test
    fun `sin hora programa 24h 12h y vencida pero nunca 15min`() {
        val ahora = vencimiento.minusDays(2)

        val avisos = actividad(horaLimite = null).avisosVencimientoProgramables(ahora)

        assertEquals(
            listOf(
                TipoAvisoActividad.VEINTICUATRO_HORAS to
                    LocalDateTime.of(fecha.minusDays(1), LocalTime.of(23, 59, 59)),
                TipoAvisoActividad.DOCE_HORAS to
                    LocalDateTime.of(fecha, LocalTime.of(11, 59, 59)),
                TipoAvisoActividad.VENCIDA to
                    LocalDateTime.of(fecha, LocalTime.of(23, 59, 59))
            ),
            avisos.map { it.tipo to it.fechaHoraDisparo }
        )
    }

    @Test
    fun `vence manana omite las 24h ya pasadas y programa 12h 15min y vencida`() {
        // Vencimiento 22/12 10:00; ahora 21/12 12:00 -> 24h (21/12 10:00) ya
        // pasó, pero 12h (21/12 22:00), 15min y vencida siguen siendo futuros.
        val ahora = LocalDateTime.of(2026, 12, 21, 12, 0)

        val avisos = actividad(horaLimite = hora).avisosVencimientoProgramables(ahora)

        assertEquals(
            listOf(
                TipoAvisoActividad.DOCE_HORAS to vencimiento.minusHours(12),
                TipoAvisoActividad.QUINCE_MINUTOS to vencimiento.minusMinutes(15),
                TipoAvisoActividad.VENCIDA to vencimiento
            ),
            avisos.map { it.tipo to it.fechaHoraDisparo }
        )
    }

    @Test
    fun `un disparo igual a ahora si se incluye`() {
        val ahora = vencimiento.minusHours(24)

        val avisos = actividad(horaLimite = hora).avisosVencimientoProgramables(ahora)

        assertEquals(4, avisos.size)
        assertEquals(
            TipoAvisoActividad.VEINTICUATRO_HORAS to ahora,
            avisos.first().tipo to avisos.first().fechaHoraDisparo
        )
    }

    @Test
    fun `una actividad ya vencida no programa ningun aviso`() {
        val ahora = vencimiento.plusMinutes(1)

        assertTrue(
            actividad(horaLimite = hora).avisosVencimientoProgramables(ahora).isEmpty()
        )
    }

    @Test
    fun `actividad completada o sin fecha no programa ninguno`() {
        val ahora = vencimiento.minusDays(2)

        assertTrue(
            actividad(horaLimite = hora, estado = EstadoActividad.COMPLETADA)
                .avisosVencimientoProgramables(ahora)
                .isEmpty()
        )
        assertTrue(
            actividad(fechaLimite = null)
                .avisosVencimientoProgramables(ahora)
                .isEmpty()
        )
    }

    @Test
    fun `los nombres unicos usan el prefijo activ y el tipo`() {
        assertEquals(
            listOf(
                "activ_24h_7",
                "activ_12h_7",
                "activ_15min_7",
                "activ_vencida_7"
            ),
            TipoAvisoActividad.entries.map { nombreUnicoAvisoActividad(7L, it) }
        )
    }

    @Test
    fun `textos de notificacion exactos por tipo`() {
        val nombre = "Informe final"
        assertEquals(
            "Vence en 24 horas: $nombre",
            TipoAvisoActividad.VEINTICUATRO_HORAS.textoNotificacion(nombre)
        )
        assertEquals(
            "Vence en 12 horas: $nombre",
            TipoAvisoActividad.DOCE_HORAS.textoNotificacion(nombre)
        )
        assertEquals(
            "En 15 minutos: $nombre",
            TipoAvisoActividad.QUINCE_MINUTOS.textoNotificacion(nombre)
        )
        assertEquals(
            "Venció: $nombre",
            TipoAvisoActividad.VENCIDA.textoNotificacion(nombre)
        )
    }
}
