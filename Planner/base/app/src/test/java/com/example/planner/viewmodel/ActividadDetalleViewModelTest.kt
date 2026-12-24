package com.example.planner.viewmodel

import com.example.planner.MainDispatcherRule
import com.example.planner.data.PlannerRepository
import com.example.planner.data.model.EstadoActividad
import com.example.planner.data.model.PrioridadActividad
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Rule
import org.junit.Test

/**
 * Pruebas de la pantalla de detalle: CRUD de subtareas, independencia de
 * estados y eliminación en cascada de la actividad con confirmación previa.
 */
class ActividadDetalleViewModelTest {

    @get:Rule
    val mainDispatcherRule = MainDispatcherRule()

    private lateinit var db: FakePlannerDatabase
    private lateinit var repositorio: PlannerRepository

    @Before
    fun setUp() {
        db = FakePlannerDatabase()
        repositorio = PlannerRepository(FakeCicloDao(db), FakeCursoDao(db), FakeActividadDao(db), FakeSubtareaDao(db), FakeSesionDao(db), FakeDisponibilidadHabitualDao(db), FakeDisponibilidadExcepcionDao(db), FakeBloqueDeClaseDao(db))
    }

    private fun crearViewModel(actividadId: Long): ActividadDetalleViewModel {
        val vm = ActividadDetalleViewModel(repositorio, actividadId)
        mainDispatcherRule.scheduler.advanceUntilIdle()
        return vm
    }

    @Test
    fun `crea una subtarea con prioridad manual y la lista bajo su actividad`() {
        val actividad = db.sembrarActividad("Informe")
        val otra = db.sembrarActividad("Examen")
        val vm = crearViewModel(actividad.id)

        vm.abrirFormularioNueva()
        vm.onNombreChange("  Investigar fuentes  ")
        vm.onDescripcionChange("   ")
        vm.onPrioridadChange(PrioridadActividad.ALTA)
        vm.guardarSubtarea()
        mainDispatcherRule.scheduler.advanceUntilIdle()

        assertEquals(1, vm.uiState.value.subtareas.size)
        val subtarea = vm.uiState.value.subtareas.single()
        assertEquals(actividad.id, subtarea.actividadId)
        assertEquals("Investigar fuentes", subtarea.nombre)
        assertNull(subtarea.descripcion) // el repositorio normaliza vacío a null
        assertEquals(PrioridadActividad.ALTA, subtarea.prioridad)
        assertEquals(EstadoActividad.PENDIENTE, subtarea.estado)
        assertFalse(vm.uiState.value.formulario.visible)

        // La otra actividad no recibe la subtarea.
        val vmOtra = crearViewModel(otra.id)
        assertTrue(vmOtra.uiState.value.subtareas.isEmpty())
    }

    @Test
    fun `exige nombre y prioridad manual al crear una subtarea`() {
        val actividad = db.sembrarActividad("Informe")
        val vm = crearViewModel(actividad.id)

        vm.abrirFormularioNueva()
        vm.guardarSubtarea()
        mainDispatcherRule.scheduler.advanceUntilIdle()

        assertNotNull(vm.uiState.value.formulario.errores.nombre)
        assertNotNull(vm.uiState.value.formulario.errores.prioridad)
        assertTrue(db.subtareas.value.isEmpty())
    }

    @Test
    fun `editar una subtarea conserva su actividad y no toca otras subtareas`() {
        val actividad = db.sembrarActividad("Informe")
        val primera = db.sembrarSubtarea(actividad.id, "Primera")
        db.sembrarSubtarea(actividad.id, "Segunda")
        val vm = crearViewModel(actividad.id)

        vm.abrirFormularioEdicion(primera)
        vm.onNombreChange("Primera editada")
        vm.onPrioridadChange(PrioridadActividad.BAJA)
        vm.onEstadoChange(EstadoActividad.EN_PROGRESO)
        vm.guardarSubtarea()
        mainDispatcherRule.scheduler.advanceUntilIdle()

        val editada = vm.uiState.value.subtareas.first { it.id == primera.id }
        assertEquals("Primera editada", editada.nombre)
        assertEquals(PrioridadActividad.BAJA, editada.prioridad)
        assertEquals(EstadoActividad.EN_PROGRESO, editada.estado)
        assertEquals(2, vm.uiState.value.subtareas.size)
    }

