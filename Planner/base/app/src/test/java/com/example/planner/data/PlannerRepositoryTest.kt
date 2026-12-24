package com.example.planner.data

import com.example.planner.data.model.Actividad
import com.example.planner.data.model.CicloAcademico
import com.example.planner.data.model.Curso
import com.example.planner.data.model.DiaSemana
import com.example.planner.data.model.EstadoActividad
import com.example.planner.data.model.EstadoSesion
import com.example.planner.data.model.PrioridadActividad
import com.example.planner.data.model.RangoHorario
import com.example.planner.data.model.Sesion
import com.example.planner.data.model.Subtarea
import com.example.planner.data.model.TipoActividad
import com.example.planner.viewmodel.FakeActividadDao
import com.example.planner.viewmodel.FakeBloqueDeClaseDao
import com.example.planner.viewmodel.FakeCicloDao
import com.example.planner.viewmodel.FakeCursoDao
import com.example.planner.viewmodel.FakeDisponibilidadExcepcionDao
import com.example.planner.viewmodel.FakeDisponibilidadHabitualDao
import com.example.planner.viewmodel.FakePlannerDatabase
import com.example.planner.viewmodel.FakeSesionDao
import com.example.planner.viewmodel.FakeSubtareaDao
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertThrows
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import java.time.LocalDate
import java.time.LocalDateTime
import java.time.LocalTime

/** Pruebas de las invariantes que el repositorio hace cumplir antes de escribir. */
class PlannerRepositoryTest {

    private lateinit var db: FakePlannerDatabase
    private lateinit var repositorio: PlannerRepository

    @Before
    fun setUp() {
        db = FakePlannerDatabase()
        repositorio = PlannerRepository(FakeCicloDao(db), FakeCursoDao(db), FakeActividadDao(db), FakeSubtareaDao(db), FakeSesionDao(db), FakeDisponibilidadHabitualDao(db), FakeDisponibilidadExcepcionDao(db), FakeBloqueDeClaseDao(db))
    }

    @Test
    fun `no guarda un ciclo con nombre vacio`() {
        val ciclo = CicloAcademico(
            nombre = "   ",
            fechaInicio = LocalDate.of(2026, 3, 1),
            fechaFin = LocalDate.of(2026, 7, 15)
        )
        assertThrows(IllegalArgumentException::class.java) {
            runBlocking { repositorio.insertCiclo(ciclo) }
        }
        assertTrue(db.ciclos.value.isEmpty())
    }

    @Test
    fun `no guarda un ciclo con fecha de fin anterior al inicio`() {
        val ciclo = CicloAcademico(
            nombre = "2026-I",
            fechaInicio = LocalDate.of(2026, 7, 15),
            fechaFin = LocalDate.of(2026, 3, 1)
        )
        assertThrows(IllegalArgumentException::class.java) {
            runBlocking { repositorio.insertCiclo(ciclo) }
        }
    }

    @Test
    fun `normaliza espacios en nombres y descripcion vacia a null`() = runBlocking {
        val cicloId = repositorio.insertCiclo(
            CicloAcademico(
                nombre = "  2026-I  ",
                fechaInicio = LocalDate.of(2026, 3, 1),
                fechaFin = LocalDate.of(2026, 7, 15)
            )
        )
        assertEquals("2026-I", db.ciclos.value.first { it.id == cicloId }.nombre)

        val cursoId = repositorio.insertCurso(Curso(cicloId = cicloId, nombre = "  Álgebra  "))
        assertEquals("Álgebra", db.cursos.value.single().nombre)

        repositorio.insertActividad(
            Actividad(
                nombre = "  Tarea 1  ",
                descripcion = "   ",
                tipo = TipoActividad.TAREA,
                cursoId = cursoId,
                prioridad = PrioridadActividad.MEDIA
            )
        )
        val actividad = db.actividades.value.single()
        assertEquals("Tarea 1", actividad.nombre)
        assertNull(actividad.descripcion)
    }

