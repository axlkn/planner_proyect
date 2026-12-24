package com.example.planner.viewmodel

import com.example.planner.MainDispatcherRule
import com.example.planner.data.PlannerRepository
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Rule
import org.junit.Test

/**
 * Pruebas de la lista de ciclos: el flujo más delicado es la eliminación en
 * cascada con confirmación explícita.
 */
class CiclosViewModelTest {

    @get:Rule
    val mainDispatcherRule = MainDispatcherRule()

    private lateinit var db: FakePlannerDatabase
    private lateinit var repositorio: PlannerRepository

    @Before
    fun setUp() {
        db = FakePlannerDatabase()
        repositorio = PlannerRepository(FakeCicloDao(db), FakeCursoDao(db), FakeActividadDao(db), FakeSubtareaDao(db), FakeSesionDao(db), FakeDisponibilidadHabitualDao(db), FakeDisponibilidadExcepcionDao(db), FakeBloqueDeClaseDao(db))
    }

    private fun crearViewModel(): CiclosViewModel {
        val vm = CiclosViewModel(repositorio)
        mainDispatcherRule.scheduler.advanceUntilIdle()
        return vm
    }

    @Test
    fun `pedir eliminacion muestra el resumen y no borra hasta confirmar`() {
        val ciclo = db.sembrarCiclo("2026-I")
        val algebra = db.sembrarCurso(ciclo.id, "Álgebra")
        val fisica = db.sembrarCurso(ciclo.id, "Física")
        db.sembrarActividad("Tarea 1", algebra.id)
        db.sembrarActividad("Tarea 2", algebra.id)
        db.sembrarActividad("Examen", fisica.id)
        db.sembrarActividad("Trámite administrativo") // independiente

        val vm = crearViewModel()
        assertFalse(vm.uiState.value.cargando)
        assertEquals(listOf(ciclo), vm.uiState.value.ciclos)

        vm.pedirEliminacion(ciclo)
        mainDispatcherRule.scheduler.advanceUntilIdle()

        val pendiente = vm.uiState.value.eliminacionPendiente
        assertNotNull(pendiente)
        assertEquals(2, pendiente!!.cantidadCursos)
        // Solo las 3 actividades de cursos del ciclo; la independiente no cuenta.
        assertEquals(3, pendiente.cantidadActividades)

        // Nada se ha borrado todavía: el resumen es solo una consulta.
        assertEquals(1, db.ciclos.value.size)
        assertEquals(2, db.cursos.value.size)
        assertEquals(4, db.actividades.value.size)

        vm.cancelarEliminacion()

        assertNull(vm.uiState.value.eliminacionPendiente)
        assertEquals(1, db.ciclos.value.size)
        assertEquals(2, db.cursos.value.size)
        assertEquals(4, db.actividades.value.size)
    }

    @Test
    fun `confirmar eliminacion borra el ciclo en cascada y conserva independientes y otros ciclos`() {
        val cicloAEliminar = db.sembrarCiclo("2026-I")
        val algebra = db.sembrarCurso(cicloAEliminar.id, "Álgebra")
        val fisica = db.sembrarCurso(cicloAEliminar.id, "Física")
        val tareaAlgebra = db.sembrarActividad("Tarea de álgebra", algebra.id)
        val examenFisica = db.sembrarActividad("Examen de física", fisica.id)

        val otroCiclo = db.sembrarCiclo("2025-II")
        val cursoOtroCiclo = db.sembrarCurso(otroCiclo.id, "Historia")
        val tareaOtroCiclo = db.sembrarActividad("Ensayo", cursoOtroCiclo.id)

        val independiente = db.sembrarActividad("Actividad independiente")

        val vm = crearViewModel()
        vm.pedirEliminacion(cicloAEliminar)
        mainDispatcherRule.scheduler.advanceUntilIdle()
        vm.confirmarEliminacion()
        mainDispatcherRule.scheduler.advanceUntilIdle()

        assertNull(vm.uiState.value.eliminacionPendiente)
        assertFalse(vm.uiState.value.eliminando)
        assertEquals(listOf(otroCiclo), db.ciclos.value)
        assertEquals(listOf(cursoOtroCiclo), db.cursos.value)
        assertEquals(
            setOf(tareaOtroCiclo.id, independiente.id),
            db.actividades.value.map { it.id }.toSet()
        )
        assertTrue(db.actividades.value.none { it.id == tareaAlgebra.id || it.id == examenFisica.id })
    }
}
