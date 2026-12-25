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
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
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
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextDecoration
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.example.planner.data.model.Actividad
import com.example.planner.data.model.EstadoActividad
import com.example.planner.data.model.PrioridadActividad
import com.example.planner.data.model.Subtarea
import com.example.planner.data.model.estaVencida
import com.example.planner.ui.components.BarraProgreso
import com.example.planner.ui.components.CampoDesplegable
import com.example.planner.ui.components.ConfirmarEliminacionDialog
import com.example.planner.ui.components.DialogoAjustePesos
import com.example.planner.ui.components.DialogoConflictoHorario
import com.example.planner.ui.components.EstadoBadge
import com.example.planner.ui.components.EstadoBadgeVencida
import com.example.planner.ui.components.EtiquetaPrioridad
import com.example.planner.ui.components.MensajeNoEncontrado
import com.example.planner.ui.components.SelectorEstadoActividad
import com.example.planner.ui.components.TamanoBarraProgreso
import com.example.planner.ui.components.TarjetaPlanner
import com.example.planner.ui.components.comoFechaHora
import com.example.planner.ui.components.comoHoras
import com.example.planner.ui.components.etiqueta
import com.example.planner.ui.components.formatearFechaLimite
import com.example.planner.ui.components.mensajeEliminacionActividad
import com.example.planner.ui.components.mensajeEliminacionSesion
import com.example.planner.ui.components.mensajeEliminacionSubtarea
import com.example.planner.ui.plannerViewModel
import com.example.planner.viewmodel.ActividadDetalleViewModel
import com.example.planner.viewmodel.FormularioSubtareaState
import com.example.planner.viewmodel.SesionesViewModel

