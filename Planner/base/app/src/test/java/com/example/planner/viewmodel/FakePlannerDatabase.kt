package com.example.planner.viewmodel

import com.example.planner.data.dao.ActividadDao
import com.example.planner.data.dao.BloqueDeClaseDao
import com.example.planner.data.dao.CicloDao
import com.example.planner.data.dao.CursoDao
import com.example.planner.data.dao.DisponibilidadExcepcionDao
import com.example.planner.data.dao.DisponibilidadHabitualDao
import com.example.planner.data.dao.SesionDao
import com.example.planner.data.dao.SubtareaDao
import com.example.planner.data.model.Actividad
import com.example.planner.data.model.ActividadConCurso
import com.example.planner.data.model.BloqueDeClase
import com.example.planner.data.model.BloqueDeClaseCalendario
import com.example.planner.data.model.CicloAcademico
import com.example.planner.data.model.Curso
import com.example.planner.data.model.CursoConCiclo
import com.example.planner.data.model.DiaSemana
import com.example.planner.data.model.DisponibilidadExcepcion
import com.example.planner.data.model.DisponibilidadExcepcionConIntervalos
import com.example.planner.data.model.DisponibilidadHabitual
import com.example.planner.data.model.DisponibilidadHabitualConIntervalos
import com.example.planner.data.model.EstadoActividad
import com.example.planner.data.model.EstadoSesion
import com.example.planner.data.model.IntervaloExcepcion
import com.example.planner.data.model.IntervaloHabitual
import com.example.planner.data.model.ModalidadBloque
import com.example.planner.data.model.PrioridadActividad
import com.example.planner.data.model.Sesion
import com.example.planner.data.model.SesionCalendario
import com.example.planner.data.model.Subtarea
import com.example.planner.data.model.TipoActividad
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.update
import java.time.DayOfWeek
import java.time.LocalDate
import java.time.LocalDateTime
import java.time.LocalTime

/**
 * Base de datos falsa EN MEMORIA para probar ViewModels + repositorio en la JVM
 * sin Android ni Room.
 *
 * Los DAOs falsos implementan las mismas interfaces que Room genera. El borrado
 * en cascada se simula aquí igual que lo haría SQLite (solo hijos con FK no
 * nula; al borrar una actividad se borran sus subtareas), para poder comprobar
 * las reglas de eliminación en las pruebas de ViewModel. La verificación con
 * SQLite real está en los tests instrumentados (PlannerDatabaseTest).
 */
class FakePlannerDatabase {
    val ciclos = MutableStateFlow<List<CicloAcademico>>(emptyList())
    val cursos = MutableStateFlow<List<Curso>>(emptyList())
    val actividades = MutableStateFlow<List<Actividad>>(emptyList())
    val subtareas = MutableStateFlow<List<Subtarea>>(emptyList())
    val sesiones = MutableStateFlow<List<Sesion>>(emptyList())
    val disponibilidadHabitual = MutableStateFlow<List<DisponibilidadHabitual>>(emptyList())
    val intervalosHabituales = MutableStateFlow<List<IntervaloHabitual>>(emptyList())
    val disponibilidadExcepciones = MutableStateFlow<List<DisponibilidadExcepcion>>(emptyList())
    val intervalosExcepcion = MutableStateFlow<List<IntervaloExcepcion>>(emptyList())
    val bloquesDeClase = MutableStateFlow<List<BloqueDeClase>>(emptyList())

    private var siguienteCicloId = 1L
    private var siguienteCursoId = 1L
    private var siguienteActividadId = 1L
    private var siguienteSubtareaId = 1L
    private var siguienteSesionId = 1L
    private var siguienteDisponibilidadHabitualId = 1L
    private var siguienteIntervaloHabitualId = 1L
    private var siguienteExcepcionId = 1L
    private var siguienteIntervaloExcepcionId = 1L
    private var siguienteBloqueId = 1L

    fun sembrarCiclo(
        nombre: String,
        inicio: java.time.LocalDate = java.time.LocalDate.of(2026, 3, 1),
        fin: java.time.LocalDate = java.time.LocalDate.of(2026, 7, 15)
    ): CicloAcademico {
        val ciclo = CicloAcademico(nombre = nombre, fechaInicio = inicio, fechaFin = fin)
        return ciclo.copy(id = insertCiclo(ciclo))
    }

    fun sembrarCurso(cicloId: Long, nombre: String): Curso {
        val curso = Curso(cicloId = cicloId, nombre = nombre)
        return curso.copy(id = insertCurso(curso))
    }

    fun sembrarActividad(
        nombre: String,
        cursoId: Long? = null,
        estado: EstadoActividad = EstadoActividad.PENDIENTE,
        prioridad: PrioridadActividad = PrioridadActividad.MEDIA,
        fechaLimite: LocalDate? = null,
        horaLimite: LocalTime? = null,
        progreso: Int = 0
    ): Actividad {
        val actividad = Actividad(
            nombre = nombre,
            tipo = TipoActividad.TAREA,
            cursoId = cursoId,
            fechaLimite = fechaLimite,
            horaLimite = horaLimite,
            prioridad = prioridad,
            estado = estado,
            progreso = progreso
        )
        return actividad.copy(id = insertActividad(actividad))
    }

