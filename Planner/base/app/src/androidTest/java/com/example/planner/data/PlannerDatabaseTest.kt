package com.example.planner.data

import android.content.Context
import android.database.sqlite.SQLiteConstraintException
import androidx.room.Room
import androidx.test.core.app.ApplicationProvider
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.example.planner.data.dao.ActividadDao
import com.example.planner.data.dao.BloqueDeClaseDao
import com.example.planner.data.dao.CicloDao
import com.example.planner.data.dao.CursoDao
import com.example.planner.data.dao.DisponibilidadExcepcionDao
import com.example.planner.data.dao.DisponibilidadHabitualDao
import com.example.planner.data.dao.SesionDao
import com.example.planner.data.dao.SubtareaDao
import com.example.planner.data.model.Actividad
import com.example.planner.data.model.BloqueDeClase
import com.example.planner.data.model.CicloAcademico
import com.example.planner.data.model.Curso
import com.example.planner.data.model.DiaSemana
import com.example.planner.data.model.DisponibilidadExcepcion
import com.example.planner.data.model.EstadoActividad
import com.example.planner.data.model.EstadoSesion
import com.example.planner.data.model.ModalidadBloque
import com.example.planner.data.model.PrioridadActividad
import com.example.planner.data.model.RangoHorario
import com.example.planner.data.model.Sesion
import com.example.planner.data.model.Subtarea
import com.example.planner.data.model.TipoActividad
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertThrows
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import java.time.LocalDate
import java.time.LocalDateTime
import java.time.LocalTime

/**
 * Pruebas instrumentadas (se ejecutan en un emulador/dispositivo Android)
 * contra una base Room REAL en memoria. Verifican lo que los fakes de la JVM
 * no pueden demostrar: que SQLite aplique las claves foráneas ON DELETE CASCADE
 * y que las consultas SQL (JOIN, ORDER BY) devuelvan lo esperado.
 */
@RunWith(AndroidJUnit4::class)
class PlannerDatabaseTest {

    private lateinit var db: AppDatabase
    private lateinit var cicloDao: CicloDao
    private lateinit var cursoDao: CursoDao
    private lateinit var actividadDao: ActividadDao
    private lateinit var subtareaDao: SubtareaDao
    private lateinit var sesionDao: SesionDao
    private lateinit var disponibilidadHabitualDao: DisponibilidadHabitualDao
    private lateinit var disponibilidadExcepcionDao: DisponibilidadExcepcionDao
    private lateinit var bloqueDeClaseDao: BloqueDeClaseDao
    private lateinit var repositorio: PlannerRepository

    @Before
    fun crearBaseDeDatos() {
        val contexto = ApplicationProvider.getApplicationContext<Context>()
        db = Room.inMemoryDatabaseBuilder(contexto, AppDatabase::class.java)
            .allowMainThreadQueries()
            .build()
        cicloDao = db.cicloDao()
        cursoDao = db.cursoDao()
        actividadDao = db.actividadDao()
        subtareaDao = db.subtareaDao()
        sesionDao = db.sesionDao()
        disponibilidadHabitualDao = db.disponibilidadHabitualDao()
        disponibilidadExcepcionDao = db.disponibilidadExcepcionDao()
        bloqueDeClaseDao = db.bloqueDeClaseDao()
        repositorio = PlannerRepository(
            cicloDao,
            cursoDao,
            actividadDao,
            subtareaDao,
            sesionDao,
            disponibilidadHabitualDao,
            disponibilidadExcepcionDao,
            bloqueDeClaseDao
        )
    }

    @After
    fun cerrarBaseDeDatos() {
        db.close()
    }

    // ------------------------------------------------------------- Helpers

    private suspend fun nuevoCiclo(nombre: String): CicloAcademico {
        val ciclo = CicloAcademico(
            nombre = nombre,
            fechaInicio = LocalDate.of(2026, 3, 1),
            fechaFin = LocalDate.of(2026, 7, 15)
        )
        return ciclo.copy(id = repositorio.insertCiclo(ciclo))
    }

    private suspend fun nuevoCurso(cicloId: Long, nombre: String): Curso {
        val curso = Curso(cicloId = cicloId, nombre = nombre)
        return curso.copy(id = repositorio.insertCurso(curso))
    }

    private suspend fun nuevaActividad(
        nombre: String,
        cursoId: Long? = null,
        fechaLimite: LocalDate? = null,
        estado: EstadoActividad = EstadoActividad.PENDIENTE,
        prioridad: PrioridadActividad = PrioridadActividad.MEDIA
    ): Actividad {
        val actividad = Actividad(
            nombre = nombre,
            tipo = TipoActividad.TAREA,
            cursoId = cursoId,
            fechaLimite = fechaLimite,
            prioridad = prioridad,
            estado = estado
        )
        return actividad.copy(id = repositorio.insertActividad(actividad))
    }

    private suspend fun nuevaSubtarea(
        actividadId: Long,
        nombre: String,
        estado: EstadoActividad = EstadoActividad.PENDIENTE,
        prioridad: PrioridadActividad = PrioridadActividad.MEDIA
    ): Subtarea {
        val subtarea = Subtarea(
            actividadId = actividadId,
            nombre = nombre,
            estado = estado,
            prioridad = prioridad
        )
        return subtarea.copy(id = repositorio.insertSubtarea(subtarea))
    }

    private suspend fun nuevaSesion(
        actividadId: Long? = null,
        subtareaId: Long? = null,
        fechaHoraProgramada: LocalDateTime? = null,
        duracionPlanificadaMinutos: Int? = null
    ): Sesion {
        val sesion = Sesion(
            actividadId = actividadId,
            subtareaId = subtareaId,
            fechaHoraProgramada = fechaHoraProgramada,
            duracionPlanificadaMinutos = duracionPlanificadaMinutos
        )
        return sesion.copy(id = repositorio.insertSesion(sesion))
    }

    // ------------------------------------------------------------- Pruebas

