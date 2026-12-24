package com.example.planner.ui.actividades

import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextDecoration
import androidx.compose.ui.unit.dp
import com.example.planner.data.model.ActividadConCurso
import com.example.planner.data.model.EstadoSesion
import com.example.planner.data.model.Sesion
import com.example.planner.data.model.Subtarea
import com.example.planner.ui.components.BarraProgreso
import com.example.planner.ui.components.CampoDesplegable
import com.example.planner.ui.components.EstadoBadge
import com.example.planner.ui.components.SelectorFecha
import com.example.planner.ui.components.TarjetaPlanner
import com.example.planner.ui.components.comoFechaHora
import com.example.planner.ui.components.comoMinutos
import com.example.planner.viewmodel.FormularioSesionState
import com.example.planner.viewmodel.PausaPendienteState

@Composable
fun CabeceraSesiones(
    cantidad: Int,
    onNueva: () -> Unit
) {
    Row(
        modifier = Modifier.fillMaxWidth(),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Text(
            text = "Sesiones ($cantidad)",
            style = MaterialTheme.typography.titleMedium,
            modifier = Modifier.weight(1f)
        )
        TextButton(onClick = onNueva) { Text("Nueva sesión") }
    }
}

/**
 * Formulario simple de sesión (crear y editar comparten campos).
 *
 * La asociación se elige con desplegables para que nunca se construya una
 * sesión con las dos FK a la vez; el repositorio vuelve a validar la regla:
 * - En el detalle de una actividad ([mostrarActividad] = false) la actividad
 *   está fijada y solo se elige "Actividad completa" o una de sus subtareas.
 * - En el formulario global abierto desde el calendario ([mostrarActividad] =
 *   true) primero se elige la actividad de la lista completa y después, si se
 *   quiere, una subtarea de esa actividad ([subtareas] ya llega filtrada).
 * Fecha/hora y duración son opcionales.
 */
@Composable
fun FormularioSesion(
    form: FormularioSesionState,
    subtareas: List<Subtarea>,
    onSubtareaChange: (Long?) -> Unit,
    onFechaChange: (java.time.LocalDate) -> Unit,
    onHoraChange: (String) -> Unit,
    onLimpiarFechaHora: () -> Unit,
    onDuracionChange: (String) -> Unit,
    onGuardar: () -> Unit,
    onCancelar: () -> Unit,
    mostrarActividad: Boolean = false,
    actividades: List<ActividadConCurso> = emptyList(),
    onActividadChange: (Long?) -> Unit = {},
    onPesoChange: (String) -> Unit = {}
) {
    val opcionesSubtarea: List<Pair<Long?, String>> =
        listOf<Pair<Long?, String>>(
            null to if (mostrarActividad) "Actividad completa (sin subtarea)" else "Actividad completa"
        ) + subtareas.map { it.id to "Subtarea: ${it.nombre}" }

    TarjetaPlanner(modifier = Modifier.fillMaxWidth()) {
        Column(
            modifier = Modifier.padding(20.dp),
            verticalArrangement = Arrangement.spacedBy(14.dp)
        ) {
            Text(
                text = if (form.esEdicion) "Editar sesión" else "Nueva sesión",
                style = MaterialTheme.typography.titleMedium
            )
            if (mostrarActividad) {
                val errorActividad = form.errores.asociacion.takeIf {
                    form.actividadSeleccionadaId == null ||
                        actividades.none { opcion -> opcion.actividad.id == form.actividadSeleccionadaId }
                }
                CampoDesplegable(
                    etiqueta = "Actividad",
                    opciones = actividades.map { item ->
                        val curso = item.nombreCurso?.let { " ($it)" }.orEmpty()
                        item.actividad.id to "${item.actividad.nombre}$curso"
                    },
                    seleccionada = form.actividadSeleccionadaId,
                    onSeleccionar = onActividadChange,
                    error = errorActividad,
                    textoAyuda = "Una sesión siempre se asocia a una actividad o a una de sus subtareas."
                )
            }
            CampoDesplegable(
                etiqueta = if (mostrarActividad) "Subtarea (opcional)" else "Asociada a",
                opciones = opcionesSubtarea,
                seleccionada = form.subtareaId,
                onSeleccionar = onSubtareaChange,
                error = if (!mostrarActividad) {
                    form.errores.asociacion
                } else {
                    form.errores.asociacion.takeIf { form.actividadSeleccionadaId != null }
                },
                textoAyuda = if (mostrarActividad && form.actividadSeleccionadaId == null) {
                    "Elige primero una actividad."
                } else {
                    "Una sesión pertenece a la actividad o a una subtarea, nunca a ambas."
                }
            )
            SelectorFecha(
                etiqueta = "Fecha programada (opcional)",
                fecha = form.fechaProgramada,
                onFechaSeleccionada = onFechaChange,
                onLimpiar = onLimpiarFechaHora,
                textoLimpiar = "Quitar fecha y hora"
            )
            OutlinedTextField(
                value = form.horaProgramada,
                onValueChange = onHoraChange,
                label = { Text("Hora programada (HH:mm, opcional)") },
                placeholder = { Text("Ej.: 10:00") },
                singleLine = true,
                isError = form.errores.fechaHora != null,
                supportingText = {
                    Text(
                        form.errores.fechaHora
                            ?: "Formato de 24 h. Si eliges fecha, indica también la hora."
                    )
                },
                modifier = Modifier.fillMaxWidth()
            )
            OutlinedTextField(
                value = form.duracionMinutos,
                onValueChange = onDuracionChange,
                label = { Text("Duración planificada en minutos (opcional)") },
                placeholder = { Text("Ej.: 45") },
                singleLine = true,
                keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                isError = form.errores.duracion != null,
                supportingText = form.errores.duracion?.let { error -> { Text(error) } },
                modifier = Modifier.fillMaxWidth()
            )
            OutlinedTextField(
                value = form.pesoPorcentual,
                onValueChange = onPesoChange,
                label = { Text("Peso en su grupo (%) (opcional)") },
                placeholder = { Text("Vacío = equitativo") },
                singleLine = true,
                keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                isError = form.errores.peso != null,
                supportingText = {
                    Text(
                        form.errores.peso
                            ?: "Si dejas todos los pesos vacíos el reparto es equitativo; " +
                            "si indicas alguno, todos deben sumar 100 %."
                    )
                },
                modifier = Modifier.fillMaxWidth()
            )
            form.errores.superposicion?.let { error ->
                Text(
                    text = error,
                    color = MaterialTheme.colorScheme.error,
                    style = MaterialTheme.typography.bodyMedium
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
                            else -> "Crear sesión"
                        }
                    )
                }
            }
        }
    }
}