    @Test
    fun `completar todas las subtareas NO completa la actividad`() {
        val actividad = db.sembrarActividad("Informe", estado = EstadoActividad.PENDIENTE)
        val primera = db.sembrarSubtarea(actividad.id, "Primera")
        val segunda = db.sembrarSubtarea(actividad.id, "Segunda")
        val vm = crearViewModel(actividad.id)

        vm.cambiarEstado(primera, EstadoActividad.COMPLETADA)
        vm.cambiarEstado(segunda, EstadoActividad.COMPLETADA)
        mainDispatcherRule.scheduler.advanceUntilIdle()

        assertTrue(vm.uiState.value.subtareas.all { it.estado == EstadoActividad.COMPLETADA })
        // Regla de negocio: no hay propagación automática hacia la actividad.
        assertEquals(EstadoActividad.PENDIENTE, vm.uiState.value.actividad?.estado)
        assertEquals(EstadoActividad.PENDIENTE, db.actividades.value.single().estado)
    }

    @Test
    fun `cambiar el estado de la actividad tampoco cambia las subtareas`() {
        val actividad = db.sembrarActividad("Informe", estado = EstadoActividad.PENDIENTE)
        db.sembrarSubtarea(actividad.id, "Primera", estado = EstadoActividad.PENDIENTE)
        val vm = crearViewModel(actividad.id)

        // Se edita la actividad por fuera del ViewModel de detalle (como haría
        // el formulario) y se observa que la subtarea conserva su estado.
        kotlinx.coroutines.runBlocking {
            repositorio.updateActividad(actividad.copy(estado = EstadoActividad.COMPLETADA))
        }
        mainDispatcherRule.scheduler.advanceUntilIdle()

        assertEquals(EstadoActividad.COMPLETADA, vm.uiState.value.actividad?.estado)
        assertEquals(EstadoActividad.PENDIENTE, vm.uiState.value.subtareas.single().estado)
    }

    @Test
    fun `eliminar una subtarea pide confirmacion y solo borra esa subtarea`() {
        val actividad = db.sembrarActividad("Informe")
        val primera = db.sembrarSubtarea(actividad.id, "Primera")
        db.sembrarSubtarea(actividad.id, "Segunda")
        db.sembrarSesion(subtareaId = primera.id)
        val vm = crearViewModel(actividad.id)

        vm.pedirEliminacionSubtarea(primera)
        mainDispatcherRule.scheduler.advanceUntilIdle()
        val resumen = vm.uiState.value.resumenSubtareaAEliminar
        assertNotNull(resumen)
        assertEquals(1, resumen!!.cantidadSesiones)
        assertEquals(2, db.subtareas.value.size) // todavía no se borró
        assertEquals(1, db.sesiones.value.size)

        vm.cancelarEliminacionSubtarea()
        assertNull(vm.uiState.value.resumenSubtareaAEliminar)
        assertEquals(2, db.subtareas.value.size)

        vm.pedirEliminacionSubtarea(primera)
        mainDispatcherRule.scheduler.advanceUntilIdle()
        vm.confirmarEliminacionSubtarea()
        mainDispatcherRule.scheduler.advanceUntilIdle()

        assertEquals(listOf("Segunda"), db.subtareas.value.map { it.nombre })
        assertEquals(1, vm.uiState.value.subtareas.size)
        // La sesión de la subtarea se fue en cascada.
        assertTrue(db.sesiones.value.isEmpty())
    }

