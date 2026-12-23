package com.example.planner.viewmodel

import com.example.planner.data.model.DiaSemana
import com.example.planner.data.model.EstadoDisponibilidadDia
import com.example.planner.data.model.RangoHorario
import com.example.planner.data.model.SesionCalendario
import com.example.planner.data.model.aDiaSemana
import java.time.LocalDate
import java.time.LocalDateTime

/**
 * Cambio de disponibilidad que la UI quiere guardar. Se modela como dato puro
 * para poder calcular el conflicto antes de escribir nada en Room y para
 * conservar la intención pendiente mientras se muestra el diálogo de aviso.
 */
sealed interface CambioDisponibilidadPendiente {

    /** Reemplaza la configuración de un día de la semana en el horario habitual. */
    data class GuardarDiaHabitual(
        val diaSemana: DiaSemana,
        val noDisponible: Boolean,
        val intervalos: List<RangoHorario>
    ) : CambioDisponibilidadPendiente

    /** Crea o actualiza la excepción de una fecha concreta. */
    data class GuardarExcepcion(
        val fecha: LocalDate,
        val noDisponible: Boolean,
        val intervalos: List<RangoHorario>
    ) : CambioDisponibilidadPendiente

    /** Elimina la excepción de una fecha; esa fecha vuelve al horario habitual. */
    data class EliminarExcepcion(
        val id: Long,
        val fecha: LocalDate
    ) : CambioDisponibilidadPendiente
}

/** Resultado del chequeo previo: el cambio solicitado y las sesiones que quedarían sin cobertura. */
data class ConflictoDisponibilidad(
    val cambio: CambioDisponibilidadPendiente,
    val sesionesAfectadas: List<SesionCalendario>
)

/**
 * Disponibilidad efectiva de una fecha: si existe una excepción para esa fecha,
 * ella reemplaza por completo al horario habitual del día de la semana.
 */
fun disponibilidadEfectiva(
    fecha: LocalDate,
    habituales: Map<DiaSemana, EstadoDisponibilidadDia>,
    excepciones: Map<LocalDate, EstadoDisponibilidadDia>
): EstadoDisponibilidadDia =
    excepciones[fecha] ?: habituales[fecha.aDiaSemana()] ?: EstadoDisponibilidadDia()

/**
 * ¿Una sesión programada queda cubierta por la disponibilidad efectiva de su
 * fecha? Se evalúa la hora de inicio (`fechaHoraProgramada`) contra las franjas
 * semiabiertas; una fecha con excepción usa la excepción, no el habitual.
 */
fun estaCubierta(
    fechaHoraProgramada: LocalDateTime,
    habituales: Map<DiaSemana, EstadoDisponibilidadDia>,
    excepciones: Map<LocalDate, EstadoDisponibilidadDia>
): Boolean = disponibilidadEfectiva(
    fecha = fechaHoraProgramada.toLocalDate(),
    habituales = habituales,
    excepciones = excepciones
).cubre(fechaHoraProgramada.toLocalTime())

/**
 * Regla de conflicto pura (sin Android ni Room):
 * - Guardar un día habitual: revisa las sesiones programadas de ese día de la
 *   semana, salvo las fechas que tengan una excepción (la excepción prevalece y
 *   este cambio no altera su cobertura), contra la disponibilidad resultante
 *   de ese día. Si el día queda `noDisponible`, ninguna sesión queda cubierta.
 * - Guardar una excepción: revisa las sesiones de esa fecha exacta contra la
 *   excepción resultante.
 * - Eliminar una excepción: revisa las sesiones de esa fecha contra el horario
 *   habitual al que vuelve la fecha.
 * Una sesión está afectada si su `fechaHoraProgramada` cae en el ámbito del
 * cambio y su hora de inicio queda fuera de los intervalos resultantes. Las
 * sesiones no programadas no participan. Solo es una advertencia: la función
 * no modifica sesiones.
 */
fun calcularSesionesAfectadas(
    cambio: CambioDisponibilidadPendiente,
    habituales: Map<DiaSemana, EstadoDisponibilidadDia>,
    excepciones: Map<LocalDate, EstadoDisponibilidadDia>,
    sesionesProgramadas: List<SesionCalendario>
): List<SesionCalendario> {
    val afectadas = when (cambio) {
        is CambioDisponibilidadPendiente.GuardarDiaHabitual -> {
            val estadoResultante = EstadoDisponibilidadDia(
                noDisponible = cambio.noDisponible,
                intervalos = cambio.intervalos
            )
            sesionesProgramadas.filter { sc ->
                val fechaHora = sc.sesion.fechaHoraProgramada ?: return@filter false
                val fecha = fechaHora.toLocalDate()
                if (fecha.aDiaSemana() != cambio.diaSemana) return@filter false
                // La excepción de esa fecha manda; cambiar el habitual no la toca.
                if (excepciones.containsKey(fecha)) return@filter false
                !estadoResultante.cubre(fechaHora.toLocalTime())
            }
        }

        is CambioDisponibilidadPendiente.GuardarExcepcion -> {
            val estadoResultante = EstadoDisponibilidadDia(
                noDisponible = cambio.noDisponible,
                intervalos = cambio.intervalos
            )
            sesionesProgramadas.filter { sc ->
                val fechaHora = sc.sesion.fechaHoraProgramada ?: return@filter false
                fechaHora.toLocalDate() == cambio.fecha &&
                    !estadoResultante.cubre(fechaHora.toLocalTime())
            }
        }

        is CambioDisponibilidadPendiente.EliminarExcepcion -> {
            val estadoResultante = habituales[cambio.fecha.aDiaSemana()]
                ?: EstadoDisponibilidadDia()
            sesionesProgramadas.filter { sc ->
                val fechaHora = sc.sesion.fechaHoraProgramada ?: return@filter false
                fechaHora.toLocalDate() == cambio.fecha &&
                    !estadoResultante.cubre(fechaHora.toLocalTime())
            }
        }
    }
    return afectadas.sortedWith(
        compareBy<SesionCalendario> { it.sesion.fechaHoraProgramada }.thenBy { it.sesion.id }
    )
}
