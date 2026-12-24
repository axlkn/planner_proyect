package com.example.planner.viewmodel

import com.example.planner.MainDispatcherRule
import com.example.planner.data.PlannerRepository
import com.example.planner.data.model.DiaSemana
import com.example.planner.data.model.EstadoActividad
import com.example.planner.data.model.EstadoSesion
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import java.time.LocalDate
import java.time.LocalDateTime
import java.time.LocalTime

/**
 * Pruebas del ViewModel de sesiones: formulario simple, acciones manuales
 * separadas (iniciar/pausar/reanudar/finalizar) con reloj inyectado, progreso
 * parcial declarado solo al pausar y eliminación con confirmación.
 */
class SesionesViewModelTest {

    @get:Rule
    val mainDispatcherRule = MainDispatcherRule()

    private lateinit var db: FakePlannerDatabase
    private lateinit var repositorio: PlannerRepository

    /** Reloj falso controlado por cada prueba. */
    private var ahora: LocalDateTime = LocalDateTime.of(2026, 12, 21, 10, 0)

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

    private fun crearViewModel(actividadId: Long): SesionesViewModel {
        val vm = SesionesViewModel(repositorio, actividadId) { ahora }
        mainDispatcherRule.scheduler.advanceUntilIdle()
        return vm
    }

    private fun SesionesViewModel.avanzar() = mainDispatcherRule.scheduler.advanceUntilIdle()

    // -------------------------------------------------------------- Formulario

    @Test
    fun `crea una sesion programada de la actividad y la lista ordenada`() {
        val actividad = db.sembrarActividad("Informe")
        db.sembrarSesion(actividadId = actividad.id) // no programada
        val vm = crearViewModel(actividad.id)

        vm.abrirFormularioNueva()
        vm.onFechaChange(LocalDate.of(2026, 12, 22))
        vm.onHoraChange("09:30")
        vm.onDuracionChange("45")
        vm.guardarSesion()
        vm.avanzar()

        assertFalse(vm.uiState.value.formulario.visible)
        assertEquals(2, vm.uiState.value.sesiones.size)
        // Primero la programada; al final la no programada.
        val programada = vm.uiState.value.sesiones.first()
        assertEquals(actividad.id, programada.actividadId)
        assertNull(programada.subtareaId)
        assertEquals(LocalDateTime.of(2026, 12, 22, 9, 30), programada.fechaHoraProgramada)
        assertEquals(45, programada.duracionPlanificadaMinutos)
        assertEquals(EstadoSesion.PENDIENTE, programada.estado)
        assertNull(vm.uiState.value.sesiones.last().fechaHoraProgramada)
    }

    @Test
    fun `crea una sesion de subtarea sin fecha ni duracion`() {
        val actividad = db.sembrarActividad("Informe")
        val subtarea = db.sembrarSubtarea(actividad.id, "Primera")
        val vm = crearViewModel(actividad.id)

        vm.abrirFormularioNueva(subtareaId = subtarea.id)
        vm.onDuracionChange("  ") // vacío = sin duración
        vm.guardarSesion()
        vm.avanzar()

        val sesion = vm.uiState.value.sesiones.single()
        assertNull(sesion.actividadId)
        assertEquals(subtarea.id, sesion.subtareaId)
        assertNull(sesion.fechaHoraProgramada)
        assertNull(sesion.duracionPlanificadaMinutos)
    }

    @Test
    fun `exige fecha y hora juntas y duracion positiva en el formulario`() {
        val actividad = db.sembrarActividad("Informe")
        val vm = crearViewModel(actividad.id)

        vm.abrirFormularioNueva()
        vm.onHoraChange("10:00") // hora sin fecha
        vm.onDuracionChange("0")
        vm.guardarSesion()
        vm.avanzar()

        assertNotNull(vm.uiState.value.formulario.errores.fechaHora)
        assertNotNull(vm.uiState.value.formulario.errores.duracion)
        assertTrue(db.sesiones.value.isEmpty())

        vm.onFechaChange(LocalDate.of(2026, 12, 22))
        vm.onHoraChange("25:00") // hora fuera de rango
        vm.onDuracionChange("abc")
        vm.guardarSesion()
        vm.avanzar()
        assertNotNull(vm.uiState.value.formulario.errores.fechaHora)
        assertNotNull(vm.uiState.value.formulario.errores.duracion)

        vm.onHoraChange("9:30") // se acepta sin cero inicial
        vm.onDuracionChange("30")
        vm.guardarSesion()
        vm.avanzar()

        assertFalse(vm.uiState.value.formulario.visible)
        assertEquals(LocalTime.of(9, 30), db.sesiones.value.single().fechaHoraProgramada?.toLocalTime())
    }