    @Test
    fun `eliminar la actividad muestra el resumen con subtareas y las borra en cascada`() {
        val ciclo = db.sembrarCiclo("2026-I")
        val curso = db.sembrarCurso(ciclo.id, "Álgebra")
        val actividad = db.sembrarActividad("Informe", curso.id)
        val otra = db.sembrarActividad("Examen", curso.id)
        db.sembrarSubtarea(actividad.id, "Primera")
        db.sembrarSubtarea(actividad.id, "Segunda")
        db.sembrarSubtarea(otra.id, "De la otra")
        val vm = crearViewModel(actividad.id)

        vm.pedirEliminacionActividad()
        mainDispatcherRule.scheduler.advanceUntilIdle()

        val resumen = vm.uiState.value.resumenActividadAEliminar
        assertNotNull(resumen)
        assertEquals(2, resumen!!.cantidadSubtareas)
        assertEquals(0, resumen.cantidadSesiones)
        // El resumen no borra: actividad y subtareas siguen ahí.
        assertEquals(2, db.actividades.value.size)
        assertEquals(3, db.subtareas.value.size)

        vm.cancelarEliminacionActividad()
        assertNull(vm.uiState.value.resumenActividadAEliminar)

        vm.pedirEliminacionActividad()
        mainDispatcherRule.scheduler.advanceUntilIdle()
        vm.confirmarEliminacionActividad()
        mainDispatcherRule.scheduler.advanceUntilIdle()

        assertTrue(vm.uiState.value.actividadEliminada)
        assertEquals(listOf(otra), db.actividades.value)
        // Solo sobrevive la subtarea de la actividad que no se borró.
        assertEquals(listOf("De la otra"), db.subtareas.value.map { it.nombre })
        assertEquals(listOf(curso), db.cursos.value)
    }

    @Test
    fun `el resumen de ciclo y curso incluye las subtareas que se borraran`() = kotlinx.coroutines.runBlocking {
        val ciclo = db.sembrarCiclo("2026-I")
        val curso = db.sembrarCurso(ciclo.id, "Álgebra")
        val act = db.sembrarActividad("Informe", curso.id)
        val sub = db.sembrarSubtarea(act.id, "Primera")
        db.sembrarSubtarea(act.id, "Segunda")
        db.sembrarSesion(actividadId = act.id)
        db.sembrarSesion(subtareaId = sub.id)

        assertEquals(2, repositorio.obtenerResumenEliminacionCurso(curso).cantidadSubtareas)
        assertEquals(2, repositorio.obtenerResumenEliminacionCurso(curso).cantidadSesiones)
        assertEquals(2, repositorio.obtenerResumenEliminacionCiclo(ciclo).cantidadSubtareas)
        assertEquals(2, repositorio.obtenerResumenEliminacionCiclo(ciclo).cantidadSesiones)
        assertEquals(2, repositorio.obtenerResumenEliminacionActividad(act).cantidadSubtareas)
        assertEquals(2, repositorio.obtenerResumenEliminacionActividad(act).cantidadSesiones)
        assertEquals(1, repositorio.obtenerResumenEliminacionSubtarea(sub).cantidadSesiones)
    }

    // ------------------------------------------------- Progreso y pesos (UI)

    @Test
    fun `crear subtarea sin sesiones valida y guarda el progreso manual`() {
        val actividad = db.sembrarActividad("Informe")
        val vm = crearViewModel(actividad.id)

        vm.abrirFormularioNueva()
        vm.onNombreChange("Manual")
        vm.onPrioridadChange(PrioridadActividad.MEDIA)
        vm.onProgresoChange("120")
        vm.guardarSubtarea()
        mainDispatcherRule.scheduler.advanceUntilIdle()

        assertNotNull(vm.uiState.value.formulario.errores.progreso)
        assertTrue(db.subtareas.value.isEmpty())

        vm.onProgresoChange("45")
        vm.guardarSubtarea()
        mainDispatcherRule.scheduler.advanceUntilIdle()

        assertFalse(vm.uiState.value.formulario.visible)
        assertEquals(45, db.subtareas.value.single().progreso)
        assertEquals(45, vm.uiState.value.actividad?.progreso)
    }

