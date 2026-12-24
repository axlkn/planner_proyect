package com.example.planner.data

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
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import java.time.LocalDateTime

/**
 * Pruebas JVM de RN-PLA-19/20/21 centralizadas en el repositorio:
 * programación del aviso, reemplazo al editar duración en marcha, cancelación
 * en cambios de estado/borrado, y guardas de los dos Workers y la confirmación.
 */
class AvisoSesionRepositoryTest {

    private lateinit var db: FakePlannerDatabase
    private lateinit var programador: FakeProgramadorAvisoSesion
    private lateinit var repositorio: PlannerRepository

    private val inicio = LocalDateTime.of(2026, 12, 21, 10, 0)
    private val finEsperado = inicio.plusMinutes(60)
    private val disparoAviso = finEsperado.plusMinutes(15)

    @Before
    fun setUp() {
        db = FakePlannerDatabase()
        programador = FakeProgramadorAvisoSesion()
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

    private fun sesion(id: Long): Sesion = db.sesiones.value.first { it.id == id }

    // ------------------------------------------------- Programación al iniciar

    @Test
    fun `iniciar sesion con duracion programa aviso a los 15 minutos del fin esperado`() = runBlocking {
        val actividad = db.sembrarActividad("Informe")
        val id = repositorio.insertSesion(
            Sesion(actividadId = actividad.id, duracionPlanificadaMinutos = 60)
        )

        repositorio.iniciarSesion(id, ahora = inicio)

        assertEquals(disparoAviso, programador.avisos[id])
        assertNull(programador.incompletasPorAviso[id])
        assertEquals(finEsperado, sesion(id).horaFinEsperada)
        assertNull(sesion(id).avisoFinalizacionEn)
    }

    @Test
    fun `iniciar sesion sin duracion no programa aviso`() = runBlocking {
        val actividad = db.sembrarActividad("Informe")
        val id = repositorio.insertSesion(Sesion(actividadId = actividad.id))

        repositorio.iniciarSesion(id, ahora = inicio)

        assertNull(programador.avisos[id])
        assertTrue(programador.avisoProgramaciones.isEmpty())
        assertTrue(id in programador.avisosCancelados)
    }

    // -------------------------------------- Edición de duración mientras EN_MARCHA

    @Test
    fun `editar duracion en marcha recalcula fin esperado y reemplaza el aviso`() = runBlocking {
        val actividad = db.sembrarActividad("Informe")
        val id = repositorio.insertSesion(
            Sesion(actividadId = actividad.id, duracionPlanificadaMinutos = 60)
        )
        repositorio.iniciarSesion(id, ahora = inicio)

        repositorio.updateSesion(sesion(id).copy(duracionPlanificadaMinutos = 90))

        val nuevoFin = inicio.plusMinutes(90)
        val nuevoDisparo = nuevoFin.plusMinutes(15)
        assertEquals(nuevoFin, sesion(id).horaFinEsperada)
        assertEquals(EstadoSesion.EN_MARCHA, sesion(id).estado)
        assertEquals(nuevoDisparo, programador.avisos[id])
        assertEquals(2, programador.avisoProgramaciones.size)
        assertEquals(nuevoDisparo, programador.avisoProgramaciones.last().second)
    }

    @Test
    fun `quitar la duracion en marcha cancela el aviso`() = runBlocking {
        val actividad = db.sembrarActividad("Informe")
        val id = repositorio.insertSesion(
            Sesion(actividadId = actividad.id, duracionPlanificadaMinutos = 60)
        )
        repositorio.iniciarSesion(id, ahora = inicio)

        repositorio.updateSesion(sesion(id).copy(duracionPlanificadaMinutos = null))

        assertNull(sesion(id).horaFinEsperada)
        assertNull(programador.avisos[id])
        assertTrue(id in programador.avisosCancelados)
    }

    @Test
    fun `editar otro campo en marcha no reprograma ni cancela el aviso`() = runBlocking {
        val actividad = db.sembrarActividad("Informe")
        val id = repositorio.insertSesion(
            Sesion(actividadId = actividad.id, duracionPlanificadaMinutos = 60)
        )
        repositorio.iniciarSesion(id, ahora = inicio)
        val programacionesPrevias = programador.avisoProgramaciones.toList()

        repositorio.updateSesion(sesion(id).copy(fechaHoraProgramada = inicio.plusDays(1)))

        assertEquals(programacionesPrevias, programador.avisoProgramaciones)
        assertEquals(disparoAviso, programador.avisos[id])
    }

    // ------------------------------------------------ Cancelación por estado

    @Test
    fun `pausar reanudar finalizar y eliminar cancelan ambos trabajos y limpian el aviso`() = runBlocking {
        val actividad = db.sembrarActividad("Informe")
        val id = repositorio.insertSesion(
            Sesion(actividadId = actividad.id, duracionPlanificadaMinutos = 60)
        )
        repositorio.iniciarSesion(id, ahora = inicio)

        // Pausar con aviso pendiente: cancela aviso y fallback y limpia la marca.
        val aviso = inicio.plusMinutes(75)
        repositorio.updateSesion(sesion(id).copy(avisoFinalizacionEn = aviso))
        repositorio.pausarSesion(id, progreso = 40, ahora = inicio.plusMinutes(30))
        assertNull(sesion(id).avisoFinalizacionEn)
        assertTrue(id in programador.avisosCancelados)
        assertTrue(id in programador.incompletasCanceladas)

        // Reanudar no vuelve a programar el aviso (es un cambio de estado).
        repositorio.reanudarSesion(id, ahora = inicio.plusMinutes(40))
        assertNull(programador.avisos[id])
        assertNull(programador.incompletasPorAviso[id])
        assertTrue(programador.avisosCancelados.count { it == id } >= 2)

        // Finalizar limpia/cancela también.
        repositorio.updateSesion(sesion(id).copy(avisoFinalizacionEn = aviso))
        repositorio.finalizarSesion(id, ahora = inicio.plusMinutes(50))
        assertNull(sesion(id).avisoFinalizacionEn)
        assertEquals(EstadoSesion.FINALIZADA, sesion(id).estado)
        assertNull(programador.avisos[id])
        assertNull(programador.incompletasPorAviso[id])
    }

    @Test
    fun `eliminar una sesion cancela aviso y fallback`() = runBlocking {
        val actividad = db.sembrarActividad("Informe")
        val id = repositorio.insertSesion(
            Sesion(actividadId = actividad.id, duracionPlanificadaMinutos = 60)
        )
        repositorio.iniciarSesion(id, ahora = inicio)
        val sesion = sesion(id)

        repositorio.eliminarSesion(sesion)

        assertNull(programador.avisos[id])
        assertNull(programador.incompletasPorAviso[id])
        assertTrue(id in programador.avisosCancelados)
        assertTrue(id in programador.incompletasCanceladas)
    }

    // ---------------------------------------------- Worker 1: aviso de fin

    @Test
    fun `primer worker registra aviso programa fallback a 2 horas y devuelve datos de notificacion`() = runBlocking {
        val actividad = db.sembrarActividad("Informe final")
        val id = repositorio.insertSesion(
            Sesion(actividadId = actividad.id, duracionPlanificadaMinutos = 60)
        )
        repositorio.iniciarSesion(id, ahora = inicio)
        val ahoraAviso = disparoAviso

        val resultado = repositorio.registrarAvisoFinalizacionSesion(id, finEsperado, ahoraAviso)

        assertNotNull(resultado)
        assertEquals(actividad.id, resultado!!.actividadId)
        assertEquals("Informe final", resultado.nombreActividadOSubtarea)
        assertEquals(ahoraAviso, resultado.avisoEn)
        assertEquals(ahoraAviso, sesion(id).avisoFinalizacionEn)
        assertEquals(EstadoSesion.EN_MARCHA, sesion(id).estado)
        assertEquals(ahoraAviso.plusHours(2), programador.incompletasPorAviso[id])
    }

    @Test
    fun `primer worker usa el nombre y la actividad padre de una subtarea`() = runBlocking {
        val actividad = db.sembrarActividad("Informe final")
        val subtarea = db.sembrarSubtarea(actividad.id, "Buscar fuentes")
        val id = repositorio.insertSesion(
            Sesion(subtareaId = subtarea.id, duracionPlanificadaMinutos = 60)
        )
        repositorio.iniciarSesion(id, ahora = inicio)

        val resultado = repositorio.registrarAvisoFinalizacionSesion(id, finEsperado, disparoAviso)

        assertEquals(actividad.id, resultado!!.actividadId)
        assertEquals("Buscar fuentes", resultado.nombreActividadOSubtarea)
    }

    @Test
    fun `primer worker no hace nada si cambio el estado o la hora fin esperada`() = runBlocking {
        val actividad = db.sembrarActividad("Informe")
        val id = repositorio.insertSesion(
            Sesion(actividadId = actividad.id, duracionPlanificadaMinutos = 60)
        )
        repositorio.iniciarSesion(id, ahora = inicio)

        // Hora de fin distinta (p. ej. se editó la duración): no-op.
        assertNull(
            repositorio.registrarAvisoFinalizacionSesion(
                id,
                finEsperado.plusMinutes(30),
                disparoAviso
            )
        )
        assertNull(sesion(id).avisoFinalizacionEn)
        assertNull(programador.incompletasPorAviso[id])

        // Estado distinto de EN_MARCHA: no-op.
        val pausada = db.sembrarSesion(
            actividadId = actividad.id,
            duracionPlanificadaMinutos = 60,
            estado = EstadoSesion.PAUSADA
        )
        db.updateSesion(pausada.copy(horaFinEsperada = finEsperado))
        assertNull(
            repositorio.registrarAvisoFinalizacionSesion(
                pausada.id,
                finEsperado,
                disparoAviso
            )
        )
        assertNull(sesion(pausada.id).avisoFinalizacionEn)
    }

    @Test
    fun `primer worker no reinicia un aviso ya pendiente`() = runBlocking {
        val actividad = db.sembrarActividad("Informe")
        val id = repositorio.insertSesion(
            Sesion(actividadId = actividad.id, duracionPlanificadaMinutos = 60)
        )
        repositorio.iniciarSesion(id, ahora = inicio)
        val primero = repositorio.registrarAvisoFinalizacionSesion(id, finEsperado, disparoAviso)

        val segundo = repositorio.registrarAvisoFinalizacionSesion(
            id,
            finEsperado,
            disparoAviso.plusMinutes(10)
        )

        assertNotNull(primero)
        assertNull(segundo)
        assertEquals(disparoAviso, sesion(id).avisoFinalizacionEn)
        assertEquals(disparoAviso.plusHours(2), programador.incompletasPorAviso[id])
    }

    // ------------------------------------------- Worker 2: transición a INCOMPLETA

    @Test
    fun `segundo worker marca incompleta si el aviso sigue vigente`() = runBlocking {
        val actividad = db.sembrarActividad("Informe")
        val id = repositorio.insertSesion(
            Sesion(actividadId = actividad.id, duracionPlanificadaMinutos = 60)
        )
        repositorio.iniciarSesion(id, ahora = inicio)
        repositorio.registrarAvisoFinalizacionSesion(id, finEsperado, disparoAviso)

        val aplicada = repositorio.marcarSesionIncompletaPorAviso(id, disparoAviso)

        assertTrue(aplicada)
        assertEquals(EstadoSesion.INCOMPLETA, sesion(id).estado)
        assertNull(sesion(id).avisoFinalizacionEn)
        assertNull(sesion(id).inicioTramoActual)
    }

    @Test
    fun `segundo worker no hace nada si el aviso se limpio o la sesion cambio de estado`() = runBlocking {
        val actividad = db.sembrarActividad("Informe")
        val id = repositorio.insertSesion(
            Sesion(actividadId = actividad.id, duracionPlanificadaMinutos = 60)
        )
        repositorio.iniciarSesion(id, ahora = inicio)
        repositorio.registrarAvisoFinalizacionSesion(id, finEsperado, disparoAviso)
        val avisoDistinto = disparoAviso.plusMinutes(1)

        assertFalse(repositorio.marcarSesionIncompletaPorAviso(id, avisoDistinto))
        assertEquals(EstadoSesion.EN_MARCHA, sesion(id).estado)

        repositorio.confirmarContinuarSesion(id)
        assertFalse(repositorio.marcarSesionIncompletaPorAviso(id, disparoAviso))
        assertEquals(EstadoSesion.EN_MARCHA, sesion(id).estado)
    }

    // ------------------------------------------------- Confirmación (RN-PLA-21)

    @Test
    fun `confirmar continuar limpia el aviso cancela fallback y conserva estado y fin esperado`() = runBlocking {
        val actividad = db.sembrarActividad("Informe")
        val id = repositorio.insertSesion(
            Sesion(actividadId = actividad.id, duracionPlanificadaMinutos = 60)
        )
        repositorio.iniciarSesion(id, ahora = inicio)
        repositorio.registrarAvisoFinalizacionSesion(id, finEsperado, disparoAviso)

        val confirmada = repositorio.confirmarContinuarSesion(id)

        assertTrue(confirmada)
        assertEquals(EstadoSesion.EN_MARCHA, sesion(id).estado)
        assertNull(sesion(id).avisoFinalizacionEn)
        assertEquals(finEsperado, sesion(id).horaFinEsperada)
        assertNull(programador.incompletasPorAviso[id])
        assertTrue(id in programador.incompletasCanceladas)
        // El aviso 1 ya se ejecutó (fue el que puso la marca); lo único que se
        // cancela es el fallback de 2 h.
        assertEquals(disparoAviso, programador.avisos[id])
    }

    @Test
    fun `confirmar continuar sin aviso pendiente no hace nada`() = runBlocking {
        val actividad = db.sembrarActividad("Informe")
        val id = repositorio.insertSesion(
            Sesion(actividadId = actividad.id, duracionPlanificadaMinutos = 60)
        )
        repositorio.iniciarSesion(id, ahora = inicio)

        assertFalse(repositorio.confirmarContinuarSesion(id))
        assertEquals(EstadoSesion.EN_MARCHA, sesion(id).estado)
        assertEquals(finEsperado, sesion(id).horaFinEsperada)
        assertNull(programador.incompletasPorAviso[id])
        assertTrue(
            programador.incompletasPorAvisoProgramaciones.none { it.first == id }
        )
    }

    private class FakeProgramadorAvisoSesion : ProgramadorTransicionSesion {
        val programados = mutableMapOf<Long, LocalDateTime>()
        val programaciones = mutableListOf<Pair<Long, LocalDateTime>>()
        val canceladas = mutableListOf<Long>()

        val avisos = mutableMapOf<Long, LocalDateTime>()
        val avisoProgramaciones = mutableListOf<Pair<Long, LocalDateTime>>()
        val avisosCancelados = mutableListOf<Long>()

        val incompletasPorAviso = mutableMapOf<Long, LocalDateTime>()
        val incompletasPorAvisoProgramaciones = mutableListOf<Pair<Long, LocalDateTime>>()
        val incompletasCanceladas = mutableListOf<Long>()

        override fun programarIncompleta(sesionId: Long, fechaHoraDisparo: LocalDateTime) {
            programados[sesionId] = fechaHoraDisparo
            programaciones += sesionId to fechaHoraDisparo
        }

        override fun cancelarIncompleta(sesionId: Long) {
            programados.remove(sesionId)
            canceladas += sesionId
        }

        override fun programarAvisoSesion(sesionId: Long, fechaHoraDisparo: LocalDateTime) {
            avisos[sesionId] = fechaHoraDisparo
            avisoProgramaciones += sesionId to fechaHoraDisparo
        }

        override fun cancelarAvisoSesion(sesionId: Long) {
            avisos.remove(sesionId)
            avisosCancelados += sesionId
        }

        override fun programarIncompletaPorAviso(sesionId: Long, fechaHoraDisparo: LocalDateTime) {
            incompletasPorAviso[sesionId] = fechaHoraDisparo
            incompletasPorAvisoProgramaciones += sesionId to fechaHoraDisparo
        }

        override fun cancelarIncompletaPorAviso(sesionId: Long) {
            incompletasPorAviso.remove(sesionId)
            incompletasCanceladas += sesionId
        }
    }
}