    @Test
    fun eliminarCiclo_enCascada_borraSoloSusCursosYActividades() = runBlocking {
        val cicloA = nuevoCiclo("2026-I")
        val algebra = nuevoCurso(cicloA.id, "Álgebra")
        val fisica = nuevoCurso(cicloA.id, "Física")
        val tareaAlgebra = nuevaActividad("Tarea de álgebra", algebra.id)
        val examenFisica = nuevaActividad("Examen de física", fisica.id, LocalDate.of(2026, 6, 1))
        val independiente = nuevaActividad("Actividad independiente")

        val cicloB = nuevoCiclo("2025-II")
        val historia = nuevoCurso(cicloB.id, "Historia")
        val ensayo = nuevaActividad("Ensayo", historia.id)

        // Resumen previo: 2 cursos y 2 actividades (la independiente no cuenta).
        val resumen = repositorio.obtenerResumenEliminacionCiclo(cicloA)
        assertEquals(2, resumen.cantidadCursos)
        assertEquals(2, resumen.cantidadActividades)
        // Obtener el resumen no borra nada.
        assertEquals(2, cicloDao.getAllCiclos().first().size)
        assertEquals(4, actividadDao.getAllActividadesConCurso().first().size)

        repositorio.eliminarCiclo(cicloA)

        assertNull(cicloDao.getCicloById(cicloA.id))
        assertEquals(listOf(cicloB), cicloDao.getAllCiclos().first())
        assertEquals(listOf(historia), cursoDao.getAllCursosConCiclo().first().map { it.curso })
        val restantes = actividadDao.getAllActividadesConCurso().first().map { it.actividad }
        assertEquals(setOf(independiente.id, ensayo.id), restantes.map { it.id }.toSet())
        assertTrue(restantes.none { it.id == tareaAlgebra.id || it.id == examenFisica.id })
    }

    @Test
    fun eliminarCurso_conservaIndependientesYActividadesDeOtrosCursos() = runBlocking {
        val ciclo = nuevoCiclo("2026-I")
        val algebra = nuevoCurso(ciclo.id, "Álgebra")
        val fisica = nuevoCurso(ciclo.id, "Física")
        val tareaAlgebra = nuevaActividad("Tarea de álgebra", algebra.id)
        val tareaFisica = nuevaActividad("Tarea de física", fisica.id)
        val independiente = nuevaActividad("Trámite administrativo")

        val resumen = repositorio.obtenerResumenEliminacionCurso(algebra)
        assertEquals(1, resumen.cantidadActividades)
        assertEquals(3, actividadDao.getAllActividadesConCurso().first().size)

        repositorio.eliminarCurso(algebra)

        assertEquals(listOf(fisica), cursoDao.getCursosByCiclo(ciclo.id).first())
        val restantes = actividadDao.getAllActividadesConCurso().first().map { it.actividad }
        assertEquals(setOf(tareaFisica.id, independiente.id), restantes.map { it.id }.toSet())
        assertTrue(restantes.none { it.id == tareaAlgebra.id })
        assertNotNull(cicloDao.getCicloById(ciclo.id))
    }

    @Test
    fun actualizarCicloYCurso_noDisparaLaCascada() = runBlocking {
        val ciclo = nuevoCiclo("2026-I")
        val curso = nuevoCurso(ciclo.id, "Álgebra")
        val actividad = nuevaActividad("Tarea 1", curso.id)

        repositorio.updateCiclo(ciclo.copy(nombre = "2026-I editado"))
        repositorio.updateCurso(curso.copy(nombre = "Álgebra lineal"))

        assertEquals("2026-I editado", cicloDao.getCicloById(ciclo.id)?.nombre)
        val cursos = cursoDao.getCursosByCiclo(ciclo.id).first()
        assertEquals(listOf("Álgebra lineal"), cursos.map { it.nombre })
        assertEquals(
            listOf(actividad),
            actividadDao.getAllActividadesConCurso().first().map { it.actividad }
        )
    }

    @Test
    fun insertarCicloConIdRepetido_fallaYNoBorraSusHijos() = runBlocking {
        // Regresión: antes el DAO usaba OnConflictStrategy.REPLACE. En SQLite
        // REPLACE = borrar + insertar, y con ON DELETE CASCADE habría borrado
        // el curso y la actividad. Con ABORT el INSERT falla y todo sigue ahí.
        val ciclo = nuevoCiclo("2026-I")
        val curso = nuevoCurso(ciclo.id, "Álgebra")
        val actividad = nuevaActividad("Tarea 1", curso.id)

        val fallo = try {
            cicloDao.insertCiclo(ciclo.copy(nombre = "Intento de reemplazo"))
            null
        } catch (e: SQLiteConstraintException) {
            e
        }
        assertNotNull("El INSERT con id repetido debe fallar (ABORT)", fallo)

        assertEquals("2026-I", cicloDao.getCicloById(ciclo.id)?.nombre)
        assertEquals(listOf(curso), cursoDao.getAllCursosConCiclo().first().map { it.curso })
        assertEquals(
            listOf(actividad),
            actividadDao.getAllActividadesConCurso().first().map { it.actividad }
        )
    }

    @Test
    fun lasClavesForaneasImpidenDatosHuerfanos() = runBlocking {
        val falloCurso = try {
            repositorio.insertCurso(Curso(cicloId = 999L, nombre = "Curso huérfano"))
            null
        } catch (e: SQLiteConstraintException) {
            e
        }
        assertNotNull("Un curso sin ciclo válido debe ser rechazado", falloCurso)

        val falloActividad = try {
            repositorio.insertActividad(
                Actividad(
                    nombre = "Actividad huérfana",
                    tipo = TipoActividad.TAREA,
                    cursoId = 999L,
                    prioridad = PrioridadActividad.MEDIA
                )
            )
            null
        } catch (e: SQLiteConstraintException) {
            e
        }
        assertNotNull("Una actividad con curso inexistente debe ser rechazada", falloActividad)

        assertTrue(cursoDao.getAllCursosConCiclo().first().isEmpty())
        assertTrue(actividadDao.getAllActividadesConCurso().first().isEmpty())
    }

