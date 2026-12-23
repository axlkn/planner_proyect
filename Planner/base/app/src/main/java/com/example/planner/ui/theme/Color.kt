package com.example.planner.ui.theme

import androidx.compose.ui.graphics.Color

// ============================================================================
// Paleta base — TEMA CLARO ("Hoja y papel")
// ============================================================================
// Fondo papel cálido, tarjetas blancas limpias y superficies elevadas color
// hueso; verde bosque como primario y un naranja tostado como acento general.
val LightBackground = Color(0xFFF5F3EE)
val LightSurface = Color(0xFFFFFFFF)
val LightSurfaceElevated = Color(0xFFEAE6DD)
val LightOutline = Color(0xFFCFC9BC)
val LightPrimary = Color(0xFF1F6B48)
val LightPrimaryClaro = Color(0xFF4EAE82)
val LightOnPrimary = Color(0xFFFFFFFF)
val LightSecondary = Color(0xFFC86419)
val LightOnSecondary = Color(0xFF1A0E04)
val LightOnBackground = Color(0xFF14181F)
val LightOnSurface = Color(0xFF14181F)
val LightSecondaryText = Color(0xFF545E6B)

// Roles derivados de Material 3 para el tema claro (contraste de texto >= 4.5:1).
val LightTertiary = Color(0xFF5B4B8A)
val LightOnTertiary = Color(0xFFFFFFFF)
val LightSurfaceVariant = Color(0xFFEAE6DD)
val LightOutlineVariant = Color(0xFFE3DED3)
val LightPrimaryContainer = Color(0xFFD7EBDD)
val LightOnPrimaryContainer = Color(0xFF0B2A1C)
val LightSecondaryContainer = Color(0xFFFBE4D0)
val LightOnSecondaryContainer = Color(0xFF3A1A05)
val LightTertiaryContainer = Color(0xFFE9E1F5)
val LightOnTertiaryContainer = Color(0xFF24163D)
val LightSurfaceBright = Color(0xFFFFFFFF)
val LightSurfaceDim = Color(0xFFECE9E2)
val LightSurfaceContainerLowest = Color(0xFFFFFFFF)
val LightSurfaceContainerLow = Color(0xFFFAF9F6)
val LightSurfaceContainer = Color(0xFFF5F3EE)
val LightSurfaceContainerHigh = Color(0xFFEAE6DD)
val LightSurfaceContainerHighest = Color(0xFFE2DDD2)
val LightInverseSurface = Color(0xFF1F2836)
val LightInverseOnSurface = Color(0xFFF4F5F7)
val LightInversePrimary = Color(0xFF8FD3AE)
val LightError = Color(0xFFB3261E)
val LightOnError = Color(0xFFFFFFFF)
val LightErrorContainer = Color(0xFFF9DEDC)
val LightOnErrorContainer = Color(0xFF410E0B)
val LightScrim = Color(0xFF14181F)

// ============================================================================
// Paleta base — TEMA OSCURO ("Noche de otoño")
// ============================================================================
// Azul noche profundo, superficies elevadas azul pizarra, verde esmeralda y
// naranja cálido de acento; texto claro casi blanco y metadatos gris azulado.
val DarkBackground = Color(0xFF0B0E14)
val DarkSurface = Color(0xFF151B24)
val DarkSurfaceElevated = Color(0xFF1F2836)
val DarkOutline = Color(0xFF2D384B)
val DarkPrimary = Color(0xFF3D9970)
val DarkPrimaryClaro = Color(0xFF7FD1A5)
val DarkOnPrimary = Color(0xFF08120D)
val DarkSecondary = Color(0xFFE68A3C)
val DarkOnSecondary = Color(0xFF1E1206)
val DarkOnBackground = Color(0xFFF4F5F7)
val DarkOnSurface = Color(0xFFF4F5F7)
val DarkSecondaryText = Color(0xFF9AA5B4)