    fun sembrarSubtarea(
        actividadId: Long,
        nombre: String,
        estado: EstadoActividad = EstadoActividad.PENDIENTE,
        prioridad: PrioridadActividad = PrioridadActividad.MEDIA,
        progreso: Int = 0,
        pesoPorcentual: Int? = null
    ): Subtarea {
        val subtarea = Subtarea(
            actividadId = actividadId,
            nombre = nombre,
            estado = estado,
            prioridad = prioridad,
            progreso = progreso,
            pesoPorcentual = pesoPorcentual
        )
        return subtarea.copy(id = insertSubtarea(subtarea))
    }

    fun sembrarSesion(
        actividadId: Long? = null,
        subtareaId: Long? = null,
        fechaHoraProgramada: LocalDateTime? = null,
        duracionPlanificadaMinutos: Int? = null,
        estado: EstadoSesion = EstadoSesion.PENDIENTE,
        progreso: Int = 0,
        pesoPorcentual: Int? = null,
        avisoFinalizacionEn: LocalDateTime? = null
    ): Sesion {
        val sesion = Sesion(
            actividadId = actividadId,
            subtareaId = subtareaId,
            fechaHoraProgramada = fechaHoraProgramada,
            duracionPlanificadaMinutos = duracionPlanificadaMinutos,
            estado = estado,
            progreso = progreso,
            pesoPorcentual = pesoPorcentual,
            avisoFinalizacionEn = avisoFinalizacionEn
        )
        return sesion.copy(id = insertSesion(sesion))
    }

    fun sembrarBloque(
        cursoId: Long,
        diaSemana: DiaSemana,
        horaInicio: LocalTime,
        horaFin: LocalTime,
        modalidad: ModalidadBloque? = null
    ): BloqueDeClase {
        val bloque = BloqueDeClase(
            cursoId = cursoId,
            diaSemana = diaSemana,
            horaInicio = horaInicio,
            horaFin = horaFin,
            modalidad = modalidad
        )
        return bloque.copy(id = insertBloque(bloque))
    }

    fun insertBloque(bloque: BloqueDeClase): Long {
        val id = siguienteBloqueId++
        bloquesDeClase.update { it + bloque.copy(id = id) }
        return id
    }

    fun updateBloque(bloque: BloqueDeClase) {
        bloquesDeClase.update { lista -> lista.map { if (it.id == bloque.id) bloque else it } }
    }

    fun deleteBloque(id: Long) {
        bloquesDeClase.update { lista -> lista.filterNot { it.id == id } }
    }

    fun bloquesConContexto(): List<BloqueDeClaseCalendario> =
        bloquesDeClase.value.mapNotNull { bloque ->
            val curso = cursos.value.firstOrNull { it.id == bloque.cursoId } ?: return@mapNotNull null
            val ciclo = ciclos.value.firstOrNull { it.id == curso.cicloId } ?: return@mapNotNull null
            BloqueDeClaseCalendario(
                bloque = bloque,
                nombreCurso = curso.nombre,
                fechaInicioCiclo = ciclo.fechaInicio,
                fechaFinCiclo = ciclo.fechaFin
            )
        }.sortedWith(
            compareBy<BloqueDeClaseCalendario> { it.bloque.diaSemana.ordinal }
                .thenBy { it.bloque.horaInicio }
                .thenBy { it.bloque.id }
        )

    fun insertCiclo(ciclo: CicloAcademico): Long {
        val id = siguienteCicloId++
        ciclos.update { it + ciclo.copy(id = id) }
        return id
    }

    fun updateCiclo(ciclo: CicloAcademico) {
        ciclos.update { lista -> lista.map { if (it.id == ciclo.id) ciclo else it } }
    }

    fun deleteCiclo(id: Long) {
        val cursosDelCiclo = cursos.value.filter { it.cicloId == id }.map { it.id }.toSet()
        val actividadesEliminadas = actividades.value
            .filter { it.cursoId != null && it.cursoId in cursosDelCiclo }
            .map { it.id }
            .toSet()
        val subtareasEliminadas = subtareas.value
            .filter { it.actividadId in actividadesEliminadas }
            .map { it.id }
            .toSet()
        // Las subtareas y sesiones dependen de las actividades: se borran en
        // cascada. Las actividades independientes (cursoId == null), sus
        // subtareas y sus sesiones quedan.
        borrarSesionesDe(actividadesEliminadas, subtareasEliminadas)
        subtareas.update { lista -> lista.filterNot { it.actividadId in actividadesEliminadas } }
        actividades.update { lista -> lista.filterNot { it.cursoId != null && it.cursoId in cursosDelCiclo } }
        bloquesDeClase.update { lista -> lista.filterNot { it.cursoId in cursosDelCiclo } }
        cursos.update { lista -> lista.filterNot { it.cicloId == id } }
        ciclos.update { lista -> lista.filterNot { it.id == id } }
    }

    fun insertCurso(curso: Curso): Long {
        val id = siguienteCursoId++
        cursos.update { it + curso.copy(id = id) }
        return id
    }

    fun updateCurso(curso: Curso) {
        cursos.update { lista -> lista.map { if (it.id == curso.id) curso else it } }
    }

