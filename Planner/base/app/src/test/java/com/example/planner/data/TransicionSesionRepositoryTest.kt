package com.example.planner.data

import com.example.planner.data.model.EstadoActividad
import com.example.planner.data.model.EstadoSesion
import com.example.planner.data.model.Sesion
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
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import java.time.LocalDateTime

/**
 * Pruebas JVM de la programación/cancelación centralizada en el repositorio y
 * de la transición automática Pendiente -> Incompleta (RN-PLA-17).
 */
class TransicionSesionRepositoryTest {

    private lateinit var db: FakePlannerDatabase
    private lateinit var programador: FakeProgramadorTransicionSesion
    private lateinit var repositorio: PlannerRepository

    private val programada = LocalDateTime.of(2026, 12, 21, 10, 0)
    private val disparoEsperado = programada.plusHours(2)

    @Before
    fun setUp() {
        db = FakePlannerDatabase()
        programador = FakeProgramadorTransicionSesion()
        repositorio = PlannerRepository(
            FakeCicloDao(db),
            FakeCursoDao(db),
            FakeActividadDao(db),
            FakeSubtareaDao(db),
            FakeSesionDao(db),
            FakeDisponibilidadHabitualDao(db),
            FakeDisponibilidadExcepcionDao(db),
            FakeBloqueDeClaseDao(db),
            programador
        )
    }

    // ------------------------------------------------- Programación al guardar

    @Test
    fun `crear sesion pendiente con fecha programa a las dos horas aunque no tenga duracion`() = runBlocking {
        val actividad = db.sembrarActividad("Informe")

        val id = repositorio.insertSesion(
            Sesion(actividadId = actividad.id, fechaHoraProgramada = programada)
        )

        assertEquals(disparoEsperado, programador.programados[id])
        assertEquals(listOf(id to disparoEsperado), programador.programaciones)
    }

    @Test
    fun `la duracion planificada no cambia el disparo programado`() = runBlocking {
        val actividad = db.sembrarActividad("Informe")

        val id = repositorio.insertSesion(
            Sesion(
                actividadId = actividad.id,
                fechaHoraProgramada = programada,
                duracionPlanificadaMinutos = 90
            )
        )

        assertEquals(disparoEsperado, programador.programados[id])
    }

    @Test
    fun `crear sesion sin fecha no programa trabajo`() = runBlocking {
        val actividad = db.sembrarActividad("Informe")

        val id = repositorio.insertSesion(
            Sesion(actividadId = actividad.id, duracionPlanificadaMinutos = 60)
        )

        assertFalse(programador.programados.containsKey(id))
        assertTrue(programador.programaciones.isEmpty())
    }

    @Test
    fun `editar la fecha reemplaza la programacion anterior`() = runBlocking {
        val actividad = db.sembrarActividad("Informe")
        val id = repositorio.insertSesion(
            Sesion(actividadId = actividad.id, fechaHoraProgramada = programada)
        )
        val sesion = db.sesiones.value.first { it.id == id }
        val nuevaFecha = programada.plusDays(1)

        repositorio.updateSesion(sesion.copy(fechaHoraProgramada = nuevaFecha))

        assertEquals(nuevaFecha.plusHours(2), programador.programados[id])
        assertEquals(2, programador.programaciones.size)
        assertEquals(nuevaFecha.plusHours(2), programador.programaciones.last().second)
    }

    @Test
    fun `quitar la fecha al editar cancela el trabajo`() = runBlocking {
        val actividad = db.sembrarActividad("Informe")
        val id = repositorio.insertSesion(
            Sesion(actividadId = actividad.id, fechaHoraProgramada = programada)
        )
        val sesion = db.sesiones.value.first { it.id == id }

        repositorio.updateSesion(sesion.copy(fechaHoraProgramada = null))

        assertNull(programador.programados[id])
        assertTrue(id in programador.canceladas)
    }

    @Test
    fun `editar una sesion que ya no esta pendiente no programa trabajo`() = runBlocking {
        val actividad = db.sembrarActividad("Informe")
        val sesion = db.sembrarSesion(
            actividadId = actividad.id,
            fechaHoraProgramada = programada,
            estado = EstadoSesion.FINALIZADA
        )

        repositorio.updateSesion(sesion.copy(fechaHoraProgramada = programada.plusDays(1)))

        assertTrue(programador.programaciones.isEmpty())
        assertTrue(sesion.id in programador.canceladas)
    }

    // --------------------------------------------------- Cancelación al iniciar/eliminar

    @Test
    fun `iniciar una sesion pendiente cancela su trabajo`() = runBlocking {
        val actividad = db.sembrarActividad("Informe")
        val id = repositorio.insertSesion(
            Sesion(actividadId = actividad.id, fechaHoraProgramada = programada)
        )

        repositorio.iniciarSesion(id, ahora = programada)

        assertEquals(EstadoSesion.EN_MARCHA, db.sesiones.value.first { it.id == id }.estado)
        assertNull(programador.programados[id])
        assertTrue(id in programador.canceladas)
    }