    @Test
    fun `valida que la subtarea elegida siga existiendo`() {
        val resultado = SesionesViewModel.validarFormulario(
            subtareaId = 99L,
            subtareas = emptyList(),
            fecha = null,
            horaTexto = "",
            duracionTexto = ""
        )
        assertNotNull(resultado.errores.asociacion)
        assertTrue(resultado.errores.hayErrores)
        assertEquals(LocalTime.of(9, 5), SesionesViewModel.parsearHora("9:05"))
        assertNull(SesionesViewModel.parsearHora("9:5"))
        assertNull(SesionesViewModel.parsearHora("24:00"))
    }

    @Test
    fun `muestra error de superposicion y no guarda la sesion`() {
        val actividad = db.sembrarActividad("Informe")
        val inicio = LocalDateTime.of(2026, 12, 22, 10, 0)
        db.sembrarSesion(
            actividadId = actividad.id,
            fechaHoraProgramada = inicio,
            duracionPlanificadaMinutos = 60
        )
        val vm = crearViewModel(actividad.id)

        vm.abrirFormularioNueva()
        vm.onFechaChange(LocalDate.of(2026, 12, 22))
        vm.onHoraChange("10:30")
        vm.onDuracionChange("30")
        vm.guardarSesion()
        vm.avanzar()

        assertNotNull(vm.uiState.value.formulario.errores.superposicion)
        assertTrue(vm.uiState.value.formulario.visible)
        assertFalse(vm.uiState.value.formulario.guardando)
        assertEquals(1, db.sesiones.value.size)
    }

    @Test
    fun `editar una sesion precarga campos y permite cambiar duracion en marcha sin tocar su estado`() {
        val actividad = db.sembrarActividad("Informe")
        val inicio = LocalDateTime.of(2026, 12, 22, 10, 0)
        val sesion = db.sembrarSesion(
            actividadId = actividad.id,
            fechaHoraProgramada = inicio,
            duracionPlanificadaMinutos = 30
        )
        val vm = crearViewModel(actividad.id)
        ahora = LocalDateTime.of(2026, 12, 21, 10, 0)
        vm.iniciarSesion(sesion)
        vm.avanzar()
        assertEquals(EstadoSesion.EN_MARCHA, db.sesiones.value.single().estado)

        vm.abrirFormularioEdicion(vm.uiState.value.sesiones.single())
        val form = vm.uiState.value.formulario
        assertTrue(form.esEdicion)
        assertEquals(LocalDate.of(2026, 12, 22), form.fechaProgramada)
        assertEquals("10:00", form.horaProgramada)
        assertEquals("30", form.duracionMinutos)

        vm.onDuracionChange("90")
        vm.guardarSesion()
        vm.avanzar()

        val guardada = db.sesiones.value.single()
        assertEquals(90, guardada.duracionPlanificadaMinutos)
        assertEquals(EstadoSesion.EN_MARCHA, guardada.estado)
        assertEquals(ahora, guardada.horaInicioReal)
    }

    @Test
    fun `limpiar fecha y hora deja la sesion no programada`() {
        val actividad = db.sembrarActividad("Informe")
        val vm = crearViewModel(actividad.id)

        vm.abrirFormularioNueva()
        vm.onFechaChange(LocalDate.of(2026, 12, 22))
        vm.onHoraChange("10:00")
        vm.onLimpiarFechaHora()
        vm.guardarSesion()
        vm.avanzar()

        assertNull(db.sesiones.value.single().fechaHoraProgramada)
    }

    // ------------------------------------------------------- Acciones manuales

