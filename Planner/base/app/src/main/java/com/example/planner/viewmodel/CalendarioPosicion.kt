package com.example.planner.viewmodel

import com.example.planner.data.model.ActividadConCurso
import com.example.planner.data.model.BloqueDeClaseCalendario
import com.example.planner.data.model.EstadoActividad
import com.example.planner.data.model.SesionCalendario
import com.example.planner.data.model.aDayOfWeek
import com.example.planner.data.model.estaVencida
import java.time.LocalDate
import java.time.LocalTime

/**
 * Reglas puras de posición, tamaño y agrupación de los elementos del calendario
 * (semanal, diario y mensual).
 *
 * Se mantienen fuera del composable para poder probarlas en la JVM sin
 * depender de Android ni de densidades de pantalla.
 */

/** Altura mínima visual de un bloque de sesión, expresada en minutos de rejilla. */
const val DURACION_MINIMA_VISUAL_MINUTOS = 30
const val MINUTOS_POR_DIA = 24 * 60

/** Máximo de elementos (actividades + sesiones) que se muestran por celda en el mes. */
const val MAX_ITEMS_POR_DIA_MES = 3

/**
 * Minutos desde la medianoche de una hora local (0..1439).
 * Las 00:00 son 0 y las 23:59 son 1439.
 */
fun minutosDesdeMedianoche(hora: LocalTime): Int = hora.hour * 60 + hora.minute

/**
 * Duración que ocupa un bloque en la rejilla:
 * - Si la sesión tiene duración planificada positiva, se respeta tal cual
 *   (una sesión de 90 min ocupa 1,5 filas de hora).
 * - Si no tiene duración (o es <= 0, dato defensivo), se usa la duración
 *   mínima visual para que el bloque siga siendo visible y pulsable.
 */
fun duracionVisualMinutos(duracionPlanificadaMinutos: Int?): Int {
    val planificada = duracionPlanificadaMinutos?.takeIf { it > 0 } ?: 0
    return maxOf(planificada, DURACION_MINIMA_VISUAL_MINUTOS)
}

/**
 * Bloque de una sesión colocado en un día y una franja de minutos de la rejilla.
 * [minutoInicio] está en 0..1439 y [minutoFin] en 1..1440 (siempre dentro del día).
 */
data class BloqueSesionCalendario(
    val sesion: SesionCalendario,
    val dia: LocalDate,
    val minutoInicio: Int,
    val minutoFin: Int
) {
    val duracionVisualMinutos: Int get() = minutoFin - minutoInicio
}

/**
 * Ocurrencia concreta de un bloque de clase en un día visible del calendario.
 * No se persiste: se deriva al vuelo de (diaSemana, horaInicio, horaFin) para
 * cada fecha del rango visible, respetando la vigencia del ciclo del curso.
 */
data class BloqueClaseCalendario(
    val bloque: BloqueDeClaseCalendario,
    val dia: LocalDate,
    val minutoInicio: Int,
    val minutoFin: Int
) {
    val duracionVisualMinutos: Int get() = minutoFin - minutoInicio
}

/**
 * Convierte las sesiones de la semana en bloques posicionados.
 *
 * Decisiones:
 * - Una sesión sin fecha-hora programada no puede colocarse en la rejilla y se
 *   ignora aquí (va en la sección "Sin programar").
 * - Solo se incluyen sesiones cuyo día de inicio pertenece a [semana]. Una
 *   sesión que empieza el domingo 23:30 y dura 2 h se dibuja en el domingo y se
 *   recorta a la medianoche ([minutoFin] <= 1440); no se parte en dos columnas
 *   porque la sesión es una unidad y su hora de inicio identifica su día.
 * - Las sesiones que empiezan el mismo día se ordenan por minuto de inicio y,
 *   a igualdad, por id, para que el orden sea estable entre recomposiciones.
 */
fun construirBloquesSesion(
    sesiones: List<SesionCalendario>,
    semana: SemanaCalendario
): List<BloqueSesionCalendario> =
    construirBloquesSesionEnRango(sesiones, semana.inicio, semana.fin)

/** Variante para la vista diaria: solo las sesiones que empiezan en [dia]. */
fun construirBloquesSesion(
    sesiones: List<SesionCalendario>,
    dia: LocalDate
): List<BloqueSesionCalendario> = construirBloquesSesionEnRango(sesiones, dia, dia)

/**
 * Variante general para cualquier rango inclusivo [inicio]..[fin] (semana, día
 * o mes). Reutiliza exactamente las mismas reglas de posición y recorte que la
 * vista semanal; solo cambia el filtro de días.
 */
