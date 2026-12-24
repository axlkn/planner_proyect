package com.example.planner.viewmodel

import com.example.planner.data.model.Actividad
import com.example.planner.data.model.ActividadConCurso
import com.example.planner.data.model.BloqueDeClase
import com.example.planner.data.model.BloqueDeClaseCalendario
import com.example.planner.data.model.DiaSemana
import com.example.planner.data.model.EstadoActividad
import com.example.planner.data.model.PrioridadActividad
import com.example.planner.data.model.Sesion
import com.example.planner.data.model.SesionCalendario
import com.example.planner.data.model.TipoActividad
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import java.time.DayOfWeek
import java.time.LocalDate
import java.time.LocalDateTime
import java.time.LocalTime

/**
 * Pruebas puras de las reglas de posición/tamaño de la rejilla semanal:
 * minutos desde medianoche, duración mínima visual, recorte a medianoche y
 * agrupación de marcadores por día.
 */
class CalendarioPosicionTest {

    private val semana = SemanaCalendario.de(LocalDate.of(2026, 12, 23))

    private fun item(
        id: Long,
        inicio: LocalDateTime?,
        duracion: Int? = null,
        actividadId: Long = 1L,
        nombreActividad: String = "Informe",
        nombreSubtarea: String? = null
    ) = SesionCalendario(
        sesion = Sesion(
            id = id,
            actividadId = if (nombreSubtarea == null) actividadId else null,
            subtareaId = if (nombreSubtarea != null) 10L else null,
            fechaHoraProgramada = inicio,
            duracionPlanificadaMinutos = duracion
        ),
        actividadIdPadre = actividadId,
        nombreActividad = nombreActividad,
        nombreSubtarea = nombreSubtarea
    )

    @Test
    fun `minutos desde medianoche y duracion minima visual`() {
        assertEquals(0, minutosDesdeMedianoche(LocalTime.of(0, 0)))
        assertEquals(9 * 60 + 30, minutosDesdeMedianoche(LocalTime.of(9, 30)))
        assertEquals(23 * 60 + 59, minutosDesdeMedianoche(LocalTime.of(23, 59)))

        assertEquals(DURACION_MINIMA_VISUAL_MINUTOS, duracionVisualMinutos(null))
        assertEquals(DURACION_MINIMA_VISUAL_MINUTOS, duracionVisualMinutos(0))
        assertEquals(DURACION_MINIMA_VISUAL_MINUTOS, duracionVisualMinutos(15))
        assertEquals(DURACION_MINIMA_VISUAL_MINUTOS, duracionVisualMinutos(30))
        assertEquals(45, duracionVisualMinutos(45))
        assertEquals(120, duracionVisualMinutos(120))
    }

    @Test
    fun `coloca sesiones por dia y hora y usa minimo visual si no hay duracion`() {
        val conDuracion = item(1, LocalDateTime.of(2026, 12, 21, 10, 15), 45)
        val sinDuracion = item(2, LocalDateTime.of(2026, 12, 22, 8, 0), null)
        val muyCorta = item(3, LocalDateTime.of(2026, 12, 22, 8, 0), 10)

        val bloques = construirBloquesSesion(listOf(muyCorta, conDuracion, sinDuracion), semana)

        assertEquals(listOf(1L, 2L, 3L), bloques.map { it.sesion.sesion.id })
        val primero = bloques.first()
        assertEquals(LocalDate.of(2026, 12, 21), primero.dia)
        assertEquals(10 * 60 + 15, primero.minutoInicio)
        assertEquals(11 * 60, primero.minutoFin)
        assertEquals(45, primero.duracionVisualMinutos)

        val segundo = bloques[1]
        assertEquals(LocalDate.of(2026, 12, 22), segundo.dia)
        assertEquals(8 * 60, segundo.minutoInicio)
        assertEquals(8 * 60 + DURACION_MINIMA_VISUAL_MINUTOS, segundo.minutoFin)

        // Una duración real menor que el mínimo también se dibuja con el mínimo.
        val tercero = bloques[2]
        assertEquals(DURACION_MINIMA_VISUAL_MINUTOS, tercero.duracionVisualMinutos)
    }

