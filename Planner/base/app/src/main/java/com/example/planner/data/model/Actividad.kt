package com.example.planner.data.model

import androidx.room.ColumnInfo
import androidx.room.Entity
import androidx.room.ForeignKey
import androidx.room.Index
import androidx.room.PrimaryKey
import java.time.LocalDate
import java.time.LocalTime

/**
 * Actividad académica. Puede pertenecer a un curso o ser independiente.
 *
 * Decisiones de modelado:
 * - [cursoId] es nullable: null significa "actividad independiente".
 * - La FK usa CASCADE. En SQLite, una FK nullable con CASCADE solo actúa sobre
 *   las filas cuyo valor NO es NULL: al borrar un curso se eliminan sus
 *   actividades, pero las independientes (cursoId = NULL) y las de otros
 *   cursos permanecen intactas (RN-ELI-04).
 * - [fechaLimite] es nullable: una actividad puede no tener fecha límite.
 * - [horaLimite] es la hora opcional de la fecha límite. Solo puede tener
 *   valor si [fechaLimite] no es null; null significa que la actividad vence
 *   al final de ese día (23:59:59) para los cálculos de notificaciones.
 * - [esfuerzoEstimado] es un número opcional. Supuesto provisional: se
 *   interpreta como HORAS (p. ej. 1.5 = hora y media). El SRS no fija unidad;
 *   cámbiala aquí y en la etiqueta del formulario si se decide otra cosa.
 * - "Vencida" NO se guarda como columna ni como estado: se calcula con
 *   [estaVencida] a partir de la fecha límite, el estado y la fecha actual.
 *
 * NOTA sobre la clase de datos: no se usa `val esVencida get() = ...` dentro de
 * la entidad porque no es un dato persistible y además quedaría congelado en el
 * valor calculado al construir la instancia; [estaVencida] recibe "hoy" para
 * poder probarse de forma determinista.
 */
@Entity(
    tableName = "actividades",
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
data class Actividad(
    @PrimaryKey(autoGenerate = true)
    val id: Long = 0,
    val nombre: String,
    val descripcion: String? = null,
    val tipo: TipoActividad,
    val cursoId: Long? = null,
    val fechaLimite: LocalDate? = null,
    val prioridad: PrioridadActividad,
    val esfuerzoEstimado: Double? = null,
    val estado: EstadoActividad = EstadoActividad.PENDIENTE,
    /**
     * Porcentaje 0..100. Cuando la actividad no tiene unidades (ni subtareas ni
     * sesiones directas) es un valor manual editable. Cuando tiene unidades, el
     * repositorio lo recalcula automáticamente y el formulario no permite
     * editarlo.
     */
    @ColumnInfo(defaultValue = "0")
    val progreso: Int = 0,
    /** Hora opcional de [fechaLimite]; null = vence al final del día indicado. */
    val horaLimite: LocalTime? = null
)

/**
 * Condición temporal "Vencida": la fecha límite ya pasó y la actividad no está
 * completada (SRS: "La fecha límite pasó y la actividad no está completada").
 *
 * Se compara con [hoy] de forma estricta (`isBefore`): el mismo día de la fecha
 * límite todavía NO está vencida; pasa a estarlo al día siguiente. [hoy] tiene
 * valor por defecto para la app y se pasa explícitamente en las pruebas.
 */
fun Actividad.estaVencida(hoy: LocalDate = LocalDate.now()): Boolean {
    val limite = fechaLimite ?: return false
    return limite.isBefore(hoy) && estado != EstadoActividad.COMPLETADA
}