    @Test
    fun `flujo manual iniciar pausar reanudar finalizar con reloj inyectado`() {
        val actividad = db.sembrarActividad("Informe", estado = EstadoActividad.PENDIENTE)
        val sesion = db.sembrarSesion(
            actividadId = actividad.id,
            fechaHoraProgramada = LocalDateTime.of(2026, 12, 21, 10, 0),
            duracionPlanificadaMinutos = 30
        )
        val vm = crearViewModel(actividad.id)

        // Iniciar: hora real, fin esperado y promoción de la actividad.
        ahora = LocalDateTime.of(2026, 12, 21, 10, 5)
        vm.iniciarSesion(sesion)
        vm.avanzar()
        var actual = vm.uiState.value.sesiones.single()
        assertEquals(EstadoSesion.EN_MARCHA, actual.estado)
        assertEquals(ahora, actual.horaInicioReal)
        assertEquals(ahora.plusMinutes(30), actual.horaFinEsperada)
        assertEquals(EstadoActividad.EN_PROGRESO, db.actividades.value.single().estado)

        // Pausar: se detiene el conteo y se declara el progreso en el diálogo.
        ahora = ahora.plusMinutes(20)
        vm.pedirPausa(actual)
        assertNotNull(vm.uiState.value.pausaPendiente)
        // El campo arranca vacío: no se concatena con el progreso previo al teclear.
        assertEquals("", vm.uiState.value.pausaPendiente?.progreso)
        vm.onProgresoPausaChange("60")
        vm.confirmarPausa()
        vm.avanzar()

        actual = vm.uiState.value.sesiones.single()
        assertNull(vm.uiState.value.pausaPendiente)
        assertEquals(EstadoSesion.PAUSADA, actual.estado)
        assertEquals(20, actual.tiempoTrabajadoMinutos)
        assertEquals(60, actual.progreso)

        // El tiempo no corre mientras está pausada.
        ahora = ahora.plusMinutes(45)
        vm.reanudarSesion(actual)
        vm.avanzar()
        actual = vm.uiState.value.sesiones.single()
        assertEquals(EstadoSesion.EN_MARCHA, actual.estado)
        assertEquals(20, actual.tiempoTrabajadoMinutos)

        // Finalizar: suma el tramo activo y NO completa la actividad.
        ahora = ahora.plusMinutes(15)
        vm.finalizarSesion(actual)
        vm.avanzar()
        actual = vm.uiState.value.sesiones.single()
        assertEquals(EstadoSesion.FINALIZADA, actual.estado)
        assertEquals(35, actual.tiempoTrabajadoMinutos)
        // Al finalizar, progreso pasa a 100 (no queda el 60 de la última pausa).
        assertEquals(100, actual.progreso)
        assertEquals(EstadoActividad.EN_PROGRESO, db.actividades.value.single().estado)
    }

    @Test
    fun `el dialogo de pausa valida el progreso y permite cancelar sin pausar`() {
        val actividad = db.sembrarActividad("Informe")
        val sesion = db.sembrarSesion(actividadId = actividad.id)
        val vm = crearViewModel(actividad.id)

        vm.iniciarSesion(sesion)
        vm.avanzar()
        vm.pedirPausa(vm.uiState.value.sesiones.single())

        vm.onProgresoPausaChange("101")
        vm.confirmarPausa()
        vm.avanzar()
        assertNotNull(vm.uiState.value.pausaPendiente?.error)
        assertEquals(EstadoSesion.EN_MARCHA, db.sesiones.value.single().estado)

        vm.onProgresoPausaChange("abc")
        vm.confirmarPausa()
        vm.avanzar()
        assertNotNull(vm.uiState.value.pausaPendiente?.error)

        vm.cancelarPausa()
        assertNull(vm.uiState.value.pausaPendiente)
        assertEquals(EstadoSesion.EN_MARCHA, db.sesiones.value.single().estado)

        // Pausar con progreso vacío es válido: conserva el progreso actual (0) y no se infiere del tiempo.
        vm.pedirPausa(db.sesiones.value.single())
        vm.onProgresoPausaChange("  ")
        vm.confirmarPausa()
        vm.avanzar()
        assertNull(vm.uiState.value.pausaPendiente)
        val pausada = db.sesiones.value.single()
        assertEquals(EstadoSesion.PAUSADA, pausada.estado)
        assertEquals(0, pausada.progreso)
    }

    @Test
    fun `una accion invalida informa el error y no modifica la sesion`() {
        val actividad = db.sembrarActividad("Informe")
        val sesion = db.sembrarSesion(actividadId = actividad.id)
        val vm = crearViewModel(actividad.id)

        // La sesión está PENDIENTE: reanudar no es válido.
        vm.reanudarSesion(sesion)
        vm.avanzar()

        assertNotNull(vm.uiState.value.mensajeError)
        assertEquals(EstadoSesion.PENDIENTE, db.sesiones.value.single().estado)
        vm.consumirMensajeError()
        assertNull(vm.uiState.value.mensajeError)
    }

    // --------------------------------------------------------------- Eliminar

