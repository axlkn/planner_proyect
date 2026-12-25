package com.example.planner.ui.calendario

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.KeyboardArrowLeft
import androidx.compose.material.icons.automirrored.filled.KeyboardArrowRight
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import com.example.planner.ui.navigation.PlannerTopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextDecoration
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.example.planner.data.model.ActividadConCurso
import com.example.planner.data.model.EstadoActividad
import com.example.planner.data.model.EstadoSesion
import com.example.planner.data.model.SesionCalendario
import com.example.planner.data.model.estaVencida
import com.example.planner.ui.components.EstadoBadge
import com.example.planner.ui.components.EstadoBadgeVencida
import com.example.planner.ui.components.TarjetaPlanner
import com.example.planner.ui.components.comoFecha
import com.example.planner.ui.components.comoMinutos
import com.example.planner.ui.components.formatearFechaLimite
import com.example.planner.ui.navigation.BarraNavegacion
import com.example.planner.ui.navigation.Seccion
import com.example.planner.ui.plannerViewModel
import com.example.planner.ui.theme.PlannerTheme
import com.example.planner.viewmodel.BloqueClaseCalendario
import com.example.planner.viewmodel.BloqueSesionCalendario
import com.example.planner.viewmodel.CalendarioUiState
import com.example.planner.viewmodel.CalendarioViewModel
import com.example.planner.viewmodel.ItemDiaMes
import com.example.planner.viewmodel.MesCalendario
import com.example.planner.viewmodel.ResumenDiaMes
import com.example.planner.viewmodel.SemanaCalendario
import com.example.planner.viewmodel.TipoItemDiaMes
import com.example.planner.viewmodel.VistaCalendario
import com.example.planner.viewmodel.agruparActividadesPorDia
import com.example.planner.viewmodel.agruparBloquesClasePorDia
import com.example.planner.viewmodel.agruparBloquesPorDia
import com.example.planner.viewmodel.construirBloquesSesion
import com.example.planner.viewmodel.construirResumenesMes
import com.example.planner.viewmodel.textoHorarioBloque
import java.time.LocalDate
import java.time.LocalDateTime
import java.time.LocalTime

private val ALTO_HORA: Dp = 58.dp

/** Altura de hora mayor en la vista diaria para dar cabida a más texto por sesión. */
private val ALTO_HORA_DIA: Dp = 84.dp
private val ANCHO_HORAS: Dp = 42.dp
private val ALTO_CELDA_MES: Dp = 108.dp
private const val HORAS_DIA = 24
/** Fondo suavizado para los chips y bloques que usan tokens de estado. */
private const val ALFA_FONDO_ESTADO = 0.22f
private const val ALFA_COMPLETADO = 0.55f

@Composable
private fun colorDeEstadoSesion(estado: EstadoSesion): Color = when (estado) {
    EstadoSesion.PENDIENTE -> PlannerTheme.estado.pendiente.color
    EstadoSesion.EN_MARCHA -> PlannerTheme.estado.enMarcha.color
    EstadoSesion.PAUSADA -> PlannerTheme.estado.pausada.color
    EstadoSesion.FINALIZADA -> PlannerTheme.estado.finalizada.color
    EstadoSesion.INCOMPLETA -> PlannerTheme.estado.incompleta.color
}

private val NOMBRES_DIA = listOf("Lun", "Mar", "Mié", "Jue", "Vie", "Sáb", "Dom")
private val NOMBRES_DIA_LARGO =
    listOf("Lunes", "Martes", "Miércoles", "Jueves", "Viernes", "Sábado", "Domingo")
private val NOMBRES_MES = listOf(
    "Enero", "Febrero", "Marzo", "Abril", "Mayo", "Junio",
    "Julio", "Agosto", "Septiembre", "Octubre", "Noviembre", "Diciembre"
)