    @Test
    fun `no guarda una actividad con esfuerzo negativo o cero`() {
        for (esfuerzo in listOf(0.0, -1.0, Double.NaN, Double.POSITIVE_INFINITY)) {
            val actividad = Actividad(
                nombre = "Tarea",
                tipo = TipoActividad.TAREA,
                prioridad = PrioridadActividad.MEDIA,
                esfuerzoEstimado = esfuerzo
            )
            assertThrows(IllegalArgumentException::class.java) {
                runBlocking { repositorio.insertActividad(actividad) }
            }
        }
        assertTrue(db.actividades.value.isEmpty())
    }

    @Test
    fun `no guarda una subtarea con nombre vacio ni sin actividad valida`() {
        val sinNombre = Subtarea(
            actividadId = 1L,
            nombre = "   ",
            prioridad = PrioridadActividad.MEDIA
        )
        assertThrows(IllegalArgumentException::class.java) {
            runBlocking { repositorio.insertSubtarea(sinNombre) }
        }

        val sinActividad = Subtarea(
            actividadId = 0L,
            nombre = "Investigar",
            prioridad = PrioridadActividad.MEDIA
        )
        assertThrows(IllegalArgumentException::class.java) {
            runBlocking { repositorio.insertSubtarea(sinActividad) }
        }
        assertTrue(db.subtareas.value.isEmpty())
    }

    @Test
    fun `normaliza espacios en subtarea y descripcion vacia a null`() = runBlocking {
        val actividad = db.sembrarActividad("Informe")
        val id = repositorio.insertSubtarea(
            Subtarea(
                actividadId = actividad.id,
                nombre = "  Buscar fuentes  ",
                descripcion = "   ",
                prioridad = PrioridadActividad.ALTA,
                estado = EstadoActividad.EN_PROGRESO
            )
        )
        val subtarea = db.subtareas.value.first { it.id == id }
        assertEquals("Buscar fuentes", subtarea.nombre)
        assertNull(subtarea.descripcion)
        assertEquals(EstadoActividad.EN_PROGRESO, subtarea.estado)
        assertEquals(PrioridadActividad.ALTA, subtarea.prioridad)
    }

    // --------------------------------------------------------------- Sesiones

    @Test
    fun `no guarda una sesion sin actividad ni subtarea o con ambas a la vez`() {
        val actividad = db.sembrarActividad("Informe")
        val subtarea = db.sembrarSubtarea(actividad.id, "Primera")

        assertThrows(IllegalArgumentException::class.java) {
            runBlocking { repositorio.insertSesion(Sesion()) }
        }
        assertThrows(IllegalArgumentException::class.java) {
            runBlocking {
                repositorio.insertSesion(
                    Sesion(actividadId = actividad.id, subtareaId = subtarea.id)
                )
            }
        }
        assertTrue(db.sesiones.value.isEmpty())
    }

    @Test
    fun `no guarda una sesion con duracion cero o negativa`() {
        val actividad = db.sembrarActividad("Informe")
        for (duracion in listOf(0, -10)) {
            assertThrows(IllegalArgumentException::class.java) {
                runBlocking {
                    repositorio.insertSesion(
                        Sesion(actividadId = actividad.id, duracionPlanificadaMinutos = duracion)
                    )
                }
            }
        }
        assertTrue(db.sesiones.value.isEmpty())
    }

    @Test
    fun `toda sesion nueva nace pendiente y sin datos de ejecucion`() = runBlocking {
        val actividad = db.sembrarActividad("Informe")
        val id = repositorio.insertSesion(
            Sesion(
                actividadId = actividad.id,
                duracionPlanificadaMinutos = 45,
                estado = EstadoSesion.FINALIZADA,
                horaInicioReal = LocalDateTime.of(2026, 12, 21, 9, 0),
                horaFinEsperada = LocalDateTime.of(2026, 12, 21, 9, 45),
                tiempoTrabajadoMinutos = 30,
                inicioTramoActual = LocalDateTime.of(2026, 12, 21, 9, 0),
                progreso = 80
            )
        )
        val guardada = db.sesiones.value.single { it.id == id }
        assertEquals(EstadoSesion.PENDIENTE, guardada.estado)
        assertNull(guardada.horaInicioReal)
        assertNull(guardada.horaFinEsperada)
        assertEquals(0, guardada.tiempoTrabajadoMinutos)
        assertEquals(0, guardada.progreso)
        assertNull(guardada.inicioTramoActual)
    }