    fun deleteCurso(id: Long) {
        val actividadesEliminadas = actividades.value
            .filter { it.cursoId == id }
            .map { it.id }
            .toSet()
        val subtareasEliminadas = subtareas.value
            .filter { it.actividadId in actividadesEliminadas }
            .map { it.id }
            .toSet()
        borrarSesionesDe(actividadesEliminadas, subtareasEliminadas)
        subtareas.update { lista -> lista.filterNot { it.actividadId in actividadesEliminadas } }
        actividades.update { lista -> lista.filterNot { it.cursoId == id } }
        bloquesDeClase.update { lista -> lista.filterNot { it.cursoId == id } }
        cursos.update { lista -> lista.filterNot { it.id == id } }
    }

    fun insertActividad(actividad: Actividad): Long {
        val id = siguienteActividadId++
        actividades.update { it + actividad.copy(id = id) }
        return id
    }

    fun updateActividad(actividad: Actividad) {
        actividades.update { lista -> lista.map { if (it.id == actividad.id) actividad else it } }
    }

    fun deleteActividad(id: Long) {
        // Cascada: subtareas y sesiones (directas o de sus subtareas) se eliminan.
        val subtareasEliminadas = subtareas.value
            .filter { it.actividadId == id }
            .map { it.id }
            .toSet()
        borrarSesionesDe(setOf(id), subtareasEliminadas)
        subtareas.update { lista -> lista.filterNot { it.actividadId == id } }
        actividades.update { lista -> lista.filterNot { it.id == id } }
    }

    fun insertSubtarea(subtarea: Subtarea): Long {
        val id = siguienteSubtareaId++
        subtareas.update { it + subtarea.copy(id = id) }
        return id
    }

    fun updateSubtarea(subtarea: Subtarea) {
        subtareas.update { lista -> lista.map { if (it.id == subtarea.id) subtarea else it } }
    }

    fun cambiarEstadoSubtarea(id: Long, estado: EstadoActividad) {
        subtareas.update { lista ->
            lista.map { if (it.id == id) it.copy(estado = estado) else it }
        }
    }

    fun deleteSubtarea(id: Long) {
        // Cascada: las sesiones de la subtarea se eliminan con ella.
        borrarSesionesDe(emptySet(), setOf(id))
        subtareas.update { lista -> lista.filterNot { it.id == id } }
    }

    fun insertSesion(sesion: Sesion): Long {
        val id = siguienteSesionId++
        sesiones.update { it + sesion.copy(id = id) }
        return id
    }

    fun updateSesion(sesion: Sesion) {
        sesiones.update { lista -> lista.map { if (it.id == sesion.id) sesion else it } }
    }

    fun deleteSesion(id: Long) {
        sesiones.update { lista -> lista.filterNot { it.id == id } }
    }

    fun marcarActividadEnProgresoSiPendiente(id: Long) {
        actividades.update { lista ->
            lista.map {
                if (it.id == id && it.estado == EstadoActividad.PENDIENTE) {
                    it.copy(estado = EstadoActividad.EN_PROGRESO)
                } else {
                    it
                }
            }
        }
    }

    fun marcarSubtareaEnProgresoSiPendiente(id: Long) {
        subtareas.update { lista ->
            lista.map {
                if (it.id == id && it.estado == EstadoActividad.PENDIENTE) {
                    it.copy(estado = EstadoActividad.EN_PROGRESO)
                } else {
                    it
                }
            }
        }
    }

    fun getSesionesConHorario(excluirId: Long): List<Sesion> =
        sesiones.value.filter {
            it.id != excluirId &&
                it.fechaHoraProgramada != null &&
                it.duracionPlanificadaMinutos != null
        }

    fun contarSesionesDeActividad(actividadId: Long): Int {
        val subtareasIds = subtareas.value
            .filter { it.actividadId == actividadId }
            .map { it.id }
            .toSet()
        return sesiones.value.count {
            it.actividadId == actividadId ||
                (it.subtareaId != null && it.subtareaId in subtareasIds)
        }
    }

    fun contarSesionesDeSubtarea(subtareaId: Long): Int =
        sesiones.value.count { it.subtareaId == subtareaId }

    fun contarSesionesDeCurso(cursoId: Long): Int {
        val actividadesIds = actividades.value
            .filter { it.cursoId == cursoId }
            .map { it.id }
            .toSet()
        val subtareasIds = subtareas.value
            .filter { it.actividadId in actividadesIds }
            .map { it.id }
            .toSet()
        return sesiones.value.count {
            (it.actividadId != null && it.actividadId in actividadesIds) ||
                (it.subtareaId != null && it.subtareaId in subtareasIds)
        }
    }

    fun contarSesionesDeCiclo(cicloId: Long): Int {
        val cursosIds = cursos.value.filter { it.cicloId == cicloId }.map { it.id }.toSet()
        val actividadesIds = actividades.value
            .filter { it.cursoId != null && it.cursoId in cursosIds }
            .map { it.id }
            .toSet()
        val subtareasIds = subtareas.value
            .filter { it.actividadId in actividadesIds }
            .map { it.id }
            .toSet()
        return sesiones.value.count {
            (it.actividadId != null && it.actividadId in actividadesIds) ||
                (it.subtareaId != null && it.subtareaId in subtareasIds)
        }
    }

