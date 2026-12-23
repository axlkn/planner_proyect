package com.example.planner.ui.components

import androidx.compose.foundation.layout.padding
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.unit.dp
import com.example.planner.data.model.EstadoActividad
import com.example.planner.data.model.EstadoSesion
import com.example.planner.data.model.PrioridadActividad
import com.example.planner.ui.theme.PlannerTheme

/**
 * Opacidad de fondo para los chips de estado: se usa el token semántico como
 * fondo suavizado y el texto principal encima, nunca el color de estado como
 * color de texto directo (regla documentada en Theme.kt).
 */
private const val ALFA_FONDO_ESTADO = 0.22f

/** Pequeña "píldora" de texto con color de fondo, para estados y condiciones. */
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
 * Píldora del estado de una actividad o subtarea.
 *
 * - Pendiente / En progreso: tonos neutros del tema (sin colores semánticos).
 * - Completada: acento verde `finalizada` como fondo suavizado.
 *
 * "Vencida" se muestra aparte con [EtiquetaVencida] porque es una condición
 * temporal calculada, no un estado guardado (SRS Anexo B).
 */
@Composable
fun EtiquetaEstado(estado: EstadoActividad) {
    val container = when (estado) {
        EstadoActividad.PENDIENTE -> MaterialTheme.colorScheme.surfaceVariant
        EstadoActividad.EN_PROGRESO -> MaterialTheme.colorScheme.secondaryContainer
        EstadoActividad.COMPLETADA -> PlannerTheme.estado.finalizada.copy(alpha = ALFA_FONDO_ESTADO)
    }
    Etiqueta(
        texto = estado.etiqueta(),
        containerColor = container,
        contentColor = MaterialTheme.colorScheme.onSurface
    )
}

/**
 * Píldora del estado de una sesión de trabajo. Cada estado toma su color de
 * fondo de los tokens semánticos de [PlannerTheme.estado], suavizado, con el
 * texto principal encima.
 */
@Composable
fun EtiquetaEstadoSesion(estado: EstadoSesion) {
    val colorEstado = when (estado) {
        EstadoSesion.PENDIENTE -> PlannerTheme.estado.pendiente
        EstadoSesion.EN_MARCHA -> PlannerTheme.estado.sesionEstudio
        EstadoSesion.PAUSADA -> PlannerTheme.estado.pausada
        EstadoSesion.FINALIZADA -> PlannerTheme.estado.finalizada
        EstadoSesion.INCOMPLETA -> PlannerTheme.estado.incompleta
    }
    Etiqueta(
        texto = estado.etiqueta(),
        containerColor = colorEstado.copy(alpha = ALFA_FONDO_ESTADO),
        contentColor = MaterialTheme.colorScheme.onSurface
    )
}

/**
 * Píldora "Vencida": única condición que usa el token de urgencia
 * `vencida` (rojo-óxido). Nunca se usa para prioridad manual.
 */
@Composable
fun EtiquetaVencida() {
    Etiqueta(
        texto = "Vencida",
        containerColor = PlannerTheme.estado.vencida.copy(alpha = ALFA_FONDO_ESTADO),
        contentColor = MaterialTheme.colorScheme.onSurface
    )
}

/**
 * Píldora de prioridad manual (alta/media/baja) en tono neutro. No usa
 * colores de estado ni de urgencia: la prioridad se comunica solo con el
 * texto y un fondo suave neutro.
 */
@Composable
fun EtiquetaPrioridad(prioridad: PrioridadActividad) {
    Etiqueta(
        texto = "Prioridad: ${prioridad.etiqueta()}",
        containerColor = MaterialTheme.colorScheme.surfaceVariant,
        contentColor = MaterialTheme.colorScheme.onSurfaceVariant
    )
}