    @Test
    fun `bloquea crear una sesion que se superpone con otra existente`() = runBlocking {
        val actividad = db.sembrarActividad("Informe")
        val inicio = LocalDateTime.of(2026, 12, 21, 10, 0)
        repositorio.insertSesion(
            Sesion(actividadId = actividad.id, fechaHoraProgramada = inicio, duracionPlanificadaMinutos = 60)
        )

        assertThrows(SesionSuperpuestaException::class.java) {
            runBlocking {
                repositorio.insertSesion(
                    Sesion(
                        actividadId = actividad.id,
                        fechaHoraProgramada = inicio.plusMinutes(30),
                        duracionPlanificadaMinutos = 45
                    )
                )
            }
        }
        assertEquals(1, db.sesiones.value.size)
    }

    @Test
    fun `permite sesiones contiguas y sesiones sin fecha o sin duracion`() = runBlocking {
        val actividad = db.sembrarActividad("Informe")
        val inicio = LocalDateTime.of(2026, 12, 21, 10, 0)
        repositorio.insertSesion(
            Sesion(actividadId = actividad.id, fechaHoraProgramada = inicio, duracionPlanificadaMinutos = 60)
        )
        // Empieza exactamente cuando termina la anterior: no se superpone.
        repositorio.insertSesion(
            Sesion(
                actividadId = actividad.id,
                fechaHoraProgramada = inicio.plusMinutes(60),
                duracionPlanificadaMinutos = 30
            )
        )
        // Sin fecha o sin duración el intervalo es indeterminado y no bloquea.
        repositorio.insertSesion(Sesion(actividadId = actividad.id, duracionPlanificadaMinutos = 120))
        repositorio.insertSesion(
            Sesion(actividadId = actividad.id, fechaHoraProgramada = inicio.plusMinutes(10))
        )

        assertEquals(4, db.sesiones.value.size)
    }

    @Test
    fun `editar una sesion se valida contra las demas y no contra si misma`() = runBlocking<Unit> {
        val actividad = db.sembrarActividad("Informe")
        val inicio = LocalDateTime.of(2026, 12, 21, 10, 0)
        val primeraId = repositorio.insertSesion(
            Sesion(actividadId = actividad.id, fechaHoraProgramada = inicio, duracionPlanificadaMinutos = 60)
        )
        val segundaId = repositorio.insertSesion(
            Sesion(
                actividadId = actividad.id,
                fechaHoraProgramada = inicio.plusMinutes(120),
                duracionPlanificadaMinutos = 30
            )
        )

        // Cambiar la duración de la primera sin invadir la segunda: permitido.
        repositorio.updateSesion(
            Sesion(
                id = primeraId,
                actividadId = actividad.id,
                fechaHoraProgramada = inicio,
                duracionPlanificadaMinutos = 90
            )
        )
        assertEquals(90, db.sesiones.value.first { it.id == primeraId }.duracionPlanificadaMinutos)

        // Alargar la primera hasta solapar la segunda: bloqueado.
        assertThrows(SesionSuperpuestaException::class.java) {
            runBlocking {
                repositorio.updateSesion(
                    Sesion(
                        id = primeraId,
                        actividadId = actividad.id,
                        fechaHoraProgramada = inicio,
                        duracionPlanificadaMinutos = 150
                    )
                )
            }
        }
        assertEquals(90, db.sesiones.value.first { it.id == primeraId }.duracionPlanificadaMinutos)

        // Mover la segunda encima de la primera: bloqueado.
        assertThrows(SesionSuperpuestaException::class.java) {
            runBlocking {
                repositorio.updateSesion(
                    Sesion(
                        id = segundaId,
                        actividadId = actividad.id,
                        fechaHoraProgramada = inicio.plusMinutes(30),
                        duracionPlanificadaMinutos = 30
                    )
                )
            }
        }
    }

