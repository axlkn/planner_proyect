package com.example.planner.viewmodel

import com.example.planner.MainDispatcherRule
import com.example.planner.data.PlannerRepository
import com.example.planner.data.model.DiaSemana
import com.example.planner.data.model.EstadoActividad
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import java.time.LocalDate
import java.time.LocalDateTime
import java.time.LocalTime

/**
 * Pruebas del ViewModel del calendario semanal con reloj inyectado:
 * semana visible lunes-domingo, filtrado por rango, actividades vencidas y
 * navegación anterior/siguiente/Hoy. Usan los DAO falsos en memoria.
 */
class CalendarioViewModelTest {

    @get:Rule
    val mainDispatcherRule = MainDispatcherRule()

    private lateinit var db: FakePlannerDatabase
    private lateinit var repositorio: PlannerRepository

    /** Miércoles 23 de diciembre de 2026: la semana va del lunes 21 al domingo 27. */
    private var ahora: LocalDateTime = LocalDateTime.of(2026, 12, 23, 9, 0)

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

    private fun crearViewModel(): CalendarioViewModel {
        val vm = CalendarioViewModel(repositorio) { ahora }
        mainDispatcherRule.scheduler.advanceUntilIdle()
        return vm
    }

    private fun CalendarioViewModel.avanzar() = mainDispatcherRule.scheduler.advanceUntilIdle()

    @Test
    fun `expone la semana que contiene hoy de lunes a domingo`() {
        val vm = crearViewModel()
        val estado = vm.uiState.value

        assertEquals(LocalDate.of(2026, 12, 21), estado.semana.inicio)
        assertEquals(LocalDate.of(2026, 12, 27), estado.semana.fin)
        assertEquals(
            (21..27).map { LocalDate.of(2026, 12, it) },
            estado.semana.dias
        )
        assertEquals(LocalDate.of(2026, 12, 23), estado.hoy)
        assertEquals(estado.semana, vm.semanaVisible.value)
        assertEquals(false, estado.cargando)
    }

    @Test
    fun `filtra sesiones y actividades por la semana visible sin consultar las que no tienen fecha`() {
        val actividadEnSemana = db.sembrarActividad(
            "Ensayo",
            fechaLimite = LocalDate.of(2026, 12, 23)
        )
        val actividadSinFecha = db.sembrarActividad("Sin fecha")
        db.sembrarActividad("Semana siguiente", fechaLimite = LocalDate.of(2026, 12, 29))
        db.sembrarSesion(
            actividadId = actividadEnSemana.id,
            fechaHoraProgramada = LocalDateTime.of(2026, 12, 21, 10, 0),
            duracionPlanificadaMinutos = 45
        )
        // Lunes siguiente a las 00:00: el rango es semiabierto y no debe entrar.
        db.sembrarSesion(
            actividadId = actividadEnSemana.id,
            fechaHoraProgramada = LocalDateTime.of(2026, 12, 28, 0, 0)
        )
        val sinProgramar = db.sembrarSesion(actividadId = actividadSinFecha.id)

        val vm = crearViewModel()
        val estado = vm.uiState.value

        assertEquals(1, estado.sesionesEnSemana.size)
        assertEquals(LocalDate.of(2026, 12, 21), estado.sesionesEnSemana.single().sesion.fechaHoraProgramada?.toLocalDate())
        assertEquals(listOf("Ensayo"), estado.actividadesEnSemana.map { it.actividad.nombre })
        // Las actividades sin fecha límite nunca aparecen como marcador.
        assertTrue(estado.actividadesEnSemana.none { it.actividad.id == actividadSinFecha.id })
        assertEquals(listOf(sinProgramar.id), estado.sesionesSinProgramar.map { it.sesion.id })
    }

    @Test
    fun `resuelve la actividad padre y el nombre de subtarea de una sesion`() {
        val actividad = db.sembrarActividad("Informe")
        val subtarea = db.sembrarSubtarea(actividad.id, "Primera parte")
        db.sembrarSesion(
            subtareaId = subtarea.id,
            fechaHoraProgramada = LocalDateTime.of(2026, 12, 22, 15, 0),
            duracionPlanificadaMinutos = 30
        )

        val sesion = crearViewModel().uiState.value.sesionesEnSemana.single()

        assertEquals(actividad.id, sesion.actividadIdPadre)
        assertEquals("Informe", sesion.nombreActividad)
        assertEquals("Primera parte", sesion.nombreSubtarea)
        assertEquals("Subtarea: Primera parte", sesion.titulo)
    }

