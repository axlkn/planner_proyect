package com.example.planner.data.model

import java.time.LocalDateTime

/**
 * RN-PLA-17: una sesión Pendiente que no se inicia dentro de las 2 horas
 * posteriores a su hora programada pasa automáticamente a Incompleta.
 *
 * La duración planificada NO participa en esta regla: el único dato necesario
 * para programar el trabajo es [Sesion.fechaHoraProgramada]. La duración se
 * usará en otra regla futura (aviso después de la hora esperada de
 * finalización), no aquí.
 */
const val TOLERANCIA_INICIO_SESION_MINUTOS: Long = 120L

/**
 * Momento en el que debe ejecutarse la transición automática de esta sesión,
 * o `null` si no corresponde programar ningún trabajo:
 * - solo aplica a sesiones en estado [EstadoSesion.PENDIENTE];
 * - requiere [Sesion.fechaHoraProgramada];
 * - el disparo es exactamente hora programada + 2 horas.
 */
fun Sesion.fechaHoraTransicionIncompleta(): LocalDateTime? {
    if (estado != EstadoSesion.PENDIENTE) return null
    val programada = fechaHoraProgramada ?: return null
    return programada.plusMinutes(TOLERANCIA_INICIO_SESION_MINUTOS)
}
