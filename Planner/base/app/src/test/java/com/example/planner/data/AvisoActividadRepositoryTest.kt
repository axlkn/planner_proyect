package com.example.planner.data

import com.example.planner.data.model.Actividad
import com.example.planner.data.model.AvisoVencimientoActividad
import com.example.planner.data.model.EstadoActividad
import com.example.planner.data.model.PrioridadActividad
import com.example.planner.data.model.TipoActividad
import com.example.planner.data.model.TipoAvisoActividad
import com.example.planner.viewmodel.FakeActividadDao
import com.example.planner.viewmodel.FakeBloqueDeClaseDao
import com.example.planner.viewmodel.FakeCicloDao
import com.example.planner.viewmodel.FakeCursoDao
import com.example.planner.viewmodel.FakeDisponibilidadExcepcionDao
import com.example.planner.viewmodel.FakeDisponibilidadHabitualDao
import com.example.planner.viewmodel.FakePlannerDatabase
import com.example.planner.viewmodel.FakeSesionDao
import com.example.planner.viewmodel.FakeSubtareaDao
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertThrows
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import java.time.LocalDate
import java.time.LocalDateTime
import java.time.LocalTime

/**
 * Pruebas JVM de la programación/cancelación centralizada de los avisos de
 * vencimiento de Actividad en el repositorio, y de las guardas que aplica el
 * Worker al releer la actividad.
 */
class AvisoActividadRepositoryTest {

    private lateinit var db: FakePlannerDatabase
    private lateinit var programador: FakeProgramadorAvisoActividad
    private lateinit var repositorio: PlannerRepository

    private val fecha = LocalDate.of(2026, 12, 22)
    private val hora = LocalTime.of(10, 0)
    private val vencimiento = LocalDateTime.of(fecha, hora)
    private val ahora = LocalDateTime.of(2026, 12, 20, 9, 0)

    @Before
    fun setUp() {
        db = FakePlannerDatabase()
        programador = FakeProgramadorAvisoActividad()
        repositorio = PlannerRepository(
            FakeCicloDao(db),
            FakeCursoDao(db),
            FakeActividadDao(db),
            FakeSubtareaDao(db),
            FakeSesionDao(db),
            FakeDisponibilidadHabitualDao(db),
            FakeDisponibilidadExcepcionDao(db),
            FakeBloqueDeClaseDao(db),
            programadorAvisoActividad = programador
        )
    }

    private fun actividad(
        nombre: String = "Informe",
        fechaLimite: LocalDate? = fecha,
        horaLimite: LocalTime? = hora,
        estado: EstadoActividad = EstadoActividad.PENDIENTE
    ) = Actividad(
        nombre = nombre,
        tipo = TipoActividad.TAREA,
        fechaLimite = fechaLimite,
        horaLimite = horaLimite,
        prioridad = PrioridadActividad.MEDIA,
        estado = estado
    )

    private fun programadosDe(id: Long): Map<TipoAvisoActividad, LocalDateTime> =
        programador.programados
            .filterKeys { it.first == id }
            .mapKeys { it.key.second }

    // -------------------------------------------------------- Programación

    @Test
    fun `crear actividad futura con hora programa los cuatro avisos exactos`() = runBlocking {
        val id = repositorio.insertActividad(actividad(), ahora)

        assertEquals(
            mapOf(
                TipoAvisoActividad.VEINTICUATRO_HORAS to vencimiento.minusHours(24),
                TipoAvisoActividad.DOCE_HORAS to vencimiento.minusHours(12),
                TipoAvisoActividad.QUINCE_MINUTOS to vencimiento.minusMinutes(15),
                TipoAvisoActividad.VENCIDA to vencimiento
            ),
            programadosDe(id)
        )
        assertTrue(id in programador.canceladas)
    }

    @Test
    fun `crear actividad sin hora programa solo 24h 12h y vencida`() = runBlocking {
        val id = repositorio.insertActividad(actividad(horaLimite = null), ahora)

        assertEquals(
            setOf(
                TipoAvisoActividad.VEINTICUATRO_HORAS,
                TipoAvisoActividad.DOCE_HORAS,
                TipoAvisoActividad.VENCIDA
            ),
            programadosDe(id).keys
        )
    }

