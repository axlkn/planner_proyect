package com.example.planner.ui.theme

import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.Immutable
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.graphics.Color
import com.example.planner.data.preferencias.ModoTema

/**
 * Tema visual de Life Planner — Academic Planner.
 *
 * Dirección estética: moderna pero "casera", cálida y amigable. Fondo tipo
 * papel, verdes bosque, acentos tierra y esquinas muy redondeadas. Se evita
 * el aspecto corporativo/robótico y el uso de negro o blanco puro como base.
 *
 * Los esquemas claro y oscuro son fijos (no se usa dynamic color) para que la
 * identidad visual sea consistente en todos los dispositivos. El tema sigue
 * automáticamente al sistema mediante [isSystemInDarkTheme].
 *
 * ---------------------------------------------------------------------------
 * REGLAS DE USO DE LOS COLORES SEMÁNTICOS DE ESTADO
 * ---------------------------------------------------------------------------
 * Los colores de estado NO forman parte del [androidx.compose.material3.ColorScheme]
 * de Material 3; viven en [EstadoColors] y se accede a ellos mediante
 * `PlannerTheme.estado` (p. ej. `PlannerTheme.estado.pendiente`). Reglas:
 *
 * 1. **Vencida / rojo-óxido** (`vencida`, #A63D32 claro / #E06C60 oscuro) se
 *    usa SOLO para urgencia: fechas límite próximas o vencidas. Nunca debe
 *    usarse para representar prioridad manual (alta/media/baja). La prioridad
 *    se comunica con tonos neutros o con un borde/icono discreto.
 * 2. **Colores de estado como Pausada, Bloque de clase, Sesión de estudio,
 *    etc.** se aplican como color de FONDO de chip/etiqueta o como BORDE del
 *    bloque, con el texto principal (`onBackground` / `onSurface`) encima.
 *    No deben usarse como color de texto directo sobre fondos claros/oscuros,
 *    porque el contraste no está garantizado.
 * 3. **Elementos completados / finalizados:** se representan con opacidad
 *    reducida (50-60 %) y texto tachado, no con un color fuerte distinto. El
 *    token `finalizada` sirve como acento sutil (borde, punto o icono), no
 *    como relleno dominante.
 * 4. Estos colores son independientes de la prioridad de actividades y de los
 *    colores de marca (primary/secondary/tertiary).
 * ---------------------------------------------------------------------------
 */

// ----------------------------------------------------------------------------
// Esquemas de color Material 3 (claro / oscuro)
// ----------------------------------------------------------------------------

private val LightColorScheme = lightColorScheme(
    primary = LightPrimary,
    onPrimary = LightOnPrimary,
    primaryContainer = LightPrimaryContainer,
    onPrimaryContainer = LightOnPrimaryContainer,
    secondary = LightSecondary,
    onSecondary = LightOnSecondary,
    secondaryContainer = LightSecondaryContainer,
    onSecondaryContainer = LightOnSecondaryContainer,
    tertiary = LightTertiary,
    onTertiary = LightOnTertiary,
    tertiaryContainer = LightTertiaryContainer,
    onTertiaryContainer = LightOnTertiaryContainer,
    background = LightBackground,
    onBackground = LightOnBackground,
    surface = LightSurface,
    onSurface = LightOnSurface,
    surfaceVariant = LightSurfaceVariant,
    onSurfaceVariant = LightSecondaryText,
    surfaceTint = LightPrimary,
    surfaceBright = LightSurfaceBright,
    surfaceDim = LightSurface,
    surfaceContainerLowest = LightSurfaceContainerLowest,
    surfaceContainerLow = LightSurfaceContainerLow,
    surfaceContainer = LightSurfaceContainer,
    surfaceContainerHigh = LightSurfaceContainerHigh,
    surfaceContainerHighest = LightSurfaceContainerHighest,
    inverseSurface = LightInverseSurface,
    inverseOnSurface = LightInverseOnSurface,
    inversePrimary = LightInversePrimary,
    outline = LightOutline,
    outlineVariant = LightOutlineVariant,
    scrim = LightScrim,
    error = LightError,
    onError = LightOnError,
    errorContainer = LightErrorContainer,
    onErrorContainer = LightOnErrorContainer
)