    @Test
    fun `ignora sesiones sin programar o fuera de la semana y recorta a medianoche`() {
        val cruzaMedianoche = item(1, LocalDateTime.of(2026, 12, 27, 23, 30), 120)
        val fuera = item(2, LocalDateTime.of(2026, 12, 28, 0, 0), 30)
        val sinFecha = item(3, null, 30)
        val enSemana = item(4, LocalDateTime.of(2026, 12, 27, 12, 0), 30)

        val bloques = construirBloquesSesion(
            listOf(cruzaMedianoche, fuera, sinFecha, enSemana),
            semana
        )

        assertEquals(listOf(4L, 1L), bloques.map { it.sesion.sesion.id })
        val recortado = bloques.last()
        assertEquals(23 * 60 + 30, recortado.minutoInicio)
        assertEquals(MINUTOS_POR_DIA, recortado.minutoFin)
        assertEquals(30, recortado.duracionVisualMinutos)
        assertTrue(bloques.all { it.minutoFin <= MINUTOS_POR_DIA })
    }

    @Test
    fun `agrupa bloques y actividades por dia`() {
        val lunes1 = item(1, LocalDateTime.of(2026, 12, 21, 9, 0), 30)
        val lunes2 = item(2, LocalDateTime.of(2026, 12, 21, 8, 0), 30)
        val martes = item(3, LocalDateTime.of(2026, 12, 22, 9, 0), 30)
        val grupos = agruparBloquesPorDia(construirBloquesSesion(listOf(lunes1, lunes2, martes), semana))
        assertEquals(setOf(LocalDate.of(2026, 12, 21), LocalDate.of(2026, 12, 22)), grupos.keys)
        assertEquals(listOf(2L, 1L), grupos.getValue(LocalDate.of(2026, 12, 21)).map { it.sesion.sesion.id })

        fun actividad(id: Long, fecha: LocalDate?) = ActividadConCurso(
            actividad = Actividad(
                id = id,
                nombre = "Actividad $id",
                tipo = TipoActividad.TAREA,
                fechaLimite = fecha,
                prioridad = PrioridadActividad.MEDIA
            ),
            nombreCurso = null
        )

        val actividades = agruparActividadesPorDia(
            listOf(
                actividad(1, LocalDate.of(2026, 12, 22)),
                actividad(2, null),
                actividad(3, LocalDate.of(2026, 12, 22)),
                actividad(4, LocalDate.of(2026, 12, 23))
            )
        )
        assertEquals(setOf(LocalDate.of(2026, 12, 22), LocalDate.of(2026, 12, 23)), actividades.keys)
        assertEquals(listOf(1L, 3L), actividades.getValue(LocalDate.of(2026, 12, 22)).map { it.actividad.id })
    }

    @Test
    fun `SemanaCalendario siempre empieza en lunes`() {
        val lunes = SemanaCalendario.de(LocalDate.of(2026, 12, 21))
        val domingo = SemanaCalendario.de(LocalDate.of(2026, 12, 27))
        val lunesSiguiente = SemanaCalendario.de(LocalDate.of(2026, 12, 28))

        assertEquals(LocalDate.of(2026, 12, 21), lunes.inicio)
        assertEquals(lunes, domingo)
        assertEquals(LocalDate.of(2026, 12, 27), domingo.fin)
        assertEquals(LocalDate.of(2026, 12, 28), lunesSiguiente.inicio)
        assertEquals(7, lunes.dias.size)
    }

