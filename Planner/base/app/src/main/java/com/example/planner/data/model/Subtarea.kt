package com.example.planner.data.model

import androidx.room.ColumnInfo
import androidx.room.Entity
import androidx.room.ForeignKey
import androidx.room.Index
import androidx.room.PrimaryKey

/**
 * Subtarea de una actividad (relación Actividad 1:N Subtarea).
 *
 * Decisiones de modelado:
 * - [actividadId] NO es nullable: cada subtarea pertenece exactamente a una
 *   actividad. La FK usa CASCADE, así que al borrar la actividad SQLite borra
 *   sus subtareas de forma atómica (la app nunca las borra "a mano").
 * - [indices] sobre la FK: Room lo exige para evitar recorridos completos de
 *   tabla al comprobar la FK o ejecutar la cascada.
 * - Se reutilizan [EstadoActividad] y [PrioridadActividad] en lugar de crear
 *   enums nuevos: los valores son idénticos (PENDIENTE / EN_PROGRESO /
 *   COMPLETADA y BAJA / MEDIA / ALTA) y así la representación guardada y las
 *   etiquetas de la UI son las mismas para actividad y subtarea.
 * - [prioridad] no tiene valor por defecto, igual que en [Actividad]: es una
 *   decisión manual del usuario, nunca asignada por el sistema.
 * - [estado] empieza en PENDIENTE, pero es INDEPENDIENTE del estado de la
 *   actividad. No existe propagación automática en ningún sentido: completar
 *   todas las subtareas no completa la actividad, ni viceversa.
 * - No hay fecha límite propia: la especificación todavía no la define.
 */
@Entity(
    tableName = "subtareas",
    foreignKeys = [
        ForeignKey(
            entity = Actividad::class,
            parentColumns = ["id"],
            childColumns = ["actividadId"],
            onDelete = ForeignKey.CASCADE
        )
    ],
    indices = [Index("actividadId")]
)
data class Subtarea(
    @PrimaryKey(autoGenerate = true)
    val id: Long = 0,
    val actividadId: Long,
    val nombre: String,
    val descripcion: String? = null,
    val estado: EstadoActividad = EstadoActividad.PENDIENTE,
    val prioridad: PrioridadActividad,
    /**
     * Porcentaje 0..100. Manual solo cuando la subtarea no tiene sesiones; con
     * sesiones se recalcula desde ellas.
     */
    @ColumnInfo(defaultValue = "0")
    val progreso: Int = 0,
    /**
     * Peso de esta subtarea dentro del grupo de su actividad padre. `null`
     * significa que el grupo está en modo equitativo (todos los pesos null).
     */
    val pesoPorcentual: Int? = null
)
