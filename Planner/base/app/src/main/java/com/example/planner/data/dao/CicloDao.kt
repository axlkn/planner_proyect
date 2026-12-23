package com.example.planner.data.dao

import androidx.room.Dao
import androidx.room.Delete
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.Query
import androidx.room.Update
import com.example.planner.data.model.CicloAcademico
import kotlinx.coroutines.flow.Flow

/**
 * DAO = Data Access Object. Room genera la implementación en tiempo de
 * compilación y verifica las consultas SQL contra el esquema real.
 */
@Dao
interface CicloDao {

    /** Flow: Room re-ejecuta la consulta y emite una nueva lista cuando cambia la tabla. */
    @Query("SELECT * FROM ciclos_academicos ORDER BY fechaInicio DESC, id DESC")
    fun getAllCiclos(): Flow<List<CicloAcademico>>

    @Query("SELECT * FROM ciclos_academicos WHERE id = :id")
    suspend fun getCicloById(id: Long): CicloAcademico?

    /**
     * OnConflictStrategy.ABORT (y NO REPLACE).
     *
     * REPLACE en SQLite equivale a borrar la fila en conflicto e insertar otra.
     * Con claves foráneas ON DELETE CASCADE, "actualizar" un ciclo insertándolo
     * con su mismo id borraría en cascada sus cursos y actividades sin avisar.
     * ABORT lanza una excepción y protege los datos; para editar se usa @Update.
     */
    @Insert(onConflict = OnConflictStrategy.ABORT)
    suspend fun insertCiclo(ciclo: CicloAcademico): Long

    @Update(onConflict = OnConflictStrategy.ABORT)
    suspend fun updateCiclo(ciclo: CicloAcademico)

    /** El borrado en cascada lo ejecuta SQLite gracias al ForeignKey CASCADE de Curso/Actividad. */
    @Delete
    suspend fun deleteCiclo(ciclo: CicloAcademico)

    // --- Consultas para el resumen previo a la eliminación (RN-ELI-01) ---

    @Query("SELECT COUNT(*) FROM cursos WHERE cicloId = :cicloId")
    suspend fun countCursosInCiclo(cicloId: Long): Int

    /**
     * Solo cuenta actividades que pertenecen a algún curso del ciclo.
     * Las actividades independientes (cursoId IS NULL) no cumplen la subconsulta
     * `cursoId IN (...)`, así que quedan fuera del resumen porque NO se eliminarán.
     */
    @Query(
        """
        SELECT COUNT(*) FROM actividades
        WHERE cursoId IN (SELECT id FROM cursos WHERE cicloId = :cicloId)
        """
    )
    suspend fun countActividadesInCiclo(cicloId: Long): Int
}
