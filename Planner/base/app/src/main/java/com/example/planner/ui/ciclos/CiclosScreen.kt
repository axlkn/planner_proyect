package com.example.planner.ui.ciclos

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExtendedFloatingActionButton
import androidx.compose.material3.Icon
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
import com.example.planner.data.model.CicloAcademico
import com.example.planner.ui.components.ConfirmarEliminacionDialog
import com.example.planner.ui.components.TarjetaPlanner
import com.example.planner.ui.components.comoFecha
import com.example.planner.ui.components.mensajeEliminacionCiclo
import com.example.planner.ui.navigation.BarraNavegacion
import com.example.planner.ui.navigation.Seccion
import com.example.planner.ui.plannerViewModel
import com.example.planner.viewmodel.CiclosViewModel

/**
 * Pantalla de lista de ciclos académicos (pantalla inicial).
 *
 * Es "stateful" solo en el sentido de que obtiene su ViewModel; el dibujo se
 * organiza alrededor de [CiclosUiState]:
 * - cargando -> spinner
 * - lista vacía -> mensaje de estado vacío
 * - con datos -> LazyColumn de tarjetas
 * - eliminacionPendiente != null -> diálogo de confirmación con el resumen
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun CiclosScreen(
    onNuevoCiclo: () -> Unit,
    onEditarCiclo: (Long) -> Unit,
    onVerCursos: (Long) -> Unit,
    onIrACiclos: () -> Unit,
    onIrACalendario: () -> Unit,
    onIrAActividades: () -> Unit,
    onIrADisponibilidad: () -> Unit,
    viewModel: CiclosViewModel = plannerViewModel { CiclosViewModel(it) }
) {
    val state by viewModel.uiState.collectAsStateWithLifecycle()
    val snackbarHostState = remember { SnackbarHostState() }

    LaunchedEffect(state.mensajeError) {
        val mensaje = state.mensajeError ?: return@LaunchedEffect
        snackbarHostState.showSnackbar(mensaje)
        viewModel.consumirMensajeError()
    }

    Scaffold(
        topBar = { PlannerTopAppBar(title = { Text("Ciclos académicos") }) },
        bottomBar = {
            BarraNavegacion(
                seccionActual = Seccion.CICLOS,
                onIrACiclos = onIrACiclos,
                onIrACalendario = onIrACalendario,
                onIrAActividades = onIrAActividades,
                onIrADisponibilidad = onIrADisponibilidad
            )
        },
        floatingActionButton = {
            ExtendedFloatingActionButton(
                onClick = onNuevoCiclo,
                icon = { Icon(Icons.Filled.Add, contentDescription = null) },
                text = { Text("Nuevo ciclo") }
            )
        },
        snackbarHost = { SnackbarHost(snackbarHostState) }
    ) { innerPadding ->
        Box(modifier = Modifier.fillMaxSize().padding(innerPadding)) {
            when {
                state.cargando -> CircularProgressIndicator(modifier = Modifier.align(Alignment.Center))

                state.ciclos.isEmpty() -> Text(
                    text = "Aún no hay ciclos académicos.\nCrea el primero con «Nuevo ciclo».",
                    style = MaterialTheme.typography.bodyLarge,
                    textAlign = TextAlign.Center,
                    modifier = Modifier.align(Alignment.Center).padding(28.dp)
                )

                else -> LazyColumn(
                    modifier = Modifier.fillMaxSize(),
                    // bottom = 104.dp deja espacio para que el FAB no tape la última tarjeta.
                    contentPadding = PaddingValues(start = 20.dp, end = 20.dp, top = 16.dp, bottom = 104.dp),
                    verticalArrangement = Arrangement.spacedBy(16.dp)
                ) {
                    items(items = state.ciclos, key = { it.id }) { ciclo ->
                        CicloCard(
                            ciclo = ciclo,
                            onVerCursos = { onVerCursos(ciclo.id) },
                            onEditar = { onEditarCiclo(ciclo.id) },
                            onEliminar = { viewModel.pedirEliminacion(ciclo) }
                        )
                    }
                }
            }
        }
    }

    // El diálogo solo existe si hay un resumen pendiente; confirmar llama al VM,
    // cancelar limpia el resumen sin tocar la base de datos.
    state.eliminacionPendiente?.let { resumen ->
        ConfirmarEliminacionDialog(
            titulo = "Eliminar ciclo",
            mensaje = mensajeEliminacionCiclo(resumen),
            eliminando = state.eliminando,
            onConfirmar = viewModel::confirmarEliminacion,
            onCancelar = viewModel::cancelarEliminacion
        )
    }
}

@Composable
private fun CicloCard(
    ciclo: CicloAcademico,
    onVerCursos: () -> Unit,
    onEditar: () -> Unit,
    onEliminar: () -> Unit
) {
    TarjetaPlanner(onClick = onVerCursos, modifier = Modifier.fillMaxWidth()) {
        Column(
            modifier = Modifier.padding(start = 20.dp, end = 20.dp, top = 18.dp, bottom = 10.dp),
            verticalArrangement = Arrangement.spacedBy(6.dp)
        ) {
            Text(
                text = ciclo.nombre,
                style = MaterialTheme.typography.titleMedium
            )
            Spacer(Modifier.height(2.dp))
            Text(
                text = "Inicio: ${ciclo.fechaInicio.comoFecha()}",
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
            Text(
                text = "Fin: ${ciclo.fechaFin.comoFecha()}",
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
            Spacer(Modifier.height(2.dp))
            Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.End) {
                TextButton(onClick = onVerCursos) { Text("Ver cursos") }
                TextButton(onClick = onEditar) { Text("Editar") }
                TextButton(
                    onClick = onEliminar,
                    colors = ButtonDefaults.textButtonColors(contentColor = MaterialTheme.colorScheme.error)
                ) { Text("Eliminar") }
            }
        }
    }
}
