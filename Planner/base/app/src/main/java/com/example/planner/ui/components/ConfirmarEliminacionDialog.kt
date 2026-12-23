package com.example.planner.ui.components

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp

/**
 * Diálogo de confirmación reutilizable para avisos y eliminaciones.
 *
 * - Por defecto el botón destructivo usa el color `error` y el texto "Eliminar"
 *   (no un "Aceptar" genérico) para que la acción irreversible sea inequívoca.
 * - Los textos de los botones son configurables para reutilizar el mismo
 *   diálogo en advertencias que no borran nada, como el conflicto de
 *   disponibilidad ("Guardar de todos modos" / "Cancelar").
 * - [contenido] permite añadir debajo del mensaje una lista u otro bloque (p.
 *   ej. las sesiones que quedarían sin cobertura).
 * - Mientras [eliminando] es true se deshabilitan ambos botones y se ignora el
 *   toque fuera del diálogo, evitando dobles acciones o cierres a medias.
 * - [mensaje] debe explicar qué se borrará en cascada y qué NO se verá afectado.
 */
@Composable
fun ConfirmarEliminacionDialog(
    titulo: String,
    mensaje: String,
    onConfirmar: () -> Unit,
    onCancelar: () -> Unit,
    eliminando: Boolean = false,
    textoConfirmar: String = "Eliminar",
    textoEnCurso: String = "Eliminando…",
    contenido: (@Composable () -> Unit)? = null
) {
    AlertDialog(
        onDismissRequest = { if (!eliminando) onCancelar() },
        title = { Text(titulo) },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                Text(mensaje)
                contenido?.invoke()
            }
        },
        confirmButton = {
            TextButton(
                onClick = onConfirmar,
                enabled = !eliminando,
                colors = ButtonDefaults.textButtonColors(contentColor = MaterialTheme.colorScheme.error)
            ) {
                Text(if (eliminando) textoEnCurso else textoConfirmar)
            }
        },
        dismissButton = {
            TextButton(onClick = onCancelar, enabled = !eliminando) {
                Text("Cancelar")
            }
        }
    )
}
