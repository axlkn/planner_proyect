package com.example.planner.notifications

import android.Manifest
import android.content.pm.PackageManager
import android.os.Build
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.remember
import androidx.compose.ui.platform.LocalContext
import androidx.core.content.ContextCompat
import com.example.planner.PlannerApplication

/**
 * Solicita POST_NOTIFICACIONES en Android 13+ de forma no intrusiva:
 * - Se pide una sola vez, al abrir la app por primera vez (no en cada
 *   arranque ni al pulsar cada botón).
 * - Si el usuario ya decidió antes (concedido o denegado), no se vuelve a
 *   preguntar automáticamente; una futura pantalla de preferencias podrá
 *   ofrecer las notificaciones o abrir los ajustes del sistema.
 * - En API < 33 no se pide nada (el permiso no existe).
 */
@Composable
fun SolicitudPermisoNotificaciones() {
    if (Build.VERSION.SDK_INT < Build.VERSION_CODES.TIRAMISU) return

    val contexto = LocalContext.current
    val preferencias = remember(contexto) {
        (contexto.applicationContext as PlannerApplication).preferenciasNotificaciones
    }
    val lanzador = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.RequestPermission()
    ) { /* El resultado se consulta al mostrar la notificación; no bloquea la app. */ }

    LaunchedEffect(Unit) {
        val concedido = ContextCompat.checkSelfPermission(
            contexto,
            Manifest.permission.POST_NOTIFICATIONS
        ) == PackageManager.PERMISSION_GRANTED
        if (!concedido && !preferencias.permisoSolicitado) {
            preferencias.permisoSolicitado = true
            lanzador.launch(Manifest.permission.POST_NOTIFICATIONS)
        }
    }
}