/**
 * Pantalla de calendario con selector Semana / Día / Mes.
 *
 * Las tres vistas comparten `fechaReferencia` y la misma consulta de rango del
 * ViewModel; esta pantalla solo elige cómo dibujar el contenido:
 * - Semana: 7 columnas (lunes a domingo) por filas de hora.
 * - Día: línea temporal vertical de un solo día con las 24 horas y más texto
 *   por sesión (nombre y rango horario).
 * - Mes: rejilla tradicional de semanas × días; cada celda muestra solo los
 *   nombres de actividades y sesiones, truncados con "+N más", y al pulsar un
 *   día se abre su vista diaria.
 *
 * Reglas comunes:
 * - Las actividades con fecha límite aparecen como marcadores (semana/día) o
 *   elementos con nombre (mes). Las completadas se ven apagadas/tachadas y las
 *   vencidas usan color de error.
 * - Las actividades vencidas de cualquier fecha van en la franja superior
 *   "Actividades vencidas" y las sesiones sin fecha-hora en "Sin programar";
 *   ambas secciones son compartidas por las tres vistas.
 * - Pulsar una sesión o una actividad abre el detalle de su actividad padre.
 *   Pulsar un hueco libre (semana/día) abre el formulario de creación de sesión
 *   con ese día y hora precargados.
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun CalendarioScreen(
    onAbrirActividad: (Long) -> Unit,
    onCrearSesionEn: (LocalDateTime) -> Unit,
    onIrACiclos: () -> Unit,
    onIrACalendario: () -> Unit,
    onIrAActividades: () -> Unit,
    onIrADisponibilidad: () -> Unit,
    viewModel: CalendarioViewModel = plannerViewModel { CalendarioViewModel(it) }
) {
    val state by viewModel.uiState.collectAsStateWithLifecycle()

    Scaffold(
        topBar = {
            PlannerTopAppBar(
                title = { Text("Calendario") },
                actions = {
                    TextButton(onClick = viewModel::irAHoy) { Text("Hoy") }
                }
            )
        },
        bottomBar = {
            BarraNavegacion(
                seccionActual = Seccion.CALENDARIO,
                onIrACiclos = onIrACiclos,
                onIrACalendario = onIrACalendario,
                onIrAActividades = onIrAActividades,
                onIrADisponibilidad = onIrADisponibilidad
            )
        }
    ) { innerPadding ->
        Column(modifier = Modifier.fillMaxSize().padding(innerPadding)) {
            SelectorVistas(
                vistaActiva = state.vistaActiva,
                onCambiarVista = viewModel::cambiarVista
            )
            NavegacionVista(
                state = state,
                onAnterior = {
                    when (state.vistaActiva) {
                        VistaCalendario.SEMANA -> viewModel.semanaAnterior()
                        VistaCalendario.DIA -> viewModel.diaAnterior()
                        VistaCalendario.MES -> viewModel.mesAnterior()
                    }
                },
                onSiguiente = {
                    when (state.vistaActiva) {
                        VistaCalendario.SEMANA -> viewModel.semanaSiguiente()
                        VistaCalendario.DIA -> viewModel.diaSiguiente()
                        VistaCalendario.MES -> viewModel.mesSiguiente()
                    }
                }
            )
            if (state.cargando) {
                LinearProgressIndicator(modifier = Modifier.fillMaxWidth())
            }

            if (state.actividadesVencidas.isNotEmpty()) {
                FranjaVencidas(
                    actividades = state.actividadesVencidas,
                    hoy = state.hoy,
                    onAbrirActividad = onAbrirActividad
                )
            }

            Box(modifier = Modifier.fillMaxWidth().weight(1f)) {
                when (state.vistaActiva) {
                    VistaCalendario.SEMANA -> VistaSemana(
                        state = state,
                        onCrearSesionEn = onCrearSesionEn,
                        onAbrirActividad = onAbrirActividad
                    )
                    VistaCalendario.DIA -> VistaDia(
                        state = state,
                        onCrearSesionEn = onCrearSesionEn,
                        onAbrirActividad = onAbrirActividad
                    )
                    VistaCalendario.MES -> VistaMes(
                        state = state,
                        onAbrirDia = viewModel::abrirDia
                    )
                }
            }

            if (state.sesionesSinProgramar.isNotEmpty()) {
                SeccionSinProgramar(
                    sesiones = state.sesionesSinProgramar,
                    onAbrirActividad = onAbrirActividad
                )
            }
        }
    }
}

// ------------------------------------------------------------------ Selector

@Composable
private fun SelectorVistas(
    vistaActiva: VistaCalendario,
    onCambiarVista: (VistaCalendario) -> Unit
) {
    Row(
        modifier = Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 6.dp),
        horizontalArrangement = Arrangement.spacedBy(8.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        VistaCalendario.entries.forEach { vista ->
            val etiqueta = when (vista) {
                VistaCalendario.SEMANA -> "Semana"
                VistaCalendario.DIA -> "Día"
                VistaCalendario.MES -> "Mes"
            }
            FilterChip(
                selected = vistaActiva == vista,
                onClick = { onCambiarVista(vista) },
                label = {
                    Text(
                        text = etiqueta,
                        modifier = Modifier.fillMaxWidth(),
                        textAlign = TextAlign.Center
                    )
                },
                modifier = Modifier.weight(1f)
            )
        }
    }
}

@Composable
private fun NavegacionVista(
    state: CalendarioUiState,
    onAnterior: () -> Unit,
    onSiguiente: () -> Unit
) {
    val titulo: String
    val descripcionAnterior: String
    val descripcionSiguiente: String
    when (state.vistaActiva) {
        VistaCalendario.SEMANA -> {
            titulo = "${state.semana.inicio.comoFecha()} – ${state.semana.fin.comoFecha()}"
            descripcionAnterior = "Semana anterior"
            descripcionSiguiente = "Semana siguiente"
        }
        VistaCalendario.DIA -> {
            titulo = "${NOMBRES_DIA_LARGO[state.dia.dayOfWeek.value - 1]} " +
                state.dia.comoFecha()
            descripcionAnterior = "Día anterior"
            descripcionSiguiente = "Día siguiente"
        }
        VistaCalendario.MES -> {
            titulo = tituloMes(state.mes)
            descripcionAnterior = "Mes anterior"
            descripcionSiguiente = "Mes siguiente"
        }
    }
    Row(
        modifier = Modifier.fillMaxWidth().padding(horizontal = 8.dp, vertical = 2.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        IconButton(onClick = onAnterior) {
            Icon(Icons.AutoMirrored.Filled.KeyboardArrowLeft, contentDescription = descripcionAnterior)
        }
        Text(
            text = titulo,
            style = MaterialTheme.typography.titleSmall,
            textAlign = TextAlign.Center,
            modifier = Modifier.weight(1f)
        )
        IconButton(onClick = onSiguiente) {
            Icon(Icons.AutoMirrored.Filled.KeyboardArrowRight, contentDescription = descripcionSiguiente)
        }
    }
}

private fun tituloMes(mes: MesCalendario): String =
    "${NOMBRES_MES[mes.inicio.monthValue - 1]} ${mes.inicio.year}"

// ------------------------------------------------------------- Vista semanal

@Composable
private fun VistaSemana(
    state: CalendarioUiState,
    onCrearSesionEn: (LocalDateTime) -> Unit,
    onAbrirActividad: (Long) -> Unit
) {
    val bloquesPorDia = remember(state.sesionesEnRango, state.semana) {
        agruparBloquesPorDia(construirBloquesSesion(state.sesionesEnRango, state.semana))
    }
    val bloquesClasePorDia = remember(state.bloquesClaseEnRango) {
        agruparBloquesClasePorDia(state.bloquesClaseEnRango)
    }
    val actividadesPorDia = remember(state.actividadesEnRango) {
        agruparActividadesPorDia(state.actividadesEnRango)
    }
    val dias = state.semana.dias

    Column(modifier = Modifier.fillMaxSize()) {
        CabeceraDias(dias = dias, hoy = state.hoy)

        val maxMarcadores = dias.maxOfOrNull { actividadesPorDia[it]?.size ?: 0 } ?: 0
        if (maxMarcadores > 0) {
            MarcadoresActividades(
                dias = dias,
                actividadesPorDia = actividadesPorDia,
                hoy = state.hoy,
                onAbrirActividad = onAbrirActividad
            )
        }

        val densidad = LocalDensity.current
        val scrollState = rememberScrollState(
            // Arranca a las 07:00 para que la jornada habitual quede a la vista
            // sin tener que recorrer las horas de madrugada.
            initial = with(densidad) { (ALTO_HORA * 7f).roundToPx() }
        )
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .weight(1f)
                .verticalScroll(scrollState)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth().height(ALTO_HORA * HORAS_DIA.toFloat())
            ) {
                ColumnaHoras()
                dias.forEach { dia ->
                    ColumnaDia(
                        modifier = Modifier.weight(1f).fillMaxHeight(),
                        dia = dia,
                        bloquesClase = bloquesClasePorDia[dia].orEmpty(),
                        bloques = bloquesPorDia[dia].orEmpty(),
                        onCrearSesionEn = onCrearSesionEn,
                        onAbrirActividad = onAbrirActividad
                    )
                }
            }
        }
    }
}

@Composable
private fun CabeceraDias(
    dias: List<LocalDate>,
    hoy: LocalDate
) {
    Row(modifier = Modifier.fillMaxWidth().padding(horizontal = 4.dp)) {
        Spacer(modifier = Modifier.width(ANCHO_HORAS))
        dias.forEach { dia ->
            val esHoy = dia == hoy
            Column(
                modifier = Modifier.weight(1f),
                horizontalAlignment = Alignment.CenterHorizontally
            ) {
                Surface(
                    shape = MaterialTheme.shapes.small,
                    color = if (esHoy) {
                        MaterialTheme.colorScheme.primary
                    } else {
                        Color.Transparent
                    },
                    contentColor = if (esHoy) {
                        MaterialTheme.colorScheme.onPrimary
                    } else {
                        MaterialTheme.colorScheme.onSurface
                    }
                ) {
                    Column(
                        modifier = Modifier.padding(horizontal = 6.dp, vertical = 3.dp),
                        horizontalAlignment = Alignment.CenterHorizontally
                    ) {
                        Text(
                            text = NOMBRES_DIA[dia.dayOfWeek.value - 1],
                            style = MaterialTheme.typography.labelSmall
                        )
                        Text(
                            text = dia.dayOfMonth.toString(),
                            style = MaterialTheme.typography.titleSmall
                        )
                    }
                }
            }
        }
    }
}

/**
 * Marcadores de actividades con fecha límite, colocados por día encima de la
 * rejilla horaria (nunca como bloques dentro de las horas). Cada marcador
 * abre el detalle de la actividad. Se reutiliza tal cual en semanal y diario:
 * en diario se pasa una lista de un solo día.
 */