fun construirBloquesSesionEnRango(
    sesiones: List<SesionCalendario>,
    inicio: LocalDate,
    fin: LocalDate
): List<BloqueSesionCalendario> =
    sesiones.mapNotNull { item ->
        val fechaHora = item.sesion.fechaHoraProgramada ?: return@mapNotNull null
        val dia = fechaHora.toLocalDate()
        if (dia.isBefore(inicio) || dia.isAfter(fin)) return@mapNotNull null
        val inicioMinutos = minutosDesdeMedianoche(fechaHora.toLocalTime())
        val duracion = duracionVisualMinutos(item.sesion.duracionPlanificadaMinutos)
            .coerceAtMost(MINUTOS_POR_DIA - inicioMinutos)
            .coerceAtLeast(1)
        BloqueSesionCalendario(
            sesion = item,
            dia = dia,
            minutoInicio = inicioMinutos,
            minutoFin = inicioMinutos + duracion
        )
    }.sortedWith(
        compareBy<BloqueSesionCalendario> { it.dia }
            .thenBy { it.minutoInicio }
            .thenBy { it.sesion.sesion.id }
    )

/**
 * Deriva las ocurrencias de bloques de clase para cada fecha inclusiva entre
 * [inicio] y [fin] (semana, día o mes).
 *
 * Reglas:
 * - Un bloque solo genera ocurrencia en fechas dentro de la vigencia de su
 *   ciclo ([BloqueDeClaseCalendario.fechaInicioCiclo]..[fechaFinCiclo]) cuyo día
 *   de la semana coincide con el del bloque.
 * - La franja se coloca con la misma rejilla que las sesiones: minutos desde
 *   medianoche y un mínimo visual ([DURACION_MINIMA_VISUAL_MINUTOS]) para que
 *   un bloque muy corto siga siendo visible, sin pasar de la medianoche.
 * - Se ordenan por día, minuto de inicio y id del bloque para un orden estable.
 */
fun construirBloquesClaseEnRango(
    bloques: List<BloqueDeClaseCalendario>,
    inicio: LocalDate,
    fin: LocalDate
): List<BloqueClaseCalendario> {
    if (fin.isBefore(inicio) || bloques.isEmpty()) return emptyList()
    val resultado = ArrayList<BloqueClaseCalendario>()
    var fecha = inicio
    while (!fecha.isAfter(fin)) {
        bloques.forEach { item ->
            val bloque = item.bloque
            if (fecha.isBefore(item.fechaInicioCiclo) || fecha.isAfter(item.fechaFinCiclo)) {
                return@forEach
            }
            if (bloque.diaSemana.aDayOfWeek() != fecha.dayOfWeek) return@forEach
            if (!bloque.horaInicio.isBefore(bloque.horaFin)) return@forEach
            val inicioMinutos = minutosDesdeMedianoche(bloque.horaInicio)
            val finReal = minutosDesdeMedianoche(bloque.horaFin)
            val duracion = (finReal - inicioMinutos)
                .coerceAtLeast(DURACION_MINIMA_VISUAL_MINUTOS)
                .coerceAtMost(MINUTOS_POR_DIA - inicioMinutos)
                .coerceAtLeast(1)
            resultado.add(
                BloqueClaseCalendario(
                    bloque = item,
                    dia = fecha,
                    minutoInicio = inicioMinutos,
                    minutoFin = inicioMinutos + duracion
                )
            )
        }
        fecha = fecha.plusDays(1)
    }
    return resultado.sortedWith(
        compareBy<BloqueClaseCalendario> { it.dia }
            .thenBy { it.minutoInicio }
            .thenBy { it.bloque.bloque.id }
    )
}

/** Formatea un minuto del día como HH:mm; 1440 (medianoche final) se muestra como 24:00. */
fun formatearMinutoDelDia(minuto: Int): String {
    val acotado = minuto.coerceIn(0, MINUTOS_POR_DIA)
    val horas = acotado / 60
    val minutos = acotado % 60
    return "%02d:%02d".format(horas, minutos)
}

/** Rango horario visible de un bloque: "09:00 – 10:30". */
fun textoHorarioBloque(bloque: BloqueSesionCalendario): String =
    "${formatearMinutoDelDia(bloque.minutoInicio)} – ${formatearMinutoDelDia(bloque.minutoFin)}"

/** Rango horario visible de una ocurrencia de bloque de clase. */
fun textoHorarioBloque(bloque: BloqueClaseCalendario): String =
    "${formatearMinutoDelDia(bloque.minutoInicio)} – ${formatearMinutoDelDia(bloque.minutoFin)}"

/** Agrupa los bloques por día para pintar cada columna. */
fun agruparBloquesPorDia(
    bloques: List<BloqueSesionCalendario>
): Map<LocalDate, List<BloqueSesionCalendario>> = bloques.groupBy { it.dia }

/** Agrupa las ocurrencias de bloques de clase por día para pintar cada columna. */
fun agruparBloquesClasePorDia(
    bloques: List<BloqueClaseCalendario>
): Map<LocalDate, List<BloqueClaseCalendario>> = bloques.groupBy { it.dia }

