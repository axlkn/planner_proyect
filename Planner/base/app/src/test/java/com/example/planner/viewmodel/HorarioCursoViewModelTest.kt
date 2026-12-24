package com.example.planner.viewmodel

import com.example.planner.MainDispatcherRule
import com.example.planner.data.PlannerRepository
import com.example.planner.data.model.DiaSemana
import com.example.planner.data.model.ModalidadBloque
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import java.time.LocalTime

/**
 * Flujo de la pantalla Horario del curso: alta/edición con aviso no bloqueante
 * de superposición (Reglas 1 y 3), cancelación del aviso, borrado confirmado y
 * validación de horas.
 */
class HorarioCursoViewModelTest {

    @get:Rule
    val mainDispatcherRule = MainDispatcherRule()

    private lateinit var db: FakePlannerDatabase
    private lateinit var repositorio: PlannerRepository

    @Before
    fun setUp() {
        db = FakePlannerDatabase()
        repositorio = PlannerRepository(
            FakeCicloDao(db),
            FakeCursoDao(db),
            FakeActividadDao(db),
            FakeSubtareaDao(db),
            FakeSesionDao(db),
            FakeDisponibilidadHabitualDao(db),
            FakeDisponibilidadExcepcionDao(db),
            FakeBloqueDeClaseDao(db)
        )
    }

    private fun avanzar() = mainDispatcherRule.scheduler.advanceUntilIdle()

    private fun crearViewModel(cursoId: Long): HorarioCursoViewModel {
        val vm = HorarioCursoViewModel(repositorio, cursoId)
        avanzar()
        return vm
    }

    @Test
    fun `carga el curso y su ciclo aunque no tenga bloques`() {
        val ciclo = db.sembrarCiclo("2026-I")
        val curso = db.sembrarCurso(ciclo.id, "Álgebra")

        val vm = crearViewModel(curso.id)

        assertEquals(curso, vm.uiState.value.curso)
        assertEquals(ciclo, vm.uiState.value.ciclo)
        assertTrue(vm.uiState.value.bloques.isEmpty())
        assertTrue(vm.uiState.value.curso != null)
        assertTrue(!vm.uiState.value.cargando)
    }

    @Test
    fun `crea un bloque valido sin conflicto y cierra el editor`() {
        val ciclo = db.sembrarCiclo("2026-I")
        val curso = db.sembrarCurso(ciclo.id, "Álgebra")
        val vm = crearViewModel(curso.id)

        vm.abrirNuevoBloque()
        vm.onDiaChange(DiaSemana.MIERCOLES)
        vm.onHoraInicioChange("10:00")
        vm.onHoraFinChange("12:00")
        vm.onModalidadChange(ModalidadBloque.VIRTUAL)
        vm.guardarEdicion()
        avanzar()

        assertNull(vm.uiState.value.edicion)
        assertNull(vm.uiState.value.conflictoPendiente)
        assertEquals(1, db.bloquesDeClase.value.size)
        val bloque = db.bloquesDeClase.value.single()
        assertEquals(curso.id, bloque.cursoId)
        assertEquals(DiaSemana.MIERCOLES, bloque.diaSemana)
        assertEquals(LocalTime.of(10, 0), bloque.horaInicio)
        assertEquals(LocalTime.of(12, 0), bloque.horaFin)
        assertEquals(ModalidadBloque.VIRTUAL, bloque.modalidad)
    }

    @Test
    fun `rechaza horas invalidas o con fin no posterior al inicio`() {
        val ciclo = db.sembrarCiclo("2026-I")
        val curso = db.sembrarCurso(ciclo.id, "Álgebra")
        val vm = crearViewModel(curso.id)

        vm.abrirNuevoBloque()
        vm.onHoraInicioChange("25:00")
        vm.guardarEdicion()
        assertNotNull(vm.uiState.value.edicion?.error)
        assertTrue(db.bloquesDeClase.value.isEmpty())

        vm.onHoraInicioChange("10:00")
        vm.onHoraFinChange("10:00")
        vm.guardarEdicion()
        assertEquals(
            "La hora de fin debe ser posterior a la hora de inicio.",
            vm.uiState.value.edicion?.error
        )
        assertTrue(db.bloquesDeClase.value.isEmpty())
    }

