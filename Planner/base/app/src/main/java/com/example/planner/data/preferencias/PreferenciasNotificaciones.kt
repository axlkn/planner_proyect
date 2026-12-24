package com.example.planner.data.preferencias

import android.content.Context
import android.content.SharedPreferences

/**
 * Preferencias mínimas de notificaciones. Por ahora solo recuerda si ya se
 * pidió el permiso POST_NOTIFICACIONES para no mostrar el diálogo del sistema
 * automáticamente más de una vez. La pantalla de preferencias de notificaciones
 * (RF-NOT-001/002/003) queda para una entrega futura.
 */
class PreferenciasNotificaciones(contexto: Context) {

    private val prefs: SharedPreferences = contexto.applicationContext
        .getSharedPreferences(NOMBRE_ARCHIVO, Context.MODE_PRIVATE)

    var permisoSolicitado: Boolean
        get() = prefs.getBoolean(CLAVE_PERMISO_SOLICITADO, false)
        set(valor) {
            prefs.edit().putBoolean(CLAVE_PERMISO_SOLICITADO, valor).apply()
        }

    companion object {
        const val NOMBRE_ARCHIVO = "planner_preferencias"
        const val CLAVE_PERMISO_SOLICITADO = "permiso_notificaciones_solicitado"
    }
}