    @Test
    fun `MesCalendario completa la grilla a semanas de lunes a domingo`() {
        // Noviembre de 2026 empieza en domingo y termina en lunes: la grilla
        // necesita 6 semanas completas.
        val mes = MesCalendario.de(LocalDate.of(2026, 11, 15))

        assertEquals(LocalDate.of(2026, 11, 1), mes.inicio)
        assertEquals(LocalDate.of(2026, 11, 30), mes.fin)
        assertEquals(LocalDate.of(2026, 10, 26), mes.inicioGrilla)
        assertEquals(LocalDate.of(2026, 12, 6), mes.finGrilla)
        assertEquals(6, mes.semanas.size)
        assertTrue(mes.semanas.all { it.size == 7 })
        assertTrue(mes.semanas.all { it.first().dayOfWeek == DayOfWeek.MONDAY })
        assertTrue(mes.semanas.all { it.last().dayOfWeek == DayOfWeek.SUNDAY })
        assertEquals(42, mes.diasGrilla.size)
        assertTrue(mes.contiene(LocalDate.of(2026, 11, 1)))
        assertTrue(mes.contiene(LocalDate.of(2026, 11, 30)))
        assertTrue(!mes.contiene(LocalDate.of(2026, 10, 31)))
        assertTrue(!mes.contiene(LocalDate.of(2026, 12, 1)))
    }

    @Test
    fun `rangoCalendario traduce cada vista a dias inclusivos`() {
        val fecha = LocalDate.of(2026, 12, 23)

        assertEquals(
            RangoCalendario(LocalDate.of(2026, 12, 21), LocalDate.of(2026, 12, 27)),
            rangoCalendario(VistaCalendario.SEMANA, fecha)
        )
        assertEquals(
            RangoCalendario(LocalDate.of(2026, 12, 23), LocalDate.of(2026, 12, 23)),
            rangoCalendario(VistaCalendario.DIA, fecha)
        )
        assertEquals(
            RangoCalendario(LocalDate.of(2026, 12, 1), LocalDate.of(2026, 12, 31)),
            rangoCalendario(VistaCalendario.MES, fecha)
        )
    }

    @Test
    fun `construirBloquesSesion acepta un dia o un rango inclusivo`() {
        val lunes = item(1, LocalDateTime.of(2026, 12, 21, 10, 0), 45)
        val martes = item(2, LocalDateTime.of(2026, 12, 22, 8, 0), 30)
        val miercoles = item(3, LocalDateTime.of(2026, 12, 23, 9, 0), 30)

        val delMartes = construirBloquesSesion(listOf(lunes, martes, miercoles), LocalDate.of(2026, 12, 22))
        assertEquals(listOf(2L), delMartes.map { it.sesion.sesion.id })

        val rango = construirBloquesSesionEnRango(
            listOf(miercoles, lunes, martes),
            LocalDate.of(2026, 12, 21),
            LocalDate.of(2026, 12, 22)
        )
        assertEquals(listOf(1L, 2L), rango.map { it.sesion.sesion.id })
    }

    @Test
    fun `formatea minutos del dia y el rango horario de un bloque`() {
        assertEquals("00:00", formatearMinutoDelDia(0))
        assertEquals("09:05", formatearMinutoDelDia(9 * 60 + 5))
        assertEquals("23:59", formatearMinutoDelDia(23 * 60 + 59))
        assertEquals("24:00", formatearMinutoDelDia(MINUTOS_POR_DIA))
        assertEquals("24:00", formatearMinutoDelDia(2000))

        val normal = BloqueSesionCalendario(
            sesion = item(1, LocalDateTime.of(2026, 12, 21, 9, 0), 90),
            dia = LocalDate.of(2026, 12, 21),
            minutoInicio = 9 * 60,
            minutoFin = 10 * 60 + 30
        )
        val medianoche = BloqueSesionCalendario(
            sesion = item(2, LocalDateTime.of(2026, 12, 27, 23, 30), 120),
            dia = LocalDate.of(2026, 12, 27),
            minutoInicio = 23 * 60 + 30,
            minutoFin = MINUTOS_POR_DIA
        )
        assertEquals("09:00 – 10:30", textoHorarioBloque(normal))
        assertEquals("23:30 – 24:00", textoHorarioBloque(medianoche))
    }

