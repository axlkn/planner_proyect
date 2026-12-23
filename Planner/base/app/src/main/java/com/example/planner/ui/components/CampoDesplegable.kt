package com.example.planner.ui.components

import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.ExposedDropdownMenuAnchorType
import androidx.compose.material3.ExposedDropdownMenuBox
import androidx.compose.material3.ExposedDropdownMenuDefaults
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier

/**
 * Selector desplegable genérico (ExposedDropdownMenuBox de Material 3).
 *
 * @param T tipo del valor seleccionado. Puede ser nullable (p. ej. Long? para
 * "sin curso"); en ese caso una opción con valor null representa "ninguno".
 * @param opciones pares (valor, texto visible). El texto visible puede ser
 * distinto del valor: el valor es lo que se guarda, el texto lo que se lee.
 * @param seleccionada valor actual; si es null o no está entre las opciones se
 * muestra "Seleccionar". Se usa null a propósito en Prioridad para obligar a
 * una elección manual.
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun <T> CampoDesplegable(
    etiqueta: String,
    opciones: List<Pair<T, String>>,
    seleccionada: T?,
    onSeleccionar: (T) -> Unit,
    modifier: Modifier = Modifier,
    error: String? = null,
    textoAyuda: String? = null
) {
    var expandido by remember { mutableStateOf(false) }
    val textoSeleccionado = opciones.firstOrNull { it.first == seleccionada }?.second ?: "Seleccionar"

    val textoInferior: (@Composable () -> Unit)? = when {
        error != null -> { { Text(error) } }
        textoAyuda != null -> { { Text(textoAyuda) } }
        else -> null
    }

    Column(modifier = modifier.fillMaxWidth()) {
        ExposedDropdownMenuBox(
            expanded = expandido,
            onExpandedChange = { expandido = it }
        ) {
            OutlinedTextField(
                value = textoSeleccionado,
                onValueChange = {},
                readOnly = true,
                label = { Text(etiqueta) },
                trailingIcon = { ExposedDropdownMenuDefaults.TrailingIcon(expanded = expandido) },
                isError = error != null,
                supportingText = textoInferior,
                modifier = Modifier
                    // menuAnchor convierte este campo en el ancla del menú:
                    // el desplegable aparece pegado a él y con su mismo ancho.
                    .menuAnchor(ExposedDropdownMenuAnchorType.PrimaryNotEditable)
                    .fillMaxWidth()
            )
            ExposedDropdownMenu(
                expanded = expandido,
                onDismissRequest = { expandido = false }
            ) {
                opciones.forEach { (valor, textoOpcion) ->
                    DropdownMenuItem(
                        text = { Text(textoOpcion) },
                        onClick = {
                            onSeleccionar(valor)
                            expandido = false
                        }
                    )
                }
            }
        }
    }
}