    @Test
    fun `eliminar una sesion pide confirmacion y no afecta a la actividad ni subtarea`() {
        val actividad = db.sembrarActividad("Informe", estado = EstadoActividad.PENDIENTE)
        val subtarea = db.sembrarSubtarea(actividad.id, "Primera")
        val sesion = db.sembrarSesion(subtareaId = subtarea.id)
        db.sembrarSesion(actividadId = actividad.id)
        val vm = crearViewModel(actividad.id)

        vm.pedirEliminacionSesion(sesion)
        assertEquals(sesion.id, vm.uiState.value.sesionAEliminar?.id)
        assertEquals(2, db.sesiones.value.size) // todavía no se borró

        vm.cancelarEliminacionSesion()
        assertNull(vm.uiState.value.sesionAEliminar)
        assertEquals(2, db.sesiones.value.size)

        vm.pedirEliminacionSesion(sesion)
        vm.confirmarEliminacionSesion()
        vm.avanzar()

        assertNull(vm.uiState.value.sesionAEliminar)
        assertEquals(1, db.sesiones.value.size)
        assertEquals(actividad, db.actividades.value.single())
        assertEquals(subtarea, db.subtareas.value.single())
        assertEquals(1, vm.uiState.value.sesiones.size)
    }

    @Test
    fun `solo lista las sesiones de la actividad y de sus subtareas`() {
        val actividad = db.sembrarActividad("Informe")
        val otra = db.sembrarActividad("Examen")
        val subtarea = db.sembrarSubtarea(actividad.id, "Primera")
        db.sembrarSesion(actividadId = actividad.id)
        db.sembrarSesion(subtareaId = subtarea.id)
        db.sembrarSesion(actividadId = otra.id)

        val vm = crearViewModel(actividad.id)

        assertEquals(2, vm.uiState.value.sesiones.size)
        assertTrue(vm.uiState.value.sesiones.none { it.actividadId == otra.id })
    }

    // ------------------------------------------- Formulario global (calendario)

    private fun crearViewModelGlobal(fechaHoraInicial: LocalDateTime?): SesionesViewModel {
        val vm = SesionesViewModel(repositorio, actividadId = null, fechaHoraInicial = fechaHoraInicial)
        mainDispatcherRule.scheduler.advanceUntilIdle()
        return vm
    }

    @Test
    fun `formulario global precarga fecha y hora y exige elegir actividad`() {
        val actividad = db.sembrarActividad("Informe")
        val subtarea = db.sembrarSubtarea(actividad.id, "Primera")
        val inicio = LocalDateTime.of(2026, 12, 22, 10, 0)
        val vm = crearViewModelGlobal(inicio)

        val formInicial = vm.uiState.value.formulario
        assertTrue(formInicial.visible)
        assertEquals(LocalDate.of(2026, 12, 22), formInicial.fechaProgramada)
        assertEquals("10:00", formInicial.horaProgramada)
        assertNull(formInicial.actividadSeleccionadaId)

        vm.guardarSesion()
        vm.avanzar()
        assertNotNull(vm.uiState.value.formulario.errores.asociacion)
        assertTrue(db.sesiones.value.isEmpty())

        vm.onActividadChange(actividad.id)
        vm.onSubtareaChange(subtarea.id)
        vm.onDuracionChange("45")
        vm.guardarSesion()
        vm.avanzar()

        assertFalse(vm.uiState.value.formulario.visible)
        assertTrue(vm.uiState.value.sesionGuardada)
        val sesion = db.sesiones.value.single()
        assertNull(sesion.actividadId)
        assertEquals(subtarea.id, sesion.subtareaId)
        assertEquals(inicio, sesion.fechaHoraProgramada)
        assertEquals(45, sesion.duracionPlanificadaMinutos)
        vm.consumirSesionGuardada()
        assertFalse(vm.uiState.value.sesionGuardada)
    }

    @Test
    fun `formulario global aplica validacion de superposicion y de subtarea ajena`() {
        val actividad = db.sembrarActividad("Informe")
        val otra = db.sembrarActividad("Examen")
        val subtareaDeOtra = db.sembrarSubtarea(otra.id, "De examen")
        db.sembrarSesion(
            actividadId = actividad.id,
            fechaHoraProgramada = LocalDateTime.of(2026, 12, 22, 10, 0),
            duracionPlanificadaMinutos = 60
        )
        val vm = crearViewModelGlobal(LocalDateTime.of(2026, 12, 22, 10, 0))

        vm.onActividadChange(actividad.id)
        vm.onDuracionChange("30")
        vm.guardarSesion()
        vm.avanzar()
        assertNotNull(vm.uiState.value.formulario.errores.superposicion)
        assertTrue(vm.uiState.value.formulario.visible)
        assertEquals(1, db.sesiones.value.size)

        // La subtarea pertenece a otra actividad: el VM solo admite las de la
        // actividad seleccionada, igual que el XOR que revalida el repositorio.
        vm.onActividadChange(actividad.id)
        vm.onSubtareaChange(subtareaDeOtra.id)
        vm.onDuracionChange("")
        vm.guardarSesion()
        vm.avanzar()
        assertNotNull(vm.uiState.value.formulario.errores.asociacion)
        assertEquals(1, db.sesiones.value.size)
    }

