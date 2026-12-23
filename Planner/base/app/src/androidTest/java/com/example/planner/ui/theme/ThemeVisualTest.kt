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
import com.example.planner.ui.components.EtiquetaEstado
import com.example.planner.ui.components.EtiquetaEstadoSesion
import com.example.planner.ui.components.EtiquetaPrioridad
import com.example.planner.ui.components.EtiquetaVencida
import com.example.planner.ui.navigation.PlannerTopAppBar
import org.junit.Assert.assertEquals
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith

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
        val primario: Color,
        val texto: Color,
        val bloqueClase: Color,
        val sesionEstudio: Color,
        val finalizada: Color,
        val pendiente: Color,
        val pausada: Color,
        val incompleta: Color,
        val vencida: Color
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
                    primario = cs.primary,
                    texto = cs.onSurface,
                    bloqueClase = estado.bloqueClase,
                    sesionEstudio = estado.sesionEstudio,
                    finalizada = estado.finalizada,
                    pendiente = estado.pendiente,
                    pausada = estado.pausada,
                    incompleta = estado.incompleta,
                    vencida = estado.vencida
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
        assertEquals(LightPrimary.toArgb(), m.primario.toArgb())
        assertEquals(LightOnSurface.toArgb(), m.texto.toArgb())
        assertEquals(LightBloqueClase.toArgb(), m.bloqueClase.toArgb())
        assertEquals(LightSesionEstudio.toArgb(), m.sesionEstudio.toArgb())
        assertEquals(LightFinalizada.toArgb(), m.finalizada.toArgb())
        assertEquals(LightPendiente.toArgb(), m.pendiente.toArgb())
        assertEquals(LightPausada.toArgb(), m.pausada.toArgb())
        assertEquals(LightIncompleta.toArgb(), m.incompleta.toArgb())
        assertEquals(LightVencida.toArgb(), m.vencida.toArgb())
    }

    @Test
    fun temaOscuro_proveePaletaYColoresDeEstado() {
        val m = capturarTema(darkTheme = true)
        assertEquals(DarkBackground.toArgb(), m.fondo.toArgb())
        assertEquals(DarkSurface.toArgb(), m.superficie.toArgb())
        assertEquals(DarkPrimary.toArgb(), m.primario.toArgb())
        assertEquals(DarkOnSurface.toArgb(), m.texto.toArgb())
        assertEquals(DarkBloqueClase.toArgb(), m.bloqueClase.toArgb())
        assertEquals(DarkSesionEstudio.toArgb(), m.sesionEstudio.toArgb())
        assertEquals(DarkFinalizada.toArgb(), m.finalizada.toArgb())
        assertEquals(DarkPendiente.toArgb(), m.pendiente.toArgb())
        assertEquals(DarkPausada.toArgb(), m.pausada.toArgb())
        assertEquals(DarkIncompleta.toArgb(), m.incompleta.toArgb())
        assertEquals(DarkVencida.toArgb(), m.vencida.toArgb())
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
    fun barraProgreso_muestraPorcentajeNumericoYAcotaElRango() {
        composeRule.setContent {
            PlannerTheme(darkTheme = false) {
                Column {
                    BarraProgreso(progreso = 73, modifier = Modifier.width(200.dp))
                    BarraProgreso(progreso = 120, modifier = Modifier.width(200.dp))
                }
            }
        }

        composeRule.onNodeWithText("73%").assertExists()
        composeRule.onNodeWithText("100%").assertExists()
    }

    @Test
    fun etiquetasDeEstadoYPrioridad_muestranSusTextos() {
        composeRule.setContent {
            PlannerTheme(darkTheme = false) {
                Column {
                    EtiquetaEstado(EstadoActividad.COMPLETADA)
                    EtiquetaVencida()
                    EtiquetaPrioridad(PrioridadActividad.ALTA)
                    EtiquetaEstadoSesion(EstadoSesion.PAUSADA)
                }
            }
        }

        composeRule.onNodeWithText("Completada").assertExists()
        composeRule.onNodeWithText("Vencida").assertExists()
        composeRule.onNodeWithText("Prioridad: Alta").assertExists()
        composeRule.onNodeWithText("Pausada").assertExists()
    }
}