    @Test
    fun `las actividades vencidas siguen visibles y las completadas no cuentan como vencidas`() {
        val vencida = db.sembrarActividad(
            "Vencida pendiente",
            fechaLimite = LocalDate.of(2026, 12, 20),
            estado = EstadoActividad.PENDIENTE
        )
        db.sembrarActividad(
            "Vencida completada",
            fechaLimite = LocalDate.of(2026, 12, 19),
            estado = EstadoActividad.COMPLETADA
        )
        // Fecha límite hoy: todavía no está vencida (la comparación es estricta).
        val deHoy = db.sembrarActividad(
            "Para hoy",
            fechaLimite = LocalDate.of(2026, 12, 23)
        )

        val estado = crearViewModel().uiState.value

        assertEquals(listOf(vencida.id), estado.actividadesVencidas.map { it.actividad.id })
        // La de hoy sí está en la semana visible, con su estado real.
        assertTrue(estado.actividadesEnSemana.any { it.actividad.id == deHoy.id })
    }

    @Test
    fun `distingue actividades completadas y vencidas dentro de la semana visible`() {
        val completada = db.sembrarActividad(
            "Hecha",
            fechaLimite = LocalDate.of(2026, 12, 22),
            estado = EstadoActividad.COMPLETADA
        )
        val enProgreso = db.sembrarActividad(
            "En curso",
            fechaLimite = LocalDate.of(2026, 12, 23),
            estado = EstadoActividad.EN_PROGRESO
        )

        val actividades = crearViewModel().uiState.value.actividadesEnSemana

        assertEquals(setOf(completada.id, enProgreso.id), actividades.map { it.actividad.id }.toSet())
        assertEquals(
            EstadoActividad.COMPLETADA,
            actividades.first { it.actividad.id == completada.id }.actividad.estado
        )
        assertEquals(
            EstadoActividad.EN_PROGRESO,
            actividades.first { it.actividad.id == enProgreso.id }.actividad.estado
        )
    }

    @Test
    fun `navega a semana anterior, siguiente y vuelve a la semana de hoy`() {
        val actividad = db.sembrarActividad("Informe")
        db.sembrarSesion(
            actividadId = actividad.id,
            fechaHoraProgramada = LocalDateTime.of(2026, 12, 29, 10, 0) // semana siguiente
        )
        db.sembrarSesion(
            actividadId = actividad.id,
            fechaHoraProgramada = LocalDateTime.of(2026, 12, 14, 10, 0) // semana anterior
        )
        val vm = crearViewModel()

        vm.semanaSiguiente()
        vm.avanzar()
        assertEquals(LocalDate.of(2026, 12, 28), vm.uiState.value.semana.inicio)
        assertEquals(1, vm.uiState.value.sesionesEnSemana.size)
        assertEquals(LocalDate.of(2026, 12, 29), vm.uiState.value.sesionesEnSemana.single().sesion.fechaHoraProgramada?.toLocalDate())

        vm.semanaAnterior()
        vm.avanzar()
        assertEquals(LocalDate.of(2026, 12, 21), vm.uiState.value.semana.inicio)
        assertTrue(vm.uiState.value.sesionesEnSemana.isEmpty())

        vm.semanaAnterior()
        vm.avanzar()
        assertEquals(LocalDate.of(2026, 12, 14), vm.uiState.value.semana.inicio)
        assertEquals(1, vm.uiState.value.sesionesEnSemana.size)

        // Aunque el reloj avance, "Hoy" usa la fecha actual del reloj inyectado.
        ahora = LocalDateTime.of(2026, 12, 23, 18, 0)
        vm.irAHoy()
        vm.avanzar()
        assertEquals(LocalDate.of(2026, 12, 21), vm.uiState.value.semana.inicio)
        assertEquals(LocalDate.of(2026, 12, 23), vm.uiState.value.hoy)
    }