    // ------------------------------------------------- Progreso y pesos (UI)

    @Test
    fun `pausar y finalizar actualizan el progreso de sesion y actividad sin completarla`() {
        val actividad = db.sembrarActividad("Informe", estado = EstadoActividad.PENDIENTE)
        val sesion = db.sembrarSesion(actividadId = actividad.id)
        val vm = crearViewModel(actividad.id)

        ahora = LocalDateTime.of(2026, 12, 21, 10, 0)
        vm.iniciarSesion(sesion)
        vm.avanzar()
        assertEquals(EstadoActividad.EN_PROGRESO, db.actividades.value.single().estado)

        ahora = ahora.plusMinutes(15)
        vm.pedirPausa(vm.uiState.value.sesiones.single())
        vm.onProgresoPausaChange("40")
        vm.confirmarPausa()
        vm.avanzar()
        assertEquals(40, vm.uiState.value.sesiones.single().progreso)
        assertEquals(40, db.actividades.value.single().progreso)

        // Pausar en blanco conserva el progreso previo de la sesión.
        ahora = ahora.plusMinutes(10)
        vm.reanudarSesion(vm.uiState.value.sesiones.single())
        vm.avanzar()
        vm.pedirPausa(vm.uiState.value.sesiones.single())
        // Aunque haya progreso previo (40), el campo arranca vacío.
        assertEquals("", vm.uiState.value.pausaPendiente?.progreso)
        vm.onProgresoPausaChange("")
        vm.confirmarPausa()
        vm.avanzar()
        val pausada = vm.uiState.value.sesiones.single()
        assertEquals(40, pausada.progreso)
        assertEquals(40, db.actividades.value.single().progreso)

        // Finalizar lleva la sesión al 100 % y recalcula, sin cambiar estados.
        ahora = ahora.plusMinutes(10)
        vm.reanudarSesion(pausada)
        vm.avanzar()
        vm.finalizarSesion(vm.uiState.value.sesiones.single())
        vm.avanzar()
        assertEquals(100, vm.uiState.value.sesiones.single().progreso)
        assertEquals(100, db.actividades.value.single().progreso)
        assertEquals(EstadoActividad.EN_PROGRESO, db.actividades.value.single().estado)
    }

    @Test
    fun `agregar sesion a una actividad en modo personalizado abre dialogo y valida`() {
        val actividad = db.sembrarActividad("Informe", progreso = 100)
        val existente = db.sembrarSesion(
            actividadId = actividad.id,
            progreso = 100,
            pesoPorcentual = 100
        )
        val vm = crearViewModel(actividad.id)

        vm.abrirFormularioNueva()
        vm.onPesoChange("40") // 100 + 40 = 140
        vm.guardarSesion()
        vm.avanzar()

        val dialogo = vm.uiState.value.dialogoPesos
        assertNotNull(dialogo)
        assertEquals(2, dialogo!!.unidades.size)
        assertEquals(
            "100",
            dialogo.unidades.first { it.clave == claveSesion(existente.id) }.pesoTexto
        )
        assertEquals(
            "40",
            dialogo.unidades.first { it.clave == CLAVE_NUEVA }.pesoTexto
        )
        assertEquals(1, db.sesiones.value.size)
        assertTrue(vm.uiState.value.formulario.visible)

        // Confirmar con suma inválida muestra error y no guarda.
        vm.confirmarDialogoPesos()
        vm.avanzar()
        assertNotNull(vm.uiState.value.dialogoPesos?.error)
        assertEquals(1, db.sesiones.value.size)

        // Ajustar la existente a 60: 60 + 40 = 100.
        vm.onDialogoPesosPesoChange(claveSesion(existente.id), "60")
        vm.confirmarDialogoPesos()
        vm.avanzar()

        assertNull(vm.uiState.value.dialogoPesos)
        assertFalse(vm.uiState.value.formulario.visible)
        assertEquals(2, db.sesiones.value.size)
        assertEquals(60, db.sesiones.value.first { it.id == existente.id }.pesoPorcentual)
        val nueva = db.sesiones.value.first { it.id != existente.id }
        assertEquals(actividad.id, nueva.actividadId)
        assertEquals(40, nueva.pesoPorcentual)
        // 60 % * 100 + 40 % * 0 = 60
        assertEquals(60, db.actividades.value.single().progreso)
    }

