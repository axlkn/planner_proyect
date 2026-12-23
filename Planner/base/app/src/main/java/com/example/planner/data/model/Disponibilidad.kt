package com.example.planner.data.model

import androidx.room.Entity
import androidx.room.ForeignKey
import androidx.room.Index
import androidx.room.PrimaryKey
import java.time.DayOfWeek
import java.time.LocalDate
import java.time.LocalTime

/**
 * Disponibilidad personal: horario habitual de estudio por día de la semana y
 * excepciones puntuales por fecha.
 *
 * Decisiones de modelado:
 * - [DisponibilidadHabitual] tiene una fila fija por día de la semana (7 en
 *   total): un índice único sobre `diaSemana` impide duplicados. Al marcar
 *   `noDisponible = true` no se guardan intervalos para ese día; la operación
 *   de guardado los elimina.
 * - [IntervaloHabitual] pertenece a una fila habitual con FK CASCADE: borrar el
 *   día elimina sus intervalos. `horaInicio`/`horaFin` son `LocalTime` y se
 *   persisten como texto ISO igual que las fechas.
 * - [DisponibilidadExcepcion] es una sobreescritura válida solo para su fecha,
 *   con índice único sobre `fecha` para impedir dos excepciones el mismo día.
 *   No modifica la fila habitual del día de la semana.
 * - [IntervaloExcepcion] pertenece a una excepción con FK CASCADE.
 * - No existe concepto de "periodos de descanso" en este alcance.
 * - Cambiar la disponibilidad nunca modifica las sesiones existentes: las
 *   sesiones solo se consultan para advertir de conflictos antes de guardar.
 */
@Entity(
    tableName = "disponibilidad_habitual",
    indices = [Index(value = ["diaSemana"], unique = true)]
)
data class DisponibilidadHabitual(
    @PrimaryKey(autoGenerate = true)
    val id: Long = 0,
    val diaSemana: DiaSemana,
    val noDisponible: Boolean = false
)

@Entity(
    tableName = "intervalos_habituales",
    foreignKeys = [
        ForeignKey(
            entity = DisponibilidadHabitual::class,
            parentColumns = ["id"],
            childColumns = ["disponibilidadHabitualId"],
            onDelete = ForeignKey.CASCADE
        )
    ],
    indices = [Index("disponibilidadHabitualId")]
)
data class IntervaloHabitual(
    @PrimaryKey(autoGenerate = true)
    val id: Long = 0,
    val disponibilidadHabitualId: Long,
    val horaInicio: LocalTime,
    val horaFin: LocalTime
)

@Entity(
    tableName = "disponibilidad_excepciones",
    indices = [Index(value = ["fecha"], unique = true)]
)
data class DisponibilidadExcepcion(
    @PrimaryKey(autoGenerate = true)
    val id: Long = 0,
    val fecha: LocalDate,
    val noDisponible: Boolean = false
)

@Entity(
    tableName = "intervalos_excepcion",
    foreignKeys = [
        ForeignKey(
            entity = DisponibilidadExcepcion::class,
            parentColumns = ["id"],
            childColumns = ["disponibilidadExcepcionId"],
            onDelete = ForeignKey.CASCADE
        )
    ],
    indices = [Index("disponibilidadExcepcionId")]
)
data class IntervaloExcepcion(
    @PrimaryKey(autoGenerate = true)
    val id: Long = 0,
    val disponibilidadExcepcionId: Long,
    val horaInicio: LocalTime,
    val horaFin: LocalTime
)

/**
 * Franja horaria de disponibilidad. Se trata como intervalo semiabierto
 * `[horaInicio, horaFin)`, igual que las sesiones: una sesión que empieza justo
 * cuando termina una franja queda fuera de esa franja; empezar justo al inicio
 * sí está cubierto. La disponibilidad se evalúa con la hora de inicio de la
 * sesión (`fechaHoraProgramada`).
 */
data class RangoHorario(
    val horaInicio: LocalTime,
    val horaFin: LocalTime
) {
    fun contiene(hora: LocalTime): Boolean =
        !hora.isBefore(horaInicio) && hora.isBefore(horaFin)
}

/** Disponibilidad efectiva de un día concreto, ya resuelta (excepción u habitual). */
data class EstadoDisponibilidadDia(
    val noDisponible: Boolean = false,
    val intervalos: List<RangoHorario> = emptyList()
) {
    fun cubre(hora: LocalTime): Boolean =
        !noDisponible && intervalos.any { it.contiene(hora) }
}

/** Convierte el día ISO de java.time al enum de dominio. */
fun DayOfWeek.aDiaSemana(): DiaSemana = when (this) {
    DayOfWeek.MONDAY -> DiaSemana.LUNES
    DayOfWeek.TUESDAY -> DiaSemana.MARTES
    DayOfWeek.WEDNESDAY -> DiaSemana.MIERCOLES
    DayOfWeek.THURSDAY -> DiaSemana.JUEVES
    DayOfWeek.FRIDAY -> DiaSemana.VIERNES
    DayOfWeek.SATURDAY -> DiaSemana.SABADO
    DayOfWeek.SUNDAY -> DiaSemana.DOMINGO
}

fun LocalDate.aDiaSemana(): DiaSemana = dayOfWeek.aDiaSemana()
