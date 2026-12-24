package com.example.planner.viewmodel

import com.example.planner.MainDispatcherRule
import com.example.planner.data.PlannerRepository
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Rule
import org.junit.Test

class CursoFormViewModelTest {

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
    fun `crear curso desde un ciclo lo asocia a ese ciclo`() {
        val ciclo = db.sembrarCiclo("2026-I")
        val vm = CursoFormViewModel(repositorio, null, ciclo.id)
        flush()
        assertEquals(ciclo.id, vm.uiState.value.cicloId)
        assertEquals(listOf(ciclo), vm.uiState.value.ciclosDisponibles)

        vm.onNombreChange("Cálculo I")
        vm.guardar()
        flush()

        assertTrue(vm.uiState.value.guardado)
        val curso = db.cursos.value.single()
        assertEquals(ciclo.id, curso.cicloId)
        assertEquals("Cálculo I", curso.nombre)
    }

    @Test
    fun `crear curso sin ciclo muestra error y no guarda`() {
        db.sembrarCiclo("2026-I")
        val vm = CursoFormViewModel(repositorio, null, null)
        flush()
        vm.onNombreChange("Curso suelto")

        vm.guardar()
        flush()

        val estado = vm.uiState.value
        assertNotNull(estado.errores.cicloId)
        assertFalse(estado.guardado)
        assertTrue(db.cursos.value.isEmpty())
    }

    @Test
    fun `mover un curso a otro ciclo conserva sus actividades`() {
        val cicloA = db.sembrarCiclo("2026-I")
        val cicloB = db.sembrarCiclo("2026-II")
        val curso = db.sembrarCurso(cicloA.id, "Álgebra")
        val actividad = db.sembrarActividad("Tarea 1", curso.id)

        val vm = CursoFormViewModel(repositorio, curso.id, null)
        flush()
        assertEquals("Álgebra", vm.uiState.value.nombre)
        assertEquals(cicloA.id, vm.uiState.value.cicloId)

        vm.onCicloChange(cicloB.id)
        vm.guardar()
        flush()

        assertTrue(vm.uiState.value.guardado)
        assertEquals(cicloB.id, db.cursos.value.single().cicloId)
        // Cambiar la FK del curso es un UPDATE: no dispara el ON DELETE CASCADE.
        assertEquals(listOf(actividad), db.actividades.value)
    }

    @Test
    fun `editar un curso inexistente marca no encontrado`() {
        val vm = CursoFormViewModel(repositorio, 999L, null)
        flush()
        assertTrue(vm.uiState.value.noEncontrado)
        assertFalse(vm.uiState.value.cargando)
    }
}
