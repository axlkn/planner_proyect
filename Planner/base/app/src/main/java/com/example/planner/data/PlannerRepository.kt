package com.example.planner.data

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
import com.example.planner.data.model.AvisoVencimientoActividad
import com.example.planner.data.model.BloqueDeClase
import com.example.planner.data.model.BloqueDeClaseCalendario
import com.example.planner.data.model.CicloAcademico
import com.example.planner.data.model.Curso
import com.example.planner.data.model.CursoConCiclo
import com.example.planner.data.model.DiaSemana
import com.example.planner.data.model.DisponibilidadExcepcionConIntervalos
import com.example.planner.data.model.DisponibilidadHabitual
import com.example.planner.data.model.DisponibilidadHabitualConIntervalos
import com.example.planner.data.model.EstadoActividad
import com.example.planner.data.model.EstadoSesion
import com.example.planner.data.model.HORAS_INCOMPLETA_POR_AVISO_SESION
import com.example.planner.data.model.RangoHorario
import com.example.planner.data.model.Sesion
import com.example.planner.data.model.SesionCalendario
import com.example.planner.data.model.Subtarea
import com.example.planner.data.model.TipoAvisoActividad
import com.example.planner.data.model.UnidadProgreso
import com.example.planner.data.model.avisosVencimientoProgramables
import com.example.planner.data.model.bloquesEnConflictoConBloque
import com.example.planner.data.model.bloquesEnConflictoConSesion
import com.example.planner.data.model.calcularProgresoUnidades
import com.example.planner.data.model.fechaHoraAvisoFinalizacion
import com.example.planner.data.model.fechaHoraTransicionIncompleta
import com.example.planner.data.model.seSuperponeCon
import com.example.planner.data.model.validarPesos
import kotlinx.coroutines.flow.Flow
import java.time.Duration
import java.time.LocalDate
import java.time.LocalDateTime
import java.time.LocalTime
import java.time.format.DateTimeFormatter

/** Resumen que se muestra ANTES de confirmar la eliminación de un ciclo. */
data class ResumenEliminacionCiclo(
    val ciclo: CicloAcademico,
    val cantidadCursos: Int,
    val cantidadActividades: Int,
    val cantidadSubtareas: Int,
    val cantidadSesiones: Int
)

/** Resumen que se muestra ANTES de confirmar la eliminación de un curso. */
data class ResumenEliminacionCurso(
    val curso: Curso,
    val cantidadActividades: Int,
    val cantidadSubtareas: Int,
    val cantidadSesiones: Int
)

/** Resumen que se muestra ANTES de confirmar la eliminación de una actividad. */
data class ResumenEliminacionActividad(
    val actividad: Actividad,
    val cantidadSubtareas: Int,
    val cantidadSesiones: Int
)

/** Resumen que se muestra ANTES de confirmar la eliminación de una subtarea. */
data class ResumenEliminacionSubtarea(
    val subtarea: Subtarea,
    val cantidadSesiones: Int
)

/**
 * Se lanza al intentar crear/editar una sesión que se solapa con otra ya
 * existente. Es una excepción propia para que el ViewModel pueda mostrar el
 * error en el campo correspondiente y no un mensaje genérico.
 */
class SesionSuperpuestaException(val sesionExistente: Sesion) :
    IllegalArgumentException("La sesión se superpone en el tiempo con otra sesión existente")

/**
 * Se lanza al intentar guardar una unidad o un grupo de pesos personalizados
 * que no cumplen la regla: si algún peso es explícito, TODAS las unidades del
 * grupo deben tener peso explícito y la suma debe ser exactamente 100 %.
 * Nunca se reequilibra automáticamente.
 */
class PesosInvalidosException(mensaje: String) : IllegalArgumentException(mensaje)

/**
 * Pesos que el usuario quiere dejar en un grupo de actividad mientras se
 * agrega, elimina o edita una de sus unidades. Las claves son ids de unidades
 * existentes (las unidades nuevas llevan su peso en la propia entidad).
 */
data class PesosActividad(
    val porSesion: Map<Long, Int?> = emptyMap(),
    val porSubtarea: Map<Long, Int?> = emptyMap()
)

/** Tipo de unidad que forma el grupo de peso de una actividad o subtarea. */
enum class TipoUnidadGrupo { SUBTAREA, SESION_DIRECTA, SESION_SUBTAREA }

/**
 * Unidad de un grupo de pesos tal como la necesita la UI para mostrar y pedir
 * el reequilibrio de pesos (id 0 = unidad nueva que aún no está en la base).
 */
data class UnidadGrupoInfo(
    val tipo: TipoUnidadGrupo,
    val id: Long,
    val nombre: String,
    val pesoPorcentual: Int?
)

/**
 * Datos que el Worker del aviso de fin de sesión necesita para mostrar la
 * notificación y abrir el detalle de la actividad padre (RF-NOT-004).
 */
data class AvisoFinalizacionParaNotificar(
    val sesionId: Long,
    val actividadId: Long,
    val nombreActividadOSubtarea: String,
    val avisoEn: LocalDateTime
)

/**
 * Datos que el Worker de vencimiento de actividad necesita para mostrar la
 * notificación (el id de la actividad también sirve para abrir su detalle).
 */
data class AvisoVencimientoParaNotificar(
    val actividadId: Long,
    val nombreActividad: String,
    val tipo: TipoAvisoActividad
)

/** Foto de las unidades que forman el grupo de una actividad. */
private data class GrupoActividad(
    val sesionesDirectas: List<Sesion>,
    val subtareas: List<Subtarea>
) {
    val unidades: List<UnidadProgreso>
        get() = subtareas.map { UnidadProgreso(it.pesoPorcentual, it.progreso) } +
            sesionesDirectas.map { UnidadProgreso(it.pesoPorcentual, it.progreso) }
}

/**
 * Repositorio: única puerta de entrada de los ViewModels a los datos.
 *
 * Su papel aquí es doble:
 * 1. Ocultar a la UI qué DAO concreto se usa.
 * 2. Centralizar reglas que no son una simple consulta: normalización,
 *    invariantes (require), transiciones de estado de sesiones y el flujo
 *    "resumen -> confirmación -> borrado". El borrado en cascada real lo hace
 *    SQLite; el repositorio NO borra hijos manualmente (ni cursos al borrar un
 *    ciclo, ni actividades al borrar un curso, ni subtareas/sesiones al borrar
 *    una actividad o subtarea).
 */
