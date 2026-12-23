package com.example.planner.ui.theme

import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.width
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.semantics.ProgressBarRangeInfo
import androidx.compose.ui.test.assertIsNotSelected
import androidx.compose.ui.test.assertIsSelected
import androidx.compose.ui.test.assertRangeInfoEquals
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.unit.dp
import androidx.test.core.app.ApplicationProvider
import android.content.Context
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.example.planner.data.model.EstadoActividad
import com.example.planner.data.model.EstadoSesion
import com.example.planner.data.model.PrioridadActividad
import com.example.planner.data.preferencias.ModoTema
import com.example.planner.data.preferencias.PreferenciasTema
import com.example.planner.ui.components.BarraProgreso
import com.example.planner.ui.components.EstadoBadge
import com.example.planner.ui.components.EstadoBadgeVencida
import com.example.planner.ui.components.EtiquetaPrioridad
import com.example.planner.ui.components.SelectorEstadoActividad
import com.example.planner.ui.components.TamanoBarraProgreso
import com.example.planner.ui.navigation.PlannerTopAppBar
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import kotlin.math.max
import kotlin.math.min
import kotlin.math.pow

/**
 * Verifica que PlannerTheme cablea de verdad la paleta clara/oscura, los
 * colores semánticos de estado, el selector de apariencia de la barra
 * superior y la preferencia guardada.
 */
@RunWith(AndroidJUnit4::class)
class ThemeVisualTest {

    @get:Rule
    val composeRule = createComposeRule()

    private data class Muestra(
        val fondo: Color,
        val superficie: Color,
        val superficieElevada: Color,
        val contorno: Color,
        val primario: Color,
        val secundario: Color,
        val texto: Color,
        val textoSecundario: Color,
        val pendiente: EstadoColor,
        val enMarcha: EstadoColor,
        val finalizada: EstadoColor,
        val pausada: EstadoColor,
        val incompleta: EstadoColor,
        val vencida: EstadoColor,
        val bloqueClase: EstadoColor
    )

    private fun capturarTema(darkTheme: Boolean): Muestra {
        var muestra: Muestra? = null
        composeRule.setContent {
            PlannerTheme(darkTheme = darkTheme) {
                val cs = MaterialTheme.colorScheme
                val estado = PlannerTheme.estado
                muestra = Muestra(
                    fondo = cs.background,
                    superficie = cs.surface,
                    superficieElevada = cs.surfaceContainerHigh,
                    contorno = cs.outline,
                    primario = cs.primary,
                    secundario = cs.secondary,
                    texto = cs.onSurface,
                    textoSecundario = cs.onSurfaceVariant,
                    pendiente = estado.pendiente,
                    enMarcha = estado.enMarcha,
                    finalizada = estado.finalizada,
                    pausada = estado.pausada,
                    incompleta = estado.incompleta,
                    vencida = estado.vencida,
                    bloqueClase = estado.bloqueClase
                )
                Text("ok")
            }
        }
        composeRule.waitForIdle()
        return requireNotNull(muestra)
    }

    @Test
    fun temaClaro_proveePaletaYColoresDeEstado() {
        val m = capturarTema(darkTheme = false)
        assertEquals(LightBackground.toArgb(), m.fondo.toArgb())
        assertEquals(LightSurface.toArgb(), m.superficie.toArgb())
        assertEquals(LightSurfaceElevated.toArgb(), m.superficieElevada.toArgb())
        assertEquals(LightOutline.toArgb(), m.contorno.toArgb())
        assertEquals(LightPrimary.toArgb(), m.primario.toArgb())
        assertEquals(LightSecondary.toArgb(), m.secundario.toArgb())
        assertEquals(LightOnSurface.toArgb(), m.texto.toArgb())
        assertEquals(LightSecondaryText.toArgb(), m.textoSecundario.toArgb())
        // Cada estado expone color vivo y colorTexto (variante oscura en claro).
        assertEquals(LightPendiente.toArgb(), m.pendiente.color.toArgb())
        assertEquals(LightPendienteTexto.toArgb(), m.pendiente.colorTexto.toArgb())
        assertEquals(LightEnMarcha.toArgb(), m.enMarcha.color.toArgb())
        assertEquals(LightEnMarchaTexto.toArgb(), m.enMarcha.colorTexto.toArgb())
        assertEquals(LightFinalizada.toArgb(), m.finalizada.color.toArgb())
        assertEquals(LightFinalizadaTexto.toArgb(), m.finalizada.colorTexto.toArgb())
        assertEquals(LightPausada.toArgb(), m.pausada.color.toArgb())
        assertEquals(LightPausadaTexto.toArgb(), m.pausada.colorTexto.toArgb())
        assertEquals(LightIncompleta.toArgb(), m.incompleta.color.toArgb())
        assertEquals(LightIncompletaTexto.toArgb(), m.incompleta.colorTexto.toArgb())
        assertEquals(LightVencida.toArgb(), m.vencida.color.toArgb())
        assertEquals(LightVencidaTexto.toArgb(), m.vencida.colorTexto.toArgb())
        assertEquals(LightBloqueClase.toArgb(), m.bloqueClase.color.toArgb())
        assertEquals(LightBloqueClaseTexto.toArgb(), m.bloqueClase.colorTexto.toArgb())
    }