    @Test
    fun listarActividades_ordenaConFechaPrimeroYConservaIndependientes() = runBlocking {
        val ciclo = nuevoCiclo("2026-I")
        val algebra = nuevoCurso(ciclo.id, "Álgebra")

        nuevaActividad("Sin fecha") // id 1
        nuevaActividad("Lejana", algebra.id, LocalDate.of(2026, 7, 1))
        nuevaActividad("Cercana", algebra.id, LocalDate.of(2026, 3, 10))
        nuevaActividad("Independiente con fecha", null, LocalDate.of(2026, 4, 1))

        val lista = actividadDao.getAllActividadesConCurso().first()

        // Primero las que tienen fecha (de más próxima a más lejana), al final las
        // que no tienen fecha. El LEFT JOIN conserva las independientes con null.
        assertEquals(
            listOf("Cercana", "Independiente con fecha", "Lejana", "Sin fecha"),
            lista.map { it.actividad.nombre }
        )
        assertEquals(listOf("Álgebra", null, "Álgebra", null), lista.map { it.nombreCurso })
    }

    @Test
    fun listarActividadesPorCurso_soloDevuelveLasDeEseCurso() = runBlocking {
        val ciclo = nuevoCiclo("2026-I")
        val algebra = nuevoCurso(ciclo.id, "Álgebra")
        val fisica = nuevoCurso(ciclo.id, "Física")
        val tareaAlgebra = nuevaActividad("Tarea de álgebra", algebra.id)
        nuevaActividad("Tarea de física", fisica.id)
        nuevaActividad("Independiente")

        val delAlgebra = actividadDao.getActividadesConCursoByCurso(algebra.id).first()

        assertEquals(1, delAlgebra.size)
        assertEquals(tareaAlgebra.id, delAlgebra.single().actividad.id)
        assertEquals("Álgebra", delAlgebra.single().nombreCurso)
    }

    @Test
    fun eliminarActividad_noAfectaCursoNiCiclo() = runBlocking {
        val ciclo = nuevoCiclo("2026-I")
        val curso = nuevoCurso(ciclo.id, "Álgebra")
        val actividad = nuevaActividad("Tarea 1", curso.id)

        repositorio.eliminarActividad(actividad)

        assertNull(actividadDao.getActividadById(actividad.id))
        assertEquals(listOf(curso), cursoDao.getCursosByCiclo(ciclo.id).first())
        assertEquals(ciclo, cicloDao.getCicloById(ciclo.id))
    }

    @Test
    fun guardarYLeerActividad_conservaEnumsFechasYDecimales() = runBlocking {
        val ciclo = nuevoCiclo("2026-I")
        val curso = nuevoCurso(ciclo.id, "Física")
        val actividad = Actividad(
            nombre = "Proyecto final",
            descripcion = "Entrega en PDF",
            tipo = TipoActividad.PROYECTO,
            cursoId = curso.id,
            fechaLimite = LocalDate.of(2026, 12, 20),
            prioridad = PrioridadActividad.ALTA,
            esfuerzoEstimado = 1.5,
            estado = EstadoActividad.EN_PROGRESO
        )

        val id = repositorio.insertActividad(actividad)

        assertEquals(actividad.copy(id = id), actividadDao.getActividadById(id))
    }

    // ---------------------------------------------------------- Subtareas

    @Test
    fun guardarYLeerSubtarea_conservaCamposYEstado() = runBlocking {
        val actividad = nuevaActividad("Proyecto final")
        val subtarea = Subtarea(
            actividadId = actividad.id,
            nombre = "Buscar bibliografía",
            descripcion = "Al menos 5 fuentes",
            estado = EstadoActividad.EN_PROGRESO,
            prioridad = PrioridadActividad.ALTA
        )

        val id = repositorio.insertSubtarea(subtarea)

        assertEquals(subtarea.copy(id = id), subtareaDao.getSubtareaById(id))
        assertEquals(listOf(subtarea.copy(id = id)), subtareaDao.getSubtareasByActividad(actividad.id).first())
    }

    @Test
    fun eliminarActividad_borraSusSubtareasEnCascada_yConservaLasDeOtrasActividades() = runBlocking {
        val ciclo = nuevoCiclo("2026-I")
        val curso = nuevoCurso(ciclo.id, "Álgebra")
        val actividad = nuevaActividad("Informe", curso.id)
        val otraActividad = nuevaActividad("Examen", curso.id)
        val independiente = nuevaActividad("Trámite")
        val sub1 = nuevaSubtarea(actividad.id, "Primera")
        val sub2 = nuevaSubtarea(actividad.id, "Segunda", EstadoActividad.COMPLETADA)
        val subOtra = nuevaSubtarea(otraActividad.id, "De la otra")
        val subIndependiente = nuevaSubtarea(independiente.id, "Del trámite")

        // El resumen cuenta las subtareas y no borra nada.
        val resumen = repositorio.obtenerResumenEliminacionActividad(actividad)
        assertEquals(2, resumen.cantidadSubtareas)
        assertNotNull(actividadDao.getActividadById(actividad.id))
        assertEquals(2, subtareaDao.getSubtareasByActividad(actividad.id).first().size)

        repositorio.eliminarActividad(actividad)

        assertNull(actividadDao.getActividadById(actividad.id))
        assertTrue(subtareaDao.getSubtareasByActividad(actividad.id).first().isEmpty())
        assertNull(subtareaDao.getSubtareaById(sub1.id))
        assertNull(subtareaDao.getSubtareaById(sub2.id))
        // Las subtareas de otras actividades y las actividades mismas siguen ahí.
        assertEquals(listOf(subOtra), subtareaDao.getSubtareasByActividad(otraActividad.id).first())
        assertEquals(
            listOf(subIndependiente),
            subtareaDao.getSubtareasByActividad(independiente.id).first()
        )
        assertNotNull(actividadDao.getActividadById(otraActividad.id))
        assertNotNull(actividadDao.getActividadById(independiente.id))
    }

