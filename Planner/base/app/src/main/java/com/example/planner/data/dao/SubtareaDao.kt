package com.example.planner.data.dao

import androidx.room.Dao
import androidx.room.Delete
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.Query
import androidx.room.Update
import com.example.planner.data.model.EstadoActividad
import com.example.planner.data.model.Subtarea
import kotlinx.coroutines.flow.Flow

@Dao
interface SubtareaDao {

    /**
     * Flow: la lista se re-emite cuando cambia la tabla `subtareas`. Se ordena
     * por id ascendente para conservar el orden de creación y que la lista no
     * "salte" cuando se cambia el estado o se edita una subtarea.
     */
    @Query("SELECT * FROM subtareas WHERE actividadId = :actividadId ORDER BY id ASC")
    fun getSubtareasByActividad(actividadId: Long): Flow<List<Subtarea>>

    /** Todas las subtareas, para el selector de asociación del formulario global de sesión. */
    @Query("SELECT * FROM subtareas ORDER BY actividadId ASC, id ASC")
    fun observarTodasLasSubtareas(): Flow<List<Subtarea>>

    @Query("SELECT * FROM subtareas WHERE id = :id")
    suspend fun getSubtareaById(id: Long): Subtarea?

    /** Versión puntual de las subtareas de una actividad, para validar pesos y recalcular. */
    @Query("SELECT * FROM subtareas WHERE actividadId = :actividadId ORDER BY id ASC")
    suspend fun getSubtareasDeActividad(actividadId: Long): List<Subtarea>

    /** ABORT (no REPLACE): REPLACE borraría + insertaría y podría disparar cascadas. */
    @Insert(onConflict = OnConflictStrategy.ABORT)
    suspend fun insertSubtarea(subtarea: Subtarea): Long

    @Update(onConflict = OnConflictStrategy.ABORT)
    suspend fun updateSubtarea(subtarea: Subtarea)

    /**
     * Cambio de estado dirigido: actualiza solo esa columna. La actividad padre
     * NO se toca; los estados de actividad y subtarea son independientes.
     */
    @Query("UPDATE subtareas SET estado = :estado WHERE id = :id")
    suspend fun updateEstadoSubtarea(id: Long, estado: EstadoActividad)

    @Query("UPDATE subtareas SET estado = 'EN_PROGRESO' WHERE id = :id AND estado = 'PENDIENTE'")
    suspend fun marcarEnProgresoSiPendiente(id: Long)

    @Delete
    suspend fun deleteSubtarea(subtarea: Subtarea)

    // --- Conteos para los resúmenes previos a una eliminación en cascada ---

    @Query("SELECT COUNT(*) FROM subtareas WHERE actividadId = :actividadId")
    suspend fun countSubtareasInActividad(actividadId: Long): Int

    @Query(
        """
        SELECT COUNT(*) FROM subtareas
        WHERE actividadId IN (SELECT id FROM actividades WHERE cursoId = :cursoId)
        """
    )
    suspend fun countSubtareasInCurso(cursoId: Long): Int

    @Query(
        """
        SELECT COUNT(*) FROM subtareas
        WHERE actividadId IN (
            SELECT a.id
            FROM actividades a
            INNER JOIN cursos c ON c.id = a.cursoId
            WHERE c.cicloId = :cicloId
        )
        """
    )
    suspend fun countSubtareasInCiclo(cicloId: Long): Int
}