    @Test
    fun `agregar sesion en modo equitativo no abre dialogo y recalcula en vivo`() {
        val actividad = db.sembrarActividad("Informe", progreso = 100)
        db.sembrarSesion(actividadId = actividad.id, progreso = 100)
        val vm = crearViewModel(actividad.id)

        vm.abrirFormularioNueva()
        vm.guardarSesion()
        vm.avanzar()

        assertNull(vm.uiState.value.dialogoPesos)
        assertFalse(vm.uiState.value.formulario.visible)
        assertEquals(2, db.sesiones.value.size)
        assertEquals(50, db.actividades.value.single().progreso)
    }

    @Test
    fun `eliminar sesion en modo personalizado pide reequilibrar antes de borrar`() {
        val actividad = db.sembrarActividad("Informe", progreso = 60)
        val s1 = db.sembrarSesion(
            actividadId = actividad.id,
            progreso = 100,
            pesoPorcentual = 60
        )
        val s2 = db.sembrarSesion(
            actividadId = actividad.id,
            progreso = 0,
            pesoPorcentual = 40
        )
        val vm = crearViewModel(actividad.id)

        vm.pedirEliminacionSesion(s2)
        assertNotNull(vm.uiState.value.sesionAEliminar)

        vm.confirmarEliminacionSesion()
        vm.avanzar()

        assertNull(vm.uiState.value.sesionAEliminar)
        assertEquals(2, db.sesiones.value.size)
        val dialogo = vm.uiState.value.dialogoPesos
        assertNotNull(dialogo)
        assertEquals(1, dialogo!!.unidades.size)
        assertEquals(claveSesion(s1.id), dialogo.unidades.single().clave)
        assertEquals("60", dialogo.unidades.single().pesoTexto)

        // Confirmar sin ajustar deja el error y no borra.
        vm.confirmarDialogoPesos()
        vm.avanzar()
        assertNotNull(vm.uiState.value.dialogoPesos?.error)
        assertEquals(2, db.sesiones.value.size)

        vm.onDialogoPesosPesoChange(claveSesion(s1.id), "100")
        vm.confirmarDialogoPesos()
        vm.avanzar()

        assertNull(vm.uiState.value.dialogoPesos)
        assertEquals(listOf(s1.id), db.sesiones.value.map { it.id })
        assertEquals(100, db.sesiones.value.single().pesoPorcentual)
        assertEquals(100, db.actividades.value.single().progreso)
    }

    @Test
    fun `mover sesion entre subtareas resuelve los dialogos de origen y destino`() {
        val actividad = db.sembrarActividad("Informe")
        val a = db.sembrarSubtarea(actividad.id, "A")
        val b = db.sembrarSubtarea(actividad.id, "B")
        val s1 = db.sembrarSesion(subtareaId = a.id, progreso = 100, pesoPorcentual = 50)
        val s2 = db.sembrarSesion(subtareaId = a.id, progreso = 0, pesoPorcentual = 50)
        val sB = db.sembrarSesion(subtareaId = b.id, progreso = 0, pesoPorcentual = 100)
        val vm = crearViewModel(actividad.id)

        vm.abrirFormularioEdicion(s1)
        vm.onSubtareaChange(b.id)
        vm.onPesoChange("20") // destino: 100 + 20 = 120
        vm.guardarSesion()
        vm.avanzar()

        // 1) El grupo de origen A queda con s2 al 50 %: hay que reequilibrarlo.
        val dialogoOrigen = vm.uiState.value.dialogoPesos
        assertNotNull(dialogoOrigen)
        assertEquals(1, dialogoOrigen!!.unidades.size)
        assertEquals(claveSesion(s2.id), dialogoOrigen.unidades.single().clave)
        assertEquals("50", dialogoOrigen.unidades.single().pesoTexto)

        // Suma 50 inválida: error y no se mueve ni se borra nada.
        vm.confirmarDialogoPesos()
        vm.avanzar()
        assertNotNull(vm.uiState.value.dialogoPesos?.error)
        assertEquals(3, db.sesiones.value.size)
        assertEquals(a.id, db.sesiones.value.first { it.id == s1.id }.subtareaId)

        // Se lleva s2 al 100 %: origen válido; ahora el destino pide ajuste.
        vm.onDialogoPesosPesoChange(claveSesion(s2.id), "100")
        vm.confirmarDialogoPesos()
        vm.avanzar()

        val dialogoDestino = vm.uiState.value.dialogoPesos
        assertNotNull(dialogoDestino)
        assertEquals(2, dialogoDestino!!.unidades.size)
        assertEquals(
            "100",
            dialogoDestino.unidades.first { it.clave == claveSesion(sB.id) }.pesoTexto
        )
        assertEquals(
            "20",
            dialogoDestino.unidades.first { it.clave == claveSesion(s1.id) }.pesoTexto
        )
        // La sesión todavía no se movió porque el destino aún es inválido.
        assertEquals(a.id, db.sesiones.value.first { it.id == s1.id }.subtareaId)

        // Ajustar la sesión de B a 80 %: 80 + 20 = 100 y se guarda todo junto.
        vm.onDialogoPesosPesoChange(claveSesion(sB.id), "80")
        vm.confirmarDialogoPesos()
        vm.avanzar()

        assertNull(vm.uiState.value.dialogoPesos)
        assertFalse(vm.uiState.value.formulario.visible)
        assertEquals(b.id, db.sesiones.value.first { it.id == s1.id }.subtareaId)
        assertEquals(20, db.sesiones.value.first { it.id == s1.id }.pesoPorcentual)
        assertEquals(80, db.sesiones.value.first { it.id == sB.id }.pesoPorcentual)
        assertEquals(100, db.sesiones.value.first { it.id == s2.id }.pesoPorcentual)
    }

