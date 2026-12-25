package com.example.planner.viewmodel

import com.example.planner.MainDispatcherRule
import com.example.planner.data.PlannerRepository
import com.example.planner.data.model.EstadoActividad
import com.example.planner.data.model.PrioridadActividad
import com.example.planner.data.model.TipoActividad
import com.example.planner.data.model.estaVencida
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import java.time.LocalDate
import java.time.LocalTime

class ActividadFormViewModelTest {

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
    fun `guardar sin prioridad muestra error y no guarda`() {
        val vm = ActividadFormViewModel(repositorio, null, null)
        vm.onNombreChange("Informe de laboratorio")

        vm.guardar()
        flush()

        val estado = vm.uiState.value
        assertNotNull(estado.errores.prioridad)
        assertFalse(estado.guardado)
        assertTrue(db.actividades.value.isEmpty())
    }

    @Test
    fun `crear actividad guarda los valores elegidos por el usuario`() {
        val ciclo = db.sembrarCiclo("2026-I")
        val curso = db.sembrarCurso(ciclo.id, "Física")
        val vm = ActividadFormViewModel(repositorio, null, curso.id)
        flush()
        // Al crearla desde un curso, ese curso viene preseleccionado.
        assertEquals(curso.id, vm.uiState.value.cursoId)

        vm.onNombreChange("  Laboratorio 1  ")
        vm.onDescripcionChange("   ") // en blanco -> se guarda como null
        vm.onTipoChange(TipoActividad.PROYECTO)
        vm.onFechaLimiteChange(LocalDate.of(2026, 12, 30))
        vm.onPrioridadChange(PrioridadActividad.ALTA)
        vm.onEsfuerzoChange("1,5")
        vm.onEstadoChange(EstadoActividad.EN_PROGRESO)

        vm.guardar()
        flush()

        assertTrue(vm.uiState.value.guardado)
        val actividad = db.actividades.value.single()
        assertEquals("Laboratorio 1", actividad.nombre)
        assertNull(actividad.descripcion)
        assertEquals(TipoActividad.PROYECTO, actividad.tipo)
        assertEquals(curso.id, actividad.cursoId)
        assertEquals(LocalDate.of(2026, 12, 30), actividad.fechaLimite)
        assertEquals(PrioridadActividad.ALTA, actividad.prioridad)
        assertEquals(1.5, actividad.esfuerzoEstimado!!, 0.0)
        assertEquals(EstadoActividad.EN_PROGRESO, actividad.estado)
    }

    @Test
    fun `puede crearse una actividad independiente aunque se entre desde un curso`() {
        val ciclo = db.sembrarCiclo("2026-I")
        val curso = db.sembrarCurso(ciclo.id, "Física")
        val vm = ActividadFormViewModel(repositorio, null, curso.id)
        flush()

        vm.onCursoChange(null)
        vm.onNombreChange("Trámite administrativo")
        vm.onPrioridadChange(PrioridadActividad.BAJA)
        vm.guardar()
        flush()

        assertTrue(vm.uiState.value.guardado)
        assertNull(db.actividades.value.single().cursoId)
    }

    @Test
    fun `cambiar la fecha limite no modifica prioridad ni estado`() {
        val vm = ActividadFormViewModel(repositorio, null, null)
        vm.onNombreChange("Tarea con fecha pasada")
        vm.onPrioridadChange(PrioridadActividad.MEDIA)
        // Fecha límite en el pasado: condición temporal, no un cambio de estado.
        vm.onFechaLimiteChange(LocalDate.now().minusDays(5))
        flush()

        assertEquals(PrioridadActividad.MEDIA, vm.uiState.value.prioridad)
        assertEquals(EstadoActividad.PENDIENTE, vm.uiState.value.estado)

        vm.guardar()
        flush()

        val actividad = db.actividades.value.single()
        assertEquals(PrioridadActividad.MEDIA, actividad.prioridad)
        assertEquals(EstadoActividad.PENDIENTE, actividad.estado)
        // "Vencida" es calculada al vuelo, nunca se guardó como estado.
        assertTrue(actividad.estaVencida(LocalDate.now()))
    }

