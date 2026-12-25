package com.example.planner.ui.components

import com.example.planner.data.ResumenEliminacionActividad
import com.example.planner.data.ResumenEliminacionCiclo
import com.example.planner.data.ResumenEliminacionCurso
import com.example.planner.data.ResumenEliminacionSubtarea
import com.example.planner.data.model.BloqueDeClase
import com.example.planner.data.model.DiaSemana
import com.example.planner.data.model.EstadoActividad
import com.example.planner.data.model.EstadoSesion
import com.example.planner.data.model.ModalidadBloque
import com.example.planner.data.model.RangoHorario
import com.example.planner.data.model.PrioridadActividad
import com.example.planner.data.model.Sesion
import com.example.planner.data.model.TipoActividad
import java.time.LocalTime
import java.time.LocalDate
import java.time.LocalDateTime
import java.time.format.DateTimeFormatter
import java.time.format.FormatStyle
import java.util.Locale

/**
 * Traducciones de enums y formato de valores para la interfaz.
 * Se mantienen fuera del paquete data para que el modelo no dependa de la UI.
 * Los nombres de los enums se guardan en la base de datos; aquí solo se
 * convierten a texto legible en español.
 */

// FormatStyle.MEDIUM sigue el idioma/región del dispositivo (SRS: formatos regionales).
private val FORMATO_FECHA: DateTimeFormatter = DateTimeFormatter.ofLocalizedDate(FormatStyle.MEDIUM)
private val FORMATO_FECHA_HORA: DateTimeFormatter =
    DateTimeFormatter.ofLocalizedDateTime(FormatStyle.MEDIUM, FormatStyle.SHORT)

fun LocalDate.comoFecha(): String = format(FORMATO_FECHA)

fun LocalDateTime.comoFechaHora(): String = format(FORMATO_FECHA_HORA)

fun TipoActividad.etiqueta(): String = when (this) {
    TipoActividad.TAREA -> "Tarea"
    TipoActividad.PROYECTO -> "Proyecto"
    TipoActividad.EVALUACION -> "Evaluación"
    TipoActividad.EVENTO_ACADEMICO -> "Evento académico"
}

fun PrioridadActividad.etiqueta(): String = when (this) {
    PrioridadActividad.BAJA -> "Baja"
    PrioridadActividad.MEDIA -> "Media"
    PrioridadActividad.ALTA -> "Alta"
}

fun EstadoActividad.etiqueta(): String = when (this) {
    EstadoActividad.PENDIENTE -> "Pendiente"
    EstadoActividad.EN_PROGRESO -> "En progreso"
    EstadoActividad.COMPLETADA -> "Completada"
}

fun EstadoSesion.etiqueta(): String = when (this) {
    EstadoSesion.PENDIENTE -> "Pendiente"
    EstadoSesion.EN_MARCHA -> "En marcha"
    EstadoSesion.PAUSADA -> "Pausada"
    EstadoSesion.FINALIZADA -> "Finalizada"
    EstadoSesion.INCOMPLETA -> "Incompleta"
}

fun DiaSemana.etiqueta(): String = when (this) {
    DiaSemana.LUNES -> "Lunes"
    DiaSemana.MARTES -> "Martes"
    DiaSemana.MIERCOLES -> "Miércoles"
    DiaSemana.JUEVES -> "Jueves"
    DiaSemana.VIERNES -> "Viernes"
    DiaSemana.SABADO -> "Sábado"
    DiaSemana.DOMINGO -> "Domingo"
}

private val FORMATO_HORA: DateTimeFormatter = DateTimeFormatter.ofPattern("HH:mm")

/** "08:00" para mostrar una hora local. */
fun LocalTime.comoHora(): String = format(FORMATO_HORA)

/**
 * Fecha límite legible: solo fecha si no hay hora, o "fecha HH:mm" cuando la
 * actividad tiene [com.example.planner.data.model.Actividad.horaLimite].
 * Devuelve null si no hay fecha límite.
 */
fun formatearFechaLimite(fecha: LocalDate?, hora: LocalTime?): String? {
    if (fecha == null) return null
    val fechaTexto = fecha.comoFecha()
    return if (hora == null) fechaTexto else "$fechaTexto ${hora.comoHora()}"
}

/** "08:00–10:00" para mostrar una franja de disponibilidad. */
fun RangoHorario.comoRangoHorario(): String =
    "${horaInicio.format(FORMATO_HORA)}–${horaFin.format(FORMATO_HORA)}"

/** "08:00–10:00" para mostrar el horario de un bloque de clase. */
fun BloqueDeClase.comoRangoHorario(): String =
    "${horaInicio.format(FORMATO_HORA)}–${horaFin.format(FORMATO_HORA)}"

fun ModalidadBloque.etiqueta(): String = when (this) {
    ModalidadBloque.PRESENCIAL -> "Presencial"
    ModalidadBloque.VIRTUAL -> "Virtual"
}

/** Une las franjas de un día en una línea legible. */
fun List<RangoHorario>.comoListaHorarios(): String =
    joinToString(", ") { it.comoRangoHorario() }

/** "1 curso" / "3 cursos" */
fun cantidadConUnidad(cantidad: Int, singular: String, plural: String): String =
    "$cantidad ${if (cantidad == 1) singular else plural}"

/** Une una enumeración en español: "a", "a y b", "a, b y c". */
private fun unirConY(partes: List<String>): String = when (partes.size) {
    0 -> ""
    1 -> partes.first()
    else -> partes.dropLast(1).joinToString(", ") + " y " + partes.last()
}