    @Test
    fun `editar la sesion conserva su estado de ejecucion y permite cambiar la duracion`() = runBlocking {
        val actividad = db.sembrarActividad("Informe")
        val sesionId = repositorio.insertSesion(
            Sesion(actividadId = actividad.id, duracionPlanificadaMinutos = 30)
        )
        val inicio = LocalDateTime.of(2026, 12, 21, 10, 0)
        repositorio.iniciarSesion(sesionId, inicio)

        // Se edita la duración y la programación con estado EN_MARCHA.
        repositorio.updateSesion(
            Sesion(
                id = sesionId,
                actividadId = actividad.id,
                fechaHoraProgramada = inicio,
                duracionPlanificadaMinutos = 90,
                estado = EstadoSesion.PENDIENTE // debe ignorarse: el estado no se edita aquí
            )
        )

        val guardada = db.sesiones.value.single { it.id == sesionId }
        assertEquals(90, guardada.duracionPlanificadaMinutos)
        assertEquals(EstadoSesion.EN_MARCHA, guardada.estado)
        assertEquals(inicio, guardada.horaInicioReal)
    }

    @Test
    fun `iniciar registra inicio, calcula fin esperado solo con duracion y pasa a en marcha`() = runBlocking {
        val actividad = db.sembrarActividad("Informe")
        val inicio = LocalDateTime.of(2026, 12, 21, 10, 0)
        val conDuracion = repositorio.insertSesion(
            Sesion(actividadId = actividad.id, duracionPlanificadaMinutos = 45)
        )
        val sinDuracion = repositorio.insertSesion(Sesion(actividadId = actividad.id))

        repositorio.iniciarSesion(conDuracion, inicio)
        repositorio.iniciarSesion(sinDuracion, inicio)

        val con = db.sesiones.value.first { it.id == conDuracion }
        assertEquals(EstadoSesion.EN_MARCHA, con.estado)
        assertEquals(inicio, con.horaInicioReal)
        assertEquals(inicio.plusMinutes(45), con.horaFinEsperada)

        val sin = db.sesiones.value.first { it.id == sinDuracion }
        assertEquals(EstadoSesion.EN_MARCHA, sin.estado)
        assertEquals(inicio, sin.horaInicioReal)
        assertNull(sin.horaFinEsperada)
    }

    @Test
    fun `iniciar promueve a en progreso solo la actividad o subtarea pendiente asociada`() = runBlocking {
        val pendiente = db.sembrarActividad("Pendiente")
        val completada = db.sembrarActividad("Completada", estado = EstadoActividad.COMPLETADA)
        val yaEnProgreso = db.sembrarActividad("En progreso", estado = EstadoActividad.EN_PROGRESO)
        val subPendiente = db.sembrarSubtarea(pendiente.id, "Subtarea pendiente")
        val subCompletada = db.sembrarSubtarea(completada.id, "Subtarea completada", EstadoActividad.COMPLETADA)

        val s1 = repositorio.insertSesion(Sesion(actividadId = pendiente.id))
        val s2 = repositorio.insertSesion(Sesion(actividadId = completada.id))
        val s3 = repositorio.insertSesion(Sesion(actividadId = yaEnProgreso.id))
        val s4 = repositorio.insertSesion(Sesion(subtareaId = subPendiente.id))
        val s5 = repositorio.insertSesion(Sesion(subtareaId = subCompletada.id))

        val ahora = LocalDateTime.of(2026, 12, 21, 10, 0)
        listOf(s1, s2, s3, s4, s5).forEach { repositorio.iniciarSesion(it, ahora) }

        assertEquals(EstadoActividad.EN_PROGRESO, db.actividades.value.first { it.id == pendiente.id }.estado)
        assertEquals(EstadoActividad.COMPLETADA, db.actividades.value.first { it.id == completada.id }.estado)
        assertEquals(EstadoActividad.EN_PROGRESO, db.actividades.value.first { it.id == yaEnProgreso.id }.estado)
        assertEquals(EstadoActividad.EN_PROGRESO, db.subtareas.value.first { it.id == subPendiente.id }.estado)
        assertEquals(EstadoActividad.COMPLETADA, db.subtareas.value.first { it.id == subCompletada.id }.estado)
    }

