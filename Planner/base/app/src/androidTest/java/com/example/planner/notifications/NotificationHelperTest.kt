package com.example.planner.notifications

import android.app.Notification
import android.app.NotificationManager
import android.content.Context
import androidx.test.core.app.ApplicationProvider
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.example.planner.data.model.TipoAvisoActividad
import com.example.planner.data.model.textoNotificacion
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith

/**
 * Pruebas instrumentadas de la infraestructura mínima de notificaciones
 * (Parte A): canales "Sesiones" y "Actividades", notificación sin botones de
 * acción con PendingIntent al detalle e ids estables por actividad y tipo.
 */
@RunWith(AndroidJUnit4::class)
class NotificationHelperTest {

    private lateinit var contexto: Context

    @Before
    fun setUp() {
        contexto = ApplicationProvider.getApplicationContext()
        NotificationHelper.crearCanalSesiones(contexto)
        NotificationHelper.crearCanalActividades(contexto)
    }

    @Test
    fun creaCanalSesionesConNombreEImportancia() {
        val gestor = contexto.getSystemService(NotificationManager::class.java)
        val canal = requireNotNull(
            gestor.getNotificationChannel(NotificationHelper.CANAL_SESIONES)
        )

        assertEquals(NotificationHelper.NOMBRE_CANAL_SESIONES, canal.name.toString())
        assertTrue(canal.importance >= NotificationManager.IMPORTANCE_DEFAULT)
    }

    @Test
    fun creaCanalActividadesConNombreEImportancia() {
        val gestor = contexto.getSystemService(NotificationManager::class.java)
        val canal = requireNotNull(
            gestor.getNotificationChannel(NotificationHelper.CANAL_ACTIVIDADES)
        )

        assertEquals(NotificationHelper.NOMBRE_CANAL_ACTIVIDADES, canal.name.toString())
        assertTrue(canal.importance >= NotificationManager.IMPORTANCE_DEFAULT)
    }

    @Test
    fun notificacionDeActividadUsaCanalActividadesYRespetaElTipo() {
        val vencida = NotificationHelper.construirNotificacion(
            contexto = contexto,
            notificacionId = NotificationHelper.idNotificacionActividad(
                7L,
                TipoAvisoActividad.VENCIDA
            ),
            titulo = "Recordatorio de actividad",
            texto = TipoAvisoActividad.VENCIDA.textoNotificacion("Informe"),
            actividadId = 7L,
            canal = NotificationHelper.CANAL_ACTIVIDADES
        )

        assertEquals(NotificationHelper.CANAL_ACTIVIDADES, vencida.channelId)
        assertEquals(
            "Venció: Informe",
            vencida.extras.getCharSequence(Notification.EXTRA_TEXT)?.toString()
        )
        assertTrue(
            vencida.actions == null || vencida.actions.isEmpty()
        )
        assertNotNull(vencida.contentIntent)

        // Los ids por actividad y tipo son estables y no colisionan entre sí
        // ni con los ids de sesiones.
        val ids = TipoAvisoActividad.entries.map {
            NotificationHelper.idNotificacionActividad(7L, it)
        }
        assertEquals(ids.size, ids.toSet().size)
        assertTrue(ids.none { it == NotificationHelper.idNotificacionSesion(7L) })
        assertEquals(
            NotificationHelper.idNotificacionActividad(7L, TipoAvisoActividad.DOCE_HORAS),
            NotificationHelper.idNotificacionActividad(7L, TipoAvisoActividad.DOCE_HORAS)
        )
    }

    @Test
    fun notificacionTieneTituloTextoYPendingIntentSinBotonesDeAccion() {
        val notificacion = NotificationHelper.construirNotificacion(
            contexto = contexto,
            notificacionId = NotificationHelper.idNotificacionSesion(7L),
            titulo = "¿Sigues trabajando?",
            texto = "Sesión de Informe",
            actividadId = 42L
        )

        assertEquals(NotificationHelper.CANAL_SESIONES, notificacion.channelId)
        assertEquals(
            "¿Sigues trabajando?",
            notificacion.extras.getCharSequence(Notification.EXTRA_TITLE)?.toString()
        )
        assertEquals(
            "Sesión de Informe",
            notificacion.extras.getCharSequence(Notification.EXTRA_TEXT)?.toString()
        )
        assertTrue(
            "La notificación no debe tener botones de acción",
            notificacion.actions == null || notificacion.actions.isEmpty()
        )
        assertNotNull("Debe abrir el detalle al tocarla", notificacion.contentIntent)
    }
}