    // ------------------------------------------------ Disponibilidad (fakes)

    fun insertarHabitualSiFalta(disponibilidad: DisponibilidadHabitual): Long {
        if (disponibilidadHabitual.value.any { it.diaSemana == disponibilidad.diaSemana }) return -1L
        val id = siguienteDisponibilidadHabitualId++
        disponibilidadHabitual.update { it + disponibilidad.copy(id = id) }
        return id
    }

    fun actualizarNoDisponibleHabitual(id: Long, noDisponible: Boolean) {
        disponibilidadHabitual.update { lista ->
            lista.map { if (it.id == id) it.copy(noDisponible = noDisponible) else it }
        }
    }

    fun insertarIntervaloHabitual(intervalo: IntervaloHabitual): Long {
        val id = siguienteIntervaloHabitualId++
        intervalosHabituales.update { it + intervalo.copy(id = id) }
        return id
    }

    fun actualizarIntervaloHabitual(id: Long, horaInicio: LocalTime, horaFin: LocalTime) {
        intervalosHabituales.update { lista ->
            lista.map {
                if (it.id == id) it.copy(horaInicio = horaInicio, horaFin = horaFin) else it
            }
        }
    }

    fun eliminarIntervaloHabitual(id: Long) {
        intervalosHabituales.update { lista -> lista.filterNot { it.id == id } }
    }

    fun eliminarIntervalosDeDia(disponibilidadHabitualId: Long) {
        intervalosHabituales.update { lista ->
            lista.filterNot { it.disponibilidadHabitualId == disponibilidadHabitualId }
        }
    }

    fun getExcepcionPorFecha(fecha: LocalDate): DisponibilidadExcepcion? =
        disponibilidadExcepciones.value.firstOrNull { it.fecha == fecha }

    fun getExcepcionPorId(id: Long): DisponibilidadExcepcion? =
        disponibilidadExcepciones.value.firstOrNull { it.id == id }

    fun insertarExcepcion(excepcion: DisponibilidadExcepcion): Long {
        require(disponibilidadExcepciones.value.none { it.fecha == excepcion.fecha }) {
            "Ya existe una excepción para la fecha ${excepcion.fecha}"
        }
        val id = siguienteExcepcionId++
        disponibilidadExcepciones.update { it + excepcion.copy(id = id) }
        return id
    }

    fun actualizarNoDisponibleExcepcion(id: Long, noDisponible: Boolean) {
        disponibilidadExcepciones.update { lista ->
            lista.map { if (it.id == id) it.copy(noDisponible = noDisponible) else it }
        }
    }

    fun actualizarExcepcion(id: Long, fecha: LocalDate, noDisponible: Boolean) {
        require(disponibilidadExcepciones.value.none { it.fecha == fecha && it.id != id }) {
            "Ya existe una excepción para la fecha $fecha"
        }
        disponibilidadExcepciones.update { lista ->
            lista.map { if (it.id == id) it.copy(fecha = fecha, noDisponible = noDisponible) else it }
        }
    }

    fun eliminarExcepcionPorId(id: Long) {
        // Cascada simulada: sus intervalos se eliminan con ella.
        intervalosExcepcion.update { lista -> lista.filterNot { it.disponibilidadExcepcionId == id } }
        disponibilidadExcepciones.update { lista -> lista.filterNot { it.id == id } }
    }

    fun insertarIntervaloExcepcion(intervalo: IntervaloExcepcion): Long {
        val id = siguienteIntervaloExcepcionId++
        intervalosExcepcion.update { it + intervalo.copy(id = id) }
        return id
    }

    fun actualizarIntervaloExcepcion(id: Long, horaInicio: LocalTime, horaFin: LocalTime) {
        intervalosExcepcion.update { lista ->
            lista.map {
                if (it.id == id) it.copy(horaInicio = horaInicio, horaFin = horaFin) else it
            }
        }
    }

    fun eliminarIntervaloExcepcion(id: Long) {
        intervalosExcepcion.update { lista -> lista.filterNot { it.id == id } }
    }

    fun eliminarIntervalosDeExcepcion(disponibilidadExcepcionId: Long) {
        intervalosExcepcion.update { lista ->
            lista.filterNot { it.disponibilidadExcepcionId == disponibilidadExcepcionId }
        }
    }

    private fun borrarSesionesDe(actividadesIds: Set<Long>, subtareasIds: Set<Long>) {
        sesiones.update { lista ->
            lista.filterNot { sesion ->
                val act = sesion.actividadId
                val sub = sesion.subtareaId
                (act != null && act in actividadesIds) || (sub != null && sub in subtareasIds)
            }
        }
    }
}

class FakeCicloDao(private val db: FakePlannerDatabase) : CicloDao {
    override fun getAllCiclos(): Flow<List<CicloAcademico>> = db.ciclos
    override suspend fun getCicloById(id: Long): CicloAcademico? = db.ciclos.value.firstOrNull { it.id == id }
    override suspend fun insertCiclo(ciclo: CicloAcademico): Long = db.insertCiclo(ciclo)
    override suspend fun updateCiclo(ciclo: CicloAcademico) = db.updateCiclo(ciclo)
    override suspend fun deleteCiclo(ciclo: CicloAcademico) = db.deleteCiclo(ciclo.id)
    override suspend fun countCursosInCiclo(cicloId: Long): Int = db.cursos.value.count { it.cicloId == cicloId }

