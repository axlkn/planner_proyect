package com.example.planner.ui.disponibilidad

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import com.example.planner.ui.navigation.PlannerTopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.example.planner.data.model.SesionCalendario
import com.example.planner.data.model.aDiaSemana
import com.example.planner.ui.components.ConfirmarEliminacionDialog
import com.example.planner.ui.components.SelectorFecha
import com.example.planner.ui.components.TarjetaPlanner
import com.example.planner.ui.components.comoFecha
import com.example.planner.ui.components.comoFechaHora
import com.example.planner.ui.components.comoListaHorarios
import com.example.planner.ui.components.etiqueta
import com.example.planner.ui.navigation.BarraNavegacion
import com.example.planner.ui.navigation.Seccion
import com.example.planner.ui.plannerViewModel
import com.example.planner.viewmodel.CambioDisponibilidadPendiente
import com.example.planner.viewmodel.ConflictoDisponibilidad
import com.example.planner.viewmodel.DiaDisponibilidad
import com.example.planner.viewmodel.DisponibilidadUiState
import com.example.planner.viewmodel.DisponibilidadViewModel
import com.example.planner.viewmodel.EdicionDiaHabitual
import com.example.planner.viewmodel.EdicionExcepcion
import com.example.planner.viewmodel.ExcepcionDisponibilidad
import com.example.planner.viewmodel.IntervaloEdicion

