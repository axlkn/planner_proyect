package com.example.planner.viewmodel

import com.example.planner.MainDispatcherRule
import com.example.planner.data.PlannerRepository
import com.example.planner.data.model.DiaSemana
import com.example.planner.data.model.EstadoDisponibilidadDia
import com.example.planner.data.model.EstadoSesion
import com.example.planner.data.model.RangoHorario
import com.example.planner.data.model.Sesion
import com.example.planner.data.model.SesionCalendario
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
 * Pruebas del ViewModel de Disponibilidad personal:
 * - 7 días habituales con franjas o marca de no disponible.
 * - Excepciones por fecha única que reemplazan el habitual solo ese día.
 * - Aviso de conflicto antes de guardar cuando alguna sesión programada
 *   quedaría sin cobertura; "Guardar de todos modos" vs "Cancelar".
 * - Nunca se modifican sesiones existentes y crear sesiones fuera de horario
 *   no genera avisos.
 */
class DisponibilidadViewModelTest {

    @get:Rule
    val mainDispatcherRule = MainDispatcherRule()

    private lateinit var db: FakePlannerDatabase
    private lateinit var repositorio: PlannerRepository
    private lateinit var vm: DisponibilidadViewModel

    /** Miércoles 23 de diciembre de 2026. */
    private val miercoles = LocalDate.of(2026, 12, 23)

