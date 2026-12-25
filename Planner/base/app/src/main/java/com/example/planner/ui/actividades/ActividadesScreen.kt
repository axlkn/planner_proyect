package com.example.planner.ui.actividades

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.Add
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExtendedFloatingActionButton
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import com.example.planner.ui.navigation.PlannerTopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextDecoration
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.example.planner.data.model.ActividadConCurso
import com.example.planner.data.model.EstadoActividad
import com.example.planner.data.model.estaVencida
import com.example.planner.ui.components.BarraProgreso
import com.example.planner.ui.components.ConfirmarEliminacionDialog
import com.example.planner.ui.components.EstadoBadge
import com.example.planner.ui.components.EstadoBadgeVencida
import com.example.planner.ui.components.EtiquetaPrioridad
import com.example.planner.ui.components.TarjetaPlanner
import com.example.planner.ui.components.comoHoras
import com.example.planner.ui.components.etiqueta
import com.example.planner.ui.components.formatearFechaLimite
import com.example.planner.ui.components.mensajeEliminacionActividad
import com.example.planner.ui.navigation.BarraNavegacion
import com.example.planner.ui.navigation.Seccion
import com.example.planner.ui.plannerViewModel
import com.example.planner.viewmodel.ActividadesViewModel

/**
 * Lista de actividades.
 *
 * Dos modos con el mismo composable:
 * - [cursoIdFiltro] == null: todas las actividades (pestaña "Actividades").
 * - [cursoIdFiltro] != null: solo las de ese curso; se llega desde la pantalla
 *   de cursos y se muestra una franja con "Ver todas" y flecha para volver.
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun ActividadesScreen(
    cursoIdFiltro: Long?,
    onNuevaActividad: () -> Unit,
    onAbrirDetalle: (Long) -> Unit,
    onEditarActividad: (Long) -> Unit,
    onVerTodas: () -> Unit,
    onVolver: () -> Unit,
    onIrACiclos: () -> Unit,
    onIrACalendario: () -> Unit,
    onIrAActividades: () -> Unit,
    onIrADisponibilidad: () -> Unit,
    viewModel: ActividadesViewModel = plannerViewModel(key = "actividades-${cursoIdFiltro ?: "todas"}") {
        ActividadesViewModel(it, cursoIdFiltro)
    }
) {
    val state by viewModel.uiState.collectAsStateWithLifecycle()
    val snackbarHostState = remember { SnackbarHostState() }

    LaunchedEffect(state.mensajeError) {
        val mensaje = state.mensajeError ?: return@LaunchedEffect
        snackbarHostState.showSnackbar(mensaje)
        viewModel.consumirMensajeError()
    }

    Scaffold(
        topBar = {
            PlannerTopAppBar(
                title = { Text(if (cursoIdFiltro == null) "Actividades" else "Actividades del curso") },
                navigationIcon = {
                    if (cursoIdFiltro != null) {
                        IconButton(onClick = onVolver) {
                            Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = "Volver")
                        }
                    }
                }
            )
        },
        bottomBar = {
            BarraNavegacion(
                seccionActual = Seccion.ACTIVIDADES,
                onIrACiclos = onIrACiclos,
                onIrACalendario = onIrACalendario,
                onIrAActividades = onIrAActividades,
                onIrADisponibilidad = onIrADisponibilidad
            )
        },
        floatingActionButton = {
            ExtendedFloatingActionButton(
                onClick = onNuevaActividad,
                icon = { Icon(Icons.Filled.Add, contentDescription = null) },
                text = { Text("Nueva actividad") }
            )
        },
        snackbarHost = { SnackbarHost(snackbarHostState) }
    ) { innerPadding ->
        Column(modifier = Modifier.fillMaxSize().padding(innerPadding)) {
            if (cursoIdFiltro != null) {
                Surface(
                    color = MaterialTheme.colorScheme.secondaryContainer,
                    contentColor = MaterialTheme.colorScheme.onSecondaryContainer,
                    shape = MaterialTheme.shapes.medium,
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(start = 20.dp, end = 20.dp, top = 12.dp)
                ) {
                    Row(
                        modifier = Modifier.padding(start = 16.dp, end = 8.dp, top = 6.dp, bottom = 6.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text(
                            text = "Mostrando actividades de: ${state.nombreCursoFiltro ?: "…"}",
                            style = MaterialTheme.typography.bodyMedium,
                            modifier = Modifier.weight(1f)
                        )
                        TextButton(onClick = onVerTodas) { Text("Ver todas") }
                    }
                }
            }
            Box(modifier = Modifier.fillMaxSize()) {
                when {
                    state.cargando -> CircularProgressIndicator(modifier = Modifier.align(Alignment.Center))

                    state.actividades.isEmpty() -> Text(
                        text = if (cursoIdFiltro == null) {
                            "Aún no hay actividades.\nCrea la primera con «Nueva actividad»."
                        } else {
                            "Este curso aún no tiene actividades.\nCrea una con «Nueva actividad»."
                        },
                        style = MaterialTheme.typography.bodyLarge,
                        textAlign = TextAlign.Center,
                        modifier = Modifier.align(Alignment.Center).padding(28.dp)
                    )

                    else -> LazyColumn(
                        modifier = Modifier.fillMaxSize(),
                        contentPadding = PaddingValues(start = 20.dp, end = 20.dp, top = 16.dp, bottom = 104.dp),
                        verticalArrangement = Arrangement.spacedBy(16.dp)
                    ) {
                        items(items = state.actividades, key = { it.actividad.id }) { registro ->
                            ActividadCard(
                                registro = registro,
                                onAbrirDetalle = { onAbrirDetalle(registro.actividad.id) },
                                onEditar = { onEditarActividad(registro.actividad.id) },
                                onEliminar = { viewModel.pedirEliminacion(registro) }
                            )
                        }
                    }
                }
            }
        }
    }

    state.resumenAEliminar?.let { resumen ->
        ConfirmarEliminacionDialog(
            titulo = "Eliminar actividad",
            mensaje = mensajeEliminacionActividad(resumen),
            eliminando = state.eliminando,
            onConfirmar = viewModel::confirmarEliminacion,
            onCancelar = viewModel::cancelarEliminacion
        )
    }
}

@Composable
private fun ActividadCard(
    registro: ActividadConCurso,
    onAbrirDetalle: () -> Unit,
    onEditar: () -> Unit,
    onEliminar: () -> Unit
) {
    val actividad = registro.actividad
    // "Vencida" se CALCULA aquí (fecha límite pasada y estado != COMPLETADA);
    // no viene de ninguna columna de la base de datos.
    val vencida = actividad.estaVencida()
    val completada = actividad.estado == EstadoActividad.COMPLETADA

    TarjetaPlanner(onClick = onAbrirDetalle, modifier = Modifier.fillMaxWidth()) {
        Column(
            modifier = Modifier
                .padding(start = 20.dp, end = 20.dp, top = 18.dp, bottom = 10.dp)
                .alpha(if (completada) 0.55f else 1f),
            verticalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            Row(modifier = Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                Text(
                    text = actividad.nombre,
                    style = MaterialTheme.typography.titleMedium,
                    textDecoration = if (completada) TextDecoration.LineThrough else null,
                    modifier = Modifier.weight(1f)
                )
                if (vencida) {
                    EstadoBadgeVencida()
                }
            }
            Row(
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                EstadoBadge(actividad.estado)
                EtiquetaPrioridad(actividad.prioridad)
            }
            Text(
                text = "${actividad.tipo.etiqueta()} · " +
                    (registro.nombreCurso?.let { "Curso: $it" } ?: "Independiente"),
                style = MaterialTheme.typography.bodyMedium
            )
            BarraProgreso(
                progreso = actividad.progreso,
                modifier = Modifier.fillMaxWidth()
            )
            Text(
                text = "Fecha límite: ${
                    formatearFechaLimite(actividad.fechaLimite, actividad.horaLimite)
                        ?: "sin fecha límite"
                }",
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
            actividad.esfuerzoEstimado?.let { esfuerzo ->
                Text(
                    text = "Esfuerzo estimado: ${esfuerzo.comoHoras()}",
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
            actividad.descripcion?.let { descripcion ->
                Text(
                    text = descripcion,
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis
                )
            }
            Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.End) {
                TextButton(onClick = onEditar) { Text("Editar") }
                TextButton(
                    onClick = onEliminar,
                    colors = ButtonDefaults.textButtonColors(contentColor = MaterialTheme.colorScheme.error)
                ) { Text("Eliminar") }
            }
        }
    }
}
