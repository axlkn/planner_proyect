package com.example.planner.ui.components

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import com.example.planner.viewmodel.DialogoPesosState
import com.example.planner.viewmodel.sumaPesosTexto
import com.example.planner.viewmodel.validarPesosDialogo

/**
 * Diálogo de reequilibrio de pesos personalizados. Sigue el patrón de
 * [ConfirmarEliminacionDialog] (AlertDialog con confirmar/cancelar y estado de
 * proceso), pero añade un campo por unidad para que el usuario ajuste los pesos
 * él mismo. No guarda nada mientras la suma no sea válida (100 % en modo
 * personalizado, o todas las unidades vacías para volver al reparto equitativo).
 */
@Composable
fun DialogoAjustePesos(
    estado: DialogoPesosState,
    onPesoChange: (String, String) -> Unit,
    onEquitativo: () -> Unit,
    onConfirmar: () -> Unit,
    onCancelar: () -> Unit
) {
    val validacion = remember(estado.unidades) { validarPesosDialogo(estado.unidades) }
    val suma = remember(estado.unidades) { sumaPesosTexto(estado.unidades) }
    val errorVisible = estado.error ?: validacion.error
    val puedeConfirmar = !estado.procesando && validacion.esValida

    AlertDialog(
        onDismissRequest = { if (!estado.procesando) onCancelar() },
        title = { Text(estado.titulo) },
        text = {
            Column(
                modifier = Modifier.verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                Text(estado.mensaje)
                estado.unidades.forEach { unidad ->
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        Text(
                            text = unidad.nombre,
                            style = MaterialTheme.typography.bodyMedium,
                            modifier = Modifier.weight(1f)
                        )
                        OutlinedTextField(
                            value = unidad.pesoTexto,
                            onValueChange = { texto -> onPesoChange(unidad.clave, texto) },
                            label = { Text("%") },
                            singleLine = true,
                            enabled = !estado.procesando,
                            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                            modifier = Modifier.width(92.dp)
                        )
                    }
                }
                Text(
                    text = if (suma != null) {
                        "Suma actual: $suma %"
                    } else {
                        "Suma actual: — (completa todos los pesos o déjalos todos vacíos)"
                    },
                    style = MaterialTheme.typography.labelMedium,
                    color = if (errorVisible != null) {
                        MaterialTheme.colorScheme.error
                    } else {
                        MaterialTheme.colorScheme.onSurfaceVariant
                    }
                )
                errorVisible?.let { error ->
                    Text(
                        text = error,
                        color = MaterialTheme.colorScheme.error,
                        style = MaterialTheme.typography.bodyMedium
                    )
                }
                TextButton(
                    onClick = onEquitativo,
                    enabled = !estado.procesando
                ) {
                    Text("Usar reparto equitativo (borrar todos los pesos)")
                }
            }
        },
        confirmButton = {
            TextButton(onClick = onConfirmar, enabled = puedeConfirmar) {
                Text(if (estado.procesando) "Guardando…" else estado.textoConfirmar)
            }
        },
        dismissButton = {
            TextButton(onClick = onCancelar, enabled = !estado.procesando) {
                Text("Cancelar")
            }
        }
    )
}