    @Test
    fun `iniciar una sesion de subtarea no promueve la actividad padre`() = runBlocking {
        val actividad = db.sembrarActividad("Informe", estado = EstadoActividad.PENDIENTE)
        val subtarea = db.sembrarSubtarea(actividad.id, "Primera", estado = EstadoActividad.PENDIENTE)
        val sesionId = repositorio.insertSesion(Sesion(subtareaId = subtarea.id))

        repositorio.iniciarSesion(sesionId, LocalDateTime.of(2026, 12, 21, 10, 0))

        assertEquals(EstadoActividad.EN_PROGRESO, db.subtareas.value.first { it.id == subtarea.id }.estado)
        assertEquals(EstadoActividad.PENDIENTE, db.actividades.value.first { it.id == actividad.id }.estado)
    }

    @Test
    fun `acumula tiempo al pausar y reanudar sin timers y conserva avance al finalizar`() = runBlocking {
        val actividad = db.sembrarActividad("Informe")
        val sesionId = repositorio.insertSesion(
            Sesion(actividadId = actividad.id, duracionPlanificadaMinutos = 60)
        )
        val inicio = LocalDateTime.of(2026, 12, 21, 10, 0)
        repositorio.iniciarSesion(sesionId, inicio)

        // Primer tramo: 25 minutos. El progreso no se infiere del tiempo: se declara.
        repositorio.pausarSesion(sesionId, progreso = 40, ahora = inicio.plusMinutes(25))
        var sesion = db.sesiones.value.first { it.id == sesionId }
        assertEquals(EstadoSesion.PAUSADA, sesion.estado)
        assertEquals(25, sesion.tiempoTrabajadoMinutos)
        assertEquals(40, sesion.progreso)
        assertEquals(inicio, sesion.horaInicioReal)
        assertEquals(inicio.plusMinutes(60), sesion.horaFinEsperada)

        // El tiempo no avanza mientras está pausada.
        repositorio.reanudarSesion(sesionId, inicio.plusMinutes(90))
        sesion = db.sesiones.value.first { it.id == sesionId }
        assertEquals(EstadoSesion.EN_MARCHA, sesion.estado)
        assertEquals(25, sesion.tiempoTrabajadoMinutos)

        // Segundo tramo: 10 minutos más, con nuevo progreso declarado (sobrescribe).
        repositorio.pausarSesion(sesionId, progreso = 75, ahora = inicio.plusMinutes(100))
        sesion = db.sesiones.value.first { it.id == sesionId }
        assertEquals(35, sesion.tiempoTrabajadoMinutos)
        assertEquals(75, sesion.progreso)

        // Finalizar desde pausada conserva el tiempo acumulado y lleva el progreso a 100.
        repositorio.finalizarSesion(sesionId, inicio.plusMinutes(200))
        sesion = db.sesiones.value.first { it.id == sesionId }
        assertEquals(EstadoSesion.FINALIZADA, sesion.estado)
        assertEquals(35, sesion.tiempoTrabajadoMinutos)
        assertEquals(100, sesion.progreso)
    }

