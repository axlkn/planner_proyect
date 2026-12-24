package com.example.planner.viewmodel

import com.example.planner.MainDispatcherRule
import com.example.planner.data.PlannerRepository
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Rule
import org.junit.Test

class ActividadesViewModelTest {

    @get:Rule
    val mainDispatcherRule = MainDispatcherRule()

    private lateinit var db: FakePlannerDatabase
    private lateinit var repositorio: PlannerRepository

    @Before
    fun setUp() {
        db = FakePlannerDatabase()
        repositorio = PlannerRepository(FakeCicloDao(db), FakeCursoDao(db), FakeActividadDao(db), FakeSubtareaDao(db), FakeSesionDao(db), FakeDisponibilidadHabitualDao(db), FakeDisponibilidadExcepcionDao(db), FakeBloqueDeClaseDao(db))
    }

    private fun flush() = mainDispatcherRule.scheduler.advanceUntilIdle()

    @Test
    fun `eliminar actividad pide confirmacion, resume subtareas y las borra en cascada`() {
        val ciclo = db.sembrarCiclo("2026-I")
        val curso = db.sembrarCurso(ciclo.id, "Álgebra")
        val tarea = db.sembrarActividad("Tarea 1", curso.id)
        val independiente = db.sembrarActividad("Trámite")
        db.sembrarSubtarea(tarea.id, "Investigar")
        db.sembrarSubtarea(tarea.id, "Redactar")

        val vm = ActividadesViewModel(repositorio, null)
        flush()
        assertEquals(2, vm.uiState.value.actividades.size)
        val registro = vm.uiState.value.actividades.first { it.actividad.id == tarea.id }
        assertEquals("Álgebra", registro.nombreCurso)

        vm.pedirEliminacion(registro)
        flush()

        val resumen = vm.uiState.value.resumenAEliminar
        assertNotNull(resumen)
        assertEquals(2, resumen!!.cantidadSubtareas)
        // El resumen es solo una consulta: todavía no se borró nada.
        assertEquals(2, db.actividades.value.size)
        assertEquals(2, db.subtareas.value.size)

        vm.cancelarEliminacion()
        assertNull(vm.uiState.value.resumenAEliminar)
        assertEquals(2, db.actividades.value.size)
        assertEquals(2, db.subtareas.value.size)

        vm.pedirEliminacion(registro)
        flush()
        vm.confirmarEliminacion()
        flush()

        assertNull(vm.uiState.value.resumenAEliminar)
        assertEquals(listOf(independiente), db.actividades.value)
        // La cascada de SQLite (simulada en el fake) borró solo sus subtareas.
        assertTrue(db.subtareas.value.isEmpty())
        assertEquals(listOf(curso), db.cursos.value) // el curso sigue existiendo
    }

    @Test
    fun `el resumen de una actividad sin subtareas informa cero`() {
        val actividad = db.sembrarActividad("Trámite")
        val vm = ActividadesViewModel(repositorio, null)
        flush()

        val registro = vm.uiState.value.actividades.first { it.actividad.id == actividad.id }
        vm.pedirEliminacion(registro)
        flush()

        assertEquals(0, vm.uiState.value.resumenAEliminar?.cantidadSubtareas)
    }

    @Test
    fun `el filtro por curso solo muestra actividades de ese curso e incluye su nombre`() {
        val ciclo = db.sembrarCiclo("2026-I")
        val algebra = db.sembrarCurso(ciclo.id, "Álgebra")
        val fisica = db.sembrarCurso(ciclo.id, "Física")
        db.sembrarActividad("Tarea de álgebra", algebra.id)
        db.sembrarActividad("Tarea de física", fisica.id)
        db.sembrarActividad("Independiente")

        val vm = ActividadesViewModel(repositorio, algebra.id)
        flush()

        val estado = vm.uiState.value
        assertEquals("Álgebra", estado.nombreCursoFiltro)
        assertEquals(listOf("Tarea de álgebra"), estado.actividades.map { it.actividad.nombre })
    }
}
