package com.example.planner.ui.ciclos

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Button
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import com.example.planner.ui.navigation.PlannerTopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.example.planner.ui.components.MensajeNoEncontrado
import com.example.planner.ui.components.SelectorFecha
import com.example.planner.ui.components.TarjetaPlanner
import com.example.planner.ui.plannerViewModel
import com.example.planner.viewmodel.CicloFormViewModel

/**
 * Formulario de creación/edición de ciclo. Un solo composable para ambos casos:
 * [cicloId] == null crea; con id, el ViewModel carga el ciclo y rellena el estado.
 *
 * La navegación de vuelta tras guardar se dispara con LaunchedEffect(state.guardado):
 * el estado "guardado" lo pone el ViewModel cuando la escritura en Room terminó.
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun CicloFormScreen(
    cicloId: Long?,
    onVolver: () -> Unit,
    viewModel: CicloFormViewModel = plannerViewModel(key = "ciclo-form-${cicloId ?: "nuevo"}") {
        CicloFormViewModel(it, cicloId)
    }
) {
    val state by viewModel.uiState.collectAsStateWithLifecycle()

    LaunchedEffect(state.guardado) {
        if (state.guardado) onVolver()
    }

    Scaffold(
        topBar = {
            PlannerTopAppBar(
                title = { Text(if (state.esEdicion) "Editar ciclo" else "Nuevo ciclo") },
                navigationIcon = {
                    IconButton(onClick = onVolver, enabled = !state.guardando) {
                        Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = "Volver")
                    }
                }
            )
        }
    ) { innerPadding ->
        Box(modifier = Modifier.fillMaxSize().padding(innerPadding)) {
            when {
                state.cargando -> CircularProgressIndicator(modifier = Modifier.align(Alignment.Center))

                state.noEncontrado -> MensajeNoEncontrado(
                    texto = "No se encontró el ciclo solicitado.",
                    onVolver = onVolver,
                    modifier = Modifier.align(Alignment.Center)
                )

                else -> Column(
                    modifier = Modifier
                        .fillMaxSize()
                        .verticalScroll(rememberScrollState())
                        .padding(20.dp)
                ) {
                    TarjetaPlanner(modifier = Modifier.fillMaxWidth()) {
                        Column(
                            modifier = Modifier.padding(20.dp),
                            verticalArrangement = Arrangement.spacedBy(16.dp)
                        ) {
                            OutlinedTextField(
                                value = state.nombre,
                                onValueChange = viewModel::onNombreChange,
                                label = { Text("Nombre del ciclo") },
                                placeholder = { Text("Ej.: 2026-I") },
                                singleLine = true,
                                isError = state.errores.nombre != null,
                                supportingText = state.errores.nombre?.let { error -> { Text(error) } },
                                modifier = Modifier.fillMaxWidth()
                            )
                            SelectorFecha(
                                etiqueta = "Fecha de inicio",
                                fecha = state.fechaInicio,
                                onFechaSeleccionada = viewModel::onFechaInicioChange,
                                error = state.errores.fechaInicio
                            )
                            SelectorFecha(
                                etiqueta = "Fecha de fin",
                                fecha = state.fechaFin,
                                onFechaSeleccionada = viewModel::onFechaFinChange,
                                error = state.errores.fechaFin
                            )
                            state.errores.general?.let { error ->
                                Text(
                                    text = error,
                                    color = MaterialTheme.colorScheme.error,
                                    style = MaterialTheme.typography.bodyMedium
                                )
                            }
                            Button(
                                onClick = viewModel::guardar,
                                enabled = !state.guardando,
                                modifier = Modifier.fillMaxWidth()
                            ) {
                                Text(
                                    when {
                                        state.guardando -> "Guardando…"
                                        state.esEdicion -> "Guardar cambios"
                                        else -> "Crear ciclo"
                                    }
                                )
                            }
                        }
                    }
                }
            }
        }
    }
}