    @Test
    fun `finalizar desde en marcha suma el tramo activo y no completa la actividad ni la subtarea`() = runBlocking {
        val actividad = db.sembrarActividad("Informe", estado = EstadoActividad.PENDIENTE)
        val subtarea = db.sembrarSubtarea(actividad.id, "Primera", estado = EstadoActividad.PENDIENTE)
        val sesionId = repositorio.insertSesion(Sesion(subtareaId = subtarea.id))
        val inicio = LocalDateTime.of(2026, 12, 21, 10, 0)
        repositorio.iniciarSesion(sesionId, inicio)
        // Iniciar sí promovió la subtarea a EN_PROGRESO.
        assertEquals(EstadoActividad.EN_PROGRESO, db.subtareas.value.first { it.id == subtarea.id }.estado)

        repositorio.finalizarSesion(sesionId, inicio.plusMinutes(50))

        val sesion = db.sesiones.value.first { it.id == sesionId }
        assertEquals(EstadoSesion.FINALIZADA, sesion.estado)
        assertEquals(50, sesion.tiempoTrabajadoMinutos)
        // Finalizar NO completa automáticamente la subtarea ni la actividad.
        assertEquals(EstadoActividad.EN_PROGRESO, db.subtareas.value.first { it.id == subtarea.id }.estado)
        assertEquals(EstadoActividad.PENDIENTE, db.actividades.value.first { it.id == actividad.id }.estado)
    }

    @Test
    fun `rechaza transiciones invalidas y progreso fuera de rango sin modificar la sesion`() = runBlocking {
        val actividad = db.sembrarActividad("Informe")
        val sesionId = repositorio.insertSesion(Sesion(actividadId = actividad.id))
        val ahora = LocalDateTime.of(2026, 12, 21, 10, 0)

        // Pendiente: no se puede pausar, reanudar ni finalizar.
        assertThrows(IllegalArgumentException::class.java) {
            runBlocking { repositorio.pausarSesion(sesionId, null, ahora) }
        }
        assertThrows(IllegalArgumentException::class.java) {
            runBlocking { repositorio.reanudarSesion(sesionId, ahora) }
        }
        assertThrows(IllegalArgumentException::class.java) {
            runBlocking { repositorio.finalizarSesion(sesionId, ahora) }
        }

        repositorio.iniciarSesion(sesionId, ahora)
        // En marcha: no se puede iniciar de nuevo ni reanudar.
        assertThrows(IllegalArgumentException::class.java) {
            runBlocking { repositorio.iniciarSesion(sesionId, ahora) }
        }
        assertThrows(IllegalArgumentException::class.java) {
            runBlocking { repositorio.reanudarSesion(sesionId, ahora) }
        }
        for (progreso in listOf(-1, 101)) {
            assertThrows(IllegalArgumentException::class.java) {
                runBlocking { repositorio.pausarSesion(sesionId, progreso, ahora.plusMinutes(10)) }
            }
        }
        assertEquals(EstadoSesion.EN_MARCHA, db.sesiones.value.first { it.id == sesionId }.estado)
    }

    @Test
    fun `pausar sin declarar progreso conserva el progreso de la sesion`() = runBlocking {
        val actividad = db.sembrarActividad("Informe")
        val sesionId = repositorio.insertSesion(Sesion(actividadId = actividad.id))
        val inicio = LocalDateTime.of(2026, 12, 21, 10, 0)
        repositorio.iniciarSesion(sesionId, inicio)
        repositorio.pausarSesion(sesionId, progreso = null, ahora = inicio.plusMinutes(10))

        val sesion = db.sesiones.value.first { it.id == sesionId }
        assertEquals(10, sesion.tiempoTrabajadoMinutos)
        assertEquals(0, sesion.progreso)
    }