    @Test
    fun `un bloque superpuesto con otro del mismo curso avisa y solo guarda al confirmar`() {
        val ciclo = db.sembrarCiclo("2026-I")
        val curso = db.sembrarCurso(ciclo.id, "Álgebra")
        val existente = db.sembrarBloque(
            cursoId = curso.id,
            diaSemana = DiaSemana.LUNES,
            horaInicio = LocalTime.of(8, 0),
            horaFin = LocalTime.of(10, 0)
        )
        val vm = crearViewModel(curso.id)

        vm.abrirNuevoBloque()
        vm.onDiaChange(DiaSemana.LUNES)
        vm.onHoraInicioChange("09:00")
        vm.onHoraFinChange("11:00")
        vm.guardarEdicion()
        avanzar()

        // Hay aviso pendiente y todavía NO se escribió el nuevo bloque.
        val conflicto = vm.uiState.value.conflictoPendiente
        assertNotNull(conflicto)
        assertEquals(1, conflicto!!.conflictos.size)
        assertEquals(existente.id, conflicto.conflictos.single().bloque.id)
        assertNotNull(vm.uiState.value.edicion)
        assertEquals(1, db.bloquesDeClase.value.size)

        vm.confirmarGuardadoPendiente()
        avanzar()

        assertNull(vm.uiState.value.conflictoPendiente)
        assertNull(vm.uiState.value.edicion)
        assertEquals(2, db.bloquesDeClase.value.size)
    }

    @Test
    fun `cancelar el aviso conserva el borrador y no guarda nada`() {
        val ciclo = db.sembrarCiclo("2026-I")
        val curso = db.sembrarCurso(ciclo.id, "Álgebra")
        val existente = db.sembrarBloque(
            cursoId = curso.id,
            diaSemana = DiaSemana.LUNES,
            horaInicio = LocalTime.of(8, 0),
            horaFin = LocalTime.of(10, 0)
        )
        val vm = crearViewModel(curso.id)

        vm.abrirNuevoBloque()
        vm.onHoraInicioChange("09:00")
        vm.onHoraFinChange("11:00")
        vm.guardarEdicion()
        avanzar()
        assertNotNull(vm.uiState.value.conflictoPendiente)

        vm.cancelarConflicto()

        assertNull(vm.uiState.value.conflictoPendiente)
        assertNotNull(vm.uiState.value.edicion)
        assertEquals("09:00", vm.uiState.value.edicion?.horaInicio)
        assertEquals(listOf(existente), db.bloquesDeClase.value)
    }

    @Test
    fun `editar un bloque avisa contra otros pero no contra si mismo`() {
        val ciclo = db.sembrarCiclo("2026-I")
        val curso = db.sembrarCurso(ciclo.id, "Álgebra")
        val primero = db.sembrarBloque(
            cursoId = curso.id,
            diaSemana = DiaSemana.LUNES,
            horaInicio = LocalTime.of(8, 0),
            horaFin = LocalTime.of(10, 0)
        )
        val segundo = db.sembrarBloque(
            cursoId = curso.id,
            diaSemana = DiaSemana.LUNES,
            horaInicio = LocalTime.of(10, 0),
            horaFin = LocalTime.of(12, 0)
        )
        val vm = crearViewModel(curso.id)

        // Editar solo la modalidad no debe chocar con el bloque de las 10:00.
        vm.abrirEdicionBloque(primero.id)
        vm.onModalidadChange(ModalidadBloque.PRESENCIAL)
        vm.guardarEdicion()
        avanzar()

        assertNull(vm.uiState.value.conflictoPendiente)
        assertNull(vm.uiState.value.edicion)
        assertEquals(
            ModalidadBloque.PRESENCIAL,
            db.bloquesDeClase.value.first { it.id == primero.id }.modalidad
        )

        // Moverlo para que invada el segundo bloque sí avisa y actualiza al confirmar.
        vm.abrirEdicionBloque(primero.id)
        vm.onHoraFinChange("10:30")
        vm.guardarEdicion()
        avanzar()

        assertEquals(1, vm.uiState.value.conflictoPendiente?.conflictos?.size)
        assertEquals(segundo.id, vm.uiState.value.conflictoPendiente?.conflictos?.single()?.bloque?.id)

        vm.confirmarGuardadoPendiente()
        avanzar()

        assertEquals(
            LocalTime.of(10, 30),
            db.bloquesDeClase.value.first { it.id == primero.id }.horaFin
        )
        assertEquals(2, db.bloquesDeClase.value.size)
    }

    @Test
    fun `eliminar un bloque pide confirmacion y luego lo borra`() {
        val ciclo = db.sembrarCiclo("2026-I")
        val curso = db.sembrarCurso(ciclo.id, "Álgebra")
        val bloque = db.sembrarBloque(
            cursoId = curso.id,
            diaSemana = DiaSemana.VIERNES,
            horaInicio = LocalTime.of(8, 0),
            horaFin = LocalTime.of(10, 0)
        )
        val vm = crearViewModel(curso.id)

        vm.pedirEliminarBloque(bloque)
        assertEquals(bloque, vm.uiState.value.bloqueAEliminar)
        assertEquals(1, db.bloquesDeClase.value.size)

        vm.confirmarEliminacion()
        avanzar()

        assertNull(vm.uiState.value.bloqueAEliminar)
        assertTrue(db.bloquesDeClase.value.isEmpty())
    }
}
