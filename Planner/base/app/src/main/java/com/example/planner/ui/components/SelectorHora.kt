package com.example.planner.ui.components

import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TimePicker
import androidx.compose.material3.TimePickerDialog
import androidx.compose.material3.rememberTimePickerState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import java.time.LocalTime

/**
 * Botón que muestra la hora elegida (o un texto de invitación) y abre un
 * [TimePickerDialog] de Material 3 en formato de 24 h. Se usa para la hora
 * límite opcional de una Actividad: si [onLimpiar] no es null y hay hora,
 * ofrece "Quitar hora".
 *
 * Cuando [habilitado] es false (por ejemplo, porque todavía no hay fecha
 * límite), el botón se deshabilita y se explica por qué.
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun SelectorHora(
    etiqueta: String,
    hora: LocalTime?,
    onHoraSeleccionada: (LocalTime) -> Unit,
    modifier: Modifier = Modifier,
    onLimpiar: (() -> Unit)? = null,
    habilitado: Boolean = true,
    error: String? = null,
    textoLimpiar: String = "Quitar hora"
) {
    var mostrarDialogo by rememberSaveable { mutableStateOf(false) }

    Column(modifier = modifier.fillMaxWidth()) {
        OutlinedButton(
            onClick = { mostrarDialogo = true },
            enabled = habilitado,
            modifier = Modifier.fillMaxWidth(),
            colors = if (error != null) {
                ButtonDefaults.outlinedButtonColors(contentColor = MaterialTheme.colorScheme.error)
            } else {
                ButtonDefaults.outlinedButtonColors()
            }
        ) {
            Text(
                text = if (hora == null) {
                    "$etiqueta: seleccionar"
                } else {
                    "$etiqueta: ${hora.comoHora()}"
                },
                textAlign = TextAlign.Center
            )
        }
        if (!habilitado) {
            Text(
                text = "Elige primero una fecha límite para poder añadir una hora.",
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                style = MaterialTheme.typography.bodySmall,
                modifier = Modifier.padding(start = 4.dp, top = 4.dp)
            )
        }
        if (onLimpiar != null && hora != null) {
            TextButton(onClick = onLimpiar, modifier = Modifier.align(Alignment.End)) {
                Text(text = textoLimpiar)
            }
        }
        if (error != null) {
            Text(
                text = error,
                color = MaterialTheme.colorScheme.error,
                style = MaterialTheme.typography.bodySmall,
                modifier = Modifier.padding(start = 4.dp, top = 4.dp)
            )
        }
    }

    if (mostrarDialogo && habilitado) {
        // Si no hay hora elegida, el selector arranca en 23:59 (fin del día),
        // que es el vencimiento implícito cuando no se indica hora.
        val estadoSelector = rememberTimePickerState(
            initialHour = hora?.hour ?: 23,
            initialMinute = hora?.minute ?: 59,
            is24Hour = true
        )
        TimePickerDialog(
            onDismissRequest = { mostrarDialogo = false },
            confirmButton = {
                TextButton(
                    onClick = {
                        onHoraSeleccionada(
                            LocalTime.of(estadoSelector.hour, estadoSelector.minute)
                        )
                        mostrarDialogo = false
                    }
                ) { Text("Aceptar") }
            },
            dismissButton = {
                TextButton(onClick = { mostrarDialogo = false }) { Text("Cancelar") }
            },
            title = { Text("Hora límite (opcional)") }
        ) {
            TimePicker(state = estadoSelector)
        }
    }
}
