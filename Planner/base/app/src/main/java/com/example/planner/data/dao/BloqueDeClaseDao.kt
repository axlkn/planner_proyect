package com.example.planner.data.dao

import androidx.room.Dao
import androidx.room.Delete
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.Query
import androidx.room.Update
import com.example.planner.data.model.BloqueDeClase
import com.example.planner.data.model.BloqueDeClaseCalendario
import com.example.planner.data.model.DiaSemana
import kotlinx.coroutines.flow.Flow
import java.time.LocalDate
import java.time.LocalTime

/**
 * Acceso a los bloques de clase recurrentes de los cursos.
 *
 * No existe una tabla de ocurrencias semanales: las ocurrencias de cada fecha
 * se derivan en memoria a partir de `diaSemana` + `horaInicio` / `horaFin`,
 * filtrando por la vigencia del ciclo del curso.
 */
@Dao
interface BloqueDeClaseDao {

    /** Bloques de un curso ordenados por día de la semana (lunes..domingo) y hora. */
    @Query(
        """
        SELECT * FROM bloques_de_clase
        WHERE cursoId = :cursoId
        ORDER BY CASE diaSemana
            WHEN 'LUNES' THEN 1
            WHEN 'MARTES' THEN 2
            WHEN 'MIERCOLES' THEN 3
            WHEN 'JUEVES' THEN 4
            WHEN 'VIERNES' THEN 5
            WHEN 'SABADO' THEN 6
            WHEN 'DOMINGO' THEN 7
            ELSE 8
        END ASC, horaInicio ASC, id ASC
        """
    )
    fun observarBloquesDeCurso(cursoId: Long): Flow<List<BloqueDeClase>>

    /** Versión puntual de los bloques de un curso, mismo orden que el Flow. */
    @Query(
        """
        SELECT * FROM bloques_de_clase
        WHERE cursoId = :cursoId
        ORDER BY CASE diaSemana
            WHEN 'LUNES' THEN 1
            WHEN 'MARTES' THEN 2
            WHEN 'MIERCOLES' THEN 3
            WHEN 'JUEVES' THEN 4
            WHEN 'VIERNES' THEN 5
            WHEN 'SABADO' THEN 6
            WHEN 'DOMINGO' THEN 7
            ELSE 8
        END ASC, horaInicio ASC, id ASC
        """
    )
    suspend fun getBloquesDeCurso(cursoId: Long): List<BloqueDeClase>

    @Query("SELECT * FROM bloques_de_clase WHERE id = :id")
    suspend fun getBloqueById(id: Long): BloqueDeClase?

    /**
     * Bloques con contexto para el calendario: solo los cursos cuyo ciclo se
     * solapa con el rango de fechas [inicio]..[fin] (ambos inclusive). La
     * intersección fina con días reales y la derivación de ocurrencias se
     * hacen en Kotlin.
     */
    @Query(
        """
        SELECT b.*,
               c.nombre AS nombreCurso,
               ci.fechaInicio AS fechaInicioCiclo,
               ci.fechaFin AS fechaFinCiclo
        FROM bloques_de_clase b
        INNER JOIN cursos c ON c.id = b.cursoId
        INNER JOIN ciclos_academicos ci ON ci.id = c.cicloId
        WHERE ci.fechaInicio <= :fin
          AND ci.fechaFin >= :inicio
        ORDER BY b.diaSemana ASC, b.horaInicio ASC, b.id ASC
        """
    )
    fun observarBloquesConContextoEnRango(
        inicio: LocalDate,
        fin: LocalDate
    ): Flow<List<BloqueDeClaseCalendario>>

    /** Todos los bloques con contexto (nombre de curso y vigencia del ciclo). */
    @Query(
        """
        SELECT b.*,
               c.nombre AS nombreCurso,
               ci.fechaInicio AS fechaInicioCiclo,
               ci.fechaFin AS fechaFinCiclo
        FROM bloques_de_clase b
        INNER JOIN cursos c ON c.id = b.cursoId
        INNER JOIN ciclos_academicos ci ON ci.id = c.cicloId
        ORDER BY b.diaSemana ASC, b.horaInicio ASC, b.id ASC
        """
    )
    suspend fun getBloquesConContexto(): List<BloqueDeClaseCalendario>

    @Query(
        """
        SELECT b.*,
               c.nombre AS nombreCurso,
               ci.fechaInicio AS fechaInicioCiclo,
               ci.fechaFin AS fechaFinCiclo
        FROM bloques_de_clase b
        INNER JOIN cursos c ON c.id = b.cursoId
        INNER JOIN ciclos_academicos ci ON ci.id = c.cicloId
        WHERE b.id = :id
        """
    )
    suspend fun getBloqueConContextoById(id: Long): BloqueDeClaseCalendario?

    /**
     * Candidatos a solape de horario con un bloque: mismo día de la semana,
     * intervalo semiabierto `[horaInicio, horaFin)` solapado con
     * `[horaInicio, horaFin)` del candidato? Se excluye [excluirBloqueId]
     * (0 al crear, el propio id al editar) y se incluyen TODOS los cursos,
     * también los del mismo curso (Reglas 1 y 3). La comprobación de que los
     * ciclos coexistan en alguna fecha real con ese día se hace en Kotlin.
     */
    @Query(
        """
        SELECT b.*,
               c.nombre AS nombreCurso,
               ci.fechaInicio AS fechaInicioCiclo,
               ci.fechaFin AS fechaFinCiclo
        FROM bloques_de_clase b
        INNER JOIN cursos c ON c.id = b.cursoId
        INNER JOIN ciclos_academicos ci ON ci.id = c.cicloId
        WHERE b.id != :excluirBloqueId
          AND b.diaSemana = :diaSemana
          AND b.horaInicio < :horaFin
          AND b.horaFin > :horaInicio
        ORDER BY b.horaInicio ASC, b.id ASC
        """
    )
    suspend fun getBloquesSolapadosEnHorario(
        diaSemana: DiaSemana,
        horaInicio: LocalTime,
        horaFin: LocalTime,
        excluirBloqueId: Long
    ): List<BloqueDeClaseCalendario>

    /** ABORT evita reemplazos que disparen cascadas por error. */
    @Insert(onConflict = OnConflictStrategy.ABORT)
    suspend fun insertBloque(bloque: BloqueDeClase): Long

    @Update(onConflict = OnConflictStrategy.ABORT)
    suspend fun updateBloque(bloque: BloqueDeClase)

    @Delete
    suspend fun deleteBloque(bloque: BloqueDeClase)
}