class PlannerRepository(
    private val cicloDao: CicloDao,
    private val cursoDao: CursoDao,
    private val actividadDao: ActividadDao,
    private val subtareaDao: SubtareaDao,
    private val sesionDao: SesionDao,
    private val disponibilidadHabitualDao: DisponibilidadHabitualDao,
    private val disponibilidadExcepcionDao: DisponibilidadExcepcionDao,
    private val bloqueDeClaseDao: BloqueDeClaseDao,
    private val programadorTransicion: ProgramadorTransicionSesion =
        ProgramadorTransicionSesion.SIN_PROGRAMACION,
    private val programadorAvisoActividad: ProgramadorAvisoActividad =
        ProgramadorAvisoActividad.SIN_PROGRAMACION
) {

    // ------------------------------------------------------------------ Ciclos

    fun getAllCiclos(): Flow<List<CicloAcademico>> = cicloDao.getAllCiclos()

    suspend fun getCicloById(id: Long): CicloAcademico? = cicloDao.getCicloById(id)

    suspend fun insertCiclo(ciclo: CicloAcademico): Long = cicloDao.insertCiclo(normalizar(ciclo))

    suspend fun updateCiclo(ciclo: CicloAcademico) = cicloDao.updateCiclo(normalizar(ciclo))

    /** Paso 1 de la eliminación: obtener los conteos dependientes, sin borrar nada. */
    suspend fun obtenerResumenEliminacionCiclo(ciclo: CicloAcademico): ResumenEliminacionCiclo {
        return ResumenEliminacionCiclo(
            ciclo = ciclo,
            cantidadCursos = cicloDao.countCursosInCiclo(ciclo.id),
            cantidadActividades = cicloDao.countActividadesInCiclo(ciclo.id),
            cantidadSubtareas = subtareaDao.countSubtareasInCiclo(ciclo.id),
            cantidadSesiones = sesionDao.countSesionesInCiclo(ciclo.id)
        )
    }

    /** Paso 2: solo se invoca cuando el usuario confirma explícitamente. */
    suspend fun eliminarCiclo(ciclo: CicloAcademico) = cicloDao.deleteCiclo(ciclo)

    // ------------------------------------------------------------------ Cursos

    fun getCursosByCiclo(cicloId: Long): Flow<List<Curso>> = cursoDao.getCursosByCiclo(cicloId)

    fun getAllCursosConCiclo(): Flow<List<CursoConCiclo>> = cursoDao.getAllCursosConCiclo()

    suspend fun getCursoById(id: Long): Curso? = cursoDao.getCursoById(id)

    suspend fun insertCurso(curso: Curso): Long = cursoDao.insertCurso(normalizar(curso))

    suspend fun updateCurso(curso: Curso) = cursoDao.updateCurso(normalizar(curso))

    suspend fun obtenerResumenEliminacionCurso(curso: Curso): ResumenEliminacionCurso {
        return ResumenEliminacionCurso(
            curso = curso,
            cantidadActividades = cursoDao.countActividadesInCurso(curso.id),
            cantidadSubtareas = subtareaDao.countSubtareasInCurso(curso.id),
            cantidadSesiones = sesionDao.countSesionesInCurso(curso.id)
        )
    }

    suspend fun eliminarCurso(curso: Curso) = cursoDao.deleteCurso(curso)

    /** Ciclo vigente de un curso (vía Curso -> CicloAcademico). */
    suspend fun getCicloDeCurso(cursoId: Long): CicloAcademico? {
        val curso = cursoDao.getCursoById(cursoId) ?: return null
        return cicloDao.getCicloById(curso.cicloId)
    }

    // ---------------------------------------------------------- Bloques de clase
    // Un curso puede tener cero, uno o varios bloques recurrentes. No hay
    // personalización semanal en esta entrega: la vigencia se deriva del ciclo
    // del curso al detectar solapes y al dibujar el calendario.

    fun observarBloquesDeCurso(cursoId: Long): Flow<List<BloqueDeClase>> =
        bloqueDeClaseDao.observarBloquesDeCurso(cursoId)

    suspend fun getBloquesDeCurso(cursoId: Long): List<BloqueDeClase> =
        bloqueDeClaseDao.getBloquesDeCurso(cursoId)

    suspend fun getBloqueById(id: Long): BloqueDeClase? =
        bloqueDeClaseDao.getBloqueById(id)

    suspend fun insertBloque(bloque: BloqueDeClase): Long =
        bloqueDeClaseDao.insertBloque(normalizar(bloque))

    suspend fun updateBloque(bloque: BloqueDeClase) =
        bloqueDeClaseDao.updateBloque(normalizar(bloque))

    /** Al borrar un curso, SQLite elimina sus bloques en cascada. */
    suspend fun eliminarBloque(bloque: BloqueDeClase) =
        bloqueDeClaseDao.deleteBloque(bloque)

    /**
     * Aviso de solape horario de un bloque al crearlo ([BloqueDeClase.id] = 0)
     * o editarlo (su id actual): revisa TODOS los cursos, incluido el propio
     * (Reglas 1 y 3), y solo considera conflictivos los bloques cuyos ciclos
     * comparten alguna fecha real con el día del bloque. Nunca impide guardar.
     */
    suspend fun buscarBloquesEnConflicto(
        bloque: BloqueDeClase
    ): List<BloqueDeClaseCalendario> {
        require(bloque.horaInicio.isBefore(bloque.horaFin)) {
            "La hora de fin del bloque debe ser posterior a la hora de inicio"
        }
        val cicloPropio = getCicloDeCurso(bloque.cursoId) ?: return emptyList()
        val candidatos = bloqueDeClaseDao.getBloquesSolapadosEnHorario(
            diaSemana = bloque.diaSemana,
            horaInicio = bloque.horaInicio,
            horaFin = bloque.horaFin,
            excluirBloqueId = bloque.id
        )
        return bloquesEnConflictoConBloque(bloque.diaSemana, cicloPropio, candidatos)
    }

    /**
     * Aviso de solape de una sesión programada con bloques de clase (Regla 2).
     * Revisa todos los bloques de todos los cursos vigentes en la fecha de la
     * sesión. Es informativo: la validación bloqueante de sesión contra sesión
     * ([validarSinSuperposicion]) no cambia.
     */
    suspend fun buscarBloquesEnConflictoConSesion(
        fechaHoraProgramada: LocalDateTime,
        duracionMinutos: Int?
    ): List<BloqueDeClaseCalendario> = bloquesEnConflictoConSesion(
        bloques = bloqueDeClaseDao.getBloquesConContexto(),
        fechaHoraProgramada = fechaHoraProgramada,
        duracionMinutos = duracionMinutos
    )

    /**
     * Bloques con nombre de curso y vigencia del ciclo cuyos ciclos se solapan
     * con [inicio]..[fin]. El ViewModel deriva las ocurrencias por fecha.
     */
    fun observarBloquesCalendarioEnRango(
        inicio: LocalDate,
        fin: LocalDate
    ): Flow<List<BloqueDeClaseCalendario>> =
        bloqueDeClaseDao.observarBloquesConContextoEnRango(inicio, fin)

    suspend fun getBloquesCalendario(): List<BloqueDeClaseCalendario> =
        bloqueDeClaseDao.getBloquesConContexto()

    suspend fun getBloqueCalendarioById(id: Long): BloqueDeClaseCalendario? =
        bloqueDeClaseDao.getBloqueConContextoById(id)

    // -------------------------------------------------------------- Actividades

    fun getAllActividadesConCurso(): Flow<List<ActividadConCurso>> = actividadDao.getAllActividadesConCurso()

    fun getActividadesConCursoByCurso(cursoId: Long): Flow<List<ActividadConCurso>> =
        actividadDao.getActividadesConCursoByCurso(cursoId)

    suspend fun getActividadById(id: Long): Actividad? = actividadDao.getActividadById(id)

    fun observarActividad(id: Long): Flow<Actividad?> = actividadDao.observarActividad(id)

    suspend fun insertActividad(
        actividad: Actividad,
        ahora: LocalDateTime = LocalDateTime.now()
    ): Long {
        val normalizada = normalizar(actividad)
        val id = actividadDao.insertActividad(normalizada)
        reprogramarAvisosActividad(normalizada.copy(id = id), ahora)
        return id
    }

    suspend fun updateActividad(
        actividad: Actividad,
        ahora: LocalDateTime = LocalDateTime.now()
    ) {
        val existente = actividadDao.getActividadById(actividad.id)
        val tieneUnidades = existente != null && actividadTieneUnidades(actividad.id)
        val normalizada = normalizar(actividad)
        // Con unidades el progreso es calculado: se ignora lo que llegue del
        // formulario y se recalcula después de guardar. Sin unidades sigue
        // siendo manual.
        val candidata = if (tieneUnidades) {
            normalizada.copy(progreso = existente.progreso)
        } else {
            normalizada
        }
        actividadDao.updateActividad(candidata)
        if (tieneUnidades) recalcularProgresoDeActividad(actividad.id)
        // Cualquier edición pasa por aquí (incluido marcar COMPLETADA o quitar
        // la fecha): se cancelan los cuatro trabajos y se reprograman solo los
        // momentos futuros que correspondan.
        reprogramarAvisosActividad(candidata, ahora)
    }

    /** ¿La actividad ya tiene unidades (subtareas o sesiones directas)? */
    suspend fun actividadTieneUnidades(actividadId: Long): Boolean {
        if (subtareaDao.getSubtareasDeActividad(actividadId).isNotEmpty()) return true
        return sesionDao.getSesionesDeActividad(actividadId).any { it.subtareaId == null }
    }

    /** Resumen previo a borrar una actividad: subtareas y sesiones caen en cascada. */
    suspend fun obtenerResumenEliminacionActividad(actividad: Actividad): ResumenEliminacionActividad {
        return ResumenEliminacionActividad(
            actividad = actividad,
            cantidadSubtareas = subtareaDao.countSubtareasInActividad(actividad.id),
            cantidadSesiones = sesionDao.countSesionesInActividad(actividad.id)
        )
    }

    suspend fun eliminarActividad(actividad: Actividad) {
        actividadDao.deleteActividad(actividad)
        programadorAvisoActividad.cancelarAvisosActividad(actividad.id)
    }

    /**
     * Relee la actividad para el Worker de vencimiento y aplica sus guardas:
     * si ya no existe, está COMPLETADA o cambió su fecha/hora límite respecto
     * a la que originó el trabajo, devuelve `null` (no-op). No modifica la
     * actividad.
     */
    suspend fun resolverAvisoVencimientoActividad(
        actividadId: Long,
        tipo: TipoAvisoActividad,
        fechaLimiteEsperada: LocalDate,
        horaLimiteEsperada: LocalTime?
    ): AvisoVencimientoParaNotificar? {
        val actividad = actividadDao.getActividadById(actividadId) ?: return null
        if (actividad.estado == EstadoActividad.COMPLETADA) return null
        if (actividad.fechaLimite != fechaLimiteEsperada) return null
        if (actividad.horaLimite != horaLimiteEsperada) return null
        return AvisoVencimientoParaNotificar(
            actividadId = actividad.id,
            nombreActividad = actividad.nombre,
            tipo = tipo
        )
    }

    // ---------------------------------------------------------------- Subtareas

    fun getSubtareasByActividad(actividadId: Long): Flow<List<Subtarea>> =
        subtareaDao.getSubtareasByActividad(actividadId)

    suspend fun getSubtareaById(id: Long): Subtarea? = subtareaDao.getSubtareaById(id)

    suspend fun insertSubtarea(subtarea: Subtarea): Long =
        insertSubtareaConPesos(subtarea, PesosActividad())

    /**
     * Crea una subtarea validando el grupo de su actividad padre. [pesosActividad]
     * permite ajustar en la misma operación los pesos de las unidades existentes
     * (necesario al añadir una unidad a un grupo en modo personalizado).
     */
    suspend fun insertSubtareaConPesos(
        subtarea: Subtarea,
        pesosActividad: PesosActividad = PesosActividad()
    ): Long {
        val normalizada = normalizar(subtarea)
        val grupo = cargarGrupoActividad(
            actividadId = normalizada.actividadId,
            ajustes = pesosActividad,
            subtareaExtra = normalizada
        )
        validarPesosDeUnidades(grupo.unidades)
        guardarPesosDeSesionesExistentes(grupo.sesionesDirectas)
        guardarPesosDeSubtareasExistentes(grupo.subtareas)
        val id = subtareaDao.insertSubtarea(normalizada)
        recalcularProgresoDeActividad(normalizada.actividadId)
        return id
    }

    suspend fun updateSubtarea(subtarea: Subtarea) =
        updateSubtareaConPesos(subtarea, PesosActividad())

    /**
     * Edita una subtarea. Si tiene sesiones, su progreso se conserva/calcula y
     * no se sobrescribe con el valor manual entrante. Con sesiones o sin ellas,
     * el grupo de la actividad padre debe seguir teniendo pesos válidos.
     */
    suspend fun updateSubtareaConPesos(
        subtarea: Subtarea,
        pesosActividad: PesosActividad = PesosActividad()
    ) {
        val existente = subtareaDao.getSubtareaById(subtarea.id)
        val normalizada = normalizar(subtarea)
        if (existente == null) {
            subtareaDao.updateSubtarea(normalizada)
            return
        }
        val tieneSesiones = sesionDao.getSesionesDeSubtarea(existente.id).isNotEmpty()
        val candidata = if (tieneSesiones) {
            normalizada.copy(progreso = existente.progreso)
        } else {
            normalizada
        }
        val grupo = cargarGrupoActividad(
            actividadId = existente.actividadId,
            ajustes = pesosActividad,
            subtareaExtra = candidata,
            excluirSubtareaId = existente.id
        )
        validarPesosDeUnidades(grupo.unidades)
        guardarPesosDeSesionesExistentes(grupo.sesionesDirectas)
        guardarPesosDeSubtareasExistentes(grupo.subtareas)
        subtareaDao.updateSubtarea(candidata)
        if (tieneSesiones) recalcularProgresoDeSubtarea(existente.id)
        recalcularProgresoDeActividad(existente.actividadId)
    }

    /**
     * Cambia solo el estado de la subtarea. Deliberadamente NO se consulta ni
     * actualiza la actividad padre: no hay propagación automática de estados.
     */
    suspend fun cambiarEstadoSubtarea(id: Long, estado: EstadoActividad) =
        subtareaDao.updateEstadoSubtarea(id, estado)

    /** Resumen previo a borrar una subtarea: sus sesiones caen en cascada. */
    suspend fun obtenerResumenEliminacionSubtarea(subtarea: Subtarea): ResumenEliminacionSubtarea {
        return ResumenEliminacionSubtarea(
            subtarea = subtarea,
            cantidadSesiones = sesionDao.countSesionesInSubtarea(subtarea.id)
        )
    }

    /** Borrar una subtarea elimina en cascada sus sesiones. */
    suspend fun eliminarSubtarea(subtarea: Subtarea) =
        eliminarSubtareaConPesos(subtarea, PesosActividad())

    /**
     * Elimina una subtarea ajustando primero los pesos de las unidades que
     * quedan en la actividad. Si el grupo queda en modo personalizado inválido
     * se lanza [PesosInvalidosException] y no se borra nada.
     */
    suspend fun eliminarSubtareaConPesos(
        subtarea: Subtarea,
        pesosActividad: PesosActividad = PesosActividad()
    ) {
        val existente = subtareaDao.getSubtareaById(subtarea.id) ?: subtarea
        val grupo = cargarGrupoActividad(
            actividadId = existente.actividadId,
            ajustes = pesosActividad,
            excluirSubtareaId = existente.id
        )
        validarPesosDeUnidades(grupo.unidades)
        guardarPesosDeSesionesExistentes(grupo.sesionesDirectas)
        guardarPesosDeSubtareasExistentes(grupo.subtareas)
        subtareaDao.deleteSubtarea(existente)
        recalcularProgresoDeActividad(existente.actividadId)
    }

    // ------------------------------------------------------------------ Sesiones

    fun observarSesionesDeActividad(actividadId: Long): Flow<List<Sesion>> =
        sesionDao.observarSesionesDeActividad(actividadId)

    fun observarSesionesDeSubtarea(subtareaId: Long): Flow<List<Sesion>> =
        sesionDao.observarSesionesDeSubtarea(subtareaId)

    // ------------------------------------------------------------- Calendario

    /** Sesiones programadas cuya hora de inicio cae en [inicio, finExclusivo). */
    fun observarSesionesProgramadasEnRango(
        inicio: LocalDateTime,
        finExclusivo: LocalDateTime
    ): Flow<List<SesionCalendario>> =
        sesionDao.observarSesionesProgramadasEnRango(inicio, finExclusivo)

    /** Sesiones sin fecha-hora programada (sección "Sin programar"). */
    fun observarSesionesSinProgramar(): Flow<List<SesionCalendario>> =
        sesionDao.observarSesionesSinProgramar()

    /** Actividades con fecha límite dentro de [inicio, fin], ambos inclusive. */
    fun observarActividadesConFechaLimiteEnRango(
        inicio: LocalDate,
        fin: LocalDate
    ): Flow<List<ActividadConCurso>> =
        actividadDao.observarActividadesConCursoEnRangoFechaLimite(inicio, fin)

    /** Actividades vencidas (fecha límite < hoy y estado != COMPLETADA). */
    fun observarActividadesVencidas(hoy: LocalDate): Flow<List<ActividadConCurso>> =
        actividadDao.observarActividadesVencidas(hoy)

    /** Todas las subtareas; la necesita el formulario de sesión abierto desde el calendario. */
    fun observarTodasLasSubtareas(): Flow<List<Subtarea>> =
        subtareaDao.observarTodasLasSubtareas()

    suspend fun getSesionById(id: Long): Sesion? = sesionDao.getSesionById(id)

    /**
     * Crea una sesión. Toda sesión nueva nace PENDIENTE, sin marcas de tiempo
     * de ejecución y con tiempo trabajado 0: el estado inicial no lo decide el
     * formulario. Valida asociación (actividad XOR subtarea) y superposición.
     */
    suspend fun insertSesion(sesion: Sesion): Long =
        insertSesionConPesos(sesion, PesosActividad(), emptyMap())

    /**
     * Crea una sesión. Toda sesión nueva nace PENDIENTE, con progreso 0, sin
     * marcas de tiempo de ejecución y con tiempo trabajado 0. Valida asociación
     * (actividad XOR subtarea), superposición y pesos del grupo destino.
     *
     * [pesosActividad] / [pesosSubtarea] permiten ajustar en la misma operación
     * los pesos de las unidades existentes del grupo (por ejemplo al añadir una
     * unidad a un grupo personalizado sin reequilibrar en silencio).
     */
    suspend fun insertSesionConPesos(
        sesion: Sesion,
        pesosActividad: PesosActividad = PesosActividad(),
        pesosSubtarea: Map<Long, Int?> = emptyMap()
    ): Long {
        val normalizada = normalizarSesion(sesion).copy(
            estado = EstadoSesion.PENDIENTE,
            horaInicioReal = null,
            horaFinEsperada = null,
            tiempoTrabajadoMinutos = 0,
            inicioTramoActual = null,
            progreso = 0,
            avisoFinalizacionEn = null
        )
        var grupoSubtarea: List<Sesion>? = null
        var grupoActividad: GrupoActividad? = null
        if (normalizada.subtareaId != null) {
            grupoSubtarea = cargarGrupoSubtarea(
                subtareaId = normalizada.subtareaId,
                ajustes = pesosSubtarea,
                sesionExtra = normalizada
            )
            validarPesosDeUnidades(grupoSubtarea.map { UnidadProgreso(it.pesoPorcentual, it.progreso) })
        } else {
            grupoActividad = cargarGrupoActividad(
                actividadId = normalizada.actividadId
                    ?: throw IllegalArgumentException("La actividad asociada no es válida"),
                ajustes = pesosActividad,
                sesionExtra = normalizada
            )
            validarPesosDeUnidades(grupoActividad.unidades)
        }
        validarSinSuperposicion(normalizada)
        if (grupoSubtarea != null) {
            guardarPesosDeSesionesExistentes(grupoSubtarea)
        } else if (grupoActividad != null) {
            guardarPesosDeSesionesExistentes(grupoActividad.sesionesDirectas)
            guardarPesosDeSubtareasExistentes(grupoActividad.subtareas)
        }
        val id = sesionDao.insertSesion(normalizada)
        val creada = normalizada.copy(id = id)
        recalcularTrasCambioDeSesion(null, creada)
        actualizarProgramacionTransicion(creada)
        cancelarAvisosDeSesion(creada.id)
        return id
    }

    /** Atajo que edita los datos planificables de una sesión sin ajustes de peso adicionales. */
    suspend fun updateSesion(sesion: Sesion) = updateSesionConPesos(sesion, PesosActividad(), emptyMap())

    /** Edita los datos planificables de una sesión (asociación, fecha/hora
     * programada, duración y peso). Los campos de ejecución (estado, horas
     * reales, tiempo trabajado, progreso) se conservan siempre del registro
     * existente: solo cambian mediante las acciones manuales de abajo.
     *
     * Si la asociación cambia, se validan los pesos del grupo de origen tras
     * quitar la unidad y los del grupo destino tras añadirla; nunca se
     * reequilibra nada automáticamente.
     */
    suspend fun updateSesionConPesos(
        sesion: Sesion,
        pesosActividad: PesosActividad = PesosActividad(),
        pesosSubtarea: Map<Long, Int?> = emptyMap()
    ) {
        val existente = sesionDao.getSesionById(sesion.id)
            ?: throw IllegalArgumentException("La sesión que intentas editar ya no existe")
        val enMarcha = existente.estado == EstadoSesion.EN_MARCHA
        val cambioDuracion = existente.duracionPlanificadaMinutos != sesion.duracionPlanificadaMinutos
        // RN-PLA-19: si se edita la duración mientras está EN_MARCHA, cambia la
        // hora de fin esperada (se recalcula desde el inicio real, igual que al
        // iniciar) y se invalida cualquier aviso anterior para reprogramarlo.
        val horaFinEsperada = if (enMarcha && cambioDuracion) {
            sesion.duracionPlanificadaMinutos?.let { duracion ->
                existente.horaInicioReal?.plusMinutes(duracion.toLong())
            }
        } else {
            existente.horaFinEsperada
        }
        val avisoFinalizacionEn = if (enMarcha && !cambioDuracion) {
            existente.avisoFinalizacionEn
        } else {
            null
        }
        val combinada = normalizarSesion(
            existente.copy(
                actividadId = sesion.actividadId,
                subtareaId = sesion.subtareaId,
                fechaHoraProgramada = sesion.fechaHoraProgramada,
                duracionPlanificadaMinutos = sesion.duracionPlanificadaMinutos,
                pesoPorcentual = sesion.pesoPorcentual,
                horaFinEsperada = horaFinEsperada,
                avisoFinalizacionEn = avisoFinalizacionEn
            )
        )
        val mismaAsociacion = existente.actividadId == combinada.actividadId &&
            existente.subtareaId == combinada.subtareaId

        var grupoSubtarea: List<Sesion>? = null
        var grupoActividad: GrupoActividad? = null
        var viejoGrupoSubtarea: List<Sesion>? = null
        var viejoGrupoActividad: GrupoActividad? = null

        if (mismaAsociacion) {
            if (combinada.subtareaId != null) {
                grupoSubtarea = cargarGrupoSubtarea(
                    subtareaId = combinada.subtareaId,
                    ajustes = pesosSubtarea,
                    sesionExtra = combinada,
                    excluirSesionId = existente.id
                )
                validarPesosDeUnidades(grupoSubtarea.map { UnidadProgreso(it.pesoPorcentual, it.progreso) })
            } else {
                val actividadId = combinada.actividadId
                    ?: throw IllegalArgumentException("La actividad asociada no es válida")
                grupoActividad = cargarGrupoActividad(
                    actividadId = actividadId,
                    ajustes = pesosActividad,
                    sesionExtra = combinada,
                    excluirSesionId = existente.id
                )
                validarPesosDeUnidades(grupoActividad.unidades)
            }
        } else {
            if (existente.subtareaId != null) {
                viejoGrupoSubtarea = cargarGrupoSubtarea(
                    subtareaId = existente.subtareaId,
                    ajustes = pesosSubtarea,
                    excluirSesionId = existente.id
                )
                validarPesosDeUnidades(viejoGrupoSubtarea.map { UnidadProgreso(it.pesoPorcentual, it.progreso) })
            } else if (existente.actividadId != null) {
                viejoGrupoActividad = cargarGrupoActividad(
                    actividadId = existente.actividadId,
                    ajustes = pesosActividad,
                    excluirSesionId = existente.id
                )
                validarPesosDeUnidades(viejoGrupoActividad.unidades)
            }
            if (combinada.subtareaId != null) {
                grupoSubtarea = cargarGrupoSubtarea(
                    subtareaId = combinada.subtareaId,
                    ajustes = pesosSubtarea,
                    sesionExtra = combinada
                )
                validarPesosDeUnidades(grupoSubtarea.map { UnidadProgreso(it.pesoPorcentual, it.progreso) })
            } else if (combinada.actividadId != null) {
                grupoActividad = cargarGrupoActividad(
                    actividadId = combinada.actividadId,
                    ajustes = pesosActividad,
                    sesionExtra = combinada
                )
                validarPesosDeUnidades(grupoActividad.unidades)
            }
        }

        validarSinSuperposicion(combinada)
        viejoGrupoSubtarea?.let { guardarPesosDeSesionesExistentes(it) }
        viejoGrupoActividad?.let {
            guardarPesosDeSesionesExistentes(it.sesionesDirectas)
            guardarPesosDeSubtareasExistentes(it.subtareas)
        }
        grupoSubtarea?.let { guardarPesosDeSesionesExistentes(it) }
        grupoActividad?.let {
            guardarPesosDeSesionesExistentes(it.sesionesDirectas)
            guardarPesosDeSubtareasExistentes(it.subtareas)
        }
        sesionDao.updateSesion(combinada)
        recalcularTrasCambioDeSesion(existente, combinada)
        actualizarProgramacionTransicion(combinada)
        if (enMarcha && cambioDuracion) {
            // RN-PLA-19: nueva duración en marcha -> reemplaza el aviso.
            reprogramarAvisoDeSesion(combinada)
        } else if (!enMarcha) {
            cancelarAvisosDeSesion(combinada.id)
        }
    }

    /**
     * Iniciar (acción manual): registra horaInicioReal, calcula horaFinEsperada
     * solo si existe duración planificada y pasa a EN_MARCHA. Además, si la
     * actividad o subtarea asociada está PENDIENTE, la pasa a EN_PROGRESO. Esa
     * promoción es la única propagación automática permitida y no toca otros
     * estados (una actividad ya COMPLETADA se queda como está). Si la sesión
     * pertenece a una subtarea, NO se propaga a la actividad padre.
     */
    suspend fun iniciarSesion(id: Long, ahora: LocalDateTime = LocalDateTime.now()) {
        val sesion = sesionDao.getSesionById(id)
            ?: throw IllegalArgumentException("La sesión no existe")
        require(sesion.estado == EstadoSesion.PENDIENTE) {
            "Solo se puede iniciar una sesión pendiente"
        }
        val actualizada = sesion.copy(
            estado = EstadoSesion.EN_MARCHA,
            horaInicioReal = ahora,
            horaFinEsperada = sesion.duracionPlanificadaMinutos?.let { ahora.plusMinutes(it.toLong()) },
            tiempoTrabajadoMinutos = 0,
            inicioTramoActual = ahora,
            avisoFinalizacionEn = null
        )
        sesionDao.updateSesion(actualizada)
        sesion.actividadId?.let { actividadDao.marcarEnProgresoSiPendiente(it) }
        sesion.subtareaId?.let { subtareaDao.marcarEnProgresoSiPendiente(it) }
        // Ya no está Pendiente (cancela RN-PLA-17) y, si hay duración, programa
        // el aviso de fin de sesión (RN-PLA-19).
        actualizarProgramacionTransicion(actualizada)
        reprogramarAvisoDeSesion(actualizada)
    }

    /**
     * Pausar (acción manual): suma los minutos del tramo activo al tiempo
     * trabajado, detiene el conteo y guarda en [Sesion.progreso] el porcentaje
     * declarado por el usuario (0..100) en ese momento; si se envía null se
     * conserva el progreso actual. Ese valor es la única fuente de verdad del
     * avance y nunca se infiere del tiempo.
     */
    suspend fun pausarSesion(
        id: Long,
        progreso: Int?,
        ahora: LocalDateTime = LocalDateTime.now()
    ) {
        val sesion = sesionDao.getSesionById(id)
            ?: throw IllegalArgumentException("La sesión no existe")
        require(sesion.estado == EstadoSesion.EN_MARCHA) {
            "Solo se puede pausar una sesión en marcha"
        }
        require(progreso == null || progreso in 0..100) {
            "El progreso de la sesión debe estar entre 0 y 100"
        }
        val inicioTramo = sesion.inicioTramoActual
            ?: sesion.horaInicioReal
            ?: throw IllegalStateException("La sesión no tiene un inicio registrado")
        val actualizada = sesion.copy(
            estado = EstadoSesion.PAUSADA,
            tiempoTrabajadoMinutos = sesion.tiempoTrabajadoMinutos + minutosTranscurridos(inicioTramo, ahora),
            // El progreso declarado SOBRESCRIBE el avance de la sesión; si no
            // se declara nada, se conserva el actual.
            progreso = progreso ?: sesion.progreso,
            inicioTramoActual = null,
            // Pausar es un cambio de estado: cancela avisos y limpia la marca.
            avisoFinalizacionEn = null
        )
        sesionDao.updateSesion(actualizada)
        recalcularTrasCambioDeSesion(sesion, actualizada)
        actualizarProgramacionTransicion(actualizada)
        cancelarAvisosDeSesion(actualizada.id)
    }

    /**
     * Reanudar (acción manual): vuelve a EN_MARCHA y abre un nuevo tramo de
     * conteo desde [ahora]. Conserva el tiempo acumulado, horaInicioReal y
     * horaFinEsperada. Es un cambio de estado distinto de iniciar: cancela los
     * avisos de fin de sesión y limpia la marca si existía (no los reprograma).
     */
    suspend fun reanudarSesion(id: Long, ahora: LocalDateTime = LocalDateTime.now()) {
        val sesion = sesionDao.getSesionById(id)
            ?: throw IllegalArgumentException("La sesión no existe")
        require(sesion.estado == EstadoSesion.PAUSADA) {
            "Solo se puede reanudar una sesión pausada"
        }
        val actualizada = sesion.copy(
            estado = EstadoSesion.EN_MARCHA,
            inicioTramoActual = ahora,
            avisoFinalizacionEn = null
        )
        sesionDao.updateSesion(actualizada)
        actualizarProgramacionTransicion(actualizada)
        cancelarAvisosDeSesion(actualizada.id)
    }

    /**
     * Finalizar (acción manual): si está en marcha suma el tramo activo; si
     * estaba pausada, el tiempo ya acumulado. Pasa a FINALIZADA. NO completa
     * automáticamente la actividad ni la subtarea asociada.
     */
    suspend fun finalizarSesion(id: Long, ahora: LocalDateTime = LocalDateTime.now()) {
        val sesion = sesionDao.getSesionById(id)
            ?: throw IllegalArgumentException("La sesión no existe")
        require(sesion.estado == EstadoSesion.EN_MARCHA || sesion.estado == EstadoSesion.PAUSADA) {
            "Solo se puede finalizar una sesión en marcha o pausada"
        }
        val tiempoExtra = if (sesion.estado == EstadoSesion.EN_MARCHA) {
            val inicioTramo = sesion.inicioTramoActual
                ?: sesion.horaInicioReal
                ?: throw IllegalStateException("La sesión no tiene un inicio registrado")
            minutosTranscurridos(inicioTramo, ahora)
        } else {
            0
        }
        val actualizada = sesion.copy(
            estado = EstadoSesion.FINALIZADA,
            tiempoTrabajadoMinutos = sesion.tiempoTrabajadoMinutos + tiempoExtra,
            // Al finalizar la sesión como unidad queda al 100 % y se acredita
            // el progreso restante; NO completa automáticamente la actividad
            // ni la subtarea (su estado sigue siendo manual).
            progreso = 100,
            inicioTramoActual = null,
            avisoFinalizacionEn = null
        )
        sesionDao.updateSesion(actualizada)
        recalcularTrasCambioDeSesion(sesion, actualizada)
        actualizarProgramacionTransicion(actualizada)
        cancelarAvisosDeSesion(actualizada.id)
    }

    /**
     * Transición automática RN-PLA-17 (la invoca [com.example.planner.work.TransicionSesionWorker]):
     * marca la sesión como INCOMPLETA solo si sigue PENDIENTE y, si se indicó
     * [disparoEsperado], conserva exactamente la programación que originó el
     * trabajo. Si la sesión no existe, ya cambió de estado o fue reprogramada,
     * no hace nada. Devuelve `true` si aplicó la transición.
     */
    suspend fun marcarSesionIncompletaSiPendiente(
        sesionId: Long,
        disparoEsperado: LocalDateTime? = null
    ): Boolean {
        val sesion = sesionDao.getSesionById(sesionId) ?: return false
        if (sesion.estado != EstadoSesion.PENDIENTE) return false
        val disparo = sesion.fechaHoraTransicionIncompleta() ?: return false
        if (disparoEsperado != null && disparo != disparoEsperado) return false

        val actualizada = sesion.copy(
            estado = EstadoSesion.INCOMPLETA,
            avisoFinalizacionEn = null
        )
        sesionDao.updateSesion(actualizada)
        recalcularTrasCambioDeSesion(sesion, actualizada)
        programadorTransicion.cancelarAvisoSesion(sesionId)
        programadorTransicion.cancelarIncompletaPorAviso(sesionId)
        return true
    }

    /**
     * Primer Worker del aviso de fin de sesión (RN-PLA-19/20). Relee la sesión
     * y solo actúa si sigue EN_MARCHA y conserva exactamente [horaFinEsperada]:
     * guarda `avisoFinalizacionEn = ahora` y programa la transición a INCOMPLETA
     * 2 horas después de [ahora]. Devuelve los datos para la notificación, o
     * `null` si no corresponde avisar (no-op).
     */
    suspend fun registrarAvisoFinalizacionSesion(
        sesionId: Long,
        horaFinEsperada: LocalDateTime,
        ahora: LocalDateTime = LocalDateTime.now()
    ): AvisoFinalizacionParaNotificar? {
        val sesion = sesionDao.getSesionById(sesionId) ?: return null
        if (sesion.estado != EstadoSesion.EN_MARCHA) return null
        if (sesion.horaFinEsperada != horaFinEsperada) return null
        // Si ya hay un aviso pendiente de respuesta, no se reinicia su marca
        // ni su plazo de 2 horas.
        if (sesion.avisoFinalizacionEn != null) return null
        val destino = resolverDestinoNotificacionSesion(sesion) ?: return null

        val actualizada = sesion.copy(avisoFinalizacionEn = ahora)
        sesionDao.updateSesion(actualizada)
        programadorTransicion.programarIncompletaPorAviso(
            sesionId = sesionId,
            fechaHoraDisparo = ahora.plusHours(HORAS_INCOMPLETA_POR_AVISO_SESION)
        )
        return AvisoFinalizacionParaNotificar(
            sesionId = sesionId,
            actividadId = destino.first,
            nombreActividadOSubtarea = destino.second,
            avisoEn = ahora
        )
    }

    /**
     * Segundo Worker del aviso de fin de sesión (RN-PLA-20). Relee la sesión y
     * solo la marca INCOMPLETA si sigue EN_MARCHA y [Sesion.avisoFinalizacionEn]
     * conserva exactamente [avisoEsperado]. Si el usuario confirmó que continúa
     * (marca limpiada), pausó/finalizó o cambió el estado, no hace nada.
     */
    suspend fun marcarSesionIncompletaPorAviso(
        sesionId: Long,
        avisoEsperado: LocalDateTime
    ): Boolean {
        val sesion = sesionDao.getSesionById(sesionId) ?: return false
        if (sesion.estado != EstadoSesion.EN_MARCHA) return false
        if (sesion.avisoFinalizacionEn != avisoEsperado) return false

        val actualizada = sesion.copy(
            estado = EstadoSesion.INCOMPLETA,
            avisoFinalizacionEn = null,
            inicioTramoActual = null
        )
        sesionDao.updateSesion(actualizada)
        recalcularTrasCambioDeSesion(sesion, actualizada)
        // El aviso ya se ejecutó y la sesión deja de estar en marcha: no debe
        // quedar ningún aviso pendiente. No se cancela este mismo trabajo único
        // (está en ejecución); solo el aviso previo, por si quedara algo.
        programadorTransicion.cancelarAvisoSesion(sesionId)
        return true
    }

    /**
     * Confirmación en la app del aviso de fin de sesión: el usuario indica que
     * sigue trabajando. Limpia [Sesion.avisoFinalizacionEn], cancela el trabajo
     * `incompleta_por_aviso_sesion_<id>` y conserva la sesión EN_MARCHA con la
     * misma [Sesion.horaFinEsperada] (no se recalcula ni se reprograma aviso).
     */
    suspend fun confirmarContinuarSesion(sesionId: Long): Boolean {
        val sesion = sesionDao.getSesionById(sesionId) ?: return false
        if (sesion.estado != EstadoSesion.EN_MARCHA) return false
        if (sesion.avisoFinalizacionEn == null) return false

        val actualizada = sesion.copy(avisoFinalizacionEn = null)
        sesionDao.updateSesion(actualizada)
        programadorTransicion.cancelarIncompletaPorAviso(sesionId)
        return true
    }

    /** Actividad padre y nombre (actividad o subtarea) para la notificación. */
    private suspend fun resolverDestinoNotificacionSesion(
        sesion: Sesion
    ): Pair<Long, String>? {
        sesion.subtareaId?.let { subtareaId ->
            val subtarea = subtareaDao.getSubtareaById(subtareaId) ?: return null
            return subtarea.actividadId to subtarea.nombre
        }
        val actividadId = sesion.actividadId ?: return null
        val actividad = actividadDao.getActividadById(actividadId) ?: return null
        return actividad.id to actividad.nombre
    }

    /**
     * Eliminar una sesión solo borra esa fila. No toca el estado de la
     * actividad ni de la subtarea asociada. Si el grupo está en modo
     * personalizado, los pesos restantes deben seguir sumando 100 %; para
     * ajustarlos en la misma operación se usa [eliminarSesionConPesos].
     */
    suspend fun eliminarSesion(sesion: Sesion) =
        eliminarSesionConPesos(sesion, PesosActividad(), emptyMap())

    /**
     * Elimina una sesión aplicando primero los ajustes de pesos a las unidades
     * restantes de su grupo. Si el grupo resultante es personalizado inválido
     * se lanza [PesosInvalidosException] y no se borra nada.
     */
    suspend fun eliminarSesionConPesos(
        sesion: Sesion,
        pesosActividad: PesosActividad = PesosActividad(),
        pesosSubtarea: Map<Long, Int?> = emptyMap()
    ) {
        val existente = sesionDao.getSesionById(sesion.id) ?: sesion
        if (existente.subtareaId != null) {
            val grupo = cargarGrupoSubtarea(
                subtareaId = existente.subtareaId,
                ajustes = pesosSubtarea,
                excluirSesionId = existente.id
            )
            validarPesosDeUnidades(grupo.map { UnidadProgreso(it.pesoPorcentual, it.progreso) })
            guardarPesosDeSesionesExistentes(grupo)
        } else if (existente.actividadId != null) {
            val grupo = cargarGrupoActividad(
                actividadId = existente.actividadId,
                ajustes = pesosActividad,
                excluirSesionId = existente.id
            )
            validarPesosDeUnidades(grupo.unidades)
            guardarPesosDeSesionesExistentes(grupo.sesionesDirectas)
            guardarPesosDeSubtareasExistentes(grupo.subtareas)
        }
        sesionDao.deleteSesion(existente)
        recalcularTrasCambioDeSesion(existente, null)
        programadorTransicion.cancelarIncompleta(existente.id)
        cancelarAvisosDeSesion(existente.id)
    }

    // ------------------------------------------------------ Pesos de progreso

    /**
     * Guarda todos los pesos del grupo de una actividad (subtareas + sesiones
     * directas) de forma atómica: valida primero y no escribe nada si el modo
     * personalizado no suma 100 %. Las unidades omitidas en los mapas conservan
     * su peso actual; para pasar a modo equitativo hay que enviar `null` en
     * todas las unidades.
     */
    suspend fun actualizarPesosActividad(actividadId: Long, pesosActividad: PesosActividad) {
        val actuales = obtenerUnidadesActividad(actividadId)
        val idsSesiones = actuales
            .filter { it.tipo == TipoUnidadGrupo.SESION_DIRECTA }
            .map { it.id }
            .toSet()
        val idsSubtareas = actuales
            .filter { it.tipo == TipoUnidadGrupo.SUBTAREA }
            .map { it.id }
            .toSet()
        require(pesosActividad.porSesion.keys.all { it in idsSesiones }) {
            "El ajuste de pesos incluye una sesión que no pertenece al grupo de la actividad"
        }
        require(pesosActividad.porSubtarea.keys.all { it in idsSubtareas }) {
            "El ajuste de pesos incluye una subtarea que no pertenece al grupo de la actividad"
        }
        val grupo = cargarGrupoActividad(actividadId, pesosActividad)
        validarPesosDeUnidades(grupo.unidades)
        guardarPesosDeSesionesExistentes(grupo.sesionesDirectas)
        guardarPesosDeSubtareasExistentes(grupo.subtareas)
        recalcularProgresoDeActividad(actividadId)
    }

    /** Guarda los pesos de las sesiones de una subtarea validando el grupo completo. */
    suspend fun actualizarPesosSubtarea(subtareaId: Long, pesosPorSesion: Map<Long, Int?>) {
        val actuales = sesionDao.getSesionesDeSubtarea(subtareaId)
        val ids = actuales.map { it.id }.toSet()
        require(pesosPorSesion.keys.all { it in ids }) {
            "El ajuste de pesos incluye una sesión que no pertenece al grupo de la subtarea"
        }
        val grupo = cargarGrupoSubtarea(subtareaId, pesosPorSesion)
        validarPesosDeUnidades(grupo.map { UnidadProgreso(it.pesoPorcentual, it.progreso) })
        guardarPesosDeSesionesExistentes(grupo)
        recalcularProgresoDeSubtarea(subtareaId)
        subtareaDao.getSubtareaById(subtareaId)?.let { subtarea ->
            recalcularProgresoDeActividad(subtarea.actividadId)
        }
    }

    /**
     * Unidades actuales del grupo de una actividad (subtareas + sesiones
     * directas), en el mismo orden que usa el cálculo. Lo consume la UI para
     * mostrar y resolver el reequilibrio de pesos sin duplicar consultas.
     */
    suspend fun obtenerUnidadesActividad(actividadId: Long): List<UnidadGrupoInfo> {
        val subtareas = subtareaDao.getSubtareasDeActividad(actividadId)
        val directas = sesionDao.getSesionesDeActividad(actividadId).filter { it.subtareaId == null }
        return subtareas.map {
            UnidadGrupoInfo(
                tipo = TipoUnidadGrupo.SUBTAREA,
                id = it.id,
                nombre = it.nombre,
                pesoPorcentual = it.pesoPorcentual
            )
        } + directas.map { sesion ->
            UnidadGrupoInfo(
                tipo = TipoUnidadGrupo.SESION_DIRECTA,
                id = sesion.id,
                nombre = nombreUnidadSesion(sesion),
                pesoPorcentual = sesion.pesoPorcentual
            )
        }
    }

    /** Sesiones que forman el grupo de pesos de una subtarea. */
    suspend fun obtenerUnidadesSubtarea(subtareaId: Long): List<UnidadGrupoInfo> =
        sesionDao.getSesionesDeSubtarea(subtareaId).map { sesion ->
            UnidadGrupoInfo(
                tipo = TipoUnidadGrupo.SESION_SUBTAREA,
                id = sesion.id,
                nombre = nombreUnidadSesion(sesion),
                pesoPorcentual = sesion.pesoPorcentual
            )
        }

    suspend fun subtareaTieneSesiones(subtareaId: Long): Boolean =
        sesionDao.getSesionesDeSubtarea(subtareaId).isNotEmpty()

    private fun nombreUnidadSesion(sesion: Sesion): String {
        val fecha = sesion.fechaHoraProgramada
        return if (fecha == null) {
            "Sesión #${sesion.id} (sin programar)"
        } else {
            "Sesión #${sesion.id} (${fecha.format(FORMATO_SESION_GRUPO)})"
        }
    }

    // ----------------------------------------------------------- Disponibilidad
    // La disponibilidad solo se consulta para advertir de conflictos antes de
    // guardar. Ninguna operación de aquí toca sesiones, actividades ni
    // subtareas; tampoco restringe la creación de sesiones fuera de horario.

    /**
     * Garantiza que existan las 7 filas fijas de disponibilidad habitual
     * (LUNES..DOMINGO, disponibles por defecto y sin intervalos). Es idempotente:
     * usa IGNORE sobre el índice único de `diaSemana`, así que no pisa una
     * configuración ya guardada. Se invoca al abrir la pantalla y antes de
     * guardar, cubriendo también instalaciones nuevas donde Room crea las
     * tablas sin ejecutar la migración.
     */
    suspend fun asegurarDisponibilidadHabitual() {
        DiaSemana.entries.forEach { dia ->
            disponibilidadHabitualDao.insertarHabitualSiFalta(
                DisponibilidadHabitual(diaSemana = dia, noDisponible = false)
            )
        }
    }

    fun observarDisponibilidadHabitual(): Flow<List<DisponibilidadHabitualConIntervalos>> =
        disponibilidadHabitualDao.observarDisponibilidadCompleta()

    fun observarExcepcionesDisponibilidad(): Flow<List<DisponibilidadExcepcionConIntervalos>> =
        disponibilidadExcepcionDao.observarExcepcionesCompletas()

    suspend fun getDisponibilidadHabitualCompleta(): List<DisponibilidadHabitualConIntervalos> =
        disponibilidadHabitualDao.getDisponibilidadCompleta()

    suspend fun getExcepcionesDisponibilidadCompletas(): List<DisponibilidadExcepcionConIntervalos> =
        disponibilidadExcepcionDao.getExcepcionesCompletas()

    /**
     * Guarda la configuración completa de un día de la semana: `noDisponible`
     * y sus intervalos. Si `noDisponible` es true se descartan los intervalos.
     * Los intervalos deben tener inicio < fin; se ordenan por hora de inicio.
     * No modifica ninguna sesión.
     */
    suspend fun guardarDiaHabitual(
        diaSemana: DiaSemana,
        noDisponible: Boolean,
        intervalos: List<RangoHorario>
    ) {
        val normalizados = normalizarIntervalos(intervalos, noDisponible)
        asegurarDisponibilidadHabitual()
        val fila = disponibilidadHabitualDao.getHabitualPorDia(diaSemana)
            ?: throw IllegalStateException("No se encontró el día $diaSemana en la disponibilidad habitual")
        disponibilidadHabitualDao.reemplazarDia(fila.id, noDisponible, normalizados)
    }

    /**
     * Crea o actualiza (upsert por fecha única) la excepción de [fecha] y
     * reemplaza sus intervalos. Si `noDisponible` es true se descartan los
     * intervalos. No modifica el horario habitual ni ninguna sesión.
     */
    suspend fun guardarExcepcion(
        fecha: LocalDate,
        noDisponible: Boolean,
        intervalos: List<RangoHorario>
    ) {
        val normalizados = normalizarIntervalos(intervalos, noDisponible)
        disponibilidadExcepcionDao.guardarExcepcion(fecha, noDisponible, normalizados)
    }

    /** Elimina la excepción y, en cascada por FK, sus intervalos. */
    suspend fun eliminarExcepcion(id: Long) {
        disponibilidadExcepcionDao.eliminarExcepcionPorId(id)
    }

    /** Sesiones programadas en una fecha concreta (para el chequeo de conflicto). */
    suspend fun getSesionesProgramadasEnFecha(fecha: LocalDate): List<SesionCalendario> =
        sesionDao.getSesionesProgramadasEnRango(
            inicio = fecha.atStartOfDay(),
            finExclusivo = fecha.plusDays(1).atStartOfDay()
        )

    /** Sesiones programadas que caen en un día de la semana (chequeo de conflicto). */
    suspend fun getSesionesProgramadasEnDiaSemana(diaSemana: DiaSemana): List<SesionCalendario> =
        sesionDao.getSesionesProgramadasEnDiaSemana(diaSemana.numeroDiaSemanaSqlite())

    private fun normalizarIntervalos(
        intervalos: List<RangoHorario>,
        noDisponible: Boolean
    ): List<RangoHorario> {
        if (noDisponible) return emptyList()
        return intervalos
            .onEach { rango ->
                require(rango.horaInicio.isBefore(rango.horaFin)) {
                    "La hora de fin del intervalo debe ser posterior a la hora de inicio"
                }
            }
            .sortedWith(compareBy<RangoHorario> { it.horaInicio }.thenBy { it.horaFin })
    }

    /**
     * SQLite `strftime('%w', ...)` numera los días 0 = domingo, 1 = lunes, ...,
     * 6 = sábado. Se traduce aquí para no filtrar esa convención hacia el dominio.
     */
    private fun DiaSemana.numeroDiaSemanaSqlite(): Int = when (this) {
        DiaSemana.DOMINGO -> 0
        DiaSemana.LUNES -> 1
        DiaSemana.MARTES -> 2
        DiaSemana.MIERCOLES -> 3
        DiaSemana.JUEVES -> 4
        DiaSemana.VIERNES -> 5
        DiaSemana.SABADO -> 6
    }

    // ------------------------------------------------- Progreso y pesos (helpers)

    private suspend fun cargarGrupoActividad(
        actividadId: Long,
        ajustes: PesosActividad = PesosActividad(),
        sesionExtra: Sesion? = null,
        excluirSesionId: Long? = null,
        subtareaExtra: Subtarea? = null,
        excluirSubtareaId: Long? = null
    ): GrupoActividad {
        val todasDirectas = sesionDao.getSesionesDeActividad(actividadId)
            .filter { it.subtareaId == null }
        val todasSubtareas = subtareaDao.getSubtareasDeActividad(actividadId)

        // Se aplican solo los ajustes que pertenecen a este grupo. Así una
        // edición que mueve una sesión entre grupos puede traer en el mismo
        // mapa ajustes para el grupo de origen y para el de destino.
        val sesiones = todasDirectas
            .filter { it.id != excluirSesionId }
            .map { sesion ->
                if (ajustes.porSesion.containsKey(sesion.id)) {
                    sesion.copy(pesoPorcentual = ajustes.porSesion[sesion.id])
                } else {
                    sesion
                }
            }
            .let { lista ->
                if (sesionExtra != null &&
                    sesionExtra.subtareaId == null &&
                    sesionExtra.actividadId == actividadId
                ) {
                    lista + sesionExtra
                } else {
                    lista
                }
            }

        val subtareas = todasSubtareas
            .filter { it.id != excluirSubtareaId }
            .map { subtarea ->
                if (ajustes.porSubtarea.containsKey(subtarea.id)) {
                    subtarea.copy(pesoPorcentual = ajustes.porSubtarea[subtarea.id])
                } else {
                    subtarea
                }
            }
            .let { lista ->
                if (subtareaExtra != null && subtareaExtra.actividadId == actividadId) {
                    lista + subtareaExtra
                } else {
                    lista
                }
            }

        return GrupoActividad(sesionesDirectas = sesiones, subtareas = subtareas)
    }

    private suspend fun cargarGrupoSubtarea(
        subtareaId: Long,
        ajustes: Map<Long, Int?> = emptyMap(),
        sesionExtra: Sesion? = null,
        excluirSesionId: Long? = null
    ): List<Sesion> {
        val actuales = sesionDao.getSesionesDeSubtarea(subtareaId)
        return actuales
            .filter { it.id != excluirSesionId }
            .map { sesion ->
                if (ajustes.containsKey(sesion.id)) {
                    sesion.copy(pesoPorcentual = ajustes[sesion.id])
                } else {
                    sesion
                }
            }
            .let { lista ->
                if (sesionExtra != null && sesionExtra.subtareaId == subtareaId) {
                    lista + sesionExtra
                } else {
                    lista
                }
            }
    }

    private fun validarPesosDeUnidades(unidades: List<UnidadProgreso>) {
        val validacion = validarPesos(unidades)
        if (!validacion.esValida) {
            throw PesosInvalidosException(
                validacion.error ?: "Los pesos del grupo no son válidos"
            )
        }
    }

    private suspend fun guardarPesosDeSesionesExistentes(sesiones: List<Sesion>) {
        sesiones.filter { it.id > 0 }.forEach { sesion ->
            val actual = sesionDao.getSesionById(sesion.id) ?: return@forEach
            if (actual.pesoPorcentual != sesion.pesoPorcentual) {
                sesionDao.updateSesion(actual.copy(pesoPorcentual = sesion.pesoPorcentual))
            }
        }
    }

    private suspend fun guardarPesosDeSubtareasExistentes(subtareas: List<Subtarea>) {
        subtareas.filter { it.id > 0 }.forEach { subtarea ->
            val actual = subtareaDao.getSubtareaById(subtarea.id) ?: return@forEach
            if (actual.pesoPorcentual != subtarea.pesoPorcentual) {
                subtareaDao.updateSubtarea(actual.copy(pesoPorcentual = subtarea.pesoPorcentual))
            }
        }
    }

    private suspend fun recalcularProgresoDeSubtarea(subtareaId: Long) {
        val subtarea = subtareaDao.getSubtareaById(subtareaId) ?: return
        val sesiones = sesionDao.getSesionesDeSubtarea(subtareaId)
        if (sesiones.isEmpty()) return
        val resultado = calcularProgresoUnidades(
            sesiones.map { UnidadProgreso(it.pesoPorcentual, it.progreso) }
        )
        val nuevo = resultado.progreso ?: return
        if (subtarea.progreso != nuevo) {
            subtareaDao.updateSubtarea(subtarea.copy(progreso = nuevo))
        }
    }

    private suspend fun recalcularProgresoDeActividad(actividadId: Long) {
        val actividad = actividadDao.getActividadById(actividadId) ?: return
        val subtareas = subtareaDao.getSubtareasDeActividad(actividadId)
        val sesionesDirectas = sesionDao.getSesionesDeActividad(actividadId)
            .filter { it.subtareaId == null }
        if (subtareas.isEmpty() && sesionesDirectas.isEmpty()) return
        val unidades = subtareas.map { UnidadProgreso(it.pesoPorcentual, it.progreso) } +
            sesionesDirectas.map { UnidadProgreso(it.pesoPorcentual, it.progreso) }
        val resultado = calcularProgresoUnidades(unidades)
        val nuevo = resultado.progreso ?: return
        if (actividad.progreso != nuevo) {
            actividadDao.updateActividad(actividad.copy(progreso = nuevo))
        }
    }

    private suspend fun recalcularTrasCambioDeSesion(antigua: Sesion?, nueva: Sesion?) {
        val subtareaIds = listOfNotNull(antigua?.subtareaId, nueva?.subtareaId).toSet()
        subtareaIds.forEach { recalcularProgresoDeSubtarea(it) }

        val actividades = mutableSetOf<Long>()
        antigua?.actividadId?.let { actividades += it }
        nueva?.actividadId?.let { actividades += it }
        subtareaIds.forEach { id ->
            subtareaDao.getSubtareaById(id)?.let { actividades += it.actividadId }
        }
        actividades.forEach { recalcularProgresoDeActividad(it) }
    }

    /**
     * Punto único que decide la programación automática de RN-PLA-17:
     * - Pendiente con fecha programada -> programa/reemplaza
     *   `incompleta_sesion_<id>`;
     * - cualquier otro caso -> cancela ese trabajo.
     */
    private fun actualizarProgramacionTransicion(sesion: Sesion) {
        val disparo = sesion.fechaHoraTransicionIncompleta()
        if (disparo != null) {
            programadorTransicion.programarIncompleta(sesion.id, disparo)
        } else {
            programadorTransicion.cancelarIncompleta(sesion.id)
        }
    }

    /**
     * RN-PLA-19: programa/reemplaza el aviso `aviso_sesion_<id>` en
     * horaFinEsperada + 15 min (o lo cancela si no hay hora de fin esperada) y
     * cancela cualquier transición anterior por aviso. Se usa al iniciar y al
     * editar la duración mientras la sesión está EN_MARCHA.
     */
    private fun reprogramarAvisoDeSesion(sesion: Sesion) {
        val disparoAviso = sesion.fechaHoraAvisoFinalizacion()
        if (disparoAviso != null) {
            programadorTransicion.programarAvisoSesion(sesion.id, disparoAviso)
        } else {
            programadorTransicion.cancelarAvisoSesion(sesion.id)
        }
        programadorTransicion.cancelarIncompletaPorAviso(sesion.id)
    }

    /** Cancela ambos trabajos del aviso de fin de sesión de una sesión. */
    private fun cancelarAvisosDeSesion(sesionId: Long) {
        programadorTransicion.cancelarAvisoSesion(sesionId)
        programadorTransicion.cancelarIncompletaPorAviso(sesionId)
    }

    /**
     * Punto único de programación de los avisos de vencimiento de una
     * actividad: siempre cancela los cuatro trabajos posibles y luego programa
     * solo los momentos futuros que correspondan según el estado y la fecha/hora
     * límite actuales. Si está COMPLETADA o no tiene fecha límite, no programa
     * ninguno.
     */
    private fun reprogramarAvisosActividad(actividad: Actividad, ahora: LocalDateTime) {
        programadorAvisoActividad.cancelarAvisosActividad(actividad.id)
        val avisos: List<AvisoVencimientoActividad> =
            actividad.avisosVencimientoProgramables(ahora)
        avisos.forEach { aviso ->
            programadorAvisoActividad.programarAvisoActividad(actividad.id, aviso)
        }
    }

    // ------------------------------------------------------------- Normalización
    // Los formularios ya validan y muestran errores amigables; estos require son
    // la última barrera para que no se guarden datos inválidos por otro camino.

    private fun normalizar(ciclo: CicloAcademico): CicloAcademico {
        val nombre = ciclo.nombre.trim()
        require(nombre.isNotEmpty()) { "El nombre del ciclo es obligatorio" }
        require(!ciclo.fechaFin.isBefore(ciclo.fechaInicio)) {
            "La fecha de fin no puede ser anterior a la fecha de inicio"
        }
        return ciclo.copy(nombre = nombre)
    }

    private fun normalizar(curso: Curso): Curso {
        val nombre = curso.nombre.trim()
        require(nombre.isNotEmpty()) { "El nombre del curso es obligatorio" }
        return curso.copy(nombre = nombre)
    }

    private fun normalizar(bloque: BloqueDeClase): BloqueDeClase {
        require(bloque.cursoId > 0) {
            "El bloque de clase debe pertenecer a un curso existente"
        }
        require(bloque.horaInicio.isBefore(bloque.horaFin)) {
            "La hora de fin del bloque debe ser posterior a la hora de inicio"
        }
        return bloque
    }

    private fun normalizar(actividad: Actividad): Actividad {
        val nombre = actividad.nombre.trim()
        require(nombre.isNotEmpty()) { "El nombre de la actividad es obligatorio" }
        val esfuerzo = actividad.esfuerzoEstimado
        require(esfuerzo == null || (esfuerzo.isFinite() && esfuerzo > 0.0)) {
            "El esfuerzo estimado debe ser un número mayor que 0"
        }
        require(actividad.progreso in 0..100) {
            "El progreso debe ser un número entero entre 0 y 100"
        }
        require(actividad.horaLimite == null || actividad.fechaLimite != null) {
            "La hora límite solo puede indicarse si hay una fecha límite"
        }
        return actividad.copy(
            nombre = nombre,
            descripcion = actividad.descripcion?.trim()?.ifEmpty { null }
        )
    }

    private fun normalizar(subtarea: Subtarea): Subtarea {
        val nombre = subtarea.nombre.trim()
        require(nombre.isNotEmpty()) { "El nombre de la subtarea es obligatorio" }
        require(subtarea.actividadId > 0) {
            "La subtarea debe pertenecer a una actividad existente"
        }
        require(subtarea.progreso in 0..100) {
            "El progreso de la subtarea debe estar entre 0 y 100"
        }
        subtarea.pesoPorcentual?.let { peso ->
            require(peso in 0..100) {
                "El peso porcentual debe ser un número entero entre 0 y 100"
            }
        }
        return subtarea.copy(
            nombre = nombre,
            descripcion = subtarea.descripcion?.trim()?.ifEmpty { null }
        )
    }

    private fun normalizarSesion(sesion: Sesion): Sesion {
        val tieneActividad = sesion.actividadId != null
        val tieneSubtarea = sesion.subtareaId != null
        require(tieneActividad != tieneSubtarea) {
            "La sesión debe estar asociada a una actividad o a una subtarea, nunca a ambas ni a ninguna"
        }
        require(sesion.actividadId == null || sesion.actividadId > 0) {
            "La actividad asociada no es válida"
        }
        require(sesion.subtareaId == null || sesion.subtareaId > 0) {
            "La subtarea asociada no es válida"
        }
        sesion.duracionPlanificadaMinutos?.let { duracion ->
            require(duracion > 0) { "La duración planificada debe ser mayor que 0 minutos" }
        }
        require(sesion.progreso in 0..100) {
            "El progreso de la sesión debe estar entre 0 y 100"
        }
        sesion.pesoPorcentual?.let { peso ->
            require(peso in 0..100) {
                "El peso porcentual debe ser un número entero entre 0 y 100"
            }
        }
        require(sesion.tiempoTrabajadoMinutos >= 0) {
            "El tiempo trabajado no puede ser negativo"
        }
        return sesion
    }

    /**
     * Expone la validación bloqueante de sesión contra sesión para que el
     * ViewModel pueda comprobarla antes de mostrar avisos no bloqueantes de
     * bloques de clase. El guardado real la vuelve a aplicar siempre.
     */
    suspend fun validarSesionSinSuperposicion(sesion: Sesion) = validarSinSuperposicion(sesion)

    private suspend fun validarSinSuperposicion(sesion: Sesion) {
        if (sesion.fechaHoraProgramada == null || sesion.duracionPlanificadaMinutos == null) return
        val otras = sesionDao.getSesionesConHorario(sesion.id)
        val conflicto = otras.firstOrNull { sesion.seSuperponeCon(it) }
        if (conflicto != null) throw SesionSuperpuestaException(conflicto)
    }

    private fun minutosTranscurridos(desde: LocalDateTime, hasta: LocalDateTime): Int =
        Duration.between(desde, hasta).toMinutes().coerceIn(0L, Int.MAX_VALUE.toLong()).toInt()

    private companion object {
        val FORMATO_SESION_GRUPO: DateTimeFormatter = DateTimeFormatter.ofPattern("dd/MM HH:mm")
    }
}