    @Test
    fun eliminarCicloEnCascada_borraTambienLasSubtareasDeSusActividades() = runBlocking {
        val ciclo = nuevoCiclo("2026-I")
        val curso = nuevoCurso(ciclo.id, "Álgebra")
        val actividad = nuevaActividad("Informe", curso.id)
        val independiente = nuevaActividad("Trámite")
        nuevaSubtarea(actividad.id, "Primera")
        nuevaSubtarea(actividad.id, "Segunda")
        val subIndependiente = nuevaSubtarea(independiente.id, "Del trámite")

        // Resumen de ciclo: 1 curso, 1 actividad y 2 subtareas (la independiente no cuenta).
        val resumenCiclo = repositorio.obtenerResumenEliminacionCiclo(ciclo)
        assertEquals(1, resumenCiclo.cantidadCursos)
        assertEquals(1, resumenCiclo.cantidadActividades)
        assertEquals(2, resumenCiclo.cantidadSubtareas)

        // Resumen de curso: 1 actividad y 2 subtareas.
        val resumenCurso = repositorio.obtenerResumenEliminacionCurso(curso)
        assertEquals(1, resumenCurso.cantidadActividades)
        assertEquals(2, resumenCurso.cantidadSubtareas)

        repositorio.eliminarCiclo(ciclo)

        assertTrue(subtareaDao.getSubtareasByActividad(actividad.id).first().isEmpty())
        assertEquals(listOf(subIndependiente), subtareaDao.getSubtareasByActividad(independiente.id).first())
    }

    @Test
    fun lasClavesForaneasImpidenSubtareasHuerfanas() = runBlocking {
        val fallo = try {
            repositorio.insertSubtarea(
                Subtarea(
                    actividadId = 999L,
                    nombre = "Subtarea huérfana",
                    prioridad = PrioridadActividad.MEDIA
                )
            )
            null
        } catch (e: SQLiteConstraintException) {
            e
        }
        assertNotNull("Una subtarea sin actividad válida debe ser rechazada", fallo)
        assertTrue(subtareaDao.getSubtareasByActividad(999L).first().isEmpty())
    }

    @Test
    fun cambiarEstadoSubtarea_esIndependienteDelEstadoDeLaActividad() = runBlocking {
        val actividad = nuevaActividad("Informe", estado = EstadoActividad.PENDIENTE)
        val sub1 = nuevaSubtarea(actividad.id, "Primera")
        val sub2 = nuevaSubtarea(actividad.id, "Segunda")

        // Completar TODAS las subtareas no debe completar la actividad.
        subtareaDao.updateEstadoSubtarea(sub1.id, EstadoActividad.COMPLETADA)
        subtareaDao.updateEstadoSubtarea(sub2.id, EstadoActividad.COMPLETADA)

        val subtareas = subtareaDao.getSubtareasByActividad(actividad.id).first()
        assertTrue(subtareas.all { it.estado == EstadoActividad.COMPLETADA })
        assertEquals(EstadoActividad.PENDIENTE, actividadDao.getActividadById(actividad.id)?.estado)

        // Y marcar la actividad como completada no cambia el estado de una
        // subtarea pendiente (no hay propagación en ningún sentido).
        repositorio.updateActividad(actividad.copy(estado = EstadoActividad.COMPLETADA))
        val sub3 = nuevaSubtarea(actividad.id, "Tercera", EstadoActividad.PENDIENTE)
        assertEquals(
            EstadoActividad.PENDIENTE,
            subtareaDao.getSubtareaById(sub3.id)?.estado
        )
    }

    @Test
    fun listarSubtareasPorActividad_ordenaPorIdYSoloDevuelveLasSuyas() = runBlocking {
        val actividad = nuevaActividad("Informe")
        val otra = nuevaActividad("Examen")
        val primera = nuevaSubtarea(actividad.id, "Primera")
        val segunda = nuevaSubtarea(actividad.id, "Segunda")
        nuevaSubtarea(otra.id, "De la otra")

        val lista = subtareaDao.getSubtareasByActividad(actividad.id).first()

        assertEquals(listOf(primera.id, segunda.id), lista.map { it.id })
        assertEquals(listOf("Primera", "Segunda"), lista.map { it.nombre })
    }

    // -------------------------------------------------------------- Sesiones

    @Test
    fun guardarYLeerSesion_conservaFechasHoraEnumsYProgreso() = runBlocking {
        val actividad = nuevaActividad("Informe")
        val sesion = Sesion(
            actividadId = actividad.id,
            fechaHoraProgramada = LocalDateTime.of(2026, 12, 21, 9, 15),
            duracionPlanificadaMinutos = 45,
            estado = EstadoSesion.INCOMPLETA,
            horaInicioReal = LocalDateTime.of(2026, 12, 21, 9, 20, 30),
            horaFinEsperada = LocalDateTime.of(2026, 12, 21, 10, 5, 30),
            tiempoTrabajadoMinutos = 25,
            inicioTramoActual = LocalDateTime.of(2026, 12, 21, 9, 20, 30),
            progreso = 70
        )

        val id = sesionDao.insertSesion(sesion)

        assertEquals(sesion.copy(id = id), sesionDao.getSesionById(id))
    }

    @Test
    fun noGuardaSesionSinAsociacionONoConAmbas() = runBlocking {
        val actividad = nuevaActividad("Informe")
        val subtarea = nuevaSubtarea(actividad.id, "Primera")

        assertThrows(IllegalArgumentException::class.java) {
            runBlocking { repositorio.insertSesion(Sesion()) }
        }
        assertThrows(IllegalArgumentException::class.java) {
            runBlocking {
                repositorio.insertSesion(Sesion(actividadId = actividad.id, subtareaId = subtarea.id))
            }
        }
        assertTrue(sesionDao.getSesionesConHorario(0L).isEmpty())
    }

    @Test
    fun clavesForaneasRechazanSesionesConActividadOSubtareaInexistente() = runBlocking {
        val falloActividad = try {
            sesionDao.insertSesion(Sesion(actividadId = 999L))
            null
        } catch (e: SQLiteConstraintException) {
            e
        }
        assertNotNull("La FK de actividad debe rechazar una actividad inexistente", falloActividad)

        val falloSubtarea = try {
            sesionDao.insertSesion(Sesion(subtareaId = 999L))
            null
        } catch (e: SQLiteConstraintException) {
            e
        }
        assertNotNull("La FK de subtarea debe rechazar una subtarea inexistente", falloSubtarea)
    }

