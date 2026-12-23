package com.example.planner.data.dao

import androidx.room.Dao
import androidx.room.Delete
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.Query
import androidx.room.Update
import com.example.planner.data.model.Actividad
import com.example.planner.data.model.ActividadConCurso
import kotlinx.coroutines.flow.Flow
import java.time.LocalDate

@Dao
interface ActividadDao {

    /**
     * LEFT JOIN (no INNER JOIN): las actividades independientes tienen
     * cursoId = NULL. Un INNER JOIN las descartaría porque no encuentran curso
     * con el que emparejar; LEFT JOIN las conserva y devuelve nombreCurso = null.
     *
     * Orden:
     * - `(a.fechaLimite IS NULL) ASC` => primero las que SÍ tienen fecha (0)
     *   y al final las que no tienen (1). En SQLite, ordenar simplemente por
     *   `fechaLimite ASC` pondría los NULL primero, que no es lo deseable.
     * - luego por fecha límite más próxima y por id descendente (desempate estable).
     */
    @Query(
        """
        SELECT a.*, c.nombre AS nombreCurso
        FROM actividades a
        LEFT JOIN cursos c ON c.id = a.cursoId
        ORDER BY (a.fechaLimite IS NULL) ASC, a.fechaLimite ASC, a.id DESC
        """
    )
    fun getAllActividadesConCurso(): Flow<List<ActividadConCurso>>

    @Query(
        """
        SELECT a.*, c.nombre AS nombreCurso
        FROM actividades a
        LEFT JOIN cursos c ON c.id = a.cursoId
        WHERE a.cursoId = :cursoId
        ORDER BY (a.fechaLimite IS NULL) ASC, a.fechaLimite ASC, a.id DESC
        """
    )
    fun getActividadesConCursoByCurso(cursoId: Long): Flow<List<ActividadConCurso>>

    @Query("SELECT * FROM actividades WHERE id = :id")
    suspend fun getActividadById(id: Long): Actividad?

    /**
     * Actividades con fecha límite dentro de [inicio, fin] (ambos inclusive),
     * para los marcadores de la semana del calendario. Las actividades sin
     * fecha límite quedan fuera aunque tengan sesiones: en el calendario solo
     * se marcan por su fecha límite. No se filtra por estado ni por "vencida":
     * las completadas y las vencidas siguen apareciendo.
     */
    @Query(
        """
        SELECT a.*, c.nombre AS nombreCurso
        FROM actividades a
        LEFT JOIN cursos c ON c.id = a.cursoId
        WHERE a.fechaLimite IS NOT NULL
          AND a.fechaLimite >= :inicio
          AND a.fechaLimite <= :fin
        ORDER BY a.fechaLimite ASC, a.id ASC
        """
    )
    fun observarActividadesConCursoEnRangoFechaLimite(
        inicio: LocalDate,
        fin: LocalDate
    ): Flow<List<ActividadConCurso>>

    /**
     * Actividades vencidas (fecha límite anterior a [hoy] y estado distinto de
     * COMPLETADA). Se exponen aparte para que sigan visibles en el calendario
     * aunque su fecha haya quedado en una semana anterior.
     */
    @Query(
        """
        SELECT a.*, c.nombre AS nombreCurso
        FROM actividades a
        LEFT JOIN cursos c ON c.id = a.cursoId
        WHERE a.fechaLimite IS NOT NULL
          AND a.fechaLimite < :hoy
          AND a.estado != 'COMPLETADA'
        ORDER BY a.fechaLimite ASC, a.id ASC
        """
    )
    fun observarActividadesVencidas(hoy: LocalDate): Flow<List<ActividadConCurso>>

    /**
     * Versión observable para la pantalla de detalle: emite la actividad y se
     * vuelve a ejecutar cuando cambia (p. ej. al editarla en el formulario).
     * Emite null si la actividad ya no existe.
     */
    @Query("SELECT * FROM actividades WHERE id = :id")
    fun observarActividad(id: Long): Flow<Actividad?>

    @Query("UPDATE actividades SET estado = 'EN_PROGRESO' WHERE id = :id AND estado = 'PENDIENTE'")
    suspend fun marcarEnProgresoSiPendiente(id: Long)

    @Insert(onConflict = OnConflictStrategy.ABORT)
    suspend fun insertActividad(actividad: Actividad): Long

    @Update(onConflict = OnConflictStrategy.ABORT)
    suspend fun updateActividad(actividad: Actividad)

    @Delete
    suspend fun deleteActividad(actividad: Actividad)
}