    // ------------------------------------------- Aviso sesión vs bloque (Regla 2)

    @Test
    fun `sesion programada que coincide con un bloque vigente avisa y solo guarda al confirmar`() {
        val ciclo = db.sembrarCiclo(
            "2026-II",
            inicio = LocalDate.of(2026, 12, 1),
            fin = LocalDate.of(2027, 2, 28)
        )
        val curso = db.sembrarCurso(ciclo.id, "Cálculo")
        db.sembrarBloque(
            cursoId = curso.id,
            diaSemana = DiaSemana.MARTES,
            horaInicio = LocalTime.of(9, 0),
            horaFin = LocalTime.of(11, 0)
        )
        val actividad = db.sembrarActividad("Informe")
        val vm = crearViewModel(actividad.id)

        vm.abrirFormularioNueva()
        vm.onFechaChange(LocalDate.of(2026, 12, 22))
        vm.onHoraChange("10:00")
        vm.onDuracionChange("60")
        vm.guardarSesion()
        vm.avanzar()

        val conflicto = vm.uiState.value.conflictoBloques
        assertNotNull(conflicto)
        assertEquals("Cálculo", conflicto!!.conflictos.single().nombreCurso)
        assertTrue(db.sesiones.value.isEmpty())
        assertTrue(vm.uiState.value.formulario.visible)
        assertFalse(vm.uiState.value.formulario.guardando)
        assertNull(vm.uiState.value.formulario.errores.superposicion)

        vm.confirmarGuardadoConBloques()
        vm.avanzar()

        assertNull(vm.uiState.value.conflictoBloques)
        assertFalse(vm.uiState.value.formulario.visible)
        assertEquals(1, db.sesiones.value.size)
        assertEquals(
            LocalDateTime.of(2026, 12, 22, 10, 0),
            db.sesiones.value.single().fechaHoraProgramada
        )
    }

    @Test
    fun `cancelar el aviso de clase conserva el formulario y no guarda la sesion`() {
        val ciclo = db.sembrarCiclo(
            "2026-II",
            inicio = LocalDate.of(2026, 12, 1),
            fin = LocalDate.of(2027, 2, 28)
        )
        val curso = db.sembrarCurso(ciclo.id, "Cálculo")
        db.sembrarBloque(
            cursoId = curso.id,
            diaSemana = DiaSemana.MARTES,
            horaInicio = LocalTime.of(9, 0),
            horaFin = LocalTime.of(11, 0)
        )
        val actividad = db.sembrarActividad("Informe")
        val vm = crearViewModel(actividad.id)

        vm.abrirFormularioNueva()
        vm.onFechaChange(LocalDate.of(2026, 12, 22))
        vm.onHoraChange("10:00")
        vm.onDuracionChange("60")
        vm.guardarSesion()
        vm.avanzar()
        assertNotNull(vm.uiState.value.conflictoBloques)

        vm.cancelarGuardadoConBloques()

        assertNull(vm.uiState.value.conflictoBloques)
        assertTrue(vm.uiState.value.formulario.visible)
        assertEquals("10:00", vm.uiState.value.formulario.horaProgramada)
        assertTrue(db.sesiones.value.isEmpty())
    }

