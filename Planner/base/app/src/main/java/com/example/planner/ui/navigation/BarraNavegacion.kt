package com.example.planner.ui.navigation

import androidx.compose.foundation.layout.Column
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.List
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.DateRange
import androidx.compose.material.icons.filled.Home
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.NavigationBar
import androidx.compose.material3.NavigationBarItem
import androidx.compose.material3.NavigationBarItemDefaults
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.unit.dp

/** Secciones de primer nivel accesibles desde la barra inferior. */
enum class Seccion { CICLOS, CALENDARIO, ACTIVIDADES, DISPONIBILIDAD }

/**
 * Barra de navegación inferior con las cuatro secciones principales.
 *
 * Aplica el tema nuevo: superficie cálida del tema (nunca blanco/negro puro),
 * indicador seleccionado en verde salvia suave, iconos/textos con el color de
 * texto principal o secundario, y etiquetas con la tipografía redondeada.
 * Un divisor sutil en `outlineVariant` la separa del contenido sin bordes duros.
 */
@Composable
fun BarraNavegacion(
    seccionActual: Seccion,
    onIrACiclos: () -> Unit,
    onIrACalendario: () -> Unit,
    onIrAActividades: () -> Unit,
    onIrADisponibilidad: () -> Unit
) {
    val coloresItem = NavigationBarItemDefaults.colors(
        selectedIconColor = MaterialTheme.colorScheme.onSecondaryContainer,
        selectedTextColor = MaterialTheme.colorScheme.primary,
        indicatorColor = MaterialTheme.colorScheme.secondaryContainer,
        unselectedIconColor = MaterialTheme.colorScheme.onSurfaceVariant,
        unselectedTextColor = MaterialTheme.colorScheme.onSurfaceVariant
    )

    Column {
        HorizontalDivider(
            thickness = 1.dp,
            color = MaterialTheme.colorScheme.outlineVariant
        )
        NavigationBar(
            containerColor = MaterialTheme.colorScheme.surface,
            contentColor = MaterialTheme.colorScheme.onSurface,
            tonalElevation = 0.dp
        ) {
            NavigationBarItem(
                selected = seccionActual == Seccion.CICLOS,
                onClick = onIrACiclos,
                icon = { Icon(Icons.Filled.Home, contentDescription = null) },
                label = { Text("Ciclos") },
                colors = coloresItem
            )
            NavigationBarItem(
                selected = seccionActual == Seccion.CALENDARIO,
                onClick = onIrACalendario,
                icon = { Icon(Icons.Filled.DateRange, contentDescription = null) },
                label = { Text("Calendario") },
                colors = coloresItem
            )
            NavigationBarItem(
                selected = seccionActual == Seccion.ACTIVIDADES,
                onClick = onIrAActividades,
                icon = { Icon(Icons.AutoMirrored.Filled.List, contentDescription = null) },
                label = { Text("Actividades") },
                colors = coloresItem
            )
            NavigationBarItem(
                selected = seccionActual == Seccion.DISPONIBILIDAD,
                onClick = onIrADisponibilidad,
                icon = { Icon(Icons.Filled.CheckCircle, contentDescription = null) },
                label = { Text("Disponibilidad") },
                colors = coloresItem
            )
        }
    }
}
