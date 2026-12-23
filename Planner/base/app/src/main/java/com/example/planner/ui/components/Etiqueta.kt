package com.example.planner.ui.components

import androidx.compose.foundation.layout.padding
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.unit.dp
import com.example.planner.data.model.PrioridadActividad

/** Pequeña "píldora" de texto con color de fondo, para etiquetas neutras. */
@Composable
fun Etiqueta(
    texto: String,
    containerColor: Color,
    contentColor: Color,
    modifier: Modifier = Modifier
) {
    Surface(
        color = containerColor,
        contentColor = contentColor,
        shape = MaterialTheme.shapes.small,
        modifier = modifier
    ) {
        Text(
            text = texto,
            style = MaterialTheme.typography.labelMedium,
            modifier = Modifier.padding(horizontal = 10.dp, vertical = 5.dp)
        )
    }
}

/**
 * Píldora de prioridad manual (alta/media/baja) en tono neutro. No usa
 * colores de estado ni de urgencia: la prioridad se comunica solo con el
 * texto y un fondo suave neutro del tema. Los estados se muestran con
 * [EstadoBadge] (ícono + texto).
 */
@Composable
fun EtiquetaPrioridad(prioridad: PrioridadActividad) {
    Etiqueta(
        texto = "Prioridad: ${prioridad.etiqueta()}",
        containerColor = MaterialTheme.colorScheme.surfaceVariant,
        contentColor = MaterialTheme.colorScheme.onSurfaceVariant
    )
}