    @Test
    fun `editar subtarea con sesiones ignora el progreso manual y usa el de sus sesiones`() {
        val actividad = db.sembrarActividad("Informe", progreso = 60)
        val subtarea = db.sembrarSubtarea(actividad.id, "Con sesiones", progreso = 60)
        db.sembrarSesion(subtareaId = subtarea.id, progreso = 60)
        val vm = crearViewModel(actividad.id)

        vm.abrirFormularioEdicion(subtarea)
        assertTrue(vm.uiState.value.formulario.tieneSesiones)
        assertEquals("60", vm.uiState.value.formulario.progreso)

        vm.onProgresoChange("99")
        vm.guardarSubtarea()
        mainDispatcherRule.scheduler.advanceUntilIdle()

        assertFalse(vm.uiState.value.formulario.visible)
        assertEquals(60, db.subtareas.value.single().progreso)
        assertEquals(60, db.actividades.value.single().progreso)
    }

    @Test
    fun `agregar subtarea en modo equitativo no abre dialogo y recalcula en vivo`() {
        val actividad = db.sembrarActividad("Informe", progreso = 50)
        db.sembrarSubtarea(actividad.id, "Existente", progreso = 50)
        val vm = crearViewModel(actividad.id)

        vm.abrirFormularioNueva()
        vm.onNombreChange("Nueva")
        vm.onPrioridadChange(PrioridadActividad.MEDIA)
        vm.onProgresoChange("100")
        vm.guardarSubtarea()
        mainDispatcherRule.scheduler.advanceUntilIdle()

        assertNull(vm.uiState.value.dialogoPesos)
        assertFalse(vm.uiState.value.formulario.visible)
        assertEquals(2, db.subtareas.value.size)
        // (50 + 100) / 2 = 75
        assertEquals(75, vm.uiState.value.actividad?.progreso)
    }

    @Test
    fun `agregar subtarea en modo personalizado abre dialogo y valida antes de guardar`() {
        val actividad = db.sembrarActividad("Informe", progreso = 50)
        val existente = db.sembrarSubtarea(
            actividad.id,
            "Existente",
            progreso = 50,
            pesoPorcentual = 100
        )
        val vm = crearViewModel(actividad.id)

        vm.abrirFormularioNueva()
        vm.onNombreChange("Nueva")
        vm.onPrioridadChange(PrioridadActividad.MEDIA)
        vm.onPesoChange("20")
        vm.guardarSubtarea()
        mainDispatcherRule.scheduler.advanceUntilIdle()

        val dialogo = vm.uiState.value.dialogoPesos
        assertNotNull(dialogo)
        assertEquals(2, dialogo!!.unidades.size)
        assertEquals(
            "100",
            dialogo.unidades.first { it.clave == claveSubtarea(existente.id) }.pesoTexto
        )
        assertEquals(
            "20",
            dialogo.unidades.first { it.clave == CLAVE_NUEVA }.pesoTexto
        )
        // Todavía no se guardó nada.
        assertEquals(1, db.subtareas.value.size)
        assertTrue(vm.uiState.value.formulario.visible)

        // 100 + 20 = 120: error visible y no se guarda.
        vm.confirmarDialogoPesos()
        mainDispatcherRule.scheduler.advanceUntilIdle()
        assertNotNull(vm.uiState.value.dialogoPesos?.error)
        assertEquals(1, db.subtareas.value.size)
        assertTrue(vm.uiState.value.formulario.visible)

        // Se ajusta la unidad existente a 80: 80 + 20 = 100.
        vm.onDialogoPesosPesoChange(claveSubtarea(existente.id), "80")
        vm.confirmarDialogoPesos()
        mainDispatcherRule.scheduler.advanceUntilIdle()

        assertNull(vm.uiState.value.dialogoPesos)
        assertFalse(vm.uiState.value.formulario.visible)
        assertEquals(2, db.subtareas.value.size)
        assertEquals(80, db.subtareas.value.first { it.id == existente.id }.pesoPorcentual)
        val nueva = db.subtareas.value.first { it.id != existente.id }
        assertEquals(20, nueva.pesoPorcentual)
        assertEquals(0, nueva.progreso)
        // 80 % * 50 + 20 % * 0 = 40
        assertEquals(40, vm.uiState.value.actividad?.progreso)
    }

