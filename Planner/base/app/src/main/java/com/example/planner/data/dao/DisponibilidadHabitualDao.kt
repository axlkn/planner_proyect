package com.example.planner.data.dao

import androidx.room.Dao
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.Query
import androidx.room.Transaction
import com.example.planner.data.model.DiaSemana
import com.example.planner.data.model.DisponibilidadHabitual
import com.example.planner.data.model.DisponibilidadHabitualConIntervalos
import com.example.planner.data.model.IntervaloHabitual
import com.example.planner.data.model.RangoHorario
import kotlinx.coroutines.flow.Flow
import java.time.LocalTime

/**
 * Acceso a la disponibilidad habitual: las 7 filas fijas (una por día de la
 * semana) y sus intervalos.
 *
 * - [insertarHabitualSiFalta] usa IGNORE sobre el índice único de `diaSemana`:
 *   sirve para asegurar las 7 filas sin duplicarlas ni pisar cambios.
 * - El reemplazo de intervalos de un día se hace en una transacción para que
 *   nunca quede un estado intermedio (p. ej. sin intervalos si falla una
 *   inserción).
 * - `noDisponible = true` implica cero intervalos activos: [reemplazarDia]
 *   borra los existentes y no inserta ninguno.
 */
@Dao
abstract class DisponibilidadHabitualDao {

    /** Los 7 días (o los que existan) con sus intervalos, de forma observable. */
    @Transaction
    @Query("SELECT * FROM disponibilidad_habitual ORDER BY id ASC")
    abstract fun observarDisponibilidadCompleta(): Flow<List<DisponibilidadHabitualConIntervalos>>

    /** Foto puntual de la disponibilidad habitual (para el chequeo de conflicto). */
    @Transaction
    @Query("SELECT * FROM disponibilidad_habitual ORDER BY id ASC")
    abstract suspend fun getDisponibilidadCompleta(): List<DisponibilidadHabitualConIntervalos>

    @Query("SELECT * FROM disponibilidad_habitual WHERE diaSemana = :diaSemana LIMIT 1")
    abstract suspend fun getHabitualPorDia(diaSemana: DiaSemana): DisponibilidadHabitual?

    @Insert(onConflict = OnConflictStrategy.IGNORE)
    abstract suspend fun insertarHabitualSiFalta(disponibilidad: DisponibilidadHabitual): Long

    @Query("UPDATE disponibilidad_habitual SET noDisponible = :noDisponible WHERE id = :id")
    abstract suspend fun actualizarNoDisponible(id: Long, noDisponible: Boolean)

    @Insert(onConflict = OnConflictStrategy.ABORT)
    abstract suspend fun insertarIntervalo(intervalo: IntervaloHabitual): Long

    @Query(
        """
        UPDATE intervalos_habituales
        SET horaInicio = :horaInicio, horaFin = :horaFin
        WHERE id = :id
        """
    )
    abstract suspend fun actualizarIntervalo(id: Long, horaInicio: LocalTime, horaFin: LocalTime)

    @Query("DELETE FROM intervalos_habituales WHERE id = :id")
    abstract suspend fun eliminarIntervalo(id: Long)

    @Query("DELETE FROM intervalos_habituales WHERE disponibilidadHabitualId = :disponibilidadHabitualId")
    abstract suspend fun eliminarIntervalosDeDia(disponibilidadHabitualId: Long)

    /**
     * Guarda la configuración completa de un día: marca/desmarca `noDisponible`
     * y reemplaza sus intervalos. Si `noDisponible` es true, deja el día sin
     * intervalos activos.
     */
    @Transaction
    open suspend fun reemplazarDia(
        disponibilidadHabitualId: Long,
        noDisponible: Boolean,
        intervalos: List<RangoHorario>
    ) {
        actualizarNoDisponible(disponibilidadHabitualId, noDisponible)
        eliminarIntervalosDeDia(disponibilidadHabitualId)
        if (!noDisponible) {
            intervalos.forEach { rango ->
                insertarIntervalo(
                    IntervaloHabitual(
                        disponibilidadHabitualId = disponibilidadHabitualId,
                        horaInicio = rango.horaInicio,
                        horaFin = rango.horaFin
                    )
                )
            }
        }
    }
}