    @Test
    fun `construirResumenesMes agrupa por dia, ordena y trunca con mas elementos`() {
        fun actividad(
            id: Long,
            nombre: String,
            fecha: LocalDate?,
            estado: EstadoActividad = EstadoActividad.PENDIENTE
        ) = ActividadConCurso(
            actividad = Actividad(
                id = id,
                nombre = nombre,
                tipo = TipoActividad.TAREA,
                fechaLimite = fecha,
                prioridad = PrioridadActividad.MEDIA,
                estado = estado
            ),
            nombreCurso = null
        )

        val hoy = LocalDate.of(2026, 12, 23)
        val info = item(10, LocalDateTime.of(2026, 12, 22, 15, 0), 30, actividadId = 1L, nombreActividad = "Informe")
        val infoSub = item(
            11,
            LocalDateTime.of(2026, 12, 22, 9, 0),
            30,
            actividadId = 1L,
            nombreActividad = "Informe",
            nombreSubtarea = "Primera parte"
        )
        val otroDia = item(12, LocalDateTime.of(2026, 12, 23, 8, 0), 30, actividadId = 2L, nombreActividad = "Ensayo")
        val sinProgramar = item(13, null, 30, actividadId = 1L, nombreActividad = "Informe")

        val resumenes = construirResumenesMes(
            actividades = listOf(
                actividad(1, "Vencida", LocalDate.of(2026, 12, 22)),
                actividad(2, "Hecha", LocalDate.of(2026, 12, 22), EstadoActividad.COMPLETADA),
                actividad(3, "Sin fecha", null),
                actividad(4, "Ensayo", LocalDate.of(2026, 12, 23))
            ),
            sesiones = listOf(info, infoSub, otroDia, sinProgramar),
            hoy = hoy
        )

        // El día 22 tiene 2 actividades y 2 sesiones; con el máximo de 3 se
        // trunca la última sesión y el resto pasa a "+1 más".
        val dia22 = resumenes.getValue(LocalDate.of(2026, 12, 22))
        assertEquals(3, dia22.itemsVisibles.size)
        assertEquals(1, dia22.restantes)
        assertEquals(4, dia22.total)
        assertEquals(
            listOf("Vencida", "Hecha", "Subtarea: Primera parte"),
            dia22.itemsVisibles.map { it.texto }
        )
        assertEquals(
            listOf(
                TipoItemDiaMes.ACTIVIDAD,
                TipoItemDiaMes.ACTIVIDAD,
                TipoItemDiaMes.SESION
            ),
            dia22.itemsVisibles.map { it.tipo }
        )
        assertTrue(dia22.itemsVisibles[0].vencida)
        assertTrue(!dia22.itemsVisibles[0].completada)
        assertTrue(dia22.itemsVisibles[1].completada)
        assertTrue(!dia22.itemsVisibles[1].vencida)

        val dia23 = resumenes.getValue(LocalDate.of(2026, 12, 23))
        assertEquals(listOf("Ensayo", "Ensayo"), dia23.itemsVisibles.map { it.texto })
        assertEquals(0, dia23.restantes)
        assertEquals(
            listOf(TipoItemDiaMes.ACTIVIDAD, TipoItemDiaMes.SESION),
            dia23.itemsVisibles.map { it.tipo }
        )

        // Con un límite de 2, el día 22 trunca a 2 visibles y 2 restantes.
        val truncado = construirResumenesMes(
            actividades = listOf(
                actividad(1, "Vencida", LocalDate.of(2026, 12, 22)),
                actividad(2, "Hecha", LocalDate.of(2026, 12, 22), EstadoActividad.COMPLETADA)
            ),
            sesiones = listOf(info, infoSub, sinProgramar),
            hoy = hoy,
            maxVisiblesPorDia = 2
        )
        val dia22Truncado = truncado.getValue(LocalDate.of(2026, 12, 22))
        assertEquals(listOf("Vencida", "Hecha"), dia22Truncado.itemsVisibles.map { it.texto })
        assertEquals(2, dia22Truncado.restantes)
        assertEquals(4, dia22Truncado.total)
        // Las sesiones se ordenan por hora y usan el título con subtarea.
        assertEquals(
            listOf("Subtarea: Primera parte", "Informe"),
            listOf(infoSub, info).map { it.titulo }
        )
        // La actividad sin fecha y la sesión sin programar no aparecen en el mes.
        assertEquals(setOf(LocalDate.of(2026, 12, 22)), truncado.keys)
    }