/**
 * Agrupa las actividades con fecha límite por día. Las actividades sin fecha
 * límite nunca aparecen como marcador en el calendario (solo entran en las
 * consultas las que tienen fecha).
 */
fun agruparActividadesPorDia(
    actividades: List<ActividadConCurso>
): Map<LocalDate, List<ActividadConCurso>> =
    actividades
        .mapNotNull { item -> item.actividad.fechaLimite?.let { fecha -> fecha to item } }
        .groupBy({ it.first }, { it.second })
        .mapValues { (_, lista) ->
            lista.sortedWith(compareBy({ it.actividad.id }))
        }

/** Tipo de elemento listado en una celda del mes (solo nombre, sin horas). */
enum class TipoItemDiaMes { ACTIVIDAD, SESION, BLOQUE_CLASE }

/**
 * Elemento de una celda del calendario mensual. [completada] y [vencida] solo
 * tienen sentido para actividades y se usan para diferenciarlas visualmente.
 */
data class ItemDiaMes(
    val tipo: TipoItemDiaMes,
    val texto: String,
    val completada: Boolean = false,
    val vencida: Boolean = false
)

/** Contenido ya truncado de una celda del mes: visibles + contador "+N más". */
data class ResumenDiaMes(
    val itemsVisibles: List<ItemDiaMes>,
    val restantes: Int
) {
    val total: Int get() = itemsVisibles.size + restantes
}

/**
 * Agrupa actividades (con fecha límite) y sesiones programadas por día y
 * prepara el texto de cada celda del mes.
 *
 * - Solo nombres: actividades primero (marcadores) y después sesiones en orden
 *   horario; nunca se muestran horas ni posiciones.
 * - Se muestran como máximo [maxVisiblesPorDia] elementos; el resto se resume
 *   con [ResumenDiaMes.restantes] ("+N más").
 * - Las actividades completadas quedan marcadas como [ItemDiaMes.completada] y
 *   las vencidas (fecha límite pasada y no completadas) como
 *   [ItemDiaMes.vencida]. Las actividades sin fecha límite y las sesiones sin
 *   programar no entran.
 * - Los bloques de clase ([bloquesClase], ya derivados por fecha) se listan al
 *   final con el nombre del curso, igual que las sesiones y sin horas.
 */
fun construirResumenesMes(
    actividades: List<ActividadConCurso>,
    sesiones: List<SesionCalendario>,
    hoy: LocalDate,
    maxVisiblesPorDia: Int = MAX_ITEMS_POR_DIA_MES,
    bloquesClase: List<BloqueClaseCalendario> = emptyList()
): Map<LocalDate, ResumenDiaMes> {
    val actividadesPorDia = agruparActividadesPorDia(actividades)
    val sesionesPorDia = sesiones
        .mapNotNull { item ->
            val fechaHora = item.sesion.fechaHoraProgramada ?: return@mapNotNull null
            fechaHora.toLocalDate() to item
        }
        .groupBy({ it.first }, { it.second })
        .mapValues { (_, lista) ->
            lista.sortedWith(
                compareBy<SesionCalendario> { it.sesion.fechaHoraProgramada }
                    .thenBy { it.sesion.id }
            )
        }
    val bloquesPorDia = agruparBloquesClasePorDia(bloquesClase)
        .mapValues { (_, lista) ->
            lista.sortedWith(
                compareBy<BloqueClaseCalendario> { it.minutoInicio }
                    .thenBy { it.bloque.bloque.id }
            )
        }
    val limite = maxVisiblesPorDia.coerceAtLeast(0)
    val dias = actividadesPorDia.keys + sesionesPorDia.keys + bloquesPorDia.keys
    return dias.associateWith { dia ->
        val itemsActividad = actividadesPorDia[dia].orEmpty().map { item ->
            val actividad = item.actividad
            ItemDiaMes(
                tipo = TipoItemDiaMes.ACTIVIDAD,
                texto = actividad.nombre,
                completada = actividad.estado == EstadoActividad.COMPLETADA,
                vencida = actividad.estaVencida(hoy)
            )
        }
        val itemsSesion = sesionesPorDia[dia].orEmpty().map { item ->
            ItemDiaMes(
                tipo = TipoItemDiaMes.SESION,
                texto = item.titulo
            )
        }
        val itemsBloque = bloquesPorDia[dia].orEmpty().map { item ->
            ItemDiaMes(
                tipo = TipoItemDiaMes.BLOQUE_CLASE,
                texto = item.bloque.titulo
            )
        }
        val todos = itemsActividad + itemsSesion + itemsBloque
        ResumenDiaMes(
            itemsVisibles = todos.take(limite),
            restantes = (todos.size - limite).coerceAtLeast(0)
        )
    }
}