    @Test
    fun `eliminar una sesion pendiente no afecta la actividad ni la subtarea`() = runBlocking {
        val actividad = db.sembrarActividad("Informe", estado = EstadoActividad.PENDIENTE)
        val subtarea = db.sembrarSubtarea(actividad.id, "Primera", estado = EstadoActividad.PENDIENTE)
        val sesionActividad = db.sembrarSesion(actividadId = actividad.id)
        val sesionSubtarea = db.sembrarSesion(subtareaId = subtarea.id)
        val otra = db.sembrarSesion(actividadId = actividad.id)

        repositorio.eliminarSesion(sesionActividad)
        repositorio.eliminarSesion(sesionSubtarea)

        assertEquals(listOf(otra.id), db.sesiones.value.map { it.id })
        assertEquals(EstadoActividad.PENDIENTE, db.actividades.value.first { it.id == actividad.id }.estado)
        assertEquals(EstadoActividad.PENDIENTE, db.subtareas.value.first { it.id == subtarea.id }.estado)
        assertEquals(actividad, db.actividades.value.first { it.id == actividad.id })
        assertEquals(subtarea, db.subtareas.value.first { it.id == subtarea.id })
    }

    // ----------------------------------------------------------- Disponibilidad

    @Test
    fun `asegurar disponibilidad habitual crea siete filas una sola vez`() = runBlocking {
        repositorio.asegurarDisponibilidadHabitual()
        repositorio.asegurarDisponibilidadHabitual()

        val dias = repositorio.getDisponibilidadHabitualCompleta()
        assertEquals(7, dias.size)
        assertEquals(DiaSemana.entries, dias.map { it.disponibilidad.diaSemana })
        assertTrue(dias.all { !it.disponibilidad.noDisponible && it.intervalos.isEmpty() })
    }

    @Test
    fun `guardar dia habitual persiste las franjas ordenadas`() = runBlocking {
        repositorio.guardarDiaHabitual(
            diaSemana = DiaSemana.MIERCOLES,
            noDisponible = false,
            intervalos = listOf(
                RangoHorario(LocalTime.of(14, 0), LocalTime.of(16, 0)),
                RangoHorario(LocalTime.of(8, 0), LocalTime.of(10, 0))
            )
        )

        val miercoles = repositorio.getDisponibilidadHabitualCompleta()
            .first { it.disponibilidad.diaSemana == DiaSemana.MIERCOLES }
        assertFalse(miercoles.disponibilidad.noDisponible)
        assertEquals(
            listOf(
                LocalTime.of(8, 0) to LocalTime.of(10, 0),
                LocalTime.of(14, 0) to LocalTime.of(16, 0)
            ),
            miercoles.intervalos.map { it.horaInicio to it.horaFin }
        )
    }

    @Test
    fun `marcar un dia no disponible descarta sus franjas activas`() = runBlocking {
        repositorio.guardarDiaHabitual(
            diaSemana = DiaSemana.LUNES,
            noDisponible = false,
            intervalos = listOf(RangoHorario(LocalTime.of(8, 0), LocalTime.of(12, 0)))
        )
        repositorio.guardarDiaHabitual(
            diaSemana = DiaSemana.LUNES,
            noDisponible = true,
            intervalos = listOf(RangoHorario(LocalTime.of(8, 0), LocalTime.of(12, 0)))
        )

        val lunes = repositorio.getDisponibilidadHabitualCompleta()
            .first { it.disponibilidad.diaSemana == DiaSemana.LUNES }
        assertTrue(lunes.disponibilidad.noDisponible)
        assertTrue(lunes.intervalos.isEmpty())
    }

    @Test
    fun `rechaza un intervalo cuya hora de fin no es posterior al inicio`() = runBlocking {
        assertThrows(IllegalArgumentException::class.java) {
            runBlocking {
                repositorio.guardarDiaHabitual(
                    diaSemana = DiaSemana.MARTES,
                    noDisponible = false,
                    intervalos = listOf(
                        RangoHorario(LocalTime.of(10, 0), LocalTime.of(10, 0))
                    )
                )
            }
        }
        assertThrows(IllegalArgumentException::class.java) {
            runBlocking {
                repositorio.guardarExcepcion(
                    fecha = LocalDate.of(2026, 12, 23),
                    noDisponible = false,
                    intervalos = listOf(
                        RangoHorario(LocalTime.of(12, 0), LocalTime.of(10, 0))
                    )
                )
            }
        }
        val martes = repositorio.getDisponibilidadHabitualCompleta()
            .firstOrNull { it.disponibilidad.diaSemana == DiaSemana.MARTES }
        assertTrue(martes?.intervalos.isNullOrEmpty())
        assertTrue(repositorio.getExcepcionesDisponibilidadCompletas().isEmpty())
    }

