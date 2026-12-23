package com.example.planner.ui.components

import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp

/**
 * Tarjeta base de la app: esquinas de [MaterialTheme.shapes] (18 dp) y una
 * elevación suave, sin bordes duros. Centraliza la apariencia para que todas
 * las listas, fichas y formularios se vean iguales.
 *
 * Si [onClick] no es null la tarjeta es pulsable (con estado de pulsación
 * ligeramente elevado a 0).
 */
@Composable
fun TarjetaPlanner(
    modifier: Modifier = Modifier,
    onClick: (() -> Unit)? = null,
    content: @Composable ColumnScope.() -> Unit
) {
    val shape = MaterialTheme.shapes.medium
    if (onClick != null) {
        Card(
            onClick = onClick,
            modifier = modifier,
            shape = shape,
            elevation = CardDefaults.cardElevation(
                defaultElevation = 1.dp,
                pressedElevation = 0.dp,
                focusedElevation = 1.dp
            ),
            content = content
        )
    } else {
        Card(
            modifier = modifier,
            shape = shape,
            elevation = CardDefaults.cardElevation(defaultElevation = 1.dp),
            content = content
        )
    }
}
