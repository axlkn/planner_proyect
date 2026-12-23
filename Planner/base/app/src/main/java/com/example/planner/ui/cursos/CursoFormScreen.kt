package com.example.planner.ui.cursos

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
import com.example.planner.ui.components.CampoDesplegable
import com.example.planner.ui.components.MensajeNoEncontrado
import com.example.planner.ui.components.TarjetaPlanner
import com.example.planner.ui.plannerViewModel
import com.example.planner.viewmodel.CursoFormViewModel

/**
 * Formulario de creación/edición de curso.
 *
 * @param cursoId null para crear.
 * @param cicloIdInicial ciclo preseleccionado cuando se crea desde la pantalla
 * de un ciclo concreto. El usuario puede cambiarlo en el desplegable.
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun CursoFormScreen(
    cursoId: Long?,
    cicloIdInicial: Long?,
    onVolver: () -> Unit,
    viewModel: CursoFormViewModel = plannerViewModel(
        key = "curso-form-${cursoId ?: "nuevo"}-${cicloIdInicial ?: "sin-ciclo"}"
    ) {
        CursoFormViewModel(it, cursoId, cicloIdInicial)
    }
) {
    val state by viewModel.uiState.collectAsStateWithLifecycle()

    LaunchedEffect(state.guardado) {
        if (state.guardado) onVolver()
    }

    Scaffold(
        topBar = {
            PlannerTopAppBar(
                title = { Text(if (state.esEdicion) "Editar curso" else "Nuevo curso") },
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
                    texto = "No se encontró el curso solicitado.",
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
                                label = { Text("Nombre del curso") },
                                placeholder = { Text("Ej.: Cálculo I") },
                                singleLine = true,
                                isError = state.errores.nombre != null,
                                supportingText = state.errores.nombre?.let { error -> { Text(error) } },
                                modifier = Modifier.fillMaxWidth()
                            )
                            CampoDesplegable(
                                etiqueta = "Ciclo académico",
                                opciones = state.ciclosDisponibles.map { it.id to it.nombre },
                                seleccionada = state.cicloId,
                                onSeleccionar = viewModel::onCicloChange,
                                error = state.errores.cicloId,
                                textoAyuda = if (state.esEdicion) {
                                    "Si lo cambias de ciclo, sus actividades se conservan."
                                } else {
                                    null
                                }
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
                                        else -> "Crear curso"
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
