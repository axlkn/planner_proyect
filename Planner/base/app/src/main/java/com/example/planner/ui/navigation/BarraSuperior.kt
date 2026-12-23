package com.example.planner.ui.navigation

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.RowScope
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.Settings
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ProvideTextStyle
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import com.example.planner.data.preferencias.ModoTema
import com.example.planner.ui.theme.LocalCambiarModoTema
import com.example.planner.ui.theme.LocalModoTema

/**
 * Barra superior de la app con el tema visual nuevo.
 *
 * Usa la superficie cálida del tema como fondo (en lugar del blanco/negro
 * puro por defecto) y el color de texto principal; el título hereda la
 * tipografía redondeada de títulos (Nunito).
 *
 * Incluye a la derecha un acceso rápido al ajuste de apariencia
 * (Automático / Claro / Oscuro), disponible en todas las pantallas sin
 * necesitar una pantalla de configuración completa.
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun PlannerTopAppBar(
    title: @Composable () -> Unit,
    modifier: Modifier = Modifier,
    navigationIcon: @Composable () -> Unit = {},
    actions: @Composable RowScope.() -> Unit = {}
) {
    TopAppBar(
        title = {
            ProvideTextStyle(value = MaterialTheme.typography.titleLarge) {
                title()
            }
        },
        modifier = modifier,
        navigationIcon = navigationIcon,
        actions = {
            actions()
            SelectorTema()
        },
        colors = TopAppBarDefaults.topAppBarColors(
            containerColor = MaterialTheme.colorScheme.surface,
            scrolledContainerColor = MaterialTheme.colorScheme.surface,
            navigationIconContentColor = MaterialTheme.colorScheme.onSurface,
            titleContentColor = MaterialTheme.colorScheme.onSurface,
            actionIconContentColor = MaterialTheme.colorScheme.onSurface
        )
    )
}

/**
 * Botón de apariencia en la barra superior: abre un menú con las tres
 * opciones de tema y marca la activa. El cambio se guarda al instante.
 */
@Composable
private fun SelectorTema() {
    val modoActual = LocalModoTema.current
    val cambiarModo = LocalCambiarModoTema.current
    var menuAbierto by remember { mutableStateOf(false) }

    Box {
        IconButton(onClick = { menuAbierto = true }) {
            Icon(
                imageVector = Icons.Filled.Settings,
                contentDescription = "Tema de la app: ${modoActual.etiqueta}"
            )
        }
        DropdownMenu(
            expanded = menuAbierto,
            onDismissRequest = { menuAbierto = false }
        ) {
            ModoTema.entries.forEach { modo ->
                DropdownMenuItem(
                    text = { Text(modo.etiqueta) },
                    onClick = {
                        cambiarModo(modo)
                        menuAbierto = false
                    },
                    leadingIcon = {
                        if (modo == modoActual) {
                            Icon(
                                imageVector = Icons.Filled.Check,
                                contentDescription = "Seleccionado"
                            )
                        }
                    }
                )
            }
        }
    }
}