    override suspend fun countActividadesInCiclo(cicloId: Long): Int {
        val cursosDelCiclo = db.cursos.value.filter { it.cicloId == cicloId }.map { it.id }.toSet()
        return db.actividades.value.count { it.cursoId != null && it.cursoId in cursosDelCiclo }
    }
}

class FakeCursoDao(private val db: FakePlannerDatabase) : CursoDao {
    override fun getCursosByCiclo(cicloId: Long): Flow<List<Curso>> =
        db.cursos.map { lista -> lista.filter { it.cicloId == cicloId }.sortedBy { it.nombre.lowercase() } }

    override fun getAllCursosConCiclo(): Flow<List<CursoConCiclo>> = db.cursos.map { lista ->
        lista.mapNotNull { curso ->
            db.ciclos.value.firstOrNull { it.id == curso.cicloId }?.let { ciclo ->
                CursoConCiclo(curso = curso, nombreCiclo = ciclo.nombre)
            }
        }
    }

    override suspend fun getCursoById(id: Long): Curso? = db.cursos.value.firstOrNull { it.id == id }
    override suspend fun insertCurso(curso: Curso): Long = db.insertCurso(curso)
    override suspend fun updateCurso(curso: Curso) = db.updateCurso(curso)
    override suspend fun deleteCurso(curso: Curso) = db.deleteCurso(curso.id)
    override suspend fun countActividadesInCurso(cursoId: Long): Int = db.actividades.value.count { it.cursoId == cursoId }
}

class FakeActividadDao(private val db: FakePlannerDatabase) : ActividadDao {
    override fun getAllActividadesConCurso(): Flow<List<ActividadConCurso>> =
        db.actividades.map { lista -> lista.map { conCurso(it) }.ordenar() }

    override fun getActividadesConCursoByCurso(cursoId: Long): Flow<List<ActividadConCurso>> =
        db.actividades.map { lista -> lista.filter { it.cursoId == cursoId }.map { conCurso(it) }.ordenar() }

    override suspend fun getActividadById(id: Long): Actividad? = db.actividades.value.firstOrNull { it.id == id }

    override fun observarActividadesConCursoEnRangoFechaLimite(
        inicio: LocalDate,
        fin: LocalDate
    ): Flow<List<ActividadConCurso>> = db.actividades.map { lista ->
        lista
            .filter { it.fechaLimite != null && !it.fechaLimite.isBefore(inicio) && !it.fechaLimite.isAfter(fin) }
            .map { conCurso(it) }
            .ordenarPorFechaLimite()
    }

    override fun observarActividadesVencidas(hoy: LocalDate): Flow<List<ActividadConCurso>> =
        db.actividades.map { lista ->
            lista
                .filter {
                    it.fechaLimite != null &&
                        it.fechaLimite.isBefore(hoy) &&
                        it.estado != EstadoActividad.COMPLETADA
                }
                .map { conCurso(it) }
                .ordenarPorFechaLimite()
        }

    override suspend fun marcarEnProgresoSiPendiente(id: Long) = db.marcarActividadEnProgresoSiPendiente(id)

    override fun observarActividad(id: Long): Flow<Actividad?> =
        db.actividades.map { lista -> lista.firstOrNull { it.id == id } }

    override suspend fun insertActividad(actividad: Actividad): Long = db.insertActividad(actividad)
    override suspend fun updateActividad(actividad: Actividad) = db.updateActividad(actividad)
    override suspend fun deleteActividad(actividad: Actividad) = db.deleteActividad(actividad.id)

    private fun conCurso(actividad: Actividad): ActividadConCurso {
        val nombreCurso = actividad.cursoId?.let { id -> db.cursos.value.firstOrNull { it.id == id }?.nombre }
        return ActividadConCurso(actividad = actividad, nombreCurso = nombreCurso)
    }

    /** Mismo orden que la consulta SQL: con fecha primero (asc) y luego por id desc. */
    private fun List<ActividadConCurso>.ordenar(): List<ActividadConCurso> =
        sortedWith(
            compareBy<ActividadConCurso> { it.actividad.fechaLimite == null }
                .thenBy { it.actividad.fechaLimite }
                .thenByDescending { it.actividad.id }
        )

    /** Mismo orden que las consultas del calendario: fecha límite asc, id asc. */
    private fun List<ActividadConCurso>.ordenarPorFechaLimite(): List<ActividadConCurso> =
        sortedWith(
            compareBy<ActividadConCurso> { it.actividad.fechaLimite }
                .thenBy { it.actividad.id }
        )
}

class FakeSubtareaDao(private val db: FakePlannerDatabase) : SubtareaDao {
    override fun getSubtareasByActividad(actividadId: Long): Flow<List<Subtarea>> =
        db.subtareas.map { lista ->
            lista.filter { it.actividadId == actividadId }.sortedBy { it.id }
        }

    override fun observarTodasLasSubtareas(): Flow<List<Subtarea>> =
        db.subtareas.map { lista ->
            lista.sortedWith(compareBy<Subtarea> { it.actividadId }.thenBy { it.id })
        }

