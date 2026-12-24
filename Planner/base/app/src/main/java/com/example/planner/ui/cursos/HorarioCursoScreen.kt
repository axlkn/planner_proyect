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
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.ExtendedFloatingActionButton
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.example.planner.data.model.BloqueDeClase
import com.example.planner.data.model.DiaSemana
import com.example.planner.data.model.ModalidadBloque
import com.example.planner.ui.components.CampoDesplegable
import com.example.planner.ui.components.ConfirmarEliminacionDialog
import com.example.planner.ui.components.DialogoConflictoHorario
import com.example.planner.ui.components.EstadoBadge
import com.example.planner.ui.components.MensajeNoEncontrado
import com.example.planner.ui.components.TarjetaPlanner
import com.example.planner.ui.components.TipoEstadoBadge
import com.example.planner.ui.components.comoFecha
import com.example.planner.ui.components.comoRangoHorario
import com.example.planner.ui.components.etiqueta
import com.example.planner.ui.navigation.PlannerTopAppBar
import com.example.planner.ui.plannerViewModel
import com.example.planner.viewmodel.EdicionBloque
import com.example.planner.viewmodel.HorarioCursoViewModel

/**
 * Pantalla "Horario" de un curso: lista sus bloques de clase recurrentes y
 * permite crear, editar y eliminar cada bloque (día, hora de inicio/fin y
 * modalidad opcional).
 *
 * Un curso puede existir sin bloques. Al guardar, si el bloque se superpone en
 * día y horario con cualquier otro bloque (del mismo curso o de otro) cuyo
 * ciclo coexista, se muestra un aviso no bloqueante con
 * [DialogoConflictoHorario] y el usuario decide si guarda igualmente.
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun HorarioCursoScreen(
    cursoId: Long,
    onVolver: () -> Unit,
    viewModel: HorarioCursoViewModel = plannerViewModel(key = "horario-curso-$cursoId") {
        HorarioCursoViewModel(it, cursoId)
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
                title = { Text("Horario del curso") },
                navigationIcon = {
                    IconButton(onClick = onVolver, enabled = !state.guardando) {
                        Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = "Volver")
                    }
                }
            )
        },
        floatingActionButton = {
            if (!state.cargando && state.curso != null) {
                ExtendedFloatingActionButton(
                    onClick = viewModel::abrirNuevoBloque,
                    icon = { Icon(Icons.Filled.Add, contentDescription = null) },
                    text = { Text("Nuevo bloque") }
                )
            }
        },
        snackbarHost = { SnackbarHost(snackbarHostState) }
    ) { innerPadding ->
        Box(modifier = Modifier.fillMaxSize().padding(innerPadding)) {
            when {
                state.cargando -> CircularProgressIndicator(modifier = Modifier.align(Alignment.Center))

                state.curso == null -> MensajeNoEncontrado(
                    texto = "No se encontró el curso solicitado.",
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
                                text = state.curso?.nombre.orEmpty(),
                                style = MaterialTheme.typography.titleLarge
                            )
                            state.ciclo?.let { ciclo ->
                                Text(
                                    text = "Ciclo ${ciclo.nombre} · ${ciclo.fechaInicio.comoFecha()} — ${ciclo.fechaFin.comoFecha()}",
                                    style = MaterialTheme.typography.bodyMedium,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            }
                            Text(
                                text = "Los bloques se repiten cada semana en su día y horario, " +
                                    "solo durante la vigencia del ciclo. Un curso puede tener cero o varios bloques.",
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                    }

                    val edicion = state.edicion
                    if (edicion != null) {
                        item(key = "editor-bloque") {
                            EditorBloqueCard(
                                edicion = edicion,
                                guardando = state.guardando,
                                onDiaChange = viewModel::onDiaChange,
                                onInicioChange = viewModel::onHoraInicioChange,
                                onFinChange = viewModel::onHoraFinChange,
                                onModalidadChange = viewModel::onModalidadChange,
                                onGuardar = viewModel::guardarEdicion,
                                onCancelar = viewModel::cerrarEdicion
                            )
                        }
                    }

                    if (state.bloques.isEmpty() && edicion == null) {
                        item(key = "vacio") {
                            Text(
                                text = "Este curso aún no tiene bloques de clase.\n" +
                                    "Añade el primero con «Nuevo bloque».",
                                style = MaterialTheme.typography.bodyLarge,
                                textAlign = TextAlign.Center,
                                modifier = Modifier.fillMaxWidth().padding(top = 32.dp, start = 12.dp, end = 12.dp)
                            )
                        }
                    } else {
                        items(items = state.bloques, key = { it.id }) { bloque ->
                            if (edicion?.id == bloque.id) {
                                // El editor en línea ya se muestra arriba.
                            } else {
                                TarjetaBloque(
                                    bloque = bloque,
                                    habilitado = !state.guardando,
                                    onEditar = { viewModel.abrirEdicionBloque(bloque.id) },
                                    onEliminar = { viewModel.pedirEliminarBloque(bloque) }
                                )
                            }
                        }
                    }
                }
            }
        }
    }

    state.conflictoPendiente?.let { conflicto ->
        val candidato = conflicto.bloque
        val cantidad = conflicto.conflictos.size
        val mensaje = if (cantidad == 1) {
            "El bloque de ${candidato.diaSemana.etiqueta()} ${candidato.comoRangoHorario()} " +
                "se superpone con otro bloque de clase. Puedes guardarlo igualmente o ajustar el horario."
        } else {
            "El bloque de ${candidato.diaSemana.etiqueta()} ${candidato.comoRangoHorario()} " +
                "se superpone con $cantidad bloques de clase. Puedes guardarlo igualmente o ajustar el horario."
        }
        DialogoConflictoHorario(
            titulo = "Horario superpuesto",
            mensaje = mensaje,
            conflictos = conflicto.conflictos,
            guardando = state.guardando,
            onConfirmar = viewModel::confirmarGuardadoPendiente,
            onCancelar = viewModel::cancelarConflicto
        )
    }

    state.bloqueAEliminar?.let { bloque ->
        val curso = state.curso
        ConfirmarEliminacionDialog(
            titulo = "Eliminar bloque de clase",
            mensaje = "Se eliminará el bloque de ${bloque.diaSemana.etiqueta()} " +
                "${bloque.comoRangoHorario()}${curso?.let { " de «${it.nombre}»" }.orEmpty()}.\n\n" +
                "Dejará de mostrarse en el calendario. Las actividades y sesiones del curso no se ven afectadas. " +
                "Esta acción no se puede deshacer.",
            eliminando = state.guardando,
            onConfirmar = viewModel::confirmarEliminacion,
            onCancelar = viewModel::cancelarEliminacion
        )
    }
}

@Composable
private fun TarjetaBloque(
    bloque: BloqueDeClase,
    habilitado: Boolean,
    onEditar: () -> Unit,
    onEliminar: () -> Unit
) {
    TarjetaPlanner(modifier = Modifier.fillMaxWidth()) {
        Column(
            modifier = Modifier.padding(start = 20.dp, end = 12.dp, top = 18.dp, bottom = 10.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                EstadoBadge(tipo = TipoEstadoBadge.BLOQUE_CLASE, texto = "Clase")
                Text(
                    text = "${bloque.diaSemana.etiqueta()} ${bloque.comoRangoHorario()}",
                    style = MaterialTheme.typography.titleMedium
                )
            }
            bloque.modalidad?.let { modalidad ->
                Text(
                    text = "Modalidad: ${modalidad.etiqueta()}",
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.End
            ) {
                TextButton(onClick = onEditar, enabled = habilitado) { Text("Editar") }
                TextButton(
                    onClick = onEliminar,
                    enabled = habilitado,
                    colors = ButtonDefaults.textButtonColors(contentColor = MaterialTheme.colorScheme.error)
                ) { Text("Eliminar") }
            }
        }
    }
}

@Composable
private fun EditorBloqueCard(
    edicion: EdicionBloque,
    guardando: Boolean,
    onDiaChange: (DiaSemana) -> Unit,
    onInicioChange: (String) -> Unit,
    onFinChange: (String) -> Unit,
    onModalidadChange: (ModalidadBloque?) -> Unit,
    onGuardar: () -> Unit,
    onCancelar: () -> Unit
) {
    TarjetaPlanner(modifier = Modifier.fillMaxWidth()) {
        Column(
            modifier = Modifier.padding(20.dp),
            verticalArrangement = Arrangement.spacedBy(14.dp)
        ) {
            Text(
                text = if (edicion.id == null) "Nuevo bloque de clase" else "Editar bloque de clase",
                style = MaterialTheme.typography.titleMedium
            )
            CampoDesplegable(
                etiqueta = "Día de la semana",
                opciones = DiaSemana.entries.map { it to it.etiqueta() },
                seleccionada = edicion.diaSemana,
                onSeleccionar = onDiaChange
            )
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                OutlinedTextField(
                    value = edicion.horaInicio,
                    onValueChange = onInicioChange,
                    label = { Text("Inicio") },
                    placeholder = { Text("HH:mm") },
                    singleLine = true,
                    enabled = !guardando,
                    modifier = Modifier.weight(1f)
                )
                OutlinedTextField(
                    value = edicion.horaFin,
                    onValueChange = onFinChange,
                    label = { Text("Fin") },
                    placeholder = { Text("HH:mm") },
                    singleLine = true,
                    enabled = !guardando,
                    modifier = Modifier.weight(1f)
                )
            }
            CampoDesplegable<ModalidadBloque?>(
                etiqueta = "Modalidad (opcional)",
                opciones = listOf<Pair<ModalidadBloque?, String>>(
                    null to "Sin especificar",
                    ModalidadBloque.PRESENCIAL to "Presencial",
                    ModalidadBloque.VIRTUAL to "Virtual"
                ),
                seleccionada = edicion.modalidad,
                onSeleccionar = onModalidadChange,
                textoAyuda = "Horas en formato HH:mm (24 h)."
            )
            edicion.error?.let { error ->
                Text(
                    text = error,
                    color = MaterialTheme.colorScheme.error,
                    style = MaterialTheme.typography.bodySmall
                )
            }
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.End
            ) {
                TextButton(onClick = onCancelar, enabled = !guardando) {
                    Text("Cancelar")
                }
                Button(onClick = onGuardar, enabled = !guardando) {
                    Text(if (guardando) "Guardando…" else "Guardar")
                }
            }
        }
    }
}
