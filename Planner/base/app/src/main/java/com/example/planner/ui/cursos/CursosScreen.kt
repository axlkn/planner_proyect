package com.example.planner.ui.cursos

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
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import com.example.planner.ui.navigation.PlannerTopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.example.planner.data.model.Curso
import com.example.planner.ui.components.ConfirmarEliminacionDialog
import com.example.planner.ui.components.MensajeNoEncontrado
import com.example.planner.ui.components.TarjetaPlanner
import com.example.planner.ui.components.comoFecha
import com.example.planner.ui.components.mensajeEliminacionCurso
import com.example.planner.ui.plannerViewModel
import com.example.planner.viewmodel.CursosViewModel

/**
 * Lista de cursos de un ciclo. Pantalla secundaria (sin barra de pestañas):
 * se llega desde una tarjeta de ciclo y se vuelve con la flecha superior.
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun CursosScreen(
    cicloId: Long,
    onVolver: () -> Unit,
    onNuevoCurso: () -> Unit,
    onEditarCurso: (Long) -> Unit,
    onVerActividades: (Long) -> Unit,
    onVerHorario: (Long) -> Unit,
    viewModel: CursosViewModel = plannerViewModel(key = "cursos-$cicloId") {
        CursosViewModel(it, cicloId)
    }
) {
    val state by viewModel.uiState.collectAsStateWithLifecycle()
    val ciclo = state.ciclo
    val snackbarHostState = remember { SnackbarHostState() }

    LaunchedEffect(state.mensajeError) {
        val mensaje = state.mensajeError ?: return@LaunchedEffect
        snackbarHostState.showSnackbar(mensaje)
        viewModel.consumirMensajeError()
    }

    Scaffold(
        topBar = {
            PlannerTopAppBar(
                title = { Text("Cursos") },
                navigationIcon = {
                    IconButton(onClick = onVolver) {
                        Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = "Volver")
                    }
                }
            )
        },
        floatingActionButton = {
            if (!state.cargando && ciclo != null) {
                ExtendedFloatingActionButton(
                    onClick = onNuevoCurso,
                    icon = { Icon(Icons.Filled.Add, contentDescription = null) },
                    text = { Text("Nuevo curso") }
                )
            }
        },
        snackbarHost = { SnackbarHost(snackbarHostState) }
    ) { innerPadding ->
        Box(modifier = Modifier.fillMaxSize().padding(innerPadding)) {
            when {
                state.cargando -> CircularProgressIndicator(modifier = Modifier.align(Alignment.Center))

                ciclo == null -> MensajeNoEncontrado(
                    texto = "No se encontró el ciclo solicitado.",
                    onVolver = onVolver,
                    modifier = Modifier.align(Alignment.Center)
                )

                else -> LazyColumn(
                    modifier = Modifier.fillMaxSize(),
                    contentPadding = PaddingValues(start = 20.dp, end = 20.dp, top = 16.dp, bottom = 104.dp),
                    verticalArrangement = Arrangement.spacedBy(16.dp)
                ) {
                    item(key = "encabezado") {
                        Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                            Text(
                                text = ciclo.nombre,
                                style = MaterialTheme.typography.titleLarge
                            )
                            Text(
                                text = "${ciclo.fechaInicio.comoFecha()} — ${ciclo.fechaFin.comoFecha()}",
                                style = MaterialTheme.typography.bodyMedium,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                    }
                    if (state.cursos.isEmpty()) {
                        item(key = "vacio") {
                            Text(
                                text = "Este ciclo aún no tiene cursos.\nCrea el primero con «Nuevo curso».",
                                style = MaterialTheme.typography.bodyLarge,
                                textAlign = TextAlign.Center,
                                modifier = Modifier.fillMaxWidth().padding(top = 48.dp, start = 12.dp, end = 12.dp)
                            )
                        }
                    } else {
                        items(items = state.cursos, key = { it.id }) { curso ->
                            CursoCard(
                                curso = curso,
                                onVerActividades = { onVerActividades(curso.id) },
                                onVerHorario = { onVerHorario(curso.id) },
                                onEditar = { onEditarCurso(curso.id) },
                                onEliminar = { viewModel.pedirEliminacion(curso) }
                            )
                        }
                    }
                }
            }
        }
    }

    state.eliminacionPendiente?.let { resumen ->
        ConfirmarEliminacionDialog(
            titulo = "Eliminar curso",
            mensaje = mensajeEliminacionCurso(resumen),
            eliminando = state.eliminando,
            onConfirmar = viewModel::confirmarEliminacion,
            onCancelar = viewModel::cancelarEliminacion
        )
    }
}

@Composable
private fun CursoCard(
    curso: Curso,
    onVerActividades: () -> Unit,
    onVerHorario: () -> Unit,
    onEditar: () -> Unit,
    onEliminar: () -> Unit
) {
    TarjetaPlanner(onClick = onVerActividades, modifier = Modifier.fillMaxWidth()) {
        Column(
            modifier = Modifier.padding(start = 20.dp, end = 20.dp, top = 18.dp, bottom = 10.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            Text(
                text = curso.nombre,
                style = MaterialTheme.typography.titleMedium
            )
            Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.End) {
                TextButton(onClick = onVerActividades) { Text("Actividades") }
                TextButton(onClick = onVerHorario) { Text("Horario") }
                TextButton(onClick = onEditar) { Text("Editar") }
                TextButton(
                    onClick = onEliminar,
                    colors = ButtonDefaults.textButtonColors(contentColor = MaterialTheme.colorScheme.error)
                ) { Text("Eliminar") }
            }
        }
    }
}