    @Test
    fun badgesDeEstado_superanContrasteMinimoSobreTarjetaYFondo() {
        val alfaBadge = 0.10f
        val estadosClaro = listOf(
            "pendiente" to EstadoColorsClaro.pendiente,
            "enMarcha" to EstadoColorsClaro.enMarcha,
            "finalizada" to EstadoColorsClaro.finalizada,
            "pausada" to EstadoColorsClaro.pausada,
            "incompleta" to EstadoColorsClaro.incompleta,
            "vencida" to EstadoColorsClaro.vencida,
            "bloqueClase" to EstadoColorsClaro.bloqueClase
        )
        val estadosOscuro = listOf(
            "pendiente" to EstadoColorsOscuro.pendiente,
            "enMarcha" to EstadoColorsOscuro.enMarcha,
            "finalizada" to EstadoColorsOscuro.finalizada,
            "pausada" to EstadoColorsOscuro.pausada,
            "incompleta" to EstadoColorsOscuro.incompleta,
            "vencida" to EstadoColorsOscuro.vencida,
            "bloqueClase" to EstadoColorsOscuro.bloqueClase
        )

        fun verificar(
            nombreTema: String,
            estados: List<Pair<String, EstadoColor>>,
            tarjeta: Color,
            fondo: Color
        ) {
            estados.forEach { (nombre, par) ->
                val sobreTarjeta = par.color.copy(alpha = alfaBadge).sobre(tarjeta)
                val sobreFondo = par.color.copy(alpha = alfaBadge).sobre(fondo)
                assertTrue(
                    "$nombreTema/$nombre: contraste ${contraste(par.colorTexto, sobreTarjeta)} sobre tarjeta",
                    contraste(par.colorTexto, sobreTarjeta) >= 4.5
                )
                assertTrue(
                    "$nombreTema/$nombre: contraste ${contraste(par.colorTexto, sobreFondo)} sobre fondo",
                    contraste(par.colorTexto, sobreFondo) >= 4.5
                )
            }
        }

        verificar("claro", estadosClaro, LightSurface, LightBackground)
        verificar("oscuro", estadosOscuro, DarkSurface, DarkBackground)
    }

    private fun Color.sobre(base: Color): Color {
        val a = alpha
        return Color(
            red = red * a + base.red * (1f - a),
            green = green * a + base.green * (1f - a),
            blue = blue * a + base.blue * (1f - a)
        )
    }

    private fun contraste(a: Color, b: Color): Double {
        fun luminancia(c: Color): Double {
            fun canal(v: Float): Double {
                val d = v.toDouble()
                return if (d <= 0.04045) d / 12.92 else ((d + 0.055) / 1.055).pow(2.4)
            }
            return 0.2126 * canal(c.red) + 0.7152 * canal(c.green) + 0.0722 * canal(c.blue)
        }
        val la = luminancia(a)
        val lb = luminancia(b)
        return (max(la, lb) + 0.05) / (min(la, lb) + 0.05)
    }

