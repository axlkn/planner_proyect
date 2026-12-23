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
 * Dirección estética: moderna pero "casera", cálida y amigable. Dos paletas
 * fijas de alto contraste:
 * - Claro "Hoja y papel": fondo papel (#F5F3EE), tarjetas blancas (#FFFFFF),
 *   superficies elevadas color hueso (#EAE6DD), verde bosque (#1F6B48) y
 *   acento naranja tostado (#C86419).
 * - Oscuro "Noche de otoño": fondo azul noche (#0B0E14), superficie azul
 *   pizarra (#151B24), elevadas (#1F2836), verde esmeralda (#3D9970) y acento
 *   naranja cálido (#E68A3C).
 *
 * Los esquemas son fijos (no se usa dynamic color) para que la identidad
 * visual sea consistente en todos los dispositivos. El tema sigue
 * automáticamente al sistema mediante [isSystemInDarkTheme]. Todos los roles
 * de Material 3 derivados (containers, tertiary, error, superficies, etc.)
 * viven en Color.kt y cumplen contraste de texto >= 4.5:1.
 *
 * ---------------------------------------------------------------------------
 * REGLAS DE USO DE LOS COLORES SEMÁNTICOS DE ESTADO
 * ---------------------------------------------------------------------------
 * Los colores de estado NO forman parte del [androidx.compose.material3.ColorScheme]
 * de Material 3; viven en [EstadoColors] y se accede a ellos mediante
 * `PlannerTheme.estado` (p. ej. `PlannerTheme.estado.pendiente.color`). Cada
 * estado expone dos valores ([EstadoColor]):
 *
 * - `color`: tono vivo para íconos, bordes, barras/franjas laterales y como
 *   fondo tintado del badge al 15 % de opacidad.
 * - `colorTexto`: color del texto (e ícono) del badge. En modo oscuro es igual
 *   a `color`; en modo claro usa la variante oscura indicada para garantizar
 *   contraste sobre el fondo tintado al 15 %.
 *
 * Reglas obligatorias:
 *
 * 1. **Vencida / rojo SOLO para urgencia:** `vencida` (#C81E1E claro / #F87171
 *    oscuro) se usa exclusivamente para la condición "Vencida" (fecha límite
 *    pasada y no completada). Nunca debe usarse para prioridad manual.
 * 2. **Prioridad neutra:** alta/media/baja se comunica con tonos neutros del
 *    tema o un ícono discreto; nunca con colores de estado ni de urgencia.
 * 3. **Ningún estado se comunica solo por color:** cada badge de estado lleva
 *    ícono + texto (`EstadoBadge`). "Incompleta" y "Vencida" deben
 *    diferenciarse además por su ícono, no solo por el tono.
 * 4. **Nada de colores hardcodeados fuera de Color.kt/Theme.kt:** las
 *    pantallas y componentes consumen roles de `MaterialTheme.colorScheme` o
 *    tokens de `PlannerTheme.estado`; no se escriben literales `Color(...)` ni
 *    `Color.White/Black` en la UI.
 * 5. **Completados / finalizados:** el estado se comunica con ícono + texto y,
 *    donde aplica, opacidad reducida y texto tachado; no se depende solo de un
 *    color fuerte.
 * 6. **Colores de estado en el calendario:** los bloques de sesión usan fondo
 *    tintado (15-20 %) + borde lateral del color de su estado y texto
 *    `onSurface`; los bloques de clase usan el token azul petróleo
 *    `bloqueClase`, manteniendo la distinción clase/sesión.
 * 7. **Barras de progreso:** el relleno usa un degradado horizontal de
 *    `colorScheme.primary` al token `PlannerTheme.progreso.primarioClaro`
 *    (nunca colores de estado para rangos bajos: nada de ámbar/rojo). Solo al
 *    llegar al 100 % el relleno pasa al color `finalizada`, con ícono de check
 *    y resplandor suave; la pista usa tonos elevados del tema, nunca gris plano.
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
 * Par de colores de un estado: [color] vivo (íconos, bordes, franja lateral y
 * fondo de badge al 15 %) y [colorTexto] para el texto/ícono del badge.
 */
@Immutable
data class EstadoColor(
    val color: Color,
    val colorTexto: Color
)

/**
 * Tokens de color para estados de sesión/actividad, bloque de clase y
 * urgencia. Cada estado tiene su par [EstadoColor] con [color] y
 * [colorTexto] (ver reglas al inicio del archivo).
 *
 * No existen roles equivalentes en [androidx.compose.material3.ColorScheme],
 * por eso se exponen aparte. Consumir siempre vía [PlannerTheme.estado]
 * (p. ej. `PlannerTheme.estado.pausada.color` o `.colorTexto`).
 */
@Immutable
data class EstadoColors(
    /** Pendiente (actividad/subtarea/sesión). */
    val pendiente: EstadoColor,
    /** En progreso / sesión en marcha. */
    val enMarcha: EstadoColor,
    /** Completada / sesión finalizada. */
    val finalizada: EstadoColor,
    /** Sesión pausada. */
    val pausada: EstadoColor,
    /** Sesión incompleta. */
    val incompleta: EstadoColor,
    /** Urgencia: fecha límite vencida. Uso exclusivo para urgencia. */
    val vencida: EstadoColor,
    /** Bloque de clase / evento del horario académico (azul petróleo). */
    val bloqueClase: EstadoColor
)

val EstadoColorsClaro = EstadoColors(
    pendiente = EstadoColor(LightPendiente, LightPendienteTexto),
    enMarcha = EstadoColor(LightEnMarcha, LightEnMarchaTexto),
    finalizada = EstadoColor(LightFinalizada, LightFinalizadaTexto),
    pausada = EstadoColor(LightPausada, LightPausadaTexto),
    incompleta = EstadoColor(LightIncompleta, LightIncompletaTexto),
    vencida = EstadoColor(LightVencida, LightVencidaTexto),
    bloqueClase = EstadoColor(LightBloqueClase, LightBloqueClaseTexto)
)

val EstadoColorsOscuro = EstadoColors(
    pendiente = EstadoColor(DarkPendiente, DarkPendiente),
    enMarcha = EstadoColor(DarkEnMarcha, DarkEnMarcha),
    finalizada = EstadoColor(DarkFinalizada, DarkFinalizada),
    pausada = EstadoColor(DarkPausada, DarkPausada),
    incompleta = EstadoColor(DarkIncompleta, DarkIncompleta),
    vencida = EstadoColor(DarkVencida, DarkVencida),
    bloqueClase = EstadoColor(DarkBloqueClase, DarkBloqueClase)
)

/**
 * Tokens de la barra de progreso (no representan estados): extremo claro del
 * degradado horizontal que arranca en `colorScheme.primary`.
 */
@Immutable
data class ProgresoColors(
    /** Extremo claro del degradado del relleno de la barra. */
    val primarioClaro: Color
)

val ProgresoColorsClaro = ProgresoColors(primarioClaro = LightPrimaryClaro)

val ProgresoColorsOscuro = ProgresoColors(primarioClaro = DarkPrimaryClaro)

/**
 * CompositionLocal con los tokens de progreso activos. Se provee desde
 * [PlannerTheme]; úsese a través de `PlannerTheme.progreso`.
 */
val LocalProgresoColors = staticCompositionLocalOf { ProgresoColorsClaro }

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
    val progresoColors = if (darkTheme) ProgresoColorsOscuro else ProgresoColorsClaro

    CompositionLocalProvider(
        LocalEstadoColors provides estadoColors,
        LocalProgresoColors provides progresoColors
    ) {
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
 * PlannerTheme.estado.pendiente.color
 * PlannerTheme.estado.pausada.colorTexto
 * PlannerTheme.estado.vencida.color
 * ```
 */
object PlannerTheme {
    /** Colores semánticos de estado del tema activo (claro u oscuro). */
    val estado: EstadoColors
        @Composable get() = LocalEstadoColors.current

    /** Tokens de las barras de progreso del tema activo (claro u oscuro). */
    val progreso: ProgresoColors
        @Composable get() = LocalProgresoColors.current
}
