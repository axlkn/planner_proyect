package com.example.planner.ui.components

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.height
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.unit.dp
import com.example.planner.ui.theme.PlannerTheme
import androidx.compose.foundation.shape.CircleShape

/**
 * Barra de progreso reutilizable con el porcentaje numérico al lado.
 *
 * - Mientras está en curso usa el color primario del tema y una pista neutra.
 * - Al llegar al 100 % usa el token semántico `finalizada` de [PlannerTheme.estado]
 *   (verde de finalizada/completada) en la barra, nunca como texto directo:
 *   el número se muestra siempre con el color de texto principal.
 * - [progreso] se acota a 0..100 para que valores inesperados no rompan el
 *   indicador.
 */
@Composable
fun BarraProgreso(
    progreso: Int,
    modifier: Modifier = Modifier
) {
    val valor = progreso.coerceIn(0, 100)
    val completado = valor == 100
    val colorBarra = if (completado) {
        PlannerTheme.estado.finalizada
    } else {
        MaterialTheme.colorScheme.primary
    }
    val colorPista = if (completado) {
        PlannerTheme.estado.finalizada.copy(alpha = 0.22f)
    } else {
        MaterialTheme.colorScheme.surfaceVariant
    }

    Row(
        modifier = modifier,
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(10.dp)
    ) {
        LinearProgressIndicator(
            progress = { valor / 100f },
            modifier = Modifier
                .weight(1f)
                .height(8.dp)
                .clip(CircleShape),
            color = colorBarra,
            trackColor = colorPista,
            strokeCap = StrokeCap.Round,
            gapSize = 0.dp,
            drawStopIndicator = {}
        )
        Text(
            text = "$valor%",
            style = MaterialTheme.typography.labelLarge,
            color = MaterialTheme.colorScheme.onSurface
        )
    }
}
