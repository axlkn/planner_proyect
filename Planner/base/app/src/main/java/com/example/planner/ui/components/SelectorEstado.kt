package com.example.planner.ui.components

import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.selection.selectableGroup
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.minimumInteractiveComponentSize
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.unit.dp
import com.example.planner.data.model.EstadoActividad

/**
 * Selector manual de estado de una actividad/subtarea.
 *
 * Las opciones no seleccionadas se muestran planas y neutras (fondo neutro
 * `surfaceContainerLow` y texto `onSurfaceVariant`, sin color ni ícono de
 * estado); ese fondo contrasta tanto sobre la tarjeta clara como sobre la
 * oscura, a diferencia de un borde con `outlineVariant`. Únicamente la opción
 * seleccionada recibe el tratamiento completo de [EstadoBadge]: ícono +
 * `colorTexto` + fondo del color de estado al 10 %.
 *
 * Cada opción es seleccionable (rol RadioButton) dentro de un grupo
 * seleccionable, de modo que el estado se comunica por semántica además de
 * por texto.
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun SelectorEstadoActividad(
    seleccionado: EstadoActividad,
    onSeleccionar: (EstadoActividad) -> Unit,
    modifier: Modifier = Modifier,
    etiqueta: String? = null,
    textoAyuda: String? = null
) {
    Column(modifier = modifier.fillMaxWidth()) {
        if (etiqueta != null) {
            Text(
                text = etiqueta,
                style = MaterialTheme.typography.labelMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.padding(bottom = 6.dp)
            )
        }
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .selectableGroup()
                .horizontalScroll(rememberScrollState()),
            horizontalArrangement = Arrangement.spacedBy(8.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            EstadoActividad.entries.forEach { opcion ->
                val esSeleccionada = opcion == seleccionado
                val forma = MaterialTheme.shapes.small
                Box(
                    modifier = Modifier
                        .minimumInteractiveComponentSize()
                        .clip(forma)
                        .selectable(
                            selected = esSeleccionada,
                            onClick = { onSeleccionar(opcion) },
                            role = Role.RadioButton
                        )
                ) {
                    if (esSeleccionada) {
                        EstadoBadge(estado = opcion)
                    } else {
                        Surface(
                            color = MaterialTheme.colorScheme.surfaceContainerLow,
                            contentColor = MaterialTheme.colorScheme.onSurfaceVariant,
                            shape = forma
                        ) {
                            Text(
                                text = opcion.etiqueta(),
                                style = MaterialTheme.typography.labelMedium,
                                modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp)
                            )
                        }
                    }
                }
            }
        }
        if (textoAyuda != null) {
            Text(
                text = textoAyuda,
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.padding(top = 4.dp)
            )
        }
    }
}
