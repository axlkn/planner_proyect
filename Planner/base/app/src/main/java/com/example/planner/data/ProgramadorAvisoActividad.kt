package com.example.planner.data

import com.example.planner.data.model.AvisoVencimientoActividad

/**
 * Abstracción que usa [PlannerRepository] para programar o cancelar los avisos
 * de vencimiento de una actividad.
 *
 * El repositorio no conoce WorkManager: en producción se inyecta la
 * implementación basada en WorkManager y en las pruebas JVM un doble en
 * memoria. La decisión de qué avisos corresponden y cuándo programarlos queda
 * centralizada en el repositorio y en las reglas puras de
 * [com.example.planner.data.model.avisosVencimientoProgramables].
 */
interface ProgramadorAvisoActividad {

    /** Programa (o reemplaza) el trabajo único del [aviso] de la actividad. */
    fun programarAvisoActividad(actividadId: Long, aviso: AvisoVencimientoActividad)

    /** Cancela los cuatro trabajos de aviso de la actividad, si existen. */
    fun cancelarAvisosActividad(actividadId: Long)

    companion object {
        /** Implementación neutra para pruebas que no se interesan por la programación. */
        val SIN_PROGRAMACION: ProgramadorAvisoActividad =
            object : ProgramadorAvisoActividad {
                override fun programarAvisoActividad(
                    actividadId: Long,
                    aviso: AvisoVencimientoActividad
                ) = Unit

                override fun cancelarAvisosActividad(actividadId: Long) = Unit
            }
    }
}