@Composable
private fun MarcadoresActividades(
    dias: List<LocalDate>,
    actividadesPorDia: Map<LocalDate, List<ActividadConCurso>>,
    hoy: LocalDate,
    onAbrirActividad: (Long) -> Unit
) {
    Row(
        modifier = Modifier.fillMaxWidth().padding(horizontal = 4.dp),
        verticalAlignment = Alignment.Top
    ) {
        Spacer(modifier = Modifier.width(ANCHO_HORAS))
        dias.forEach { dia ->
            Column(
                modifier = Modifier.weight(1f).padding(horizontal = 1.dp),
                verticalArrangement = Arrangement.spacedBy(2.dp)
            ) {
                actividadesPorDia[dia].orEmpty().forEach { item ->
                    val actividad = item.actividad
                    val completada = actividad.estado == EstadoActividad.COMPLETADA
                    val vencida = actividad.estaVencida(hoy)
                    val colorFondo = when {
                        completada -> MaterialTheme.colorScheme.surfaceVariant
                        vencida -> PlannerTheme.estado.vencida.color.copy(alpha = ALFA_FONDO_ESTADO)
                        else -> MaterialTheme.colorScheme.secondaryContainer
                    }
                    val colorTexto = when {
                        completada -> MaterialTheme.colorScheme.onSurfaceVariant
                        vencida -> MaterialTheme.colorScheme.onSurface
                        else -> MaterialTheme.colorScheme.onSecondaryContainer
                    }
                    Text(
                        text = actividad.nombre,
                        style = MaterialTheme.typography.labelSmall,
                        color = colorTexto,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                        textDecoration = if (completada) TextDecoration.LineThrough else null,
                        modifier = Modifier
                            .fillMaxWidth()
                            .alpha(if (completada) ALFA_COMPLETADO else 1f)
                            .clip(MaterialTheme.shapes.extraSmall)
                            .background(colorFondo)
                            .clickable { onAbrirActividad(actividad.id) }
                            .padding(horizontal = 5.dp, vertical = 4.dp)
                    )
                }
            }
        }
    }
}

