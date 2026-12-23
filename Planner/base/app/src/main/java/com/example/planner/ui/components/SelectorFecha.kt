package com.example.planner.ui.components

import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.DatePicker
import androidx.compose.material3.DatePickerDialog
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.rememberDatePickerState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneOffset

/**
 * Conversión fecha <-> milisegundos para el DatePicker de Material 3.
 *
 * El DatePicker representa la fecha seleccionada como milisegundos desde
 * 1970-01-01T00:00:00Z (medianoche UTC). Hay que usar SIEMPRE UTC en ambos
 * sentidos: si se usara la zona horaria local, en husos negativos (p. ej.
 * UTC-5, como Perú) la fecha se correría un día al abrir o cerrar el selector.
 */
fun LocalDate.aMillisUtc(): Long = atStartOfDay(ZoneOffset.UTC).toInstant().toEpochMilli()

fun Long.aLocalDateUtc(): LocalDate = Instant.ofEpochMilli(this).atZone(ZoneOffset.UTC).toLocalDate()

/**
 * Botón que muestra la fecha elegida (o un texto de invitación) y abre un
 * DatePickerDialog. Si [onLimpiar] no es null y hay fecha, ofrece "Quitar fecha"
 * (se usa en la fecha límite opcional de Actividad).
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun SelectorFecha(
    etiqueta: String,
    fecha: LocalDate?,
    onFechaSeleccionada: (LocalDate) -> Unit,
    modifier: Modifier = Modifier,
    onLimpiar: (() -> Unit)? = null,
    error: String? = null,
    textoLimpiar: String = "Quitar fecha"
) {
    // rememberSaveable: si el dispositivo rota con el diálogo abierto, se mantiene.
    var mostrarDialogo by rememberSaveable { mutableStateOf(false) }

    Column(modifier = modifier.fillMaxWidth()) {
        OutlinedButton(
            onClick = { mostrarDialogo = true },
            modifier = Modifier.fillMaxWidth(),
            colors = if (error != null) {
                ButtonDefaults.outlinedButtonColors(contentColor = MaterialTheme.colorScheme.error)
            } else {
                ButtonDefaults.outlinedButtonColors()
            }
        ) {
            Text(
                text = if (fecha == null) "$etiqueta: seleccionar" else "$etiqueta: ${fecha.comoFecha()}",
                textAlign = TextAlign.Center
            )
        }
        if (onLimpiar != null && fecha != null) {
            TextButton(onClick = onLimpiar, modifier = Modifier.align(Alignment.End)) {
                Text(textoLimpiar)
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

    if (mostrarDialogo) {
        val estadoSelector = rememberDatePickerState(initialSelectedDateMillis = fecha?.aMillisUtc())
        DatePickerDialog(
            onDismissRequest = { mostrarDialogo = false },
            confirmButton = {
                TextButton(
                    enabled = estadoSelector.selectedDateMillis != null,
                    onClick = {
                        estadoSelector.selectedDateMillis?.let { onFechaSeleccionada(it.aLocalDateUtc()) }
                        mostrarDialogo = false
                    }
                ) { Text("Aceptar") }
            },
            dismissButton = {
                TextButton(onClick = { mostrarDialogo = false }) { Text("Cancelar") }
            }
        ) {
            DatePicker(state = estadoSelector)
        }
    }
}