/** Formatea horas: 2.0 -> "2 h", 1.5 -> "1,5 h" (según la región del dispositivo). */
fun Double.comoHoras(): String {
    val numero = if (this % 1.0 == 0.0) {
        toLong().toString()
    } else {
        String.format(Locale.getDefault(), "%.2f", this).trimEnd('0').trimEnd('.', ',')
    }
    return "$numero h"
}

/** Minutos en texto legible: 1 -> "1 minuto", 45 -> "45 minutos". */
fun Int.comoMinutos(): String = cantidadConUnidad(this, "minuto", "minutos")

/** Texto del diálogo de confirmación al eliminar un ciclo (usa el resumen ya calculado). */
fun mensajeEliminacionCiclo(resumen: ResumenEliminacionCiclo): String {
    val detalle = if (resumen.cantidadCursos == 0) {
        "Se eliminará el ciclo «${resumen.ciclo.nombre}». No tiene cursos ni actividades asociadas."
    } else {
        val partes = mutableListOf(
            cantidadConUnidad(resumen.cantidadCursos, "curso", "cursos"),
            cantidadConUnidad(
                resumen.cantidadActividades,
                "actividad asociada",
                "actividades asociadas"
            )
        )
        if (resumen.cantidadSubtareas > 0) {
            partes += cantidadConUnidad(
                resumen.cantidadSubtareas,
                "subtarea asociada",
                "subtareas asociadas"
            )
        }
        if (resumen.cantidadSesiones > 0) {
            partes += cantidadConUnidad(
                resumen.cantidadSesiones,
                "sesión asociada",
                "sesiones asociadas"
            )
        }
        "Se eliminará el ciclo «${resumen.ciclo.nombre}» y, en cascada, " +
            "${unirConY(partes)} a esos cursos."
    }
    return "$detalle\n\nLas actividades independientes y las de otros ciclos no se ven afectadas. " +
        "Esta acción no se puede deshacer."
}

/** Texto del diálogo de confirmación al eliminar un curso (usa el resumen ya calculado). */
fun mensajeEliminacionCurso(resumen: ResumenEliminacionCurso): String {
    val detalle = if (resumen.cantidadActividades == 0) {
        "Se eliminará el curso «${resumen.curso.nombre}». No tiene actividades asociadas."
    } else {
        val partes = mutableListOf(
            cantidadConUnidad(
                resumen.cantidadActividades,
                "actividad asociada",
                "actividades asociadas"
            )
        )
        if (resumen.cantidadSubtareas > 0) {
            partes += cantidadConUnidad(
                resumen.cantidadSubtareas,
                "subtarea asociada",
                "subtareas asociadas"
            )
        }
        if (resumen.cantidadSesiones > 0) {
            partes += cantidadConUnidad(
                resumen.cantidadSesiones,
                "sesión asociada",
                "sesiones asociadas"
            )
        }
        "Se eliminará el curso «${resumen.curso.nombre}» y, en cascada, ${unirConY(partes)}."
    }
    return "$detalle\n\nLas actividades independientes y las de otros cursos no se ven afectadas. " +
        "Esta acción no se puede deshacer."
}

/**
 * Texto del diálogo de confirmación al eliminar una actividad. Incluye las
 * subtareas y sesiones que se borrarán en cascada (el resumen se calcula antes
 * de mostrar el diálogo y no borra nada).
 */
fun mensajeEliminacionActividad(resumen: ResumenEliminacionActividad): String {
    val partes = mutableListOf<String>()
    if (resumen.cantidadSubtareas > 0) {
        partes += cantidadConUnidad(
            resumen.cantidadSubtareas,
            "subtarea asociada",
            "subtareas asociadas"
        )
    }
    if (resumen.cantidadSesiones > 0) {
        partes += cantidadConUnidad(
            resumen.cantidadSesiones,
            "sesión asociada",
            "sesiones asociadas"
        )
    }
    val detalle = if (partes.isEmpty()) {
        "Se eliminará la actividad «${resumen.actividad.nombre}». " +
            "No tiene subtareas ni sesiones asociadas."
    } else {
        "Se eliminará la actividad «${resumen.actividad.nombre}» y, en cascada, ${unirConY(partes)}."
    }
    return "$detalle\n\nEsta acción no se puede deshacer."
}

/** Texto del diálogo de confirmación al eliminar una subtarea. */
fun mensajeEliminacionSubtarea(resumen: ResumenEliminacionSubtarea): String {
    val detalle = if (resumen.cantidadSesiones == 0) {
        "Se eliminará la subtarea «${resumen.subtarea.nombre}». No tiene sesiones asociadas."
    } else {
        val sesiones = cantidadConUnidad(
            resumen.cantidadSesiones,
            "sesión asociada",
            "sesiones asociadas"
        )
        "Se eliminará la subtarea «${resumen.subtarea.nombre}» y, en cascada, $sesiones."
    }
    return "$detalle\n\nEsta acción no se puede deshacer."
}

/**
 * Texto del diálogo de confirmación al eliminar una sesión. Aclara que borrar
 * una sesión (en cualquier estado, incluida PENDIENTE) no toca la actividad ni
 * la subtarea asociada.
 */
fun mensajeEliminacionSesion(sesion: Sesion): String {
    val programacion = sesion.fechaHoraProgramada?.let { "programada para ${it.comoFechaHora()}" }
        ?: "no programada"
    return "Se eliminará la sesión $programacion.\n\n" +
        "La actividad o subtarea asociada no se verá afectada. " +
        "Esta acción no se puede deshacer."
}
