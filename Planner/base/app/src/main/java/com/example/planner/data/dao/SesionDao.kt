package com.example.planner.data.dao

import androidx.room.Dao
import androidx.room.Delete
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.Query
import androidx.room.Update
import com.example.planner.data.model.Sesion
import com.example.planner.data.model.SesionCalendario
import kotlinx.coroutines.flow.Flow
import java.time.LocalDateTime

@Dao
interface SesionDao {

    /**
     * Sesiones de una actividad: las asociadas directamente a ella y las
     * asociadas a cualquiera de sus subtareas. Orden: primero las programadas
     * cronológicamente y al final las "no programadas" (fecha NULL).
     */
    @Query(
        """
        SELECT * FROM sesiones
        WHERE actividadId = :actividadId
           OR subtareaId IN (SELECT id FROM subtareas WHERE actividadId = :actividadId)
        ORDER BY (fechaHoraProgramada IS NULL) ASC, fechaHoraProgramada ASC, id ASC
        """
    )
    fun observarSesionesDeActividad(actividadId: Long): Flow<List<Sesion>>

    @Query(
        """
        SELECT * FROM sesiones
        WHERE subtareaId = :subtareaId
        ORDER BY (fechaHoraProgramada IS NULL) ASC, fechaHoraProgramada ASC, id ASC
        """
    )
    fun observarSesionesDeSubtarea(subtareaId: Long): Flow<List<Sesion>>

    @Query("SELECT * FROM sesiones WHERE id = :id")
    suspend fun getSesionById(id: Long): Sesion?

    /**
     * Versión puntual de las sesiones de una actividad (directas y de sus
     * subtareas), para recalcular progreso y validar pesos desde el repositorio.
     */
    @Query(
        """
        SELECT * FROM sesiones
        WHERE actividadId = :actividadId
           OR subtareaId IN (SELECT id FROM subtareas WHERE actividadId = :actividadId)
        ORDER BY id ASC
        """
    )
    suspend fun getSesionesDeActividad(actividadId: Long): List<Sesion>

    /** Versión puntual de las sesiones de una subtarea, para recalcular progreso. */
    @Query("SELECT * FROM sesiones WHERE subtareaId = :subtareaId ORDER BY id ASC")
    suspend fun getSesionesDeSubtarea(subtareaId: Long): List<Sesion>

    /**
     * Sesiones programadas cuya fecha-hora de inicio cae en [inicio, finExclusivo).
     * El intervalo es semiabierto para que el lunes 00:00 de la semana siguiente
     * no se cuele en la semana anterior. El JOIN resuelve la actividad padre
     * tanto si la sesión es de la actividad como si es de una subtarea.
     */
    @Query(
        """
        SELECT s.*,
               COALESCE(s.actividadId, sub.actividadId) AS actividadIdPadre,
               a.nombre AS nombreActividad,
               sub.nombre AS nombreSubtarea
        FROM sesiones s
        LEFT JOIN subtareas sub ON sub.id = s.subtareaId
        INNER JOIN actividades a ON a.id = COALESCE(s.actividadId, sub.actividadId)
        WHERE s.fechaHoraProgramada >= :inicio
          AND s.fechaHoraProgramada < :finExclusivo
        ORDER BY s.fechaHoraProgramada ASC, s.id ASC
        """
    )
    fun observarSesionesProgramadasEnRango(
        inicio: LocalDateTime,
        finExclusivo: LocalDateTime
    ): Flow<List<SesionCalendario>>

    // --- Consultas puntuales reutilizadas por la disponibilidad (conflictos) ---

    /**
     * Versión suspendida para una foto única del rango: usado por el chequeo de
     * conflicto de disponibilidad para una fecha concreta. Mismo JOIN y orden
     * que [observarSesionesProgramadasEnRango].
     */
    @Query(
        """
        SELECT s.*,
               COALESCE(s.actividadId, sub.actividadId) AS actividadIdPadre,
               a.nombre AS nombreActividad,
               sub.nombre AS nombreSubtarea
        FROM sesiones s
        LEFT JOIN subtareas sub ON sub.id = s.subtareaId
        INNER JOIN actividades a ON a.id = COALESCE(s.actividadId, sub.actividadId)
        WHERE s.fechaHoraProgramada >= :inicio
          AND s.fechaHoraProgramada < :finExclusivo
        ORDER BY s.fechaHoraProgramada ASC, s.id ASC
        """
    )
    suspend fun getSesionesProgramadasEnRango(
        inicio: LocalDateTime,
        finExclusivo: LocalDateTime
    ): List<SesionCalendario>

