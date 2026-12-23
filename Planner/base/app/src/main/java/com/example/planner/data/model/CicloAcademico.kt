package com.example.planner.data.model

import androidx.room.Entity
import androidx.room.PrimaryKey
import java.time.LocalDate

/**
 * Ciclo académico (p. ej. "2026-I").
 *
 * [nombre] es el campo mínimo viable acordado: el SRS deja abierta la ficha
 * completa del ciclo (P-03), así que se trata como atributo provisional.
 *
 * [id] = 0 indica "sin asignar": Room autogenera el id al insertar y lo devuelve.
 */
@Entity(tableName = "ciclos_academicos")
data class CicloAcademico(
    @PrimaryKey(autoGenerate = true)
    val id: Long = 0,
    val nombre: String,
    val fechaInicio: LocalDate,
    val fechaFin: LocalDate
)