    @Test
    fun `crear actividad sin fecha o completada cancela y no programa nada`() = runBlocking {
        val sinFecha = repositorio.insertActividad(
            actividad(fechaLimite = null, horaLimite = null),
            ahora
        )
        val completada = repositorio.insertActividad(
            actividad(estado = EstadoActividad.COMPLETADA),
            ahora
        )

        assertTrue(programadosDe(sinFecha).isEmpty())
        assertTrue(programadosDe(completada).isEmpty())
        assertTrue(sinFecha in programador.canceladas)
        assertTrue(completada in programador.canceladas)
    }

    @Test
    fun `si vence manana omite las 24h pasadas`() = runBlocking {
        // Vencimiento 22/12 10:00; ahora 21/12 12:00 -> 24h (21/12 10:00) ya
        // pasó, pero 12h, 15min y vencida siguen siendo futuros.
        val ahoraCerca = LocalDateTime.of(2026, 12, 21, 12, 0)

        val id = repositorio.insertActividad(actividad(), ahoraCerca)

        assertEquals(
            mapOf(
                TipoAvisoActividad.DOCE_HORAS to vencimiento.minusHours(12),
                TipoAvisoActividad.QUINCE_MINUTOS to vencimiento.minusMinutes(15),
                TipoAvisoActividad.VENCIDA to vencimiento
            ),
            programadosDe(id)
        )
    }

    @Test
    fun `una actividad ya vencida no programa avisos`() = runBlocking {
        val id = repositorio.insertActividad(actividad(), vencimiento.plusMinutes(1))

        assertTrue(programadosDe(id).isEmpty())
        assertTrue(id in programador.canceladas)
    }

    // ------------------------------------------------- Reprogramación/edición

    @Test
    fun `editar fecha y hora cancela los cuatro y reprograma los nuevos`() = runBlocking {
        val id = repositorio.insertActividad(actividad(horaLimite = null), ahora)
        val guardada = db.actividades.value.first { it.id == id }
        val nuevaFecha = fecha.plusDays(1)
        val nuevaHora = LocalTime.of(18, 30)
        val nuevoVencimiento = LocalDateTime.of(nuevaFecha, nuevaHora)

        repositorio.updateActividad(
            guardada.copy(fechaLimite = nuevaFecha, horaLimite = nuevaHora),
            ahora
        )

        assertEquals(
            mapOf(
                TipoAvisoActividad.VEINTICUATRO_HORAS to nuevoVencimiento.minusHours(24),
                TipoAvisoActividad.DOCE_HORAS to nuevoVencimiento.minusHours(12),
                TipoAvisoActividad.QUINCE_MINUTOS to nuevoVencimiento.minusMinutes(15),
                TipoAvisoActividad.VENCIDA to nuevoVencimiento
            ),
            programadosDe(id)
        )
        assertTrue(programador.canceladas.count { it == id } >= 2)
    }

    @Test
    fun `marcar completada cancela inmediatamente los cuatro avisos`() = runBlocking {
        val id = repositorio.insertActividad(actividad(), ahora)
        val guardada = db.actividades.value.first { it.id == id }

        repositorio.updateActividad(
            guardada.copy(estado = EstadoActividad.COMPLETADA),
            ahora
        )

        assertTrue(programadosDe(id).isEmpty())
        assertEquals(EstadoActividad.COMPLETADA, db.actividades.value.first { it.id == id }.estado)
    }

    @Test
    fun `volver a pendiente una completada reprograma sus avisos futuros`() = runBlocking {
        val id = repositorio.insertActividad(
            actividad(estado = EstadoActividad.COMPLETADA),
            ahora
        )
        val guardada = db.actividades.value.first { it.id == id }

        repositorio.updateActividad(
            guardada.copy(estado = EstadoActividad.PENDIENTE),
            ahora
        )

        assertEquals(4, programadosDe(id).size)
    }

    @Test
    fun `quitar la fecha y la hora cancela todos los avisos`() = runBlocking {
        val id = repositorio.insertActividad(actividad(), ahora)
        val guardada = db.actividades.value.first { it.id == id }

        repositorio.updateActividad(
            guardada.copy(fechaLimite = null, horaLimite = null),
            ahora
        )

        assertTrue(programadosDe(id).isEmpty())
        assertNull(db.actividades.value.first { it.id == id }.fechaLimite)
        assertNull(db.actividades.value.first { it.id == id }.horaLimite)
    }

