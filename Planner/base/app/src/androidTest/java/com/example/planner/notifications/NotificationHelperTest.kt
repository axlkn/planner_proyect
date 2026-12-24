package com.example.planner.notifications

import android.app.Notification
import android.app.NotificationManager
import android.content.Context
import androidx.test.core.app.ApplicationProvider
import androidx.test.ext.junit.runners.AndroidJUnit4
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith

/**
 * Pruebas instrumentadas de la infraestructura mínima de notificaciones
 * (Parte A): canal "Sesiones" y notificación sin botones de acción con
 * PendingIntent al detalle.
 */
@RunWith(AndroidJUnit4::class)
class NotificationHelperTest {

    private lateinit var contexto: Context

    @Before
    fun setUp() {
        contexto = ApplicationProvider.getApplicationContext()
        NotificationHelper.crearCanalSesiones(contexto)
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
