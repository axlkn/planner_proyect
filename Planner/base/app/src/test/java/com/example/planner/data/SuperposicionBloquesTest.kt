package com.example.planner.data

import com.example.planner.data.model.BloqueDeClase
import com.example.planner.data.model.BloqueDeClaseCalendario
import com.example.planner.data.model.CicloAcademico
import com.example.planner.data.model.Curso
import com.example.planner.data.model.DiaSemana
import com.example.planner.data.model.ModalidadBloque
import com.example.planner.data.model.bloquesEnConflictoConBloque
import com.example.planner.data.model.bloquesEnConflictoConSesion
import com.example.planner.data.model.existeFechaConDiaSemana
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
import org.junit.Assert.assertThrows
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import java.time.LocalDate
import java.time.LocalDateTime
import java.time.LocalTime

/**
 * Reglas de superposición de bloques de clase (Reglas 1, 2, 3 y vigencia):
 * - bloque contra bloque de cualquier curso (incluido el mismo);
 * - solo chocan si sus ciclos comparten una fecha real con ese día;
 * - sesión programada contra cualquier bloque vigente en su fecha.
 */
class SuperposicionBloquesTest {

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

    private suspend fun crearCiclo(
        inicio: LocalDate = LocalDate.of(2026, 3, 2),
        fin: LocalDate = LocalDate.of(2026, 7, 17)
    ): CicloAcademico {
        val ciclo = CicloAcademico(nombre = "Ciclo", fechaInicio = inicio, fechaFin = fin)
        return ciclo.copy(id = repositorio.insertCiclo(ciclo))
    }

    private suspend fun crearCurso(cicloId: Long, nombre: String): Curso {
        val curso = Curso(cicloId = cicloId, nombre = nombre)
        return curso.copy(id = repositorio.insertCurso(curso))
    }

    // --------------------------------------------------- Utilidades de fechas

    @Test
    fun `existeFechaConDiaSemana detecta la primera coincidencia dentro del rango`() {
        // 2026-05-04 es lunes.
        val lunes = LocalDate.of(2026, 5, 4)
        assertTrue(existeFechaConDiaSemana(DiaSemana.LUNES, lunes, lunes))
        assertTrue(existeFechaConDiaSemana(DiaSemana.LUNES, lunes.minusDays(10), lunes))
        assertFalse(existeFechaConDiaSemana(DiaSemana.LUNES, lunes.plusDays(1), lunes.plusDays(6)))
        assertFalse(existeFechaConDiaSemana(DiaSemana.LUNES, lunes.plusDays(1), lunes))
        assertTrue(
            existeFechaConDiaSemana(DiaSemana.DOMINGO, lunes, lunes.plusDays(6))
        )
    }

    // ------------------------------------------------------- Bloque vs bloque

    @Test
    fun `dos bloques del mismo curso que se solapan en dia y hora se avisan`() = runBlocking {
        val ciclo = crearCiclo()
        val curso = crearCurso(ciclo.id, "Álgebra")
        val existente = BloqueDeClase(
            cursoId = curso.id,
            diaSemana = DiaSemana.LUNES,
            horaInicio = LocalTime.of(8, 0),
            horaFin = LocalTime.of(10, 0),
            modalidad = ModalidadBloque.PRESENCIAL
        )
        repositorio.insertBloque(existente)

        val candidato = BloqueDeClase(
            cursoId = curso.id,
            diaSemana = DiaSemana.LUNES,
            horaInicio = LocalTime.of(9, 0),
            horaFin = LocalTime.of(11, 0)
        )
        val conflictos = repositorio.buscarBloquesEnConflicto(candidato)

        assertEquals(1, conflictos.size)
        assertEquals("Álgebra", conflictos.first().nombreCurso)
        assertEquals(LocalTime.of(8, 0), conflictos.first().bloque.horaInicio)
    }

    @Test
    fun `dos bloques de cursos distintos con ciclos vigentes que se solapan se avisan`() = runBlocking {
        val ciclo = crearCiclo()
        val algebra = crearCurso(ciclo.id, "Álgebra")
        val fisica = crearCurso(ciclo.id, "Física")
        repositorio.insertBloque(
            BloqueDeClase(
                cursoId = algebra.id,
                diaSemana = DiaSemana.MARTES,
                horaInicio = LocalTime.of(10, 0),
                horaFin = LocalTime.of(12, 0)
            )
        )

        val conflictos = repositorio.buscarBloquesEnConflicto(
            BloqueDeClase(
                cursoId = fisica.id,
                diaSemana = DiaSemana.MARTES,
                horaInicio = LocalTime.of(11, 0),
                horaFin = LocalTime.of(13, 0)
            )
        )

        assertEquals(1, conflictos.size)
        assertEquals("Álgebra", conflictos.first().nombreCurso)
    }