    @Test
    fun temaOscuro_proveePaletaYColoresDeEstado() {
        val m = capturarTema(darkTheme = true)
        assertEquals(DarkBackground.toArgb(), m.fondo.toArgb())
        assertEquals(DarkSurface.toArgb(), m.superficie.toArgb())
        assertEquals(DarkSurfaceElevated.toArgb(), m.superficieElevada.toArgb())
        assertEquals(DarkOutline.toArgb(), m.contorno.toArgb())
        assertEquals(DarkPrimary.toArgb(), m.primario.toArgb())
        assertEquals(DarkSecondary.toArgb(), m.secundario.toArgb())
        assertEquals(DarkOnSurface.toArgb(), m.texto.toArgb())
        assertEquals(DarkSecondaryText.toArgb(), m.textoSecundario.toArgb())
        // En oscuro colorTexto = color para todos los estados.
        assertEquals(DarkPendiente.toArgb(), m.pendiente.color.toArgb())
        assertEquals(DarkPendiente.toArgb(), m.pendiente.colorTexto.toArgb())
        assertEquals(DarkEnMarcha.toArgb(), m.enMarcha.color.toArgb())
        assertEquals(DarkEnMarcha.toArgb(), m.enMarcha.colorTexto.toArgb())
        assertEquals(DarkFinalizada.toArgb(), m.finalizada.color.toArgb())
        assertEquals(DarkFinalizada.toArgb(), m.finalizada.colorTexto.toArgb())
        assertEquals(DarkPausada.toArgb(), m.pausada.color.toArgb())
        assertEquals(DarkPausada.toArgb(), m.pausada.colorTexto.toArgb())
        assertEquals(DarkIncompleta.toArgb(), m.incompleta.color.toArgb())
        assertEquals(DarkIncompleta.toArgb(), m.incompleta.colorTexto.toArgb())
        assertEquals(DarkVencida.toArgb(), m.vencida.color.toArgb())
        assertEquals(DarkVencida.toArgb(), m.vencida.colorTexto.toArgb())
        assertEquals(DarkBloqueClase.toArgb(), m.bloqueClase.color.toArgb())
        assertEquals(DarkBloqueClase.toArgb(), m.bloqueClase.colorTexto.toArgb())
    }

    @Test
    fun barraSuperior_muestraSelectorYCambiaElModoDeTema() {
        var modoCambiado = ModoTema.AUTOMATICO
        composeRule.setContent {
            var modo by remember { mutableStateOf(ModoTema.AUTOMATICO) }
            val sistemaOscuro = isSystemInDarkTheme()
            CompositionLocalProvider(
                LocalModoTema provides modo,
                LocalCambiarModoTema provides {
                    modo = it
                    modoCambiado = it
                }
            ) {
                PlannerTheme(darkTheme = modo.esOscuro(sistemaOscuro)) {
                    Scaffold(
                        topBar = { PlannerTopAppBar(title = { Text("Ciclos") }) }
                    ) { }
                }
            }
        }

        composeRule.onNodeWithText("Ciclos").assertExists()
        composeRule.onNodeWithContentDescription("Tema de la app: Automático (sistema)").performClick()
        composeRule.onNodeWithText("Claro").assertExists()
        composeRule.onNodeWithText("Oscuro").assertExists()
        composeRule.onNodeWithText("Oscuro").performClick()
        composeRule.waitForIdle()

        assertEquals(ModoTema.OSCURO, modoCambiado)
        composeRule.onNodeWithContentDescription("Tema de la app: Oscuro").assertExists()
    }

    @Test
    fun preferenciaTema_porDefectoAutomaticoYSePersisteEntreInstancias() {
        val contexto = ApplicationProvider.getApplicationContext<Context>()
        contexto.getSharedPreferences(PreferenciasTema.NOMBRE_ARCHIVO, Context.MODE_PRIVATE)
            .edit().clear().commit()

        val primera = PreferenciasTema(contexto)
        assertEquals(ModoTema.AUTOMATICO, primera.modoTema.value)

        primera.establecerModoTema(ModoTema.OSCURO)
        assertEquals(ModoTema.OSCURO, PreferenciasTema(contexto).modoTema.value)

        primera.establecerModoTema(ModoTema.CLARO)
        assertEquals(ModoTema.CLARO, PreferenciasTema(contexto).modoTema.value)

        contexto.getSharedPreferences(PreferenciasTema.NOMBRE_ARCHIVO, Context.MODE_PRIVATE)
            .edit().clear().commit()
    }