    @Test
    fun superposicionEnBaseReal_bloqueaCrearYEditarYPermiteSesionesContiguas() = runBlocking {
        val actividad = nuevaActividad("Informe")
        val inicio = LocalDateTime.of(2026, 12, 21, 10, 0)
        val primera = nuevaSesion(
            actividadId = actividad.id,
            fechaHoraProgramada = inicio,
            duracionPlanificadaMinutos = 60
        )

        // Solapada: bloqueada y no se inserta.
        assertThrows(SesionSuperpuestaException::class.java) {
            runBlocking {
                repositorio.insertSesion(
                    Sesion(
                        actividadId = actividad.id,
                        fechaHoraProgramada = inicio.plusMinutes(30),
                        duracionPlanificadaMinutos = 30
                    )
                )
            }
        }

        // Contigua (empieza justo al terminar): permitida.
        val contigua = nuevaSesion(
            actividadId = actividad.id,
            fechaHoraProgramada = inicio.plusMinutes(60),
            duracionPlanificadaMinutos = 30
        )

        // Editar la primera para solapar la contigua: bloqueado.
        assertThrows(SesionSuperpuestaException::class.java) {
            runBlocking {
                repositorio.updateSesion(primera.copy(duracionPlanificadaMinutos = 90))
            }
        }
        assertEquals(60, sesionDao.getSesionById(primera.id)?.duracionPlanificadaMinutos)

        // Editar la primera sin solapar a las demás (excluyéndose a sí misma): permitido.
        repositorio.updateSesion(primera.copy(duracionPlanificadaMinutos = 45))
        assertEquals(45, sesionDao.getSesionById(primera.id)?.duracionPlanificadaMinutos)

        // Las sesiones sin fecha o sin duración no participan en la superposición.
        nuevaSesion(actividadId = actividad.id)
        nuevaSesion(actividadId = actividad.id, fechaHoraProgramada = inicio.plusDays(1))
        nuevaSesion(actividadId = actividad.id, duracionPlanificadaMinutos = 30)
        // Solo primera y contigua tienen fecha Y duración.
        assertEquals(
            setOf(primera.id, contigua.id),
            sesionDao.getSesionesConHorario(0L).map { it.id }.toSet()
        )
    }

    @Test
    fun eliminarActividadOSubtarea_borraSusSesionesEnCascada() = runBlocking {
        val actividad = nuevaActividad("Informe")
        val otra = nuevaActividad("Examen")
        val sub1 = nuevaSubtarea(actividad.id, "Primera")
        val sub2 = nuevaSubtarea(actividad.id, "Segunda")
        val directa = nuevaSesion(actividadId = actividad.id)
        val deSub1 = nuevaSesion(subtareaId = sub1.id)
        nuevaSesion(subtareaId = sub2.id)
        val deOtra = nuevaSesion(actividadId = otra.id)

        val resumenActividad = repositorio.obtenerResumenEliminacionActividad(actividad)
        assertEquals(3, resumenActividad.cantidadSesiones)
        assertEquals(1, repositorio.obtenerResumenEliminacionSubtarea(sub1).cantidadSesiones)

        // Borrar la subtarea solo borra su sesión.
        repositorio.eliminarSubtarea(sub1)
        assertNull(sesionDao.getSesionById(deSub1.id))
        assertNotNull(sesionDao.getSesionById(directa.id))

        // Borrar la actividad borra directas y las de sus subtareas restantes.
        repositorio.eliminarActividad(actividad)
        assertNull(sesionDao.getSesionById(directa.id))
        assertTrue(sesionDao.observarSesionesDeActividad(actividad.id).first().isEmpty())
        assertEquals(listOf(deOtra), sesionDao.observarSesionesDeActividad(otra.id).first())
    }

    @Test
    fun eliminarCicloOCurso_incluyeSesionesEnResumenYLasBorraEnCascada() = runBlocking {
        val ciclo = nuevoCiclo("2026-I")
        val curso = nuevoCurso(ciclo.id, "Álgebra")
        val actividad = nuevaActividad("Informe", curso.id)
        val independiente = nuevaActividad("Trámite")
        val subtarea = nuevaSubtarea(actividad.id, "Primera")
        nuevaSesion(actividadId = actividad.id)
        nuevaSesion(subtareaId = subtarea.id)
        val deIndependiente = nuevaSesion(actividadId = independiente.id)

        assertEquals(2, repositorio.obtenerResumenEliminacionCurso(curso).cantidadSesiones)
        assertEquals(2, repositorio.obtenerResumenEliminacionCiclo(ciclo).cantidadSesiones)

        repositorio.eliminarCiclo(ciclo)

        assertTrue(sesionDao.observarSesionesDeActividad(actividad.id).first().isEmpty())
        assertEquals(listOf(deIndependiente), sesionDao.observarSesionesDeActividad(independiente.id).first())
    }