// Roles derivados de Material 3 para el tema oscuro (contraste de texto >= 4.5:1).
val DarkTertiary = Color(0xFFB9A7E6)
val DarkOnTertiary = Color(0xFF1D1237)
val DarkSurfaceVariant = Color(0xFF1F2836)
val DarkOutlineVariant = Color(0xFF263245)
val DarkPrimaryContainer = Color(0xFF153B29)
val DarkOnPrimaryContainer = Color(0xFFCDECDA)
val DarkSecondaryContainer = Color(0xFF4A2A10)
val DarkOnSecondaryContainer = Color(0xFFFFDCC2)
val DarkTertiaryContainer = Color(0xFF3B2D58)
val DarkOnTertiaryContainer = Color(0xFFE9DFFF)
val DarkSurfaceBright = Color(0xFF273245)
val DarkSurfaceDim = Color(0xFF0B0E14)
val DarkSurfaceContainerLowest = Color(0xFF0B0E14)
val DarkSurfaceContainerLow = Color(0xFF10151D)
val DarkSurfaceContainer = Color(0xFF151B24)
val DarkSurfaceContainerHigh = Color(0xFF1F2836)
val DarkSurfaceContainerHighest = Color(0xFF273245)
val DarkInverseSurface = Color(0xFFF4F5F7)
val DarkInverseOnSurface = Color(0xFF1F2836)
val DarkInversePrimary = Color(0xFF1F6B48)
val DarkError = Color(0xFFFFB4AB)
val DarkOnError = Color(0xFF3B0909)
val DarkErrorContainer = Color(0xFF5C1F20)
val DarkOnErrorContainer = Color(0xFFFFDAD6)
val DarkScrim = Color(0xFF0B0E14)

// ============================================================================
// Colores semánticos de estado (fuera del ColorScheme de Material 3)
// ============================================================================
// Cada estado tiene DOS valores por tema (ver EstadoColors en Theme.kt):
// - color: vivo, para íconos, bordes, franjas laterales y fondo de badge al 15 %.
// - colorTexto: para el texto del badge (en oscuro = color; en claro, variante
//   más oscura que garantiza contraste sobre el fondo tintado).

// Pendiente.
val LightPendiente = Color(0xFFC9A227)
val LightPendienteTexto = Color(0xFF7A5F08)
val DarkPendiente = Color(0xFFF0C445)

// En marcha / en progreso.
val LightEnMarcha = Color(0xFF65A30D)
val LightEnMarchaTexto = Color(0xFF3F6212)
val DarkEnMarcha = Color(0xFFA3E635)

// Finalizada / completada.
val LightFinalizada = Color(0xFF16A34A)
val LightFinalizadaTexto = Color(0xFF166534)
val DarkFinalizada = Color(0xFF34D399)

// Pausada.
val LightPausada = Color(0xFFD97706)
val LightPausadaTexto = Color(0xFF92400E)
val DarkPausada = Color(0xFFFB923C)

// Incompleta.
val LightIncompleta = Color(0xFFB44B27)
val LightIncompletaTexto = Color(0xFF9A3F1F)
val DarkIncompleta = Color(0xFFE06D44)

// Urgencia (vencida). Uso exclusivo para urgencia, nunca para prioridad.
// colorTexto oscurecido desde #C81E1E a #B81A1A para que el badge al 10 %
// supere 4.5:1 también sobre el fondo de pantalla claro.
val LightVencida = Color(0xFFC81E1E)
val LightVencidaTexto = Color(0xFFB81A1A)
val DarkVencida = Color(0xFFF87171)

// Bloque de clase / evento del horario académico (azul petróleo).
val LightBloqueClase = Color(0xFF25637A)
val LightBloqueClaseTexto = Color(0xFF25637A)
val DarkBloqueClase = Color(0xFF4CA3C3)

// Color fuente de los trazos de ImageVector propios; el tinte visible siempre
// lo aplica Icon() con un token del tema.
val IconPathSource = Color(0xFF000000)