    @Test
    fun barraProgreso_muestraPorcentajeSemanticaYAcotaElRango() {
        composeRule.setContent {
            PlannerTheme(darkTheme = false) {
                Column {
                    BarraProgreso(progreso = 73, modifier = Modifier.width(200.dp))
                    BarraProgreso(progreso = 120, modifier = Modifier.width(200.dp))
                    BarraProgreso(progreso = -10, modifier = Modifier.width(200.dp))
                }
            }
        }

        composeRule.onNodeWithText("73%").assertExists()
        composeRule.onNodeWithText("100%").assertExists()
        composeRule.onNodeWithText("0%").assertExists()
        composeRule.onNodeWithContentDescription("Progreso: 73 por ciento")
            .assertRangeInfoEquals(ProgressBarRangeInfo(73f, 0f..100f))
        composeRule.onNodeWithContentDescription("Progreso: 100 por ciento")
            .assertRangeInfoEquals(ProgressBarRangeInfo(100f, 0f..100f))
        composeRule.onNodeWithContentDescription("Progreso: 0 por ciento")
            .assertRangeInfoEquals(ProgressBarRangeInfo(0f, 0f..100f))
    }

    @Test
    fun barraProgresoGrande_muestraMensajesPorBandaYSemantica() {
        composeRule.setContent {
            PlannerTheme(darkTheme = false) {
                Column {
                    BarraProgreso(
                        progreso = 0,
                        tamano = TamanoBarraProgreso.GRANDE,
                        modifier = Modifier.width(240.dp)
                    )
                    BarraProgreso(
                        progreso = 50,
                        tamano = TamanoBarraProgreso.GRANDE,
                        modifier = Modifier.width(240.dp)
                    )
                    BarraProgreso(
                        progreso = 100,
                        tamano = TamanoBarraProgreso.GRANDE,
                        modifier = Modifier.width(240.dp)
                    )
                }
            }
        }

        composeRule.onNodeWithText("Aún sin empezar").assertExists()
        composeRule.onNodeWithText("¡Ya pasaste la mitad!").assertExists()
        composeRule.onNodeWithText("¡Completado!").assertExists()
        composeRule.onNodeWithContentDescription("Progreso: 50 por ciento")
            .assertRangeInfoEquals(ProgressBarRangeInfo(50f, 0f..100f))
        composeRule.onNodeWithContentDescription("Progreso: 100 por ciento")
            .assertRangeInfoEquals(ProgressBarRangeInfo(100f, 0f..100f))
    }

    @Test
    fun selectorEstado_soloLaOpcionSeleccionadaQuedaMarcadaYCambiaAlPulsar() {
        var seleccionado by mutableStateOf(EstadoActividad.PENDIENTE)
        var cambiado: EstadoActividad? = null
        composeRule.setContent {
            PlannerTheme(darkTheme = false) {
                SelectorEstadoActividad(
                    seleccionado = seleccionado,
                    onSeleccionar = {
                        seleccionado = it
                        cambiado = it
                    }
                )
            }
        }

        composeRule.onNodeWithText("Pendiente").assertIsSelected()
        composeRule.onNodeWithText("En progreso").assertIsNotSelected()
        composeRule.onNodeWithText("Completada").assertIsNotSelected()

        composeRule.onNodeWithText("Completada").performClick()
        composeRule.waitForIdle()

        assertEquals(EstadoActividad.COMPLETADA, cambiado)
        composeRule.onNodeWithText("Pendiente").assertIsNotSelected()
        composeRule.onNodeWithText("En progreso").assertIsNotSelected()
        composeRule.onNodeWithText("Completada").assertIsSelected()
    }

    @Test
    fun etiquetasDeEstadoYPrioridad_muestranSusTextos() {
        composeRule.setContent {
            PlannerTheme(darkTheme = false) {
                Column {
                    EstadoBadge(EstadoActividad.COMPLETADA)
                    EstadoBadgeVencida()
                    EtiquetaPrioridad(PrioridadActividad.ALTA)
                    EstadoBadge(EstadoSesion.PAUSADA)
                    EstadoBadge(EstadoSesion.INCOMPLETA)
                }
            }
        }

        composeRule.onNodeWithText("Completada").assertExists()
        composeRule.onNodeWithText("Vencida").assertExists()
        composeRule.onNodeWithText("Prioridad: Alta").assertExists()
        composeRule.onNodeWithText("Pausada").assertExists()
        composeRule.onNodeWithText("Incompleta").assertExists()
    }
}