    /** Miércoles siguiente (30 de diciembre de 2026). */
    private val miercolesSiguiente = LocalDate.of(2026, 12, 30)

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
        vm = DisponibilidadViewModel(repositorio)
        avanzar()
    }

    private fun avanzar() = mainDispatcherRule.scheduler.advanceUntilIdle()

    private fun sesionProgramada(
        nombre: String = "Informe",
        fechaHora: LocalDateTime
    ): Sesion {
        val actividad = db.sembrarActividad(nombre)
        return db.sembrarSesion(
            actividadId = actividad.id,
            fechaHoraProgramada = fechaHora
        )
    }

    private fun DisponibilidadUiState.dia(diaSemana: DiaSemana): DiaDisponibilidad =
        disponibilidadHabitual.first { it.diaSemana == diaSemana }

    private fun abrirDiaConRango(
        diaSemana: DiaSemana,
        inicio: String,
        fin: String
    ) {
        vm.abrirEdicionDia(diaSemana)
        vm.agregarIntervaloDia()
        vm.onInicioIntervaloDiaChange(0, inicio)
        vm.onFinIntervaloDiaChange(0, fin)
    }

    // ------------------------------------------------------------ Carga inicial

    @Test
    fun `inicializa los siete dias habituales disponibles por defecto`() {
        val estado = vm.uiState.value
        assertFalse(estado.cargando)
        assertEquals(DiaSemana.entries, estado.disponibilidadHabitual.map { it.diaSemana })
        assertTrue(estado.disponibilidadHabitual.all { !it.noDisponible && it.intervalos.isEmpty() })
        assertTrue(estado.excepciones.isEmpty())
        assertNull(estado.confirmacionPendiente)
    }

    // ---------------------------------------------------------- Horario habitual

    @Test
    fun `guardar un dia con franjas validas sin sesiones guarda de inmediato`() {
        abrirDiaConRango(DiaSemana.MIERCOLES, "08:00", "10:00")
        vm.guardarDiaEditado()
        avanzar()

        val estado = vm.uiState.value
        assertNull(estado.confirmacionPendiente)
        assertNull(estado.edicionDia)
        val dia = estado.dia(DiaSemana.MIERCOLES)
        assertFalse(dia.noDisponible)
        assertEquals(
            listOf(RangoHorario(LocalTime.of(8, 0), LocalTime.of(10, 0))),
            dia.intervalos
        )
        // Los demás días no cambian.
        assertEquals(List(6) { emptyList<RangoHorario>() }, estado.disponibilidadHabitual
            .filter { it.diaSemana != DiaSemana.MIERCOLES }
            .map { it.intervalos })
    }

    @Test
    fun `varias franjas se guardan ordenadas por hora de inicio`() {
        vm.abrirEdicionDia(DiaSemana.JUEVES)
        vm.agregarIntervaloDia()
        vm.onInicioIntervaloDiaChange(0, "16:00")
        vm.onFinIntervaloDiaChange(0, "18:00")
        vm.agregarIntervaloDia() // propone 18:00-19:00 a partir de la última
        vm.onInicioIntervaloDiaChange(1, "07:30")
        vm.onFinIntervaloDiaChange(1, "09:00")
        vm.guardarDiaEditado()
        avanzar()

        val dia = vm.uiState.value.dia(DiaSemana.JUEVES)
        assertEquals(
            listOf(
                RangoHorario(LocalTime.of(7, 30), LocalTime.of(9, 0)),
                RangoHorario(LocalTime.of(16, 0), LocalTime.of(18, 0))
            ),
            dia.intervalos
        )
        assertEquals(2, db.intervalosHabituales.value.size)
    }

    @Test
    fun `quitar una franja del borrador no afecta lo guardado hasta guardar`() {
        abrirDiaConRango(DiaSemana.LUNES, "08:00", "10:00")
        vm.guardarDiaEditado()
        avanzar()

        vm.abrirEdicionDia(DiaSemana.LUNES)
        vm.agregarIntervaloDia()
        vm.quitarIntervaloDia(1)
        vm.cerrarEdicionDia()

        assertEquals(
            listOf(RangoHorario(LocalTime.of(8, 0), LocalTime.of(10, 0))),
            vm.uiState.value.dia(DiaSemana.LUNES).intervalos
        )
    }

    @Test
    fun `valida formato de hora y que el fin sea posterior al inicio`() {
        vm.abrirEdicionDia(DiaSemana.MARTES)
        vm.agregarIntervaloDia()
        vm.onInicioIntervaloDiaChange(0, "10:00")
        vm.onFinIntervaloDiaChange(0, "09:00")
        vm.guardarDiaEditado()
        avanzar()

        assertNotNull(vm.uiState.value.edicionDia?.error)
        assertNull(vm.uiState.value.confirmacionPendiente)
        assertTrue(db.intervalosHabituales.value.isEmpty())
        assertEquals(0, vm.uiState.value.dia(DiaSemana.MARTES).intervalos.size)

        vm.onInicioIntervaloDiaChange(0, "abc")
        vm.guardarDiaEditado()
        avanzar()
        assertNotNull(vm.uiState.value.edicionDia?.error)
        assertTrue(db.intervalosHabituales.value.isEmpty())
    }

    @Test
    fun `sesion dentro de la franja no genera aviso`() {
        sesionProgramada(fechaHora = LocalDateTime.of(2026, 12, 23, 9, 30))

        abrirDiaConRango(DiaSemana.MIERCOLES, "08:00", "12:00")
        vm.guardarDiaEditado()
        avanzar()

        assertNull(vm.uiState.value.confirmacionPendiente)
        assertNull(vm.uiState.value.edicionDia)
        assertEquals(
            listOf(RangoHorario(LocalTime.of(8, 0), LocalTime.of(12, 0))),
            vm.uiState.value.dia(DiaSemana.MIERCOLES).intervalos
        )
    }

    @Test
    fun `la franja es semiabierta, una sesion justo al fin queda fuera`() {
        val dentro = sesionProgramada(
            nombre = "Dentro",
            fechaHora = LocalDateTime.of(2026, 12, 23, 8, 0)
        )
        val fuera = sesionProgramada(
            nombre = "Fuera",
            fechaHora = LocalDateTime.of(2026, 12, 23, 10, 0)
        )

        abrirDiaConRango(DiaSemana.MIERCOLES, "08:00", "10:00")
        vm.guardarDiaEditado()
        avanzar()

        val conflicto = vm.uiState.value.confirmacionPendiente
        assertNotNull(conflicto)
        assertEquals(listOf(fuera.id), conflicto!!.sesionesAfectadas.map { it.sesion.id })
        assertTrue(conflicto.sesionesAfectadas.none { it.sesion.id == dentro.id })
    }

    @Test
    fun `sesion fuera de cobertura muestra aviso y no persiste hasta confirmar`() {
        val sesion = sesionProgramada(fechaHora = LocalDateTime.of(2026, 12, 23, 9, 0))
        val sesionesAntes = db.sesiones.value.toList()

        abrirDiaConRango(DiaSemana.MIERCOLES, "14:00", "16:00")
        vm.guardarDiaEditado()
        avanzar()

        val conflicto = vm.uiState.value.confirmacionPendiente
        assertNotNull(conflicto)
        assertEquals(listOf(sesion.id), conflicto!!.sesionesAfectadas.map { it.sesion.id })
        assertEquals("Informe", conflicto.sesionesAfectadas.single().titulo)
        // Nada se ha guardado todavía y el borrador sigue abierto.
        assertFalse(vm.uiState.value.guardando)
        assertTrue(db.intervalosHabituales.value.isEmpty())
        assertNotNull(vm.uiState.value.edicionDia)
        assertNull(vm.uiState.value.dia(DiaSemana.MIERCOLES).intervalos.firstOrNull())

        vm.confirmarCambioPendiente()
        avanzar()

        val estado = vm.uiState.value
        assertNull(estado.confirmacionPendiente)
        assertNull(estado.edicionDia)
        assertEquals(
            listOf(RangoHorario(LocalTime.of(14, 0), LocalTime.of(16, 0))),
            estado.dia(DiaSemana.MIERCOLES).intervalos
        )
        // La sesión existente permanece intacta: no cambia estado ni horario.
        assertEquals(sesionesAntes, db.sesiones.value)
        assertEquals(EstadoSesion.PENDIENTE, db.sesiones.value.single().estado)
    }

    @Test
    fun `cancelar el aviso no guarda y conserva el borrador sin tocar sesiones`() {
        val sesion = sesionProgramada(fechaHora = LocalDateTime.of(2026, 12, 23, 9, 0))
        val sesionesAntes = db.sesiones.value.toList()

        abrirDiaConRango(DiaSemana.MIERCOLES, "14:00", "16:00")
        vm.guardarDiaEditado()
        avanzar()
        assertNotNull(vm.uiState.value.confirmacionPendiente)

        vm.cancelarCambioPendiente()

        val estado = vm.uiState.value
        assertNull(estado.confirmacionPendiente)
        assertNotNull(estado.edicionDia)
        assertEquals(DiaSemana.MIERCOLES, estado.edicionDia?.diaSemana)
        assertEquals(
            listOf(IntervaloEdicion("14:00", "16:00")),
            estado.edicionDia?.intervalos
        )
        assertTrue(db.intervalosHabituales.value.isEmpty())
        assertEquals(sesionesAntes, db.sesiones.value)
        assertEquals(sesion.id, db.sesiones.value.single().id)
    }

    @Test
    fun `marcar un dia no disponible avisa de las sesiones de ese dia y de ningun otro`() {
        val miercoles23 = sesionProgramada(
            nombre = "Cálculo",
            fechaHora = LocalDateTime.of(2026, 12, 23, 9, 0)
        )
        val miercoles30 = sesionProgramada(
            nombre = "Física",
            fechaHora = LocalDateTime.of(2026, 12, 30, 18, 0)
        )
        sesionProgramada(
            nombre = "Martes",
            fechaHora = LocalDateTime.of(2026, 12, 22, 9, 0)
        )
        val sesionesAntes = db.sesiones.value.toList()

        vm.abrirEdicionDia(DiaSemana.MIERCOLES)
        vm.agregarIntervaloDia()
        vm.onNoDisponibleDiaChange(true)
        vm.guardarDiaEditado()
        avanzar()

        val conflicto = vm.uiState.value.confirmacionPendiente
        assertNotNull(conflicto)
        assertEquals(
            listOf(miercoles23.id, miercoles30.id),
            conflicto!!.sesionesAfectadas.map { it.sesion.id }
        )
        // Mientras no se confirme no se guarda la marca.
        assertFalse(vm.uiState.value.dia(DiaSemana.MIERCOLES).noDisponible)

        vm.confirmarCambioPendiente()
        avanzar()

        val dia = vm.uiState.value.dia(DiaSemana.MIERCOLES)
        assertTrue(dia.noDisponible)
        assertTrue(dia.intervalos.isEmpty())
        assertTrue(
            db.intervalosHabituales.value.none {
                it.disponibilidadHabitualId == db.disponibilidadHabitual.value
                    .first { d -> d.diaSemana == DiaSemana.MIERCOLES }.id
            }
        )
        assertEquals(sesionesAntes, db.sesiones.value)
    }

    @Test
    fun `sesiones sin programar no cuentan como conflicto`() {
        val actividad = db.sembrarActividad("Sin fecha")
        db.sembrarSesion(actividadId = actividad.id) // fechaHoraProgramada = null

        vm.abrirEdicionDia(DiaSemana.MIERCOLES)
        vm.onNoDisponibleDiaChange(true)
        vm.guardarDiaEditado()
        avanzar()

        assertNull(vm.uiState.value.confirmacionPendiente)
        assertTrue(vm.uiState.value.dia(DiaSemana.MIERCOLES).noDisponible)
    }

    // --------------------------------------------------------------- Excepciones

    @Test
    fun `excepcion no disponible avisa de las sesiones de esa fecha exacta`() {
        sesionProgramada(fechaHora = LocalDateTime.of(2026, 12, 23, 9, 0))
        sesionProgramada(fechaHora = LocalDateTime.of(2026, 12, 30, 9, 0))

        vm.abrirNuevaExcepcion()
        vm.onFechaExcepcionChange(miercoles)
        vm.onNoDisponibleExcepcionChange(true)
        vm.guardarExcepcionEditada()
        avanzar()

        val conflicto = vm.uiState.value.confirmacionPendiente
        assertNotNull(conflicto)
        assertEquals(1, conflicto!!.sesionesAfectadas.size)
        assertEquals(
            miercoles,
            conflicto.sesionesAfectadas.single().sesion.fechaHoraProgramada?.toLocalDate()
        )
        assertTrue(db.disponibilidadExcepciones.value.isEmpty())

        vm.confirmarCambioPendiente()
        avanzar()

        val excepcion = vm.uiState.value.excepciones.single()
        assertEquals(miercoles, excepcion.fecha)
        assertTrue(excepcion.noDisponible)
        assertTrue(excepcion.intervalos.isEmpty())
        assertNull(vm.uiState.value.edicionExcepcion)
    }

    @Test
    fun `excepcion con franjas que cubren la sesion se guarda sin aviso`() {
        sesionProgramada(fechaHora = LocalDateTime.of(2026, 12, 23, 9, 30))

        vm.abrirNuevaExcepcion()
        vm.onFechaExcepcionChange(miercoles)
        vm.agregarIntervaloExcepcion()
        vm.onInicioIntervaloExcepcionChange(0, "08:00")
        vm.onFinIntervaloExcepcionChange(0, "12:00")
        vm.guardarExcepcionEditada()
        avanzar()

        assertNull(vm.uiState.value.confirmacionPendiente)
        assertNull(vm.uiState.value.edicionExcepcion)
        val excepcion = vm.uiState.value.excepciones.single()
        assertEquals(miercoles, excepcion.fecha)
        assertFalse(excepcion.noDisponible)
        assertEquals(
            listOf(RangoHorario(LocalTime.of(8, 0), LocalTime.of(12, 0))),
            excepcion.intervalos
        )
        // La excepción no toca el horario habitual del miércoles.
        assertTrue(vm.uiState.value.dia(DiaSemana.MIERCOLES).intervalos.isEmpty())
    }

    @Test
    fun `la excepcion reemplaza al habitual solo en su fecha`() {
        // Habitual del miércoles: 08:00-12:00.
        abrirDiaConRango(DiaSemana.MIERCOLES, "08:00", "12:00")
        vm.guardarDiaEditado()
        avanzar()

        val sesion23 = sesionProgramada(
            nombre = "Miércoles 23",
            fechaHora = LocalDateTime.of(2026, 12, 23, 9, 0)
        )
        val sesion30 = sesionProgramada(
            nombre = "Miércoles 30",
            fechaHora = LocalDateTime.of(2026, 12, 30, 9, 0)
        )

        // Excepción del 23 con un horario que no cubre las 09:00: solo afecta al 23.
        vm.abrirNuevaExcepcion()
        vm.onFechaExcepcionChange(miercoles)
        vm.agregarIntervaloExcepcion()
        vm.onInicioIntervaloExcepcionChange(0, "15:00")
        vm.onFinIntervaloExcepcionChange(0, "18:00")
        vm.guardarExcepcionEditada()
        avanzar()

        val conflicto = vm.uiState.value.confirmacionPendiente
        assertNotNull(conflicto)
        assertEquals(listOf(sesion23.id), conflicto!!.sesionesAfectadas.map { it.sesion.id })
        assertTrue(conflicto.sesionesAfectadas.none { it.sesion.id == sesion30.id })

        vm.confirmarCambioPendiente()
        avanzar()

        val excepcion = vm.uiState.value.excepciones.single()
        assertEquals(miercoles, excepcion.fecha)
        assertEquals(
            listOf(RangoHorario(LocalTime.of(15, 0), LocalTime.of(18, 0))),
            excepcion.intervalos
        )
        // El habitual sigue intacto y el 30 sigue cubierto por él.
        assertEquals(
            listOf(RangoHorario(LocalTime.of(8, 0), LocalTime.of(12, 0))),
            vm.uiState.value.dia(DiaSemana.MIERCOLES).intervalos
        )
        assertEquals(2, db.sesiones.value.size)
    }

    @Test
    fun `cambiar el habitual ignora fechas con excepcion y avisa solo por las demas`() {
        val sesion23 = sesionProgramada(
            nombre = "Con excepción",
            fechaHora = LocalDateTime.of(2026, 12, 23, 9, 0)
        )
        val sesion30 = sesionProgramada(
            nombre = "Sin excepción",
            fechaHora = LocalDateTime.of(2026, 12, 30, 9, 0)
        )

        // Excepción del 23 que cubre las 09:00 (se guarda sin conflicto).
        vm.abrirNuevaExcepcion()
        vm.onFechaExcepcionChange(miercoles)
        vm.agregarIntervaloExcepcion()
        vm.onInicioIntervaloExcepcionChange(0, "08:00")
        vm.onFinIntervaloExcepcionChange(0, "12:00")
        vm.guardarExcepcionEditada()
        avanzar()
        assertNull(vm.uiState.value.confirmacionPendiente)

        // Cambiar el habitual del miércoles a 14:00-16:00 no afecta al 23
        // (lo rige su excepción), pero sí al 30.
        abrirDiaConRango(DiaSemana.MIERCOLES, "14:00", "16:00")
        vm.guardarDiaEditado()
        avanzar()

        val conflicto = vm.uiState.value.confirmacionPendiente
        assertNotNull(conflicto)
        assertEquals(listOf(sesion30.id), conflicto!!.sesionesAfectadas.map { it.sesion.id })
        assertTrue(conflicto.sesionesAfectadas.none { it.sesion.id == sesion23.id })

        vm.confirmarCambioPendiente()
        avanzar()

        assertEquals(
            listOf(RangoHorario(LocalTime.of(14, 0), LocalTime.of(16, 0))),
            vm.uiState.value.dia(DiaSemana.MIERCOLES).intervalos
        )
        // La excepción del 23 permanece igual.
        assertEquals(
            listOf(RangoHorario(LocalTime.of(8, 0), LocalTime.of(12, 0))),
            vm.uiState.value.excepciones.single().intervalos
        )
    }

    @Test
    fun `eliminar excepcion avisa si al volver al habitual hay sesiones sin cobertura`() {
        val sesion = sesionProgramada(fechaHora = LocalDateTime.of(2026, 12, 23, 9, 0))
        val sesionesAntes = db.sesiones.value.toList()

        // El habitual del miércoles está vacío; la excepción del 23 cubre las 09:00.
        vm.abrirNuevaExcepcion()
        vm.onFechaExcepcionChange(miercoles)
        vm.agregarIntervaloExcepcion()
        vm.onInicioIntervaloExcepcionChange(0, "08:00")
        vm.onFinIntervaloExcepcionChange(0, "12:00")
        vm.guardarExcepcionEditada()
        avanzar()
        assertNull(vm.uiState.value.confirmacionPendiente)
        val id = vm.uiState.value.excepciones.single().id

        vm.pedirEliminarExcepcion(id)
        avanzar()

        val conflicto = vm.uiState.value.confirmacionPendiente
        assertNotNull(conflicto)
        assertEquals(listOf(sesion.id), conflicto!!.sesionesAfectadas.map { it.sesion.id })
        // Sigue existiendo hasta confirmar.
        assertEquals(1, vm.uiState.value.excepciones.size)

        vm.cancelarCambioPendiente()
        assertNull(vm.uiState.value.confirmacionPendiente)
        assertEquals(1, vm.uiState.value.excepciones.size)
        assertTrue(db.sesiones.value == sesionesAntes)

        vm.pedirEliminarExcepcion(id)
        avanzar()
        assertNotNull(vm.uiState.value.confirmacionPendiente)
        vm.confirmarCambioPendiente()
        avanzar()

        assertNull(vm.uiState.value.confirmacionPendiente)
        assertTrue(vm.uiState.value.excepciones.isEmpty())
        assertTrue(db.disponibilidadExcepciones.value.isEmpty())
        assertTrue(db.intervalosExcepcion.value.isEmpty())
        assertEquals(sesionesAntes, db.sesiones.value)
    }

    @Test
    fun `eliminar excepcion sin conflicto con el habitual se borra directo`() {
        abrirDiaConRango(DiaSemana.MIERCOLES, "08:00", "12:00")
        vm.guardarDiaEditado()
        avanzar()
        sesionProgramada(fechaHora = LocalDateTime.of(2026, 12, 23, 9, 0))

        vm.abrirNuevaExcepcion()
        vm.onFechaExcepcionChange(miercoles)
        vm.agregarIntervaloExcepcion()
        vm.onInicioIntervaloExcepcionChange(0, "08:00")
        vm.onFinIntervaloExcepcionChange(0, "12:00")
        vm.guardarExcepcionEditada()
        avanzar()
        val id = vm.uiState.value.excepciones.single().id

        vm.pedirEliminarExcepcion(id)
        avanzar()

        assertNull(vm.uiState.value.confirmacionPendiente)
        assertTrue(vm.uiState.value.excepciones.isEmpty())
        assertTrue(db.intervalosExcepcion.value.isEmpty())
    }

    @Test
    fun `no permite dos excepciones para la misma fecha y valida sus horas`() {
        vm.abrirNuevaExcepcion()
        vm.onFechaExcepcionChange(miercoles)
        vm.onNoDisponibleExcepcionChange(true)
        vm.guardarExcepcionEditada()
        avanzar()
        assertEquals(1, vm.uiState.value.excepciones.size)

        vm.abrirNuevaExcepcion()
        vm.onFechaExcepcionChange(miercoles)
        vm.onNoDisponibleExcepcionChange(true)
        vm.guardarExcepcionEditada()
        avanzar()

        assertNotNull(vm.uiState.value.edicionExcepcion?.error)
        assertEquals(1, vm.uiState.value.excepciones.size)
        assertEquals(1, db.disponibilidadExcepciones.value.size)

        // Sin fecha seleccionada.
        vm.abrirNuevaExcepcion()
        vm.onNoDisponibleExcepcionChange(true)
        vm.guardarExcepcionEditada()
        avanzar()
        assertNotNull(vm.uiState.value.edicionExcepcion?.error)

        // Hora inválida en una fecha nueva.
        vm.onFechaExcepcionChange(miercolesSiguiente)
        vm.onNoDisponibleExcepcionChange(false)
        vm.agregarIntervaloExcepcion()
        vm.onInicioIntervaloExcepcionChange(0, "25:00")
        vm.guardarExcepcionEditada()
        avanzar()
        assertNotNull(vm.uiState.value.edicionExcepcion?.error)
        assertEquals(1, vm.uiState.value.excepciones.size)
    }

    @Test
    fun `editar excepcion existente conserva la fecha y actualiza sus franjas`() {
        vm.abrirNuevaExcepcion()
        vm.onFechaExcepcionChange(miercoles)
        vm.agregarIntervaloExcepcion()
        vm.onInicioIntervaloExcepcionChange(0, "08:00")
        vm.onFinIntervaloExcepcionChange(0, "10:00")
        vm.guardarExcepcionEditada()
        avanzar()
        val id = vm.uiState.value.excepciones.single().id

        vm.abrirEdicionExcepcion(id)
        assertNotNull(vm.uiState.value.edicionExcepcion)
        assertEquals(miercoles, vm.uiState.value.edicionExcepcion?.fecha)

        // La fecha de una excepción existente no se puede cambiar.
        vm.onFechaExcepcionChange(miercolesSiguiente)
        assertEquals(miercoles, vm.uiState.value.edicionExcepcion?.fecha)

        vm.onFinIntervaloExcepcionChange(0, "12:00")
        vm.guardarExcepcionEditada()
        avanzar()

        val excepcion = vm.uiState.value.excepciones.single()
        assertEquals(id, excepcion.id)
        assertEquals(miercoles, excepcion.fecha)
        assertEquals(
            listOf(RangoHorario(LocalTime.of(8, 0), LocalTime.of(12, 0))),
            excepcion.intervalos
        )
        assertNull(vm.uiState.value.edicionExcepcion)
    }

    // ------------------------------------------ Integración con sesiones

    @Test
    fun `crear una sesion fuera del horario no muestra aviso ni se restringe`() {
        abrirDiaConRango(DiaSemana.MIERCOLES, "08:00", "12:00")
        vm.guardarDiaEditado()
        avanzar()
        assertNull(vm.uiState.value.confirmacionPendiente)

        val actividad = db.sembrarActividad("Informe")
        val ahora = LocalDateTime.of(2026, 12, 21, 10, 0)
        val sesionesVm = SesionesViewModel(repositorio, actividad.id) { ahora }
        avanzar()

        sesionesVm.abrirFormularioNueva()
        sesionesVm.onFechaChange(miercoles)
        sesionesVm.onHoraChange("20:00") // fuera de 08:00-12:00
        sesionesVm.guardarSesion()
        avanzar()

        assertFalse(sesionesVm.uiState.value.formulario.visible)
        assertEquals(
            LocalDateTime.of(2026, 12, 23, 20, 0),
            sesionesVm.uiState.value.sesiones.single().fechaHoraProgramada
        )
        // La pantalla de disponibilidad no se ve alterada ni avisa.
        assertNull(vm.uiState.value.confirmacionPendiente)
        assertNull(vm.uiState.value.mensajeError)
        assertEquals(
            listOf(RangoHorario(LocalTime.of(8, 0), LocalTime.of(12, 0))),
            vm.uiState.value.dia(DiaSemana.MIERCOLES).intervalos
        )
    }

    // ------------------------------------------------------- Reglas puras

    @Test
    fun `disponibilidad efectiva prioriza la excepcion sobre el habitual`() {
        val habituales = mapOf(
            DiaSemana.MIERCOLES to EstadoDisponibilidadDia(
                intervalos = listOf(RangoHorario(LocalTime.of(8, 0), LocalTime.of(12, 0)))
            )
        )
        val excepciones = mapOf(
            miercoles to EstadoDisponibilidadDia(noDisponible = true)
        )

        val efectiva = disponibilidadEfectiva(miercoles, habituales, excepciones)
        assertTrue(efectiva.noDisponible)
        assertFalse(estaCubierta(LocalDateTime.of(2026, 12, 23, 9, 0), habituales, excepciones))
        // Otro miércoles sin excepción sigue usando el habitual.
        assertTrue(
            estaCubierta(LocalDateTime.of(2026, 12, 30, 9, 0), habituales, excepciones)
        )
    }

    @Test
    fun `una sesion exactamente al inicio de la franja esta cubierta`() {
        val habituales = mapOf(
            DiaSemana.MIERCOLES to EstadoDisponibilidadDia(
                intervalos = listOf(RangoHorario(LocalTime.of(8, 0), LocalTime.of(12, 0)))
            )
        )
        assertTrue(
            estaCubierta(LocalDateTime.of(2026, 12, 23, 8, 0), habituales, emptyMap())
        )
        assertFalse(
            estaCubierta(LocalDateTime.of(2026, 12, 23, 12, 0), habituales, emptyMap())
        )
    }

    @Test
    fun `una sesion huerfana sin actividad no rompe el calculo de conflicto`() {
        // Aunque la BD real hace INNER JOIN con actividades, la regla pura
        // solo depende de fechaHoraProgramada y del título del contexto.
        val sesion = SesionCalendario(
            sesion = Sesion(
                id = 99,
                fechaHoraProgramada = LocalDateTime.of(2026, 12, 23, 9, 0)
            ),
            actividadIdPadre = 1,
            nombreActividad = "Actividad",
            nombreSubtarea = null
        )
        val cambios = CambioDisponibilidadPendiente.GuardarDiaHabitual(
            diaSemana = DiaSemana.MIERCOLES,
            noDisponible = true,
            intervalos = emptyList()
        )
        val afectadas = calcularSesionesAfectadas(
            cambio = cambios,
            habituales = emptyMap(),
            excepciones = emptyMap(),
            sesionesProgramadas = listOf(sesion)
        )
        assertEquals(listOf(99L), afectadas.map { it.sesion.id })
    }
}