    @Test
    fun `esfuerzo invalido muestra error y no guarda`() {
        val vm = ActividadFormViewModel(repositorio, null, null)
        vm.onNombreChange("Tarea")
        vm.onPrioridadChange(PrioridadActividad.BAJA)
        vm.onEsfuerzoChange("mucho")

        vm.guardar()
        flush()

        assertNotNull(vm.uiState.value.errores.esfuerzoEstimado)
        assertTrue(db.actividades.value.isEmpty())
    }

    @Test
    fun `editar actividad carga sus valores y actualiza conservando el id`() {
        val ciclo = db.sembrarCiclo("2026-I")
        val curso = db.sembrarCurso(ciclo.id, "Física")
        val base = db.sembrarActividad(
            nombre = "Original",
            cursoId = curso.id,
            estado = EstadoActividad.EN_PROGRESO,
            prioridad = PrioridadActividad.ALTA
        )
        db.updateActividad(
            base.copy(
                descripcion = "Descripción original",
                tipo = TipoActividad.EVALUACION,
                fechaLimite = LocalDate.of(2027, 1, 15),
                esfuerzoEstimado = 2.0
            )
        )

        val vm = ActividadFormViewModel(repositorio, base.id, null)
        flush()
        val inicial = vm.uiState.value
        assertTrue(inicial.esEdicion)
        assertEquals("Original", inicial.nombre)
        assertEquals("Descripción original", inicial.descripcion)
        assertEquals(TipoActividad.EVALUACION, inicial.tipo)
        assertEquals(curso.id, inicial.cursoId)
        assertEquals(LocalDate.of(2027, 1, 15), inicial.fechaLimite)
        assertEquals(PrioridadActividad.ALTA, inicial.prioridad)
        assertEquals("2", inicial.esfuerzoEstimado)
        assertEquals(EstadoActividad.EN_PROGRESO, inicial.estado)

        vm.onPrioridadChange(PrioridadActividad.BAJA)
        vm.onEstadoChange(EstadoActividad.COMPLETADA)
        vm.onEsfuerzoChange("") // quitar el esfuerzo opcional
        vm.guardar()
        flush()

        assertTrue(vm.uiState.value.guardado)
        val actualizada = db.actividades.value.single()
        assertEquals(base.id, actualizada.id)
        assertEquals("Original", actualizada.nombre)
        assertEquals("Descripción original", actualizada.descripcion)
        assertEquals(LocalDate.of(2027, 1, 15), actualizada.fechaLimite)
        assertEquals(PrioridadActividad.BAJA, actualizada.prioridad)
        assertEquals(EstadoActividad.COMPLETADA, actualizada.estado)
        assertNull(actualizada.esfuerzoEstimado)
    }

    @Test
    fun `editar una actividad inexistente marca no encontrada`() {
        val vm = ActividadFormViewModel(repositorio, 999L, null)
        flush()
        assertTrue(vm.uiState.value.noEncontrado)
        assertFalse(vm.uiState.value.cargando)
    }

    @Test
    fun `crear actividad sin unidades valida y guarda el progreso manual`() {
        val vm = ActividadFormViewModel(repositorio, null, null)
        flush()
        vm.onNombreChange("Tarea manual")
        vm.onPrioridadChange(PrioridadActividad.MEDIA)
        vm.onProgresoChange("101")
        vm.guardar()
        flush()

        assertNotNull(vm.uiState.value.errores.progreso)
        assertTrue(db.actividades.value.isEmpty())

        vm.onProgresoChange("35")
        vm.guardar()
        flush()

        assertTrue(vm.uiState.value.guardado)
        assertEquals(35, db.actividades.value.single().progreso)
    }