private val DarkColorScheme = darkColorScheme(
    primary = DarkPrimary,
    onPrimary = DarkOnPrimary,
    primaryContainer = DarkPrimaryContainer,
    onPrimaryContainer = DarkOnPrimaryContainer,
    secondary = DarkSecondary,
    onSecondary = DarkOnSecondary,
    secondaryContainer = DarkSecondaryContainer,
    onSecondaryContainer = DarkOnSecondaryContainer,
    tertiary = DarkTertiary,
    onTertiary = DarkOnTertiary,
    tertiaryContainer = DarkTertiaryContainer,
    onTertiaryContainer = DarkOnTertiaryContainer,
    background = DarkBackground,
    onBackground = DarkOnBackground,
    surface = DarkSurface,
    onSurface = DarkOnSurface,
    surfaceVariant = DarkSurfaceVariant,
    onSurfaceVariant = DarkSecondaryText,
    surfaceTint = DarkPrimary,
    surfaceBright = DarkSurfaceBright,
    surfaceDim = DarkBackground,
    surfaceContainerLowest = DarkSurfaceContainerLowest,
    surfaceContainerLow = DarkSurfaceContainerLow,
    surfaceContainer = DarkSurfaceContainer,
    surfaceContainerHigh = DarkSurfaceContainerHigh,
    surfaceContainerHighest = DarkSurfaceContainerHighest,
    inverseSurface = DarkInverseSurface,
    inverseOnSurface = DarkInverseOnSurface,
    inversePrimary = DarkInversePrimary,
    outline = DarkOutline,
    outlineVariant = DarkOutlineVariant,
    scrim = DarkScrim,
    error = DarkError,
    onError = DarkOnError,
    errorContainer = DarkErrorContainer,
    onErrorContainer = DarkOnErrorContainer
)

// ----------------------------------------------------------------------------
// Colores semánticos de estado extendidos
// ----------------------------------------------------------------------------

/**
 * Tokens de color para estados de sesión, bloques y urgencia.
 *
 * No existen roles equivalentes en [androidx.compose.material3.ColorScheme],
 * por eso se exponen aparte. Consumir siempre vía [PlannerTheme.estado]
 * (p. ej. `PlannerTheme.estado.pausada`) y respetar las reglas de uso
 * documentadas al inicio de este archivo.
 */
@Immutable
data class EstadoColors(
    /** Bloque de clase / evento del horario académico. */
    val bloqueClase: Color,
    /** Sesión de estudio programada. */
    val sesionEstudio: Color,
    /** Sesión o actividad finalizada/completada. */
    val finalizada: Color,
    /** Sesión o tarea pendiente. */
    val pendiente: Color,
    /** Sesión pausada. */
    val pausada: Color,
    /** Sesión incompleta. */
    val incompleta: Color,
    /** Urgencia: fecha límite próxima o vencida. Solo urgencia. */
    val vencida: Color
)

val EstadoColorsClaro = EstadoColors(
    bloqueClase = LightBloqueClase,
    sesionEstudio = LightSesionEstudio,
    finalizada = LightFinalizada,
    pendiente = LightPendiente,
    pausada = LightPausada,
    incompleta = LightIncompleta,
    vencida = LightVencida
)

val EstadoColorsOscuro = EstadoColors(
    bloqueClase = DarkBloqueClase,
    sesionEstudio = DarkSesionEstudio,
    finalizada = DarkFinalizada,
    pendiente = DarkPendiente,
    pausada = DarkPausada,
    incompleta = DarkIncompleta,
    vencida = DarkVencida
)

/**
 * CompositionLocal con los colores semánticos de estado activos.
 * Se provee desde [PlannerTheme]; úsese preferentemente a través de
 * [PlannerTheme.estado].
 */
val LocalEstadoColors = staticCompositionLocalOf { EstadoColorsClaro }

/**
 * Modo de tema elegido por el usuario (Automático / Claro / Oscuro).
 * Lo provee la raíz de la app para que cualquier pantalla pueda mostrar el
 * ajuste; por defecto es [ModoTema.AUTOMATICO].
 */
val LocalModoTema = staticCompositionLocalOf { ModoTema.AUTOMATICO }

/**
 * Acción para cambiar y persistir el modo de tema.
 * La provee la raíz de la app; por defecto no hace nada (útil en previews).
 */
val LocalCambiarModoTema = staticCompositionLocalOf<(ModoTema) -> Unit> { {} }

// ----------------------------------------------------------------------------
// Tema raíz y accesorios
// ----------------------------------------------------------------------------

@Composable
fun PlannerTheme(
    darkTheme: Boolean = isSystemInDarkTheme(),
    content: @Composable () -> Unit
) {
    val colorScheme = if (darkTheme) DarkColorScheme else LightColorScheme
    val estadoColors = if (darkTheme) EstadoColorsOscuro else EstadoColorsClaro

    CompositionLocalProvider(LocalEstadoColors provides estadoColors) {
        MaterialTheme(
            colorScheme = colorScheme,
            typography = Typography,
            shapes = PlannerShapes,
            content = content
        )
    }
}

/**
 * Punto de acceso al tema extendido.
 *
 * Uso:
 * ```
 * PlannerTheme.estado.pendiente
 * PlannerTheme.estado.pausada
 * PlannerTheme.estado.vencida
 * ```
 */
object PlannerTheme {
    /** Colores semánticos de estado del tema activo (claro u oscuro). */
    val estado: EstadoColors
        @Composable get() = LocalEstadoColors.current
}
