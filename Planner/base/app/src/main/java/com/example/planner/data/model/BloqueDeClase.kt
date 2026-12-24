package com.example.planner.data.model

import androidx.room.Entity
import androidx.room.ForeignKey
import androidx.room.Index
import androidx.room.PrimaryKey
import java.time.LocalTime

/**
 * Bloque de clase recurrente de un curso: se repite cada semana en
 * [diaSemana] dentro de [`horaInicio`, `horaFin`) mientras el ciclo académico
 * del curso esté vigente.
 *
 * Decisiones de modelado:
 * - [cursoId] es obligatorio y usa FK ON DELETE CASCADE: al borrar el curso,
 *   SQLite elimina sus bloques. Un curso puede tener cero, uno o varios bloques
 *   (incluso en el mismo día si no se solapan); no se exige ninguno.
 * - [diaSemana] reutiliza [DiaSemana] y se persiste por nombre.
 * - [horaInicio] y [horaFin] son obligatorias y se tratan como intervalo
 *   semiabierto `[horaInicio, horaFin)`, igual que las sesiones y la
 *   disponibilidad. La validación `horaInicio < horaFin` vive en el repositorio.
 * - [modalidad] es opcional (`null` = sin indicar).
 * - No hay personalización semanal (copiar semanas, editar una semana o marcar
 *   semanas sin clase): eso es una entrega futura. La vigencia se deriva del
 *   ciclo del curso y se aplica al detectar solapes y al pintar el calendario.
 */
@Entity(
    tableName = "bloques_de_clase",
    foreignKeys = [
        ForeignKey(
            entity = Curso::class,
            parentColumns = ["id"],
            childColumns = ["cursoId"],
            onDelete = ForeignKey.CASCADE
        )
    ],
    indices = [Index("cursoId")]
)
data class BloqueDeClase(
    @PrimaryKey(autoGenerate = true)
    val id: Long = 0,
    val cursoId: Long,
    val diaSemana: DiaSemana,
    val horaInicio: LocalTime,
    val horaFin: LocalTime,
    val modalidad: ModalidadBloque? = null
)