    @Test
    fun `cancelar el dialogo de pesos no guarda la subtarea y mantiene el formulario`() {
        val actividad = db.sembrarActividad("Informe", progreso = 50)
        db.sembrarSubtarea(actividad.id, "Existente", progreso = 50, pesoPorcentual = 100)
        val vm = crearViewModel(actividad.id)

        vm.abrirFormularioNueva()
        vm.onNombreChange("Nueva")
        vm.onPrioridadChange(PrioridadActividad.MEDIA)
        vm.onPesoChange("20")
        vm.guardarSubtarea()
        mainDispatcherRule.scheduler.advanceUntilIdle()
        assertNotNull(vm.uiState.value.dialogoPesos)

        vm.cancelarDialogoPesos()

        assertNull(vm.uiState.value.dialogoPesos)
        assertTrue(vm.uiState.value.formulario.visible)
        assertEquals("Nueva", vm.uiState.value.formulario.nombre)
        assertEquals(1, db.subtareas.value.size)
        assertEquals(50, vm.uiState.value.actividad?.progreso)
    }

    @Test
    fun `eliminar subtarea en modo personalizado pide reequilibrar antes de borrar`() {
        val actividad = db.sembrarActividad("Informe", progreso = 60)
        val sub1 = db.sembrarSubtarea(actividad.id, "A", progreso = 100, pesoPorcentual = 60)
        val sub2 = db.sembrarSubtarea(actividad.id, "B", progreso = 0, pesoPorcentual = 40)
        val vm = crearViewModel(actividad.id)

        vm.pedirEliminacionSubtarea(sub2)
        mainDispatcherRule.scheduler.advanceUntilIdle()
        assertNotNull(vm.uiState.value.resumenSubtareaAEliminar)

        vm.confirmarEliminacionSubtarea()
        mainDispatcherRule.scheduler.advanceUntilIdle()

        // No se borra: se abre el diálogo con la unidad restante (60 %).
        assertNull(vm.uiState.value.resumenSubtareaAEliminar)
        assertEquals(2, db.subtareas.value.size)
        val dialogo = vm.uiState.value.dialogoPesos
        assertNotNull(dialogo)
        assertEquals(1, dialogo!!.unidades.size)
        assertEquals(claveSubtarea(sub1.id), dialogo.unidades.single().clave)
        assertEquals("60", dialogo.unidades.single().pesoTexto)

        // Confirmar sin ajustar deja el error y no borra.
        vm.confirmarDialogoPesos()
        mainDispatcherRule.scheduler.advanceUntilIdle()
        assertNotNull(vm.uiState.value.dialogoPesos?.error)
        assertEquals(2, db.subtareas.value.size)

        // Ajustar a 100 y confirmar ejecuta el borrado en una sola operación.
        vm.onDialogoPesosPesoChange(claveSubtarea(sub1.id), "100")
        vm.confirmarDialogoPesos()
        mainDispatcherRule.scheduler.advanceUntilIdle()

        assertNull(vm.uiState.value.dialogoPesos)
        assertEquals(listOf(sub1.id), db.subtareas.value.map { it.id })
        assertEquals(100, db.subtareas.value.single().pesoPorcentual)
        assertEquals(100, vm.uiState.value.actividad?.progreso)
    }
}