    @Test
    fun `cambiar de semana no deja sesiones de la semana anterior bajo el titulo nuevo`() {
        val actividad = db.sembrarActividad("Informe")
        db.sembrarSesion(
            actividadId = actividad.id,
            fechaHoraProgramada = LocalDateTime.of(2026, 12, 21, 10, 0)
        )
        val vm = crearViewModel()
        assertEquals(1, vm.uiState.value.sesionesEnSemana.size)

        vm.semanaSiguiente()
        vm.avanzar()
        assertEquals(LocalDate.of(2026, 12, 28), vm.uiState.value.semana.inicio)
        assertTrue(vm.uiState.value.sesionesEnSemana.isEmpty())
        assertTrue(vm.uiState.value.actividadesEnSemana.isEmpty())
        assertEquals(false, vm.uiState.value.cargando)
    }

    // ------------------------------------------- Vista compartida y selector

    @Test
    fun `cambiar de vista conserva la fecha de referencia y aplica el rango correspondiente`() {
        // Martes 22 de diciembre de 2026.
        ahora = LocalDateTime.of(2026, 12, 22, 9, 0)
        val actividad = db.sembrarActividad("Informe", fechaLimite = LocalDate.of(2026, 12, 22))
        db.sembrarActividad("Fin de semana", fechaLimite = LocalDate.of(2026, 12, 24))
        db.sembrarActividad("Fin de mes", fechaLimite = LocalDate.of(2026, 12, 31))
        db.sembrarActividad("Enero", fechaLimite = LocalDate.of(2027, 1, 5))
        db.sembrarSesion(
            actividadId = actividad.id,
            fechaHoraProgramada = LocalDateTime.of(2026, 12, 21, 10, 0)
        )
        db.sembrarSesion(
            actividadId = actividad.id,
            fechaHoraProgramada = LocalDateTime.of(2026, 12, 22, 15, 0)
        )
        db.sembrarSesion(
            actividadId = actividad.id,
            fechaHoraProgramada = LocalDateTime.of(2026, 12, 31, 9, 0)
        )
        db.sembrarSesion(
            actividadId = actividad.id,
            fechaHoraProgramada = LocalDateTime.of(2027, 1, 5, 9, 0)
        )

        val vm = crearViewModel()
        assertEquals(VistaCalendario.SEMANA, vm.uiState.value.vistaActiva)
        assertEquals(LocalDate.of(2026, 12, 22), vm.uiState.value.fechaReferencia)
        assertEquals(2, vm.uiState.value.sesionesEnRango.size)
        assertEquals(
            listOf("Informe", "Fin de semana"),
            vm.uiState.value.actividadesEnRango.map { it.actividad.nombre }
        )

        // Semana -> Día: el mismo martes 22.
        vm.cambiarVista(VistaCalendario.DIA)
        vm.avanzar()
        assertEquals(VistaCalendario.DIA, vm.uiState.value.vistaActiva)
        assertEquals(LocalDate.of(2026, 12, 22), vm.uiState.value.fechaReferencia)
        assertEquals(
            listOf(LocalDateTime.of(2026, 12, 22, 15, 0)),
            vm.uiState.value.sesionesEnRango.map { it.sesion.fechaHoraProgramada }
        )
        assertEquals(
            listOf("Informe"),
            vm.uiState.value.actividadesEnRango.map { it.actividad.nombre }
        )

        // Día -> Mes: diciembre de 2026, mes natural completo.
        vm.cambiarVista(VistaCalendario.MES)
        vm.avanzar()
        assertEquals(VistaCalendario.MES, vm.uiState.value.vistaActiva)
        assertEquals(LocalDate.of(2026, 12, 22), vm.uiState.value.fechaReferencia)
        assertEquals(3, vm.uiState.value.sesionesEnRango.size)
        assertEquals(
            listOf("Informe", "Fin de semana", "Fin de mes"),
            vm.uiState.value.actividadesEnRango.map { it.actividad.nombre }
        )
        assertEquals(LocalDate.of(2026, 12, 1), vm.uiState.value.mes.inicio)
        assertEquals(LocalDate.of(2026, 12, 31), vm.uiState.value.mes.fin)

        // Mes -> Semana: vuelve a la semana que contiene el martes 22.
        vm.cambiarVista(VistaCalendario.SEMANA)
        vm.avanzar()
        assertEquals(VistaCalendario.SEMANA, vm.uiState.value.vistaActiva)
        assertEquals(LocalDate.of(2026, 12, 22), vm.uiState.value.fechaReferencia)
        assertEquals(LocalDate.of(2026, 12, 21), vm.uiState.value.semana.inicio)
        assertEquals(2, vm.uiState.value.sesionesEnRango.size)
    }

