package com.example.planner.data.model

import androidx.room.Entity
import androidx.room.ForeignKey
import androidx.room.Index
import androidx.room.PrimaryKey

/**
 * Curso perteneciente a un único ciclo académico (relación 1:N).
 *
 * Decisiones sobre la clave foránea:
 * - [cicloId] no es nullable: cada curso pertenece a un ciclo (RN-ORG-02).
 * - [onDelete] = CASCADE: al borrar un ciclo, SQLite elimina sus cursos. La
 *   aplicación nunca borra en cascada "a mano": primero muestra el resumen y
 *   pide confirmación; la base de datos ejecuta la cascada de forma atómica.
 * - [indices] sobre la FK: Room lo exige para evitar recorridos completos de
 *   tabla al comprobar/borrar en cascada y muestra un warning si falta.
 */
@Entity(
    tableName = "cursos",
    foreignKeys = [
        ForeignKey(
            entity = CicloAcademico::class,
            parentColumns = ["id"],
            childColumns = ["cicloId"],
            onDelete = ForeignKey.CASCADE
        )
    ],
    indices = [Index("cicloId")]
)
data class Curso(
    @PrimaryKey(autoGenerate = true)
    val id: Long = 0,
    val cicloId: Long,
    val nombre: String
)