@Composable
fun TarjetaSesion(
    sesion: Sesion,
    nombreSubtarea: String?,
    onIniciar: () -> Unit,
    onPausar: () -> Unit,
    onReanudar: () -> Unit,
    onFinalizar: () -> Unit,
    onEditar: () -> Unit,
    onEliminar: () -> Unit,
    onContinuarSesion: () -> Unit = {}
) {
    val finalizada = sesion.estado == EstadoSesion.FINALIZADA
    TarjetaPlanner(modifier = Modifier.fillMaxWidth()) {
        Column(
            modifier = Modifier
                .padding(start = 20.dp, end = 20.dp, top = 18.dp, bottom = 10.dp)
                .alpha(if (finalizada) 0.55f else 1f),
            verticalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            Row(modifier = Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                Text(
                    text = if (sesion.subtareaId != null) {
                        "Subtarea: ${nombreSubtarea ?: "(eliminada)"}"
                    } else {
                        "Actividad completa"
                    },
                    style = MaterialTheme.typography.titleMedium,
                    textDecoration = if (finalizada) TextDecoration.LineThrough else null,
                    modifier = Modifier.weight(1f)
                )
                EstadoBadge(sesion.estado)
            }
            // RN-PLA-21: confirmación en la app del aviso de fin de sesión.
            // Solo aparece mientras la sesión sigue EN_MARCHA con aviso pendiente.
            if (sesion.estado == EstadoSesion.EN_MARCHA && sesion.avisoFinalizacionEn != null) {
                Surface(
                    color = MaterialTheme.colorScheme.secondaryContainer,
                    shape = MaterialTheme.shapes.medium,
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Column(
                        modifier = Modifier.padding(12.dp),
                        verticalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        Text(
                            text = "El tiempo planificado terminó. ¿Sigues trabajando en esta sesión?",
                            style = MaterialTheme.typography.bodyMedium,
                            color = MaterialTheme.colorScheme.onSecondaryContainer
                        )
                        Button(onClick = onContinuarSesion) {
                            Text("Sí, continuar")
                        }
                    }
                }
            }
            Text(
                text = "Programación: " +
                    (sesion.fechaHoraProgramada?.comoFechaHora() ?: "no programada"),
                style = MaterialTheme.typography.bodyMedium
            )
            Text(
                text = "Duración planificada: " +
                    (sesion.duracionPlanificadaMinutos?.comoMinutos() ?: "sin definir"),
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
            sesion.horaInicioReal?.let { inicio ->
                Text(
                    text = "Inicio real: ${inicio.comoFechaHora()}",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
            sesion.horaFinEsperada?.let { fin ->
                Text(
                    text = "Fin esperado: ${fin.comoFechaHora()}",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
            Text(
                text = "Tiempo trabajado: ${sesion.tiempoTrabajadoMinutos.comoMinutos()}",
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
            Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                Text(
                    text = "Progreso de la sesión",
                    style = MaterialTheme.typography.labelMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
                BarraProgreso(
                    progreso = sesion.progreso,
                    modifier = Modifier.fillMaxWidth()
                )
            }
            Text(
                text = "Peso en su grupo: " +
                    (sesion.pesoPorcentual?.let { "$it % (personalizado)" }
                        ?: "equitativo (se reparte solo)"),
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
            // Acciones manuales: solo se muestran las válidas para el estado
            // actual (p. ej. "Pausar" únicamente si está EN_MARCHA).
            Row(
                modifier = Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()),
                horizontalArrangement = Arrangement.spacedBy(4.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                when (sesion.estado) {
                    EstadoSesion.PENDIENTE -> {
                        TextButton(onClick = onIniciar) { Text("Iniciar") }
                    }
                    EstadoSesion.EN_MARCHA -> {
                        TextButton(onClick = onPausar) { Text("Pausar") }
                        TextButton(onClick = onFinalizar) { Text("Finalizar") }
                    }
                    EstadoSesion.PAUSADA -> {
                        TextButton(onClick = onReanudar) { Text("Reanudar") }
                        TextButton(onClick = onFinalizar) { Text("Finalizar") }
                    }
                    EstadoSesion.FINALIZADA,
                    EstadoSesion.INCOMPLETA -> Unit
                }
                TextButton(onClick = onEditar) { Text("Editar") }
                TextButton(
                    onClick = onEliminar,
                    colors = ButtonDefaults.textButtonColors(contentColor = MaterialTheme.colorScheme.error)
                ) { Text("Eliminar") }
            }
        }
    }
}

/**
 * Diálogo de pausa: único lugar donde se declara/actualiza el progreso de la
 * sesión. Es opcional (vacío = null, conserva el progreso actual) y nunca se
 * calcula a partir del tiempo trabajado.
 */
@Composable
fun DialogoPausarSesion(
    pendiente: PausaPendienteState,
    onProgresoChange: (String) -> Unit,
    onConfirmar: () -> Unit,
    onCancelar: () -> Unit
) {
    AlertDialog(
        onDismissRequest = { if (!pendiente.guardando) onCancelar() },
        title = { Text("Pausar sesión") },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                Text(
                    "El tiempo trabajado se detendrá y la sesión quedará pausada. " +
                        "Puedes indicar tu progreso ahora; no se calcula solo."
                )
                OutlinedTextField(
                    value = pendiente.progreso,
                    onValueChange = onProgresoChange,
                    label = { Text("Progreso (%) (opcional)") },
                    placeholder = { Text("0 a 100") },
                    singleLine = true,
                    enabled = !pendiente.guardando,
                    keyboardOptions = KeyboardOptions(
                        keyboardType = KeyboardType.Number,
                        imeAction = ImeAction.Done
                    ),
                    keyboardActions = KeyboardActions(
                        onDone = { if (!pendiente.guardando) onConfirmar() }
                    ),
                    isError = pendiente.error != null,
                    supportingText = {
                        Text(
                            pendiente.error
                                ?: "Vacío conserva el progreso actual (${pendiente.sesion.progreso} %)."
                        )
                    },
                    modifier = Modifier.fillMaxWidth()
                )
            }
        },
        confirmButton = {
            TextButton(onClick = onConfirmar, enabled = !pendiente.guardando) {
                Text(if (pendiente.guardando) "Pausando…" else "Pausar")
            }
        },
        dismissButton = {
            TextButton(onClick = onCancelar, enabled = !pendiente.guardando) { Text("Cancelar") }
        }
    )
}