    @Test
    fun flujoDeEstadosManual_persisteTiemposYNoCompletaLaSubtareaNiLaActividad() = runBlocking {
        val actividad = nuevaActividad("Informe", estado = EstadoActividad.PENDIENTE)
        val subtarea = nuevaSubtarea(actividad.id, "Primera", EstadoActividad.PENDIENTE)
        val sesion = nuevaSesion(subtareaId = subtarea.id, duracionPlanificadaMinutos = 30)
        val inicio = LocalDateTime.of(2026, 12, 21, 10, 0)

        repositorio.iniciarSesion(sesion.id, inicio)
        var actual = sesionDao.getSesionById(sesion.id)!!
        assertEquals(EstadoSesion.EN_MARCHA, actual.estado)
        assertEquals(inicio, actual.horaInicioReal)
        assertEquals(inicio.plusMinutes(30), actual.horaFinEsperada)
        // Iniciar sí promueve la subtarea pendiente, pero no la actividad padre.
        assertEquals(EstadoActividad.EN_PROGRESO, subtareaDao.getSubtareaById(subtarea.id)?.estado)
        assertEquals(EstadoActividad.PENDIENTE, actividadDao.getActividadById(actividad.id)?.estado)

        repositorio.pausarSesion(sesion.id, progreso = 50, ahora = inicio.plusMinutes(20))
        actual = sesionDao.getSesionById(sesion.id)!!
        assertEquals(EstadoSesion.PAUSADA, actual.estado)
        assertEquals(20, actual.tiempoTrabajadoMinutos)
        assertEquals(50, actual.progreso)

        repositorio.reanudarSesion(sesion.id, inicio.plusMinutes(40))
        repositorio.finalizarSesion(sesion.id, inicio.plusMinutes(55))
        actual = sesionDao.getSesionById(sesion.id)!!
        assertEquals(EstadoSesion.FINALIZADA, actual.estado)
        assertEquals(35, actual.tiempoTrabajadoMinutos)
        // Tras reanudar y finalizar, el progreso real es 100 (no el 50 de la pausa).
        assertEquals(100, actual.progreso)
        assertEquals(inicio, actual.horaInicioReal)
        // Finalizar NO completa automáticamente subtarea ni actividad.
        assertEquals(EstadoActividad.EN_PROGRESO, subtareaDao.getSubtareaById(subtarea.id)?.estado)
        assertEquals(EstadoActividad.PENDIENTE, actividadDao.getActividadById(actividad.id)?.estado)
    }

    @Test
    fun listarSesiones_porActividadIncluyeSubtareasYOrdenaProgramadasPrimero() = runBlocking {
        val actividad = nuevaActividad("Informe")
        val otra = nuevaActividad("Examen")
        val sub1 = nuevaSubtarea(actividad.id, "Primera")
        val sub2 = nuevaSubtarea(actividad.id, "Segunda")

        val sinFecha = nuevaSesion(actividadId = actividad.id)
        val directa10 = nuevaSesion(
            actividadId = actividad.id,
            fechaHoraProgramada = LocalDateTime.of(2026, 12, 21, 10, 0),
            duracionPlanificadaMinutos = 30
        )
        val deSub1 = nuevaSesion(
            subtareaId = sub1.id,
            fechaHoraProgramada = LocalDateTime.of(2026, 12, 21, 9, 0),
            duracionPlanificadaMinutos = 30
        )
        val deSub2 = nuevaSesion(
            subtareaId = sub2.id,
            fechaHoraProgramada = LocalDateTime.of(2026, 12, 21, 11, 0),
            duracionPlanificadaMinutos = 30
        )
        nuevaSesion(actividadId = otra.id)

        val deActividad = sesionDao.observarSesionesDeActividad(actividad.id).first()
        assertEquals(listOf(deSub1.id, directa10.id, deSub2.id, sinFecha.id), deActividad.map { it.id })
        assertEquals(listOf(deSub1), sesionDao.observarSesionesDeSubtarea(sub1.id).first())
    }

    @Test
    fun eliminarSesionPendiente_noAfectaActividadNiSubtarea() = runBlocking {
        val actividad = nuevaActividad("Informe", estado = EstadoActividad.PENDIENTE)
        val subtarea = nuevaSubtarea(actividad.id, "Primera", EstadoActividad.PENDIENTE)
        val sesionActividad = nuevaSesion(actividadId = actividad.id)
        val sesionSubtarea = nuevaSesion(subtareaId = subtarea.id)
        val restante = nuevaSesion(actividadId = actividad.id)

        repositorio.eliminarSesion(sesionActividad)
        repositorio.eliminarSesion(sesionSubtarea)

        assertNull(sesionDao.getSesionById(sesionActividad.id))
        assertNull(sesionDao.getSesionById(sesionSubtarea.id))
        assertEquals(listOf(restante), sesionDao.observarSesionesDeActividad(actividad.id).first())
        assertEquals(actividadDao.getActividadById(actividad.id), actividad)
        assertEquals(subtareaDao.getSubtareaById(subtarea.id), subtarea)
    }

    @Test
    fun consultasDeCalendario_filtranRangosYResuelvenContextoDeSesion() = runBlocking {
        val ciclo = nuevoCiclo("2026-II")
        val curso = nuevoCurso(ciclo.id, "Álgebra")
        val informe = nuevaActividad("Informe", curso.id) // sin fecha límite
        val subtarea = nuevaSubtarea(informe.id, "Primera")
        val ensayo = nuevaActividad("Ensayo", curso.id, LocalDate.of(2026, 12, 23))
        val hecha = nuevaActividad(
            "Hecha",
            fechaLimite = LocalDate.of(2026, 12, 22),
            estado = EstadoActividad.COMPLETADA
        )
        val vieja = nuevaActividad("Vieja", fechaLimite = LocalDate.of(2026, 12, 20))
        nuevaActividad(
            "Vieja hecha",
            fechaLimite = LocalDate.of(2026, 12, 19),
            estado = EstadoActividad.COMPLETADA
        )
        nuevaActividad("Futura", fechaLimite = LocalDate.of(2026, 12, 29))
        val sinFecha = nuevaActividad("Sin fecha")

        val directa = nuevaSesion(
            actividadId = informe.id,
            fechaHoraProgramada = LocalDateTime.of(2026, 12, 21, 10, 0),
            duracionPlanificadaMinutos = 60
        )
        val deSubtarea = nuevaSesion(
            subtareaId = subtarea.id,
            fechaHoraProgramada = LocalDateTime.of(2026, 12, 27, 23, 0),
            duracionPlanificadaMinutos = 30
        )
        // Bordes fuera del rango semiabierto [lunes 00:00, lunes siguiente 00:00).
        nuevaSesion(
            actividadId = informe.id,
            fechaHoraProgramada = LocalDateTime.of(2026, 12, 20, 23, 59)
        )
        nuevaSesion(
            actividadId = informe.id,
            fechaHoraProgramada = LocalDateTime.of(2026, 12, 28, 0, 0)
        )
        val sinProgramar = nuevaSesion(actividadId = sinFecha.id)

        val sesionesSemana = repositorio.observarSesionesProgramadasEnRango(
            LocalDateTime.of(2026, 12, 21, 0, 0),
            LocalDateTime.of(2026, 12, 28, 0, 0)
        ).first()
        assertEquals(listOf(directa.id, deSubtarea.id), sesionesSemana.map { it.sesion.id })
        assertEquals(informe.id, sesionesSemana[0].actividadIdPadre)
        assertEquals("Informe", sesionesSemana[0].nombreActividad)
        assertNull(sesionesSemana[0].nombreSubtarea)
        assertEquals(informe.id, sesionesSemana[1].actividadIdPadre)
        assertEquals("Primera", sesionesSemana[1].nombreSubtarea)
        assertEquals("Subtarea: Primera", sesionesSemana[1].titulo)

        val sinProgramarLista = repositorio.observarSesionesSinProgramar().first()
        assertEquals(listOf(sinProgramar.id), sinProgramarLista.map { it.sesion.id })
        assertEquals("Sin fecha", sinProgramarLista.single().nombreActividad)

        val actividadesSemana = repositorio.observarActividadesConFechaLimiteEnRango(
            LocalDate.of(2026, 12, 21),
            LocalDate.of(2026, 12, 27)
        ).first()
        assertEquals(listOf(hecha.id, ensayo.id), actividadesSemana.map { it.actividad.id })
        assertEquals(
            "Álgebra",
            actividadesSemana.first { it.actividad.id == ensayo.id }.nombreCurso
        )
        assertNull(actividadesSemana.first { it.actividad.id == hecha.id }.nombreCurso)

        val vencidas = repositorio.observarActividadesVencidas(LocalDate.of(2026, 12, 23)).first()
        assertEquals(listOf(vieja.id), vencidas.map { it.actividad.id })
    }