    @Test
    fun `crear actividad con fecha y hora opcionales guarda la hora limite`() {
        val vm = ActividadFormViewModel(repositorio, null, null)
        vm.onNombreChange("Examen")
        vm.onPrioridadChange(PrioridadActividad.ALTA)
        vm.onFechaLimiteChange(LocalDate.of(2026, 12, 30))
        vm.onHoraLimiteChange(LocalTime.of(18, 30))
        vm.guardar()
        flush()

        assertTrue(vm.uiState.value.guardado)
        val actividad = db.actividades.value.single()
        assertEquals(LocalDate.of(2026, 12, 30), actividad.fechaLimite)
        assertEquals(LocalTime.of(18, 30), actividad.horaLimite)
    }

    @Test
    fun `crear actividad con fecha y sin hora guarda la hora como null`() {
        val vm = ActividadFormViewModel(repositorio, null, null)
        vm.onNombreChange("Examen")
        vm.onPrioridadChange(PrioridadActividad.ALTA)
        vm.onFechaLimiteChange(LocalDate.of(2026, 12, 30))
        vm.guardar()
        flush()

        assertTrue(vm.uiState.value.guardado)
        assertNull(db.actividades.value.single().horaLimite)
    }

    @Test
    fun `la hora se ignora si todavia no hay fecha limite`() {
        val vm = ActividadFormViewModel(repositorio, null, null)

        vm.onHoraLimiteChange(LocalTime.of(9, 0))
        flush()

        assertNull(vm.uiState.value.horaLimite)
    }

    @Test
    fun `quitar la fecha limite tambien quita la hora`() {
        val vm = ActividadFormViewModel(repositorio, null, null)
        vm.onFechaLimiteChange(LocalDate.of(2026, 12, 30))
        vm.onHoraLimiteChange(LocalTime.of(18, 30))
        flush()
        assertEquals(LocalTime.of(18, 30), vm.uiState.value.horaLimite)

        vm.onLimpiarFechaLimite()
        flush()

        assertNull(vm.uiState.value.fechaLimite)
        assertNull(vm.uiState.value.horaLimite)
    }

    @Test
    fun `editar actividad carga y conserva la hora limite`() {
        val base = db.sembrarActividad(
            "Examen",
            fechaLimite = LocalDate.of(2027, 1, 15),
            horaLimite = LocalTime.of(8, 15)
        )
        val vm = ActividadFormViewModel(repositorio, base.id, null)
        flush()
        assertEquals(LocalTime.of(8, 15), vm.uiState.value.horaLimite)

        vm.onPrioridadChange(PrioridadActividad.MEDIA)
        vm.guardar()
        flush()

        assertTrue(vm.uiState.value.guardado)
        assertEquals(LocalTime.of(8, 15), db.actividades.value.single().horaLimite)
    }

    @Test
    fun `validar rechaza hora limite si no hay fecha limite`() {
        val errores = ActividadFormViewModel.validar(
            nombre = "Examen",
            prioridad = PrioridadActividad.MEDIA,
            esfuerzoTexto = "",
            fechaLimite = null,
            horaLimite = LocalTime.of(8, 15)
        )

        assertNotNull(errores.horaLimite)
    }

    @Test
    fun `editar actividad con unidades muestra progreso calculado e ignora el manual`() {
        val actividad = db.sembrarActividad("Informe", progreso = 40)
        db.sembrarSubtarea(actividad.id, "Primera", progreso = 40)

        val vm = ActividadFormViewModel(repositorio, actividad.id, null)
        flush()

        assertTrue(vm.uiState.value.tieneUnidades)
        assertEquals("40", vm.uiState.value.progreso)

        vm.onProgresoChange("99")
        vm.guardar()
        flush()

        assertTrue(vm.uiState.value.guardado)
        assertEquals(40, db.actividades.value.single().progreso)
    }
}
