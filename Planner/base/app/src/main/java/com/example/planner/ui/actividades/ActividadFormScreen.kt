package com.example.planner.ui.actividades

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.text.KeyboardOptions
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
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.example.planner.data.model.PrioridadActividad
import com.example.planner.data.model.TipoActividad
import com.example.planner.ui.components.BarraProgreso
import com.example.planner.ui.components.CampoDesplegable
import com.example.planner.ui.components.MensajeNoEncontrado
import com.example.planner.ui.components.SelectorFecha
import com.example.planner.ui.components.SelectorHora
import com.example.planner.ui.components.SelectorEstadoActividad
import com.example.planner.ui.components.TarjetaPlanner
import com.example.planner.ui.components.etiqueta
import com.example.planner.ui.plannerViewModel
import com.example.planner.viewmodel.ActividadFormViewModel

/**
 * Formulario de creación/edición de actividad.
 *
 * @param actividadId null para crear; id existente para editar.
 * @param cursoIdInicial curso preseleccionado al crear desde la pantalla de un
 * curso. Si es null, la actividad nace como independiente (el usuario puede
 * elegir cualquier curso en el desplegable).
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun ActividadFormScreen(
    actividadId: Long?,
    cursoIdInicial: Long?,
    onVolver: () -> Unit,
    viewModel: ActividadFormViewModel = plannerViewModel(
        key = "actividad-form-${actividadId ?: "nueva"}-${cursoIdInicial ?: "sin-curso"}"
    ) {
        ActividadFormViewModel(it, actividadId, cursoIdInicial)
    }
) {
    val state by viewModel.uiState.collectAsStateWithLifecycle()

    LaunchedEffect(state.guardado) {
        if (state.guardado) onVolver()
    }

    // Opciones para los desplegables. Se recalculan en cada composición, pero
    // son listas pequeñas (3-4 enums, o los cursos existentes).
    val opcionesCurso: List<Pair<Long?, String>> =
        listOf<Pair<Long?, String>>(null to "Sin curso (actividad independiente)") +
            state.cursosDisponibles.map { it.curso.id to "${it.nombreCiclo} — ${it.curso.nombre}" }

    Scaffold(
        topBar = {
            PlannerTopAppBar(
                title = { Text(if (state.esEdicion) "Editar actividad" else "Nueva actividad") },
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
                    texto = "No se encontró la actividad solicitada.",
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
                                label = { Text("Nombre") },
                                placeholder = { Text("Ej.: Informe de laboratorio 3") },
                                singleLine = true,
                                isError = state.errores.nombre != null,
                                supportingText = state.errores.nombre?.let { error -> { Text(error) } },
                                modifier = Modifier.fillMaxWidth()
                            )
                            OutlinedTextField(
                                value = state.descripcion,
                                onValueChange = viewModel::onDescripcionChange,
                                label = { Text("Descripción (opcional)") },
                                minLines = 3,
                                modifier = Modifier.fillMaxWidth()
                            )
                            CampoDesplegable(
                                etiqueta = "Tipo",
                                opciones = TipoActividad.entries.map { it to it.etiqueta() },
                                seleccionada = state.tipo,
                                onSeleccionar = viewModel::onTipoChange
                            )
                            CampoDesplegable(
                                etiqueta = "Curso (opcional)",
                                opciones = opcionesCurso,
                                seleccionada = state.cursoId,
                                onSeleccionar = viewModel::onCursoChange,
                                textoAyuda = "Elige «Sin curso» para una actividad independiente."
                            )
                            SelectorFecha(
                                etiqueta = "Fecha límite (opcional)",
                                fecha = state.fechaLimite,
                                onFechaSeleccionada = viewModel::onFechaLimiteChange,
                                onLimpiar = viewModel::onLimpiarFechaLimite
                            )
                            SelectorHora(
                                etiqueta = "Hora límite (opcional)",
                                hora = state.horaLimite,
                                onHoraSeleccionada = viewModel::onHoraLimiteChange,
                                onLimpiar = viewModel::onLimpiarHoraLimite,
                                habilitado = state.fechaLimite != null,
                                error = state.errores.horaLimite
                            )
                            CampoDesplegable(
                                etiqueta = "Prioridad (manual)",
                                opciones = PrioridadActividad.entries.map { it to it.etiqueta() },
                                seleccionada = state.prioridad,
                                onSeleccionar = viewModel::onPrioridadChange,
                                error = state.errores.prioridad,
                                textoAyuda = "La prioridad no se asigna sola: elígela tú."
                            )
                            OutlinedTextField(
                                value = state.esfuerzoEstimado,
                                onValueChange = viewModel::onEsfuerzoChange,
                                label = { Text("Esfuerzo estimado en horas (opcional)") },
                                placeholder = { Text("Ej.: 2 o 1,5") },
                                singleLine = true,
                                keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                                isError = state.errores.esfuerzoEstimado != null,
                                supportingText = state.errores.esfuerzoEstimado?.let { error -> { Text(error) } },
                                modifier = Modifier.fillMaxWidth()
                            )
                            if (state.tieneUnidades) {
                                Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                                    Text(
                                        text = "Progreso calculado automáticamente",
                                        style = MaterialTheme.typography.labelMedium,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant
                                    )
                                    BarraProgreso(
                                        progreso = state.progreso.toIntOrNull() ?: 0,
                                        modifier = Modifier.fillMaxWidth()
                                    )
                                }
                            } else {
                                OutlinedTextField(
                                    value = state.progreso,
                                    onValueChange = viewModel::onProgresoChange,
                                    label = { Text("Progreso manual (%)") },
                                    placeholder = { Text("0 a 100") },
                                    singleLine = true,
                                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                                    isError = state.errores.progreso != null,
                                    supportingText = {
                                        Text(
                                            state.errores.progreso
                                                ?: "Editable manualmente mientras la actividad no tenga subtareas ni sesiones directas."
                                        )
                                    },
                                    modifier = Modifier.fillMaxWidth()
                                )
                            }
                            SelectorEstadoActividad(
                                seleccionado = state.estado,
                                onSeleccionar = viewModel::onEstadoChange,
                                etiqueta = "Estado (manual)",
                                textoAyuda = "El estado solo cambia cuando tú lo eliges."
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
                                        else -> "Crear actividad"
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