    /**
     * Sesiones programadas que caen en un día de la semana concreto.
     *
     * [diaSemanaSqlite] usa la numeración de `strftime('%w', ...)`: 0 =
     * domingo, 1 = lunes, ..., 6 = sábado. El repositorio traduce el enum
     * [com.example.planner.data.model.DiaSemana] a ese número. Se filtra por la
     * fecha local guardada como texto ISO, sin convertir a UTC.
     */
    @Query(
        """
        SELECT s.*,
               COALESCE(s.actividadId, sub.actividadId) AS actividadIdPadre,
               a.nombre AS nombreActividad,
               sub.nombre AS nombreSubtarea
        FROM sesiones s
        LEFT JOIN subtareas sub ON sub.id = s.subtareaId
        INNER JOIN actividades a ON a.id = COALESCE(s.actividadId, sub.actividadId)
        WHERE s.fechaHoraProgramada IS NOT NULL
          AND CAST(strftime('%w', s.fechaHoraProgramada) AS INTEGER) = :diaSemanaSqlite
        ORDER BY s.fechaHoraProgramada ASC, s.id ASC
        """
    )
    suspend fun getSesionesProgramadasEnDiaSemana(diaSemanaSqlite: Int): List<SesionCalendario>

    /** Todas las sesiones sin fecha-hora programada, para la sección "Sin programar". */
    @Query(
        """
        SELECT s.*,
               COALESCE(s.actividadId, sub.actividadId) AS actividadIdPadre,
               a.nombre AS nombreActividad,
               sub.nombre AS nombreSubtarea
        FROM sesiones s
        LEFT JOIN subtareas sub ON sub.id = s.subtareaId
        INNER JOIN actividades a ON a.id = COALESCE(s.actividadId, sub.actividadId)
        WHERE s.fechaHoraProgramada IS NULL
        ORDER BY s.id ASC
        """
    )
    fun observarSesionesSinProgramar(): Flow<List<SesionCalendario>>

    /**
     * Candidatas para comprobar superposición: todas las demás sesiones que
     * tienen fecha y duración (las únicas que ocupan un intervalo conocido).
     * La comparación fina de intervalos se hace en Kotlin con
     * [com.example.planner.data.model.seSuperponeCon] para no depender de
     * funciones de fecha de SQLite y poder probarla de forma determinista.
     */
    @Query(
        """
        SELECT * FROM sesiones
        WHERE id != :excluirId
          AND fechaHoraProgramada IS NOT NULL
          AND duracionPlanificadaMinutos IS NOT NULL
        """
    )
    suspend fun getSesionesConHorario(excluirId: Long): List<Sesion>

    /** ABORT (no REPLACE): REPLACE borraría + insertaría y podría disparar cascadas. */
    @Insert(onConflict = OnConflictStrategy.ABORT)
    suspend fun insertSesion(sesion: Sesion): Long

    @Update(onConflict = OnConflictStrategy.ABORT)
    suspend fun updateSesion(sesion: Sesion)

    @Delete
    suspend fun deleteSesion(sesion: Sesion)

    // --- Conteos para los resúmenes previos a una eliminación en cascada ---

    @Query(
        """
        SELECT COUNT(*) FROM sesiones
        WHERE actividadId = :actividadId
           OR subtareaId IN (SELECT id FROM subtareas WHERE actividadId = :actividadId)
        """
    )
    suspend fun countSesionesInActividad(actividadId: Long): Int

    @Query("SELECT COUNT(*) FROM sesiones WHERE subtareaId = :subtareaId")
    suspend fun countSesionesInSubtarea(subtareaId: Long): Int

    @Query(
        """
        SELECT COUNT(*) FROM sesiones
        WHERE actividadId IN (SELECT id FROM actividades WHERE cursoId = :cursoId)
           OR subtareaId IN (
               SELECT s.id FROM subtareas s
               INNER JOIN actividades a ON a.id = s.actividadId
               WHERE a.cursoId = :cursoId
           )
        """
    )
    suspend fun countSesionesInCurso(cursoId: Long): Int

    @Query(
        """
        SELECT COUNT(*) FROM sesiones
        WHERE actividadId IN (
            SELECT a.id
            FROM actividades a
            INNER JOIN cursos c ON c.id = a.cursoId
            WHERE c.cicloId = :cicloId
        )
        OR subtareaId IN (
            SELECT s.id
            FROM subtareas s
            INNER JOIN actividades a ON a.id = s.actividadId
            INNER JOIN cursos c ON c.id = a.cursoId
            WHERE c.cicloId = :cicloId
        )
        """
    )
    suspend fun countSesionesInCiclo(cicloId: Long): Int
}