// --------------------------------------------------------------- Vista diaria

@Composable
private fun VistaDia(
    state: CalendarioUiState,
    onCrearSesionEn: (LocalDateTime) -> Unit,
    onAbrirActividad: (Long) -> Unit
) {
    val dia = state.dia
    val bloques = remember(state.sesionesEnRango, dia) {
        construirBloquesSesion(state.sesionesEnRango, dia)
    }
    val actividadesPorDia = remember(state.actividadesEnRango) {
        agruparActividadesPorDia(state.actividadesEnRango)
    }

    Column(modifier = Modifier.fillMaxSize()) {
        if (actividadesPorDia[dia].orEmpty().isNotEmpty()) {
            MarcadoresActividades(
                dias = listOf(dia),
                actividadesPorDia = actividadesPorDia,
                hoy = state.hoy,
                onAbrirActividad = onAbrirActividad
            )
        }

        val densidad = LocalDensity.current
        val scrollState = rememberScrollState(
            initial = with(densidad) { (ALTO_HORA_DIA * 7f).roundToPx() }
        )
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .weight(1f)
                .verticalScroll(scrollState)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth().height(ALTO_HORA_DIA * HORAS_DIA.toFloat())
            ) {
                ColumnaHoras(altoHora = ALTO_HORA_DIA)
                ColumnaDia(
                    modifier = Modifier.weight(1f).fillMaxHeight(),
                    dia = dia,
                    bloquesClase = state.bloquesClaseEnRango,
                    bloques = bloques,
                    onCrearSesionEn = onCrearSesionEn,
                    onAbrirActividad = onAbrirActividad,
                    altoHora = ALTO_HORA_DIA,
                    detallada = true
                )
            }
        }
    }
}