    @Test
    fun `bloques que solo se tocan en el borde o son de otro dia no se avisan`() = runBlocking {
        val ciclo = crearCiclo()
        val curso = crearCurso(ciclo.id, "Álgebra")
        repositorio.insertBloque(
            BloqueDeClase(
                cursoId = curso.id,
                diaSemana = DiaSemana.LUNES,
                horaInicio = LocalTime.of(8, 0),
                horaFin = LocalTime.of(10, 0)
            )
        )

        // Empieza justo cuando termina el existente: intervalo semiabierto.
        val despues = repositorio.buscarBloquesEnConflicto(
            BloqueDeClase(
                cursoId = curso.id,
                diaSemana = DiaSemana.LUNES,
                horaInicio = LocalTime.of(10, 0),
                horaFin = LocalTime.of(12, 0)
            )
        )
        val otroDia = repositorio.buscarBloquesEnConflicto(
            BloqueDeClase(
                cursoId = curso.id,
                diaSemana = DiaSemana.MARTES,
                horaInicio = LocalTime.of(8, 0),
                horaFin = LocalTime.of(10, 0)
            )
        )
        assertTrue(despues.isEmpty())
        assertTrue(otroDia.isEmpty())
    }

    @Test
    fun `bloques de cursos con ciclos disjuntos no se avisan aunque coincidan en horario`() = runBlocking {
        val cicloA = crearCiclo(
            inicio = LocalDate.of(2026, 3, 2),
            fin = LocalDate.of(2026, 6, 30)
        )
        val cicloB = crearCiclo(
            inicio = LocalDate.of(2026, 7, 1),
            fin = LocalDate.of(2026, 11, 30)
        )
        val cursoA = crearCurso(cicloA.id, "Álgebra")
        val cursoB = crearCurso(cicloB.id, "Física")
        repositorio.insertBloque(
            BloqueDeClase(
                cursoId = cursoA.id,
                diaSemana = DiaSemana.LUNES,
                horaInicio = LocalTime.of(8, 0),
                horaFin = LocalTime.of(10, 0)
            )
        )

        val conflictos = repositorio.buscarBloquesEnConflicto(
            BloqueDeClase(
                cursoId = cursoB.id,
                diaSemana = DiaSemana.LUNES,
                horaInicio = LocalTime.of(8, 0),
                horaFin = LocalTime.of(10, 0)
            )
        )

        assertTrue(conflictos.isEmpty())
    }

    @Test
    fun `bloques con ciclos que solo comparten fechas de otro dia no se avisan`() = runBlocking {
        // 2026-05-05 es martes; 2026-05-04 es lunes.
        val cicloA = crearCiclo(
            inicio = LocalDate.of(2026, 3, 2),
            fin = LocalDate.of(2026, 5, 5)
        )
        val cicloB = crearCiclo(
            inicio = LocalDate.of(2026, 5, 5),
            fin = LocalDate.of(2026, 7, 17)
        )
        val cursoA = crearCurso(cicloA.id, "Álgebra")
        val cursoB = crearCurso(cicloB.id, "Física")
        repositorio.insertBloque(
            BloqueDeClase(
                cursoId = cursoA.id,
                diaSemana = DiaSemana.LUNES,
                horaInicio = LocalTime.of(8, 0),
                horaFin = LocalTime.of(10, 0)
            )
        )

        // El único día común entre ciclos es el martes 5 de mayo, no un lunes.
        val lunes = repositorio.buscarBloquesEnConflicto(
            BloqueDeClase(
                cursoId = cursoB.id,
                diaSemana = DiaSemana.LUNES,
                horaInicio = LocalTime.of(8, 0),
                horaFin = LocalTime.of(10, 0)
            )
        )
        // El candidato de martes ni siquiera coincide en día con el existente
        // (que es lunes), así que tampoco hay aviso.
        val martes = repositorio.buscarBloquesEnConflicto(
            BloqueDeClase(
                cursoId = cursoB.id,
                diaSemana = DiaSemana.MARTES,
                horaInicio = LocalTime.of(8, 0),
                horaFin = LocalTime.of(10, 0)
            )
        )

        assertTrue(lunes.isEmpty())
        assertTrue(martes.isEmpty())
    }