    @Test
    fun `navegacion diaria y mensual mueve la referencia y Hoy respeta la vista activa`() {
        val actividad = db.sembrarActividad("Informe")
        db.sembrarSesion(
            actividadId = actividad.id,
            fechaHoraProgramada = LocalDateTime.of(2026, 12, 22, 10, 0)
        )
        db.sembrarSesion(
            actividadId = actividad.id,
            fechaHoraProgramada = LocalDateTime.of(2026, 12, 24, 10, 0)
        )
        db.sembrarSesion(
            actividadId = actividad.id,
            fechaHoraProgramada = LocalDateTime.of(2027, 1, 23, 10, 0)
        )
        val vm = crearViewModel() // Miércoles 23 de diciembre de 2026.

        vm.cambiarVista(VistaCalendario.DIA)
        vm.avanzar()
        assertTrue(vm.uiState.value.sesionesEnRango.isEmpty())

        vm.diaSiguiente()
        vm.avanzar()
        assertEquals(LocalDate.of(2026, 12, 24), vm.uiState.value.fechaReferencia)
        assertEquals(1, vm.uiState.value.sesionesEnRango.size)

        vm.diaAnterior()
        vm.diaAnterior()
        vm.avanzar()
        assertEquals(LocalDate.of(2026, 12, 22), vm.uiState.value.fechaReferencia)
        assertEquals(1, vm.uiState.value.sesionesEnRango.size)

        vm.cambiarVista(VistaCalendario.MES)
        vm.avanzar()
        assertEquals(VistaCalendario.MES, vm.uiState.value.vistaActiva)
        assertEquals(LocalDate.of(2026, 12, 22), vm.uiState.value.fechaReferencia)
        assertEquals(LocalDate.of(2026, 12, 1), vm.uiState.value.mes.inicio)
        assertEquals(2, vm.uiState.value.sesionesEnRango.size)

        vm.mesSiguiente()
        vm.avanzar()
        assertEquals(LocalDate.of(2027, 1, 22), vm.uiState.value.fechaReferencia)
        assertEquals(LocalDate.of(2027, 1, 1), vm.uiState.value.mes.inicio)
        assertEquals(1, vm.uiState.value.sesionesEnRango.size)

        vm.mesAnterior()
        vm.avanzar()
        assertEquals(LocalDate.of(2026, 12, 22), vm.uiState.value.fechaReferencia)

        // "Hoy" no cambia la vista activa: en Mes abre el mes actual.
        ahora = LocalDateTime.of(2027, 2, 10, 8, 0)
        vm.irAHoy()
        vm.avanzar()
        assertEquals(VistaCalendario.MES, vm.uiState.value.vistaActiva)
        assertEquals(LocalDate.of(2027, 2, 10), vm.uiState.value.fechaReferencia)
        assertEquals(LocalDate.of(2027, 2, 1), vm.uiState.value.mes.inicio)
        assertEquals(LocalDate.of(2027, 2, 10), vm.uiState.value.hoy)
        assertTrue(vm.uiState.value.sesionesEnRango.isEmpty())
    }