@Composable
private fun ColumnaHoras(altoHora: Dp = ALTO_HORA) {
    Column(modifier = Modifier.width(ANCHO_HORAS).fillMaxHeight()) {
        for (hora in 0 until HORAS_DIA) {
            Box(
                modifier = Modifier.fillMaxWidth().height(altoHora),
                contentAlignment = Alignment.TopEnd
            ) {
                Text(
                    text = hora.toString().padStart(2, '0') + ":00",
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.padding(top = 1.dp, end = 4.dp)
                )
            }
        }
    }
}

@Composable
private fun ColumnaDia(
    modifier: Modifier,
    dia: LocalDate,
    bloques: List<BloqueSesionCalendario>,
    onCrearSesionEn: (LocalDateTime) -> Unit,
    onAbrirActividad: (Long) -> Unit,
    bloquesClase: List<BloqueClaseCalendario> = emptyList(),
    altoHora: Dp = ALTO_HORA,
    detallada: Boolean = false
) {
    Box(modifier = modifier) {
        // Celdas de una hora: cada una es un hueco libre pulsable. Los bloques
        // de sesión se dibujan encima y consumen su propio toque.
        Column(modifier = Modifier.fillMaxSize()) {
            for (hora in 0 until HORAS_DIA) {
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(altoHora)
                        .border(
                            width = 0.5.dp,
                            color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.6f)
                        )
                        .clickable {
                            onCrearSesionEn(LocalDateTime.of(dia, LocalTime.of(hora, 0)))
                        }
                )
            }
        }
        // Primero los bloques de clase: van en segundo plano, no son pulsables
        // y dejan pasar el toque a la celda libre o a la sesión que se les
        // superponga.
        bloquesClase.forEach { bloque ->
            val y = altoHora * (bloque.minutoInicio / 60f)
            val alto = (altoHora * (bloque.duracionVisualMinutos / 60f))
                .coerceAtLeast(if (detallada) 38.dp else 18.dp)
            TarjetaBloqueClase(
                bloque = bloque,
                alto = alto,
                detallada = detallada,
                modifier = Modifier
                    .offset(y = y)
                    .fillMaxWidth()
                    .height(alto)
                    .padding(horizontal = 1.dp, vertical = 0.5.dp)
            )
        }
        bloques.forEach { bloque ->
            val y = altoHora * (bloque.minutoInicio / 60f)
            val alto = (altoHora * (bloque.duracionVisualMinutos / 60f))
                .coerceAtLeast(if (detallada) 38.dp else 18.dp)
            TarjetaBloqueSesion(
                bloque = bloque,
                alto = alto,
                detallada = detallada,
                modifier = Modifier
                    .offset(y = y)
                    .fillMaxWidth()
                    .height(alto)
                    .padding(horizontal = 1.dp, vertical = 0.5.dp)
                    .clickable { onAbrirActividad(bloque.sesion.actividadIdPadre) }
            )
        }
    }
}

