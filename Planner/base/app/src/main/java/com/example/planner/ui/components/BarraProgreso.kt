package com.example.planner.ui.components

import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.size
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.MotionDurationScale
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.semantics.ProgressBarRangeInfo
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.progressBarRangeInfo
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.example.planner.ui.theme.PlannerTheme
import kotlin.coroutines.coroutineContext

/** Tamaño de una [BarraProgreso]. */
enum class TamanoBarraProgreso {
    /** ~12 dp, porcentaje en negrita a la derecha; para tarjetas y listas densas. */
    COMPACTA,

    /**
     * ~20 dp, número grande a la izquierda de la barra, marcas discretas en
     * 25/50/75 % y mensaje motivador según la banda de avance.
     */
    GRANDE
}

/** Duración de la animación del relleno (ms). */
private const val DURACION_RELLENO_MS = 600

/**
 * Mensaje de acompañamiento de la barra grande según el avance (0..100).
 * El valor se acota a 0..100 antes de elegir la banda.
 */
internal fun mensajeProgreso(progreso: Int): String = when (progreso.coerceIn(0, 100)) {
    0 -> "Aún sin empezar"
    in 1..24 -> "¡Buen comienzo!"
    in 25..49 -> "Vas avanzando"
    in 50..74 -> "¡Ya pasaste la mitad!"
    in 75..99 -> "¡Casi listo!"
    else -> "¡Completado!"
}

/**
 * Barra de progreso reutilizable (0..100) con dos tamaños:
 * [TamanoBarraProgreso.COMPACTA] y [TamanoBarraProgreso.GRANDE].
 *
 * - Pista: tono elevado del tema (`surfaceVariant`), nunca gris plano; al 100 %
 *   se tiñe levemente con el color `finalizada`.
 * - Relleno: degradado horizontal de `colorScheme.primary` a
 *   `PlannerTheme.progreso.primarioClaro` (el color nunca comunica estados ni
 *   rangos bajos: no hay ámbar/rojo). Sin relleno cuando el progreso es 0.
 * - Al 100 %: el relleno pasa al color `finalizada`, aparece un ícono de check
 *   y un resplandor suave; además hay un pulso breve **solo** al cruzar de
 *   <100 a 100 (no en cada recomposición ni al abrir ya completado).
 * - Animación: el relleno anima al aparecer por primera vez y en cada cambio
 *   de valor (~600 ms); se desactiva (valor directo y sin pulso) cuando las
 *   animaciones del sistema están apagadas (`MotionDurationScale == 0`).
 * - Semántica: `progressBarRangeInfo` (0..100) y contentDescription
 *   "Progreso: N por ciento".
 */
@Composable
fun BarraProgreso(
    progreso: Int,
    modifier: Modifier = Modifier,
    tamano: TamanoBarraProgreso = TamanoBarraProgreso.COMPACTA
) {
    val valor = progreso.coerceIn(0, 100)
    val completado = valor == 100
    val fraccion = remember { Animatable(0f) }
    val pulso = remember { Animatable(0f) }
    var valorPrevio by remember { mutableStateOf(valor) }

    LaunchedEffect(valor) {
        val anterior = valorPrevio
        valorPrevio = valor
        val escalaAnimacion = coroutineContext[MotionDurationScale]?.scaleFactor ?: 1f
        if (escalaAnimacion == 0f) {
            fraccion.snapTo(valor / 100f)
            pulso.snapTo(0f)
        } else {
            fraccion.animateTo(
                targetValue = valor / 100f,
                animationSpec = tween(
                    durationMillis = DURACION_RELLENO_MS,
                    easing = FastOutSlowInEasing
                )
            )
            if (valor == 100 && anterior < 100) {
                pulso.snapTo(0f)
                pulso.animateTo(1f, tween(durationMillis = 140, easing = LinearEasing))
                pulso.animateTo(0f, tween(durationMillis = 360, easing = LinearEasing))
            } else if (pulso.value != 0f) {
                pulso.snapTo(0f)
            }
        }
    }

    val colorCheck = PlannerTheme.estado.finalizada.colorTexto

    if (tamano == TamanoBarraProgreso.GRANDE) {
        Column(modifier = modifier, verticalArrangement = Arrangement.spacedBy(4.dp)) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                Text(
                    text = "$valor%",
                    style = MaterialTheme.typography.titleLarge,
                    fontWeight = FontWeight.Bold,
                    color = MaterialTheme.colorScheme.onSurface
                )
                PistaProgreso(
                    valor = valor,
                    fraccion = { fraccion.value },
                    pulso = { pulso.value },
                    altura = 20.dp,
                    mostrarMarcas = true,
                    modifier = Modifier.weight(1f)
                )
                if (completado) {
                    Icon(
                        imageVector = Icons.Filled.CheckCircle,
                        contentDescription = null,
                        tint = colorCheck,
                        modifier = Modifier.size(22.dp)
                    )
                }
            }
            Text(
                text = mensajeProgreso(valor),
                style = MaterialTheme.typography.bodySmall,
                color = if (completado) {
                    colorCheck
                } else {
                    MaterialTheme.colorScheme.onSurfaceVariant
                }
            )
        }
    } else {
        Row(
            modifier = modifier,
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            PistaProgreso(
                valor = valor,
                fraccion = { fraccion.value },
                pulso = { pulso.value },
                altura = 12.dp,
                mostrarMarcas = false,
                modifier = Modifier.weight(1f)
            )
            if (completado) {
                Icon(
                    imageVector = Icons.Filled.CheckCircle,
                    contentDescription = null,
                    tint = colorCheck,
                    modifier = Modifier.size(16.dp)
                )
            }
            Text(
                text = "$valor%",
                style = MaterialTheme.typography.labelLarge,
                fontWeight = FontWeight.Bold,
                color = MaterialTheme.colorScheme.onSurface
            )
        }
    }
}