    @Test
    fun `tocar un dia de la grilla mensual abre la vista diaria de esa fecha`() {
        val actividad = db.sembrarActividad("Informe")
        db.sembrarSesion(
            actividadId = actividad.id,
            fechaHoraProgramada = LocalDateTime.of(2026, 12, 23, 9, 0)
        )
        db.sembrarSesion(
            actividadId = actividad.id,
            fechaHoraProgramada = LocalDateTime.of(2027, 1, 5, 9, 0)
        )
        db.sembrarSesion(
            actividadId = actividad.id,
            fechaHoraProgramada = LocalDateTime.of(2027, 1, 6, 9, 0)
        )
        val vm = crearViewModel()
        vm.cambiarVista(VistaCalendario.MES)
        vm.avanzar()

        // Un día del mes siguiente que aparece como celda atenuada de la grilla.
        vm.abrirDia(LocalDate.of(2027, 1, 5))
        vm.avanzar()
        assertEquals(VistaCalendario.DIA, vm.uiState.value.vistaActiva)
        assertEquals(LocalDate.of(2027, 1, 5), vm.uiState.value.fechaReferencia)
        assertEquals(
            listOf(LocalDate.of(2027, 1, 5)),
            vm.uiState.value.sesionesEnRango.map { it.sesion.fechaHoraProgramada?.toLocalDate() }
        )

        // Volver a Mes con el selector abre el mes que contiene la referencia.
        vm.cambiarVista(VistaCalendario.MES)
        vm.avanzar()
        assertEquals(LocalDate.of(2027, 1, 1), vm.uiState.value.mes.inicio)
        assertEquals(LocalDate.of(2027, 1, 5), vm.uiState.value.fechaReferencia)
        assertEquals(2, vm.uiState.value.sesionesEnRango.size)
    }

    @Test
    fun `los rangos de dia y mes respetan los limites y las franjas comunes no dependen de la vista`() {
        val actividad = db.sembrarActividad("Informe")
        val vencida = db.sembrarActividad(
            "Vencida",
            fechaLimite = LocalDate.of(2026, 12, 1)
        )
        val sinFecha = db.sembrarActividad("Sin fecha")
        db.sembrarSesion(
            actividadId = actividad.id,
            fechaHoraProgramada = LocalDateTime.of(2026, 11, 30, 23, 59)
        )
        db.sembrarSesion(
            actividadId = actividad.id,
            fechaHoraProgramada = LocalDateTime.of(2026, 12, 22, 23, 30)
        )
        db.sembrarSesion(
            actividadId = actividad.id,
            fechaHoraProgramada = LocalDateTime.of(2026, 12, 23, 0, 0)
        )
        db.sembrarSesion(
            actividadId = actividad.id,
            fechaHoraProgramada = LocalDateTime.of(2027, 1, 1, 0, 0)
        )
        val sinProgramar = db.sembrarSesion(actividadId = sinFecha.id)

        val vm = crearViewModel() // Miércoles 23 de diciembre de 2026.
        assertEquals(listOf(vencida.id), vm.uiState.value.actividadesVencidas.map { it.actividad.id })
        assertEquals(
            listOf(sinProgramar.id),
            vm.uiState.value.sesionesSinProgramar.map { it.sesion.id }
        )

        // Día 22: solo la sesión que empieza ese día antes de medianoche.
        vm.abrirDia(LocalDate.of(2026, 12, 22))
        vm.avanzar()
        assertEquals(
            listOf(LocalDateTime.of(2026, 12, 22, 23, 30)),
            vm.uiState.value.sesionesEnRango.map { it.sesion.fechaHoraProgramada }
        )
        assertEquals(listOf(vencida.id), vm.uiState.value.actividadesVencidas.map { it.actividad.id })
        assertEquals(
            listOf(sinProgramar.id),
            vm.uiState.value.sesionesSinProgramar.map { it.sesion.id }
        )

        // Mes de diciembre: entran el 22 y el 23; quedan fuera el 30 de
        // noviembre y el 1 de enero. Las franjas comunes siguen igual.
        vm.cambiarVista(VistaCalendario.MES)
        vm.avanzar()
        assertEquals(
            setOf(
                LocalDateTime.of(2026, 12, 22, 23, 30),
                LocalDateTime.of(2026, 12, 23, 0, 0)
            ),
            vm.uiState.value.sesionesEnRango.map { it.sesion.fechaHoraProgramada }.toSet()
        )
        assertEquals(listOf(vencida.id), vm.uiState.value.actividadesVencidas.map { it.actividad.id })
        assertEquals(
            listOf(sinProgramar.id),
            vm.uiState.value.sesionesSinProgramar.map { it.sesion.id }
        )
    }

