package com.example.planner.notifications

import android.Manifest
import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.os.Build
import androidx.core.app.NotificationCompat
import androidx.core.app.NotificationManagerCompat
import androidx.core.content.ContextCompat
import com.example.planner.MainActivity
import com.example.planner.R

/**
 * Infraestructura mínima de notificaciones de la app (RF-NOT-001/002/003).
 *
 * Las notificaciones de sesiones usan un único canal "Sesiones" y NUNCA
 * incluyen botones de acción (RF-NOT-005): solo título, texto y un
 * PendingIntent que, al tocar la notificación, abre el detalle de la
 * actividad/subtarea relacionada (RF-NOT-004).
 *
 * Si el usuario no concedió POST_NOTIFICACIONES o desactivó las
 * notificaciones de la app, [mostrarNotificacion] devuelve `false` sin lanzar
 * excepciones (RF-NOT-006): los Workers que llaman a este helper deben seguir
 * con su lógica de estado aunque no se muestre nada.
 */
object NotificationHelper {

    const val CANAL_SESIONES = "sesiones"
    const val NOMBRE_CANAL_SESIONES = "Sesiones"
    const val DESCRIPCION_CANAL_SESIONES =
        "Avisos de tus sesiones de estudio y recordatorios para continuar o descansar."

    /** Extra con el id de la actividad cuyo detalle se abre al tocar la notificación. */
    const val EXTRA_ACTIVIDAD_ID = "extra_actividad_id_notificacion"

    /** Crea (o actualiza de forma idempotente) el canal de notificaciones "Sesiones". */
    fun crearCanalSesiones(contexto: Context) {
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.O) return
        val canal = NotificationChannel(
            CANAL_SESIONES,
            NOMBRE_CANAL_SESIONES,
            NotificationManager.IMPORTANCE_DEFAULT
        ).apply {
            description = DESCRIPCION_CANAL_SESIONES
        }
        val gestor = contexto.getSystemService(NotificationManager::class.java)
        gestor?.createNotificationChannel(canal)
    }

    /** `true` si la app puede mostrar notificaciones (permiso + ajustes del sistema). */
    fun puedeMostrarNotificaciones(contexto: Context): Boolean {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU &&
            ContextCompat.checkSelfPermission(
                contexto,
                Manifest.permission.POST_NOTIFICATIONS
            ) != PackageManager.PERMISSION_GRANTED
        ) {
            return false
        }
        return NotificationManagerCompat.from(contexto).areNotificationsEnabled()
    }

    /**
     * Construye la notificación visual de una sesión. No añade acciones ni
     * botones; al tocarla abre [MainActivity] con el id de la actividad en
     * [EXTRA_ACTIVIDAD_ID] para navegar a su pantalla de detalle.
     */
    fun construirNotificacion(
        contexto: Context,
        notificacionId: Int,
        titulo: String,
        texto: String,
        actividadId: Long
    ): Notification {
        val intent = Intent(contexto, MainActivity::class.java).apply {
            flags = Intent.FLAG_ACTIVITY_SINGLE_TOP or Intent.FLAG_ACTIVITY_CLEAR_TOP
            putExtra(EXTRA_ACTIVIDAD_ID, actividadId)
        }
        val pendingIntent = PendingIntent.getActivity(
            contexto,
            notificacionId,
            intent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )
        return NotificationCompat.Builder(contexto, CANAL_SESIONES)
            .setSmallIcon(R.drawable.ic_notificacion_sesion)
            .setContentTitle(titulo)
            .setContentText(texto)
            .setStyle(NotificationCompat.BigTextStyle().bigText(texto))
            .setPriority(NotificationCompat.PRIORITY_DEFAULT)
            .setCategory(NotificationCompat.CATEGORY_REMINDER)
            .setAutoCancel(true)
            .setContentIntent(pendingIntent)
            .build()
    }

    /**
     * Muestra la notificación si está permitido. Nunca lanza excepción ni falla
     * cuando las notificaciones están desactivadas: solo omite mostrarla.
     *
     * @return `true` si se intentó publicar; `false` si se omitió.
     */
    fun mostrarNotificacion(
        contexto: Context,
        notificacionId: Int,
        titulo: String,
        texto: String,
        actividadId: Long
    ): Boolean {
        if (!puedeMostrarNotificaciones(contexto)) return false
        crearCanalSesiones(contexto)
        val notificacion = construirNotificacion(
            contexto = contexto,
            notificacionId = notificacionId,
            titulo = titulo,
            texto = texto,
            actividadId = actividadId
        )
        return try {
            NotificationManagerCompat.from(contexto).notify(notificacionId, notificacion)
            true
        } catch (_: SecurityException) {
            // El permiso pudo revocarse entre la comprobación y el envío.
            false
        }
    }

    /** Id estable de notificación a partir del id de sesión (evita colisiones entre sesiones). */
    fun idNotificacionSesion(sesionId: Long): Int = (sesionId and 0x7FFFFFFFL).toInt()
}