@Composable
private fun PistaProgreso(
    valor: Int,
    fraccion: () -> Float,
    pulso: () -> Float,
    altura: Dp,
    mostrarMarcas: Boolean,
    modifier: Modifier = Modifier
) {
    val completado = valor == 100
    val colorPrimario = MaterialTheme.colorScheme.primary
    val colorPrimarioClaro = PlannerTheme.progreso.primarioClaro
    val finalizada = PlannerTheme.estado.finalizada.color
    val colorPista = if (completado) {
        finalizada.copy(alpha = 0.22f)
    } else {
        MaterialTheme.colorScheme.surfaceVariant
    }
    val colorMarca = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.30f)

    Canvas(
        modifier = modifier
            .height(altura)
            .graphicsLayer {
                // Pulso breve al cruzar a 100 %: leve escala del conjunto.
                val p = pulso()
                scaleX = 1f + 0.012f * p
                scaleY = 1f + 0.08f * p
            }
            .semantics {
                contentDescription = "Progreso: $valor por ciento"
                progressBarRangeInfo = ProgressBarRangeInfo(
                    current = valor.toFloat(),
                    range = 0f..100f
                )
            }
    ) {
        val radio = size.height / 2f
        val esquinas = CornerRadius(radio, radio)
        val avance = fraccion().coerceIn(0f, 1f)

        // Resplandor suave alrededor de la barra completa (dos capas para
        // difuminar el borde). El pulso lo expande e intensifica brevemente.
        if (completado) {
            val p = pulso()
            val haloExterior = 4.dp.toPx() + 3.dp.toPx() * p
            val haloInterior = 2.dp.toPx() + 2.dp.toPx() * p
            drawRoundRect(
                color = finalizada.copy(alpha = 0.10f + 0.16f * p),
                topLeft = Offset(-haloExterior, -haloExterior),
                size = Size(size.width + haloExterior * 2, size.height + haloExterior * 2),
                cornerRadius = CornerRadius(radio + haloExterior, radio + haloExterior)
            )
            drawRoundRect(
                color = finalizada.copy(alpha = 0.22f + 0.24f * p),
                topLeft = Offset(-haloInterior, -haloInterior),
                size = Size(size.width + haloInterior * 2, size.height + haloInterior * 2),
                cornerRadius = CornerRadius(radio + haloInterior, radio + haloInterior)
            )
        }

        // Pista redondeada.
        drawRoundRect(color = colorPista, cornerRadius = esquinas)

        // Relleno: nada si el progreso es 0.
        if (avance > 0f) {
            val anchoRelleno = size.width * avance
            val pincel = if (completado) {
                SolidColor(finalizada)
            } else {
                Brush.horizontalGradient(
                    colors = listOf(colorPrimario, colorPrimarioClaro),
                    startX = 0f,
                    endX = size.width
                )
            }
            drawRoundRect(
                brush = pincel,
                topLeft = Offset.Zero,
                size = Size(anchoRelleno, size.height),
                cornerRadius = esquinas
            )
        }

        // Marcas discretas de 25/50/75 % (solo barra grande), superpuestas a
        // pista y relleno como escala discreta.
        if (mostrarMarcas) {
            val anchoMarca = 1.dp.toPx()
            listOf(0.25f, 0.50f, 0.75f).forEach { fraccionMarca ->
                val x = size.width * fraccionMarca
                drawRoundRect(
                    color = colorMarca,
                    topLeft = Offset(x - anchoMarca / 2f, size.height * 0.30f),
                    size = Size(anchoMarca, size.height * 0.40f),
                    cornerRadius = CornerRadius(anchoMarca / 2f, anchoMarca / 2f)
                )
            }
        }
    }
}