    @Test
    fun `eliminar una sesion pendiente cancela su trabajo`() = runBlocking {
        val actividad = db.sembrarActividad("Informe")
        val id = repositorio.insertSesion(
            Sesion(actividadId = actividad.id, fechaHoraProgramada = programada)
        )
        val sesion = db.sesiones.value.first { it.id == id }

        repositorio.eliminarSesion(sesion)

        assertNull(programador.programados[id])
        assertTrue(id in programador.canceladas)
        assertTrue(db.sesiones.value.none { it.id == id })
    }

    // ------------------------------------------------------- Transición del Worker

    @Test
    fun `marca incompleta una sesion pendiente que conserva el disparo`() = runBlocking {
        val actividad = db.sembrarActividad("Informe", estado = EstadoActividad.PENDIENTE)
        val id = repositorio.insertSesion(
            Sesion(actividadId = actividad.id, fechaHoraProgramada = programada)
        )

        val aplicada = repositorio.marcarSesionIncompletaSiPendiente(id, disparoEsperado)

        assertTrue(aplicada)
        val sesion = db.sesiones.value.first { it.id == id }
        assertEquals(EstadoSesion.INCOMPLETA, sesion.estado)
        assertEquals(programada, sesion.fechaHoraProgramada)
        assertEquals(0, sesion.progreso)
        // La transición automática no completa la actividad asociada.
        assertEquals(
            EstadoActividad.PENDIENTE,
            db.actividades.value.first { it.id == actividad.id }.estado
        )
    }

    @Test
    fun `la transicion funciona aunque la sesion no tenga duracion planificada`() = runBlocking {
        val actividad = db.sembrarActividad("Informe")
        val id = repositorio.insertSesion(
            Sesion(actividadId = actividad.id, fechaHoraProgramada = programada)
        )

        assertTrue(repositorio.marcarSesionIncompletaSiPendiente(id, disparoEsperado))
        assertEquals(EstadoSesion.INCOMPLETA, db.sesiones.value.first { it.id == id }.estado)
    }

    @Test
    fun `no modifica sesiones que no estan pendientes`() = runBlocking {
        val actividad = db.sembrarActividad("Informe")
        for (estado in listOf(
            EstadoSesion.EN_MARCHA,
            EstadoSesion.PAUSADA,
            EstadoSesion.FINALIZADA,
            EstadoSesion.INCOMPLETA
        )) {
            val sesion = db.sembrarSesion(
                actividadId = actividad.id,
                fechaHoraProgramada = programada,
                estado = estado
            )

            val aplicada = repositorio.marcarSesionIncompletaSiPendiente(sesion.id, disparoEsperado)

            assertFalse("No debe transicionar desde $estado", aplicada)
            assertEquals(estado, db.sesiones.value.first { it.id == sesion.id }.estado)
        }
    }

    @Test
    fun `no hace nada si la sesion ya no existe`() = runBlocking {
        val aplicada = repositorio.marcarSesionIncompletaSiPendiente(999L, disparoEsperado)

        assertFalse(aplicada)
        assertTrue(db.sesiones.value.isEmpty())
    }

    @Test
    fun `no transiciona si la sesion fue reprogramada y el disparo ya no coincide`() = runBlocking {
        val actividad = db.sembrarActividad("Informe")
        val id = repositorio.insertSesion(
            Sesion(actividadId = actividad.id, fechaHoraProgramada = programada.plusDays(1))
        )

        val aplicada = repositorio.marcarSesionIncompletaSiPendiente(id, disparoEsperado)

        assertFalse(aplicada)
        assertEquals(EstadoSesion.PENDIENTE, db.sesiones.value.first { it.id == id }.estado)
    }

    @Test
    fun `sin disparo esperado transiciona una pendiente con fecha`() = runBlocking {
        val actividad = db.sembrarActividad("Informe")
        val id = repositorio.insertSesion(
            Sesion(actividadId = actividad.id, fechaHoraProgramada = programada)
        )

        val aplicada = repositorio.marcarSesionIncompletaSiPendiente(id)

        assertTrue(aplicada)
        assertEquals(EstadoSesion.INCOMPLETA, db.sesiones.value.first { it.id == id }.estado)
    }

    private class FakeProgramadorTransicionSesion : ProgramadorTransicionSesion {
        val programados = mutableMapOf<Long, LocalDateTime>()
        val programaciones = mutableListOf<Pair<Long, LocalDateTime>>()
        val canceladas = mutableListOf<Long>()

        override fun programarIncompleta(sesionId: Long, fechaHoraDisparo: LocalDateTime) {
            programados[sesionId] = fechaHoraDisparo
            programaciones += sesionId to fechaHoraDisparo
        }

        override fun cancelarIncompleta(sesionId: Long) {
            programados.remove(sesionId)
            canceladas += sesionId
        }
    }
}