    @Test
    fun `un bloque de martes si choca cuando dos ciclos comparten un martes real`() = runBlocking {
        val cicloA = crearCiclo(
            inicio = LocalDate.of(2026, 3, 2),
            fin = LocalDate.of(2026, 5, 5)
        )
        val cicloB = crearCiclo(
            inicio = LocalDate.of(2026, 5, 5),
            fin = LocalDate.of(2026, 7, 17)
        )
        val cursoA = crearCurso(cicloA.id, "Álgebra")
        val cursoB = crearCurso(cicloB.id, "Física")
        repositorio.insertBloque(
            BloqueDeClase(
                cursoId = cursoA.id,
                diaSemana = DiaSemana.MARTES,
                horaInicio = LocalTime.of(8, 0),
                horaFin = LocalTime.of(10, 0)
            )
        )

        val conflictos = repositorio.buscarBloquesEnConflicto(
            BloqueDeClase(
                cursoId = cursoB.id,
                diaSemana = DiaSemana.MARTES,
                horaInicio = LocalTime.of(8, 0),
                horaFin = LocalTime.of(10, 0)
            )
        )

        assertEquals(1, conflictos.size)
        assertEquals("Álgebra", conflictos.first().nombreCurso)
    }

    @Test
    fun `al editar un bloque no se avisa contra si mismo pero si contra otro`() = runBlocking {
        val ciclo = crearCiclo()
        val curso = crearCurso(ciclo.id, "Álgebra")
        val primero = repositorio.getBloqueById(
            repositorio.insertBloque(
                BloqueDeClase(
                    cursoId = curso.id,
                    diaSemana = DiaSemana.LUNES,
                    horaInicio = LocalTime.of(8, 0),
                    horaFin = LocalTime.of(10, 0)
                )
            )
        )!!
        repositorio.insertBloque(
            BloqueDeClase(
                cursoId = curso.id,
                diaSemana = DiaSemana.LUNES,
                horaInicio = LocalTime.of(11, 0),
                horaFin = LocalTime.of(12, 0)
            )
        )

        // Sin cambios: no choca consigo mismo ni con el de las 11.
        val sinCambios = repositorio.buscarBloquesEnConflicto(primero)
        // Lo movemos a las 10:30: choca con el de las 11, no consigo mismo.
        val movido = repositorio.buscarBloquesEnConflicto(
            primero.copy(horaInicio = LocalTime.of(10, 30), horaFin = LocalTime.of(11, 30))
        )

        assertTrue(sinCambios.isEmpty())
        assertEquals(1, movido.size)
        assertEquals(LocalTime.of(11, 0), movido.first().bloque.horaInicio)
    }

    @Test
    fun `el repositorio rechaza un bloque con hora de fin no posterior al inicio`() {
        val bloque = BloqueDeClase(
            cursoId = 1L,
            diaSemana = DiaSemana.LUNES,
            horaInicio = LocalTime.of(10, 0),
            horaFin = LocalTime.of(10, 0)
        )
        assertThrows(IllegalArgumentException::class.java) {
            runBlocking { repositorio.insertBloque(bloque) }
        }
        assertThrows(IllegalArgumentException::class.java) {
            runBlocking { repositorio.buscarBloquesEnConflicto(bloque) }
        }
    }

    // ---------------------------------------------------- Sesión vs bloques

    private fun bloqueCalendario(
        id: Long = 1L,
        curso: String = "Cálculo",
        dia: DiaSemana = DiaSemana.LUNES,
        inicio: LocalTime = LocalTime.of(8, 0),
        fin: LocalTime = LocalTime.of(10, 0),
        inicioCiclo: LocalDate = LocalDate.of(2026, 3, 2),
        finCiclo: LocalDate = LocalDate.of(2026, 7, 17)
    ) = BloqueDeClaseCalendario(
        bloque = BloqueDeClase(
            id = id,
            cursoId = 1L,
            diaSemana = dia,
            horaInicio = inicio,
            horaFin = fin
        ),
        nombreCurso = curso,
        fechaInicioCiclo = inicioCiclo,
        fechaFinCiclo = finCiclo
    )

    @Test
    fun `sesion con duracion que se solapa con un bloque vigente se avisa`() {
        // Lunes 4 de mayo de 2026.
        val lunes = LocalDate.of(2026, 5, 4)
        val conflictos = bloquesEnConflictoConSesion(
            bloques = listOf(bloqueCalendario()),
            fechaHoraProgramada = lunes.atTime(9, 30),
            duracionMinutos = 60
        )
        assertEquals(1, conflictos.size)
    }

    @Test
    fun `sesion que termina justo al empezar el bloque o empieza al terminar no se avisa`() {
        val lunes = LocalDate.of(2026, 5, 4)
        val antes = bloquesEnConflictoConSesion(
            bloques = listOf(bloqueCalendario()),
            fechaHoraProgramada = lunes.atTime(7, 0),
            duracionMinutos = 60
        )
        val despues = bloquesEnConflictoConSesion(
            bloques = listOf(bloqueCalendario()),
            fechaHoraProgramada = lunes.atTime(10, 0),
            duracionMinutos = 60
        )
        assertTrue(antes.isEmpty())
        assertTrue(despues.isEmpty())
    }