    // ------------------------------------------------ Bloques de clase (calendario)

    private fun bloque(
        id: Long,
        curso: String,
        dia: DiaSemana,
        inicio: LocalTime,
        fin: LocalTime,
        desde: LocalDate,
        hasta: LocalDate
    ) = BloqueDeClaseCalendario(
        bloque = BloqueDeClase(
            id = id,
            cursoId = id,
            diaSemana = dia,
            horaInicio = inicio,
            horaFin = fin
        ),
        nombreCurso = curso,
        fechaInicioCiclo = desde,
        fechaFinCiclo = hasta
    )

    @Test
    fun `deriva ocurrencias de bloques por cada fecha visible dentro de la vigencia`() {
        val calculo = bloque(
            id = 1,
            curso = "Cálculo",
            dia = DiaSemana.MARTES,
            inicio = LocalTime.of(9, 0),
            fin = LocalTime.of(11, 0),
            desde = LocalDate.of(2026, 12, 22), // empieza en martes
            hasta = LocalDate.of(2026, 12, 29)  // termina en martes
        )
        val sinMartesEnCiclo = bloque(
            id = 2,
            curso = "Ética",
            dia = DiaSemana.MARTES,
            inicio = LocalTime.of(10, 0),
            fin = LocalTime.of(12, 0),
            desde = LocalDate.of(2026, 12, 24),
            hasta = LocalDate.of(2026, 12, 28)
        )
        val fueraDeRango = bloque(
            id = 3,
            curso = "Física",
            dia = DiaSemana.LUNES,
            inicio = LocalTime.of(8, 0),
            fin = LocalTime.of(9, 0),
            desde = LocalDate.of(2027, 1, 1),
            hasta = LocalDate.of(2027, 2, 28)
        )

        val ocurrencias = construirBloquesClaseEnRango(
            bloques = listOf(fueraDeRango, sinMartesEnCiclo, calculo),
            inicio = LocalDate.of(2026, 12, 21),
            fin = LocalDate.of(2027, 1, 3)
        )

        // Dos martes dentro del ciclo: 22 y 29 de diciembre (ambos extremos incluidos).
        assertEquals(
            listOf(
                LocalDate.of(2026, 12, 22) to 1L,
                LocalDate.of(2026, 12, 29) to 1L
            ),
            ocurrencias.map { it.dia to it.bloque.bloque.id }
        )
        assertTrue(ocurrencias.all { it.minutoInicio == 9 * 60 && it.minutoFin == 11 * 60 })
        assertTrue(ocurrencias.all { it.bloque.nombreCurso == "Cálculo" })
        assertTrue(ocurrencias.all { it.duracionVisualMinutos == 120 })
    }