    @Test
    fun `la superposicion con otra sesion sigue siendo bloqueante aunque haya bloque`() {
        val ciclo = db.sembrarCiclo(
            "2026-II",
            inicio = LocalDate.of(2026, 12, 1),
            fin = LocalDate.of(2027, 2, 28)
        )
        val curso = db.sembrarCurso(ciclo.id, "Cálculo")
        db.sembrarBloque(
            cursoId = curso.id,
            diaSemana = DiaSemana.MARTES,
            horaInicio = LocalTime.of(9, 0),
            horaFin = LocalTime.of(11, 0)
        )
        val actividad = db.sembrarActividad("Informe")
        db.sembrarSesion(
            actividadId = actividad.id,
            fechaHoraProgramada = LocalDateTime.of(2026, 12, 22, 10, 0),
            duracionPlanificadaMinutos = 60
        )
        val vm = crearViewModel(actividad.id)

        vm.abrirFormularioNueva()
        vm.onFechaChange(LocalDate.of(2026, 12, 22))
        vm.onHoraChange("10:30")
        vm.onDuracionChange("30")
        vm.guardarSesion()
        vm.avanzar()

        assertNotNull(vm.uiState.value.formulario.errores.superposicion)
        assertNull(vm.uiState.value.conflictoBloques)
        assertTrue(vm.uiState.value.formulario.visible)
        assertEquals(1, db.sesiones.value.size)
    }

    @Test
    fun `no avisa si la sesion cae fuera de la vigencia del ciclo o en otro horario`() {
        val ciclo = db.sembrarCiclo(
            "2026-I",
            inicio = LocalDate.of(2026, 3, 1),
            fin = LocalDate.of(2026, 7, 15)
        )
        val curso = db.sembrarCurso(ciclo.id, "Cálculo")
        db.sembrarBloque(
            cursoId = curso.id,
            diaSemana = DiaSemana.MARTES,
            horaInicio = LocalTime.of(9, 0),
            horaFin = LocalTime.of(11, 0)
        )
        val actividad = db.sembrarActividad("Informe")
        val vm = crearViewModel(actividad.id)

        // Mismo día de la semana y hora, pero fuera del ciclo (diciembre).
        vm.abrirFormularioNueva()
        vm.onFechaChange(LocalDate.of(2026, 12, 22))
        vm.onHoraChange("10:00")
        vm.onDuracionChange("60")
        vm.guardarSesion()
        vm.avanzar()

        assertNull(vm.uiState.value.conflictoBloques)
        assertFalse(vm.uiState.value.formulario.visible)
        assertEquals(1, db.sesiones.value.size)

        // Dentro del ciclo (martes 7 de abril), pero sin coincidencia horaria.
        vm.abrirFormularioNueva()
        vm.onFechaChange(LocalDate.of(2026, 4, 7))
        vm.onHoraChange("15:00")
        vm.onDuracionChange("60")
        vm.guardarSesion()
        vm.avanzar()

        assertNull(vm.uiState.value.conflictoBloques)
        assertFalse(vm.uiState.value.formulario.visible)
        assertEquals(2, db.sesiones.value.size)
    }

    // -------------------------------------- Aviso de fin de sesión (RN-PLA-21)

    @Test
    fun `confirmar continuar limpia el aviso muestra motivacion y no recalcula el fin esperado`() {
        val actividad = db.sembrarActividad("Informe")
        val sesion = db.sembrarSesion(
            actividadId = actividad.id,
            duracionPlanificadaMinutos = 60
        )
        val vm = crearViewModel(actividad.id)
        ahora = LocalDateTime.of(2026, 12, 21, 10, 0)
        vm.iniciarSesion(sesion)
        vm.avanzar()
        val enMarcha = vm.uiState.value.sesiones.single()
        val finEsperado = enMarcha.horaFinEsperada
        val aviso = LocalDateTime.of(2026, 12, 21, 11, 15)
        db.updateSesion(enMarcha.copy(avisoFinalizacionEn = aviso))
        // Refresca el Flow del VM tras la marca del Worker.
        vm.avanzar()
        val conAviso = vm.uiState.value.sesiones.single()
        assertEquals(aviso, conAviso.avisoFinalizacionEn)

        vm.confirmarContinuarSesion(conAviso)
        vm.avanzar()

        val actual = vm.uiState.value.sesiones.single()
        assertNull(actual.avisoFinalizacionEn)
        assertEquals(EstadoSesion.EN_MARCHA, actual.estado)
        assertEquals(finEsperado, actual.horaFinEsperada)
        assertEquals(SesionesViewModel.MENSAJE_MOTIVACION_DESCANSO, vm.uiState.value.mensajeAviso)

        vm.consumirMensajeAviso()
        assertNull(vm.uiState.value.mensajeAviso)
    }
}
