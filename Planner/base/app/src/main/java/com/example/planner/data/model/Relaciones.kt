package com.example.planner.data.model

import androidx.room.Embedded
import androidx.room.Relation
import java.time.LocalDate

/**
 * Proyecciones de solo lectura para las listas (no son tablas).
 *
 * Room rellena estas clases a partir del resultado de un SELECT con JOIN:
 * - @Embedded asigna las columnas de la entidad a sus campos.
 * - Las demás columnas (p. ej. nombreCurso) se asignan por nombre.
 *
 * Se usan para mostrar el nombre del curso/ciclo en una lista sin hacer una
 * consulta extra por cada fila (evita el problema N+1).
 */

/** Actividad junto al nombre de su curso; [nombreCurso] es null si es independiente. */
data class ActividadConCurso(
    @Embedded val actividad: Actividad,
    val nombreCurso: String?
)

/** Curso junto al nombre del ciclo al que pertenece. */
data class CursoConCiclo(
    @Embedded val curso: Curso,
    val nombreCiclo: String
)

/**
 * Sesión junto al contexto de su actividad padre, para el calendario.
 *
 * Una sesión puede pertenecer directamente a una actividad o a una subtarea.
 * En este segundo caso [actividadIdPadre] es la actividad dueña de la subtarea
 * y [nombreSubtarea] su nombre. Así el calendario puede mostrar de quién es
 * cada bloque y abrir el detalle de la actividad correcta sin consultas N+1.
 */
data class SesionCalendario(
    @Embedded val sesion: Sesion,
    val actividadIdPadre: Long,
    val nombreActividad: String,
    val nombreSubtarea: String?
) {
    val titulo: String
        get() = nombreSubtarea?.let { "Subtarea: $it" } ?: nombreActividad
}

/**
 * Bloque de clase junto al nombre de su curso y la vigencia del ciclo al que
 * pertenece el curso. La vigencia (`fechaInicioCiclo`..`fechaFinCiclo`) se usa
 * para filtrar las ocurrencias derivadas en el calendario y para decidir si
 * dos bloques de cursos distintos coexisten en el tiempo.
 */
data class BloqueDeClaseCalendario(
    @Embedded val bloque: BloqueDeClase,
    val nombreCurso: String,
    val fechaInicioCiclo: LocalDate,
    val fechaFinCiclo: LocalDate
) {
    val titulo: String get() = nombreCurso
}

/** Fila habitual (un día de la semana) con todos sus intervalos. */
data class DisponibilidadHabitualConIntervalos(
    @Embedded val disponibilidad: DisponibilidadHabitual,
    @Relation(
        parentColumn = "id",
        entityColumn = "disponibilidadHabitualId"
    )
    val intervalos: List<IntervaloHabitual>
)

/** Excepción de una fecha concreta con todos sus intervalos. */
data class DisponibilidadExcepcionConIntervalos(
    @Embedded val excepcion: DisponibilidadExcepcion,
    @Relation(
        parentColumn = "id",
        entityColumn = "disponibilidadExcepcionId"
    )
    val intervalos: List<IntervaloExcepcion>
)