/**
 * Pantalla única de Disponibilidad personal con dos secciones:
 * - "Horario habitual": los 7 días de la semana, cada uno editable (añadir o
 *   quitar franjas, o marcar el día como no disponible).
 * - "Excepciones": fechas puntuales con su propia disponibilidad; una
 *   excepción reemplaza el horario habitual solo para esa fecha exacta.
 *
 * Guardar cambios nunca modifica sesiones existentes. Si el cambio deja alguna
 * sesión ya programada sin cobertura, el ViewModel expone el conflicto y aquí
 * se muestra un diálogo con la lista de sesiones afectadas y los botones
 * "Guardar de todos modos" y "Cancelar" (reutilizando
 * [ConfirmarEliminacionDialog]).
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun DisponibilidadScreen(
    onIrACiclos: () -> Unit,
    onIrACalendario: () -> Unit,
    onIrAActividades: () -> Unit,
    onIrADisponibilidad: () -> Unit,
    viewModel: DisponibilidadViewModel = plannerViewModel { DisponibilidadViewModel(it) }
) {
    val state by viewModel.uiState.collectAsStateWithLifecycle()
    val snackbarHostState = remember { SnackbarHostState() }

    LaunchedEffect(state.mensajeError) {
        val mensaje = state.mensajeError ?: return@LaunchedEffect
        snackbarHostState.showSnackbar(mensaje)
        viewModel.consumirMensajeError()
    }

    Scaffold(
        topBar = { PlannerTopAppBar(title = { Text("Disponibilidad personal") }) },
        bottomBar = {
            BarraNavegacion(
                seccionActual = Seccion.DISPONIBILIDAD,
                onIrACiclos = onIrACiclos,
                onIrACalendario = onIrACalendario,
                onIrAActividades = onIrAActividades,
                onIrADisponibilidad = onIrADisponibilidad
            )
        },
        snackbarHost = { SnackbarHost(snackbarHostState) }
    ) { innerPadding ->
        Box(modifier = Modifier.fillMaxSize().padding(innerPadding)) {
            if (state.cargando) {
                CircularProgressIndicator(modifier = Modifier.align(Alignment.Center))
            } else {
                ContenidoDisponibilidad(
                    state = state,
                    viewModel = viewModel
                )
            }
        }
    }

    state.confirmacionPendiente?.let { conflicto ->
        DialogoConflictoDisponibilidad(
            conflicto = conflicto,
            guardando = state.guardando,
            onConfirmar = viewModel::confirmarCambioPendiente,
            onCancelar = viewModel::cancelarCambioPendiente
        )
    }
}

@Composable
private fun ContenidoDisponibilidad(
    state: DisponibilidadUiState,
    viewModel: DisponibilidadViewModel
) {
    LazyColumn(
        modifier = Modifier.fillMaxSize(),
        contentPadding = PaddingValues(20.dp),
        verticalArrangement = Arrangement.spacedBy(16.dp)
    ) {
        item {
            Text(
                text = "Define tu horario habitual de estudio y las excepciones por fecha. " +
                    "Si un cambio deja alguna sesión programada fuera de tu disponibilidad, " +
                    "se te avisará antes de guardar; tus sesiones nunca se modifican solas.",
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
        }

        item {
            Text(
                text = "Horario habitual",
                style = MaterialTheme.typography.titleLarge
            )
        }

        items(state.disponibilidadHabitual, key = { "dia-${it.diaSemana}" }) { dia ->
            val edicion = state.edicionDia?.takeIf { it.diaSemana == dia.diaSemana }
            if (edicion != null) {
                EditorDiaHabitualCard(
                    edicion = edicion,
                    guardando = state.guardando,
                    onNoDisponibleChange = viewModel::onNoDisponibleDiaChange,
                    onInicioChange = viewModel::onInicioIntervaloDiaChange,
                    onFinChange = viewModel::onFinIntervaloDiaChange,
                    onAgregarIntervalo = viewModel::agregarIntervaloDia,
                    onQuitarIntervalo = viewModel::quitarIntervaloDia,
                    onGuardar = viewModel::guardarDiaEditado,
                    onCancelar = viewModel::cerrarEdicionDia
                )
            } else {
                TarjetaDiaHabitual(
                    dia = dia,
                    habilitado = !state.guardando,
                    onEditar = { viewModel.abrirEdicionDia(dia.diaSemana) }
                )
            }
        }

        item {
            Row(
                modifier = Modifier.fillMaxWidth().padding(top = 8.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(
                    text = "Excepciones",
                    style = MaterialTheme.typography.titleLarge,
                    modifier = Modifier.weight(1f)
                )
                OutlinedButton(
                    onClick = viewModel::abrirNuevaExcepcion,
                    enabled = !state.guardando
                ) {
                    Icon(Icons.Filled.Add, contentDescription = null)
                    Spacer(Modifier.width(4.dp))
                    Text("Añadir excepción")
                }
            }
        }

        item {
            Text(
                text = "Una excepción reemplaza el horario habitual solo para esa fecha exacta.",
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
        }

        state.edicionExcepcion?.let { edicion ->
            if (edicion.id == null) {
                item(key = "editor-excepcion-nueva") {
                    EditorExcepcionCard(
                        edicion = edicion,
                        guardando = state.guardando,
                        onFechaChange = viewModel::onFechaExcepcionChange,
                        onNoDisponibleChange = viewModel::onNoDisponibleExcepcionChange,
                        onInicioChange = viewModel::onInicioIntervaloExcepcionChange,
                        onFinChange = viewModel::onFinIntervaloExcepcionChange,
                        onAgregarIntervalo = viewModel::agregarIntervaloExcepcion,
                        onQuitarIntervalo = viewModel::quitarIntervaloExcepcion,
                        onGuardar = viewModel::guardarExcepcionEditada,
                        onCancelar = viewModel::cerrarEdicionExcepcion
                    )
                }
            }
        }

        if (state.excepciones.isEmpty() && state.edicionExcepcion?.id == null) {
            item(key = "sin-excepciones") {
                Text(
                    text = "No hay excepciones registradas.",
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
        }

        items(state.excepciones, key = { "excepcion-${it.id}" }) { excepcion ->
            val edicion = state.edicionExcepcion
            if (edicion != null && edicion.id == excepcion.id) {
                EditorExcepcionCard(
                    edicion = edicion,
                    guardando = state.guardando,
                    onFechaChange = viewModel::onFechaExcepcionChange,
                    onNoDisponibleChange = viewModel::onNoDisponibleExcepcionChange,
                    onInicioChange = viewModel::onInicioIntervaloExcepcionChange,
                    onFinChange = viewModel::onFinIntervaloExcepcionChange,
                    onAgregarIntervalo = viewModel::agregarIntervaloExcepcion,
                    onQuitarIntervalo = viewModel::quitarIntervaloExcepcion,
                    onGuardar = viewModel::guardarExcepcionEditada,
                    onCancelar = viewModel::cerrarEdicionExcepcion
                )
            } else {
                TarjetaExcepcion(
                    excepcion = excepcion,
                    habilitado = !state.guardando,
                    onEditar = { viewModel.abrirEdicionExcepcion(excepcion.id) },
                    onEliminar = { viewModel.pedirEliminarExcepcion(excepcion.id) }
                )
            }
        }

        item { Spacer(Modifier.padding(bottom = 8.dp)) }
    }
}

// ------------------------------------------------------------- Horario habitual

@Composable
private fun TarjetaDiaHabitual(
    dia: DiaDisponibilidad,
    habilitado: Boolean,
    onEditar: () -> Unit
) {
    TarjetaPlanner(modifier = Modifier.fillMaxWidth()) {
        Row(
            modifier = Modifier.padding(start = 20.dp, end = 12.dp, top = 16.dp, bottom = 16.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Column(
                modifier = Modifier.weight(1f),
                verticalArrangement = Arrangement.spacedBy(4.dp)
            ) {
                Text(
                    text = dia.diaSemana.etiqueta(),
                    style = MaterialTheme.typography.titleMedium
                )
                Text(
                    text = resumenDisponibilidad(dia.noDisponible, dia.intervalos),
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
            TextButton(onClick = onEditar, enabled = habilitado) {
                Text("Editar")
            }
        }
    }
}

@Composable
private fun EditorDiaHabitualCard(
    edicion: EdicionDiaHabitual,
    guardando: Boolean,
    onNoDisponibleChange: (Boolean) -> Unit,
    onInicioChange: (Int, String) -> Unit,
    onFinChange: (Int, String) -> Unit,
    onAgregarIntervalo: () -> Unit,
    onQuitarIntervalo: (Int) -> Unit,
    onGuardar: () -> Unit,
    onCancelar: () -> Unit
) {
    TarjetaPlanner(modifier = Modifier.fillMaxWidth()) {
        Column(
            modifier = Modifier.padding(20.dp),
            verticalArrangement = Arrangement.spacedBy(14.dp)
        ) {
            Text(
                text = "Editar ${edicion.diaSemana.etiqueta()}",
                style = MaterialTheme.typography.titleMedium
            )
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(
                    text = "No disponible",
                    style = MaterialTheme.typography.bodyLarge,
                    modifier = Modifier.weight(1f)
                )
                Switch(
                    checked = edicion.noDisponible,
                    onCheckedChange = onNoDisponibleChange,
                    enabled = !guardando
                )
            }
            if (edicion.noDisponible) {
                Text(
                    text = "Ese día completo queda no disponible: no se guardarán franjas activas.",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            } else {
                EditorIntervalos(
                    intervalos = edicion.intervalos,
                    habilitado = !guardando,
                    onInicioChange = onInicioChange,
                    onFinChange = onFinChange,
                    onAgregarIntervalo = onAgregarIntervalo,
                    onQuitarIntervalo = onQuitarIntervalo
                )
            }
            edicion.error?.let { TextError(it) }
            AccionesEditor(
                guardando = guardando,
                onGuardar = onGuardar,
                onCancelar = onCancelar
            )
        }
    }
}

// --------------------------------------------------------------- Excepciones

@Composable
private fun TarjetaExcepcion(
    excepcion: ExcepcionDisponibilidad,
    habilitado: Boolean,
    onEditar: () -> Unit,
    onEliminar: () -> Unit
) {
    TarjetaPlanner(modifier = Modifier.fillMaxWidth()) {
        Column(
            modifier = Modifier.padding(start = 20.dp, end = 12.dp, top = 18.dp, bottom = 10.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            Text(
                text = "${excepcion.fecha.comoFecha()} · ${excepcion.fecha.aDiaSemana().etiqueta()}",
                style = MaterialTheme.typography.titleMedium
            )
            Text(
                text = resumenDisponibilidad(excepcion.noDisponible, excepcion.intervalos),
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.End
            ) {
                TextButton(onClick = onEditar, enabled = habilitado) {
                    Text("Editar")
                }
                TextButton(
                    onClick = onEliminar,
                    enabled = habilitado,
                    colors = ButtonDefaults.textButtonColors(contentColor = MaterialTheme.colorScheme.error)
                ) {
                    Text("Eliminar")
                }
            }
        }
    }
}

@Composable
private fun EditorExcepcionCard(
    edicion: EdicionExcepcion,
    guardando: Boolean,
    onFechaChange: (java.time.LocalDate) -> Unit,
    onNoDisponibleChange: (Boolean) -> Unit,
    onInicioChange: (Int, String) -> Unit,
    onFinChange: (Int, String) -> Unit,
    onAgregarIntervalo: () -> Unit,
    onQuitarIntervalo: (Int) -> Unit,
    onGuardar: () -> Unit,
    onCancelar: () -> Unit
) {
    TarjetaPlanner(modifier = Modifier.fillMaxWidth()) {
        Column(
            modifier = Modifier.padding(20.dp),
            verticalArrangement = Arrangement.spacedBy(14.dp)
        ) {
            Text(
                text = if (edicion.id == null) "Nueva excepción" else "Editar excepción",
                style = MaterialTheme.typography.titleMedium
            )
            if (edicion.id == null) {
                SelectorFecha(
                    etiqueta = "Fecha",
                    fecha = edicion.fecha,
                    onFechaSeleccionada = onFechaChange
                )
            } else {
                edicion.fecha?.let { fecha ->
                    Text(
                        text = "Fecha: ${fecha.comoFecha()} · ${fecha.aDiaSemana().etiqueta()}",
                        style = MaterialTheme.typography.bodyLarge
                    )
                }
            }
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(
                    text = "No disponible",
                    style = MaterialTheme.typography.bodyLarge,
                    modifier = Modifier.weight(1f)
                )
                Switch(
                    checked = edicion.noDisponible,
                    onCheckedChange = onNoDisponibleChange,
                    enabled = !guardando
                )
            }
            if (edicion.noDisponible) {
                Text(
                    text = "Esa fecha completa queda no disponible y reemplaza al horario habitual.",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            } else {
                EditorIntervalos(
                    intervalos = edicion.intervalos,
                    habilitado = !guardando,
                    onInicioChange = onInicioChange,
                    onFinChange = onFinChange,
                    onAgregarIntervalo = onAgregarIntervalo,
                    onQuitarIntervalo = onQuitarIntervalo
                )
            }
            edicion.error?.let { TextError(it) }
            AccionesEditor(
                guardando = guardando,
                onGuardar = onGuardar,
                onCancelar = onCancelar
            )
        }
    }
}

// -------------------------------------------------------------- Piezas comunes

@Composable
private fun EditorIntervalos(
    intervalos: List<IntervaloEdicion>,
    habilitado: Boolean,
    onInicioChange: (Int, String) -> Unit,
    onFinChange: (Int, String) -> Unit,
    onAgregarIntervalo: () -> Unit,
    onQuitarIntervalo: (Int) -> Unit
) {
    Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
        if (intervalos.isEmpty()) {
            Text(
                text = "Sin franjas: añade al menos una para indicar tus horas disponibles.",
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
        }
        intervalos.forEachIndexed { indice, intervalo ->
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                OutlinedTextField(
                    value = intervalo.horaInicio,
                    onValueChange = { onInicioChange(indice, it) },
                    label = { Text("Inicio") },
                    singleLine = true,
                    enabled = habilitado,
                    modifier = Modifier.weight(1f)
                )
                OutlinedTextField(
                    value = intervalo.horaFin,
                    onValueChange = { onFinChange(indice, it) },
                    label = { Text("Fin") },
                    singleLine = true,
                    enabled = habilitado,
                    modifier = Modifier.weight(1f)
                )
                IconButton(
                    onClick = { onQuitarIntervalo(indice) },
                    enabled = habilitado
                ) {
                    Icon(Icons.Filled.Delete, contentDescription = "Quitar intervalo")
                }
            }
        }
        TextButton(onClick = onAgregarIntervalo, enabled = habilitado) {
            Icon(Icons.Filled.Add, contentDescription = null)
            Spacer(Modifier.width(4.dp))
            Text("Añadir intervalo")
        }
        Text(
            text = "Horas en formato HH:mm (24 h). La sesión debe empezar dentro de una franja.",
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant
        )
    }
}

@Composable
private fun AccionesEditor(
    guardando: Boolean,
    onGuardar: () -> Unit,
    onCancelar: () -> Unit
) {
    Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.End
    ) {
        TextButton(onClick = onCancelar, enabled = !guardando) {
            Text("Cancelar")
        }
        Spacer(Modifier.width(8.dp))
        Button(onClick = onGuardar, enabled = !guardando) {
            Text(if (guardando) "Guardando…" else "Guardar")
        }
    }
}

@Composable
private fun TextError(texto: String) {
    Text(
        text = texto,
        color = MaterialTheme.colorScheme.error,
        style = MaterialTheme.typography.bodySmall
    )
}

// ------------------------------------------------------ Diálogo de conflicto

@Composable
private fun DialogoConflictoDisponibilidad(
    conflicto: ConflictoDisponibilidad,
    guardando: Boolean,
    onConfirmar: () -> Unit,
    onCancelar: () -> Unit
) {
    val descripcionCambio = when (val cambio = conflicto.cambio) {
        is CambioDisponibilidadPendiente.GuardarDiaHabitual ->
            "el horario habitual de ${cambio.diaSemana.etiqueta()}"
        is CambioDisponibilidadPendiente.GuardarExcepcion ->
            "la excepción del ${cambio.fecha.comoFecha()}"
        is CambioDisponibilidadPendiente.EliminarExcepcion ->
            "la eliminación de la excepción del ${cambio.fecha.comoFecha()}"
    }
    val mensaje = "Al guardar $descripcionCambio, " +
        "estas sesiones ya programadas quedarían fuera de tu disponibilidad. " +
        "Las sesiones no se modificarán ni se eliminarán; elige «Guardar de todos modos» " +
        "para guardar la disponibilidad igualmente o «Cancelar» para ajustarla."

    ConfirmarEliminacionDialog(
        titulo = "Sesiones sin cobertura",
        mensaje = mensaje,
        onConfirmar = onConfirmar,
        onCancelar = onCancelar,
        eliminando = guardando,
        textoConfirmar = "Guardar de todos modos",
        textoEnCurso = "Guardando…",
        contenido = {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .heightIn(max = 220.dp)
                    .verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                conflicto.sesionesAfectadas.forEach { sesion ->
                    SesionAfectadaItem(sesion)
                }
            }
        }
    )
}

@Composable
private fun SesionAfectadaItem(sesion: SesionCalendario) {
    val fechaHora = sesion.sesion.fechaHoraProgramada
    Column(
        modifier = Modifier.fillMaxWidth(),
        verticalArrangement = Arrangement.spacedBy(2.dp)
    ) {
        Text(
            text = sesion.titulo,
            style = MaterialTheme.typography.titleSmall
        )
        Text(
            text = fechaHora?.comoFechaHora() ?: "Sin fecha programada",
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant
        )
    }
}

// ------------------------------------------------------------------- Textos

private fun resumenDisponibilidad(
    noDisponible: Boolean,
    intervalos: List<com.example.planner.data.model.RangoHorario>
): String = when {
    noDisponible -> "No disponible"
    intervalos.isEmpty() -> "Disponible, sin franjas"
    else -> intervalos.comoListaHorarios()
}