    override suspend fun getSubtareaById(id: Long): Subtarea? =
        db.subtareas.value.firstOrNull { it.id == id }

    override suspend fun getSubtareasDeActividad(actividadId: Long): List<Subtarea> =
        db.subtareas.value.filter { it.actividadId == actividadId }.sortedBy { it.id }

    override suspend fun insertSubtarea(subtarea: Subtarea): Long = db.insertSubtarea(subtarea)
    override suspend fun updateSubtarea(subtarea: Subtarea) = db.updateSubtarea(subtarea)
    override suspend fun updateEstadoSubtarea(id: Long, estado: EstadoActividad) =
        db.cambiarEstadoSubtarea(id, estado)

    override suspend fun marcarEnProgresoSiPendiente(id: Long) =
        db.marcarSubtareaEnProgresoSiPendiente(id)

    override suspend fun deleteSubtarea(subtarea: Subtarea) = db.deleteSubtarea(subtarea.id)
    override suspend fun countSubtareasInActividad(actividadId: Long): Int =
        db.subtareas.value.count { it.actividadId == actividadId }

    override suspend fun countSubtareasInCurso(cursoId: Long): Int {
        val actividadesDelCurso = db.actividades.value.filter { it.cursoId == cursoId }.map { it.id }.toSet()
        return db.subtareas.value.count { it.actividadId in actividadesDelCurso }
    }

    override suspend fun countSubtareasInCiclo(cicloId: Long): Int {
        val cursosDelCiclo = db.cursos.value.filter { it.cicloId == cicloId }.map { it.id }.toSet()
        val actividadesDelCiclo = db.actividades.value
            .filter { it.cursoId != null && it.cursoId in cursosDelCiclo }
            .map { it.id }
            .toSet()
        return db.subtareas.value.count { it.actividadId in actividadesDelCiclo }
    }
}

class FakeSesionDao(private val db: FakePlannerDatabase) : SesionDao {

    override fun observarSesionesDeActividad(actividadId: Long): Flow<List<Sesion>> =
        combine(db.sesiones, db.subtareas) { sesiones, subtareas ->
            val subtareasIds = subtareas
                .filter { it.actividadId == actividadId }
                .map { it.id }
                .toSet()
            sesiones
                .filter {
                    it.actividadId == actividadId ||
                        (it.subtareaId != null && it.subtareaId in subtareasIds)
                }
                .ordenar()
        }

    override fun observarSesionesDeSubtarea(subtareaId: Long): Flow<List<Sesion>> =
        db.sesiones.map { lista ->
            lista.filter { it.subtareaId == subtareaId }.ordenar()
        }

    override suspend fun getSesionById(id: Long): Sesion? =
        db.sesiones.value.firstOrNull { it.id == id }

    override suspend fun getSesionesDeActividad(actividadId: Long): List<Sesion> {
        val subtareasIds = db.subtareas.value
            .filter { it.actividadId == actividadId }
            .map { it.id }
            .toSet()
        return db.sesiones.value
            .filter {
                it.actividadId == actividadId ||
                    (it.subtareaId != null && it.subtareaId in subtareasIds)
            }
            .sortedBy { it.id }
    }

    override suspend fun getSesionesDeSubtarea(subtareaId: Long): List<Sesion> =
        db.sesiones.value.filter { it.subtareaId == subtareaId }.sortedBy { it.id }

    override fun observarSesionesProgramadasEnRango(
        inicio: LocalDateTime,
        finExclusivo: LocalDateTime
    ): Flow<List<SesionCalendario>> =
        combine(db.sesiones, db.actividades, db.subtareas) { sesiones, actividades, subtareas ->
            sesiones
                .filter {
                    val fh = it.fechaHoraProgramada
                    fh != null && !fh.isBefore(inicio) && fh.isBefore(finExclusivo)
                }
                .mapNotNull { conContexto(it, actividades, subtareas) }
                .sortedWith(compareBy<SesionCalendario> { it.sesion.fechaHoraProgramada }.thenBy { it.sesion.id })
        }

    override fun observarSesionesSinProgramar(): Flow<List<SesionCalendario>> =
        combine(db.sesiones, db.actividades, db.subtareas) { sesiones, actividades, subtareas ->
            sesiones
                .filter { it.fechaHoraProgramada == null }
                .mapNotNull { conContexto(it, actividades, subtareas) }
                .sortedBy { it.sesion.id }
        }

    override suspend fun getSesionesProgramadasEnRango(
        inicio: LocalDateTime,
        finExclusivo: LocalDateTime
    ): List<SesionCalendario> {
        val sesiones = db.sesiones.value.filter {
            val fh = it.fechaHoraProgramada
            fh != null && !fh.isBefore(inicio) && fh.isBefore(finExclusivo)
        }
        return conContextoOrdenado(sesiones)
    }