    @Test
    fun `guardar excepcion hace upsert por fecha sin duplicar`() = runBlocking {
        val fecha = LocalDate.of(2026, 12, 23)
        repositorio.asegurarDisponibilidadHabitual()
        repositorio.guardarExcepcion(
            fecha = fecha,
            noDisponible = false,
            intervalos = listOf(RangoHorario(LocalTime.of(8, 0), LocalTime.of(10, 0)))
        )
        repositorio.guardarExcepcion(
            fecha = fecha,
            noDisponible = false,
            intervalos = listOf(RangoHorario(LocalTime.of(15, 0), LocalTime.of(18, 0)))
        )

        val excepciones = repositorio.getExcepcionesDisponibilidadCompletas()
        assertEquals(1, excepciones.size)
        assertEquals(fecha, excepciones.single().excepcion.fecha)
        assertEquals(
            listOf(LocalTime.of(15, 0) to LocalTime.of(18, 0)),
            excepciones.single().intervalos.map { it.horaInicio to it.horaFin }
        )

        // El horario habitual del miércoles no se toca.
        val miercoles = repositorio.getDisponibilidadHabitualCompleta()
            .first { it.disponibilidad.diaSemana == DiaSemana.MIERCOLES }
        assertTrue(miercoles.intervalos.isEmpty())
        assertFalse(miercoles.disponibilidad.noDisponible)
    }

    @Test
    fun `eliminar excepcion borra tambien sus intervalos`() = runBlocking {
        val fecha = LocalDate.of(2026, 12, 23)
        repositorio.guardarExcepcion(
            fecha = fecha,
            noDisponible = false,
            intervalos = listOf(RangoHorario(LocalTime.of(8, 0), LocalTime.of(10, 0)))
        )
        val id = repositorio.getExcepcionesDisponibilidadCompletas().single().excepcion.id

        repositorio.eliminarExcepcion(id)

        assertTrue(repositorio.getExcepcionesDisponibilidadCompletas().isEmpty())
        assertTrue(db.intervalosExcepcion.value.isEmpty())
    }

    @Test
    fun `sesiones programadas se consultan por fecha y por dia de semana`() = runBlocking {
        val actividad = db.sembrarActividad("Informe")
        val lunes = db.sembrarSesion(
            actividadId = actividad.id,
            fechaHoraProgramada = LocalDateTime.of(2026, 12, 21, 9, 0)
        )
        val miercoles = db.sembrarSesion(
            actividadId = actividad.id,
            fechaHoraProgramada = LocalDateTime.of(2026, 12, 23, 18, 0)
        )
        val miercolesSiguiente = db.sembrarSesion(
            actividadId = actividad.id,
            fechaHoraProgramada = LocalDateTime.of(2026, 12, 30, 10, 0)
        )
        db.sembrarSesion(actividadId = actividad.id) // sin programar

        val delMiercoles = repositorio.getSesionesProgramadasEnDiaSemana(DiaSemana.MIERCOLES)
        assertEquals(listOf(miercoles.id, miercolesSiguiente.id), delMiercoles.map { it.sesion.id })
        assertEquals("Informe", delMiercoles.first().titulo)

        val del23 = repositorio.getSesionesProgramadasEnFecha(LocalDate.of(2026, 12, 23))
        assertEquals(listOf(miercoles.id), del23.map { it.sesion.id })

        val delLunes = repositorio.getSesionesProgramadasEnFecha(LocalDate.of(2026, 12, 21))
        assertEquals(listOf(lunes.id), delLunes.map { it.sesion.id })

        assertTrue(repositorio.getSesionesProgramadasEnFecha(LocalDate.of(2026, 12, 22)).isEmpty())
    }
}
