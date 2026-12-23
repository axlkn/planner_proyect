package com.example.planner.ui.theme

import androidx.compose.ui.graphics.Color

// ============================================================================
// Paleta base — TEMA CLARO
// ============================================================================
// Fondo cálido tipo papel y superficies ligeramente tostadas; nunca blanco puro
// como color base (el blanco queda reservado a modales/superficies elevadas).
val LightBackground = Color(0xFFF7F5F0)
val LightSurface = Color(0xFFEFECE4)
val LightSurfaceBright = Color(0xFFFFFFFF)
val LightOutline = Color(0xFFD8D3C6)
val LightPrimary = Color(0xFF2D5A43)
val LightOnPrimary = Color(0xFFFFFFFF)
val LightSecondary = Color(0xFF5A7D65)
val LightTertiary = Color(0xFFC47D3B)
val LightOnBackground = Color(0xFF1F2421)
val LightOnSurface = Color(0xFF1F2421)
val LightSecondaryText = Color(0xFF545C56)
val LightDisabledText = Color(0xFF8A918C)

// Tonos de apoyo derivados de la paleta clara para completar los roles de M3.
val LightOnSecondary = Color(0xFFFFFFFF)
val LightOnTertiary = Color(0xFFFFFFFF)
val LightSurfaceVariant = Color(0xFFE7E2D8)
val LightOutlineVariant = Color(0xFFE2DCD0)
val LightPrimaryContainer = Color(0xFFD5E6D9)
val LightOnPrimaryContainer = Color(0xFF12261A)
val LightSecondaryContainer = Color(0xFFD8E5DA)
val LightOnSecondaryContainer = Color(0xFF1B3323)
val LightTertiaryContainer = Color(0xFFF5E1CA)
val LightOnTertiaryContainer = Color(0xFF3E2510)
val LightSurfaceContainerLowest = Color(0xFFFFFFFF)
val LightSurfaceContainerLow = Color(0xFFF4F1EA)
val LightSurfaceContainer = Color(0xFFEFECE4)
val LightSurfaceContainerHigh = Color(0xFFFFFFFF)
val LightSurfaceContainerHighest = Color(0xFFE7E2D8)
val LightInverseSurface = Color(0xFF1F2421)
val LightInverseOnSurface = Color(0xFFEFECE4)
val LightInversePrimary = Color(0xFF9BC7AA)
val LightError = Color(0xFFA63D32)
val LightOnError = Color(0xFFFFFFFF)
val LightErrorContainer = Color(0xFFF6DAD5)
val LightOnErrorContainer = Color(0xFF3F0E0A)
val LightScrim = Color(0xFF1F2421)

// ============================================================================
// Paleta base — TEMA OSCURO
// ============================================================================
// Verdes bosque profundos con texto hueso cálido; nunca negro puro.
val DarkBackground = Color(0xFF121714)
val DarkSurface = Color(0xFF1C231F)
val DarkSurfaceBright = Color(0xFF26302A)
val DarkOutline = Color(0xFF323F37)
val DarkPrimary = Color(0xFF6FA382)
val DarkOnPrimary = Color(0xFF0F1A14)
val DarkSecondary = Color(0xFF4A7058)
val DarkTertiary = Color(0xFFD99552)
val DarkOnBackground = Color(0xFFEDEAE1)
val DarkOnSurface = Color(0xFFEDEAE1)
val DarkSecondaryText = Color(0xFFA8B0A9)
val DarkDisabledText = Color(0xFF6A736D)

// Tonos de apoyo derivados de la paleta oscura para completar los roles de M3.
val DarkOnSecondary = Color(0xFFEDEAE1)
val DarkOnTertiary = Color(0xFF2B1807)
val DarkSurfaceVariant = Color(0xFF2A332D)
val DarkOutlineVariant = Color(0xFF2B3630)
val DarkPrimaryContainer = Color(0xFF254332)
val DarkOnPrimaryContainer = Color(0xFFD5E9DB)
val DarkSecondaryContainer = Color(0xFF2E4537)
val DarkOnSecondaryContainer = Color(0xFFD3E4D8)
val DarkTertiaryContainer = Color(0xFF4A3520)
val DarkOnTertiaryContainer = Color(0xFFF5DFC6)
val DarkSurfaceContainerLowest = Color(0xFF101512)
val DarkSurfaceContainerLow = Color(0xFF171E1A)
val DarkSurfaceContainer = Color(0xFF1C231F)
val DarkSurfaceContainerHigh = Color(0xFF26302A)
val DarkSurfaceContainerHighest = Color(0xFF2B3630)
val DarkInverseSurface = Color(0xFFEDEAE1)
val DarkInverseOnSurface = Color(0xFF1F2421)
val DarkInversePrimary = Color(0xFF2D5A43)
val DarkError = Color(0xFFE06C60)
val DarkOnError = Color(0xFF2B0F0C)
val DarkErrorContainer = Color(0xFF5A2420)
val DarkOnErrorContainer = Color(0xFFFFDAD5)
val DarkScrim = Color(0xFF121714)

// ============================================================================
// Colores semánticos de estado (fuera del ColorScheme de Material 3)
// ============================================================================
// Se exponen mediante EstadoColors / LocalEstadoColors y se consumen como
// PlannerTheme.estado.pendiente, PlannerTheme.estado.vencida, etc.

// Bloque de clase / evento de horario de clases.
val LightBloqueClase = Color(0xFFC47D3B)
val DarkBloqueClase = Color(0xFFD99552)

// Sesión de estudio (también color principal de la marca).
val LightSesionEstudio = Color(0xFF2D5A43)
val DarkSesionEstudio = Color(0xFF6FA382)

// Sesión finalizada / actividad completada.
val LightFinalizada = Color(0xFF3E7C59)
val DarkFinalizada = Color(0xFF7AB893)

// Sesión pendiente.
val LightPendiente = Color(0xFF7A7F7B)
val DarkPendiente = Color(0xFF9BA39D)

// Sesión pausada.
val LightPausada = Color(0xFFB8860B)
val DarkPausada = Color(0xFFDFB15B)

// Sesión incompleta.
val LightIncompleta = Color(0xFFC06C3E)
val DarkIncompleta = Color(0xFFE08B5E)

// Urgencia: fecha límite próxima o vencida. Uso exclusivo para urgencia.
val LightVencida = Color(0xFFA63D32)
val DarkVencida = Color(0xFFE06C60)
