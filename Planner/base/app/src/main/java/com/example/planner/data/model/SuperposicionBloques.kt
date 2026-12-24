package com.example.planner.data.model

import java.time.DayOfWeek
import java.time.LocalDate
import java.time.LocalDateTime
import java.time.LocalTime

/**
 * Reglas puras de superposición de horarios con bloques de clase (sin Room ni
 * Android), reutilizables por los ViewModels y fáciles de probar en JVM.
 *
 * Todas las franjas se tratan como intervalos semiabiertos
 * `[horaInicio, horaFin)`: terminar justo cuando empieza otra actividad no es
 * un choque. Los avisos resultantes son orientativos: nunca bloquean guardar.
 */

/** Equivalente inverso de [aDiaSemana]. */
fun DiaSemana.aDayOfWeek(): DayOfWeek = when (this) {
    DiaSemana.LUNES -> DayOfWeek.MONDAY
    DiaSemana.MARTES -> DayOfWeek.TUESDAY
    DiaSemana.MIERCOLES -> DayOfWeek.WEDNESDAY
    DiaSemana.JUEVES -> DayOfWeek.THURSDAY
    DiaSemana.VIERNES -> DayOfWeek.FRIDAY
    DiaSemana.SABADO -> DayOfWeek.SATURDAY
    DiaSemana.DOMINGO -> DayOfWeek.SUNDAY
}

/** ¿La fecha cae dentro de la vigencia inclusiva del ciclo? */
fun CicloAcademico.contiene(fecha: LocalDate): Boolean =
    !fecha.isBefore(fechaInicio) && !fecha.isAfter(fechaFin)

/**
 * ¿Existe al menos una fecha real dentro de [inicio]..[fin] (ambos inclusive)
 * cuyo día de la semana sea [diaSemana]?
 *
 * Se usa para decidir si dos bloques de cursos distintos (o del mismo curso)
 * llegan a coexistir: si sus ciclos se solapan solo en fechas de otros días,
 * el bloque recurrente nunca se repite a la vez y no hay conflicto.
 */
fun existeFechaConDiaSemana(
    diaSemana: DiaSemana,
    inicio: LocalDate,
    fin: LocalDate
): Boolean {
    if (inicio.isAfter(fin)) return false
    val objetivo = diaSemana.aDayOfWeek()
    val delta = (objetivo.value - inicio.dayOfWeek.value + 7) % 7
    val primera = inicio.plusDays(delta.toLong())
    return !primera.isAfter(fin)
}

/**
 * Bloques que chocan con un bloque candidato (Reglas 1 y 3).
 *
 * [candidatos] ya viene filtrado por la consulta SQL por día y solape horario
 * (y sin el propio bloque al editar). Aquí se aplica la vigencia: el ciclo del
 * curso candidato ([cicloCandidato]) debe compartir con el ciclo del bloque
 * propuesto ([cicloPropio]) alguna fecha real con [diaSemana].
 */
fun bloquesEnConflictoConBloque(
    diaSemana: DiaSemana,
    cicloPropio: CicloAcademico?,
    candidatos: List<BloqueDeClaseCalendario>
): List<BloqueDeClaseCalendario> {
    if (cicloPropio == null) return emptyList()
    return candidatos.filter { candidato ->
        val inicioComun = maxOf(cicloPropio.fechaInicio, candidato.fechaInicioCiclo)
        val finComun = minOf(cicloPropio.fechaFin, candidato.fechaFinCiclo)
        existeFechaConDiaSemana(diaSemana, inicioComun, finComun)
    }
}

/**
 * Bloques de clase que chocan con una sesión programada (Regla 2).
 *
 * - La sesión solo puede chocar con bloques vigentes en la fecha evaluada
 *   (fecha del inicio, o del día siguiente si la sesión cruza medianoche):
 *   `fechaInicioCiclo <= fecha <= fechaFinCiclo`.
 * - Con duración positiva, la sesión ocupa
 *   `[inicio, inicio + duración)` y se compara con `[horaInicio, horaFin)` del
 *   bloque en cada fecha que toque. Si la sesión cruza medianoche, se revisan
 *   también los bloques del día siguiente en su tramo `[00:00, fin)`.
 * - Sin duración (o duración <= 0), solo se comprueba si la hora de inicio de
 *   la sesión cae dentro del bloque (`horaInicio <= inicio < horaFin`).
 * - Se revisan TODOS los bloques de TODOS los cursos: también los del curso de
 *   la sesión y los de actividades independientes (choque de agenda personal).
 */
fun bloquesEnConflictoConSesion(
    bloques: List<BloqueDeClaseCalendario>,
    fechaHoraProgramada: LocalDateTime,
    duracionMinutos: Int?
): List<BloqueDeClaseCalendario> {
    val fechaInicioSesion = fechaHoraProgramada.toLocalDate()
    val horaInicioSesion = fechaHoraProgramada.toLocalTime()
    val duracion = duracionMinutos?.takeIf { it > 0 }

    if (duracion == null) {
        return bloques.filter { candidato ->
            val bloque = candidato.bloque
            bloque.diaSemana == fechaInicioSesion.aDiaSemana() &&
                fechaEnVigencia(candidato, fechaInicioSesion) &&
                enFranja(horaInicioSesion, bloque.horaInicio, bloque.horaFin)
        }
    }

    val finSesion = fechaHoraProgramada.plusMinutes(duracion.toLong())
    return bloques.filter { candidato ->
        val bloque = candidato.bloque
        fechasCandidatas(fechaInicioSesion, finSesion.toLocalDate()).any { fecha ->
            bloque.diaSemana == fecha.aDiaSemana() &&
                fechaEnVigencia(candidato, fecha) &&
                solapanEnFecha(
                    fecha = fecha,
                    inicioSesion = fechaHoraProgramada,
                    finSesion = finSesion,
                    horaInicioBloque = bloque.horaInicio,
                    horaFinBloque = bloque.horaFin
                )
        }
    }
}

private fun fechaEnVigencia(candidato: BloqueDeClaseCalendario, fecha: LocalDate): Boolean =
    !fecha.isBefore(candidato.fechaInicioCiclo) && !fecha.isAfter(candidato.fechaFinCiclo)

private fun fechasCandidatas(inicio: LocalDate, fin: LocalDate): List<LocalDate> =
    if (inicio == fin) listOf(inicio) else listOf(inicio, fin)

private fun enFranja(hora: LocalTime, inicio: LocalTime, fin: LocalTime): Boolean =
    !hora.isBefore(inicio) && hora.isBefore(fin)

private fun solapanEnFecha(
    fecha: LocalDate,
    inicioSesion: LocalDateTime,
    finSesion: LocalDateTime,
    horaInicioBloque: LocalTime,
    horaFinBloque: LocalTime
): Boolean {
    val inicioBloque = fecha.atTime(horaInicioBloque)
    val finBloque = fecha.atTime(horaFinBloque)
    return inicioSesion.isBefore(finBloque) && inicioBloque.isBefore(finSesion)
}
