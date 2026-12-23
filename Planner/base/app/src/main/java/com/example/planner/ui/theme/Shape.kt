package com.example.planner.ui.theme

import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Shapes
import androidx.compose.ui.unit.dp

/**
 * Formas de la app: esquinas redondeadas generosas, cálidas y "caseras".
 *
 * La escala crece con la jerarquía del contenedor:
 * - small (12 dp): chips, etiquetas y controles compactos.
 * - medium (18 dp): tarjetas, botones y campos de texto.
 * - large (24 dp): tarjetas destacadas, hojas y diálogos.
 * - extraLarge (28 dp): contenedores a pantalla completa o modales grandes.
 *
 * Se evitan tanto las esquinas rectas (aspecto administrativo) como las
 * formas completamente circulares en tarjetas y botones.
 */
val PlannerShapes = Shapes(
    extraSmall = RoundedCornerShape(8.dp),
    small = RoundedCornerShape(12.dp),
    medium = RoundedCornerShape(18.dp),
    large = RoundedCornerShape(24.dp),
    extraLarge = RoundedCornerShape(28.dp)
)
