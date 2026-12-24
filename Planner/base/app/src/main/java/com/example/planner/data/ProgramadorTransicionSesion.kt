package com.example.planner.data

import java.time.LocalDateTime

/**
 * Abstracción mínima que usa [PlannerRepository] para programar o cancelar la
 * transición automática Pendiente -> Incompleta de una sesión (RN-PLA-17).
 *
 * El repositorio no conoce WorkManager: en producción se inyecta la
 * implementación basada en WorkManager y en las pruebas JVM un doble en
 * memoria. Así la decisión de cuándo programar/cancelar queda centralizada en
 * el repositorio y es comprobable sin Android.
 */
interface ProgramadorTransicionSesion {

    /** Programa (o reemplaza) el trabajo único que ejecutará la transición en [fechaHoraDisparo]. */
    fun programarIncompleta(sesionId: Long, fechaHoraDisparo: LocalDateTime)

    /** Cancela el trabajo único de la sesión, si existe. */
    fun cancelarIncompleta(sesionId: Long)

    /**
     * Programa (o reemplaza) el aviso de fin de sesión (RN-PLA-19) en
     * [fechaHoraDisparo].
     */
    fun programarAvisoSesion(sesionId: Long, fechaHoraDisparo: LocalDateTime) = Unit

    /** Cancela el aviso de fin de sesión de la sesión, si existe. */
    fun cancelarAvisoSesion(sesionId: Long) = Unit

    /**
     * Programa (o reemplaza) la transición automática a INCOMPLETA tras no
     * responder al aviso (RN-PLA-20) en [fechaHoraDisparo].
     */
    fun programarIncompletaPorAviso(sesionId: Long, fechaHoraDisparo: LocalDateTime) = Unit

    /** Cancela la transición automática por aviso de la sesión, si existe. */
    fun cancelarIncompletaPorAviso(sesionId: Long) = Unit

    companion object {
        /**
         * Implementación neutra para pruebas que no se interesan por la
         * programación automática. En producción siempre se inyecta la real.
         */
        val SIN_PROGRAMACION: ProgramadorTransicionSesion =
            object : ProgramadorTransicionSesion {
                override fun programarIncompleta(sesionId: Long, fechaHoraDisparo: LocalDateTime) = Unit
                override fun cancelarIncompleta(sesionId: Long) = Unit
            }
    }
}