/**
 * Pantalla de detalle de una actividad con sus subtareas.
 *
 * Reutiliza el mismo [ConfirmarEliminacionDialog] que el resto de la app, tanto
 * para eliminar una subtarea como para eliminar la actividad (en este último
 * caso el mensaje incluye el resumen con las subtareas que se borrarán en
 * cascada). El formulario de subtarea es inline y sirve para crear y editar.
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun ActividadDetalleScreen(
    actividadId: Long,
    onVolver: () -> Unit,
    onEditarActividad: (Long) -> Unit,
    viewModel: ActividadDetalleViewModel = plannerViewModel(key = "actividad-detalle-$actividadId") {
        ActividadDetalleViewModel(it, actividadId)
    },
    sesionesViewModel: SesionesViewModel = plannerViewModel(key = "sesiones-actividad-$actividadId") {
        SesionesViewModel(it, actividadId)
    }
) {
    val state by viewModel.uiState.collectAsStateWithLifecycle()
    val sesionesState by sesionesViewModel.uiState.collectAsStateWithLifecycle()
    val snackbarHostState = remember { SnackbarHostState() }
    val listaState = rememberLazyListState()

    // Los formularios inline se insertan en la lista; si el usuario abre uno
    // desde una tarjeta situada más abajo, hay que desplazar la lista hasta él
    // para que el formulario quede visible. El índice se calcula con el mismo
    // orden en que se declaran los ítems en el LazyColumn.
    val indiceFormularioSubtarea = 2 // actividad + cabecera de subtareas
    val indiceFormularioSesion = 2 +
        (if (state.formulario.visible) 1 else 0) +
        (if (state.subtareas.isEmpty() && !state.formulario.visible) 1 else 0) +
        state.subtareas.size + 1 // + cabecera de sesiones
    LaunchedEffect(state.formulario.visible, state.formulario.id) {
        if (state.formulario.visible) {
            listaState.animateScrollToItem(indiceFormularioSubtarea)
        }
    }
    LaunchedEffect(sesionesState.formulario.visible, sesionesState.formulario.id) {
        if (sesionesState.formulario.visible) {
            listaState.animateScrollToItem(indiceFormularioSesion)
        }
    }

    // Tras confirmar la eliminación de la actividad se vuelve a la lista.
    LaunchedEffect(state.actividadEliminada) {
        if (state.actividadEliminada) onVolver()
    }

    LaunchedEffect(state.mensajeError) {
        val mensaje = state.mensajeError ?: return@LaunchedEffect
        snackbarHostState.showSnackbar(mensaje)
        viewModel.consumirMensajeError()
    }

    LaunchedEffect(sesionesState.mensajeError) {
        val mensaje = sesionesState.mensajeError ?: return@LaunchedEffect
        snackbarHostState.showSnackbar(mensaje)
        sesionesViewModel.consumirMensajeError()
    }

    LaunchedEffect(sesionesState.mensajeAviso) {
        val mensaje = sesionesState.mensajeAviso ?: return@LaunchedEffect
        snackbarHostState.showSnackbar(mensaje)
        sesionesViewModel.consumirMensajeAviso()
    }

    Scaffold(
        topBar = {
            PlannerTopAppBar(
                title = { Text("Detalle de actividad") },
                navigationIcon = {
                    IconButton(onClick = onVolver) {
                        Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = "Volver")
                    }
                }
            )
        },
        snackbarHost = { SnackbarHost(snackbarHostState) }
    ) { innerPadding ->
        Box(modifier = Modifier.fillMaxSize().padding(innerPadding)) {
            when {
                state.cargando -> CircularProgressIndicator(modifier = Modifier.align(Alignment.Center))

                state.noEncontrada -> MensajeNoEncontrado(
                    texto = "No se encontró la actividad solicitada.",
                    onVolver = onVolver,
                    modifier = Modifier.align(Alignment.Center)
                )

                else -> {
                    val actividad = state.actividad
                    if (actividad != null) {
                        LazyColumn(
                            modifier = Modifier.fillMaxSize(),
                            state = listaState,
                            contentPadding = PaddingValues(20.dp),
                            verticalArrangement = Arrangement.spacedBy(16.dp)
                        ) {
                            item(key = "actividad") {
                                TarjetaActividad(
                                    actividad = actividad,
                                    nombreCurso = state.nombreCurso,
                                    onEditar = { onEditarActividad(actividad.id) },
                                    onEliminar = viewModel::pedirEliminacionActividad
                                )
                            }

                            item(key = "cabecera-subtareas") {
                                CabeceraSubtareas(
                                    cantidad = state.subtareas.size,
                                    onNueva = viewModel::abrirFormularioNueva
                                )
                            }

                            if (state.formulario.visible) {
                                item(key = "formulario-subtarea") {
                                    FormularioSubtarea(
                                        form = state.formulario,
                                        onNombreChange = viewModel::onNombreChange,
                                        onDescripcionChange = viewModel::onDescripcionChange,
                                        onPrioridadChange = viewModel::onPrioridadChange,
                                        onEstadoChange = viewModel::onEstadoChange,
                                        onPesoChange = viewModel::onPesoChange,
                                        onProgresoChange = viewModel::onProgresoChange,
                                        onGuardar = viewModel::guardarSubtarea,
                                        onCancelar = viewModel::cerrarFormulario
                                    )
                                }
                            }

                            if (state.subtareas.isEmpty() && !state.formulario.visible) {
                                item(key = "vacio-subtareas") {
                                    Text(
                                        text = "Esta actividad aún no tiene subtareas.\n" +
                                            "Añade la primera con «Nueva subtarea».",
                                        style = MaterialTheme.typography.bodyMedium,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                                        textAlign = TextAlign.Center,
                                        modifier = Modifier.fillMaxWidth().padding(20.dp)
                                    )
                                }
                            }

                            items(items = state.subtareas, key = { "subtarea-${it.id}" }) { subtarea ->
                                TarjetaSubtarea(
                                    subtarea = subtarea,
                                    onCambiarEstado = { nuevoEstado ->
                                        viewModel.cambiarEstado(subtarea, nuevoEstado)
                                    },
                                    onEditar = { viewModel.abrirFormularioEdicion(subtarea) },
                                    onEliminar = { viewModel.pedirEliminacionSubtarea(subtarea) }
                                )
                            }

                            item(key = "cabecera-sesiones") {
                                CabeceraSesiones(
                                    cantidad = sesionesState.sesiones.size,
                                    onNueva = { sesionesViewModel.abrirFormularioNueva() }
                                )
                            }

                            if (sesionesState.formulario.visible) {
                                item(key = "formulario-sesion") {
                                    FormularioSesion(
                                        form = sesionesState.formulario,
                                        subtareas = sesionesState.subtareas,
                                        onSubtareaChange = sesionesViewModel::onSubtareaChange,
                                        onFechaChange = sesionesViewModel::onFechaChange,
                                        onHoraChange = sesionesViewModel::onHoraChange,
                                        onLimpiarFechaHora = sesionesViewModel::onLimpiarFechaHora,
                                        onDuracionChange = sesionesViewModel::onDuracionChange,
                                        onGuardar = sesionesViewModel::guardarSesion,
                                        onCancelar = sesionesViewModel::cerrarFormulario,
                                        onPesoChange = sesionesViewModel::onPesoChange
                                    )
                                }
                            }

                            if (sesionesState.sesiones.isEmpty() && !sesionesState.formulario.visible) {
                                item(key = "vacio-sesiones") {
                                    Text(
                                        text = "Esta actividad aún no tiene sesiones. " +
                                            "Programa una o créala sin fecha con «Nueva sesión».",
                                        style = MaterialTheme.typography.bodyMedium,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                                        textAlign = TextAlign.Center,
                                        modifier = Modifier.fillMaxWidth().padding(20.dp)
                                    )
                                }
                            }

                            items(
                                items = sesionesState.sesiones,
                                key = { "sesion-${it.id}" }
                            ) { sesion ->
                                TarjetaSesion(
                                    sesion = sesion,
                                    nombreSubtarea = sesion.subtareaId?.let { id ->
                                        sesionesState.subtareas.firstOrNull { it.id == id }?.nombre
                                    },
                                    onIniciar = { sesionesViewModel.iniciarSesion(sesion) },
                                    onPausar = { sesionesViewModel.pedirPausa(sesion) },
                                    onReanudar = { sesionesViewModel.reanudarSesion(sesion) },
                                    onFinalizar = { sesionesViewModel.finalizarSesion(sesion) },
                                    onEditar = { sesionesViewModel.abrirFormularioEdicion(sesion) },
                                    onEliminar = { sesionesViewModel.pedirEliminacionSesion(sesion) },
                                    onContinuarSesion = {
                                        sesionesViewModel.confirmarContinuarSesion(sesion)
                                    }
                                )
                            }
                        }
                    }
                }
            }
        }
    }

    state.resumenSubtareaAEliminar?.let { resumen ->
        ConfirmarEliminacionDialog(
            titulo = "Eliminar subtarea",
            mensaje = mensajeEliminacionSubtarea(resumen),
            eliminando = state.eliminando,
            onConfirmar = viewModel::confirmarEliminacionSubtarea,
            onCancelar = viewModel::cancelarEliminacionSubtarea
        )
    }

    state.resumenActividadAEliminar?.let { resumen ->
        ConfirmarEliminacionDialog(
            titulo = "Eliminar actividad",
            mensaje = mensajeEliminacionActividad(resumen),
            eliminando = state.eliminando,
            onConfirmar = viewModel::confirmarEliminacionActividad,
            onCancelar = viewModel::cancelarEliminacionActividad
        )
    }

    sesionesState.pausaPendiente?.let { pendiente ->
        DialogoPausarSesion(
            pendiente = pendiente,
            onProgresoChange = sesionesViewModel::onProgresoPausaChange,
            onConfirmar = sesionesViewModel::confirmarPausa,
            onCancelar = sesionesViewModel::cancelarPausa
        )
    }

    sesionesState.sesionAEliminar?.let { sesion ->
        ConfirmarEliminacionDialog(
            titulo = "Eliminar sesión",
            mensaje = mensajeEliminacionSesion(sesion),
            eliminando = sesionesState.eliminando,
            onConfirmar = sesionesViewModel::confirmarEliminacionSesion,
            onCancelar = sesionesViewModel::cancelarEliminacionSesion
        )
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

    sesionesState.dialogoPesos?.let { dialogo ->
        DialogoAjustePesos(
            estado = dialogo,
            onPesoChange = sesionesViewModel::onDialogoPesosPesoChange,
            onEquitativo = sesionesViewModel::onDialogoPesosEquitativo,
            onConfirmar = sesionesViewModel::confirmarDialogoPesos,
            onCancelar = sesionesViewModel::cancelarDialogoPesos
        )
    }

    sesionesState.conflictoBloques?.let { conflicto ->
        val fechaHora = conflicto.sesion.fechaHoraProgramada
        val cuando = fechaHora?.let { " para el ${it.comoFechaHora()}" }.orEmpty()
        DialogoConflictoHorario(
            titulo = "Coincide con una clase",
            mensaje = "La sesión$cuando coincide en horario con " +
                (if (conflicto.conflictos.size == 1) "un bloque de clase"
                else "${conflicto.conflictos.size} bloques de clase") +
                ". Puedes guardarla igualmente o cambiar el horario.",
            conflictos = conflicto.conflictos,
            guardando = sesionesState.formulario.guardando,
            onConfirmar = sesionesViewModel::confirmarGuardadoConBloques,
            onCancelar = sesionesViewModel::cancelarGuardadoConBloques
        )
    }
}

@Composable
private fun TarjetaActividad(
    actividad: Actividad,
    nombreCurso: String?,
    onEditar: () -> Unit,
    onEliminar: () -> Unit
) {
    val vencida = actividad.estaVencida()
    val completada = actividad.estado == EstadoActividad.COMPLETADA
    TarjetaPlanner(modifier = Modifier.fillMaxWidth()) {
        Column(
            modifier = Modifier
                .padding(start = 20.dp, end = 20.dp, top = 18.dp, bottom = 10.dp)
                .alpha(if (completada) 0.55f else 1f),
            verticalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            Row(modifier = Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                Text(
                    text = actividad.nombre,
                    style = MaterialTheme.typography.titleLarge,
                    textDecoration = if (completada) TextDecoration.LineThrough else null,
                    modifier = Modifier.weight(1f)
                )
                if (vencida) EstadoBadgeVencida()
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
                    (nombreCurso?.let { "Curso: $it" } ?: "Independiente"),
                style = MaterialTheme.typography.bodyMedium
            )
            BarraProgreso(
                progreso = actividad.progreso,
                modifier = Modifier.fillMaxWidth(),
                tamano = TamanoBarraProgreso.GRANDE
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
                    color = MaterialTheme.colorScheme.onSurfaceVariant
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

@Composable
private fun CabeceraSubtareas(
    cantidad: Int,
    onNueva: () -> Unit
) {
    Row(
        modifier = Modifier.fillMaxWidth(),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Text(
            text = "Subtareas ($cantidad)",
            style = MaterialTheme.typography.titleMedium,
            modifier = Modifier.weight(1f)
        )
        TextButton(onClick = onNueva) { Text("Nueva subtarea") }
    }
}

@Composable
private fun FormularioSubtarea(
    form: FormularioSubtareaState,
    onNombreChange: (String) -> Unit,
    onDescripcionChange: (String) -> Unit,
    onPrioridadChange: (PrioridadActividad) -> Unit,
    onEstadoChange: (EstadoActividad) -> Unit,
    onPesoChange: (String) -> Unit,
    onProgresoChange: (String) -> Unit,
    onGuardar: () -> Unit,
    onCancelar: () -> Unit
) {
    TarjetaPlanner(modifier = Modifier.fillMaxWidth()) {
        Column(
            modifier = Modifier.padding(20.dp),
            verticalArrangement = Arrangement.spacedBy(14.dp)
        ) {
            Text(
                text = if (form.esEdicion) "Editar subtarea" else "Nueva subtarea",
                style = MaterialTheme.typography.titleMedium
            )
            OutlinedTextField(
                value = form.nombre,
                onValueChange = onNombreChange,
                label = { Text("Nombre") },
                placeholder = { Text("Ej.: Investigar fuentes") },
                singleLine = true,
                isError = form.errores.nombre != null,
                supportingText = form.errores.nombre?.let { error -> { Text(error) } },
                modifier = Modifier.fillMaxWidth()
            )
            OutlinedTextField(
                value = form.descripcion,
                onValueChange = onDescripcionChange,
                label = { Text("Descripción (opcional)") },
                minLines = 2,
                modifier = Modifier.fillMaxWidth()
            )
            CampoDesplegable(
                etiqueta = "Prioridad (manual)",
                opciones = PrioridadActividad.entries.map { it to it.etiqueta() },
                seleccionada = form.prioridad,
                onSeleccionar = onPrioridadChange,
                error = form.errores.prioridad,
                textoAyuda = "La prioridad no se asigna sola: elígela tú."
            )
            SelectorEstadoActividad(
                seleccionado = form.estado,
                onSeleccionar = onEstadoChange,
                etiqueta = "Estado (manual)",
                textoAyuda = "El estado es independiente del de la actividad."
            )
            OutlinedTextField(
                value = form.pesoPorcentual,
                onValueChange = onPesoChange,
                label = { Text("Peso en la actividad (%) (opcional)") },
                placeholder = { Text("Vacío = equitativo") },
                singleLine = true,
                keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                isError = form.errores.peso != null,
                supportingText = {
                    Text(
                        form.errores.peso
                            ?: "Vacío = reparto equitativo. Si algún peso es explícito, " +
                            "todas las unidades deben sumar 100 %."
                    )
                },
                modifier = Modifier.fillMaxWidth()
            )
            if (form.tieneSesiones) {
                Text(
                    text = "Progreso: se calcula automáticamente a partir de sus sesiones.",
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            } else {
                OutlinedTextField(
                    value = form.progreso,
                    onValueChange = onProgresoChange,
                    label = { Text("Progreso manual (%)") },
                    placeholder = { Text("0 a 100") },
                    singleLine = true,
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                    isError = form.errores.progreso != null,
                    supportingText = {
                        Text(
                            form.errores.progreso
                                ?: "Editable manualmente solo mientras la subtarea no tenga sesiones."
                        )
                    },
                    modifier = Modifier.fillMaxWidth()
                )
            }
            form.errores.general?.let { error ->
                Text(
                    text = error,
                    color = MaterialTheme.colorScheme.error,
                    style = MaterialTheme.typography.bodyMedium
                )
            }
            Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.End) {
                TextButton(onClick = onCancelar, enabled = !form.guardando) { Text("Cancelar") }
                Button(onClick = onGuardar, enabled = !form.guardando) {
                    Text(
                        when {
                            form.guardando -> "Guardando…"
                            form.esEdicion -> "Guardar cambios"
                            else -> "Crear subtarea"
                        }
                    )
                }
            }
        }
    }
}

@Composable
private fun TarjetaSubtarea(
    subtarea: Subtarea,
    onCambiarEstado: (EstadoActividad) -> Unit,
    onEditar: () -> Unit,
    onEliminar: () -> Unit
) {
    val completada = subtarea.estado == EstadoActividad.COMPLETADA
    TarjetaPlanner(modifier = Modifier.fillMaxWidth()) {
        Column(
            modifier = Modifier
                .padding(start = 20.dp, end = 20.dp, top = 18.dp, bottom = 10.dp)
                .alpha(if (completada) 0.55f else 1f),
            verticalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            Row(modifier = Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                Text(
                    text = subtarea.nombre,
                    style = MaterialTheme.typography.titleMedium,
                    textDecoration = if (completada) TextDecoration.LineThrough else null,
                    modifier = Modifier.weight(1f)
                )
                EstadoBadge(subtarea.estado)
            }
            EtiquetaPrioridad(subtarea.prioridad)
            BarraProgreso(
                progreso = subtarea.progreso,
                modifier = Modifier.fillMaxWidth()
            )
            Text(
                text = "Peso en la actividad: " +
                    (subtarea.pesoPorcentual?.let { "$it % (personalizado)" }
                        ?: "equitativo (se reparte solo)"),
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
            subtarea.descripcion?.let { descripcion ->
                Text(
                    text = descripcion,
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
            // Selector de estado con un toque: solo la opción activa lleva badge.
            SelectorEstadoActividad(
                seleccionado = subtarea.estado,
                onSeleccionar = onCambiarEstado
            )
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
