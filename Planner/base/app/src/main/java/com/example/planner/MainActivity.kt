package com.example.planner

import android.content.Intent
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.runtime.mutableStateOf
import com.example.planner.notifications.NotificationHelper
import com.example.planner.notifications.SolicitudPermisoNotificaciones
import com.example.planner.ui.PlannerApp

/**
 * Única Activity de la app (single-activity). Todo lo demás son pantallas
 * Compose gestionadas por Navigation Compose dentro de PlannerApp.
 *
 * También recibe los toques de notificaciones (RF-NOT-004): si el Intent trae
 * el id de una actividad, PlannerApp navega a su detalle. El extra se consume
 * una sola vez para que rotar la pantalla no repita la navegación.
 */
class MainActivity : ComponentActivity() {

    private val actividadIdDesdeNotificacion = mutableStateOf<Long?>(null)

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        actividadIdDesdeNotificacion.value = intent.consumirActividadIdNotificacion()
        enableEdgeToEdge()
        setContent {
            SolicitudPermisoNotificaciones()
            PlannerApp(
                actividadIdDesdeNotificacion = actividadIdDesdeNotificacion.value,
                onActividadNotificacionConsumida = {
                    actividadIdDesdeNotificacion.value = null
                }
            )
        }
    }

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        setIntent(intent)
        actividadIdDesdeNotificacion.value = intent.consumirActividadIdNotificacion()
    }

    private fun Intent.consumirActividadIdNotificacion(): Long? {
        val actividadId = getLongExtra(NotificationHelper.EXTRA_ACTIVIDAD_ID, -1L)
        removeExtra(NotificationHelper.EXTRA_ACTIVIDAD_ID)
        return actividadId.takeIf { it > 0L }
    }
}
