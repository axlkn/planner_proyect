package com.example.planner.ui.actividades

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Text
import com.example.planner.ui.navigation.PlannerTopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.example.planner.ui.components.DialogoAjustePesos
import com.example.planner.ui.components.DialogoConflictoHorario
import com.example.planner.ui.components.comoFechaHora
import com.example.planner.ui.plannerViewModel
import com.example.planner.viewmodel.SesionesViewModel
import java.time.LocalDateTime

/**
 * Formulario de creación de sesión abierto desde un hueco libre del calendario.
 *
 * Reutiliza exactamente el mismo [FormularioSesion] y [SesionesViewModel] que
 * el detalle de actividad, pero en modo "global" (`actividadId = null`): el
 * usuario elige la actividad y, opcionalmente, una de sus subtareas. La fecha
 * y la hora llegan precargadas con el día y la hora del hueco pulsado.
 *
 * Toda la validación (XOR actividad/subtarea, fecha-hora, duración y
 * superposición) sigue viviendo en [SesionesViewModel.validarFormulario] y en
 * `PlannerRepository.insertSesion`; esta pantalla no duplica ninguna regla.
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun SesionFormScreen(
    fechaHoraInicial: LocalDateTime?,
    onVolver: () -> Unit,
    viewModel: SesionesViewModel = plannerViewModel(key = "sesion-form-global") {
        SesionesViewModel(it, actividadId = null, fechaHoraInicial = fechaHoraInicial)
    }
) {
    val state by viewModel.uiState.collectAsStateWithLifecycle()
    val snackbarHostState = remember { SnackbarHostState() }

    // Al guardar, el ViewModel cierra el formulario y marca sesionGuardada.
    // Se vuelve atrás una sola vez para no apilar la pantalla en la pila.
    LaunchedEffect(state.sesionGuardada) {
        if (state.sesionGuardada) {
            viewModel.consumirSesionGuardada()
            onVolver()
        }
    }

    LaunchedEffect(state.mensajeError) {
        val mensaje = state.mensajeError ?: return@LaunchedEffect
        snackbarHostState.showSnackbar(mensaje)
        viewModel.consumirMensajeError()
    }

    Scaffold(
        topBar = {
            PlannerTopAppBar(
                title = { Text("Nueva sesión") },
                navigationIcon = {
                    IconButton(onClick = onVolver) {
                        Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = "Volver")
                    }
                }
            )
        },
        snackbarHost = { SnackbarHost(snackbarHostState) }
    ) { innerPadding ->
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(innerPadding)
                .verticalScroll(rememberScrollState())
                .padding(PaddingValues(20.dp)),
            verticalArrangement = Arrangement.spacedBy(16.dp)
        ) {
            if (!state.cargando && state.actividades.isEmpty()) {
                Text(
                    text = "Todavía no hay actividades. Crea una en la pestaña Actividades " +
                        "para poder asociarle una sesión.",
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.fillMaxWidth()
                )
            }
            if (state.formulario.visible) {
                val subtareasDeSeleccion = state.subtareas.filter {
                    it.actividadId == state.formulario.actividadSeleccionadaId
                }
                FormularioSesion(
                    form = state.formulario,
                    subtareas = subtareasDeSeleccion,
                    onSubtareaChange = viewModel::onSubtareaChange,
                    onFechaChange = viewModel::onFechaChange,
                    onHoraChange = viewModel::onHoraChange,
                    onLimpiarFechaHora = viewModel::onLimpiarFechaHora,
                    onDuracionChange = viewModel::onDuracionChange,
                    onGuardar = viewModel::guardarSesion,
                    onCancelar = onVolver,
                    mostrarActividad = true,
                    actividades = state.actividades,
                    onActividadChange = viewModel::onActividadChange,
                    onPesoChange = viewModel::onPesoChange
                )
            }
        }
    }

    state.dialogoPesos?.let { dialogo ->
        DialogoAjustePesos(
            estado = dialogo,
            onPesoChange = viewModel::onDialogoPesosPesoChange,
            onEquitativo = viewModel::onDialogoPesosEquitativo,
            onConfirmar = viewModel::confirmarDialogoPesos,
            onCancelar = viewModel::cancelarDialogoPesos
        )
    }

    state.conflictoBloques?.let { conflicto ->
        val fechaHora = conflicto.sesion.fechaHoraProgramada
        val cuando = fechaHora?.let { " para el ${it.comoFechaHora()}" }.orEmpty()
        DialogoConflictoHorario(
            titulo = "Coincide con una clase",
            mensaje = "La sesión$cuando coincide en horario con " +
                (if (conflicto.conflictos.size == 1) "un bloque de clase"
                else "${conflicto.conflictos.size} bloques de clase") +
                ". Puedes guardarla igualmente o cambiar el horario.",
            conflictos = conflicto.conflictos,
            guardando = state.formulario.guardando,
            onConfirmar = viewModel::confirmarGuardadoConBloques,
            onCancelar = viewModel::cancelarGuardadoConBloques
        )
    }
}