    override suspend fun getSesionesProgramadasEnDiaSemana(diaSemanaSqlite: Int): List<SesionCalendario> {
        val dia = when (diaSemanaSqlite) {
            0 -> DayOfWeek.SUNDAY
            1 -> DayOfWeek.MONDAY
            2 -> DayOfWeek.TUESDAY
            3 -> DayOfWeek.WEDNESDAY
            4 -> DayOfWeek.THURSDAY
            5 -> DayOfWeek.FRIDAY
            6 -> DayOfWeek.SATURDAY
            else -> return emptyList()
        }
        val sesiones = db.sesiones.value.filter { it.fechaHoraProgramada?.dayOfWeek == dia }
        return conContextoOrdenado(sesiones)
    }

    private fun conContextoOrdenado(sesiones: List<Sesion>): List<SesionCalendario> {
        val actividades = db.actividades.value
        val subtareas = db.subtareas.value
        return sesiones
            .mapNotNull { conContexto(it, actividades, subtareas) }
            .sortedWith(compareBy<SesionCalendario> { it.sesion.fechaHoraProgramada }.thenBy { it.sesion.id })
    }

    private fun conContexto(
        sesion: Sesion,
        actividades: List<com.example.planner.data.model.Actividad>,
        subtareas: List<Subtarea>
    ): SesionCalendario? {
        val subtarea = sesion.subtareaId?.let { id -> subtareas.firstOrNull { it.id == id } }
        val actividadIdPadre = sesion.actividadId ?: subtarea?.actividadId ?: return null
        val actividad = actividades.firstOrNull { it.id == actividadIdPadre } ?: return null
        return SesionCalendario(
            sesion = sesion,
            actividadIdPadre = actividad.id,
            nombreActividad = actividad.nombre,
            nombreSubtarea = subtarea?.nombre
        )
    }

    override suspend fun getSesionesConHorario(excluirId: Long): List<Sesion> =
        db.getSesionesConHorario(excluirId)

    override suspend fun insertSesion(sesion: Sesion): Long = db.insertSesion(sesion)
    override suspend fun updateSesion(sesion: Sesion) = db.updateSesion(sesion)
    override suspend fun deleteSesion(sesion: Sesion) = db.deleteSesion(sesion.id)

    override suspend fun countSesionesInActividad(actividadId: Long): Int =
        db.contarSesionesDeActividad(actividadId)

    override suspend fun countSesionesInSubtarea(subtareaId: Long): Int =
        db.contarSesionesDeSubtarea(subtareaId)

    override suspend fun countSesionesInCurso(cursoId: Long): Int =
        db.contarSesionesDeCurso(cursoId)

    override suspend fun countSesionesInCiclo(cicloId: Long): Int =
        db.contarSesionesDeCiclo(cicloId)

    /** Mismo orden que la consulta SQL: programadas primero y no programadas al final. */
    private fun List<Sesion>.ordenar(): List<Sesion> =
        sortedWith(
            compareBy<Sesion> { it.fechaHoraProgramada == null }
                .thenBy { it.fechaHoraProgramada }
                .thenBy { it.id }
        )
}

class FakeBloqueDeClaseDao(private val db: FakePlannerDatabase) : BloqueDeClaseDao {

    override fun observarBloquesDeCurso(cursoId: Long): Flow<List<BloqueDeClase>> =
        db.bloquesDeClase.map { lista -> lista.deCurso(cursoId) }

    override suspend fun getBloquesDeCurso(cursoId: Long): List<BloqueDeClase> =
        db.bloquesDeClase.value.deCurso(cursoId)

    override suspend fun getBloqueById(id: Long): BloqueDeClase? =
        db.bloquesDeClase.value.firstOrNull { it.id == id }

    override fun observarBloquesConContextoEnRango(
        inicio: LocalDate,
        fin: LocalDate
    ): Flow<List<BloqueDeClaseCalendario>> =
        combine(db.bloquesDeClase, db.cursos, db.ciclos) { _, _, _ ->
            db.bloquesConContexto().filter {
                !it.fechaInicioCiclo.isAfter(fin) && !it.fechaFinCiclo.isBefore(inicio)
            }
        }

    override suspend fun getBloquesConContexto(): List<BloqueDeClaseCalendario> =
        db.bloquesConContexto()

    override suspend fun getBloqueConContextoById(id: Long): BloqueDeClaseCalendario? =
        db.bloquesConContexto().firstOrNull { it.bloque.id == id }

    override suspend fun getBloquesSolapadosEnHorario(
        diaSemana: DiaSemana,
        horaInicio: LocalTime,
        horaFin: LocalTime,
        excluirBloqueId: Long
    ): List<BloqueDeClaseCalendario> =
        db.bloquesConContexto()
            .filter {
                val b = it.bloque
                b.id != excluirBloqueId &&
                    b.diaSemana == diaSemana &&
                    b.horaInicio.isBefore(horaFin) &&
                    b.horaFin.isAfter(horaInicio)
            }
            .sortedWith(compareBy<BloqueDeClaseCalendario> { it.bloque.horaInicio }.thenBy { it.bloque.id })

    override suspend fun insertBloque(bloque: BloqueDeClase): Long = db.insertBloque(bloque)
    override suspend fun updateBloque(bloque: BloqueDeClase) = db.updateBloque(bloque)
    override suspend fun deleteBloque(bloque: BloqueDeClase) = db.deleteBloque(bloque.id)

