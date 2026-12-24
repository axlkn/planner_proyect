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

class CursosViewModelTest {

    @get:Rule
    val mainDispatcherRule = MainDispatcherRule()

    private lateinit var db: FakePlannerDatabase
    private lateinit var repositorio: PlannerRepository

    @Before
    fun setUp() {
        db = FakePlannerDatabase()
        repositorio = PlannerRepository(FakeCicloDao(db), FakeCursoDao(db), FakeActividadDao(db), FakeSubtareaDao(db), FakeSesionDao(db), FakeDisponibilidadHabitualDao(db), FakeDisponibilidadExcepcionDao(db), FakeBloqueDeClaseDao(db))
    }

    private fun crearViewModel(cicloId: Long): CursosViewModel {
        val vm = CursosViewModel(repositorio, cicloId)
        mainDispatcherRule.scheduler.advanceUntilIdle()
        return vm
    }

    @Test
    fun `eliminar un curso conserva las actividades independientes y las de otros cursos`() {
        val ciclo = db.sembrarCiclo("2026-I")
        val algebra = db.sembrarCurso(ciclo.id, "Álgebra")
        val fisica = db.sembrarCurso(ciclo.id, "Física")
        val tareaAlgebra = db.sembrarActividad("Tarea de álgebra", algebra.id)
        val tareaFisica = db.sembrarActividad("Tarea de física", fisica.id)
        val independiente = db.sembrarActividad("Trámite administrativo")

        val vm = crearViewModel(ciclo.id)
        assertEquals(ciclo, vm.uiState.value.ciclo)
        assertEquals(2, vm.uiState.value.cursos.size)

        vm.pedirEliminacion(algebra)
        mainDispatcherRule.scheduler.advanceUntilIdle()

        val pendiente = vm.uiState.value.eliminacionPendiente
        assertNotNull(pendiente)
        assertEquals(1, pendiente!!.cantidadActividades)
        // El diálogo está abierto, pero todavía no se borró nada.
        assertEquals(2, db.cursos.value.size)
        assertEquals(3, db.actividades.value.size)

        vm.confirmarEliminacion()
        mainDispatcherRule.scheduler.advanceUntilIdle()

        assertNull(vm.uiState.value.eliminacionPendiente)
        assertEquals(listOf(fisica), db.cursos.value)
        assertEquals(
            setOf(tareaFisica.id, independiente.id),
            db.actividades.value.map { it.id }.toSet()
        )
        assertTrue(db.actividades.value.none { it.id == tareaAlgebra.id })
        // El ciclo y la otra actividad de otro curso siguen intactos.
        assertEquals(listOf(ciclo), db.ciclos.value)
    }
}