@Composable
private fun TarjetaBloqueSesion(
    bloque: BloqueSesionCalendario,
    alto: Dp,
    modifier: Modifier = Modifier,
    detallada: Boolean = false
) {
    val estado = bloque.sesion.sesion.estado
    val finalizada = estado == EstadoSesion.FINALIZADA
    // Los bloques de sesión toman su color de los tokens semánticos de estado,
    // suavizados como fondo, con el texto principal encima.
    val fondo = colorDeEstadoSesion(estado).copy(alpha = ALFA_FONDO_ESTADO)
    val texto = MaterialTheme.colorScheme.onSurface
    Box(
        modifier = modifier
            .alpha(if (finalizada) ALFA_COMPLETADO else 1f)
            .clip(MaterialTheme.shapes.extraSmall)
            .background(fondo)
            .padding(
                horizontal = if (detallada) 8.dp else 4.dp,
                vertical = 3.dp
            )
    ) {
        Column {
            Text(
                text = bloque.sesion.titulo,
                style = if (detallada) {
                    MaterialTheme.typography.labelMedium
                } else {
                    MaterialTheme.typography.labelSmall
                },
                color = texto,
                textDecoration = if (finalizada) TextDecoration.LineThrough else null,
                maxLines = if (detallada) {
                    if (alto >= 60.dp) 2 else 1
                } else {
                    if (alto >= 40.dp) 2 else 1
                },
                overflow = TextOverflow.Ellipsis
            )
            if (detallada && bloque.sesion.nombreSubtarea != null && alto >= 66.dp) {
                Text(
                    text = bloque.sesion.nombreActividad,
                    style = MaterialTheme.typography.labelSmall,
                    color = texto.copy(alpha = 0.8f),
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
            }
            if (detallada) {
                Text(
                    text = textoHorarioBloque(bloque),
                    style = MaterialTheme.typography.labelSmall,
                    color = texto.copy(alpha = 0.85f),
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
            } else if (alto >= 48.dp && bloque.sesion.sesion.duracionPlanificadaMinutos != null) {
                Text(
                    text = "${bloque.sesion.sesion.duracionPlanificadaMinutos} min",
                    style = MaterialTheme.typography.labelSmall,
                    color = texto.copy(alpha = 0.8f),
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
            }
        }
    }
}

/**
 * Bloque de clase (recurrente) en la rejilla. Usa el token semántico
 * [PlannerTheme.estado.bloqueClase] suavizado como fondo, igual que las
 * sesiones usan su color de estado. No es pulsable: no abre actividades.
 */
@Composable
private fun TarjetaBloqueClase(
    bloque: BloqueClaseCalendario,
    alto: Dp,
    modifier: Modifier = Modifier,
    detallada: Boolean = false
) {
    val fondo = PlannerTheme.estado.bloqueClase.color.copy(alpha = ALFA_FONDO_ESTADO)
    val texto = MaterialTheme.colorScheme.onSurface
    Box(
        modifier = modifier
            .clip(MaterialTheme.shapes.extraSmall)
            .background(fondo)
            .padding(
                horizontal = if (detallada) 8.dp else 4.dp,
                vertical = 3.dp
            )
    ) {
        Column {
            Text(
                text = bloque.bloque.titulo,
                style = if (detallada) {
                    MaterialTheme.typography.labelMedium
                } else {
                    MaterialTheme.typography.labelSmall
                },
                color = texto,
                maxLines = if (detallada) {
                    if (alto >= 60.dp) 2 else 1
                } else {
                    if (alto >= 40.dp) 2 else 1
                },
                overflow = TextOverflow.Ellipsis
            )
            if (detallada) {
                Text(
                    text = textoHorarioBloque(bloque),
                    style = MaterialTheme.typography.labelSmall,
                    color = texto.copy(alpha = 0.85f),
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
            }
        }
    }
}

// -------------------------------------------------------------- Vista mensual

@Composable
private fun VistaMes(
    state: CalendarioUiState,
    onAbrirDia: (LocalDate) -> Unit
) {
    val mes = state.mes
    val resumenes = remember(
        state.actividadesEnRango,
        state.sesionesEnRango,
        state.bloquesClaseEnRango,
        state.hoy
    ) {
        construirResumenesMes(
            actividades = state.actividadesEnRango,
            sesiones = state.sesionesEnRango,
            hoy = state.hoy,
            bloquesClase = state.bloquesClaseEnRango
        )
    }
    Column(modifier = Modifier.fillMaxSize()) {
        FilaEncabezadoMes()
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .weight(1f)
                .verticalScroll(rememberScrollState())
        ) {
            mes.semanas.forEach { semana ->
                Row(
                    modifier = Modifier.fillMaxWidth().height(ALTO_CELDA_MES)
                ) {
                    semana.forEach { dia ->
                        CeldaDiaMes(
                            modifier = Modifier.weight(1f).fillMaxHeight(),
                            dia = dia,
                            esDelMes = mes.contiene(dia),
                            esHoy = dia == state.hoy,
                            esReferencia = dia == state.fechaReferencia,
                            resumen = resumenes[dia] ?: ResumenDiaMes(emptyList(), 0),
                            onAbrirDia = onAbrirDia
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun FilaEncabezadoMes() {
    Row(modifier = Modifier.fillMaxWidth().padding(vertical = 4.dp)) {
        NOMBRES_DIA.forEach { nombre ->
            Text(
                text = nombre,
                style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                textAlign = TextAlign.Center,
                modifier = Modifier.weight(1f)
            )
        }
    }
}

@Composable
private fun CeldaDiaMes(
    modifier: Modifier,
    dia: LocalDate,
    esDelMes: Boolean,
    esHoy: Boolean,
    esReferencia: Boolean,
    resumen: ResumenDiaMes,
    onAbrirDia: (LocalDate) -> Unit
) {
    val fondoDia = when {
        esHoy -> MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.25f)
        esReferencia -> MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.5f)
        else -> Color.Transparent
    }
    Column(
        modifier = modifier
            .border(
                width = 0.5.dp,
                color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.6f)
            )
            .background(fondoDia)
            .clickable { onAbrirDia(dia) }
            .padding(2.dp),
        verticalArrangement = Arrangement.spacedBy(1.dp)
    ) {
        Surface(
            shape = CircleShape,
            color = if (esHoy) MaterialTheme.colorScheme.primary else Color.Transparent,
            contentColor = when {
                esHoy -> MaterialTheme.colorScheme.onPrimary
                esDelMes -> MaterialTheme.colorScheme.onSurface
                else -> MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.5f)
            },
            border = if (esReferencia && !esHoy) {
                BorderStroke(1.dp, MaterialTheme.colorScheme.primary)
            } else {
                null
            },
            modifier = Modifier.align(Alignment.Start)
        ) {
            Text(
                text = dia.dayOfMonth.toString(),
                style = MaterialTheme.typography.labelMedium,
                modifier = Modifier.padding(horizontal = 4.dp, vertical = 1.dp)
            )
        }
        resumen.itemsVisibles.forEach { item ->
            ItemMesTexto(item = item, tenue = !esDelMes)
        }
        if (resumen.restantes > 0) {
            Text(
                text = "+${resumen.restantes} más",
                style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant.copy(
                    alpha = if (esDelMes) 1f else 0.6f
                ),
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
        }
    }
}

@Composable
private fun ItemMesTexto(item: ItemDiaMes, tenue: Boolean) {
    val esActividad = item.tipo == TipoItemDiaMes.ACTIVIDAD
    val esBloqueClase = item.tipo == TipoItemDiaMes.BLOQUE_CLASE
    val fondoBase = when {
        esActividad && item.completada -> MaterialTheme.colorScheme.surfaceVariant
        esActividad && item.vencida -> PlannerTheme.estado.vencida.color.copy(alpha = ALFA_FONDO_ESTADO)
        esActividad -> MaterialTheme.colorScheme.secondaryContainer
        esBloqueClase -> PlannerTheme.estado.bloqueClase.color.copy(alpha = ALFA_FONDO_ESTADO)
        else -> PlannerTheme.estado.enMarcha.color.copy(alpha = ALFA_FONDO_ESTADO)
    }
    val textoBase = when {
        esActividad && item.completada -> MaterialTheme.colorScheme.onSurfaceVariant
        esActividad && item.vencida -> MaterialTheme.colorScheme.onSurface
        esActividad -> MaterialTheme.colorScheme.onSecondaryContainer
        else -> MaterialTheme.colorScheme.onSurface
    }
    val alfa = (if (item.completada) ALFA_COMPLETADO else 1f) * (if (tenue) 0.55f else 1f)
    Text(
        text = item.texto,
        style = MaterialTheme.typography.labelSmall,
        color = textoBase.copy(alpha = textoBase.alpha * alfa),
        maxLines = 1,
        overflow = TextOverflow.Ellipsis,
        textDecoration = if (item.completada) TextDecoration.LineThrough else null,
        modifier = Modifier
            .fillMaxWidth()
            .clip(MaterialTheme.shapes.extraSmall)
            .background(fondoBase.copy(alpha = fondoBase.alpha * alfa))
            .padding(horizontal = 4.dp, vertical = 2.dp)
    )
}

// ------------------------------------------------------- Franjas compartidas

@Composable
private fun FranjaVencidas(
    actividades: List<ActividadConCurso>,
    hoy: LocalDate,
    onAbrirActividad: (Long) -> Unit
) {
    Column(
        modifier = Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 6.dp),
        verticalArrangement = Arrangement.spacedBy(8.dp)
    ) {
        Text(
            text = "Actividades vencidas (${actividades.size})",
            style = MaterialTheme.typography.labelLarge,
            color = MaterialTheme.colorScheme.onSurface
        )
        Row(
            modifier = Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()),
            horizontalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            actividades.forEach { item ->
                val actividad = item.actividad
                val vencida = actividad.estaVencida(hoy)
                val completada = actividad.estado == EstadoActividad.COMPLETADA
                TarjetaPlanner(
                    onClick = { onAbrirActividad(actividad.id) },
                    modifier = Modifier
                        .width(200.dp)
                        .alpha(if (completada) ALFA_COMPLETADO else 1f)
                ) {
                    Column(
                        modifier = Modifier.padding(horizontal = 14.dp, vertical = 12.dp),
                        verticalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        Text(
                            text = actividad.nombre,
                            style = MaterialTheme.typography.titleSmall,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                            textDecoration = if (completada) TextDecoration.LineThrough else null
                        )
                        if (vencida) {
                            EstadoBadgeVencida()
                        }
                        Text(
                            text = if (vencida) {
                                "Venció: ${
                                    formatearFechaLimite(
                                        actividad.fechaLimite,
                                        actividad.horaLimite
                                    )
                                }"
                            } else {
                                "Límite: ${
                                    formatearFechaLimite(
                                        actividad.fechaLimite,
                                        actividad.horaLimite
                                    )
                                }"
                            },
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun SeccionSinProgramar(
    sesiones: List<SesionCalendario>,
    onAbrirActividad: (Long) -> Unit
) {
    Column(
        modifier = Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 8.dp),
        verticalArrangement = Arrangement.spacedBy(8.dp)
    ) {
        Text(
            text = "Sin programar (${sesiones.size})",
            style = MaterialTheme.typography.labelLarge
        )
        Row(
            modifier = Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()),
            horizontalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            sesiones.forEach { item ->
                TarjetaPlanner(
                    onClick = { onAbrirActividad(item.actividadIdPadre) },
                    modifier = Modifier.width(200.dp)
                ) {
                    Column(
                        modifier = Modifier.padding(horizontal = 14.dp, vertical = 12.dp),
                        verticalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        Text(
                            text = item.titulo,
                            style = MaterialTheme.typography.titleSmall,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                        if (item.nombreSubtarea != null) {
                            Text(
                                text = item.nombreActividad,
                                style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                        }
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            EstadoBadge(item.sesion.estado)
                            Text(
                                text = item.sesion.duracionPlanificadaMinutos?.comoMinutos()
                                    ?: "sin duración",
                                style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                        }
                    }
                }
            }
        }
    }
}