    @Test
    fun `ordena, agrupa y aplica minimo visual a los bloques de clase`() {
        val corto = bloque(
            id = 2,
            curso = "Química",
            dia = DiaSemana.LUNES,
            inicio = LocalTime.of(8, 0),
            fin = LocalTime.of(8, 15),
            desde = LocalDate.of(2026, 12, 21),
            hasta = LocalDate.of(2026, 12, 27)
        )
        val largo = bloque(
            id = 1,
            curso = "Cálculo",
            dia = DiaSemana.LUNES,
            inicio = LocalTime.of(9, 0),
            fin = LocalTime.of(10, 0),
            desde = LocalDate.of(2026, 12, 21),
            hasta = LocalDate.of(2026, 12, 27)
        )
        val invalido = bloque(
            id = 3,
            curso = "Roto",
            dia = DiaSemana.LUNES,
            inicio = LocalTime.of(10, 0),
            fin = LocalTime.of(10, 0),
            desde = LocalDate.of(2026, 12, 21),
            hasta = LocalDate.of(2026, 12, 27)
        )

        val ocurrencias = construirBloquesClaseEnRango(
            bloques = listOf(largo, corto, invalido),
            inicio = LocalDate.of(2026, 12, 21),
            fin = LocalDate.of(2026, 12, 27)
        )

        assertEquals(listOf(2L, 1L), ocurrencias.map { it.bloque.bloque.id })
        assertEquals(8 * 60, ocurrencias.first().minutoInicio)
        assertEquals(8 * 60 + DURACION_MINIMA_VISUAL_MINUTOS, ocurrencias.first().minutoFin)
        assertEquals("08:00 – 08:30", textoHorarioBloque(ocurrencias.first()))
        val agrupados = agruparBloquesClasePorDia(ocurrencias)
        assertEquals(setOf(LocalDate.of(2026, 12, 21)), agrupados.keys)
        assertEquals(2, agrupados.getValue(LocalDate.of(2026, 12, 21)).size)

        assertTrue(construirBloquesClaseEnRango(emptyList(), LocalDate.of(2026, 12, 21), LocalDate.of(2026, 12, 27)).isEmpty())
        assertTrue(
            construirBloquesClaseEnRango(
                listOf(largo),
                LocalDate.of(2026, 12, 28),
                LocalDate.of(2026, 12, 27)
            ).isEmpty()
        )
    }

    @Test
    fun `el resumen mensual incluye bloques de clase con el nombre del curso`() {
        val martes = LocalDate.of(2026, 12, 22)
        val ocurrencias = listOf(
            BloqueClaseCalendario(
                bloque = bloque(
                    id = 1,
                    curso = "Cálculo",
                    dia = DiaSemana.MARTES,
                    inicio = LocalTime.of(9, 0),
                    fin = LocalTime.of(11, 0),
                    desde = LocalDate.of(2026, 12, 1),
                    hasta = LocalDate.of(2026, 12, 31)
                ),
                dia = martes,
                minutoInicio = 9 * 60,
                minutoFin = 11 * 60
            )
        )
        val sesion = item(10, LocalDateTime.of(2026, 12, 22, 15, 0), 30, nombreActividad = "Informe")

        val resumenes = construirResumenesMes(
            actividades = emptyList(),
            sesiones = listOf(sesion),
            hoy = LocalDate.of(2026, 12, 23),
            bloquesClase = ocurrencias
        )

        val dia = resumenes.getValue(martes)
        assertEquals(listOf("Informe", "Cálculo"), dia.itemsVisibles.map { it.texto })
        assertEquals(
            listOf(TipoItemDiaMes.SESION, TipoItemDiaMes.BLOQUE_CLASE),
            dia.itemsVisibles.map { it.tipo }
        )
        assertEquals(0, dia.restantes)

        val truncado = construirResumenesMes(
            actividades = emptyList(),
            sesiones = listOf(sesion),
            hoy = LocalDate.of(2026, 12, 23),
            maxVisiblesPorDia = 1,
            bloquesClase = ocurrencias
        ).getValue(martes)
        assertEquals(listOf("Informe"), truncado.itemsVisibles.map { it.texto })
        assertEquals(1, truncado.restantes)
        assertEquals(2, truncado.total)
    }
}