    @Test
    fun `deriva ocurrencias de bloques de clase por vista filtradas por vigencia del ciclo`() {
        val cicloDiciembre = db.sembrarCiclo(
            "2026-12",
            inicio = LocalDate.of(2026, 12, 1),
            fin = LocalDate.of(2026, 12, 31)
        )
        val calculo = db.sembrarCurso(cicloDiciembre.id, "Cálculo")
        db.sembrarBloque(
            cursoId = calculo.id,
            diaSemana = DiaSemana.MARTES,
            horaInicio = LocalTime.of(9, 0),
            horaFin = LocalTime.of(11, 0)
        )

        // Ciclo de enero: su bloque no debe aparecer en diciembre.
        val cicloEnero = db.sembrarCiclo(
            "2027-01",
            inicio = LocalDate.of(2027, 1, 1),
            fin = LocalDate.of(2027, 2, 28)
        )
        val fisica = db.sembrarCurso(cicloEnero.id, "Física")
        db.sembrarBloque(
            cursoId = fisica.id,
            diaSemana = DiaSemana.MARTES,
            horaInicio = LocalTime.of(10, 0),
            horaFin = LocalTime.of(12, 0)
        )

        // Ciclo que empieza el jueves 24: el jueves 24 y el 31 son sus únicas
        // ocurrencias en diciembre (en la semana del 21 solo entra el 24).
        val cicloCorto = db.sembrarCiclo(
            "corto",
            inicio = LocalDate.of(2026, 12, 24),
            fin = LocalDate.of(2026, 12, 31)
        )
        val quimica = db.sembrarCurso(cicloCorto.id, "Química")
        db.sembrarBloque(
            cursoId = quimica.id,
            diaSemana = DiaSemana.JUEVES,
            horaInicio = LocalTime.of(8, 0),
            horaFin = LocalTime.of(9, 0)
        )

        val vm = crearViewModel() // Semana del lunes 21 al domingo 27 de diciembre.
        assertEquals(
            listOf(
                LocalDate.of(2026, 12, 22) to "Cálculo",
                LocalDate.of(2026, 12, 24) to "Química"
            ),
            vm.uiState.value.bloquesClaseEnRango.map { it.dia to it.bloque.nombreCurso }
        )

        // Semana siguiente: martes 29 (Cálculo) y jueves 31 (Química).
        vm.semanaSiguiente()
        vm.avanzar()
        assertEquals(
            listOf(
                LocalDate.of(2026, 12, 29) to "Cálculo",
                LocalDate.of(2026, 12, 31) to "Química"
            ),
            vm.uiState.value.bloquesClaseEnRango.map { it.dia to it.bloque.nombreCurso }
        )

        // Mes de diciembre: 5 martes de Cálculo + 2 jueves de Química.
        vm.cambiarVista(VistaCalendario.MES)
        vm.avanzar()
        assertEquals(
            listOf(
                LocalDate.of(2026, 12, 1),
                LocalDate.of(2026, 12, 8),
                LocalDate.of(2026, 12, 15),
                LocalDate.of(2026, 12, 22),
                LocalDate.of(2026, 12, 24),
                LocalDate.of(2026, 12, 29),
                LocalDate.of(2026, 12, 31)
            ),
            vm.uiState.value.bloquesClaseEnRango.map { it.dia }
        )
        assertTrue(vm.uiState.value.bloquesClaseEnRango.none { it.bloque.nombreCurso == "Física" })

        // Vista diaria: solo la ocurrencia del día abierto.
        vm.abrirDia(LocalDate.of(2026, 12, 22))
        vm.avanzar()
        val delDia = vm.uiState.value.bloquesClaseEnRango
        assertEquals(1, delDia.size)
        assertEquals("Cálculo", delDia.single().bloque.nombreCurso)
        assertEquals(9 * 60, delDia.single().minutoInicio)
        assertEquals(11 * 60, delDia.single().minutoFin)
    }
}