    @Test
    fun `sesion fuera de la vigencia del ciclo no se avisa aunque coincida en horario`() {
        val lunes = LocalDate.of(2026, 5, 4)
        val antesDeInicio = bloquesEnConflictoConSesion(
            bloques = listOf(
                bloqueCalendario(inicioCiclo = LocalDate.of(2026, 5, 11))
            ),
            fechaHoraProgramada = lunes.atTime(9, 0),
            duracionMinutos = 60
        )
        val despuesDeFin = bloquesEnConflictoConSesion(
            bloques = listOf(
                bloqueCalendario(finCiclo = LocalDate.of(2026, 4, 30))
            ),
            fechaHoraProgramada = lunes.atTime(9, 0),
            duracionMinutos = 60
        )
        assertTrue(antesDeInicio.isEmpty())
        assertTrue(despuesDeFin.isEmpty())
    }

    @Test
    fun `sesion sin duracion avisa si su hora de inicio cae dentro del bloque`() {
        val lunes = LocalDate.of(2026, 5, 4)
        val bloques = listOf(bloqueCalendario())
        val dentro = bloquesEnConflictoConSesion(
            bloques = bloques,
            fechaHoraProgramada = lunes.atTime(8, 0),
            duracionMinutos = null
        )
        val enFin = bloquesEnConflictoConSesion(
            bloques = bloques,
            fechaHoraProgramada = lunes.atTime(10, 0),
            duracionMinutos = null
        )
        val antes = bloquesEnConflictoConSesion(
            bloques = bloques,
            fechaHoraProgramada = lunes.atTime(7, 59),
            duracionMinutos = 0
        )
        assertEquals(1, dentro.size)
        assertTrue(enFin.isEmpty())
        assertTrue(antes.isEmpty())
    }

    @Test
    fun `sesion en otro dia de la semana no choca con el bloque`() {
        val martes = LocalDate.of(2026, 5, 5)
        val conflictos = bloquesEnConflictoConSesion(
            bloques = listOf(bloqueCalendario(dia = DiaSemana.LUNES)),
            fechaHoraProgramada = martes.atTime(9, 0),
            duracionMinutos = 60
        )
        assertTrue(conflictos.isEmpty())
    }

    @Test
    fun `sesion que cruza medianoche choca con el bloque del dia siguiente`() {
        // Martes 5 de mayo a las 23:30 durante 90 min termina el miércoles 00:30.
        val martes = LocalDate.of(2026, 5, 5)
        val conflictos = bloquesEnConflictoConSesion(
            bloques = listOf(
                bloqueCalendario(
                    id = 2L,
                    curso = "Física",
                    dia = DiaSemana.MIERCOLES,
                    inicio = LocalTime.of(0, 0),
                    fin = LocalTime.of(1, 0)
                )
            ),
            fechaHoraProgramada = martes.atTime(23, 30),
            duracionMinutos = 90
        )
        assertEquals(1, conflictos.size)
        assertEquals("Física", conflictos.first().nombreCurso)
    }

    @Test
    fun `el repositorio avisa a una sesion independiente contra bloques de cualquier curso`() = runBlocking {
        val ciclo = crearCiclo()
        val curso = crearCurso(ciclo.id, "Cálculo")
        repositorio.insertBloque(
            BloqueDeClase(
                cursoId = curso.id,
                diaSemana = DiaSemana.LUNES,
                horaInicio = LocalTime.of(8, 0),
                horaFin = LocalTime.of(10, 0)
            )
        )

        val lunes = LocalDate.of(2026, 5, 4)
        val conflictos = repositorio.buscarBloquesEnConflictoConSesion(
            fechaHoraProgramada = LocalDateTime.of(lunes, LocalTime.of(9, 0)),
            duracionMinutos = 30
        )

        assertEquals(1, conflictos.size)
        assertEquals("Cálculo", conflictos.first().nombreCurso)

        val fuera = repositorio.buscarBloquesEnConflictoConSesion(
            fechaHoraProgramada = LocalDateTime.of(lunes, LocalTime.of(10, 30)),
            duracionMinutos = 30
        )
        assertTrue(fuera.isEmpty())
    }

    @Test
    fun `bloquesEnConflictoConBloque ignora candidatos si el ciclo propio es nulo`() {
        val candidato = bloqueCalendario()
        assertTrue(
            bloquesEnConflictoConBloque(DiaSemana.LUNES, null, listOf(candidato)).isEmpty()
        )
    }
}
