package com.example.planner.data.model

import java.time.LocalDate
import java.time.LocalDateTime
import java.time.LocalTime

/**
 * Notificaciones de vencimiento de Actividad (solo avisos, sin cambios de
 * estado). Una actividad con fecha límite y estado distinto de COMPLETADA
 * programa hasta cuatro trabajos únicos:
 *
 * - `activ_24h_<id>`: 24 h antes del momento de vencimiento.
 * - `activ_12h_<id>`: 12 h antes.
 * - `activ_15min_<id>`: 15 min antes, SOLO si [Actividad.horaLimite] tiene valor
 *   (con granularidad de día completo no tendría sentido).
 * - `activ_vencida_<id>`: en el momento exacto de vencimiento, una única vez.
 */
const val HORAS_AVISO_VENCIMIENTO_24: Long = 24L
const val HORAS_AVISO_VENCIMIENTO_12: Long = 12L
const val MINUTOS_AVISO_VENCIMIENTO_15: Long = 15L

/** Momento del día usado cuando una actividad no tiene [Actividad.horaLimite]. */
val HORA_FIN_DE_DIA_LIMITE: LocalTime = LocalTime.of(23, 59, 59)

/** Tipos de aviso de vencimiento; [clave] forma parte del nombre único del trabajo. */
enum class TipoAvisoActividad(val clave: String) {
    VEINTICUATRO_HORAS("24h"),
    DOCE_HORAS("12h"),
    QUINCE_MINUTOS("15min"),
    VENCIDA("vencida")
}

/**
 * Un aviso concreto a programar: incluye el momento de disparo y la fecha/hora
 * límite que originaron el cálculo, para que el Worker compruebe al ejecutarse
 * que la actividad no cambió de fecha/hora límite.
 */
data class AvisoVencimientoActividad(
    val tipo: TipoAvisoActividad,
    val fechaHoraDisparo: LocalDateTime,
    val fechaLimite: LocalDate,
    val horaLimite: LocalTime?
)

/**
 * Momento exacto de vencimiento:
 * - con [Actividad.horaLimite]: `fechaLimite + horaLimite`;
 * - sin [Actividad.horaLimite]: `fechaLimite` a las 23:59:59 (fin de ese día),
 *   para que "vence hoy" siga significando "durante todo ese día".
 */
fun Actividad.momentoVencimiento(): LocalDateTime? {
    val fecha = fechaLimite ?: return null
    val hora = horaLimite
    return if (hora != null) {
        LocalDateTime.of(fecha, hora)
    } else {
        LocalDateTime.of(fecha, HORA_FIN_DE_DIA_LIMITE)
    }
}

/**
 * Avisos que corresponden programar para esta actividad respecto a [ahora].
 *
 * - Una actividad COMPLETADA o sin fecha límite no programa ninguno.
 * - Los disparos que ya pasaron estrictamente respecto a [ahora] se omiten
 *   (no se encola un WorkManager con retraso negativo). Un disparo igual a
 *   [ahora] sí se incluye (retraso 0).
 */
fun Actividad.avisosVencimientoProgramables(
    ahora: LocalDateTime
): List<AvisoVencimientoActividad> {
    if (estado == EstadoActividad.COMPLETADA) return emptyList()
    val fecha = fechaLimite ?: return emptyList()
    val vencimiento = momentoVencimiento() ?: return emptyList()

    val candidatos = buildList {
        add(
            AvisoVencimientoActividad(
                tipo = TipoAvisoActividad.VEINTICUATRO_HORAS,
                fechaHoraDisparo = vencimiento.minusHours(HORAS_AVISO_VENCIMIENTO_24),
                fechaLimite = fecha,
                horaLimite = horaLimite
            )
        )
        add(
            AvisoVencimientoActividad(
                tipo = TipoAvisoActividad.DOCE_HORAS,
                fechaHoraDisparo = vencimiento.minusHours(HORAS_AVISO_VENCIMIENTO_12),
                fechaLimite = fecha,
                horaLimite = horaLimite
            )
        )
        if (horaLimite != null) {
            add(
                AvisoVencimientoActividad(
                    tipo = TipoAvisoActividad.QUINCE_MINUTOS,
                    fechaHoraDisparo = vencimiento.minusMinutes(MINUTOS_AVISO_VENCIMIENTO_15),
                    fechaLimite = fecha,
                    horaLimite = horaLimite
                )
            )
        }
        add(
            AvisoVencimientoActividad(
                tipo = TipoAvisoActividad.VENCIDA,
                fechaHoraDisparo = vencimiento,
                fechaLimite = fecha,
                horaLimite = horaLimite
            )
        )
    }
    return candidatos.filter { !it.fechaHoraDisparo.isBefore(ahora) }
}

/** Nombre único y estable del trabajo de un aviso: `activ_<tipo>_<actividadId>`. */
fun nombreUnicoAvisoActividad(actividadId: Long, tipo: TipoAvisoActividad): String =
    "activ_${tipo.clave}_$actividadId"

/** Texto breve de la notificación según el tipo de aviso. */
fun TipoAvisoActividad.textoNotificacion(nombreActividad: String): String = when (this) {
    TipoAvisoActividad.VEINTICUATRO_HORAS -> "Vence en 24 horas: $nombreActividad"
    TipoAvisoActividad.DOCE_HORAS -> "Vence en 12 horas: $nombreActividad"
    TipoAvisoActividad.QUINCE_MINUTOS -> "En 15 minutos: $nombreActividad"
    TipoAvisoActividad.VENCIDA -> "Venció: $nombreActividad"
}
