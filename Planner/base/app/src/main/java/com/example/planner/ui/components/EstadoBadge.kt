package com.example.planner.ui.components

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.DateRange
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.Warning
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.graphics.vector.addPathNodes
import androidx.compose.ui.unit.dp
import com.example.planner.data.model.EstadoActividad
import com.example.planner.data.model.EstadoSesion
import com.example.planner.ui.theme.IconPathSource
import com.example.planner.ui.theme.PlannerTheme

/**
 * Alfa único del fondo tintado de todos los badges de estado.
 *
 * Se usa el mismo 10 % para todos los estados y temas: con este alfa los 7
 * `colorTexto` superan contraste 4.5:1 tanto sobre tarjeta como sobre el fondo
 * de pantalla (en claro, el texto de Vencida se oscureció a #B81A1A para
 * lograrlo sobre el fondo papel).
 */
private const val ALFA_FONDO_BADGE = 0.10f

/** Estado visual representado por un [EstadoBadge]. */
enum class TipoEstadoBadge {
    PENDIENTE,
    EN_MARCHA,
    FINALIZADA,
    PAUSADA,
    INCOMPLETA,
    VENCIDA,
    BLOQUE_CLASE
}

/**
 * Badge reutilizable de estado: fondo = [color][PlannerTheme.estado] al 10 %
 * de opacidad, ícono + texto con `colorTexto`, esquinas redondeadas del tema.
 *
 * Ningún estado se comunica solo por color: todos llevan ícono y texto.
 * Incompleta (círculo con exclamación) y Vencida (triángulo de advertencia)
 * usan íconos distintos. El ícono es decorativo para accesibilidad porque el
 * texto ya nombra el estado.
 */
@Composable
fun EstadoBadge(
    tipo: TipoEstadoBadge,
    texto: String,
    modifier: Modifier = Modifier
) {
    val estado = PlannerTheme.estado
    val par = when (tipo) {
        TipoEstadoBadge.PENDIENTE -> estado.pendiente
        TipoEstadoBadge.EN_MARCHA -> estado.enMarcha
        TipoEstadoBadge.FINALIZADA -> estado.finalizada
        TipoEstadoBadge.PAUSADA -> estado.pausada
        TipoEstadoBadge.INCOMPLETA -> estado.incompleta
        TipoEstadoBadge.VENCIDA -> estado.vencida
        TipoEstadoBadge.BLOQUE_CLASE -> estado.bloqueClase
    }
    val icono = when (tipo) {
        TipoEstadoBadge.PENDIENTE -> IconoPendiente
        TipoEstadoBadge.EN_MARCHA -> Icons.Filled.PlayArrow
        TipoEstadoBadge.FINALIZADA -> Icons.Filled.CheckCircle
        TipoEstadoBadge.PAUSADA -> IconoPausa
        TipoEstadoBadge.INCOMPLETA -> IconoIncompleta
        TipoEstadoBadge.VENCIDA -> Icons.Filled.Warning
        TipoEstadoBadge.BLOQUE_CLASE -> Icons.Filled.DateRange
    }
    Surface(
        color = par.color.copy(alpha = ALFA_FONDO_BADGE),
        contentColor = par.colorTexto,
        shape = MaterialTheme.shapes.small,
        modifier = modifier
    ) {
        Row(
            modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(4.dp)
        ) {
            Icon(
                imageVector = icono,
                contentDescription = null,
                tint = par.colorTexto,
                modifier = Modifier.size(14.dp)
            )
            Text(
                text = texto,
                style = MaterialTheme.typography.labelMedium,
                color = par.colorTexto
            )
        }
    }
}

/**
 * Badge para el estado manual de una actividad o subtarea.
 * Mapeo: Pendiente→pendiente, En progreso→enMarcha, Completada→finalizada.
 */
@Composable
fun EstadoBadge(
    estado: EstadoActividad,
    modifier: Modifier = Modifier
) {
    val tipo = when (estado) {
        EstadoActividad.PENDIENTE -> TipoEstadoBadge.PENDIENTE
        EstadoActividad.EN_PROGRESO -> TipoEstadoBadge.EN_MARCHA
        EstadoActividad.COMPLETADA -> TipoEstadoBadge.FINALIZADA
    }
    EstadoBadge(tipo = tipo, texto = estado.etiqueta(), modifier = modifier)
}

/** Badge para el estado de una sesión de trabajo. */
@Composable
fun EstadoBadge(
    estado: EstadoSesion,
    modifier: Modifier = Modifier
) {
    val tipo = when (estado) {
        EstadoSesion.PENDIENTE -> TipoEstadoBadge.PENDIENTE
        EstadoSesion.EN_MARCHA -> TipoEstadoBadge.EN_MARCHA
        EstadoSesion.PAUSADA -> TipoEstadoBadge.PAUSADA
        EstadoSesion.FINALIZADA -> TipoEstadoBadge.FINALIZADA
        EstadoSesion.INCOMPLETA -> TipoEstadoBadge.INCOMPLETA
    }
    EstadoBadge(tipo = tipo, texto = estado.etiqueta(), modifier = modifier)
}

/**
 * Badge de la condición temporal "Vencida" (fecha límite pasada y no
 * completada). Es el único uso del token de urgencia `vencida`.
 */
@Composable
fun EstadoBadgeVencida(modifier: Modifier = Modifier) {
    EstadoBadge(
        tipo = TipoEstadoBadge.VENCIDA,
        texto = "Vencida",
        modifier = modifier
    )
}

// ---------------------------------------------------------------------------
// Íconos propios (se usan solo los presentes en material-icons-core y se
// completan con vectores mínimos para reloj, pausa e incompleta).
// ---------------------------------------------------------------------------

private fun iconoDesdeTrazo(nombre: String, trazo: String): ImageVector =
    ImageVector.Builder(
        name = nombre,
        defaultWidth = 24.dp,
        defaultHeight = 24.dp,
        viewportWidth = 24f,
        viewportHeight = 24f
    ).addPath(
        pathData = addPathNodes(trazo),
        fill = SolidColor(IconPathSource)
    ).build()

/** Reloj: espera / pendiente. */
private val IconoPendiente: ImageVector by lazy {
    iconoDesdeTrazo(
        "Pendiente",
        "M11.99 2C6.47 2 2 6.48 2 12s4.47 10 9.99 10C17.52 22 22 17.52 22 12" +
            "S17.52 2 11.99 2zM12 20c-4.42 0-8-3.58-8-8s3.58-8 8-8 8 3.58 8 8-3.58 8-8 8z" +
            "m.5-13H11v6l5.25 3.15.75-1.23-4.5-2.67z"
    )
}

/** Dos barras: sesión pausada. */
private val IconoPausa: ImageVector by lazy {
    iconoDesdeTrazo(
        "Pausa",
        "M6 19h4V5H6v14zm8-14v14h4V5h-4z"
    )
}

/** Círculo con signo de exclamación: sesión incompleta (distinto del triángulo de Vencida). */
private val IconoIncompleta: ImageVector by lazy {
    iconoDesdeTrazo(
        "Incompleta",
        "M11 15h2v2h-2zm0-8h2v6h-2zm.99-5C6.47 2 2 6.48 2 12s4.47 10 9.99 10" +
            "C17.52 22 22 17.52 22 12S17.52 2 11.99 2zM12 20c-4.42 0-8-3.58-8-8s3.58-8 8-8" +
            " 8 3.58 8 8-3.58 8-8 8z"
    )
}
