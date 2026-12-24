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
import java.time.LocalDate

class CicloFormViewModelTest {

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
    fun `crear ciclo valido guarda el nombre sin espacios sobrantes`() {
        val vm = CicloFormViewModel(repositorio, null)
        vm.onNombreChange("  2026-I  ")
        vm.onFechaInicioChange(LocalDate.of(2026, 3, 1))
        vm.onFechaFinChange(LocalDate.of(2026, 7, 15))

        vm.guardar()
        flush()

        val estado = vm.uiState.value
        assertTrue(estado.guardado)
        assertFalse(estado.errores.hayErrores)
        val guardado = db.ciclos.value.single()
        assertEquals("2026-I", guardado.nombre)
        assertEquals(LocalDate.of(2026, 3, 1), guardado.fechaInicio)
        assertEquals(LocalDate.of(2026, 7, 15), guardado.fechaFin)
    }

    @Test
    fun `crear ciclo invalido muestra errores y no guarda`() {
        val vm = CicloFormViewModel(repositorio, null)
        vm.onNombreChange(" ")
        vm.onFechaInicioChange(LocalDate.of(2026, 7, 15))
        vm.onFechaFinChange(LocalDate.of(2026, 3, 1))

        vm.guardar()
        flush()

        val estado = vm.uiState.value
        assertNotNull(estado.errores.nombre)
        assertNotNull(estado.errores.fechaFin)
        assertFalse(estado.guardado)
        assertTrue(db.ciclos.value.isEmpty())
    }

    @Test
    fun `editar ciclo carga sus datos y actualiza sin borrar cursos ni actividades`() {
        val ciclo = db.sembrarCiclo("2026-I")
        val curso = db.sembrarCurso(ciclo.id, "Álgebra")
        val actividad = db.sembrarActividad("Tarea 1", curso.id)

        val vm = CicloFormViewModel(repositorio, ciclo.id)
        flush()
        val inicial = vm.uiState.value
        assertTrue(inicial.esEdicion)
        assertEquals("2026-I", inicial.nombre)
        assertEquals(ciclo.fechaInicio, inicial.fechaInicio)
        assertEquals(ciclo.fechaFin, inicial.fechaFin)

        vm.onNombreChange("2026-I (ajustado)")
        vm.guardar()
        flush()

        assertTrue(vm.uiState.value.guardado)
        val actualizado = db.ciclos.value.single()
        assertEquals(ciclo.id, actualizado.id)
        assertEquals("2026-I (ajustado)", actualizado.nombre)
        // La edición es un UPDATE, no un borrado+inserción: los hijos siguen ahí.
        assertEquals(listOf(curso), db.cursos.value)
        assertEquals(listOf(actividad.id), db.actividades.value.map { it.id })
    }

    @Test
    fun `editar un ciclo inexistente marca no encontrado`() {
        val vm = CicloFormViewModel(repositorio, 999L)
        flush()
        val estado = vm.uiState.value
        assertTrue(estado.noEncontrado)
        assertFalse(estado.cargando)
        assertFalse(estado.guardado)
    }
}
