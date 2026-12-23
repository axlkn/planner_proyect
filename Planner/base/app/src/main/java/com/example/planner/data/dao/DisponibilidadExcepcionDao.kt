package com.example.planner.data.dao

import androidx.room.Dao
import androidx.room.Delete
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.Query
import androidx.room.Transaction
import com.example.planner.data.model.DisponibilidadExcepcion
import com.example.planner.data.model.DisponibilidadExcepcionConIntervalos
import com.example.planner.data.model.IntervaloExcepcion
import com.example.planner.data.model.RangoHorario
import kotlinx.coroutines.flow.Flow
import java.time.LocalDate
import java.time.LocalTime

/**
 * Acceso a las excepciones puntuales de disponibilidad y sus intervalos.
 *
 * - `fecha` tiene índice único: una sola excepción por fecha. [guardarExcepcion]
 *   hace upsert por fecha dentro de una transacción y reemplaza los intervalos.
 * - `noDisponible = true` deja la excepción sin intervalos activos.
 * - Borrar una excepción elimina sus intervalos por FK ON DELETE CASCADE; aquí
 *   se expone [eliminarExcepcionPorId] para la UI/repositorio.
 */
@Dao
abstract class DisponibilidadExcepcionDao {

    @Transaction
    @Query("SELECT * FROM disponibilidad_excepciones ORDER BY fecha ASC")
    abstract fun observarExcepcionesCompletas(): Flow<List<DisponibilidadExcepcionConIntervalos>>

    @Transaction
    @Query("SELECT * FROM disponibilidad_excepciones ORDER BY fecha ASC")
    abstract suspend fun getExcepcionesCompletas(): List<DisponibilidadExcepcionConIntervalos>

    @Query("SELECT * FROM disponibilidad_excepciones WHERE fecha = :fecha LIMIT 1")
    abstract suspend fun getExcepcionPorFecha(fecha: LocalDate): DisponibilidadExcepcion?

    @Query("SELECT * FROM disponibilidad_excepciones WHERE id = :id LIMIT 1")
    abstract suspend fun getExcepcionPorId(id: Long): DisponibilidadExcepcion?

    @Insert(onConflict = OnConflictStrategy.ABORT)
    abstract suspend fun insertarExcepcion(excepcion: DisponibilidadExcepcion): Long

    @Query("UPDATE disponibilidad_excepciones SET noDisponible = :noDisponible WHERE id = :id")
    abstract suspend fun actualizarNoDisponible(id: Long, noDisponible: Boolean)

    @Query("UPDATE disponibilidad_excepciones SET fecha = :fecha, noDisponible = :noDisponible WHERE id = :id")
    abstract suspend fun actualizarExcepcion(id: Long, fecha: LocalDate, noDisponible: Boolean)

    @Delete
    abstract suspend fun eliminarExcepcion(excepcion: DisponibilidadExcepcion)

    @Query("DELETE FROM disponibilidad_excepciones WHERE id = :id")
    abstract suspend fun eliminarExcepcionPorId(id: Long)

    @Insert(onConflict = OnConflictStrategy.ABORT)
    abstract suspend fun insertarIntervalo(intervalo: IntervaloExcepcion): Long

    @Query(
        """
        UPDATE intervalos_excepcion
        SET horaInicio = :horaInicio, horaFin = :horaFin
        WHERE id = :id
        """
    )
    abstract suspend fun actualizarIntervalo(id: Long, horaInicio: LocalTime, horaFin: LocalTime)

    @Query("DELETE FROM intervalos_excepcion WHERE id = :id")
    abstract suspend fun eliminarIntervalo(id: Long)

    @Query("DELETE FROM intervalos_excepcion WHERE disponibilidadExcepcionId = :disponibilidadExcepcionId")
    abstract suspend fun eliminarIntervalosDeExcepcion(disponibilidadExcepcionId: Long)

    /**
     * Crea o actualiza la excepción de [fecha] y reemplaza sus intervalos en
     * una sola transacción. Devuelve el id de la excepción guardada.
     */
    @Transaction
    open suspend fun guardarExcepcion(
        fecha: LocalDate,
        noDisponible: Boolean,
        intervalos: List<RangoHorario>
    ): Long {
        val existente = getExcepcionPorFecha(fecha)
        val id = if (existente == null) {
            insertarExcepcion(DisponibilidadExcepcion(fecha = fecha, noDisponible = noDisponible))
        } else {
            actualizarNoDisponible(existente.id, noDisponible)
            existente.id
        }
        eliminarIntervalosDeExcepcion(id)
        if (!noDisponible) {
            intervalos.forEach { rango ->
                insertarIntervalo(
                    IntervaloExcepcion(
                        disponibilidadExcepcionId = id,
                        horaInicio = rango.horaInicio,
                        horaFin = rango.horaFin
                    )
                )
            }
        }
        return id
    }
}