    // ----------------------------------------------------------- Disponibilidad

    private fun contarFilas(tabla: String): Int =
        db.openHelper.readableDatabase.query("SELECT COUNT(*) FROM $tabla").use { cursor ->
            cursor.moveToFirst()
            cursor.getInt(0)
        }

    @Test
    fun disponibilidadHabitual_siembraSieteDiasYGuardaFranjasOrdenadas() = runBlocking {
        repositorio.asegurarDisponibilidadHabitual()
        repositorio.asegurarDisponibilidadHabitual() // idempotente

        val inicial = repositorio.getDisponibilidadHabitualCompleta()
        assertEquals(7, inicial.size)
        assertEquals(DiaSemana.entries, inicial.map { it.disponibilidad.diaSemana })
        assertTrue(inicial.all { !it.disponibilidad.noDisponible && it.intervalos.isEmpty() })

        repositorio.guardarDiaHabitual(
            diaSemana = DiaSemana.MIERCOLES,
            noDisponible = false,
            intervalos = listOf(
                RangoHorario(LocalTime.of(14, 0), LocalTime.of(16, 0)),
                RangoHorario(LocalTime.of(8, 0), LocalTime.of(10, 0))
            )
        )

        val miercoles = repositorio.observarDisponibilidadHabitual().first()
            .first { it.disponibilidad.diaSemana == DiaSemana.MIERCOLES }
        assertFalse(miercoles.disponibilidad.noDisponible)
        assertEquals(
            listOf(
                LocalTime.of(8, 0) to LocalTime.of(10, 0),
                LocalTime.of(14, 0) to LocalTime.of(16, 0)
            ),
            miercoles.intervalos.map { it.horaInicio to it.horaFin }
        )

        // Marcar no disponible elimina sus intervalos activos.
        repositorio.guardarDiaHabitual(
            diaSemana = DiaSemana.MIERCOLES,
            noDisponible = true,
            intervalos = listOf(RangoHorario(LocalTime.of(8, 0), LocalTime.of(10, 0)))
        )
        val noDisponible = repositorio.getDisponibilidadHabitualCompleta()
            .first { it.disponibilidad.diaSemana == DiaSemana.MIERCOLES }
        assertTrue(noDisponible.disponibilidad.noDisponible)
        assertTrue(noDisponible.intervalos.isEmpty())
        assertEquals(0, contarFilas("intervalos_habituales"))
    }

    @Test
    fun disponibilidadExcepciones_upsertPorFechaUnicaYEliminacionEnCascada() = runBlocking {
        val fecha = LocalDate.of(2026, 12, 23)
        repositorio.guardarExcepcion(
            fecha = fecha,
            noDisponible = false,
            intervalos = listOf(RangoHorario(LocalTime.of(8, 0), LocalTime.of(10, 0)))
        )
        // Misma fecha: actualiza, no duplica.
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

        // El índice único de fecha lo impone también SQLite.
        assertThrows(SQLiteConstraintException::class.java) {
            runBlocking {
                disponibilidadExcepcionDao.insertarExcepcion(
                    DisponibilidadExcepcion(fecha = fecha, noDisponible = true)
                )
            }
        }

        // Borrar la excepción elimina sus intervalos por FK ON DELETE CASCADE.
        assertEquals(1, contarFilas("intervalos_excepcion"))
        repositorio.eliminarExcepcion(excepciones.single().excepcion.id)
        assertTrue(repositorio.getExcepcionesDisponibilidadCompletas().isEmpty())
        assertEquals(0, contarFilas("intervalos_excepcion"))
    }

    @Test
    fun disponibilidadHabitual_eliminarFilaPadreBorraIntervalosEnCascada() = runBlocking {
        repositorio.guardarDiaHabitual(
            diaSemana = DiaSemana.LUNES,
            noDisponible = false,
            intervalos = listOf(RangoHorario(LocalTime.of(8, 0), LocalTime.of(10, 0)))
        )
        assertEquals(1, contarFilas("intervalos_habituales"))
        val id = repositorio.getDisponibilidadHabitualCompleta()
            .first { it.disponibilidad.diaSemana == DiaSemana.LUNES }
            .disponibilidad.id

        db.openHelper.writableDatabase.execSQL(
            "DELETE FROM disponibilidad_habitual WHERE id = $id"
        )

        assertEquals(0, contarFilas("intervalos_habituales"))
        assertTrue(
            repositorio.getDisponibilidadHabitualCompleta()
                .none { it.disponibilidad.diaSemana == DiaSemana.LUNES }
        )
    }