    private fun List<BloqueDeClase>.deCurso(cursoId: Long): List<BloqueDeClase> =
        filter { it.cursoId == cursoId }
            .sortedWith(
                compareBy<BloqueDeClase> { it.diaSemana.ordinal }
                    .thenBy { it.horaInicio }
                    .thenBy { it.id }
            )
}

class FakeDisponibilidadHabitualDao(private val db: FakePlannerDatabase) : DisponibilidadHabitualDao() {

    override fun observarDisponibilidadCompleta(): Flow<List<DisponibilidadHabitualConIntervalos>> =
        combine(db.disponibilidadHabitual, db.intervalosHabituales) { dias, intervalos ->
            conIntervalos(dias, intervalos)
        }

    override suspend fun getDisponibilidadCompleta(): List<DisponibilidadHabitualConIntervalos> =
        conIntervalos(db.disponibilidadHabitual.value, db.intervalosHabituales.value)

    override suspend fun getHabitualPorDia(diaSemana: DiaSemana): DisponibilidadHabitual? =
        db.disponibilidadHabitual.value.firstOrNull { it.diaSemana == diaSemana }

    override suspend fun insertarHabitualSiFalta(disponibilidad: DisponibilidadHabitual): Long =
        db.insertarHabitualSiFalta(disponibilidad)

    override suspend fun actualizarNoDisponible(id: Long, noDisponible: Boolean) =
        db.actualizarNoDisponibleHabitual(id, noDisponible)

    override suspend fun insertarIntervalo(intervalo: IntervaloHabitual): Long =
        db.insertarIntervaloHabitual(intervalo)

    override suspend fun actualizarIntervalo(id: Long, horaInicio: LocalTime, horaFin: LocalTime) =
        db.actualizarIntervaloHabitual(id, horaInicio, horaFin)

    override suspend fun eliminarIntervalo(id: Long) = db.eliminarIntervaloHabitual(id)

    override suspend fun eliminarIntervalosDeDia(disponibilidadHabitualId: Long) =
        db.eliminarIntervalosDeDia(disponibilidadHabitualId)

    private fun conIntervalos(
        dias: List<DisponibilidadHabitual>,
        intervalos: List<IntervaloHabitual>
    ): List<DisponibilidadHabitualConIntervalos> =
        dias.sortedBy { it.id }.map { dia ->
            DisponibilidadHabitualConIntervalos(
                disponibilidad = dia,
                intervalos = intervalos.filter { it.disponibilidadHabitualId == dia.id }.sortedBy { it.id }
            )
        }
}

class FakeDisponibilidadExcepcionDao(private val db: FakePlannerDatabase) : DisponibilidadExcepcionDao() {

    override fun observarExcepcionesCompletas(): Flow<List<DisponibilidadExcepcionConIntervalos>> =
        combine(db.disponibilidadExcepciones, db.intervalosExcepcion) { excepciones, intervalos ->
            conIntervalos(excepciones, intervalos)
        }

    override suspend fun getExcepcionesCompletas(): List<DisponibilidadExcepcionConIntervalos> =
        conIntervalos(db.disponibilidadExcepciones.value, db.intervalosExcepcion.value)

    override suspend fun getExcepcionPorFecha(fecha: LocalDate): DisponibilidadExcepcion? =
        db.getExcepcionPorFecha(fecha)

    override suspend fun getExcepcionPorId(id: Long): DisponibilidadExcepcion? =
        db.getExcepcionPorId(id)

    override suspend fun insertarExcepcion(excepcion: DisponibilidadExcepcion): Long =
        db.insertarExcepcion(excepcion)

    override suspend fun actualizarNoDisponible(id: Long, noDisponible: Boolean) =
        db.actualizarNoDisponibleExcepcion(id, noDisponible)

    override suspend fun actualizarExcepcion(id: Long, fecha: LocalDate, noDisponible: Boolean) =
        db.actualizarExcepcion(id, fecha, noDisponible)

    override suspend fun eliminarExcepcion(excepcion: DisponibilidadExcepcion) =
        db.eliminarExcepcionPorId(excepcion.id)

    override suspend fun eliminarExcepcionPorId(id: Long) = db.eliminarExcepcionPorId(id)

    override suspend fun insertarIntervalo(intervalo: IntervaloExcepcion): Long =
        db.insertarIntervaloExcepcion(intervalo)

    override suspend fun actualizarIntervalo(id: Long, horaInicio: LocalTime, horaFin: LocalTime) =
        db.actualizarIntervaloExcepcion(id, horaInicio, horaFin)

    override suspend fun eliminarIntervalo(id: Long) = db.eliminarIntervaloExcepcion(id)

    override suspend fun eliminarIntervalosDeExcepcion(disponibilidadExcepcionId: Long) =
        db.eliminarIntervalosDeExcepcion(disponibilidadExcepcionId)

    private fun conIntervalos(
        excepciones: List<DisponibilidadExcepcion>,
        intervalos: List<IntervaloExcepcion>
    ): List<DisponibilidadExcepcionConIntervalos> =
        excepciones.sortedBy { it.fecha }.map { excepcion ->
            DisponibilidadExcepcionConIntervalos(
                excepcion = excepcion,
                intervalos = intervalos.filter { it.disponibilidadExcepcionId == excepcion.id }.sortedBy { it.id }
            )
        }
}
