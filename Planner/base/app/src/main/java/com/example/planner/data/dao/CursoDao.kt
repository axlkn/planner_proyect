package com.example.planner.data.dao

import androidx.room.Dao
import androidx.room.Delete
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.Query
import androidx.room.Update
import com.example.planner.data.model.Curso
import com.example.planner.data.model.CursoConCiclo
import kotlinx.coroutines.flow.Flow

@Dao
interface CursoDao {

    @Query("SELECT * FROM cursos WHERE cicloId = :cicloId ORDER BY nombre COLLATE NOCASE ASC, id ASC")
    fun getCursosByCiclo(cicloId: Long): Flow<List<Curso>>

    /**
     * INNER JOIN: devuelve cada curso con el nombre de su ciclo. Se usa en el
     * formulario de actividad (selector de curso) y en el de curso (selector de
     * ciclo). Al ser INNER JOIN, un curso sin ciclo válido no aparecería; la FK
     * obligatoria garantiza que eso no ocurra.
     */
    @Query(
        """
        SELECT c.*, ci.nombre AS nombreCiclo
        FROM cursos c
        INNER JOIN ciclos_academicos ci ON ci.id = c.cicloId
        ORDER BY ci.fechaInicio DESC, c.nombre COLLATE NOCASE ASC
        """
    )
    fun getAllCursosConCiclo(): Flow<List<CursoConCiclo>>

    @Query("SELECT * FROM cursos WHERE id = :id")
    suspend fun getCursoById(id: Long): Curso?

    /** Ver comentario en CicloDao: ABORT evita que un INSERT con id repetido dispare la cascada. */
    @Insert(onConflict = OnConflictStrategy.ABORT)
    suspend fun insertCurso(curso: Curso): Long

    @Update(onConflict = OnConflictStrategy.ABORT)
    suspend fun updateCurso(curso: Curso)

    /** Solo elimina actividades con cursoId = este curso; las independientes (NULL) no se tocan. */
    @Delete
    suspend fun deleteCurso(curso: Curso)

    // --- Resumen previo a la eliminación (RN-ELI-01) ---

    @Query("SELECT COUNT(*) FROM actividades WHERE cursoId = :cursoId")
    suspend fun countActividadesInCurso(cursoId: Long): Int
}