    @Test
    fun `eliminar una actividad cancela todos sus avisos`() = runBlocking {
        val id = repositorio.insertActividad(actividad(), ahora)
        val guardada = db.actividades.value.first { it.id == id }

        repositorio.eliminarActividad(guardada)

        assertTrue(programadosDe(id).isEmpty())
        assertEquals(2, programador.canceladas.count { it == id })
        assertTrue(db.actividades.value.none { it.id == id })
    }

    // ---------------------------------------------------------- Validación

    @Test
    fun `hora limite sin fecha limite es rechazada al guardar y actualizar`() = runBlocking {
        val invalida = actividad(fechaLimite = null, horaLimite = hora)

        assertThrows(IllegalArgumentException::class.java) {
            runBlocking { repositorio.insertActividad(invalida, ahora) }
        }
        assertTrue(db.actividades.value.isEmpty())

        val guardada = db.sembrarActividad("Con fecha", fechaLimite = fecha)
        assertThrows(IllegalArgumentException::class.java) {
            runBlocking {
                repositorio.updateActividad(
                    guardada.copy(fechaLimite = null, horaLimite = hora),
                    ahora
                )
            }
        }
        assertEquals(fecha, db.actividades.value.first { it.id == guardada.id }.fechaLimite)
    }

    // ------------------------------------------------ Guardas del Worker

    @Test
    fun `worker valido obtiene datos sin modificar la actividad`() = runBlocking {
        val guardada = db.sembrarActividad(
            "Informe final",
            fechaLimite = fecha,
            horaLimite = hora
        )

        val aviso = repositorio.resolverAvisoVencimientoActividad(
            actividadId = guardada.id,
            tipo = TipoAvisoActividad.DOCE_HORAS,
            fechaLimiteEsperada = fecha,
            horaLimiteEsperada = hora
        )

        assertNotNull(aviso)
        assertEquals(guardada.id, aviso!!.actividadId)
        assertEquals("Informe final", aviso.nombreActividad)
        assertEquals(TipoAvisoActividad.DOCE_HORAS, aviso.tipo)
        assertEquals(guardada, db.actividades.value.first { it.id == guardada.id })
    }

    @Test
    fun `worker no hace nada si la actividad falta esta completada o cambio la fecha u hora`() = runBlocking {
        val guardada = db.sembrarActividad("Informe", fechaLimite = fecha, horaLimite = hora)

        assertNull(
            repositorio.resolverAvisoVencimientoActividad(
                actividadId = 999L,
                tipo = TipoAvisoActividad.VENCIDA,
                fechaLimiteEsperada = fecha,
                horaLimiteEsperada = hora
            )
        )
        assertNull(
            repositorio.resolverAvisoVencimientoActividad(
                actividadId = guardada.id,
                tipo = TipoAvisoActividad.VENCIDA,
                fechaLimiteEsperada = fecha.plusDays(1),
                horaLimiteEsperada = hora
            )
        )
        assertNull(
            repositorio.resolverAvisoVencimientoActividad(
                actividadId = guardada.id,
                tipo = TipoAvisoActividad.VENCIDA,
                fechaLimiteEsperada = fecha,
                horaLimiteEsperada = hora.plusHours(1)
            )
        )

        val completada = db.sembrarActividad(
            "Completada",
            fechaLimite = fecha,
            horaLimite = hora,
            estado = EstadoActividad.COMPLETADA
        )
        assertNull(
            repositorio.resolverAvisoVencimientoActividad(
                actividadId = completada.id,
                tipo = TipoAvisoActividad.VENCIDA,
                fechaLimiteEsperada = fecha,
                horaLimiteEsperada = hora
            )
        )
        assertEquals(
            EstadoActividad.COMPLETADA,
            db.actividades.value.first { it.id == completada.id }.estado
        )
    }

    private class FakeProgramadorAvisoActividad : ProgramadorAvisoActividad {
        val programados = mutableMapOf<Pair<Long, TipoAvisoActividad>, LocalDateTime>()
        val programaciones =
            mutableListOf<Triple<Long, TipoAvisoActividad, LocalDateTime>>()
        val canceladas = mutableListOf<Long>()

        override fun programarAvisoActividad(
            actividadId: Long,
            aviso: AvisoVencimientoActividad
        ) {
            programados[actividadId to aviso.tipo] = aviso.fechaHoraDisparo
            programaciones += Triple(actividadId, aviso.tipo, aviso.fechaHoraDisparo)
        }

        override fun cancelarAvisosActividad(actividadId: Long) {
            canceladas += actividadId
            programados.keys.removeAll { it.first == actividadId }
        }
    }
}