    @Test
    fun disponibilidad_consultaSesionesPorDiaSemanaYFechaEnSqlite() = runBlocking {
        val actividad = nuevaActividad("Informe")
        val miercoles = nuevaSesion(
            actividadId = actividad.id,
            fechaHoraProgramada = LocalDateTime.of(2026, 12, 23, 9, 0)
        )
        val lunes = nuevaSesion(
            actividadId = actividad.id,
            fechaHoraProgramada = LocalDateTime.of(2026, 12, 21, 18, 30)
        )
        nuevaSesion(actividadId = actividad.id) // sin programar

        val delMiercoles = repositorio.getSesionesProgramadasEnDiaSemana(DiaSemana.MIERCOLES)
        assertEquals(listOf(miercoles.id), delMiercoles.map { it.sesion.id })
        assertEquals("Informe", delMiercoles.single().titulo)

        val delLunes = repositorio.getSesionesProgramadasEnFecha(LocalDate.of(2026, 12, 21))
        assertEquals(listOf(lunes.id), delLunes.map { it.sesion.id })

        assertTrue(repositorio.getSesionesProgramadasEnDiaSemana(DiaSemana.DOMINGO).isEmpty())
        assertTrue(repositorio.getSesionesProgramadasEnFecha(LocalDate.of(2026, 12, 22)).isEmpty())
    }

    // -------------------------------------------------------- Bloques de clase

    @Test
    fun bloquesDeClase_crudOrdenSolapeContextoYCascadaEnSqlite() = runBlocking {
        val ciclo = nuevoCiclo("2026-I")
        val algebra = nuevoCurso(ciclo.id, "Álgebra")
        val fisica = nuevoCurso(ciclo.id, "Física")

        val lunesAlgebra = repositorio.insertBloque(
            BloqueDeClase(
                cursoId = algebra.id,
                diaSemana = DiaSemana.LUNES,
                horaInicio = LocalTime.of(8, 0),
                horaFin = LocalTime.of(10, 0),
                modalidad = ModalidadBloque.PRESENCIAL
            )
        )
        val lunesFisica = repositorio.insertBloque(
            BloqueDeClase(
                cursoId = fisica.id,
                diaSemana = DiaSemana.LUNES,
                horaInicio = LocalTime.of(9, 0),
                horaFin = LocalTime.of(11, 0),
                modalidad = ModalidadBloque.VIRTUAL
            )
        )
        val martesAlgebra = repositorio.insertBloque(
            BloqueDeClase(
                cursoId = algebra.id,
                diaSemana = DiaSemana.MARTES,
                horaInicio = LocalTime.of(8, 0),
                horaFin = LocalTime.of(9, 0)
            )
        )

        // Listado por curso ordenado por día y hora.
        assertEquals(
            listOf(lunesAlgebra, martesAlgebra),
            repositorio.getBloquesDeCurso(algebra.id).map { it.id }
        )

        // Consulta SQL de solapes: mismo día, intervalo semiabierto y exclusión del propio bloque.
        val solapados = bloqueDeClaseDao.getBloquesSolapadosEnHorario(
            diaSemana = DiaSemana.LUNES,
            horaInicio = LocalTime.of(9, 0),
            horaFin = LocalTime.of(10, 0),
            excluirBloqueId = lunesAlgebra
        )
        assertEquals(listOf(lunesFisica), solapados.map { it.bloque.id })
        // Contiguo (empieza justo al terminar el bloque de Física a las 11:00) no es solape.
        assertTrue(
            bloqueDeClaseDao.getBloquesSolapadosEnHorario(
                diaSemana = DiaSemana.LUNES,
                horaInicio = LocalTime.of(11, 0),
                horaFin = LocalTime.of(12, 0),
                excluirBloqueId = -1L
            ).isEmpty()
        )

        // Contexto (nombre de curso + vigencia) y filtro por rango de fechas.
        val enRango = repositorio.observarBloquesCalendarioEnRango(
            LocalDate.of(2026, 3, 1),
            LocalDate.of(2026, 3, 31)
        ).first()
        assertEquals(3, enRango.size)
        assertEquals("Álgebra", enRango.first { it.bloque.id == lunesAlgebra }.nombreCurso)
        assertEquals(LocalDate.of(2026, 3, 1), enRango.first().fechaInicioCiclo)
        assertTrue(
            repositorio.observarBloquesCalendarioEnRango(
                LocalDate.of(2026, 8, 1),
                LocalDate.of(2026, 8, 31)
            ).first().isEmpty()
        )

        // Editar conserva el id y actualiza la modalidad.
        val editado = repositorio.getBloqueById(lunesAlgebra)!!.copy(modalidad = null)
        repositorio.updateBloque(editado)
        assertNull(repositorio.getBloqueById(lunesAlgebra)?.modalidad)

        // FK: un bloque con curso inexistente se rechaza.
        assertThrows(SQLiteConstraintException::class.java) {
            runBlocking {
                repositorio.insertBloque(
                    BloqueDeClase(
                        cursoId = 999L,
                        diaSemana = DiaSemana.LUNES,
                        horaInicio = LocalTime.of(8, 0),
                        horaFin = LocalTime.of(9, 0)
                    )
                )
            }
        }

        // Borrar el curso elimina sus bloques en cascada y conserva los del otro.
        repositorio.eliminarCurso(algebra)
        assertNull(repositorio.getBloqueById(lunesAlgebra))
        assertNull(repositorio.getBloqueById(martesAlgebra))
        assertEquals(lunesFisica, repositorio.getBloqueById(lunesFisica)?.id)

        // Borrar el ciclo restante también elimina sus bloques en cascada.
        repositorio.eliminarCiclo(ciclo)
        assertNull(repositorio.getBloqueById(lunesFisica))
        assertTrue(repositorio.getBloquesCalendario().isEmpty())
    }
}
